package com.enn3developer.becom.logic.app.java;

import java.util.LinkedHashMap;
import java.util.Map;

import com.enn3developer.becom.api.AppContext;
import com.enn3developer.becom.api.Msg;
import com.enn3developer.becom.api.Reason;
import com.enn3developer.becom.api.Result;
import com.enn3developer.becom.api.Sys;
import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.api.Value;
import com.enn3developer.becom.logic.me.MeQuery;
import com.enn3developer.becom.logic.me.MeWhat;

/**
 * {@code me} for a Java app (docs/app-api.md §6.6), as lib/api.lua has it: {@code online()} answers from the round's
 * snapshot, and the rest are effects, whose results come back as messages, with the host checking them again.
 */
final class MeCalls implements AppContext.Me {

    private static final int MAX_ID = 64;

    private final RoundContext ctx;

    MeCalls(RoundContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public Result<String> online() {
        ctx.check();
        Value me = ctx.round()
            .uses(Use.ME.word()) ? ctx.snapshot("me") : Value.NIL;
        if (me.isNil()) return Result.fail(Reason.DENIED);
        if (!me.get("network")
            .isNil()) return Result.ok(me.getString("network"));
        return Result.fail(Reason.of(me.getString("reason")));
    }

    @Override
    public void items(Query query, Msg<Sys.MeItems> result) {
        effect("me.items", Map.of("query", query(query)), result, true);
    }

    @Override
    public void find(String what, Msg<Sys.MeFound> result) {
        effect("me.find", Map.of("what", what(what, "me.find")), result, true);
    }

    @Override
    public void status(Msg<Sys.MeStatus> result) {
        effect("me.status", Map.of(), result, true);
    }

    @Override
    public void plan(String what, long amount, Msg<Sys.MePlanned> result) {
        if (amount < 1)
            throw new IllegalArgumentException("me.plan: the amount is a whole number from 1, not " + amount);
        effect("me.plan", Map.of("what", what(what, "me.plan"), "amount", amount), result, true);
    }

    @Override
    public void craft(String plan, Msg<Sys.MeCrafting> result) {
        effect("me.craft", Map.of("plan", id(plan, "me.craft", "the plan")), result, true);
    }

    @Override
    public void jobs(Msg<Sys.MeJobs> result) {
        effect("me.jobs", Map.of(), result, true);
    }

    @Override
    public void cancel(String job) {
        cancel(job, null);
    }

    @Override
    public void cancel(String job, Msg<Sys.Done> result) {
        effect("me.cancel", Map.of("job", id(job, "me.cancel", "the job")), result, false);
    }

    @Override
    public void watch(String what, Limit limit, Msg<Sys.MeWatched> msg) {
        watch(what, limit, msg, null);
    }

    @Override
    public void watch(String what, Limit limit, Msg<Sys.MeWatched> msg, String key) {
        ctx.check();
        Map<Object, Object> r = ctx.record("me.watch");
        r.put("what", what(what, "me.watch"));
        if (limit == null || limit.amount() < 0) throw new IllegalArgumentException(
            "me.watch: the limit is below or above a whole number from 0, not " + limit);
        r.put("limit", Map.of(limit.below() ? "below" : "above", limit.amount()));
        r.put("msg", ctx.required(msg, "me.watch"));
        String k = RoundContext.key(key, "me.watch", true);
        r.put("key", k);
        if (!ctx.round()
            .watch(k))
            throw new IllegalArgumentException(
                "me.watch: an app may have " + ctx.round()
                    .mostWatches() + " watches, and this one is past them");
        ctx.round()
            .effect(r);
    }

    @Override
    public void unwatch(String key) {
        ctx.check();
        String k = RoundContext.key(key, "me.unwatch", false);
        ctx.round()
            .unwatch(k);
        Map<Object, Object> r = ctx.record("me.unwatch");
        r.put("key", k);
        ctx.round()
            .effect(r);
    }

    private void effect(String effect, Map<?, ?> args, Msg<?> result, boolean required) {
        ctx.check();
        Map<Object, Object> r = ctx.record(effect);
        r.putAll(args);
        r.put("result", required ? ctx.required(result, effect) : ctx.result(result, effect));
        ctx.round()
            .effect(r);
    }

    /** The query's fields, those given, as lib/api.lua sends them: checked as the host reads them. */
    private static Map<Object, Object> query(Query query) {
        if (query == null) throw new IllegalArgumentException("me.items needs a query: Query.ALL for everything");
        Map<Object, Object> q = new LinkedHashMap<>();
        if (query.kind() != null) q.put("kind", query.kind());
        if (query.search() != null) q.put("search", query.search());
        if (query.craftable() != null) q.put("craftable", query.craftable());
        if (query.sort() != null) q.put("sort", query.sort());
        if (query.page() != null) q.put("page", (long) query.page());
        if (query.perPage() != null) q.put("per_page", (long) query.perPage());
        try {
            MeQuery.of(q);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("me.items: " + e.getMessage(), e);
        }
        return q;
    }

    private static String what(String what, String effect) {
        if (what == null || what.isEmpty() || what.length() > MeWhat.MAX) throw new IllegalArgumentException(
            effect + ": what is an entry's key or an id, text of 1 to "
                + MeWhat.MAX
                + " characters, not "
                + (what == null ? "null" : "'" + what + "'"));
        return what;
    }

    private static String id(String id, String effect, String what) {
        if (id == null || id.isEmpty() || id.length() > MAX_ID) throw new IllegalArgumentException(
            effect + ": "
                + what
                + " is an id, text of 1 to "
                + MAX_ID
                + " characters, not "
                + (id == null ? "null" : "'" + id + "'"));
        return id;
    }
}
