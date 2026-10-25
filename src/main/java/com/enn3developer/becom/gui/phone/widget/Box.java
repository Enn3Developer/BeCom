package com.enn3developer.becom.gui.phone.widget;

/** Where the layout put a widget, or a part of one, in board pixels. */
public record Box(float x, float y, float w, float h) {

    public float right() {
        return x + w;
    }

    public float bottom() {
        return y + h;
    }

    public boolean contains(float px, float py) {
        return px >= x && py >= y && px < x + w && py < y + h;
    }
}
