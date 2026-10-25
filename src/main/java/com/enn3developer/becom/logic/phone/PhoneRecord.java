package com.enn3developer.becom.logic.phone;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One phone in the world's registry: its number, owner, where a block phone stands, whether it's rooted, its
 * settings and its recent calls. Server-thread only.
 */
public final class PhoneRecord {

    /** How many recent calls a phone remembers. */
    public static final int HISTORY_SIZE = 32;
    /** How many players one phone can block; enough for any grudge, small enough for one screen packet. */
    public static final int MAX_BLOCKED = 128;
    /** Speed-dial keys on a desk phone: M1 to M4 on a Telephone, M1 to M3 on a Videophone. */
    public static final int SPEED_DIAL_KEYS = 4;

    private final int number;
    private final PhoneKind kind;
    private UUID owner;
    private String ownerName;
    private int dimension;
    private long pos;
    // Its owner rooted it from a computer (docs/app-api.md §7.1).
    private boolean rooted;
    // The rest is what a wipe sets back: wipe() holds each one's default.
    private boolean doNotDisturb;
    private boolean hidden;
    private boolean silent;
    private final Map<UUID, String> blocked = new LinkedHashMap<>();
    private final Deque<HistoryEntry> history = new ArrayDeque<>();
    // The number each speed-dial key stores, 0 for none.
    private final int[] speedDial = new int[SPEED_DIAL_KEYS];
    // A Videophone's camera: on, its calls start as video calls.
    private boolean camera;
    private String videoCorner;
    // When its owner last saw its missed calls, by the history's wall clock; a missed call after it is new.
    private long missedSeen;
    // A rooted phone's call app, as a Settings app chose it; empty for none.
    private String callApp;

    public PhoneRecord(int number, PhoneKind kind, UUID owner, String ownerName) {
        this.number = number;
        this.kind = kind;
        this.owner = owner;
        this.ownerName = ownerName == null ? "" : ownerName;
        wipe();
    }

    /**
     * Sets it back as a new phone is: its calls and blocked list gone, every setting at its default. What it is stays:
     * its number, owner, kind, place, and whether it's rooted. A root or an unroot does this (docs/app-api.md §7.1).
     */
    public void wipe() {
        doNotDisturb = false;
        hidden = false;
        silent = false;
        blocked.clear();
        history.clear();
        Arrays.fill(speedDial, 0);
        camera = true;
        videoCorner = DEFAULT_CORNER;
        missedSeen = 0;
        callApp = "";
    }

    public int number() {
        return number;
    }

    public PhoneKind kind() {
        return kind;
    }

    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public void setOwner(UUID owner, String ownerName) {
        this.owner = owner;
        this.ownerName = ownerName == null ? "" : ownerName;
    }

    public int dimension() {
        return dimension;
    }

    public long pos() {
        return pos;
    }

    public void setLocation(int dimension, long pos) {
        this.dimension = dimension;
        this.pos = pos;
    }

    /** Rooted by its owner: any app may have the root uses they grant it (docs/app-api.md §7.1). */
    public boolean rooted() {
        return rooted;
    }

    public void setRooted(boolean rooted) {
        this.rooted = rooted;
    }

    /** A rooted phone's call app, as a Settings app chose it (docs/app-api.md §9.3); empty for none. */
    public String callApp() {
        return callApp;
    }

    public void setCallApp(String id) {
        callApp = id == null ? "" : id;
    }

    public boolean doNotDisturb() {
        return doNotDisturb;
    }

    public void setDoNotDisturb(boolean doNotDisturb) {
        this.doNotDisturb = doNotDisturb;
    }

    public boolean hidden() {
        return hidden;
    }

    public void setHidden(boolean hidden) {
        this.hidden = hidden;
    }

    /** Silent mode: a carried phone rings only for its holder, as a short buzz. */
    public boolean silent() {
        return silent;
    }

    public void setSilent(boolean silent) {
        this.silent = silent;
    }

    /** Blocked players, by UUID, with the name they had when blocked. */
    public Map<UUID, String> blocked() {
        return Collections.unmodifiableMap(blocked);
    }

    public boolean blocks(UUID player) {
        return player != null && blocked.containsKey(player);
    }

    /** Blocks {@code player}; false when the list is full. */
    public boolean block(UUID player, String name) {
        if (!blocked.containsKey(player) && blocked.size() >= MAX_BLOCKED) return false;
        blocked.put(player, name == null ? "" : name);
        return true;
    }

    /** Puts back a block read from saved data, past the cap if that's how it was saved. */
    public void restoreBlock(UUID player, String name) {
        blocked.put(player, name == null ? "" : name);
    }

    public boolean unblock(UUID player) {
        return blocked.remove(player) != null;
    }

    /** The number speed-dial key {@code key} (0 for M1) stores, or 0. */
    public int speedDial(int key) {
        return key >= 0 && key < SPEED_DIAL_KEYS ? speedDial[key] : 0;
    }

    /** Stores {@code number} on speed-dial key {@code key}, 0 to clear it. */
    public void setSpeedDial(int key, int number) {
        if (key >= 0 && key < SPEED_DIAL_KEYS) speedDial[key] = Math.max(0, number);
    }

    /** A Videophone's Camera key: on, the calls it makes and answers are video calls. */
    public boolean camera() {
        return camera;
    }

    /** The corners of the screen the video window may stand in. */
    public static final java.util.List<String> CORNERS = java.util.List
        .of("top_left", "top_right", "bottom_left", "bottom_right");
    /** Top right: the hotbar, the chat and the signal bars are at the bottom. */
    public static final String DEFAULT_CORNER = "top_right";

    /** Which corner of its holder's screen the video window and the call's HUD stand in (docs/app-api.md §6.8). */
    public String videoCorner() {
        return videoCorner;
    }

    /** False for a corner that's none of {@link #CORNERS}. */
    public boolean setVideoCorner(String corner) {
        if (!CORNERS.contains(corner)) return false;
        videoCorner = corner;
        return true;
    }

    public void setCamera(boolean camera) {
        this.camera = camera;
    }

    /** When its owner last saw its missed calls, by the history's wall clock. */
    public long missedSeen() {
        return missedSeen;
    }

    public void setMissedSeen(long time) {
        missedSeen = time;
    }

    /** Whether {@code entry} is a missed call that came after its owner last saw them. */
    public boolean unseen(HistoryEntry entry) {
        return entry.direction() == Direction.MISSED && entry.time() > missedSeen;
    }

    /** Its owner saw its missed calls: none is new from now on. False when none was. */
    public boolean seeMissed() {
        long latest = missedSeen;
        for (HistoryEntry entry : history) latest = Math.max(latest, entry.time());
        if (latest == missedSeen) return false;
        missedSeen = latest;
        return true;
    }

    /** Newest first. */
    public List<HistoryEntry> history() {
        return new ArrayList<>(history);
    }

    /** Puts back an entry read from saved data, after those already read (saved newest first), without trimming. */
    public void restoreHistory(HistoryEntry entry) {
        history.addLast(entry);
    }

    /** Adds a call on top, dropping the oldest past the cap. */
    public void addHistory(HistoryEntry entry) {
        int keep = HISTORY_SIZE;
        history.addFirst(entry);
        while (history.size() > keep) history.removeLast();
    }

    public enum Direction {
        OUTGOING,
        INCOMING,
        MISSED
    }

    /**
     * One call this phone made, took or missed: the other phone, and who was on it, by name and UUID: the player who
     * called or answered, or for an outgoing call nobody answered, that phone's owner at the time. The player is null
     * when there was nobody to record, or for entries saved before players were recorded.
     */
    public record HistoryEntry(long time, int otherNumber, String otherName, Direction direction, UUID otherPlayer) {}
}
