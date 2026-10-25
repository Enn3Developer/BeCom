package com.enn3developer.becom.packet;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import net.minecraft.network.PacketBuffer;

import com.enn3developer.becom.BeCom;
import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.gui.AppsView;
import com.enn3developer.becom.logic.app.AppLimits;
import com.enn3developer.becom.logic.app.AppTree;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * What the player's HUD shows (docs/app-api.md §8.6): the panels the apps of the first phone they carry returned, in
 * the order they stack, sent when they change and kept on the client until the next.
 */
public final class HudPacket implements IMessage {

    /** One app's panels, and its accent, for an edge in its {@code accent} tone. */
    public record Panels(String app, int accent, List<AppTree.Node> panels) {}

    // An app's id is at most 32 characters; a longer one is cut rather than trusted.
    private static final int MAX_ID_BYTES = 128;

    private int number = -1;
    private List<Panels> apps = List.of();

    public HudPacket() {}

    /** Phone {@code number}'s apps' panels; -1 and none for a player who carries no phone. */
    public HudPacket(int number, List<Panels> apps) {
        this.number = number;
        this.apps = apps;
    }

    public int number() {
        return number;
    }

    public List<Panels> apps() {
        return apps;
    }

    @Override
    public void toBytes(ByteBuf out) {
        PacketBuffer buf = new PacketBuffer(out);
        buf.writeInt(number);
        buf.writeByte(apps.size());
        for (Panels p : apps) {
            byte[] id = p.app()
                .getBytes(StandardCharsets.UTF_8);
            buf.writeByte(Math.min(id.length, MAX_ID_BYTES));
            buf.writeBytes(id, 0, Math.min(id.length, MAX_ID_BYTES));
            buf.writeInt(p.accent());
            AppsView.tree(buf, AppTree.plain(p.panels()));
        }
    }

    @Override
    public void fromBytes(ByteBuf in) {
        PacketBuffer buf = new PacketBuffer(in);
        number = buf.readInt();
        int count = Math.min(buf.readUnsignedByte(), AppLimits.MAX_APPS_PER_PHONE);
        List<Panels> read = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            byte[] id = new byte[buf.readUnsignedByte()];
            buf.readBytes(id);
            int accent = buf.readInt();
            Object plain = AppsView.tree(buf);
            List<AppTree.Node> panels = plain == null ? null
                : AppsView.checked(() -> AppTree.hud(plain, EnumSet.allOf(Use.class)));
            if (panels != null) read.add(new Panels(new String(id, StandardCharsets.UTF_8), accent, panels));
        }
        apps = read;
    }

    public static final class Handler implements IMessageHandler<HudPacket, IMessage> {

        @Override
        public IMessage onMessage(HudPacket message, MessageContext ctx) {
            BeCom.proxy.onHud(message);
            return null;
        }
    }
}
