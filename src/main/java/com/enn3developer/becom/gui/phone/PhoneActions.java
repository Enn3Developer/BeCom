package com.enn3developer.becom.gui.phone;

/**
 * The names of what a carried phone's shell asks the server for (docs/app-api.md §9.2): switching it on, the app on
 * screen's opening, closing, events, Back and keys, and the answers to its questions and to a computer's offers.
 * PhoneScreen registers a handler for each.
 */
public final class PhoneActions {

    private PhoneActions() {}

    public static final String POWER = "power";

    public static final String APP_OPEN = "app_open";
    public static final String APP_CLOSE = "app_close";
    public static final String APP_EVENT = "app_event";
    public static final String APP_BACK = "app_back";
    public static final String APP_KEY = "app_key";
    public static final String APP_ANSWER = "app_answer";
    public static final String OFFER_ANSWER = "offer_answer";
}
