package com.enn3developer.becom.gui;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import net.minecraft.network.PacketBuffer;

import com.enn3developer.becom.BeCom;
import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.logic.app.AppTree;
import com.enn3developer.becom.logic.app.Values;

/**
 * The apps part of a carried phone's screen: its installed Lua apps and each one's settings, what the open app shows,
 * an install a computer offers, the last notification, and one page of the App Store. Built on the server, drawn on
 * the client, which decides nothing from it.
 *
 * @param tab         the store tab, a StoreService.StoreTab ordinal
 * @param page        which page of {@code total} results {@code store} is
 * @param mirror      the KB/s to the App Store mirror the phone reaches best; 0 when none is in reach, and the store
 *                    is empty
 * @param downloading the store app on its way to the phone, or empty
 * @param progress    how much of it is here, 0 to 1
 */
public record AppsView(List<App> installed, Screen screen, Offer offer, Notice notice, List<StoreApp> store,
    String query, int tab, int page, int total, int mirror, String downloading, float progress) {

    public static final int MAX_INSTALLED = com.enn3developer.becom.logic.app.AppLimits.MAX_APPS_PER_PHONE;
    /** Store results a page. */
    public static final int STORE_ROWS = 5;

    public static final AppsView NONE = new AppsView(
        List.of(),
        Screen.NONE,
        Offer.NONE,
        Notice.NONE,
        List.of(),
        "",
        0,
        0,
        0,
        0,
        "",
        0);

    /** The same with the store as the phone reaches it now: empty with no mirror in reach. */
    public AppsView reached(int mirror, String downloading, float progress) {
        return mirror <= 0
            ? new AppsView(installed, screen, offer, notice, List.of(), query, tab, 0, 0, 0, downloading, progress)
            : new AppsView(
                installed,
                screen,
                offer,
                notice,
                store,
                query,
                tab,
                page,
                total,
                mirror,
                downloading,
                progress);
    }

    /**
     * An installed app and its settings: its icon (64 hex digits or empty) and what it uses (Use bits),
     * where it came from, background, its wakes and battery today, and its storage against what it may keep: its own
     * and what's left on the phone. {@code java} for a mod's app, and {@code missing} when that mod is gone.
     */
    public record App(String id, String name, String version, String author, String about, int accent, String icon,
        int uses, boolean store, String where, boolean background, int woke, long euToday, int size, long stored,
        long storage, int denied, boolean java, boolean missing) {}

    /** Ordinals go on the wire, so constants are only ever appended. */
    public enum State {

        NONE,
        LOADING,
        RUNNING,
        UNREACHABLE,
        CRASHED;

        private static final State[] VALUES = values();

        static State byOrdinal(int ordinal) {
            return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : NONE;
        }
    }

    /**
     * The open app: its state, why it crashed, its page as the server checked it (null while it has none) and the view
     * revision it was drawn at, when it last got data, in the world's total time (0 for never), and a yes or no it
     * asks its holder.
     */
    public record Screen(String id, State state, String error, AppTree.Node page, long rev, long data,
        Question question) {

        public static final Screen NONE = new Screen("", State.NONE, "", null, 0, 0, Question.NONE);
    }

    /** A {@code phone.confirm} over the app: {@code id} ties the holder's answer to it. */
    public record Question(long id, String title, String text) {

        public static final Question NONE = new Question(0, "", "");

        public boolean any() {
            return id != 0;
        }
    }

    /** An app a computer offers this phone, to install or to publish as its holder, for them to accept or decline. */
    public record Offer(long id, boolean publish, String name, String version, String author, String where, int size,
        int uses, int accent, String icon) {

        public static final Offer NONE = new Offer(0, false, "", "", "", "", 0, 0, 0, "");

        public boolean any() {
            return !name.isEmpty();
        }
    }

    public record Notice(String app, String title, String text) {

        public static final Notice NONE = new Notice("", "", "");
    }

    /**
     * An app in the store: {@code installed} is the version on this phone, or empty; {@code days} since it was last
     * published; {@code team} when only its author's team sees it; {@code reported} when this phone's owner reported
     * it; {@code mod} for a mod's app, whose author is the mod.
     */
    public record StoreApp(String id, String name, String version, String author, String about, int installs, int size,
        String installed, String icon, int uses, int days, boolean team, boolean reported, int accent, boolean mod) {}

    public void write(PacketBuffer buf) {
        List<App> apps = cap(installed, MAX_INSTALLED);
        buf.writeByte(apps.size());
        for (App a : apps) {
            str(buf, a.id());
            str(buf, a.name());
            str(buf, a.version());
            str(buf, a.author());
            str(buf, a.about());
            buf.writeInt(a.accent());
            str(buf, a.icon());
            buf.writeInt(a.uses());
            buf.writeBoolean(a.store());
            str(buf, a.where());
            buf.writeBoolean(a.background());
            buf.writeInt(a.woke());
            buf.writeLong(a.euToday());
            buf.writeInt(a.size());
            buf.writeLong(a.stored());
            buf.writeLong(a.storage());
            buf.writeInt(a.denied());
            buf.writeBoolean(a.java());
            buf.writeBoolean(a.missing());
        }
        str(buf, screen.id());
        buf.writeByte(
            screen.state()
                .ordinal());
        str(buf, screen.error());
        tree(buf, screen.page() == null ? null : AppTree.plain(screen.page()));
        buf.writeLong(screen.rev());
        buf.writeLong(screen.data());
        buf.writeLong(
            screen.question()
                .id());
        str(
            buf,
            screen.question()
                .title());
        str(
            buf,
            screen.question()
                .text());
        buf.writeLong(offer.id());
        buf.writeBoolean(offer.publish());
        str(buf, offer.name());
        str(buf, offer.version());
        str(buf, offer.author());
        str(buf, offer.where());
        buf.writeInt(offer.size());
        buf.writeInt(offer.uses());
        buf.writeInt(offer.accent());
        str(buf, offer.icon());
        str(buf, notice.app());
        str(buf, notice.title());
        str(buf, notice.text());
        List<StoreApp> s = cap(store, STORE_ROWS);
        buf.writeByte(s.size());
        for (StoreApp a : s) {
            str(buf, a.id());
            str(buf, a.name());
            str(buf, a.version());
            str(buf, a.author());
            str(buf, a.about());
            buf.writeInt(a.installs());
            buf.writeInt(a.size());
            str(buf, a.installed());
            str(buf, a.icon());
            buf.writeInt(a.uses());
            buf.writeShort(Math.min(a.days(), Short.MAX_VALUE));
            buf.writeBoolean(a.team());
            buf.writeBoolean(a.reported());
            buf.writeInt(a.accent());
            buf.writeBoolean(a.mod());
        }
        str(buf, query);
        buf.writeByte(tab);
        buf.writeShort(page);
        buf.writeShort(total);
        buf.writeInt(mirror);
        str(buf, downloading);
        buf.writeFloat(progress);
    }

    public static AppsView read(PacketBuffer buf) {
        int count = Math.min(buf.readUnsignedByte(), MAX_INSTALLED);
        List<App> installed = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            installed.add(
                new App(
                    str(buf),
                    str(buf),
                    str(buf),
                    str(buf),
                    str(buf),
                    buf.readInt(),
                    str(buf),
                    buf.readInt(),
                    buf.readBoolean(),
                    str(buf),
                    buf.readBoolean(),
                    buf.readInt(),
                    buf.readLong(),
                    buf.readInt(),
                    buf.readLong(),
                    buf.readLong(),
                    buf.readInt(),
                    buf.readBoolean(),
                    buf.readBoolean()));
        }
        String id = str(buf);
        State state = State.byOrdinal(buf.readByte());
        String error = str(buf);
        Object plain = tree(buf);
        AppTree.Node page = plain == null ? null : checked(() -> AppTree.page(plain, "", EnumSet.allOf(Use.class)));
        long rev = buf.readLong();
        long data = buf.readLong();
        Question question = new Question(buf.readLong(), str(buf), str(buf));
        Offer offer = new Offer(
            buf.readLong(),
            buf.readBoolean(),
            str(buf),
            str(buf),
            str(buf),
            str(buf),
            buf.readInt(),
            buf.readInt(),
            buf.readInt(),
            str(buf));
        Notice notice = new Notice(str(buf), str(buf), str(buf));
        count = Math.min(buf.readUnsignedByte(), STORE_ROWS);
        List<StoreApp> store = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            store.add(
                new StoreApp(
                    str(buf),
                    str(buf),
                    str(buf),
                    str(buf),
                    str(buf),
                    buf.readInt(),
                    buf.readInt(),
                    str(buf),
                    str(buf),
                    buf.readInt(),
                    buf.readShort(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readInt(),
                    buf.readBoolean()));
        }
        String query = str(buf);
        return new AppsView(
            installed,
            new Screen(id, state, error, page, rev, data, question),
            offer,
            notice,
            store,
            query,
            buf.readUnsignedByte(),
            buf.readShort(),
            buf.readShort(),
            buf.readInt(),
            str(buf),
            buf.readFloat());
    }

    // A tree's bytes: the server's check caps it at AppTree.MAX_WIDGETS widgets, well under this.
    private static final int MAX_TREE = 1 << 20;

    /** A tree as plain data, or null for none: what {@link #tree(PacketBuffer)} reads back. */
    public static void tree(PacketBuffer buf, Object plain) {
        byte[] bytes = plain == null ? new byte[0] : Values.encode(plain);
        buf.writeVarIntToBuffer(bytes.length);
        buf.writeBytes(bytes);
    }

    /** A tree {@link #tree(PacketBuffer, Object)} wrote, as plain data; null for none. */
    public static Object tree(PacketBuffer buf) {
        int length = buf.readVarIntFromBuffer();
        if (length < 0 || length > MAX_TREE) throw new IllegalStateException("a tree of " + length + " bytes");
        if (length == 0) return null;
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        return Values.decode(bytes);
    }

    /**
     * A tree the server checked, checked again into widgets; null, and the log says so, when it isn't one, which only a
     * bug in BeCom makes.
     */
    public static <T> T checked(java.util.function.Supplier<T> check) {
        try {
            return check.get();
        } catch (AppTree.Invalid | Values.Malformed e) {
            BeCom.LOG.error("The server sent a tree the phone can't draw", e);
            return null;
        }
    }

    private static <T> List<T> cap(List<T> list, int max) {
        return list.size() > max ? list.subList(0, max) : list;
    }

    // An app's text is capped where it's made; anything longer here is a bug, cut rather than trusted.
    private static final int MAX_STRING = 256;

    private static void str(PacketBuffer buf, String s) {
        byte[] bytes = (s.length() > MAX_STRING ? s.substring(0, MAX_STRING) : s).getBytes(StandardCharsets.UTF_8);
        buf.writeVarIntToBuffer(bytes.length);
        buf.writeBytes(bytes);
    }

    private static String str(PacketBuffer buf) {
        int length = Math.min(buf.readVarIntFromBuffer(), MAX_STRING * 4);
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
