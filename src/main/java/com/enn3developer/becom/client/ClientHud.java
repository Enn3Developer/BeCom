package com.enn3developer.becom.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.GuiIngameForge;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import org.lwjgl.opengl.GL11;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.enn3developer.becom.config.BeComConfig;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.gui.phone.widget.Box;
import com.enn3developer.becom.gui.phone.widget.Client;
import com.enn3developer.becom.gui.phone.widget.HudLayout;
import com.enn3developer.becom.gui.phone.widget.Layout;
import com.enn3developer.becom.gui.phone.widget.Look;
import com.enn3developer.becom.gui.phone.widget.PhoneStyle;
import com.enn3developer.becom.gui.phone.widget.View;
import com.enn3developer.becom.item.ItemCarriedPhone;
import com.enn3developer.becom.logic.app.AppTree;
import com.enn3developer.becom.packet.HudPacket;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * The apps' HUD (docs/app-api.md §8.6): the panels of the first phone the player carries, as the server last sent
 * them, kept until the next, and drawn on the phone screen's painters in the HUD's style. It hides behind any open
 * screen but chat, and with F1, as Minecraft's own HUD does.
 */
public final class ClientHud {

    // A HUD board pixel is three quarters of a GUI pixel, as the phone screen's is.
    private static final float SCALE = 0.75f;
    private static final IDrawable VIDEO = (context, x, y, width, height, theme) -> VideoRenderer
        .drawScreenView(x, y, width, height, true);

    // What the HUD's widgets know of the client: the holder's keys and the call's video; there's no app icon on a HUD.
    private static final Client CLIENT = new Client() {

        @Override
        public Look.App app(String id) {
            return null;
        }

        @Override
        public String key(String bind) {
            return ClientPhone.keyName(bind);
        }

        @Override
        public IDrawable video() {
            return ClientVideo.state()
                .active() ? VIDEO : null;
        }
    };

    private static volatile HudPacket shown;

    /** What the HUD shows from now on. */
    public static void set(HudPacket packet) {
        shown = packet;
    }

    public static void reset() {
        shown = null;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        HudPacket hud = shown;
        if (event.type != RenderGameOverlayEvent.ElementType.ALL || hud == null
            || hud.apps()
                .isEmpty())
            return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.hideGUI || mc.currentScreen != null && !(mc.currentScreen instanceof GuiChat)) return;
        int screenWidth = event.resolution.getScaledWidth();
        int screenHeight = event.resolution.getScaledHeight();
        List<HudLayout.Panel> panels = new ArrayList<>();
        for (HudPacket.Panels app : hud.apps())
            for (AppTree.Node panel : app.panels()) panels.add(new HudLayout.Panel(panel, app.accent()));
        int[] window = VideoRenderer.window(screenWidth, screenHeight);
        HudLayout.Screen screen = new HudLayout.Screen(
            screenWidth / SCALE,
            screenHeight / SCALE,
            ClientConfig.videoCorner()
                .name()
                .toLowerCase(Locale.ROOT),
            SignalBars.right(screenWidth) / SCALE,
            (screenHeight - Math.max(GuiIngameForge.left_height, GuiIngameForge.right_height)) / SCALE,
            window == null ? null
                : new Box(window[0] / SCALE, window[1] / SCALE, window[2] / SCALE, window[3] / SCALE));
        ItemStack held = mc.thePlayer == null ? null : mc.thePlayer.getHeldItem();
        boolean inHand = ItemCarriedPhone.is(held) && ItemCarriedPhone.number(held) == hud.number();
        GL11.glPushMatrix();
        GL11.glScalef(SCALE, SCALE, 1);
        GlCanvas canvas = new GlCanvas(SCALE, null);
        long now = System.currentTimeMillis();
        View view = new View();
        for (HudLayout.Shown panel : HudLayout.place(
            panels,
            screen,
            BeComConfig.get()
                .hudPanels(),
            inHand,
            canvas,
            now,
            CLIENT)) {
            Layout layout = Layout.of(panel.node(), panel.box(), PhoneStyle.HUD, canvas, now, view, CLIENT);
            Look look = new Look(
                PhoneStyle.HUD,
                panel.accent(),
                Paint.lighter(panel.accent()),
                view,
                now,
                layout,
                null,
                CLIENT);
            layout.paint(canvas, look);
        }
        GL11.glPopMatrix();
        GL11.glColor4f(1, 1, 1, 1);
    }

}
