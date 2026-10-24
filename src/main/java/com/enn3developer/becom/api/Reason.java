package com.enn3developer.becom.api;

import java.util.Locale;

/**
 * Why the world said no (docs/app-api.md §12): the same codes in both runtimes, the round protocol and the card. They
 * are identifiers, never sentences, so apps branch on them; an app that shows one to its holder words it itself.
 */
public enum Reason {

    DENIED,
    NO_SIGNAL,
    NO_NUMBER,
    NO_SUCH_NUMBER,
    NO_SUCH_APP,
    UNHANDLED,
    REFUSED,
    BAD_DATA,
    CRASHED,
    UNREACHABLE,
    BUSY,
    FULL,
    NOT_FOREGROUND,
    IN_CALL,
    NO_HOLDER,
    NOTHING,
    DECLINED,
    TIMEOUT,
    INVALID,
    NO_MIRROR,
    NO_ME,
    OUT_OF_RANGE,
    NO_POWER,
    MISSING,
    NO_CPU,
    EXPIRED;

    private static final Reason[] VALUES = values();

    /** The code, as Lua sees it: {@code "no_signal"}. */
    public String code() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The reason {@code code} names, or null for none. */
    public static Reason of(String code) {
        for (Reason reason : VALUES) if (reason.code()
            .equals(code)) return reason;
        return null;
    }
}
