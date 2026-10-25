package com.enn3developer.becom.gui.phone.widget;

import java.util.List;
import java.util.Map;

import org.lwjgl.input.Keyboard;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;
import com.enn3developer.becom.logic.app.Clicks;

/**
 * An app's page on the phone's screen (docs/app-api.md §8.5): laid out from its tree every frame and drawn, and what
 * the holder does to it turned into clicks the server checks, each naming its widget by key or by place at the view
 * it was drawn on (§10.1). Scrolling, paging a list, a right-click menu and typing in a field stay on the client
 * until they send something.
 */
public final class AppView {

    /** Where a click goes: the app's message from the widget the click names, with what the holder chose. */
    public interface Sender {

        void send(String widget, String value);
    }

    private final View view = new View();
    private String app = "";
    private long rev;
    private Box screen;
    private Layout layout;
    // The right-click menu: whose, and where it opened.
    private Layout.Target menu;
    private float menuX;
    private float menuY;

    /**
     * Draws {@code page} of app {@code app}, view {@code rev}, in {@code screen}: under the status bar, to the bottom
     * of the phone's screen. {@code accent} is the app's, as its bar has it.
     */
    public void paint(Canvas c, String app, AppTree.Node page, long rev, Box screen, int accent, float mouseX,
        float mouseY, Client client) {
        if (!app.equals(this.app)) {
            view.reset();
            menu = null;
            this.app = app;
        }
        this.rev = rev;
        this.screen = screen;
        long now = System.currentTimeMillis();
        layout = Layout.of(page, screen, PhoneStyle.SCREEN, c, now, view, client);
        Layout.Target hover = menu == null ? layout.at(mouseX, mouseY, false) : null;
        Look look = new Look(PhoneStyle.SCREEN, accent, Paint.lighter(accent), view, now, layout, hover, client);
        layout.paint(c, look);
        if (menu != null) paintMenu(c, mouseX, mouseY);
    }

    /** Forgets what the client kept: the app was closed. */
    public void reset() {
        view.reset();
        menu = null;
        layout = null;
        app = "";
    }

    // region Input

    /** A click at board pixels, {@code button} 1 for the right; true when the page took it. */
    public boolean click(float x, float y, int button, Sender sender) {
        if (layout == null) return false;
        if (menu != null) {
            int item = menuItem(x, y);
            if (item >= 0) sender.send(id(menu, "menu." + (item + 1)), "");
            menu = null;
            return true;
        }
        if (button == 1) {
            Layout.Target t = layout.at(x, y, true);
            if (t == null) return false;
            menu = t;
            menuX = x;
            menuY = y;
            return true;
        }
        Layout.Target t = layout.at(x, y, false);
        if (t == null || t.kind() != Layout.Kind.FOCUS) view.unfocus();
        if (t == null) return false;
        switch (t.kind()) {
            case SEND -> sender.send(id(t, t.part()), "");
            case TOGGLE -> sender.send(
                id(t, null),
                String.valueOf(
                    !t.node()
                        .bool("value", false)));
            case SLIDE -> sender.send(id(t, null), number(SliderPainter.valueAt(t.node(), t.box(), x)));
            case FOCUS -> {
                String name = View.name(t.node(), t.at());
                if (!name.equals(view.focus())) view.focus(
                    name,
                    t.node()
                        .text("value"));
            }
            case TURN -> turn(t);
            case MENU -> {}
        }
        return true;
    }

    /** The wheel over the page, positive up: it scrolls what's under the mouse, a list or the page. */
    public boolean scroll(float x, float y, int amount) {
        if (layout == null) return false;
        Layout.Scroll scroll = layout.scrollAt(x, y);
        if (scroll == null) return false;
        int by = scroll.name()
            .equals(View.name(page(), "")) ? PhoneStyle.SCREEN.wheelNotch : 1;
        int next = view.offset(scroll.name()) - Integer.signum(amount) * by;
        view.setOffset(scroll.name(), Math.max(0, Math.min(scroll.max(), next)));
        return true;
    }

    /**
     * A key, while a field has the keyboard: typing stays on the client, Enter sends the text and Escape lets go.
     * False when no field has it, for the app to hear the key.
     */
    public boolean key(char typed, int code, Sender sender) {
        if (view.focus() == null || layout == null) return false;
        Layout.Placed field = focused();
        if (field == null) {
            view.unfocus();
            return false;
        }
        StringBuilder text = view.typed();
        if (code == Keyboard.KEY_RETURN || code == Keyboard.KEY_NUMPADENTER) {
            sender.send(
                Clicks.id(rev, field.node(), field.at(), null),
                text.toString()
                    .trim());
            view.unfocus();
        } else if (code == Keyboard.KEY_ESCAPE) {
            view.unfocus();
        } else if (code == Keyboard.KEY_BACK) {
            if (text.length() > 0) text.setLength(text.length() - 1);
        } else if (typed >= ' ' && typed != 127 && text.length() < AppTree.MAX_TEXT && fits(field.node(), typed)) {
            text.append(typed);
        }
        return true;
    }

    /** A number field takes what a number is written with. */
    private static boolean fits(AppTree.Node field, char typed) {
        return !"number".equals(field.text("kind")) || Character.isDigit(typed) || typed == '-' || typed == '.';
    }

    private Layout.Placed focused() {
        for (Layout.Placed p : layout.placed()) if (View.name(p.node(), p.at())
            .equals(view.focus())) return p;
        return null;
    }

    private void turn(Layout.Target t) {
        String name = View.name(t.node(), t.at());
        Layout.Scroll scroll = layout.scroll(name);
        int max = scroll == null ? 0 : scroll.max();
        int next = view.offset(name) + 1;
        view.setOffset(name, next > max ? 0 : next);
    }

    private AppTree.Node page() {
        return layout.placed()
            .get(0)
            .node();
    }

    private String id(Layout.Target t, String part) {
        return Clicks.id(rev, t.node(), t.at(), part);
    }

    /** A number as a click sends it: a whole one without its ".0". */
    private static String number(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e15) return String.valueOf((long) v);
        return String.valueOf(v);
    }

    // endregion

    // region The menu

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> items() {
        return (List<Map<String, Object>>) menu.node()
            .get("menu");
    }

    /** Where the menu is: at the mouse, kept on the screen. */
    private Box menuBox() {
        PhoneStyle s = PhoneStyle.SCREEN;
        float h = items().size() * s.menuItem + 2 * s.menuEdge;
        float x = Math.min(menuX, screen.right() - s.menuWidth);
        float y = Math.min(menuY, screen.bottom() - h);
        return new Box(x, y, s.menuWidth, h);
    }

    private int menuItem(float x, float y) {
        Box box = menuBox();
        PhoneStyle s = PhoneStyle.SCREEN;
        if (!box.contains(x, y)) return -1;
        int i = (int) ((y - box.y() - s.menuEdge) / s.menuItem);
        return i >= 0 && i < items().size() ? i : -1;
    }

    private void paintMenu(Canvas c, float mouseX, float mouseY) {
        PhoneStyle s = PhoneStyle.SCREEN;
        Box box = menuBox();
        Paint.box(c, box.x(), box.y(), box.w(), box.h(), s.menuEdge, s.menuFace, s.focus, Paint.STATUS);
        float x = box.x() + s.menuEdge;
        float w = box.w() - 2 * s.menuEdge;
        float y = box.y() + s.menuEdge;
        List<Map<String, Object>> items = items();
        int hovered = menuItem(mouseX, mouseY);
        for (int i = 0; i < items.size(); i++) {
            Map<String, Object> item = items.get(i);
            if (i == hovered) c.rect(x, y, w, s.menuItem - 1, s.menuHover);
            Object tone = item.get("tone");
            c.text(
                Paint.fit(c, String.valueOf(item.get("text")), s.body, w - 2 * s.inset),
                x + s.inset,
                s.capitals(y, s.menuItem - 1, s.body),
                s.body,
                s.tone(tone == null ? null : String.valueOf(tone), s.white, s.white));
            if (i < items.size() - 1) c.rect(x, y + s.menuItem - 1, w, 1, s.menuLine);
            y += s.menuItem;
        }
    }

    // endregion
}
