package com.enn3developer.becom.gui;

import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.enn3developer.becom.BeCom;
import com.enn3developer.becom.gui.paint.CanvasWidget;
import com.enn3developer.becom.gui.phone.DeskPhoneActions;
import com.enn3developer.becom.gui.phone.DeskPhoneUi;
import com.enn3developer.becom.gui.phone.PhoneActions;
import com.enn3developer.becom.gui.phone.PhoneUi;
import com.enn3developer.becom.server.DeskPhoneScreenActions;
import com.enn3developer.becom.server.PhoneHandle;
import com.enn3developer.becom.server.PhoneScreenActions;

/**
 * The phone screens, painted from the design boards: a carried phone's shell ({@link PhoneUi}), or a Telephone or
 * Videophone desk phone ({@link DeskPhoneUi}). Built on both sides; the server registers the actions and checks each
 * one, the client only draws and asks.
 */
public final class PhoneScreen {

    private PhoneScreen() {}

    /** @param tile the phone; on the client only its kind matters, the server checks every action against it */
    public static ModularPanel build(PhoneHandle tile, EntityPlayer player, PanelSyncManager sync) {
        int guiHeight = BeCom.proxy.guiHeight();
        CanvasWidget screen = tile instanceof PhoneHandle.CarriedPhone ? carried(tile, player, sync, guiHeight)
            : desk(tile, player, sync, guiHeight);
        return new ModularPanel("becom_phone").size(screen.width(), screen.height())
            .background(IDrawable.EMPTY)
            .child(screen);
    }

    private static CanvasWidget carried(PhoneHandle tile, EntityPlayer player, PanelSyncManager sync, int guiHeight) {
        ViewSync<PhoneView> view = new ViewSync<>(
            () -> PhoneScreenActions.view(player, tile),
            PhoneView::write,
            PhoneView::read,
            PhoneView.EMPTY);
        sync.syncValue("view", view);
        sync.registerSyncedAction(
            PhoneActions.POWER,
            false,
            true,
            buf -> PhoneScreenActions.setPower(player, tile, buf.readBoolean()));
        AppScreens.register(sync, player, tile);
        return new CanvasWidget(new PhoneUi(view::view, sync::callSyncedAction), PhoneUi.scaleFor(guiHeight));
    }

    private static CanvasWidget desk(PhoneHandle tile, EntityPlayer player, PanelSyncManager sync, int guiHeight) {
        ViewSync<DeskPhoneView> view = new ViewSync<>(
            () -> DeskPhoneScreenActions.view(player, tile),
            DeskPhoneView::write,
            DeskPhoneView::read,
            DeskPhoneView.EMPTY);
        sync.syncValue("view", view);
        sync.registerSyncedAction(
            DeskPhoneActions.DIAL,
            false,
            true,
            buf -> DeskPhoneScreenActions.dial(player, tile, buf.readInt()));
        sync.registerSyncedAction(
            DeskPhoneActions.PICK_UP,
            false,
            true,
            buf -> DeskPhoneScreenActions.pickUp(player, tile));
        sync.registerSyncedAction(
            DeskPhoneActions.HANG_UP,
            false,
            true,
            buf -> DeskPhoneScreenActions.hangUp(player, tile));
        sync.registerSyncedAction(
            DeskPhoneActions.FRONT,
            false,
            true,
            buf -> DeskPhoneScreenActions.setFront(player, tile, buf.readBoolean()));
        sync.registerSyncedAction(
            DeskPhoneActions.DND,
            false,
            true,
            buf -> DeskPhoneScreenActions.setDoNotDisturb(player, tile, buf.readBoolean()));
        sync.registerSyncedAction(
            DeskPhoneActions.HIDE,
            false,
            true,
            buf -> DeskPhoneScreenActions.setHidden(player, tile, buf.readBoolean()));
        sync.registerSyncedAction(
            DeskPhoneActions.BLOCK_RECENT,
            false,
            true,
            buf -> DeskPhoneScreenActions.blockRecent(player, tile, buf.readLong(), buf.readInt()));
        sync.registerSyncedAction(
            DeskPhoneActions.UNBLOCK,
            false,
            true,
            buf -> DeskPhoneScreenActions.unblock(player, tile, new UUID(buf.readLong(), buf.readLong())));
        sync.registerSyncedAction(
            DeskPhoneActions.MISSED_SEEN,
            false,
            true,
            buf -> DeskPhoneScreenActions.missedSeen(player, tile));
        sync.registerSyncedAction(
            DeskPhoneActions.SPEED_DIAL,
            false,
            true,
            buf -> DeskPhoneScreenActions.setSpeedDial(player, tile, buf.readUnsignedByte(), buf.readInt()));
        sync.registerSyncedAction(
            DeskPhoneActions.CAMERA_KEY,
            false,
            true,
            buf -> DeskPhoneScreenActions.setVideophoneCamera(player, tile, buf.readBoolean()));
        boolean videophone = tile instanceof PhoneHandle.Videophone;
        return new CanvasWidget(
            new DeskPhoneUi(view::view, sync::callSyncedAction, videophone),
            DeskPhoneUi.scaleFor(videophone, guiHeight));
    }
}
