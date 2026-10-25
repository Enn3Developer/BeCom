package com.enn3developer.becom.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;

import com.enn3developer.becom.apps.AppHost;
import com.enn3developer.becom.apps.Offers;
import com.enn3developer.becom.gui.AppsView;
import com.enn3developer.becom.gui.PhoneView;
import com.enn3developer.becom.item.ItemCarriedPhone;
import com.enn3developer.becom.item.ItemMePhone;
import com.enn3developer.becom.logic.PhoneNumbers;
import com.enn3developer.becom.logic.RateLimiter;
import com.enn3developer.becom.logic.SignalLevel;
import com.enn3developer.becom.logic.app.AppManifest;
import com.enn3developer.becom.logic.app.AppStore;
import com.enn3developer.becom.logic.app.PhoneApps;
import com.enn3developer.becom.logic.call.Call;
import com.enn3developer.becom.logic.net.CallGraph;
import com.enn3developer.becom.logic.net.NetNode;
import com.enn3developer.becom.logic.net.NetworkModel;
import com.enn3developer.becom.logic.phone.PhoneRecord;
import com.enn3developer.becom.logic.phone.PhoneRegistry;

/**
 * What the phone screen may do, checked on the server. Every action re-checks that the
 * player can use the phone, at a Telephone or a Videophone or carrying the phone, and is allowed to do it, whatever
 * their client sent.
 */
public final class PhoneScreenActions {

    private PhoneScreenActions() {}

    public static PhoneView view(EntityPlayer player, PhoneHandle handle) {
        BeComServer becom = BeComServer.get();
        int number = handle.number();
        // A phone the player can't use shows nothing: one renumbered in their hands as a copy was another's, and its
        // calls are private.
        if (becom == null || number < 0 || !handle.usableBy(player)) return PhoneView.EMPTY;
        PhoneRecord record = becom.phones.record(number);
        if (record == null) return PhoneView.EMPTY;
        boolean manage = Ownership.mayManage(player, record.owner());
        boolean owns = player.getUniqueID()
            .equals(record.owner());
        Call call = becom.calls.book()
            .callOfPhone(number);
        Call.Leg own = call == null ? null : call.legOf(number);
        // Calls are private to the people in them: anyone else at a Telephone or a Videophone in a
        // call sees only that it's in use.
        boolean outsider = own != null && own.state() == Call.Leg.State.ACTIVE
            && !call.participants()
                .contains(player.getUniqueID());
        PhoneView.State state;
        List<PhoneView.Member> members = new ArrayList<>();
        if (outsider) {
            state = PhoneView.State.IN_USE;
        } else if (own != null && own.state() == Call.Leg.State.RINGING) {
            // A ringing phone shows who calls, as its notice does, and none of the rest of the call.
            state = PhoneView.State.RINGING_IN;
            Call.Leg ringer = call.legOf(own.invitedBy());
            if (ringer == null && !call.activeLegs()
                .isEmpty())
                ringer = call.activeLegs()
                    .get(0);
            if (ringer != null) {
                members.add(new PhoneView.Member(ringer.phone(), nameOn(becom, ringer), SignalLevel.NONE, false));
            }
        } else if (own != null) {
            state = call.state() == Call.State.RINGING ? PhoneView.State.RINGING_OUT : PhoneView.State.CONNECTED;
            for (Call.Leg leg : call.legs()) {
                if (leg == own || leg.state() == Call.Leg.State.LEFT) continue;
                boolean talking = own.state() == Call.Leg.State.ACTIVE && leg.state() == Call.Leg.State.ACTIVE;
                SignalLevel level = talking ? call.level(leg, own) : SignalLevel.NONE;
                if (leg.speakerphone() && !leg.players()
                    .isEmpty()) {
                    // Everyone in a Videophone's room is in the call, each by name.
                    String owner = becom.phones.name(leg.phone());
                    for (UUID inRoom : leg.players()) {
                        members.add(new PhoneView.Member(leg.phone(), becom.calls.nameOf(inRoom, owner), level, false));
                    }
                    continue;
                }
                members.add(
                    new PhoneView.Member(
                        leg.phone(),
                        nameOn(becom, leg),
                        level,
                        leg.state() == Call.Leg.State.RINGING));
            }
        } else if (handle instanceof PhoneHandle.Telephone) {
            UUID holder = becom.calls.holderOf(number);
            state = holder == null ? PhoneView.State.IDLE
                : holder.equals(player.getUniqueID()) ? PhoneView.State.OFF_HOOK : PhoneView.State.IN_USE;
        } else {
            state = PhoneView.State.IDLE;
        }
        PhoneView.Member first = members.isEmpty() ? null : members.get(0);
        // A carried phone's contacts, history and blocked list are its apps' (docs/app-api.md §9.1).
        boolean carried = handle instanceof PhoneHandle.CarriedPhone;
        List<PhoneView.Contact> contacts = new ArrayList<>();
        if (!carried) for (PhoneRegistry.Contact contact : becom.phones.registry()
            .contacts(player.getUniqueID(), number, becom.calls.reachableFrom(number))) {
                PhoneRecord other = becom.phones.record(contact.number());
                contacts.add(
                    new PhoneView.Contact(
                        contact.number(),
                        contact.ownerName(),
                        other == null ? 0
                            : other.kind()
                                .ordinal()));
            }
        // Calls are private to the people in them: a phone's history is for its owner and their team.
        List<PhoneView.Recent> recent = new ArrayList<>();
        if (manage && !carried) {
            for (PhoneRecord.HistoryEntry entry : record.history()) {
                recent
                    .add(new PhoneView.Recent(entry.time(), entry.otherNumber(), entry.otherName(), entry.direction()));
            }
        }
        List<PhoneView.Blocked> blocked = new ArrayList<>();
        if (manage && !carried) {
            for (Map.Entry<UUID, String> entry : record.blocked()
                .entrySet()) blocked.add(new PhoneView.Blocked(entry.getKey(), entry.getValue()));
        }
        ItemStack stack = handle instanceof PhoneHandle.CarriedPhone phone ? phone.stack(player) : null;
        boolean offline = handle instanceof PhoneHandle.Videophone && !becom.calls.videophoneWorking(number);
        return new PhoneView(
            number,
            record.ownerName(),
            manage,
            state,
            first == null ? "" : first.name(),
            first == null ? -1 : first.number(),
            record.doNotDisturb(),
            record.hidden(),
            contacts,
            recent,
            blocked,
            carried,
            stack != null && ItemCarriedPhone.on(stack),
            carried ? becom.carried.serviceOf(number)
                .level() : SignalLevel.NONE,
            members,
            offline,
            stack == null ? PhoneView.Battery.NONE
                : new PhoneView.Battery(
                    (long) ((ItemCarriedPhone) stack.getItem()).charge(stack),
                    (long) ((ItemCarriedPhone) stack.getItem()).maxCharge(stack)),
            carried ? viaOf(becom, number) : PhoneView.Via.NONE,
            carried ? appsOf(becom, number, manage, owns) : AppsView.NONE,
            new PhoneView.Phone(
                record.kind()
                    .ordinal(),
                stack == null ? "" : meNetwork(stack),
                stack != null && stack.getItem() instanceof ItemMePhone && inMeRange(becom, number),
                manage && !carried ? record.missedSeen() : 0,
                speedDialOf(record),
                handle instanceof PhoneHandle.Videophone ? becom.calls.hereAt(number) : 0,
                record.camera(),
                record.rooted()));
    }

    private static List<Integer> speedDialOf(PhoneRecord record) {
        List<Integer> keys = new ArrayList<>(PhoneRecord.SPEED_DIAL_KEYS);
        for (int i = 0; i < PhoneRecord.SPEED_DIAL_KEYS; i++) keys.add(record.speedDial(i));
        return keys;
    }

    /** Stores {@code target} on a desk phone's speed-dial key, or clears the key for 0; its owner and team only. */
    public static void setSpeedDial(EntityPlayer player, PhoneHandle handle, int key, int target) {
        if (handle instanceof PhoneHandle.CarriedPhone) return;
        PhoneRecord record = managed(player, handle);
        if (record == null || key < 0 || key >= PhoneRecord.SPEED_DIAL_KEYS) return;
        if (target != 0 && !PhoneNumbers.isValid(target)) return;
        record.setSpeedDial(key, target);
        BeComServer.get().phones.registry()
            .changed();
    }

    /** A Videophone's Camera key: whether its calls start as video calls; its owner and team only. */
    public static void setVideophoneCamera(EntityPlayer player, PhoneHandle handle, boolean on) {
        if (!(handle instanceof PhoneHandle.Videophone)) return;
        PhoneRecord record = managed(player, handle);
        if (record == null) return;
        record.setCamera(on);
        BeComServer.get().phones.registry()
            .changed();
    }

    /** {@code player} looked at the phone's missed calls: they aren't new any more. */
    public static void missedSeen(EntityPlayer player, PhoneHandle handle) {
        BeComServer becom = BeComServer.get();
        if (becom == null || !handle.usableBy(player)) return;
        PhoneRecord record = becom.phones.record(handle.number());
        if (record == null || !Ownership.mayManage(player, record.owner()) || !record.seeMissed()) return;
        becom.phones.registry()
            .changed();
    }

    /** Whether a carried phone's service comes in through its ME network: an ME Phone in its wireless range. */
    public static boolean inMeRange(BeComServer becom, int number) {
        for (CallGraph.Entry entry : becom.carried.serviceOf(number)
            .entries()) if (entry.vertex() instanceof CallGraph.MeVertex) return true;
        return false;
    }

    private record CachedApps(long version, boolean manage, boolean owns, AppsView view) {}

    // Each open phone's apps view, built again only when the apps' version moves: the view is asked for every tick,
    // and building it measures and searches every app's source.
    private static final Map<Integer, CachedApps> APPS_VIEWS = new java.util.LinkedHashMap<>(16, 0.75f, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, CachedApps> eldest) {
            return size() > 64;
        }
    };

    /**
     * A carried phone's apps: installed, the open one, a computer's question, the home cards and the store. Whoever
     * holds it has the system's apps, which mind who holds the phone themselves; its owner and their team have the
     * rest, and its notifications; its owner alone the questions that are theirs.
     */
    private static AppsView appsOf(BeComServer becom, int number, boolean manage, boolean owns) {
        long version = becom.apps.version();
        CachedApps cached = APPS_VIEWS.get(number);
        AppsView view;
        if (cached != null && cached.version() == version && cached.manage() == manage && cached.owns() == owns)
            view = cached.view();
        else {
            view = buildApps(becom, number, manage, owns);
            APPS_VIEWS.put(number, new CachedApps(version, manage, owns, view));
        }
        // The store pages its apps were shown change with each query, not with the apps' version: put in each time.
        List<AppsView.Icon> icons = new ArrayList<>();
        for (AppStore.Entry e : becom.apps.host.shownInStore(number)) icons.add(
            new AppsView.Icon(
                e.id(),
                e.manifest()
                    .accent(),
                e.icon()));
        return view.shown(icons);
    }

    private static AppsView buildApps(BeComServer becom, int number, boolean manage, boolean owns) {
        AppHost apps = becom.apps.host;
        List<AppsView.App> installed = new ArrayList<>();
        for (PhoneApps.App app : apps.installed(number)) {
            AppManifest m = app.manifest();
            boolean system = app.origin()
                .system();
            if (!manage && !system) continue;
            installed.add(
                new AppsView.App(
                    m.id(),
                    m.name(),
                    m.accent(),
                    m.icon(),
                    app.java(),
                    apps.missing(app),
                    system,
                    manage ? apps.unread(number, m.id()) : 0));
        }
        AppHost.Screen screen = apps.screen(number);
        AppHost.Question question = apps.question(number);
        AppsView.Screen shown = screen == null
            ? new AppsView.Screen("", AppsView.State.NONE, "", null, 0, 0, AppsView.Question.NONE, apps.brought(number))
            : new AppsView.Screen(
                screen.id(),
                AppsView.State.valueOf(
                    screen.state()
                        .name()),
                screen.error(),
                screen.page(),
                screen.rev(),
                apps.lastData(number, screen.id()),
                question == null ? AppsView.Question.NONE
                    : new AppsView.Question(question.id(), question.title(), question.text()),
                apps.brought(number));
        Offers offers = becom.apps.offers;
        Offers.Offer offer = manage ? offers.shown(number, owns) : null;
        AppManifest m = offer == null ? null : offer.manifest();
        AppsView.Offer offered = offer == null ? AppsView.Offer.NONE
            : new AppsView.Offer(
                offer.id(),
                AppsView.Kind.valueOf(
                    offer.kind()
                        .name()),
                m == null ? "" : m.name(),
                m == null ? "" : m.version(),
                offer.author(),
                offer.where(),
                offers.size(offer),
                m == null ? 0 : m.uses(),
                m == null ? 0 : m.accent(),
                m == null ? "" : m.icon(),
                offers.grantable(number, offer, owns),
                offers.granted(number, offer, owns));
        List<AppsView.Card> cards = new ArrayList<>();
        if (manage) for (com.enn3developer.becom.logic.app.Notices.Notice notice : apps.cards(number)) {
            PhoneApps.App app = apps.app(number, notice.app());
            if (app != null) cards.add(
                new AppsView.Card(
                    app.id(),
                    app.manifest()
                        .name(),
                    app.manifest()
                        .accent(),
                    app.manifest()
                        .icon(),
                    notice.key(),
                    notice.title(),
                    notice.text()));
        }
        return new AppsView(installed, shown, offered, cards, List.of());
    }

    /** An ME Phone's network's name, empty for none or another phone. */
    public static String meNetwork(ItemStack stack) {
        return stack.getItem() instanceof ItemMePhone me ? me.networkName(stack) : "";
    }

    /** What a carried phone's service comes through: the way in with the best SNR. */
    public static PhoneView.Via viaOf(BeComServer becom, int number) {
        CallGraph.Entry best = null;
        for (CallGraph.Entry entry : becom.carried.serviceOf(number)
            .entries()) if (best == null || entry.snr() > best.snr()) best = entry;
        if (best == null) return PhoneView.Via.NONE;
        if (best.vertex() instanceof CallGraph.SkyVertex) return new PhoneView.Via(PhoneView.Via.Kind.SATELLITES, 0);
        if (best.vertex() instanceof CallGraph.MeVertex) return new PhoneView.Via(PhoneView.Via.Kind.ME_NETWORK, 0);
        if (best.vertex() instanceof CallGraph.NodeVertex node) {
            NetworkModel model = becom.network.model(node.dimension());
            NetNode antenna = model == null ? null : model.node(node.pos());
            return new PhoneView.Via(
                PhoneView.Via.Kind.ANTENNA,
                antenna == null ? 0
                    : antenna.kind()
                        .antennaTier());
        }
        return PhoneView.Via.NONE;
    }

    /**
     * Who the screen names on a phone of the call: the player on it once there is one (the caller, or whoever
     * answered), as the call history does; the phone's owner while it still rings.
     */
    public static String nameOn(BeComServer becom, Call.Leg leg) {
        String owner = becom.phones.name(leg.phone());
        return leg.player() != null ? becom.calls.nameOf(leg.player(), owner) : owner;
    }

    /**
     * Dials {@code target} from a desk phone: from a Telephone, taking its handset if needed; from a Videophone, or
     * adds it to the call. A carried phone's calls are its call app's (docs/app-api.md §9.3).
     */
    public static void dial(EntityPlayer player, PhoneHandle handle, int target) {
        BeComServer becom = BeComServer.get();
        if (becom == null || !(player instanceof EntityPlayerMP mp) || !handle.usableBy(player)) return;
        if (!PhoneNumbers.isValid(target)) return;
        if (handle instanceof PhoneHandle.Videophone) {
            becom.calls.dialVideophone(mp, handle.number(), target);
            return;
        }
        if (handle instanceof PhoneHandle.Telephone telephone) {
            Integer held = becom.calls.handsetOf(player.getUniqueID());
            if (held == null) {
                if (becom.calls.takeHandset(mp, telephone.tile()) != CallService.Pickup.TAKEN) return;
            } else if (held != handle.number()) {
                return;
            }
            becom.calls.dial(mp, handle.number(), target);
        }
    }

    /**
     * Picks up a desk phone: answers a ringing Videophone, or takes a Telephone's handset, answering it if it rings.
     */
    public static void pickUp(EntityPlayer player, PhoneHandle handle) {
        BeComServer becom = BeComServer.get();
        if (becom == null || !(player instanceof EntityPlayerMP mp) || !handle.usableBy(player)) return;
        if (handle instanceof PhoneHandle.Videophone) {
            becom.calls.answerVideophone(mp, handle.number());
            return;
        }
        if (handle instanceof PhoneHandle.Telephone telephone) becom.calls.takeHandset(mp, telephone.tile());
    }

    /** Hangs up a desk phone: puts a Telephone's handset back, or ends a Videophone's call or turns down its ring. */
    public static void hangUp(EntityPlayer player, PhoneHandle handle) {
        BeComServer becom = BeComServer.get();
        if (becom == null || !(player instanceof EntityPlayerMP mp) || !handle.usableBy(player)) return;
        if (handle instanceof PhoneHandle.Videophone) {
            becom.calls.hangUpVideophone(mp, handle.number());
            return;
        }
        if (handle instanceof PhoneHandle.Telephone) {
            Integer held = becom.calls.handsetOf(player.getUniqueID());
            if (held != null && held == handle.number()) becom.calls.hangUpHandset(player.getUniqueID());
        }
    }

    /**
     * Switches a carried phone on or off: whoever carries it may, as with a walkie. It looks at the
     * player's phones again at once, so it shares the settings' rate limit.
     */
    public static void setPower(EntityPlayer player, PhoneHandle handle, boolean on) {
        BeComServer becom = BeComServer.get();
        if (becom == null || !(player instanceof EntityPlayerMP mp)
            || !(handle instanceof PhoneHandle.CarriedPhone phone)) return;
        ItemStack stack = phone.stack(player);
        if (stack == null || !mayChange(player)) return;
        ItemCarriedPhone.setOn(stack, on);
        player.inventory.markDirty();
        // Now, not at the next second: a phone switched off can't ring or stay in its call.
        becom.carried.refresh(mp);
    }

    // region Apps

    /**
     * The phone whose apps {@code player} may manage from this screen: a carried phone they carry and own, or whose
     * owner's team they're on; -1 otherwise.
     */
    private static int appPhone(EntityPlayer player, PhoneHandle handle) {
        BeComServer becom = BeComServer.get();
        if (becom == null || !(player instanceof EntityPlayerMP) || carriedStack(player, handle) == null) return -1;
        PhoneRecord record = becom.phones.record(handle.number());
        return record != null && Ownership.mayManage(player, record.owner()) ? handle.number() : -1;
    }

    /**
     * The phone whose app {@code id} {@code player} may use from this screen: one they may manage, or one they only
     * carry, for an app of the system's, which minds who holds the phone itself (docs/app-api.md §7); -1 otherwise.
     */
    private static int appPhone(EntityPlayer player, PhoneHandle handle, String id) {
        int number = appPhone(player, handle);
        if (number >= 0 || carriedStack(player, handle) == null || id == null) return number;
        PhoneApps.App app = BeComServer.get().apps.host.app(handle.number(), id);
        return app != null && app.origin()
            .system() ? handle.number() : -1;
    }

    /**
     * The phone whose app on screen {@code player} may use, as {@link #appPhone(EntityPlayer, PhoneHandle, String)}.
     */
    private static int onScreen(EntityPlayer player, PhoneHandle handle) {
        BeComServer becom = BeComServer.get();
        return becom == null ? -1 : appPhone(player, handle, becom.apps.host.foreground(handle.number()));
    }

    /** Opens app {@code id}, from its tile, or from its home card {@code notice}: empty for none. */
    public static void appOpen(EntityPlayer player, PhoneHandle handle, String id, String notice) {
        int number = appPhone(player, handle, id);
        if (number >= 0)
            BeComServer.get().apps.host.open((EntityPlayerMP) player, number, id, notice.isEmpty() ? null : notice);
    }

    public static void appClose(EntityPlayer player, PhoneHandle handle) {
        int number = onScreen(player, handle);
        if (number >= 0) BeComServer.get().apps.host.close(number);
    }

    public static void appEvent(EntityPlayer player, PhoneHandle handle, String id, String widget, String value) {
        int number = appPhone(player, handle, id);
        if (number >= 0) BeComServer.get().apps.host.event(number, id, widget, value);
    }

    public static void appBack(EntityPlayer player, PhoneHandle handle) {
        int number = onScreen(player, handle);
        if (number >= 0) BeComServer.get().apps.host.back(number);
    }

    public static void appKey(EntityPlayer player, PhoneHandle handle, String typed, int code, boolean shift) {
        int number = onScreen(player, handle);
        if (number >= 0) BeComServer.get().apps.host.key(number, typed, code, shift);
    }

    public static void appAnswer(EntityPlayer player, PhoneHandle handle, long id, boolean yes) {
        int number = onScreen(player, handle);
        if (number >= 0) BeComServer.get().apps.host.answer(number, id, yes);
    }

    public static void answerOffer(EntityPlayer player, PhoneHandle handle, long id, boolean accept, boolean team,
        int grants) {
        int number = appPhone(player, handle);
        if (number >= 0)
            BeComServer.get().apps.offers.answer((EntityPlayerMP) player, number, id, accept, team, grants);
    }

    // endregion

    private static ItemStack carriedStack(EntityPlayer player, PhoneHandle handle) {
        if (BeComServer.get() == null || !(handle instanceof PhoneHandle.CarriedPhone phone)) return null;
        return phone.stack(player);
    }

    // Settings and block-list changes are cheap one by one, but each recomputes contacts or the view: a client that
    // floods them only wastes the server's time. A person never needs more than this.
    private static final int SETTINGS_CHANGES_PER_MINUTE = 60;
    private static final RateLimiter<UUID> SETTINGS_CHANGES = new RateLimiter<>(SETTINGS_CHANGES_PER_MINUTE, 60_000);
    // Each phone screen opened finds every phone in reach for its contacts; nobody opens one faster than this.
    private static final int SCREEN_OPENS_PER_SECOND = 4;
    private static final RateLimiter<UUID> SCREEN_OPENS = new RateLimiter<>(SCREEN_OPENS_PER_SECOND, 1000);

    private static boolean mayChange(EntityPlayer player) {
        long now = System.nanoTime() / 1_000_000L;
        SETTINGS_CHANGES.sweep(now);
        return SETTINGS_CHANGES.tryAcquire(player.getUniqueID(), now);
    }

    /** Whether {@code player} may open a carried phone's screen now, from the item or the Phone key. */
    public static boolean mayOpenScreen(EntityPlayer player) {
        long now = System.nanoTime() / 1_000_000L;
        SCREEN_OPENS.sweep(now);
        return SCREEN_OPENS.tryAcquire(player.getUniqueID(), now);
    }

    /**
     * Switches {@code player}'s own camera during their call at a Videophone. Each switch re-plans every video call,
     * so it shares the settings' rate limit; a carried phone's cameras are its call app's.
     */
    public static void setFront(EntityPlayer player, PhoneHandle handle, boolean on) {
        BeComServer becom = BeComServer.get();
        if (becom == null || !(handle instanceof PhoneHandle.Videophone) || !handle.usableBy(player)) return;
        UUID id = player.getUniqueID();
        Call call = becom.calls.book()
            .callOf(id);
        Call.Leg own = call == null ? null : call.legOf(id);
        if (own == null || own.phone() != handle.number() || !mayChange(player)) return;
        becom.video.setFront(id, on);
    }

    private static PhoneRecord managed(EntityPlayer player, PhoneHandle handle) {
        BeComServer becom = BeComServer.get();
        if (becom == null || !handle.usableBy(player) || !mayChange(player)) return null;
        PhoneRecord record = becom.phones.record(handle.number());
        if (record == null || !Ownership.mayManage(player, record.owner())) return null;
        return record;
    }

    public static void setDoNotDisturb(EntityPlayer player, PhoneHandle handle, boolean on) {
        PhoneRecord record = managed(player, handle);
        if (record == null) return;
        record.setDoNotDisturb(on);
        BeComServer.get().phones.registry()
            .changed();
    }

    public static void setHidden(EntityPlayer player, PhoneHandle handle, boolean on) {
        PhoneRecord record = managed(player, handle);
        if (record == null) return;
        record.setHidden(on);
        BeComServer.get().phones.registry()
            .changed();
    }

    /** Blocks whoever the recent call at {@code time} with {@code number} recorded on the other end. */
    public static void blockRecent(EntityPlayer player, PhoneHandle handle, long time, int number) {
        PhoneRecord record = managed(player, handle);
        if (record == null) return;
        block(
            player,
            record,
            BeComServer.get().phones.registry()
                .recentTarget(record, time, number));
    }

    private static void block(EntityPlayer player, PhoneRecord record, PhoneRegistry.Blockable target) {
        if (target == null) return;
        if (!record.block(target.player(), target.name())) {
            player.addChatMessage(new ChatComponentTranslation("becom.phone.block_full", PhoneRecord.MAX_BLOCKED));
            return;
        }
        BeComServer.get().phones.registry()
            .changed();
    }

    public static void unblock(EntityPlayer player, PhoneHandle handle, UUID blocked) {
        PhoneRecord record = managed(player, handle);
        if (record == null) return;
        if (record.unblock(blocked)) BeComServer.get().phones.registry()
            .changed();
    }
}
