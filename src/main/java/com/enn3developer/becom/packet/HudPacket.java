package com.enn3developer.becom.packet;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import net.minecraft.network.PacketBuffer;

import com.enn3developer.becom.BeCom;
import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.gui.AppsView;
import com.enn3developer.becom.logic.app.AppTree;
import com.enn3developer.becom.logic.phone.PhoneRecord;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * What the player's HUD shows (docs/app-api.md §8.6): the panels the apps of the first phone they carry returned, in
 * the order they stack, and the phone's {@code video_corner}, which {@code "corner"} is; sent when they change and kept
 * on the client until the next.
 */
public final class HudPacket implements IMessage {

    /** One app's panels, and its accent, for an edge in its {@code accent} tone. */
    public record Panels(String app, int accent, List<AppTree.Node> panels) {}

    // An app's id is at most 32 characters, and a corner's name 12; a longer one is cut rather than trusted.
    private static final int MAX_ID_BYTES = 128;

    private int number = -1;
    private String corner = PhoneRecord.DEFAULT_CORNER;
    private List<Panels> apps = List.of();

    public HudPacket() {}

    /** Phone {@code number}'s apps' panels and its corner; -1 and none for a player who carries no phone. */
    public HudPacket(int number, String corner, List<Panels> apps) {
        this.number = number;
        this.corner = corner;
        this.apps = apps;
    }

    public int number() {
        return number;
    }

    /** The corner {@code "corner"} panels stand in: one of {@link PhoneRecord#CORNERS}. */
    public String corner() {
        return corner;
    }

    public List<Panels> apps() {
        return apps;
    }

    @Override
    public void toBytes(ByteBuf out) {
        PacketBuffer buf = new PacketBuffer(out);
        buf.writeInt(number);
        text(buf, corner);
        List<Panels> sent = apps.size() > AppsView.MAX_INSTALLED ? apps.subList(0, AppsView.MAX_INSTALLED) : apps;
        buf.writeByte(sent.size());
        for (Panels p : sent) {
            text(buf, p.app());
            buf.writeInt(p.accent());
            AppsView.tree(buf, AppTree.plain(p.panels()));
        }
    }

    @Override
    public void fromBytes(ByteBuf in) {
        PacketBuffer buf = new PacketBuffer(in);
        number = buf.readInt();
        String named = text(buf);
        corner = PhoneRecord.CORNERS.contains(named) ? named : PhoneRecord.DEFAULT_CORNER;
        int count = Math.min(buf.readUnsignedByte(), AppsView.MAX_INSTALLED);
        List<Panels> read = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String id = text(buf);
            int accent = buf.readInt();
            Object plain = AppsView.tree(buf);
            List<AppTree.Node> panels = plain == null ? null
                : AppsView.checked(() -> AppTree.hud(plain, EnumSet.allOf(Use.class)));
            if (panels != null) read.add(new Panels(id, accent, panels));
        }
        apps = read;
    }

    private static void text(PacketBuffer buf, String s) {
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        buf.writeByte(Math.min(bytes.length, MAX_ID_BYTES));
        buf.writeBytes(bytes, 0, Math.min(bytes.length, MAX_ID_BYTES));
    }

    private static String text(PacketBuffer buf) {
        byte[] bytes = new byte[buf.readUnsignedByte()];
        buf.readBytes(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    public static final class Handler implements IMessageHandler<HudPacket, IMessage> {

        @Override
        public IMessage onMessage(HudPacket message, MessageContext ctx) {
            BeCom.proxy.onHud(message);
            return null;
        }
    }
}
