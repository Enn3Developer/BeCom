package com.enn3developer.becom.apps.builtin;

import java.util.Objects;

import com.enn3developer.becom.api.Key;
import com.enn3developer.becom.api.State;

/** How BeCom's own apps keep what they read: writing the state is a change, so they write only what changed. */
final class States {

    private States() {}

    /** Sets {@code key} to {@code value} when it isn't that already, so the app draws again only then. */
    static <T> void keep(State state, Key<T> key, T value) {
        if (!Objects.equals(value, state.get(key))) state.write()
            .set(key, value);
    }
}
