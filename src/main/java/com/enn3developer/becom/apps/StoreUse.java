package com.enn3developer.becom.apps;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.logic.app.AppManifest;
import com.enn3developer.becom.logic.app.AppStore;
import com.enn3developer.becom.logic.app.PhoneApps;
import com.enn3developer.becom.logic.app.Values;

/**
 * {@code store} (docs/app-api.md §6.8): the App Store, as the phone's owner and their team browse, install from and
 * report to it. Its apps with {@code store} hear how a download goes, a second at a time.
 */
final class StoreUse {

    private final AppHost host;
    private StoreService store;
    // What each phone's apps last heard of its download: its app and how far, in whole percent.
    private final Map<Integer, String> heard = new HashMap<>();
    // The apps of the page each phone's apps were last shown: their pages name them, and the phone draws their icons.
    private final Map<Integer, List<AppStore.Entry>> shown = new HashMap<>();

    StoreUse(AppHost host) {
        this.host = host;
    }

    void setStore(StoreService store) {
        this.store = store;
    }

    void apply(AppEffects.Effect e, SystemUses.Holding h) {
        if (!e.allowed(Use.STORE)) return;
        if (!h.manages()) {
            e.fail("denied");
            return;
        }
        String id = e.args.get("id") instanceof String s ? s : "";
        switch (e.name) {
            case "store.query" -> query(e, h);
            case "store.install" -> {
                String why = store.installFromStore(h.player(), e.number, id);
                if (why == null) e.ok(null);
                else e.fail(why);
            }
            case "store.report" -> {
                String why = store.report(h.player(), e.number, id, e.args.get("why") instanceof String w ? w : "");
                if (why == null) e.ok(null);
                else e.fail(why);
            }
            default -> e.unknown();
        }
    }

    private void query(AppEffects.Effect e, SystemUses.Holding h) {
        StoreService.StoreTab tab = switch (e.args.get("tab") instanceof String s ? s : "") {
            case "popular" -> StoreService.StoreTab.POPULAR;
            case "new" -> StoreService.StoreTab.NEW;
            case "installed" -> StoreService.StoreTab.INSTALLED;
            default -> null;
        };
        if (tab == null || !(e.args.get("page") instanceof Long asked) || asked < 0) {
            e.invalid("needs a tab, popular, new or installed, and a page from 0");
            return;
        }
        if (store.reach(e.number) == null) {
            e.fail("no_mirror");
            return;
        }
        Map<String, String> versions = new HashMap<>();
        for (PhoneApps.App app : host.installed(e.number)) versions.put(
            app.id(),
            app.manifest()
                .version());
        String text = e.args.get("text") instanceof String t ? t : "";
        List<AppStore.Entry> found = store.find(e.number, text, tab, versions.keySet());
        int rows = StoreService.PAGE_ROWS;
        int pages = Math.max(1, (found.size() + rows - 1) / rows);
        int page = (int) Math.min(asked, pages - 1);
        long now = System.currentTimeMillis();
        UUID holder = h.player()
            .getUniqueID();
        List<AppStore.Entry> onPage = found.subList(page * rows, Math.min(found.size(), (page + 1) * rows));
        shown.put(e.number, List.copyOf(onPage));
        List<Object> apps = new ArrayList<>();
        for (AppStore.Entry entry : onPage) {
            AppManifest m = entry.manifest();
            Map<Object, Object> a = new LinkedHashMap<>();
            a.put("id", entry.id());
            a.put("name", entry.name());
            a.put("version", entry.version());
            a.put("author", entry.authorName());
            a.put("about", entry.about());
            a.put("installs", (long) entry.installs());
            a.put(
                "size",
                (long) store.store()
                    .sizeOf(entry));
            a.put("installed", versions.getOrDefault(entry.id(), ""));
            if (entry.icon() != null) a.put("icon", entry.icon());
            a.put("accent", (long) m.accent());
            List<Object> uses = new ArrayList<>();
            for (Use use : Use.VALUES) if (m.uses(use)) uses.add(use.word());
            a.put("uses", Values.sequence(uses));
            a.put("days", Math.max(0, (now - entry.published()) / 86_400_000L));
            a.put("team", entry.team());
            a.put(
                "reported",
                store.store()
                    .reported(entry.id(), holder));
            a.put("mod", entry.java());
            apps.add(a);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("apps", Values.sequence(apps));
        out.put("page", (long) page);
        out.put("pages", (long) pages);
        out.put("total", (long) found.size());
        Map.Entry<String, Double> download = store.download(e.number);
        if (download != null) out.put("downloading", download.getKey());
        out.put("progress", download == null ? 0.0 : download.getValue());
        e.ok(out);
    }

    /** A phone's apps with {@code store} hear how its download goes, each percent, and when it's done. */
    void everySecond(int number) {
        if (store == null || !host.anyAllowed(number, Use.STORE)) return;
        Map.Entry<String, Double> download = store.download(number);
        String now = download == null ? "" : download.getKey() + " " + Math.round(download.getValue() * 100);
        String before = heard.put(number, now);
        if (now.equals(before) || before == null && now.isEmpty()) return;
        Map<Object, Object> msg = AppHost.message("store.changed");
        if (download != null) msg.put("downloading", download.getKey());
        msg.put("progress", download == null ? 0.0 : download.getValue());
        host.tell(number, Use.STORE, msg);
    }

    /** The apps of the store page phone {@code number}'s apps were last shown. */
    List<AppStore.Entry> shown(int number) {
        return shown.getOrDefault(number, List.of());
    }

    void forget(int number) {
        heard.remove(number);
        shown.remove(number);
    }
}
