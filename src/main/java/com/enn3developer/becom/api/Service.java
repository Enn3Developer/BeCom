package com.enn3developer.becom.api;

/**
 * A mod's service (docs/app-api.md §6.7): what its apps, Lua or Java, reach the world through, by
 * {@code mod.call("examplemod.reactor", data, result)}. It runs on the server thread and may look at the world; the
 * host times it, so it must be quick. It decides for itself whom to answer.
 *
 * <pre>
 * BeComApps.service("examplemod.reactor", call -&gt; {
 *     Reactor r = Reactors.of(
 *         call.holder(),
 *         call.data()
 *             .getLong("id"));
 *     return r == null ? Result.fail(Reason.NOTHING) : Result.ok(Value.table("heat", r.heat(), "max", r.maxHeat()));
 * });
 * </pre>
 */
@FunctionalInterface
public interface Service {

    /**
     * Answers one call: the app's result message gets {@code ok} and the value as its {@code data}, or the reason. One
     * that throws answers {@code crashed}, and the server log says why.
     */
    Result<Value> call(ServiceCall call) throws Exception;
}
