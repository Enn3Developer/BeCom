package com.enn3developer.becom.api;

import net.minecraft.entity.player.EntityPlayer;

/** One call of a {@link Service} (docs/app-api.md §6.7): who's calling, and what with. */
public interface ServiceCall {

    /** The number of the phone the app runs on. */
    int number();

    /** The id of the app calling. */
    String app();

    /** Who holds the phone, or null while nobody online does. */
    EntityPlayer holder();

    /** Whether the holder may manage the phone: they own it, they're on its owner's team, or they're an operator. */
    boolean manages();

    /** What the app sent, plain data. */
    Value data();
}
