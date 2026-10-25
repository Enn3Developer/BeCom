package com.enn3developer.becom.apps;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.item.ItemCarriedPhone;
import com.enn3developer.becom.logic.Tunables;
import com.enn3developer.becom.logic.app.AppLogs;
import com.enn3developer.becom.logic.app.AppManifest;
import com.enn3developer.becom.logic.app.PhoneApps;
import com.enn3developer.becom.logic.app.Values;
import com.enn3developer.becom.logic.phone.BatteryUse;
import com.enn3developer.becom.server.CarriedPhones;

/**
 * {@code apps} (docs/app-api.md §6.8): the phone's other apps, as its Settings shows and switches them, their logs,
 * and the battery each one draws. Only the phone's owner and their team change them, as from its screen.
 */
final class AppsUse {

    private final Tunables t;
    private final CarriedPhones carried;
    private final AppHost host;
    private final Digests seen = new Digests();

    AppsUse(Tunables t, CarriedPhones carried, AppHost host) {
        this.t = t;
        this.carried = carried;
        this.host = host;
    }

    void snapshot(int number, Map<Object, Object> s, SystemUses.Holding h) {
        if (h.stack() != null) s.put("battery", batteryOf(number, h));
        // Which apps a phone has is its owner's business and their team's, as its Settings showed only them.
        if (!h.manages()) return;
        s.put("installed", Values.sequence(installedOf(number)));
        Map<Object, Object> logs = new LinkedHashMap<>();
        for (PhoneApps.App app : host.installed(number)) {
            List<Object> lines = new ArrayList<>();
            for (AppLogs.Line line : host.kept(number)
                .logs()
                .of(app.id())) {
                Map<Object, Object> l = new LinkedHashMap<>();
                l.put("time", line.time());
                l.put(
                    "level",
                    line.level()
                        .word());
                l.put("text", line.text());
                lines.add(l);
            }
            logs.put(app.id(), Values.sequence(lines));
        }
        s.put("logs", logs);
    }

    private List<Object> installedOf(int number) {
        List<Object> out = new ArrayList<>();
        long free = host.storageFree(number);
        long today = host.day();
        for (PhoneApps.App app : host.installed(number)) {
            AppManifest m = app.manifest();
            Map<Object, Object> a = new LinkedHashMap<>();
            a.put("id", app.id());
            a.put("name", m.name());
            a.put("version", m.version());
            a.put("author", app.author());
            a.put("about", m.about());
            a.put("accent", (long) m.accent());
            if (m.icon() != null) a.put("icon", m.icon());
            a.put("runtime", app.java() ? "java" : "lua");
            a.put(
                "origin",
                AppHost.system(app) ? "system"
                    : app.origin()
                        .store() ? "store" : "computer");
            a.put(
                "where",
                app.origin()
                    .where());
            List<Object> uses = new ArrayList<>();
            for (Use use : Use.VALUES) if (m.uses(use)) uses.add(use.word());
            a.put("uses", Values.sequence(uses));
            List<Object> allowed = new ArrayList<>();
            for (Use use : Use.VALUES) if (host.allowed(number, app)
                .contains(use)) allowed.add(use.word());
            a.put("allowed", Values.sequence(allowed));
            a.put("background", app.background());
            a.put("missing", host.missing(app));
            a.put("slow", host.slow(app));
            boolean ofToday = app.day() == today;
            a.put("woke", (long) (ofToday ? app.woke() : 0));
            a.put("eu", ofToday ? app.euToday() : 0L);
            a.put("size", (long) host.size(number, app));
            long files = host.storageUsed(number, app.id());
            a.put("files", files);
            a.put("room", files + free);
            out.add(a);
        }
        return out;
    }

    /** The battery's charge, how long it lasts, and what drew it today: by use, and the apps' by app. */
    private Map<Object, Object> batteryOf(int number, SystemUses.Holding h) {
        ItemCarriedPhone item = (ItemCarriedPhone) h.stack()
            .getItem();
        double charge = item.charge(h.stack());
        BatteryUse use = ItemCarriedPhone.use(h.stack());
        Map<Object, Object> b = new LinkedHashMap<>();
        b.put("charge", (long) charge);
        b.put("max", (long) item.maxCharge(h.stack()));
        b.put("standby", BatteryUse.minutesLeft(charge, t.phoneStandbyDrain()));
        b.put("call", BatteryUse.minutesLeft(charge, Math.max(t.phoneCallDrain(), t.phoneStandbyDrain())));
        b.put("charging", carried.charging(number));
        b.put("saving", carried.saving(number));
        int[] shares = use.shares();
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < shares.length && i < BatteryUse.Use.values().length; i++) order.add(i);
        order.sort((p, q) -> Integer.compare(shares[q], shares[p]));
        List<Object> uses = new ArrayList<>();
        for (int i : order) uses.add(
            share(
                BatteryUse.Use.byOrdinal(i)
                    .name()
                    .toLowerCase(Locale.ROOT),
                shares[i]));
        b.put("uses", Values.sequence(uses));
        b.put("apps", Values.sequence(appShares(number, use)));
        return b;
    }

    /** Each app's share of today's drain, most first: what it drew while awake, of all the phone drew today. */
    private List<Object> appShares(int number, BatteryUse use) {
        long total = 0;
        for (long eu : use.eu()) total += eu;
        List<Map<Object, Object>> shares = new ArrayList<>();
        if (total > 0) for (PhoneApps.App app : host.installed(number)) {
            if (app.day() != use.day() || app.euToday() <= 0) continue;
            shares.add(
                share(
                    app.manifest()
                        .name(),
                    (int) Math.round(100.0 * app.euToday() / total)));
        }
        shares.sort((a, b) -> Long.compare((Long) b.get("share"), (Long) a.get("share")));
        return new ArrayList<>(shares);
    }

    private static Map<Object, Object> share(String name, int share) {
        Map<Object, Object> s = new LinkedHashMap<>();
        s.put("name", name);
        s.put("share", (long) share);
        return s;
    }

    // region Effects

    void apply(AppEffects.Effect e, SystemUses.Holding h) {
        if (!e.allowed(Use.APPS)) return;
        if (!h.manages()) {
            e.fail("denied");
            return;
        }
        String id = e.args.get("id") instanceof String s ? s : "";
        PhoneApps.App app = host.app(e.number, id);
        if (app == null) {
            e.fail("no_such_app");
            return;
        }
        switch (e.name) {
            case "apps.allow" -> {
                Use use = e.args.get("use") instanceof String word ? Use.of(word) : null;
                if (use == null || !(e.args.get("on") instanceof Boolean on)) {
                    e.invalid("needs a use's word and on, true or false");
                    return;
                }
                // A root use is the phone's owner's to grant, on a rooted phone (docs/app-api.md §7.1).
                if (!app.manifest()
                    .uses(use) || use.root() && !(h.owns() && host.grants(e.number))) {
                    e.fail("denied");
                    return;
                }
                host.setAllowed(e.number, id, use, on);
                e.ok(null);
            }
            case "apps.background" -> {
                if (!(e.args.get("on") instanceof Boolean on)) {
                    e.invalid("needs on, true or false");
                    return;
                }
                if (!app.manifest()
                    .uses(Use.BACKGROUND)) {
                    e.fail("denied");
                    return;
                }
                host.setBackground(e.number, id, on);
                e.ok(null);
            }
            case "apps.uninstall" -> {
                // The system's stay (docs/app-api.md §9.1).
                if (host.uninstall(e.number, id)) e.ok(null);
                else e.fail("denied");
            }
            default -> e.unknown();
        }
    }

    // endregion

    /** A phone's apps with {@code apps} hear when another is installed, uninstalled, updated or switched. */
    void everySecond(int number, SystemUses.Holding h) {
        if (!host.anyAllowed(number, Use.APPS)) return;
        if (seen.changed(number, installedDigest(number))) host.tell(number, Use.APPS, AppHost.message("apps.changed"));
    }

    /** What apps.list() says that isn't a count of today's: those move as the apps run. */
    private List<Object> installedDigest(int number) {
        List<Object> out = new ArrayList<>();
        for (PhoneApps.App app : host.installed(number)) out.add(
            List.of(
                app.id(),
                app.manifest()
                    .version(),
                app.seq(),
                host.allowed(number, app)
                    .toString(),
                host.missing(app),
                host.slow(app)));
        return out;
    }

    void forget(int number) {
        seen.forget(number);
    }
}
