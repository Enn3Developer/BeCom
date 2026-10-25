package com.enn3developer.becom.gui.phone;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import net.minecraft.network.PacketBuffer;
import net.minecraft.util.StatCollector;

import com.enn3developer.becom.BeCom;
import com.enn3developer.becom.gui.AppsView;
import com.enn3developer.becom.gui.PhoneView;
import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.CanvasScreen;
import com.enn3developer.becom.gui.paint.Glyphs;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.PhoneNumbers;
import com.enn3developer.becom.logic.SignalLevel;
import com.enn3developer.becom.logic.phone.PhoneKind;

/**
 * A carried phone's shell (docs/app-api.md §9.2), painted from the design boards (Main, the app boards, ME Phone): its
 * body, a screen with a status bar, and the Back and Home buttons under it. The screen shows the home screen or one
 * app at a time, which the server may bring on by itself, as a call does its call app; an offer from a computer takes
 * it over, but for a ringing call. It asks the server for everything through {@code send}; the server checks each ask.
 */
public final class PhoneUi extends CanvasScreen {

    // The board's phone body, and its screen inside the bezel: the body's 2-pixel edge and its padding of 14 on top
    // and 12 on the sides, the speaker 6 tall and 10 over the screen, and the screen's own 2-pixel black frame.
    static final float WIDTH = 304;
    static final float HEIGHT = 540;
    static final float SX = 16;
    static final float SY = 34;
    static final float SW = 272;
    static final float SH = 460;
    static final float STATUS = 22;
    static final float BAR = 32;
    static final int LUA_CHIP = 0x55ffaa;

    /** The pages the screen shows: the home screen, or the app {@link #app}. */
    enum Page {
        HOME,
        APP
    }

    /** One way the screen asks the server for something: an action's name and what it writes. */
    public interface Sender {

        void send(String action, Consumer<PacketBuffer> write);
    }

    final Supplier<PhoneView> view;
    final Sender sender;
    Page page = Page.HOME;
    // Which app the app page shows.
    String app = "";
    final PhoneAppPages apps = new PhoneAppPages(this);
    // The video call's tiles, made once.
    private com.cleanroommc.modularui.api.drawable.IDrawable videoTiles;

    // A board pixel is three quarters of a GUI pixel, so the board's 13-pixel text is Minecraft's font at full size.
    private static final float SCALE = 0.75f;

    /** The scale the phone is drawn at on a screen {@code guiHeight} GUI pixels tall: smaller when it wouldn't fit. */
    public static float scaleFor(int guiHeight) {
        if (guiHeight <= 0) return SCALE;
        return Math.min(SCALE, (guiHeight - 8) / HEIGHT);
    }

    public PhoneUi(Supplier<PhoneView> view, Sender sender) {
        this.view = view;
        this.sender = sender;
    }

    @Override
    public float width() {
        return WIDTH;
    }

    @Override
    public float height() {
        return HEIGHT;
    }

    static String t(String key, Object... args) {
        return args.length == 0 ? StatCollector.translateToLocal(key)
            : StatCollector.translateToLocalFormatted(key, args);
    }

    // region Navigation

    void goBack() {
        // An app hears of Back and says whether it stays; when it doesn't, the server closes it and the page goes.
        if (page == Page.APP) sender.send(PhoneActions.APP_BACK, buf -> {});
    }

    void goHome() {
        if (page != Page.APP) return;
        // A ringing call keeps its app in front: Home is its Back (docs/app-api.md §9.3).
        if (ringing(view.get())) {
            sender.send(PhoneActions.APP_BACK, buf -> {});
            return;
        }
        sender.send(PhoneActions.APP_CLOSE, buf -> {});
        page = Page.HOME;
    }

    private static boolean ringing(PhoneView v) {
        return v.state() == PhoneView.State.RINGING_IN;
    }

    // endregion

    // region Painting

    @Override
    protected void paint(Canvas c) {
        PhoneView v = view.get();
        apps.follow(v);
        paintBody(c);
        c.clip(SX, SY, SW, SH);
        if (!v.on()) {
            paintOff(c);
        } else if (!ringing(v) && v.apps()
            .offer()
            .any()) {
                apps.paintOffer(c, v);
            } else if (page == Page.APP) {
                apps.paintApp(c, v);
            } else {
                paintHome(c, v);
            }
        c.unclip();
        paintButtons(c);
    }

    /** The body: a dark slab with a black edge and a lighter ring inside it, the speaker, and the screen's frame. */
    private void paintBody(Canvas c) {
        c.rect(0, 0, WIDTH, HEIGHT, Paint.BLACK);
        c.rect(2, 2, WIDTH - 4, HEIGHT - 4, 0x3a3d42);
        c.rect(4, 4, WIDTH - 8, HEIGHT - 8, Paint.BODY);
        c.rect(122, 16, 60, 6, 0x0a0b0c);
        c.rect(SX - 2, SY - 2, SW + 4, SH + 4, Paint.BLACK);
        c.rect(SX, SY, SW, SH, Paint.SCREEN);
    }

    /** The Back and Home buttons under the screen. */
    private void paintButtons(Canvas c) {
        float y = SY + SH + 2 + 10;
        float backX = 92;
        float homeX = 172;
        Paint.box(c, backX, y, 40, 20, 2, hover(backX, y, 40, 20) ? 0x3a3d42 : 0x2a2d31, 0x4a4d52, 0x0a0b0c);
        Paint.glyph(c, backX + 14, y + 4, 2, Glyphs.BACK, 0x9a9a9a, 0x2a2d31);
        hit(backX, y, 40, 20, this::goBack);
        Paint.box(c, homeX, y, 40, 20, 2, hover(homeX, y, 40, 20) ? 0x3a3d42 : 0x2a2d31, 0x4a4d52, 0x0a0b0c);
        Paint.border(c, homeX + 13, y + 3, 14, 14, 2, 0x9a9a9a);
        hit(homeX, y, 40, 20, this::goHome);
    }

    /** A switched-off phone: a dark screen, and the way to switch it on. */
    private void paintOff(Canvas c) {
        c.rect(SX, SY, SW, SH, 0x050607);
        Paint.centered(c, t("becom.ui.phone.off"), SX + SW / 2, SY + SH / 2 - 40, 14, Paint.DARK);
        float w = 120;
        float x = SX + (SW - w) / 2;
        float y = SY + SH / 2 - 10;
        Paint.button(c, x, y, w, 30, Paint.Style.PLAIN, t("becom.ui.phone.switch_on"), 14, hover(x, y, w, 30));
        hit(x, y, w, 30, () -> sender.send(PhoneActions.POWER, buf -> buf.writeBoolean(true)));
    }

    /**
     * The status bar: the time, or "In a call" in green during one; on the right an ME chip in an ME network's range,
     * the signal bars and the battery.
     */
    void paintStatus(Canvas c, PhoneView v) {
        c.rect(SX, SY, SW, STATUS, Paint.STATUS);
        // The board's 13-pixel text in a 16-pixel line in the middle of the bar: its capitals start 7 down.
        float ty = SY + 7;
        if (v.state() == PhoneView.State.CONNECTED) {
            c.text(t("becom.ui.phone.in_call"), SX + 8, ty, 13, Paint.GREEN);
        } else {
            c.text(clock(), SX + 8, ty, 13, Paint.LIGHT);
        }
        float right = SX + SW - 8;
        float batteryX = right - 21;
        Paint.battery(
            c,
            batteryX,
            SY + 6.5f,
            v.battery()
                .percent(),
            Paint.LIGHT);
        float barsX = batteryX - 6 - 18;
        Paint.bars(c, barsX, SY + 5, v.service());
        float chipX = barsX;
        if (v.phone()
            .meInRange()) {
            // The board's chip, 20 by 13 around "ME".
            chipX -= 6 + 20;
            c.rect(chipX, SY + 5, 20, 13, Paint.CYAN);
            Paint.centered(c, "ME", chipX + 10, SY + 5 + 3, 11, Paint.SCREEN);
        }
        if (v.phone()
            .rooted()) {
            // A rooted phone's chip, 13 square around "#" (docs/app-api.md §7.1).
            chipX -= 6 + 13;
            c.rect(chipX, SY + 5, 13, 13, Paint.Style.DANGER.face);
            Paint.centered(c, "#", chipX + 6.5f, SY + 5 + 3, 11, Paint.WHITE);
        }
    }

    /** A coloured app bar under the status bar, its title with a dark shadow; returns where the page starts. */
    float paintBar(Canvas c, String title, int color, int shadow) {
        float y = SY + STATUS;
        c.rect(SX, y, SW, BAR, color);
        Paint.shadowed(c, title, SX + 8, y + Math.round((BAR - c.lineHeight(16)) / 2), 16, Paint.WHITE, shadow);
        return y + BAR;
    }

    /** Minecraft's time of day as the phone shows it, 24-hour. */
    static String clock() {
        long time = BeCom.proxy.dayTime();
        long ofDay = Math.floorMod(time + 6000, 24000);
        return String.format("%d:%02d", ofDay / 1000, ofDay % 1000 * 60 / 1000);
    }

    static long day() {
        return BeCom.proxy.dayTime() / 24000 + 1;
    }

    // endregion

    // region Home

    /**
     * A home screen app: what it's called, its tile's colour, its icon, its badge (its unread notifications,
     * docs/app-api.md
     * §8.7), and what opening it does.
     */
    private record Tile(String name, int color, int[][] glyph, String luaIcon, String badge, boolean redBadge,
        Runnable open) {}

    /** A tile's badge: its unread count, "9+" past nine; none for none. */
    private static String badge(int unread) {
        return unread <= 0 ? null : unread > 9 ? "9+" : String.valueOf(unread);
    }

    private void paintHome(Canvas c, PhoneView v) {
        paintStatus(c, v);
        // The board's block, 18 under the status bar, its lines 2 apart: the clock's 40-pixel line, the day's 17, the
        // signal's 16, and 14 for an ME network out of range. Each text goes where the board's font puts its capitals
        // in its line, as Minecraft's start at the top of theirs.
        float x = SX + 14;
        float line = SY + STATUS + 18;
        c.text(clock(), x, line + 8, 40, Paint.WHITE);
        line += 40 + 2;
        boolean me = v.phone()
            .kind() == PhoneKind.ME_PHONE.ordinal();
        c.text(
            t(me ? "becom.ui.phone.day_me" : "becom.ui.phone.day", day(), PhoneNumbers.format(v.number())),
            x,
            line + 5,
            14,
            Paint.GREY);
        line += 17 + 2;
        c.text(serviceLine(v), x, line + 4, 13, Paint.level(v.service()));
        line += 16;
        String name = v.phone()
            .meName();
        if (me && !name.isEmpty()
            && !v.phone()
                .meInRange()) {
            line += 2;
            c.text(t("becom.ui.phone.me_out_of_range", name), x, line + 3, 12, Paint.DARK);
            line += 14;
        }
        // The grid: the block's 10 of padding and its own 14 under the block, four columns, a row as tall as its
        // longest name and 16 between rows.
        float rowY = line + 10 + 14;
        List<Tile> tiles = tiles(v);
        if (tiles.isEmpty() && v.phone()
            .rooted()) {
            // A rooted phone comes with no apps at all (docs/app-api.md §7.1).
            for (String hint : Paint.wrap(
                c,
                "No apps yet: a rooted phone gets each one from a computer, with becom root install or becom install.",
                12,
                SW - 28)) {
                c.text(hint, x, rowY + 3, 12, Paint.DIM);
                rowY += 15;
            }
        }
        float column = (SW - 20) / 4;
        for (int first = 0; first < tiles.size(); first += 4) {
            int lines = 1;
            for (int i = first; i < Math.min(tiles.size(), first + 4); i++) {
                // In the middle of its column, on a whole pixel as the board's are.
                float tx = Math.round(SX + 10 + (i % 4) * column + (column - 52) / 2);
                lines = Math.max(lines, paintTile(c, tiles.get(i), tx, rowY, column));
            }
            rowY += 52 + 4 + lines * 16 + 16;
        }
        paintNotices(c, v);
    }

    /** One app: its tile, its badge, and its name in lines of 16 under it. Returns how many lines the name took. */
    private int paintTile(Canvas c, Tile tile, float x, float y, float column) {
        boolean hovered = hover(x, y, 52, 52);
        c.rect(x, y, 52, 52, hovered ? Paint.brighter(tile.color()) : tile.color());
        // The tile's edge: white at 35% on top and left, black at 50% on the bottom and right.
        Paint.bevel(c, x, y, 52, 52, 2, 0x59ffffff, 0x80000000);
        if (tile.luaIcon() == null || !Paint.appIcon(c, x + 14, y + 14, 3, tile.luaIcon())) {
            Paint.glyph(c, x + 14, y + 14, 3, tile.glyph(), Paint.WHITE, tile.color());
        }
        if (tile.badge() != null) {
            // The board's badge hangs 4 past the tile's right and bottom edges.
            float bw = c.width(tile.badge(), 10) + 8;
            float bx = x + 52 + 4 - bw;
            float by = y + 52 + 4 - 14;
            c.rect(bx, by, bw, 14, tile.redBadge() ? 0xff6b55 : 0x6a6a6a);
            c.rect(bx + 1, by + 1, bw - 2, 12, tile.redBadge() ? 0xa8342a : Paint.BLACK);
            Paint.centered(c, tile.badge(), bx + bw / 2, by + 3, 10, tile.redBadge() ? Paint.WHITE : Paint.LIGHT);
        }
        // The name 4 under the tile, in 16-pixel lines with their capitals 4 down.
        List<String> lines = Paint.wrap(c, tile.name(), 13, column);
        float ty = y + 52 + 4 + 4;
        for (String line : lines) {
            Paint.centered(c, line, x + 26, ty, 13, 0xd0d0d0);
            ty += 16;
        }
        hit(x - (column - 52) / 2, y, column, 52 + 4 + lines.size() * 16, tile.open());
        return lines.size();
    }

    private List<Tile> tiles(PhoneView v) {
        List<Tile> tiles = new java.util.ArrayList<>();
        for (AppsView.App a : v.apps()
            .installed()) {
            // A mod's app whose mod is gone stays, greyed out, until it comes back or the holder uninstalls it.
            tiles.add(
                new Tile(
                    a.name(),
                    a.missing() ? Paint.DARK & 0xffffff : a.accent() & 0xffffff,
                    Glyphs.APP,
                    a.icon(),
                    a.missing() ? null : badge(a.unread()),
                    true,
                    () -> apps.openApp(a.id(), "")));
        }
        return tiles;
    }

    /**
     * The cards at the foot of the home screen (docs/app-api.md §8.7): the newest unread notifications, newest at the
     * bottom. Tapping one opens its app on it.
     */
    private void paintNotices(Canvas c, PhoneView v) {
        float bottom = SY + SH - 10;
        List<AppsView.Card> cards = v.apps()
            .cards();
        for (int i = cards.size() - 1; i >= 0; i--) bottom = paintNotice(c, bottom, cards.get(i)) - 6;
    }

    /**
     * One card ending at {@code bottom}: its app's icon, then the notification's title in white, and its text in the
     * board's orange after it. Returns its top.
     */
    private float paintNotice(Canvas c, float bottom, AppsView.Card card) {
        float h = 30;
        float x = SX + 10;
        float w = SW - 20;
        float y = bottom - h;
        c.rect(x, y, w, h, 0x2a3038);
        c.rect(x + 1, y + 1, w - 2, h - 2, hover(x, y, w, h) ? 0x1c2229 : 0x161b21);
        PhoneAppPages.icon(c, card.icon(), card.accent(), x + 7, y + (h - 16) / 2, 16, 12);
        // The board's 13-pixel line inside the card's edge and 6 of padding, its capitals 4 down.
        float ty = y + 1 + 6 + 4;
        String title = Paint.fit(c, card.title(), 13, w - 25 - 8);
        c.text(title, x + 29, ty, 13, Paint.WHITE);
        float tx = x + 29 + c.width(title, 13) + 8;
        if (!card.text()
            .isEmpty()) c.text(Paint.fit(c, card.text(), 13, x + w - 8 - tx), tx, ty, 13, Paint.ORANGE);
        hit(x, y, w, h, () -> apps.openApp(card.app(), card.key()));
        return y;
    }

    /** "High, via Antenna T2", "Max, via the ME network "Base"", or "No service". */
    String serviceLine(PhoneView v) {
        if (v.service() == SignalLevel.NONE) return t("becom.ui.phone.no_service");
        String level = t(
            "becom.level." + v.service()
                .name()
                .toLowerCase(java.util.Locale.ROOT));
        return switch (v.via()
            .kind()) {
            case ANTENNA -> t(
                "becom.ui.phone.via_antenna",
                level,
                v.via()
                    .tier());
            case SATELLITES -> t("becom.ui.phone.via_satellites", level);
            case ME_NETWORK -> v.phone()
                .meName()
                .isEmpty() ? t("becom.ui.phone.via_me", level)
                    : t(
                        "becom.ui.phone.via_me_named",
                        level,
                        v.phone()
                            .meName());
            default -> level;
        };
    }

    // endregion

    // region What the pages share

    @Override
    public boolean key(char typed, int code) {
        return apps.key(typed, code);
    }

    @Override
    public void scroll(int amount) {
        apps.scroll(amount);
    }

    /** The call's video tiles, made once. */
    com.cleanroommc.modularui.api.drawable.IDrawable videoTiles() {
        if (videoTiles == null) videoTiles = BeCom.proxy.videoView(() -> true);
        return videoTiles;
    }

    static AppsView.App installed(PhoneView v, String id) {
        for (AppsView.App a : v.apps()
            .installed())
            if (a.id()
                .equals(id)) return a;
        return null;
    }

    // endregion
}
