package com.enn3developer.becom.api;

import java.util.List;
import java.util.function.UnaryOperator;

/**
 * An app's state, writable (docs/app-api.md §4.1, §4.5): what {@link State#write()} returns. It's good until the
 * handler that took it returns; using it later throws {@code IllegalStateException}, "stale write handle". Each
 * change returns the state, so they chain.
 */
public interface MutableState extends State {

    /** Sets the field {@code key} names; null removes it. */
    <T> MutableState set(Key<T> key, T value);

    /** Sets the field {@code key} names to what {@code change} makes of it, its fallback when missing. */
    <T> MutableState update(Key<T> key, UnaryOperator<T> change);

    MutableState remove(Key<?> key);

    /** The field {@code key} names, as a list each change to which is written back, good as long as this handle. */
    <T> List<T> list(Key<List<T>> key);

    /**
     * Replaces the whole state with {@code saved}, a table or nil (empty). Fields it lacks read as their keys'
     * fallbacks, so a save from an older version loads as it is.
     *
     * @throws IllegalArgumentException when {@code saved} isn't a table or nil
     */
    MutableState load(Value saved);
}
