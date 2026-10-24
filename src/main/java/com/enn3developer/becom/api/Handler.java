package com.enn3developer.becom.api;

/**
 * What an app does with one message (docs/app-api.md §4): {@code ctx} for effects and queries, valid only during this
 * call on this round's worker; {@code state}, read-only; {@code msg}, typed by its {@link Msg}. A handler that throws
 * crashes the app.
 */
@FunctionalInterface
public interface Handler<T> {

    void handle(AppContext ctx, State state, Message<T> msg) throws Exception;
}
