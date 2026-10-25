package com.enn3developer.becom.apps;

import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.logic.app.PhoneApps;
import com.enn3developer.becom.logic.phone.PhoneRecord;
import com.enn3developer.becom.server.Ownership;
import com.enn3developer.becom.server.PhoneHandle;
import com.enn3developer.becom.server.PhoneService;

/**
 * The system uses' services on the host (docs/app-api.md §6.8). Each namespace is a class of its own, which adds what
 * its queries answer to a round's snapshot, runs its effects and tells its apps what changed; this hands them the
 * round, the effect or the second, and owns what they share: who holds the phone now, and what they may do with it.
 */
final class SystemUses {

    /**
     * Who holds a phone now, null when nobody online does; its record; the stack they hold it as; whether they may
     * manage it, its owner or their team; and whether they own it. The holder's rights still apply, whatever the app
     * may (docs/app-api.md §7).
     */
    record Holding(EntityPlayerMP player, PhoneRecord record, ItemStack stack, boolean manages, boolean owns) {}

    private final AppHost host;
    private final PhoneService phones;
    final RadioUse radio;
    final PeopleUse people;
    final CallsUse calls;
    final SettingsUse settings;
    final AppsUse apps;
    final StoreUse store;
    final MeUse me;

    SystemUses(AppHost host, PhoneService phones, RadioUse radio, PeopleUse people, CallsUse calls,
        SettingsUse settings, AppsUse apps, StoreUse store, MeUse me) {
        this.host = host;
        this.phones = phones;
        this.radio = radio;
        this.people = people;
        this.calls = calls;
        this.settings = settings;
        this.apps = apps;
        this.store = store;
        this.me = me;
    }

    Holding holding(int number) {
        EntityPlayerMP player = host.holderOf(number);
        PhoneRecord record = phones.record(number);
        ItemStack stack = player == null ? null : new PhoneHandle.CarriedPhone(number).stack(player);
        boolean manages = player != null && record != null && Ownership.mayManage(player, record.owner());
        boolean owns = manages && player.getUniqueID()
            .equals(record.owner());
        return new Holding(player, record, stack, manages, owns);
    }

    /** Adds to a round's snapshot what the queries of {@code apps}, the round's, may read. */
    void snapshot(int number, Map<Object, Object> s, List<PhoneApps.App> apps) {
        Holding h = holding(number);
        radio.snapshot(number, s, h);
        if (any(number, apps, Use.CONTACTS)) people.contacts(number, s, h);
        if (any(number, apps, Use.HISTORY)) people.history(s, h);
        if (any(number, apps, Use.CALLS)) calls.snapshot(number, s, h);
        if (any(number, apps, Use.SETTINGS)) settings.snapshot(number, s, h);
        if (any(number, apps, Use.APPS)) this.apps.snapshot(number, s, h);
        if (any(number, apps, Use.ME)) me.snapshot(number, s, h, apps);
    }

    private boolean any(int number, List<PhoneApps.App> apps, Use use) {
        for (PhoneApps.App app : apps) if (host.allowed(number, app)
            .contains(use)) return true;
        return false;
    }

    /** Runs {@code e} when it's a system use's effect; false when it's none. */
    boolean apply(AppEffects.Effect e) {
        String namespace = e.name.substring(0, Math.max(0, e.name.indexOf('.')));
        switch (namespace) {
            case "history" -> people.apply(e, holding(e.number));
            case "calls" -> calls.apply(e, holding(e.number));
            case "settings" -> settings.apply(e, holding(e.number));
            case "apps" -> apps.apply(e, holding(e.number));
            case "store" -> store.apply(e, holding(e.number));
            case "me" -> me.apply(e, holding(e.number));
            default -> {
                return false;
            }
        }
        return true;
    }

    /** A phone's second: its apps hear what changed since the last, those of it they may. */
    void everySecond(int number, boolean awake) {
        Holding h = holding(number);
        people.everySecond(number, h, awake);
        settings.everySecond(number, h);
        apps.everySecond(number, h);
        store.everySecond(number);
        me.everySecond(number, h);
    }

    /** Forgets what it kept of a phone that's gone. */
    void forget(int number) {
        radio.forget(number);
        people.forget(number);
        calls.forget(number);
        settings.forget(number);
        apps.forget(number);
        store.forget(number);
        me.forget(number);
    }
}
