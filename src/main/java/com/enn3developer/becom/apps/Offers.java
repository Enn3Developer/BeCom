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
 * What computers ask of phones' holders (joining a computer to BeCom): to install an app, or to publish one to the
 * App Store under the holder's own name. One question at a time per phone, so a computer can't bury its holder in
 * them, and each runs out after a while.
 */
public final class Offers {

    /**
     * An app a computer offers a phone, waiting for its holder: to install, or, with {@code publish}, to put in the App
     * Store under the holder's own name. {@code id} ties the holder's answer to this offer and no later one.
     */
    public record Offer(long id, int computer, AppPackage files, AppManifest manifest, String author, String where,
        long until, boolean publish) {}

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
        BecomCard computer = computers.card(offer.computer());
        String signal = offer.publish() ? "becom_publish" : "becom_install";
        if (!accept || offer.until() < clock.ticks()) {
            if (computer != null) computer.signal(signal, number, "declined");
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
            if (computer != null) computer.signal(
                signal,
                number,
                published.name()
                    .toLowerCase(Locale.ROOT));
            return;
        }
        PhoneApps.Installed result = host
            .install(number, offer.files(), offer.author(), new PhoneApps.Origin(false, offer.where()));
        data.get()
            .markDirty();
        host.unload(
            number,
            offer.manifest()
                .id());
        Chat.tell(
            player,
            "becom.apps.installed." + result.name()
                .toLowerCase(Locale.ROOT),
            offer.manifest()
                .name(),
            t.appsPerPhone());
        if (computer != null) computer.signal(
            "becom_install",
            number,
            result.name()
                .toLowerCase(Locale.ROOT));
    }

    /** A computer offers an app to a phone; null once its holder is asked, else why not. */
    String offer(BecomCard card, int number, AppPackage files) {
        String why = offerable(files);
        if (why != null) return why;
        PhoneRecord record = phones.record(number);
        if (record == null || !record.kind()
            .carried()) return "not a carried phone";
        if (record.doNotDisturb()) return "do not disturb";
        EntityPlayerMP holder = host.holderOf(number);
        if (holder == null) return "nobody carries it";
        if (levels.levelOf(calls.width(card.number(), number)) == SignalLevel.NONE) return "no signal";
        String author = authorNear(card);
        return ask(card, number, holder, files, author == null ? "?" : author, false);
    }

    /**
     * A computer asks to publish an app to the App Store: the nearest player is asked on their phone, and it goes in
     * under their name only if they accept. Null once they're asked, else why not.
     */
    String publish(BecomCard card, AppPackage files) {
        String why = offerable(files);
        if (why != null) return why;
        EntityPlayer author = nearestPlayer(card);
        if (author == null) return "nobody near the computer to publish as";
        EntityPlayerMP holder = author instanceof EntityPlayerMP mp ? mp : null;
        int number = -1;
        for (int n : carried.carriedBy(author.getUniqueID())) {
            if (holder != null && mayAsk(n, holder)) {
                number = n;
                break;
            }
        }
        if (number < 0) return "the player near the computer has no phone on to confirm with";
        if (store.reachNow(card.number(), author.getUniqueID()) == null) return "no App Store mirror in reach";
        return ask(card, number, holder, files, author.getCommandSenderName(), true);
    }

    private String offerable(AppPackage files) {
        String why = files.malformed();
        if (why == null) why = AppLimits.of(t)
            .misfit(files);
        if (why == null && AppManifest.parse(files.main()) == null)
            why = "not an app: its main.lua needs a --@name line at the top";
        return why;
    }

    private boolean mayAsk(int number, EntityPlayerMP holder) {
        var stack = new PhoneHandle.CarriedPhone(number).stack(holder);
        return stack != null && ItemCarriedPhone.working(stack);
    }

    /** Puts the question on the phone: one at a time, so a computer can't bury the holder in them. */
    private String ask(BecomCard card, int number, EntityPlayerMP holder, AppPackage files, String author,
        boolean publish) {
        Offer pending = offer(number);
        if (pending != null) return "the phone is already deciding on an app";
        AppManifest manifest = AppManifest.parse(files.main());
        String where = BlockPos.toString(card.pos());
        offers.put(
            number,
            new Offer(
                ++offerIds,
                card.number(),
                files,
                manifest,
                author,
                where,
                clock.ticks() + t.appOfferSeconds() * AppClock.TICKS_PER_SECOND,
                publish));
        clock.changed();
        holder.addChatComponentMessage(
            new ChatComponentTranslation(
                publish ? "becom.apps.publish_asked" : "becom.apps.offered",
                manifest.name(),
                manifest.version(),
                where));
        return null;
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

    /** Forgets the questions nobody answered in time. */
    void expire() {
        long ticks = clock.ticks();
        if (offers.values()
            .removeIf(offer -> offer.until() < ticks)) clock.changed();
    }

    void clear() {
        offers.clear();
    }
}
