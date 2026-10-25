package com.enn3developer.becom.logic.app.java;

import java.util.List;
import java.util.Map;

import com.enn3developer.becom.api.AppContext;
import com.enn3developer.becom.api.Codec;
import com.enn3developer.becom.api.Msg;
import com.enn3developer.becom.api.Reason;
import com.enn3developer.becom.api.Result;
import com.enn3developer.becom.api.Sys;
import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.api.Value;

/**
 * The system uses' services for a Java app (docs/app-api.md §6.8), as lib/api.lua has them for Lua: queries answer
 * from the round's snapshot, whose section for a use is there only while the app may have it, and effects go in the
 * outbox for the host to check again.
 */
final class SystemCalls {

    private static final int MAX_WHY = 256;

    private final RoundContext ctx;

    SystemCalls(RoundContext ctx) {
        this.ctx = ctx;
    }

    /** The snapshot's {@code section} for {@code use}; nil while the app may not have it. */
    private Value section(String section, Use use) {
        if (!ctx.round()
            .uses(use.word())) return Value.NIL;
        return ctx.snapshot(section);
    }

    private void done(String effect, Map<Object, Object> args, Msg<Sys.Done> result) {
        ctx.check();
        Map<Object, Object> r = ctx.record(effect);
        r.putAll(args);
        r.put("result", ctx.result(result, effect));
        ctx.round()
            .effect(r);
    }

    private static String id(String id, String what) {
        if (id == null || !id.matches("[a-z0-9_]{1,32}"))
            throw new IllegalArgumentException(what + ": '" + id + "' isn't an app's id");
        return id;
    }

    private static String player(String player, String what) {
        try {
            return java.util.UUID.fromString(String.valueOf(player))
                .toString();
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(what + ": '" + player + "' isn't a player's UUID");
        }
    }

    // region phone.radio

    AppContext.Radio radio() {
        return AppContext.Radio.CODEC.decode(ctx.snapshot("radio"));
    }

    /** The snapshot's {@code section} for {@code use}, as a list of {@code codec}'s; denied while it's not there. */
    private <T> Result<List<T>> list(String section, Use use, Codec<T> codec) {
        ctx.check();
        Value list = section(section, use);
        if (list.isNil()) return Result.fail(Reason.DENIED);
        return Result.ok(
            Codec.list(codec)
                .decode(list));
    }

    // endregion

    // region contacts and history

    final AppContext.Contacts contacts = new AppContext.Contacts() {

        @Override
        public Result<List<AppContext.Contact>> list() {
            return SystemCalls.this.list("contacts", Use.CONTACTS, AppContext.Contact.CODEC);
        }
    };

    final AppContext.History history = new AppContext.History() {

        @Override
        public Result<List<AppContext.CallRecord>> list() {
            return SystemCalls.this.list("history", Use.HISTORY, AppContext.CallRecord.CODEC);
        }

        @Override
        public void seen() {
            seen(null);
        }

        @Override
        public void seen(Msg<Sys.Done> result) {
            done("history.seen", Map.of(), result);
        }
    };

    // endregion

    // region calls

    final AppContext.Calls calls = new AppContext.Calls() {

        @Override
        public Result<AppContext.CurrentCall> current() {
            ctx.check();
            Value calls = section("calls", Use.CALLS);
            if (calls.isNil()) return Result.fail(Reason.DENIED);
            Value c = calls.get("current");
            return Result.ok(c.isNil() ? null : AppContext.CurrentCall.CODEC.decode(c));
        }

        @Override
        public void answer() {
            answer(null);
        }

        @Override
        public void answer(Msg<Sys.Done> result) {
            done("calls.answer", Map.of(), result);
        }

        @Override
        public void decline() {
            decline(null);
        }

        @Override
        public void decline(Msg<Sys.Done> result) {
            done("calls.decline", Map.of(), result);
        }

        @Override
        public void hangUp() {
            hangUp(null);
        }

        @Override
        public void hangUp(Msg<Sys.Done> result) {
            done("calls.hang_up", Map.of(), result);
        }

        @Override
        public void dial(int number, boolean video) {
            dial(number, video, null);
        }

        @Override
        public void dial(int number, boolean video, Msg<Sys.Done> result) {
            done(
                "calls.dial",
                Map.of("number", RoundContext.atLeastZero(number, "calls.dial"), "video", video),
                result);
        }

        @Override
        public void add(int number) {
            add(number, null);
        }

        @Override
        public void add(int number, Msg<Sys.Done> result) {
            done("calls.add", Map.of("number", RoundContext.atLeastZero(number, "calls.add")), result);
        }

        @Override
        public void cameras(boolean front, boolean rear) {
            cameras(front, rear, null);
        }

        @Override
        public void cameras(boolean front, boolean rear, Msg<Sys.Done> result) {
            done("calls.cameras", Map.of("front", front, "rear", rear), result);
        }
    };

    // endregion

    // region settings

    final AppContext.Settings settings = new AppContext.Settings() {

        @Override
        public Result<AppContext.PhoneSettings> get() {
            ctx.check();
            Value s = section("settings", Use.SETTINGS);
            if (s.isNil()) return Result.fail(Reason.DENIED);
            return Result.ok(AppContext.PhoneSettings.CODEC.decode(s));
        }

        @Override
        public void set(String key, boolean on) {
            set(key, on, null);
        }

        @Override
        public void set(String key, boolean on, Msg<Sys.Done> result) {
            done("settings.set", Map.of("key", String.valueOf(key), "value", on), result);
        }

        @Override
        public void set(String key, String value) {
            set(key, value, null);
        }

        @Override
        public void set(String key, String value, Msg<Sys.Done> result) {
            if (value == null) throw new IllegalArgumentException("settings.set: the value is text, not nil");
            done("settings.set", Map.of("key", String.valueOf(key), "value", value), result);
        }

        @Override
        public Result<List<AppContext.Blocked>> blocked() {
            return SystemCalls.this.list("blocked", Use.SETTINGS, AppContext.Blocked.CODEC);
        }

        @Override
        public void block(int number) {
            block(number, null);
        }

        @Override
        public void block(int number, Msg<Sys.Done> result) {
            done("settings.block", Map.of("number", RoundContext.atLeastZero(number, "settings.block")), result);
        }

        @Override
        public void block(String player) {
            block(player, null);
        }

        @Override
        public void block(String player, Msg<Sys.Done> result) {
            done("settings.block", Map.of("player", player(player, "settings.block")), result);
        }

        @Override
        public void unblock(String player) {
            unblock(player, null);
        }

        @Override
        public void unblock(String player, Msg<Sys.Done> result) {
            done("settings.unblock", Map.of("player", player(player, "settings.unblock")), result);
        }
    };

    // endregion

    // region apps

    final AppContext.Apps apps = new AppContext.Apps() {

        @Override
        public Result<List<AppContext.AppInfo>> list() {
            return SystemCalls.this.list("installed", Use.APPS, AppContext.AppInfo.CODEC);
        }

        @Override
        public void allow(String id, Use use, boolean on) {
            allow(id, use, on, null);
        }

        @Override
        public void allow(String id, Use use, boolean on, Msg<Sys.Done> result) {
            if (use == null) throw new IllegalArgumentException("apps.allow needs a use");
            done("apps.allow", Map.of("id", id(id, "apps.allow"), "use", use.word(), "on", on), result);
        }

        @Override
        public void background(String id, boolean on) {
            background(id, on, null);
        }

        @Override
        public void background(String id, boolean on, Msg<Sys.Done> result) {
            done("apps.background", Map.of("id", id(id, "apps.background"), "on", on), result);
        }

        @Override
        public void uninstall(String id) {
            uninstall(id, null);
        }

        @Override
        public void uninstall(String id, Msg<Sys.Done> result) {
            done("apps.uninstall", Map.of("id", id(id, "apps.uninstall")), result);
        }

        @Override
        public Result<List<AppContext.LogLine>> log(String id) {
            ctx.check();
            id(id, "apps.log");
            Value logs = section("logs", Use.APPS);
            if (logs.isNil()) return Result.fail(Reason.DENIED);
            Value lines = logs.get(id);
            if (lines.isNil()) return Result.fail(Reason.NO_SUCH_APP);
            return Result.ok(
                Codec.list(AppContext.LogLine.CODEC)
                    .decode(lines));
        }

        @Override
        public Result<AppContext.Battery> battery() {
            ctx.check();
            Value b = section("battery", Use.APPS);
            if (b.isNil()) return Result.fail(Reason.DENIED);
            return Result.ok(AppContext.Battery.CODEC.decode(b));
        }
    };

    // endregion

    // region store

    final AppContext.Store store = new AppContext.Store() {

        @Override
        public void query(String tab, String text, int page, Msg<Sys.StorePage> result) {
            ctx.check();
            if (!List.of("popular", "new", "installed")
                .contains(tab))
                throw new IllegalArgumentException(
                    "store.query: the tab is \"popular\", \"new\" or \"installed\", not '" + tab + "'");
            Map<Object, Object> r = ctx.record("store.query");
            r.put("tab", tab);
            r.put("text", text == null ? "" : text);
            r.put("page", RoundContext.atLeastZero(page, "store.query"));
            r.put("result", ctx.required(result, "store.query"));
            ctx.round()
                .effect(r);
        }

        @Override
        public void install(String id) {
            install(id, null);
        }

        @Override
        public void install(String id, Msg<Sys.Done> result) {
            done("store.install", Map.of("id", id(id, "store.install")), result);
        }

        @Override
        public void report(String id, String why) {
            report(id, why, null);
        }

        @Override
        public void report(String id, String why, Msg<Sys.Done> result) {
            String w = why == null ? "" : why;
            if (w.length() > MAX_WHY) w = w.substring(0, MAX_WHY);
            done("store.report", Map.of("id", id(id, "store.report"), "why", w), result);
        }
    };

    // endregion
}
