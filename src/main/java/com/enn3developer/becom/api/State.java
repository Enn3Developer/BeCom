package com.enn3developer.becom.api;

/**
 * An app's state, as its handlers and {@code view} get it (docs/app-api.md §4.1): read-only. Under it is the same
 * plain-data table a Lua app keeps, so storage, persistence and both runtimes treat it alike.
 */
public interface State {

    /**
     * The field {@code key} names, decoded; its fallback when the state doesn't have it.
     *
     * @throws IllegalStateException when the field holds something {@code key}'s codec doesn't read: two keys that
     *                               disagree about one name
     */
    <T> T get(Key<T> key);

    /**
     * The state, writable, until the handler that called this returns; calling it is the change, and the app's
     * surfaces draw again after the round.
     *
     * @throws IllegalStateException in {@code view} or {@code hud}, which draw state and don't change it
     */
    MutableState write();

    /** The whole table, as {@code storage.write("state", state)} saves it. */
    Value asValue();
}
