package com.enn3developer.becom.api;

import java.util.List;
import java.util.Map;

/**
 * What {@link PhoneApp#view} returns (docs/app-api.md §8.1): a title in the app bar, on the app's accent, a body, a
 * column, and a foot pinned to the bottom of the screen. Made by {@link Ui#page}.
 */
public final class Page extends Ui.Node<Page> {

    private final boolean titled;
    private Value foot;

    Page(String title) {
        super("page");
        titled = title != null;
        if (titled) set("title", title);
    }

    public Page add(Ui.Widget<?>... widgets) {
        return adding(widgets);
    }

    public Page add(List<? extends Ui.Widget<?>> widgets) {
        return adding(widgets);
    }

    /** {@code false} drops the app bar, leaving only the status bar over the page. */
    public Page bar(boolean bar) {
        return set("bar", bar);
    }

    /** Tints the whole page's background, as the incoming-call screen's. */
    public Page tone(Tone tone) {
        return set("tone", Ui.word(tone));
    }

    /** Widgets pinned to the bottom of the screen: the dialer's Call, an app's Uninstall. */
    public Page foot(Ui.Widget<?>... widgets) {
        Ui.Column column = Ui.column(widgets);
        foot = Value.of(
            column.plain()
                .entrySet()
                .stream()
                .filter(e -> e.getKey() instanceof Long)
                .map(Map.Entry::getValue)
                .toList());
        return this;
    }

    @Override
    Map<Object, Object> plain() {
        Map<Object, Object> t = super.plain();
        if (foot != null) t.put("foot", foot);
        // Untitled, it's the shorthand for a page titled with the app's name, which the host fills in.
        if (!titled) t.remove("type");
        return t;
    }
}
