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
import com.enn3developer.becom.logic.app.java.JavaApp;
import com.enn3developer.becom.logic.app.java.JavaApps;
import com.enn3developer.becom.logic.net.BlockPos;
import com.enn3developer.becom.logic.phone.PhoneRecord;
import com.enn3developer.becom.quest.BeComQuests;
import com.enn3developer.becom.quest.QuestTask;
import com.enn3developer.becom.server.CallService;
import com.enn3developer.becom.server.CarriedPhones;
import com.enn3developer.becom.server.PhoneHandle;
import com.enn3developer.becom.server.PhoneService;

/**
 * What computers ask of phones' holders (docs/app-api.md §11): to install an app, to publish one to the App Store
 * under the holder's own name, and of a phone's owner, to root or unroot it, or to install a mod's app on it rooted
 * (§7.1). One question at a time per phone, so a computer can't bury its holder in them, and each runs out after a
 * while. The computer hears how it ended by the request's id: {@code accepted}, {@code declined}, {@code timeout},
 * {@code denied}, {@code invalid} or {@code full}, with what's wrong when there's more to say.
 */
public final class Offers {

    /** What a computer asks: the last three are the phone's owner's to answer (docs/app-api.md §7.1). */
    public enum Kind {

        INSTALL,
        PUBLISH,
        ROOT,
        UNROOT,
        ROOT_INSTALL;

        public boolean owners() {
            return this == ROOT || this == UNROOT || this == ROOT_INSTALL;
        }

        /** Whether it installs an app: a Lua app's package, or a mod's app on a rooted phone. */
        public boolean installs() {
            return this == INSTALL || this == ROOT_INSTALL;
        }
    }

    /**
     * What a computer asks a phone, waiting for its holder: an app to install or to put in the App Store under the
     * holder's own name, with its {@code files} (a mod's app has none) and {@code manifest}; or, with neither, to
     * root or unroot the phone. {@code id} ties the holder's answer to this question and no later one, and is the
     * request id the computer's answer names.
     */
    public record Offer(long id, Kind kind, int computer, AppPackage files, AppManifest manifest, String author,
        String where, long until) {}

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
    private final JavaApps registry;
    private final AppClock clock;
    private final Supplier<AppsSavedData> data;

    private final Map<Integer, Offer> offers = new HashMap<>();
    private long offerIds;

    Offers(Tunables t, PhoneService phones, CarriedPhones carried, CallService calls, Computers computers,
        StoreService store, AppHost host, JavaApps registry, AppClock clock, Supplier<AppsSavedData> data) {
        this.t = t;
        this.levels = t.levelScale();
        this.phones = phones;
        this.carried = carried;
        this.calls = calls;
        this.computers = computers;
        this.store = store;
        this.host = host;
        this.registry = registry;
        this.clock = clock;
        this.data = data;
    }

    /** The question waiting on phone {@code number}, or null. */
    public Offer offer(int number) {
        Offer offer = offers.get(number);
        return offer == null || offer.until() < clock.ticks() ? null : offer;
    }

    /** The question phone {@code number}'s holder sees, or null: the owner's ones only for its owner, {@code owns}. */
    public Offer shown(int number, boolean owns) {
        Offer offer = offer(number);
        return offer == null || offer.kind()
            .owners() && !owns ? null : offer;
    }

    /**
     * The root uses an install asks for that its holder's answer grants (docs/app-api.md §7.1): on a rooted phone that
     * may have them, its owner's to give, {@code owns}; none otherwise.
     */
    public int grantable(int number, Offer offer, boolean owns) {
        return owns && offer.kind()
            .installs() && host.grants(number) ? PhoneApps.rootUses(offer.manifest()) : 0;
    }

    /** Of those, the ones its app installed now has, which an update's switches start at. */
    public int granted(int number, Offer offer, boolean owns) {
        int asked = grantable(number, offer, owns);
        PhoneApps.App app = asked == 0 ? null
            : host.app(
                number,
                offer.manifest()
                    .id());
        return app == null ? 0 : asked & ~app.denied();
    }

    /** The bytes the app offered takes of the phone's disk: a Lua app its package's, a mod's {@code javaAppKB}. */
    public int size(Offer offer) {
        return offer.kind() == Kind.ROOT_INSTALL ? AppLimits.of(t)
            .javaAppBytes()
            : offer.files()
                .size();
    }

    /**
     * The holder answered a computer's question: the one shown as {@code id}, which may have run out since. Accepting
     * an install grants its root uses in {@code grants}, as far as the holder may.
     */
    public void answer(EntityPlayerMP player, int number, long id, boolean accept, boolean team, int grants) {
        Offer offer = offers.get(number);
        if (offer == null || offer.id() != id) return;
        offers.remove(number);
        clock.changed();
        if (offer.until() < clock.ticks()) {
            tell(offer, number, "timeout", null);
            return;
        }
        PhoneRecord record = phones.record(number);
        boolean owns = record != null && player.getUniqueID()
            .equals(record.owner());
        if (offer.kind()
            .owners() && !owns) {
            tell(offer, number, "denied", "only the phone's owner can answer this");
            return;
        }
        if (!accept) {
            tell(offer, number, "declined", null);
            return;
        }
        switch (offer.kind()) {
            case PUBLISH -> publish(player, number, offer, team);
            case ROOT, UNROOT -> {
                boolean root = offer.kind() == Kind.ROOT;
                host.root(number, root);
                Chat.tell(player, root ? "becom.apps.rooted" : "becom.apps.unrooted", number);
                if (root) BeComQuests.complete(QuestTask.PHONE_ROOT, java.util.List.of(player.getUniqueID()));
                tell(offer, number, "accepted", null);
            }
            case INSTALL, ROOT_INSTALL -> install(player, number, offer, owns, grants);
        }
    }

    private void publish(EntityPlayerMP player, int number, Offer offer, boolean team) {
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
    }

    /**
     * Installs what was offered, a Lua app or a mod's. Its root uses are its phone's owner's to grant, {@code owns}:
     * those of them in {@code grants} it has, the rest it hasn't; anyone else's answer leaves them as they were.
     */
    private void install(EntityPlayerMP player, int number, Offer offer, boolean owns, int grants) {
        PhoneApps.Origin origin = PhoneApps.Origin.computer(offer.where());
        JavaApp code = offer.kind() == Kind.ROOT_INSTALL ? registry.get(
            offer.manifest()
                .id())
            : null;
        PhoneApps.Installed result = code != null
            ? host.install(number, code.asManifest(), code.mod(), code.modName(), origin)
            : host.install(number, offer.files(), offer.author(), origin);
        int asked = grantable(number, offer, owns);
        if (result == PhoneApps.Installed.NEW || result == PhoneApps.Installed.UPDATED) host.grant(
            number,
            offer.manifest()
                .id(),
            asked,
            grants & asked);
        Chat.tell(
            player,
            "becom.apps.installed." + result.name()
                .toLowerCase(Locale.ROOT),
            offer.manifest()
                .name(),
            t.appsPerPhone());
        switch (result) {
            case NEW, UPDATED -> {
                BeComQuests.complete(QuestTask.APP_INSTALL, java.util.List.of(player.getUniqueID()));
                tell(offer, number, "accepted", null);
            }
            case FULL -> tell(offer, number, "full", "the phone has no room for it");
            case OTHER_AUTHOR -> tell(offer, number, "denied", "an app with this id by someone else is installed");
            case RESERVED -> tell(offer, number, "denied", "a mod's app has this id");
            case NOT_AN_APP, TOO_BIG -> tell(offer, number, "invalid", offerable(offer.files()));
        }
    }

    /** Tells the computer that asked how its question ended, by its request id. */
    private void tell(Offer offer, int number, String result, String detail) {
        BecomCard computer = computers.card(offer.computer());
        if (computer == null) return;
        switch (offer.kind()) {
            case PUBLISH -> computer.signal("becom_publish", offer.id(), result, detail);
            case ROOT, UNROOT -> computer.signal("becom_root", offer.id(), number, result);
            case INSTALL, ROOT_INSTALL -> computer.signal("becom_install", offer.id(), number, result, detail);
        }
    }

    /** A computer offers an app to a phone: the request's id once its holder is asked, else why not. */
    Asked offer(BecomCard card, int number, AppPackage files) {
        String why = offerable(files);
        if (why != null) return new Asked(0, "invalid", why);
        EntityPlayerMP holder = host.holderOf(number);
        Asked no = unaskable(card, number, holder);
        if (no != null) return no;
        String author = authorNear(card);
        return ask(
            card,
            number,
            holder,
            Kind.INSTALL,
            files,
            AppManifest.parse(files.main()),
            author == null ? "?" : author);
    }

    /**
     * A computer asks to root phone {@code number}, or with {@code root} false to unroot it, which wipes it: its owner
     * confirms on it (docs/app-api.md §7.1). Unrooting is always allowed, whatever {@code allowRoot} says. The
     * request's id once they're asked, else why not.
     */
    Asked root(BecomCard card, int number, boolean root) {
        if (root && !t.allowRoot()) return new Asked(0, "denied", "this server doesn't let phones be rooted");
        EntityPlayerMP holder = host.holderOf(number);
        Asked no = ownerAskable(card, number, holder);
        if (no != null) return no;
        if (host.rooted(number) == root)
            return new Asked(0, "invalid", root ? "the phone is rooted already" : "the phone isn't rooted");
        return ask(card, number, holder, root ? Kind.ROOT : Kind.UNROOT, AppPackage.EMPTY, null, "");
    }

    /**
     * A computer asks to install mod app {@code id}, any registered one, BeCom's own included, on rooted phone
     * {@code number}: its owner confirms, and grants it its root uses there (docs/app-api.md §7.1).
     */
    Asked rootInstall(BecomCard card, int number, String id) {
        JavaApp code = registry.get(id);
        if (code == null) return new Asked(0, "invalid", "no mod's app is called " + id);
        EntityPlayerMP holder = host.holderOf(number);
        Asked no = ownerAskable(card, number, holder);
        if (no != null) return no;
        if (!host.rooted(number)) return new Asked(0, "denied", "the phone isn't rooted");
        return ask(card, number, holder, Kind.ROOT_INSTALL, AppPackage.EMPTY, code.asManifest(), code.modName());
    }

    /**
     * Why phone {@code number}'s holder, {@code holder}, can't be asked anything from {@code card}'s computer; null
     * when they can.
     */
    private Asked unaskable(BecomCard card, int number, EntityPlayerMP holder) {
        PhoneRecord record = phones.record(number);
        if (record == null) return Asked.no("no_such_number");
        if (!record.kind()
            .carried()) return Asked.no("unreachable");
        if (record.doNotDisturb()) return Asked.no("denied");
        if (holder == null) return Asked.no("no_holder");
        if (levels.levelOf(calls.width(card.number(), number)) == SignalLevel.NONE) return Asked.no("no_signal");
        return null;
    }

    /** As {@link #unaskable}, for a question only the phone's owner answers: they must be the one holding it. */
    private Asked ownerAskable(BecomCard card, int number, EntityPlayerMP holder) {
        Asked no = unaskable(card, number, holder);
        if (no != null) return no;
        if (!holder.getUniqueID()
            .equals(
                phones.record(number)
                    .owner()))
            return new Asked(0, "denied", "only the phone's owner can answer this, and someone else holds it");
        return null;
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
        return ask(
            card,
            number,
            holder,
            Kind.PUBLISH,
            files,
            AppManifest.parse(files.main()),
            author.getCommandSenderName());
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

    /**
     * Puts the question on the phone: one at a time, so a computer can't bury the holder in them. {@code manifest} is
     * the app's, null for a root or an unroot.
     */
    private Asked ask(BecomCard card, int number, EntityPlayerMP holder, Kind kind, AppPackage files,
        AppManifest manifest, String author) {
        Offer pending = offer(number);
        if (pending != null) return new Asked(0, "busy", "the phone is already deciding on something");
        String where = BlockPos.toString(card.pos());
        Offer offer = new Offer(
            ++offerIds,
            kind,
            card.number(),
            files,
            manifest,
            author,
            where,
            clock.ticks() + t.appOfferSeconds() * AppClock.TICKS_PER_SECOND);
        offers.put(number, offer);
        clock.changed();
        holder.addChatComponentMessage(switch (kind) {
            case INSTALL, ROOT_INSTALL -> new ChatComponentTranslation(
                "becom.apps.offered",
                manifest.name(),
                manifest.version(),
                where);
            case PUBLISH -> new ChatComponentTranslation(
                "becom.apps.publish_asked",
                manifest.name(),
                manifest.version(),
                where);
            case ROOT -> new ChatComponentTranslation("becom.apps.root_asked", where);
            case UNROOT -> new ChatComponentTranslation("becom.apps.unroot_asked", where);
        });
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
