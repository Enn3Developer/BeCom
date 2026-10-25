package com.enn3developer.becom.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import com.enn3developer.becom.apps.AppHost;
import com.enn3developer.becom.apps.Offers;
import com.enn3developer.becom.gui.AppsView;
import com.enn3developer.becom.gui.PhoneView;
import com.enn3developer.becom.item.ItemCarriedPhone;
import com.enn3developer.becom.item.ItemMePhone;
import com.enn3developer.becom.logic.RateLimiter;
import com.enn3developer.becom.logic.app.AppManifest;
import com.enn3developer.becom.logic.app.AppStore;
import com.enn3developer.becom.logic.app.PhoneApps;
import com.enn3developer.becom.logic.call.Call;
import com.enn3developer.becom.logic.net.CallGraph;
import com.enn3developer.becom.logic.net.NetNode;
import com.enn3developer.becom.logic.net.NetworkModel;
import com.enn3developer.becom.logic.phone.PhoneRecord;

/**
 * What a carried phone's shell may do (docs/app-api.md §9.2), checked on the server. Every action re-checks that the
 * player still carries the phone and is allowed to do it, whatever their client sent. A Telephone's and a Videophone's
 * are {@link DeskPhoneScreenActions}'.
 */
public final class PhoneScreenActions {

    private PhoneScreenActions() {}

    public static PhoneView view(EntityPlayer player, PhoneHandle handle) {
        BeComServer becom = BeComServer.get();
        int number = handle.number();
        // A phone the player doesn't carry shows nothing: one renumbered in their hands as a copy was another's, and
        // its calls are private.
        if (becom == null || number < 0 || !(handle instanceof PhoneHandle.CarriedPhone phone)) return PhoneView.EMPTY;
        ItemStack stack = phone.stack(player);
        PhoneRecord record = becom.phones.record(number);
        if (stack == null || record == null) return PhoneView.EMPTY;
        boolean manage = Ownership.mayManage(player, record.owner());
        boolean owns = player.getUniqueID()
            .equals(record.owner());
        ItemCarriedPhone item = (ItemCarriedPhone) stack.getItem();
        boolean me = stack.getItem() instanceof ItemMePhone;
        return new PhoneView(
            number,
            ItemCarriedPhone.on(stack),
            callOf(becom, number, player),
            becom.carried.serviceOf(number)
                .level(),
            viaOf(becom, number),
            new PhoneView.Battery((long) item.charge(stack), (long) item.maxCharge(stack)),
            me,
            meNetwork(stack),
            me && inMeRange(becom, number),
            record.rooted(),
            appsOf(becom, number, manage, owns));
    }

    /**
     * The phone's call as its shell minds it: one ringing it, or one that's up. Calls are private to the people in
     * them: a holder who isn't in its call sees none.
     */
    private static PhoneView.Call callOf(BeComServer becom, int number, EntityPlayer player) {
        Call call = becom.calls.book()
            .callOfPhone(number);
        Call.Leg own = call == null ? null : call.legOf(number);
        if (own == null) return PhoneView.Call.NONE;
        if (own.state() == Call.Leg.State.RINGING) return PhoneView.Call.RINGING;
        if (own.state() == Call.Leg.State.ACTIVE && !call.participants()
            .contains(player.getUniqueID())) return PhoneView.Call.NONE;
        return call.state() == Call.State.RINGING ? PhoneView.Call.NONE : PhoneView.Call.UP;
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
    // floods them only wastes the server's time. A person never needs more than this. Desk phones share it.
    private static final int SETTINGS_CHANGES_PER_MINUTE = 60;
    private static final RateLimiter<UUID> SETTINGS_CHANGES = new RateLimiter<>(SETTINGS_CHANGES_PER_MINUTE, 60_000);
    // Each phone screen opened builds its apps' view, and opens the call app during a call: nobody opens one any
    // faster than this.
    private static final int SCREEN_OPENS_PER_SECOND = 4;
    private static final RateLimiter<UUID> SCREEN_OPENS = new RateLimiter<>(SCREEN_OPENS_PER_SECOND, 1000);

    static boolean mayChange(EntityPlayer player) {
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
}
