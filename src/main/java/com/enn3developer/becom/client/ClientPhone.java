package com.enn3developer.becom.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;

import org.lwjgl.input.Keyboard;

import com.enn3developer.becom.item.ItemCarriedPhone;
import com.enn3developer.becom.logic.SignalLevel;
import com.enn3developer.becom.packet.BeComPackets;
import com.enn3developer.becom.packet.PhoneKeyPacket;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;

/**
 * Carried phones on the client: the Phone key, and the service of the phone in hand for the signal bars. The server
 * decides what the key does; an incoming call's notice is its call app's, on the HUD.
 */
public final class ClientPhone {

    /** The Phone key's default: N, unbound in a full GTNH install. */
    public static final int DEFAULT_KEY = Keyboard.KEY_N;

    private static KeyBinding key;
    private static volatile SignalLevel service = SignalLevel.NONE;
    // The weakest level the player hears their call at, or null while they're in none.
    private static volatile SignalLevel call;

    public static void register() {
        key = new KeyBinding("key.becom.phone", DEFAULT_KEY, "key.categories.becom");
        ClientRegistry.registerKeyBinding(key);
    }

    /** The Phone key's name as the player bound it. */
    public static String keyName() {
        return keyName("phone");
    }

    /**
     * The name of the key the player bound to {@code bind}, {@code "phone"} or {@code "sneak"}, as a key cap shows it
     * (docs/app-api.md §8.6): in plain English, as everything on a phone is.
     */
    public static String keyName(String bind) {
        int code = "phone".equals(bind) ? key == null ? DEFAULT_KEY : key.getKeyCode()
            : Minecraft.getMinecraft().gameSettings.keyBindSneak.getKeyCode();
        return code == Keyboard.KEY_LSHIFT || code == Keyboard.KEY_RSHIFT ? "Shift"
            : GameSettings.getKeyDisplayString(code);
    }

    public static void service(SignalLevel level) {
        service = level;
    }

    public static void callBars(SignalLevel level) {
        call = level;
    }

    /** The weakest level the player hears their call at, or null while they're in none. */
    public static SignalLevel callLevel() {
        return call;
    }

    /** The service of the phone the player carries first, or null while they hold no phone to show it. */
    public static SignalLevel heldService() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || !ItemCarriedPhone.is(mc.thePlayer.getHeldItem())) return null;
        return service;
    }

    public static void reset() {
        service = SignalLevel.NONE;
        call = null;
    }

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (key == null || mc.thePlayer == null || mc.currentScreen != null || !key.isPressed()) return;
        BeComPackets.CHANNEL.sendToServer(new PhoneKeyPacket(mc.thePlayer.isSneaking()));
    }
}
