package com.enn3developer.becom.apps;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;

/** What the app services tell a player in chat. */
final class Chat {

    private Chat() {}

    static void tell(EntityPlayerMP player, String key, Object... args) {
        player.addChatComponentMessage(new ChatComponentTranslation(key, args));
    }
}
