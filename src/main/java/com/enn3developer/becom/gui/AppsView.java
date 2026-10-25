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
 * The apps part of a carried phone's screen: its installed apps' tiles, what the open app shows, what a computer asks
 * of its holder, the home cards, and the icons of the store's apps the phone's apps were last shown, which their pages
 * name. Built on the server, drawn on the client, which decides nothing from it.
 */
public record AppsView(List<App> installed, Screen screen, Offer offer, List<Card> cards, List<Icon> icons) {

    // The system's apps take no slot: a phone has them past the most it may install.
    public static final int MAX_INSTALLED = com.enn3developer.becom.logic.app.AppLimits.MAX_APPS_PER_PHONE + 16;
    /** The home screen's cards: no config shows more. */
    public static final int MAX_CARDS = 8;
    /** The store apps' icons: more than a store page has. */
    public static final int MAX_ICONS = 16;

    public static final AppsView NONE = new AppsView(List.of(), Screen.NONE, Offer.NONE, List.of(), List.of());

    /** The same with {@code icons}: they change with each store page, not with the apps. */
    public AppsView shown(List<Icon> icons) {
        return new AppsView(installed, screen, offer, cards, icons);
    }

    /**
     * An installed app as its tile and its bar show it: its icon (64 hex digits or empty) on its accent; {@code java}
     * for a mod's app, and {@code missing} when that mod is gone; {@code system} for BeCom's own; {@code unread} its
     * notifications, its tile's badge.
     */
    public record App(String id, String name, int accent, String icon, boolean java, boolean missing, boolean system,
        int unread) {}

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
     * asks its holder; and how many times the shell brought an app on by itself, which the screen follows.
     */
    public record Screen(String id, State state, String error, AppTree.Node page, long rev, long data,
        Question question, long brought) {

        public static final Screen NONE = new Screen("", State.NONE, "", null, 0, 0, Question.NONE, 0);
    }

    /** A {@code phone.confirm} over the app: {@code id} ties the holder's answer to it. */
    public record Question(long id, String title, String text) {

        public static final Question NONE = new Question(0, "", "");

        public boolean any() {
            return id != 0;
        }
    }

    /**
     * What a computer asks this phone's holder, to accept or decline (docs/app-api.md §11, §7.1): to install an app, to
     * publish one as them, to root or unroot the phone, or to install a mod's app on it rooted. An app comes with its
     * name, version, author, size, uses and looks; {@code roots} are the bits of the root uses the holder's answer
     * grants it, and {@code granted} those of them it has now, which its switches start at.
     */
    public record Offer(long id, Kind kind, String name, String version, String author, String where, int size,
        int uses, int accent, String icon, int roots, int granted) {

        public static final Offer NONE = new Offer(0, Kind.INSTALL, "", "", "", "", 0, 0, 0, "", 0, 0);

        public boolean any() {
            return id != 0;
        }
    }

    /** Which question an {@link Offer} is. Ordinals go on the wire, so constants are only ever appended. */
    public enum Kind {

        INSTALL,
        PUBLISH,
        ROOT,
        UNROOT,
        ROOT_INSTALL;

        private static final Kind[] VALUES = values();

        static Kind byOrdinal(int ordinal) {
            return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : INSTALL;
        }
    }

    /** A home card (docs/app-api.md §8.7): an unread notification, its app's name and icon, and its key. */
    public record Card(String app, String name, int accent, String icon, String key, String title, String text) {}

    /** An app the store showed the phone: its icon (64 hex digits or empty) on its accent. */
    public record Icon(String id, int accent, String icon) {}

    public void write(PacketBuffer buf) {
        List<App> apps = cap(installed, MAX_INSTALLED);
        buf.writeByte(apps.size());
        for (App a : apps) {
            str(buf, a.id());
            str(buf, a.name());
            buf.writeInt(a.accent());
            str(buf, a.icon());
            buf.writeBoolean(a.java());
            buf.writeBoolean(a.missing());
            buf.writeBoolean(a.system());
            buf.writeShort(Math.min(a.unread(), Short.MAX_VALUE));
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
        buf.writeLong(screen.brought());
        buf.writeLong(offer.id());
        buf.writeByte(
            offer.kind()
                .ordinal());
        str(buf, offer.name());
        str(buf, offer.version());
        str(buf, offer.author());
        str(buf, offer.where());
        buf.writeInt(offer.size());
        buf.writeInt(offer.uses());
        buf.writeInt(offer.accent());
        str(buf, offer.icon());
        buf.writeInt(offer.roots());
        buf.writeInt(offer.granted());
        List<Card> shownCards = cap(cards, MAX_CARDS);
        buf.writeByte(shownCards.size());
        for (Card card : shownCards) {
            str(buf, card.app());
            str(buf, card.name());
            buf.writeInt(card.accent());
            str(buf, card.icon());
            str(buf, card.key());
            str(buf, card.title());
            str(buf, card.text());
        }
        List<Icon> shownIcons = cap(icons, MAX_ICONS);
        buf.writeByte(shownIcons.size());
        for (Icon icon : shownIcons) {
            str(buf, icon.id());
            buf.writeInt(icon.accent());
            str(buf, icon.icon());
        }
    }

    public static AppsView read(PacketBuffer buf) {
        int count = Math.min(buf.readUnsignedByte(), MAX_INSTALLED);
        List<App> installed = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            installed.add(
                new App(
                    str(buf),
                    str(buf),
                    buf.readInt(),
                    str(buf),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readShort()));
        }
        String id = str(buf);
        State state = State.byOrdinal(buf.readByte());
        String error = str(buf);
        Object plain = tree(buf);
        AppTree.Node page = plain == null ? null : checked(() -> AppTree.page(plain, "", EnumSet.allOf(Use.class)));
        long rev = buf.readLong();
        long data = buf.readLong();
        Question question = new Question(buf.readLong(), str(buf), str(buf));
        long brought = buf.readLong();
        Offer offer = new Offer(
            buf.readLong(),
            Kind.byOrdinal(buf.readByte()),
            str(buf),
            str(buf),
            str(buf),
            str(buf),
            buf.readInt(),
            buf.readInt(),
            buf.readInt(),
            str(buf),
            buf.readInt(),
            buf.readInt());
        count = Math.min(buf.readUnsignedByte(), MAX_CARDS);
        List<Card> cards = new ArrayList<>(count);
        for (int i = 0; i < count; i++)
            cards.add(new Card(str(buf), str(buf), buf.readInt(), str(buf), str(buf), str(buf), str(buf)));
        count = Math.min(buf.readUnsignedByte(), MAX_ICONS);
        List<Icon> icons = new ArrayList<>(count);
        for (int i = 0; i < count; i++) icons.add(new Icon(str(buf), buf.readInt(), str(buf)));
        return new AppsView(
            installed,
            new Screen(id, state, error, page, rev, data, question, brought),
            offer,
            cards,
            icons);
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
