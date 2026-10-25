package com.enn3developer.becom.gui.paint;

/** How wide text is, which only the client's font knows: what a layout measures text by, with no GL. */
public interface Font {

    /** How wide {@code text} is at {@code size}, in board pixels. */
    float width(String text, float size);
}
