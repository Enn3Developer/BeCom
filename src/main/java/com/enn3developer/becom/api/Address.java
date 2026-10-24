package com.enn3developer.becom.api;

import java.util.Locale;

/**
 * Who sent a message (docs/app-api.md §5): a number, whether it's a phone or a computer, and the app that sent it.
 * {@code app} is null for a computer, and for a message a mod posted ({@link BeComApps#post}).
 */
public record Address(int number, Kind kind, String app) {

    public enum Kind {

        PHONE,
        COMPUTER;

        /** As Lua sees it: {@code "phone"} or {@code "computer"}. */
        public String word() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public Address {
        if (kind == null) throw new IllegalArgumentException("an address needs its kind");
    }
}
