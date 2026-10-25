package com.enn3developer.becom.gui.phone;

import static com.enn3developer.becom.gui.phone.PhoneUi.SH;
import static com.enn3developer.becom.gui.phone.PhoneUi.STATUS;
import static com.enn3developer.becom.gui.phone.PhoneUi.SW;
import static com.enn3developer.becom.gui.phone.PhoneUi.SX;
import static com.enn3developer.becom.gui.phone.PhoneUi.SY;
import static com.enn3developer.becom.gui.phone.PhoneUi.t;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.PacketBuffer;

import org.lwjgl.input.Keyboard;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.enn3developer.becom.BeCom;
import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.gui.AppsView;
import com.enn3developer.becom.gui.PhoneView;
import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Glyphs;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.gui.phone.widget.AppView;
import com.enn3developer.becom.gui.phone.widget.Box;
import com.enn3developer.becom.gui.phone.widget.Client;
import com.enn3developer.becom.gui.phone.widget.Look;

/**
 * The apps' pages, from the app boards: an app drawn from its widget tree (AppKit, Lua app), the phone's own states
 * around it, and what a computer asks (Install, Publish): an install, a publish, a root or an unroot. Each box is
 * where the board's layout puts it, and each text where the board's font has its capitals.
 */
final class PhoneAppPages {

    private static final int DEFAULT_ACCENT = 0x24504a;
    // BeCom's mint, whatever the app's accent: the loading dots.
    private static final int MINT = 0x55ffaa;
    // The edge of the boards' boxes on the dark screen, and a dialog's inside.
    private static final int EDGE = 0x3a434e;
    private static final int FIELD = 0x06080a;
    private static final int MAX_TEXT = 256;

    private final PhoneUi ui;
    // The open app's page, as the widget renderer draws it.
    private final AppView view = new AppView();
    // The server has shown the app opened last: once it shows it no more, the server closed it, and the page goes.
    private boolean shown;
    // How many times the server brought an app on screen by itself, as this screen last saw: -1 before it saw any.
    private long brought = -1;
    // The publish offer's choice: everyone, or the publisher's team.
    private boolean team;
    // The root uses the owner switched on for the install offered as grantsFor: they start as its app has them.
    private long grantsFor;
    private int grants;

    PhoneAppPages(PhoneUi ui) {
        this.ui = ui;
    }

    static void write(PacketBuffer buf, String s) {
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        int length = Math.min(bytes.length, MAX_TEXT * 4);
        buf.writeVarIntToBuffer(length);
        buf.writeBytes(bytes, 0, length);
    }

    // region Opening

    /** Opens app {@code id}, from its tile, or from its home card {@code notice}: empty for none. */
    void openApp(String id, String notice) {
        ui.app = id;
        view.reset();
        shown = false;
        ui.sender.send(PhoneActions.APP_OPEN, buf -> {
            write(buf, id);
            write(buf, notice);
        });
        ui.page = PhoneUi.Page.APP;
    }

    /**
     * The screen follows the server when it brings an app on by itself, as a call brings its call app (docs/app-api.md
     * §9.3), and when it opens on one.
     */
    void follow(PhoneView v) {
        AppsView.Screen screen = v.apps()
            .screen();
        if (screen.brought() == brought) return;
        brought = screen.brought();
        if (screen.id()
            .isEmpty()
            || ui.page == PhoneUi.Page.APP && screen.id()
                .equals(ui.app))
            return;
        ui.app = screen.id();
        view.reset();
        shown = false;
        ui.page = PhoneUi.Page.APP;
    }

    boolean key(char typed, int code) {
        return ui.page == PhoneUi.Page.APP && (view.key(typed, code, this::event) || appKey(typed, code));
    }

    /** A key with no text box taking it goes to the app on screen, which may want it, as the dialer takes digits. */
    private boolean appKey(char typed, int code) {
        if (ui.page != PhoneUi.Page.APP || code == Keyboard.KEY_ESCAPE) return false;
        String text = typed >= ' ' && typed != 127 ? String.valueOf(typed) : "";
        boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
        ui.sender.send(PhoneActions.APP_KEY, buf -> {
            write(buf, text);
            buf.writeInt(code);
            buf.writeBoolean(shift);
        });
        return true;
    }

    void scroll(int amount) {
        if (ui.page == PhoneUi.Page.APP) view.scroll(ui.mouseX(), ui.mouseY(), amount);
    }

    private void event(String widget, String value) {
        String app = ui.app;
        ui.sender.send(PhoneActions.APP_EVENT, buf -> {
            write(buf, app);
            write(buf, widget);
            write(buf, value.length() > MAX_TEXT ? value.substring(0, MAX_TEXT) : value);
        });
    }

    // endregion

    // region The open app

    /**
     * An app on screen: its page as the widget renderer draws it, from the app bar down, with BeCom's chip on the bar;
     * or, while it has no page, its name on its accent over how it stands.
     */
    void paintApp(Canvas c, PhoneView v) {
        ui.paintStatus(c, v);
        AppsView.App app = PhoneUi.installed(v, ui.app);
        int accent = app == null ? DEFAULT_ACCENT : app.accent() & 0xffffff;
        float y = SY + STATUS + PhoneUi.BAR;
        float footY = SY + SH;
        AppsView.Screen screen = v.apps()
            .screen();
        boolean ours = screen.id()
            .equals(ui.app);
        if (ours) shown = true;
        else if (shown) {
            // The server closed it: its app let Back close it, or it was closed from elsewhere.
            shown = false;
            view.reset();
            ui.page = PhoneUi.Page.HOME;
            return;
        }
        AppsView.State state = ours ? screen.state() : AppsView.State.LOADING;
        if (state == AppsView.State.RUNNING && screen.page() != null) {
            Box area = new Box(SX, SY + STATUS, SW, SH - STATUS);
            view.paint(c, ui.app, screen.page(), screen.rev(), area, accent, ui.mouseX(), ui.mouseY(), client(v));
            ui.hit(
                area.x(),
                area.y(),
                area.w(),
                area.h(),
                () -> view.click(ui.mouseX(), ui.mouseY(), 0, this::event),
                () -> view.click(ui.mouseX(), ui.mouseY(), 1, this::event));
            if (screen.page()
                .bool("bar", true)) paintChip(c, app);
        } else {
            ui.paintBar(c, app == null ? "" : app.name(), accent, Paint.darker(accent, 0.55f));
            paintChip(c, app);
            switch (state) {
                case UNREACHABLE -> paintFailed(
                    c,
                    y,
                    footY,
                    t("becom.ui.app_state.unreachable"),
                    Paint.ORANGE,
                    t("becom.ui.app_state.unreachable.why"),
                    true);
                case CRASHED -> paintFailed(
                    c,
                    y,
                    footY,
                    t("becom.ui.app_state.crashed"),
                    Paint.RED,
                    screen.error(),
                    false);
                default -> paintLoading(c, y, footY);
            }
        }
        if (ours && screen.question()
            .any()) paintQuestion(c, screen.question(), y, footY);
    }

    /**
     * The chip on the app bar is BeCom's, not the app's: what runs it, Lua or a mod, in an 11-pixel line in a 1-pixel
     * frame, 8 in from the end. BeCom's own apps have none.
     */
    private static void paintChip(Canvas c, AppsView.App app) {
        if (app != null && app.system()) return;
        String chip = app != null && app.java() ? "Mod" : "Lua";
        float cw = c.width(chip, 11) + 10;
        float ch = lineOf(11) + 2;
        float cx = SX + SW - 8 - cw;
        float cy = SY + STATUS + (PhoneUi.BAR - ch) / 2;
        Paint.border(c, cx, cy, cw, ch, 1, PhoneUi.LUA_CHIP);
        Paint.centered(c, chip, cx + cw / 2, capitals(cy + 1, lineOf(11), 11), 11, PhoneUi.LUA_CHIP);
    }

    /** What only this client knows that the page shows: the phone's apps' icons, the player's keys, the call. */
    private Client client(PhoneView v) {
        return new Client() {

            @Override
            public Look.App app(String id) {
                AppsView.App app = PhoneUi.installed(v, id);
                if (app != null) return new Look.App(app.accent(), app.icon());
                // Not on the phone: one the store showed its apps, as the App Store's pages name them.
                for (AppsView.Icon icon : v.apps()
                    .icons())
                    if (icon.id()
                        .equals(id)) return new Look.App(icon.accent(), icon.icon());
                return null;
            }

            @Override
            public String key(String bind) {
                return BeCom.proxy.keyName(bind);
            }

            @Override
            public IDrawable video() {
                return BeCom.proxy.inVideoCall() ? ui.videoTiles() : null;
            }
        };
    }

    /**
     * A {@code phone.confirm} over the app: the board's dialog, a box on a dimmed screen with the title, the text and
     * No and Yes; nothing under it takes clicks while it's up.
     */
    private void paintQuestion(Canvas c, AppsView.Question q, float top, float bottom) {
        // Over the app's widgets, it takes their clicks; its buttons, painted after, take theirs.
        ui.hit(SX, top, SW, bottom - top, () -> {});
        c.rect(SX, top, SW, bottom - top, 0xc0000000);
        float w = SW - 40;
        float x = SX + 20;
        List<String> lines = q.text()
            .isEmpty() ? List.of() : Paint.wrap(c, q.text(), 12, w - 20);
        float h = 10 + lineOf(14) + (lines.isEmpty() ? 0 : 6 + lines.size() * lineOf(12)) + 12 + 26 + 10;
        float y = (top + bottom - h) / 2;
        c.rect(x, y, w, h, EDGE);
        c.rect(x + 1, y + 1, w - 2, h - 2, FIELD);
        float ty = y + 10;
        c.text(Paint.fit(c, q.title(), 14, w - 20), x + 10, capitals(ty, lineOf(14), 14), 14, Paint.TEXT);
        ty += lineOf(14);
        if (!lines.isEmpty()) ty += 6;
        for (String line : lines) {
            c.text(line, x + 10, capitals(ty, lineOf(12), 12), 12, Paint.GREY);
            ty += lineOf(12);
        }
        float by = y + h - 10 - 26;
        float bw = (w - 20 - 8) / 2;
        long id = q.id();
        button(c, x + 10, by, bw, 26, Paint.Style.PLAIN, t("becom.ui.app_question.no"), 13);
        ui.hit(x + 10, by, bw, 26, () -> answer(id, false));
        button(c, x + 10 + bw + 8, by, bw, 26, Paint.Style.GO, t("becom.ui.app_question.yes"), 13);
        ui.hit(x + 10 + bw + 8, by, bw, 26, () -> answer(id, true));
    }

    private void answer(long id, boolean yes) {
        ui.sender.send(PhoneActions.APP_ANSWER, buf -> {
            buf.writeLong(id);
            buf.writeBoolean(yes);
        });
    }

    /** Loading, as the kit board draws it: three dots, the lit one going round, over a grey word, 6 apart. */
    private void paintLoading(Canvas c, float top, float bottom) {
        float cx = SX + SW / 2;
        float y = (top + bottom - 6 - 6 - lineOf(12)) / 2;
        long tick = System.currentTimeMillis() / 300 % 3;
        for (int i = 0; i < 3; i++) c.rect(cx - 12 + i * 9, y, 6, 6, i == tick ? MINT : 0x2a5a4a);
        Paint.centered(c, t("becom.ui.app_state.loading"), cx, capitals(y + 6 + 6, lineOf(12), 12), 12, Paint.GREY);
    }

    /**
     * Can't reach it or crashed, as the kit board's states: a coloured title and why under it, 6 apart; and Retry,
     * which opens the app again, where there's something to retry.
     */
    private void paintFailed(Canvas c, float top, float bottom, String title, int color, String why, boolean retry) {
        float cx = SX + SW / 2;
        List<String> lines = why.isEmpty() ? List.of() : Paint.wrap(c, why, 11, SW - 20);
        float h = lineOf(13) + (lines.isEmpty() ? 0 : 6 + lines.size() * lineOf(11)) + (retry ? 6 + 22 : 0);
        float y = (top + bottom - h) / 2;
        Paint.centered(c, title, cx, capitals(y, lineOf(13), 13), 13, color);
        y += lineOf(13);
        if (!lines.isEmpty()) y += 6;
        for (String line : lines) {
            Paint.centered(c, line, cx, capitals(y, lineOf(11), 11), 11, Paint.GREY);
            y += lineOf(11);
        }
        if (!retry) return;
        y += 6;
        // The kit's button, 22 tall: 12 of padding each side of its label and a 2-pixel bevel.
        String label = t("becom.ui.app_state.retry");
        float w = c.width(label, 12) + 28;
        button(c, cx - w / 2, y, w, 22, Paint.Style.PLAIN, label, 12);
        String id = ui.app;
        ui.hit(cx - w / 2, y, w, 22, () -> ui.sender.send(PhoneActions.APP_OPEN, buf -> {
            write(buf, id);
            write(buf, "");
        }));
    }

    // endregion

    // region What the pages share with the home screen

    static String kb(long bytes) {
        return Math.max(1, (bytes + 1023) / 1024) + " KB";
    }

    /**
     * An app's icon on its accent, {@code size} square: its own 8 by 8 art, or the store's default, {@code art} wide
     * in the middle as the boards size each.
     */
    static void icon(Canvas c, String art, int accent, float x, float y, float size, float glyph) {
        int colour = accent == 0 ? DEFAULT_ACCENT : accent & 0xffffff;
        c.rect(x, y, size, size, colour);
        float cell = glyph / 8;
        float inset = (size - glyph) / 2;
        if (!Paint.appIcon(c, x + inset, y + inset, cell, art)) {
            Paint.glyph(c, x + inset, y + inset, cell, Glyphs.APP, 0x8ab4ff, colour);
        }
    }

    // endregion

    // region What a computer asks

    /**
     * What a computer asks the holder (docs/app-api.md §11, §7.1), on the Install and Publish boards: an app to
     * install, with the root uses its owner may grant it as switches; an app to publish under their name; or the phone
     * to root or unroot, which wipes it.
     */
    void paintOffer(Canvas c, PhoneView v) {
        ui.paintStatus(c, v);
        AppsView.Offer offer = v.apps()
            .offer();
        if (offer.id() != grantsFor) {
            grantsFor = offer.id();
            grants = offer.granted();
        }
        float x = SX + 12;
        float w = SW - 24;
        switch (offer.kind()) {
            case ROOT, UNROOT -> paintRoot(c, offer, x, w);
            case PUBLISH -> paintPublish(c, offer, x, w);
            case INSTALL, ROOT_INSTALL -> paintInstall(c, offer, x, w);
        }
    }

    /**
     * The boards' head: the question, the app's icon unless {@code icon} is off, its name, and a line under it, each
     * part {@code gap} apart and the icon 6 more each side. Returns where it ends.
     */
    private float head(Canvas c, String question, AppsView.Offer offer, String name, String under, boolean icon,
        float top, float gap, float w) {
        float cx = SX + SW / 2;
        float y = top;
        Paint.centered(c, question, cx, capitals(y, lineOf(14), 14), 14, Paint.GREY);
        y += lineOf(14) + gap;
        if (icon) {
            icon(c, offer.icon(), offer.accent(), cx - 28, y + 6, 56, 32);
            y += 6 + 56 + 6 + gap;
        }
        Paint.centered(c, Paint.fit(c, name, 22, w), cx, capitals(y, lineOf(22), 22), 22, Paint.WHITE);
        y += lineOf(22) + gap;
        Paint.centered(c, Paint.fit(c, under, 13, w), cx, capitals(y, lineOf(13), 13), 13, Paint.GREY);
        return y + lineOf(13);
    }

    /** Install an app a computer offers: a Lua app, or on a rooted phone any mod's app. */
    private void paintInstall(Canvas c, AppsView.Offer offer, float x, float w) {
        boolean switches = offer.roots() != 0;
        float y = head(
            c,
            offer.kind() == AppsView.Kind.ROOT_INSTALL ? "Install a mod's app?" : "Install an app?",
            offer,
            offer.name(),
            offer.version() + ", by " + offer.author(),
            // The switches need the icon's room.
            !switches,
            SY + STATUS + 26,
            8,
            w);
        y += 14;
        y = tableRow(c, x, y, w, "From", offer.where());
        y = tableRow(c, x, y, w, "Size", kb(offer.size()));
        y += 12;
        if (switches) y = grantRows(c, offer, x, y, w);
        else if (offer.kind() == AppsView.Kind.INSTALL) notice(
            c,
            x,
            y,
            w,
            "Not from the App Store. Install it only if you trust whoever runs that computer.",
            0x6a5a1a,
            0x2a2210,
            Paint.ORANGE,
            0xffcc66);
        answers(c, offer, x, w, "Cancel", Paint.Style.GO, "Install");
    }

    /**
     * The root uses an install asks for, as the switches its phone's owner sets (docs/app-api.md §7.1): each one's line
     * of what it lets the app do, 12-pixel lines in 15, its pill on the right.
     */
    private float grantRows(Canvas c, AppsView.Offer offer, float x, float y, float w) {
        c.text("Allow it to", x, capitals(y, lineOf(12), 12), 12, Paint.SECTION);
        y += lineOf(12) + 4;
        for (Use use : Use.VALUES) {
            if ((offer.roots() & use.bit()) == 0) continue;
            List<String> lines = Paint.wrap(c, use.does(), 12, w - 36 - 8);
            float h = Math.max(18, lines.size() * 15) + 12;
            if (ui.hover(x, y, w, h)) c.rect(x, y, w, h, 0x161b21);
            float ly = y + (h - lines.size() * 15) / 2;
            for (String line : lines) {
                c.text(line, x, capitals(ly, 15, 12), 12, Paint.TEXT);
                ly += 15;
            }
            int bit = use.bit();
            Paint.pill(c, x + w - 36, y + (h - 18) / 2, (grants & bit) != 0);
            ui.hit(x, y, w, h, () -> grants ^= bit);
            y += h;
            c.rect(x, y, w, 1, Paint.LINE);
            y += 1;
        }
        return y;
    }

    /** Publish an app to the App Store under this player's name, to everyone or their team. */
    private void paintPublish(Canvas c, AppsView.Offer offer, float x, float w) {
        float y = head(
            c,
            "Publish to the App Store?",
            offer,
            offer.name() + " " + offer.version(),
            "under your name, " + offer.author(),
            true,
            SY + STATUS + 24,
            6,
            w);
        y += 12;
        y = tableRow(c, x, y, w, "From", offer.where());
        y = tableRow(c, x, y, w, "Uses", usesWords(offer.uses()));
        // Who can find it, 12 under the table and 4 over the choice: two halves 26 tall, each in its own edge.
        y += 12;
        c.text("Who can find it", x, capitals(y, lineOf(12), 12), 12, Paint.GREY);
        y += lineOf(12) + 4;
        float half = w / 2;
        for (int i = 0; i < 2; i++) {
            boolean chosen = (i == 1) == team;
            float sx = x + i * half;
            c.rect(sx, y, half, 26, EDGE);
            c.rect(
                sx + 1,
                y + 1,
                half - 2,
                24,
                chosen ? Paint.TEXT : ui.hover(sx, y, half, 26) ? 0x2a323c : Paint.LINE);
            Paint.centered(
                c,
                i == 0 ? "Everyone" : "My team",
                sx + half / 2,
                capitals(y + 1, 24, 13),
                13,
                chosen ? Paint.SCREEN : Paint.LIGHT);
            boolean toTeam = i == 1;
            ui.hit(sx, y, half, 26, () -> team = toTeam);
        }
        answers(c, offer, x, w, "Cancel", Paint.Style.STORE, "Publish");
    }

    /** Root or unroot the phone, for its owner: either one wipes it (docs/app-api.md §7.1). */
    private void paintRoot(Canvas c, AppsView.Offer offer, float x, float w) {
        boolean root = offer.kind() == AppsView.Kind.ROOT;
        float cx = SX + SW / 2;
        float y = SY + STATUS + 26;
        Paint.centered(
            c,
            root ? "Root this phone?" : "Unroot this phone?",
            cx,
            capitals(y, lineOf(14), 14),
            14,
            Paint.GREY);
        y += lineOf(14) + 8 + 6;
        // The status bar's chip, as big as an app's icon.
        c.rect(cx - 28, y, 56, 56, Paint.Style.DANGER.face);
        Paint.centered(c, "#", cx, capitals(y, 56, 22), 22, Paint.WHITE);
        y += 56 + 6 + 8;
        Paint.centered(c, "It wipes the phone", cx, capitals(y, lineOf(22), 22), 22, Paint.WHITE);
        y += lineOf(22) + 14;
        y = tableRow(c, x, y, w, "From", offer.where());
        y += 12;
        y = notice(
            c,
            x,
            y,
            w,
            "Every app goes, with its files, and so do the call history, the blocked list and every setting.",
            0x6a2a24,
            0x2a1412,
            Paint.RED,
            0xff9a8a);
        y += 12;
        String after = root
            ? "A rooted phone has no apps at all, not even Phone. You install each one from a computer, and choose"
                + " which may do what only BeCom's own apps can."
            : "BeCom's own apps come back, freshly installed, and no other app may do what only they can.";
        for (String line : Paint.wrap(c, after, 12, w)) {
            c.text(line, x, capitals(y, 15, 12), 12, Paint.DIM);
            y += 15;
        }
        answers(c, offer, x, w, "Cancel", Paint.Style.DANGER, root ? "Root" : "Unroot");
    }

    /** A notice box: 15-pixel lines of 12 in a box of {@code edge}, 6 and 8 of padding, a square 3 down beside them. */
    private static float notice(Canvas c, float x, float y, float w, String text, int edge, int inside, int square,
        int color) {
        List<String> lines = Paint.wrap(c, text, 12, w - 34);
        float h = 1 + 6 + lines.size() * 15 + 6 + 1;
        c.rect(x, y, w, h, edge);
        c.rect(x + 1, y + 1, w - 2, h - 2, inside);
        c.rect(x + 1 + 8, y + 1 + 6 + 3, 8, 8, square);
        float ly = y + 1 + 6;
        for (String line : lines) {
            c.text(line, x + 1 + 8 + 8 + 8, capitals(ly, 15, 12), 12, color);
            ly += 15;
        }
        return y + h;
    }

    /** The boards' two answers at the foot, 34 tall and 8 apart: no on the left, yes in {@code style} on the right. */
    private void answers(Canvas c, AppsView.Offer offer, float x, float w, String no, Paint.Style style, String yes) {
        float by = SY + SH - 14 - 34;
        float bw = (w - 8) / 2;
        long id = offer.id();
        button(c, x, by, bw, 34, Paint.Style.PLAIN, no, 15);
        ui.hit(x, by, bw, 34, () -> answerOffer(id, false));
        float ax = x + bw + 8;
        button(c, ax, by, bw, 34, style, yes, 15);
        ui.hit(ax, by, bw, 34, () -> answerOffer(id, true));
    }

    private void answerOffer(long id, boolean accept) {
        boolean toTeam = team;
        int granted = grants;
        ui.sender.send(PhoneActions.OFFER_ANSWER, buf -> {
            buf.writeLong(id);
            buf.writeBoolean(accept);
            buf.writeBoolean(toTeam);
            buf.writeInt(granted);
        });
        team = false;
    }

    /** A row of the offer's table: the grey key and the value on the right in a 16-pixel line, 3 round it, a line. */
    private static float tableRow(Canvas c, float x, float y, float w, String key, String value) {
        float ty = capitals(y + 3, lineOf(13), 13);
        c.text(key, x, ty, 13, Paint.GREY);
        Paint.right(c, Paint.fit(c, value, 13, w - c.width(key, 13) - 8), x + w, ty, 13, Paint.TEXT);
        float foot = y + 3 + lineOf(13) + 3;
        c.rect(x, foot, w, 1, Paint.LINE);
        return foot + 1;
    }

    /** "Network, Notifications", or "Nothing", for an app's Use bits. */
    static String usesWords(int bits) {
        List<String> words = new ArrayList<>();
        for (Use use : Use.VALUES) if ((bits & use.bit()) != 0) words.add(use.title());
        return words.isEmpty() ? "Nothing" : String.join(", ", words);
    }

    // endregion

    // region What the pages share

    /** A button of the boards: a face in a 2-pixel bevel, its label in the middle with a black shadow. */
    private void button(Canvas c, float x, float y, float w, float h, Paint.Style style, String label, float size) {
        int face = ui.hover(x, y, w, h) ? Paint.brighter(style.face) : style.face;
        Paint.box(c, x, y, w, h, 2, face, style.light, style.dark);
        float tx = x + (w - c.width(label, size)) / 2;
        Paint.shadowed(c, label, tx, capitals(y + 2, h - 4, size), size, Paint.WHITE, Paint.BLACK);
    }

    /** The boards' line at a font size: their font's normal one, a fifth more than the size, in whole pixels. */
    private static float lineOf(float size) {
        return Math.round(size * 1.2f);
    }

    /**
     * Where text at {@code size} starts in the middle of a line {@code box} tall at {@code top}: where the boards' font
     * has its capitals in its own line, since Minecraft's starts at the top of its capitals.
     */
    private static float capitals(float top, float box, float size) {
        int down = switch (Math.round(size)) {
            case 11, 12 -> 3;
            case 13, 15 -> 4;
            case 18, 22 -> 6;
            default -> 5;
        };
        return top + (box - lineOf(size)) / 2 + down;
    }

    // endregion
}
