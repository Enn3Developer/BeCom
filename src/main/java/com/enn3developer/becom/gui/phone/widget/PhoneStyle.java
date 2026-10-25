package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Paint;

/**
 * Every measure and colour the widget renderer uses (docs/app-api.md §8.5), in board pixels, read off the design
 * boards' pages once: one look for the phone's screen, one for the HUD. No painter has a number of its own, so
 * changing how every row looks is one edit here.
 */
public final class PhoneStyle {

    // region Type: the board's font sizes, each line 1.2 of its size

    /** Body text, a row's title, a value. */
    public final float body;
    /** Small text: an inline number, a list's page count, a small text. */
    public final float small;
    /** A row's grey line under its title, a section's heading, a chip, a control's name. */
    public final float tiny;
    public final float heading;
    public final float big;
    public final float button;
    /** The app bar's title. */
    public final float title;
    /** A field's text, a progress bar's label, a tab. */
    public final float field;
    public final float display;

    // endregion

    // region Space

    /** Between the screen's edge and what's on the page, either side. */
    public final float inset;
    /** Between children side by side, and between a grid's cells, unless the row says. */
    public final float gap;
    public final float bar;
    public final float headingAbove;
    public final float headingBelow;
    /** Above and under a line of text. */
    public final float textPad;
    public final float sectionAbove;
    public final float sectionBelow;
    /**
     * The boards' row: at least this tall, its text this far from its top and bottom, its grey lines this far apart.
     */
    public final float row;
    public final float rowPad;
    public final float rowGap;
    /** What a padded row has more, over and under. */
    public final float padded;
    /** A row with a face, a chip or an icon before its text: at least this tall, and its lead this big. */
    public final float leadRow;
    public final float lead;
    public final float leadGap;
    public final float buttonHeight;
    public final float buttonPad;
    public final float bevel;
    public final float fieldHeight;
    public final float fieldPad;
    public final float barHeight;
    public final float barGap;
    public final float barPad;
    public final float pillWidth;
    public final float pillHeight;
    public final float action;
    public final float control;
    public final float controlLarge;
    public final float controlGap;
    /** How much of a control's square its glyph takes. */
    public final float controlGlyph;
    public final float stepperButton;
    public final float stepperValue;
    public final float optionHeight;
    public final float tabHeight;
    public final float tabLine;
    /** A tab's text keeps this far from its edges. */
    public final float tabPad;
    public final float pagerHeight;
    public final float listFoot;
    public final float menuWidth;
    public final float menuItem;
    public final float menuEdge;
    public final float dividerPad;
    public final float space;
    public final float chartHeight;
    public final float meterWidth;
    public final float meterHeight;
    public final float shareRow;
    public final float shareName;
    public final float shareLabel;
    public final float shareBar;
    public final float itemIcon;
    public final float imageCell;
    public final float badgePadX;
    public final float badgePadY;
    public final float displayHeight;
    public final float appIconSmall;
    public final float appIconMedium;
    public final float appIconLarge;
    public final float glyphCell;
    /**
     * The app bar's title, this far from the bar's left end; and the room the shell keeps at its right for its chip.
     */
    public final float titleInset;
    public final float chipRoom;
    /** Between big text and the small text after it. */
    public final float subGap;
    /** A badge's glyph's cell, and its gap to the badge's text. */
    public final float badgeCell;
    public final float badgeGlyphGap;
    /** A share's icon's cell, and the room the icon takes before the name. */
    public final float shareCell;
    public final float shareIcon;
    /** How many times bigger big signal bars are. */
    public final float bigBars;
    /** A search field's lens, this many across. */
    public final float lens;
    /** A slider's knob. */
    public final float knobWidth;
    public final float knobHeight;
    /** A row's glyph lead's cell; its chevron, and the chevron's gap to a count; its action button's glyph. */
    public final float entryGlyphCell;
    public final float chevronWidth;
    public final float chevronHeight;
    public final float countGap;
    public final float actionGlyph;
    /** The display's cursor: this wide, and this far after the digits. */
    public final float caret;
    /** A cursor shows for this long, then hides for as long. */
    public final long blinkMillis;
    /** An item's icon's room around it. */
    public final float itemPad;
    /** How much of an app's icon its glyph takes, in the middle. */
    public final float iconGlyph;
    /** A line chart's dots. */
    public final float chartDot;
    /** The widest the call's video is: on the HUD, the corner window's 96 GUI pixels; on a page, all it's given. */
    public final float videoWidth;
    /** How far the wheel scrolls the page a notch. */
    public final int wheelNotch;
    /** A HUD panel's edge and padding, and between its widgets and between panels. */
    public final float panelEdge;
    public final float panelPadX;
    public final float panelPadY;
    public final float panelGap;
    public final float panelWidth;
    public final float margin;

    // endregion

    // region Colour

    public final int background;
    public final int text;
    public final int white;
    public final int grey;
    public final int dark;
    public final int line;
    public final int hover;
    public final int headingColour;
    public final int sectionColour;
    public final int fieldFace;
    public final int fieldEdge;
    public final int focus;
    public final int cursor;
    public final int track;
    /** What a plain bar fills with: the kit board's orange. */
    public final int barColour;
    public final int panel;
    /** What a page's tone tints its background to. */
    public final int goodPage;
    public final int badPage;
    public final int infoPage;
    public final int warnPage;
    public final int dimmed;
    public final int menuFace;
    public final int menuHover;
    public final int menuLine;
    public final int actionEdge;
    public final int actionFace;
    public final int actionHover;
    public final int chip;

    // endregion

    private PhoneStyle(boolean hud) {
        body = 14;
        small = 12;
        tiny = 11;
        heading = 15;
        big = 30;
        button = hud ? 13 : 15;
        title = 16;
        field = 13;
        display = 28;

        inset = 10;
        gap = 8;
        bar = 32;
        headingAbove = 8;
        headingBelow = 2;
        textPad = 2;
        sectionAbove = 10;
        sectionBelow = 4;
        row = 31;
        rowPad = 7;
        rowGap = 2;
        padded = 2;
        leadRow = 40;
        lead = 24;
        leadGap = 10;
        buttonHeight = 32;
        buttonPad = 6;
        bevel = 2;
        fieldHeight = 26;
        fieldPad = 6;
        barHeight = 8;
        barGap = 3;
        barPad = 4;
        pillWidth = 36;
        pillHeight = 18;
        action = 30;
        control = 44;
        controlLarge = 64;
        controlGap = 4;
        controlGlyph = 20f / 44;
        stepperButton = 26;
        stepperValue = 40;
        optionHeight = 26;
        tabHeight = 28;
        tabLine = 2;
        tabPad = 2;
        pagerHeight = 30;
        listFoot = 26;
        menuWidth = 144;
        menuItem = 30;
        menuEdge = 2;
        dividerPad = 4;
        space = 8;
        chartHeight = 40;
        meterWidth = 20;
        meterHeight = 60;
        shareRow = 20;
        shareName = 78;
        shareLabel = 34;
        shareBar = 6;
        itemIcon = 16;
        imageCell = 2;
        badgePadX = 4;
        badgePadY = 2;
        displayHeight = 48;
        appIconSmall = 16;
        appIconMedium = 32;
        appIconLarge = 48;
        glyphCell = 2;
        titleInset = 8;
        chipRoom = 40;
        subGap = 6;
        badgeCell = 1.25f;
        badgeGlyphGap = 3;
        shareCell = 1.5f;
        shareIcon = 16;
        bigBars = 2;
        lens = 7;
        knobWidth = 8;
        knobHeight = 14;
        entryGlyphCell = 1.75f;
        chevronWidth = 6;
        chevronHeight = 11;
        countGap = 5;
        actionGlyph = 14;
        caret = 2;
        blinkMillis = 500;
        itemPad = 1;
        iconGlyph = 0.75f;
        chartDot = 2;
        videoWidth = hud ? 128 : Float.MAX_VALUE;
        wheelNotch = 20;
        panelEdge = hud ? 1.5f : 0;
        panelPadX = 7;
        panelPadY = 5;
        panelGap = 4;
        panelWidth = 220;
        margin = 6;

        background = Paint.SCREEN;
        text = Paint.TEXT;
        white = Paint.WHITE;
        grey = Paint.GREY;
        dark = Paint.DARK;
        line = Paint.LINE;
        hover = 0x141a20;
        headingColour = 0x55ffaa;
        sectionColour = Paint.SECTION;
        fieldFace = 0x06080a;
        fieldEdge = 0x3a434e;
        focus = 0x4a5560;
        cursor = Paint.GREEN;
        track = Paint.LINE;
        barColour = Paint.ORANGE;
        panel = 0xD9101010;
        goodPage = 0x0e2614;
        badPage = 0x2a0e0c;
        infoPage = 0x0c1f2a;
        warnPage = 0x2a1f0a;
        dimmed = 0x800d1014;
        menuFace = Paint.LINE;
        menuHover = 0x2a323c;
        menuLine = 0x2a3038;
        actionEdge = 0x2f8a3a;
        actionFace = 0x1f3a24;
        actionHover = 0x2a5a32;
        chip = 0x3a3a3a;
    }

    /** The phone's screen, from its boards. */
    public static final PhoneStyle SCREEN = new PhoneStyle(false);
    /** The HUD's, from the HUD board: the screen's look, drawn in panels at the HUD's scale. */
    public static final PhoneStyle HUD = new PhoneStyle(true);

    /** A line of text at {@code size}: the board's font's, 1.2 of its size. */
    public float line(float size) {
        return Math.round(size * 1.2f);
    }

    /**
     * Where text at {@code size} starts to sit in the middle of a line {@code box} tall at {@code top}: where the
     * boards' font has its capitals in its line, as Minecraft's starts at the top of its capitals.
     */
    public float capitals(float top, float box, float size) {
        int down = switch (Math.round(size)) {
            case 11, 12 -> 3;
            case 13, 15 -> 4;
            case 18, 22 -> 6;
            default -> 5;
        };
        return top + (box - line(size)) / 2 + down;
    }

    /** A tone's colour (docs/app-api.md §8): {@code accent} is the app's, made light enough to read. */
    public int tone(String tone, int accent, int plain) {
        return switch (tone == null ? "plain" : tone) {
            case "dim" -> grey;
            case "good" -> Paint.GREEN;
            case "info" -> Paint.CYAN;
            case "warn" -> Paint.ORANGE;
            case "bad" -> Paint.RED;
            case "accent" -> accent;
            default -> plain;
        };
    }

    /** What a page's tone tints the screen to. */
    public int page(String tone) {
        return switch (tone == null ? "plain" : tone) {
            case "good" -> goodPage;
            case "bad" -> badPage;
            case "info" -> infoPage;
            case "warn" -> warnPage;
            default -> background;
        };
    }

    /** A button's look by its {@code style}; {@code flat} and {@code key} are drawn as {@code plain}'s face. */
    public Paint.Style buttonStyle(String style) {
        return switch (style == null ? "plain" : style) {
            case "go" -> Paint.Style.GO;
            case "warn" -> Paint.Style.WARN;
            case "danger" -> Paint.Style.DANGER;
            case "on" -> Paint.Style.ON;
            default -> Paint.Style.PLAIN;
        };
    }
}
