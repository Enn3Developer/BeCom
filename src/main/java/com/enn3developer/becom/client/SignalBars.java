package com.enn3developer.becom.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.util.StatCollector;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import org.lwjgl.opengl.GL11;

import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.SignalLevel;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * Signal bars next to the hotbar while the player is in a call or holds a phone, as on the HUD board: one bar per
 * level, Low to Max, lit in the level's colour up to the level they hear the call at, or else to the service of the
 * phone they carry, with the level's word over them; "No service" and an x when it has none.
 */
public final class SignalBars {

    private static final int BARS = 4;
    private static final int BAR_WIDTH = 2;
    private static final int GAP = 1;
    // Just right of the hotbar, which is 182 pixels wide and centred.
    private static final int HOTBAR_HALF_WIDTH = 91;
    private static final int MARGIN = 6;
    private static final int LIT = 0xFFE0E0E0;
    private static final int UNLIT = 0x80404040;
    private static final int NO_SERVICE = 0xFFFF5555;

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.HOTBAR) return;
        SignalLevel level = ClientPhone.callLevel();
        if (level == null) level = ClientPhone.heldService();
        if (level == null) return;
        int left = left(event.resolution.getScaledWidth());
        int bottom = event.resolution.getScaledHeight() - 4;
        int colour = level == SignalLevel.NONE ? NO_SERVICE : 0xFF000000 | Paint.level(level);
        for (int i = 0; i < BARS; i++) {
            int height = 3 + 2 * i;
            int x = left + i * (BAR_WIDTH + GAP);
            Gui.drawRect(x, bottom - height, x + BAR_WIDTH, bottom, i < level.ordinal() ? colour : UNLIT);
        }
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        if (level == SignalLevel.NONE)
            font.drawStringWithShadow("x", left + BARS * (BAR_WIDTH + GAP) + 1, bottom - 8, NO_SERVICE);
        // The level's word over the bars, at half size.
        GL11.glPushMatrix();
        GL11.glTranslatef(left, bottom - 9 - 2 - 5, 0);
        GL11.glScalef(0.5f, 0.5f, 1);
        font.drawStringWithShadow(word(level), 0, 0, colour);
        GL11.glPopMatrix();
        GL11.glColor4f(1, 1, 1, 1);
    }

    private static int left(int screenWidth) {
        return screenWidth / 2 + HOTBAR_HALF_WIDTH + MARGIN;
    }

    private static String word(SignalLevel level) {
        return StatCollector.translateToLocal(
            level == SignalLevel.NONE ? "becom.hud.no_service"
                : "becom.level." + level.name()
                    .toLowerCase(java.util.Locale.ROOT));
    }

    /**
     * Where the bars end on a screen {@code screenWidth} GUI pixels wide, the x or the widest word over them included,
     * whether they're showing or not: the HUD's panels beside the hotbar go past it.
     */
    public static int right(int screenWidth) {
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        int widest = BARS * (BAR_WIDTH + GAP) + 1 + font.getStringWidth("x");
        for (SignalLevel level : SignalLevel.values()) widest = Math.max(widest, font.getStringWidth(word(level)) / 2);
        return left(screenWidth) + widest;
    }

    /** Draws the bars from {@code (left, bottom)}; nothing at None, so a screen shows them only during a call. */
    public static void draw(int left, int bottom, SignalLevel level) {
        if (level != SignalLevel.NONE) bars(left, bottom, level);
    }

    private static void bars(int left, int bottom, SignalLevel level) {
        for (int i = 0; i < BARS; i++) {
            int height = 3 + 2 * i;
            int x = left + i * (BAR_WIDTH + GAP);
            // LOW is ordinal 1, so it lights the first bar.
            Gui.drawRect(x, bottom - height, x + BAR_WIDTH, bottom, i < level.ordinal() ? LIT : UNLIT);
        }
    }
}
