package com.enn3developer.becom.apps;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.enn3developer.becom.logic.app.AppTree;
import com.enn3developer.becom.logic.app.Notices;

/**
 * What the app host knows of one phone while the server runs, and forgets when it stops: the app on its screen and
 * what it shows, a question it puts to the holder, whether it's awake, and how its runtimes stand. What must outlast a
 * restart is in its {@link com.enn3developer.becom.logic.app.PhoneAppData}.
 */
final class LivePhone {

    /** A {@code phone.confirm} waiting for the holder: {@code id} ties their answer to it and no later one. */
    record Confirm(long id, String app, String title, String text, Map<Object, Object> result) {}

    /** The app on screen, or null. */
    String foreground;
    AppHost.Screen screen;
    /** What the app on screen drew last, checked, and its revision, which clicks name. */
    AppTree.Node view;
    long rev;
    Confirm confirm;
    /** An {@code app.back} went to the app on screen: its round says whether it keeps the app open. */
    boolean backSent;
    /** The Lua apps BeCom OS has loaded, which share what its machine draws from the battery. */
    Set<String> loaded = Set.of();
    /** Each app's HUD panels, checked; none for an app without. */
    final Map<String, List<AppTree.Node>> huds = new LinkedHashMap<>();
    /** Counts the changes to {@link #huds}, so a holder's HUD is sent again when it changed. */
    long hudRev;
    /** What opening an app read of its notifications, which {@code phone.notices()} lists in the round of its open. */
    final Map<String, List<Notices.Notice>> justRead = new HashMap<>();
    /** The apps whose surfaces the host refused, which the runtime is told to drop: why, by app. */
    final Map<String, String> refused = new LinkedHashMap<>();
    /**
     * Whether its apps run now, both runtimes' (docs/app-api.md §1.3): it may run them, and an app is on screen or a
     * wake keeps it up. Asleep, their messages wait.
     */
    boolean awake;
    /** Until when, in server ticks, a wake keeps it awake, and when it last woke. */
    long activeUntil;
    /**
     * Counts the times the shell brought an app on screen by itself, which its screen follows (docs/app-api.md §9.3).
     */
    long brought;
    long lastWake = Long.MIN_VALUE / 2;
    /** Until when its machine stays up after BeCom OS last took messages, while the phone's awake for Java apps. */
    long luaUntil;
    /** Its machine stopped or never booted: it starts again once the phone has slept, or a Lua app opens. */
    boolean luaFailed;
    /** A wake went to BeCom OS and its round hasn't come yet. */
    boolean wakeSent;
    /** The phone's signal level as its apps last heard it; -1 before they heard any. */
    int signal = -1;
    long lastChat = Long.MIN_VALUE / 2;
}
