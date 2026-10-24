package com.enn3developer.becom.api;

import java.util.ArrayList;
import java.util.List;

/** What {@link PhoneApp#hud} returns (docs/app-api.md §8.6): panels on the holder's HUD, or none. */
public final class Hud {

    /** No panels. */
    public static final Hud NONE = new Hud(List.of());

    private final List<Ui.Panel> panels;

    private Hud(List<Ui.Panel> panels) {
        this.panels = panels;
    }

    public static Hud of(Ui.Panel... panels) {
        return of(List.of(panels));
    }

    public static Hud of(List<Ui.Panel> panels) {
        return panels.isEmpty() ? NONE : new Hud(List.copyOf(panels));
    }

    /** The panels as plain data, as a Lua app's {@code hud} returns them; nil for none. */
    public Value toValue() {
        if (panels.isEmpty()) return Value.NIL;
        List<Object> out = new ArrayList<>();
        for (Ui.Panel panel : panels) out.add(panel.plain());
        return Value.of(out);
    }
}
