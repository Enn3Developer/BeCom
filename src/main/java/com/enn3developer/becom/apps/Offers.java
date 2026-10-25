package com.enn3developer.becom.apps;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.util.FakePlayer;

import com.enn3developer.becom.data.AppsSavedData;
import com.enn3developer.becom.item.ItemCarriedPhone;
import com.enn3developer.becom.logic.LevelScale;
import com.enn3developer.becom.logic.SignalLevel;
import com.enn3developer.becom.logic.Tunables;
import com.enn3developer.becom.logic.app.AppLimits;
import com.enn3developer.becom.logic.app.AppManifest;
import com.enn3developer.becom.logic.app.AppPackage;
import com.enn3developer.becom.logic.app.AppStore;
import com.enn3developer.becom.logic.app.PhoneApps;
import com.enn3developer.becom.logic.net.BlockPos;
import com.enn3developer.becom.logic.phone.PhoneRecord;
import com.enn3developer.becom.server.CallService;
import com.enn3developer.becom.server.CarriedPhones;
import com.enn3developer.becom.server.PhoneHandle;
import com.enn3developer.becom.server.PhoneService;

/**
 * What computers ask of phones' holders (docs/app-api.md §11): to install an app, or to publish one to the App Store
 * under the holder's own name. One question at a time per phone, so a computer can't bury its holder in them, and each
 * runs out after a while. The computer hears how it ended by the request's id: {@code accepted}, {@code declined},
 * {@code timeout}, {@code denied}, {@code invalid} or {@code full}, with what's wrong when there's more to say.
 */
public final class Offers {

    /**
     * An app a computer offers a phone, waiting for its holder: to install, or, with {@code publish}, to put in the App
     * Store under the holder's own name. {@code id} ties the holder's answer to this offer and no later one, and is the
     * request id the computer's answer names.
     */
    public record Offer(long id, int computer, AppPackage files, AppManifest manifest, String author, String where,
        long until, boolean publish) {}

    /** What a computer's ask got: the request's id once the holder is asked, or the reason code it wasn't, and why. */
    record Asked(long id, String reason, String detail) {

        static Asked no(String reason) {
            return new Asked(0, reason, null);
        }
    }

    private final Tunables t;
    private final LevelScale levels;
    private final PhoneService phones;
    private final CarriedPhones carried;
    private final CallService calls;
    private final Computers computers;
    private final StoreService store;
    private final AppHost host;
    private final AppClock clock;
    private final Supplier<AppsSavedData> data;

    private final Map<Integer, Offer> offers = new HashMap<>();
    private long offerIds;

    Offers(Tunables t, PhoneService phones, CarriedPhones carried, CallService calls, Computers computers,
        StoreService store, AppHost host, AppClock clock, Supplier<AppsSavedData> data) {
        this.t = t;
        this.levels = t.levelScale();
        this.phones = phones;
        this.carried = carried;
        this.calls = calls;
        this.computers = computers;
        this.store = store;
        this.host = host;
        this.clock = clock;
        this.data = data;
    }

    /** The question waiting on phone {@code number}, or null. */
    public Offer offer(int number) {
        Offer offer = offers.get(number);
        return offer == null || offer.until() < clock.ticks() ? null : offer;
    }

    /** The holder answered a computer's offer: the one shown as {@code id}, which may have run out since. */
    public void answer(EntityPlayerMP player, int number, long id, boolean accept, boolean team) {
        Offer offer = offers.get(number);
        if (offer == null || offer.id() != id) return;
        offers.remove(number);
        clock.changed();
        if (offer.until() < clock.ticks()) {
            tell(offer, number, "timeout", null);
            return;
        }
        if (!accept) {
            tell(offer, number, "declined", null);
            return;
        }
        if (offer.publish()) {
            // The holder publishes as themselves: a computer can ask, but only the player puts their name on it.
            AppStore.Published published = store.store()
                .publish(
                    player.getUniqueID(),
                    player.getCommandSenderName(),
                    offer.files(),
                    System.currentTimeMillis(),
                    team);
            data.get()
                .markDirty();
            Chat.tell(
                player,
                "becom.apps.published." + published.name()
                    .toLowerCase(Locale.ROOT),
                offer.manifest()
                    .name());
            switch (published) {
                case NEW, UPDATED -> tell(offer, number, "accepted", null);
                case FULL -> tell(offer, number, "full", "the App Store, or its author's share of it, is full");
                case NOT_YOURS -> tell(offer, number, "denied", "an app with this id by someone else is in the store");
                case REMOVED -> tell(offer, number, "denied", "an operator took this id out of the store");
                case NOT_AN_APP, TOO_BIG -> tell(offer, number, "invalid", offerable(offer.files()));
            }
            return;
        }
        PhoneApps.Installed result = host
            .install(number, offer.files(), offer.author(), new PhoneApps.Origin(false, offer.where()));
        Chat.tell(
            player,
            "becom.apps.installed." + result.name()
                .toLowerCase(Locale.ROOT),
            offer.manifest()
                .name(),
            t.appsPerPhone());
        switch (result) {
            case NEW, UPDATED -> tell(offer, number, "accepted", null);
            case FULL -> tell(offer, number, "full", "the phone has no room for it");
            case OTHER_AUTHOR -> tell(offer, number, "denied", "an app with this id by someone else is installed");
            case RESERVED -> tell(offer, number, "denied", "a mod's app has this id");
            case NOT_AN_APP, TOO_BIG -> tell(offer, number, "invalid", offerable(offer.files()));
        }
    }

    /** Tells the computer that made an offer how it ended, by its request id. */
    private void tell(Offer offer, int number, String result, String detail) {
        BecomCard computer = computers.card(offer.computer());
        if (computer == null) return;
        if (offer.publish()) computer.signal("becom_publish", offer.id(), result, detail);
        else computer.signal("becom_install", offer.id(), number, result, detail);
    }

    /** A computer offers an app to a phone: the request's id once its holder is asked, else why not. */
    Asked offer(BecomCard card, int number, AppPackage files) {
        String why = offerable(files);
        if (why != null) return new Asked(0, "invalid", why);
        PhoneRecord record = phones.record(number);
        if (record == null) return Asked.no("no_such_number");
        if (!record.kind()
            .carried()) return Asked.no("unreachable");
        if (record.doNotDisturb()) return Asked.no("denied");
        EntityPlayerMP holder = host.holderOf(number);
        if (holder == null) return Asked.no("no_holder");
        if (levels.levelOf(calls.width(card.number(), number)) == SignalLevel.NONE) return Asked.no("no_signal");
        String author = authorNear(card);
        return ask(card, number, holder, files, author == null ? "?" : author, false);
    }

    /**
     * A computer asks to publish an app to the App Store: the nearest player is asked on their phone, and it goes in
     * under their name only if they accept. The request's id once they're asked, else why not.
     */
    Asked publish(BecomCard card, AppPackage files) {
        String why = offerable(files);
        if (why != null) return new Asked(0, "invalid", why);
        EntityPlayer author = nearestPlayer(card);
        if (author == null) return new Asked(0, "no_holder", "nobody near the computer to publish as");
        EntityPlayerMP holder = author instanceof EntityPlayerMP mp ? mp : null;
        int number = -1;
        for (int n : carried.carriedBy(author.getUniqueID())) {
            if (holder != null && mayAsk(n, holder)) {
                number = n;
                break;
            }
        }
        if (number < 0)
            return new Asked(0, "no_holder", "the player near the computer has no phone on to confirm with");
        if (store.reachNow(card.number(), author.getUniqueID()) == null) return Asked.no("no_mirror");
        return ask(card, number, holder, files, author.getCommandSenderName(), true);
    }

    /** Null when a package may be offered, else what's wrong with it. */
    private String offerable(AppPackage files) {
        String why = files.malformed();
        if (why == null) why = AppLimits.of(t)
            .misfit(files);
        if (why == null) why = AppManifest.problem(files.main());
        return why;
    }

    private boolean mayAsk(int number, EntityPlayerMP holder) {
        var stack = new PhoneHandle.CarriedPhone(number).stack(holder);
        return stack != null && ItemCarriedPhone.working(stack);
    }

    /** Puts the question on the phone: one at a time, so a computer can't bury the holder in them. */
    private Asked ask(BecomCard card, int number, EntityPlayerMP holder, AppPackage files, String author,
        boolean publish) {
        Offer pending = offer(number);
        if (pending != null) return new Asked(0, "busy", "the phone is already deciding on an app");
        AppManifest manifest = AppManifest.parse(files.main());
        String where = BlockPos.toString(card.pos());
        Offer offer = new Offer(
            ++offerIds,
            card.number(),
            files,
            manifest,
            author,
            where,
            clock.ticks() + t.appOfferSeconds() * AppClock.TICKS_PER_SECOND,
            publish);
        offers.put(number, offer);
        clock.changed();
        holder.addChatComponentMessage(
            new ChatComponentTranslation(
                publish ? "becom.apps.publish_asked" : "becom.apps.offered",
                manifest.name(),
                manifest.version(),
                where));
        return new Asked(offer.id(), null, null);
    }

    private String authorNear(BecomCard card) {
        EntityPlayer player = nearestPlayer(card);
        return player == null ? null : player.getCommandSenderName();
    }

    private EntityPlayer nearestPlayer(BecomCard card) {
        World world = card.world();
        if (world == null) return null;
        EntityPlayer best = null;
        double bestDistance = (double) t.appAuthorReach() * t.appAuthorReach();
        for (Object o : world.playerEntities) {
            if (!(o instanceof EntityPlayer player) || player instanceof FakePlayer) continue;
            double d = player.getDistanceSq(card.x(), card.y(), card.z());
            if (d <= bestDistance) {
                best = player;
                bestDistance = d;
            }
        }
        return best;
    }

    /** Forgets the questions nobody answered in time; their computers hear so. */
    void expire() {
        long ticks = clock.ticks();
        for (var it = offers.entrySet()
            .iterator(); it.hasNext();) {
            Map.Entry<Integer, Offer> entry = it.next();
            if (entry.getValue()
                .until() >= ticks) continue;
            it.remove();
            tell(entry.getValue(), entry.getKey(), "timeout", null);
            clock.changed();
        }
    }

    void clear() {
        offers.clear();
    }
}
