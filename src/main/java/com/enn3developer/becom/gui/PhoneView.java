package com.enn3developer.becom.gui;

import net.minecraft.network.PacketBuffer;

import com.enn3developer.becom.logic.SignalLevel;

/**
 * What a carried phone's shell shows one player (docs/app-api.md §9.2): its number, whether it's on, its call as the
 * status bar and Home mind it, its service and what that comes through, its battery, an ME Phone's network and whether
 * it's in that network's range, whether it's rooted, and its apps. Built on the server for that player and phone, and
 * sent whole whenever it changes. The client never decides anything from it.
 */
public record PhoneView(int number, boolean on, Call call, SignalLevel service, Via via, Battery battery,
    boolean mePhone, String meNetwork, boolean meInRange, boolean rooted, AppsView apps) {

    public static final PhoneView EMPTY = new PhoneView(
        -1,
        false,
        Call.NONE,
        SignalLevel.NONE,
        Via.NONE,
        Battery.NONE,
        false,
        "",
        false,
        false,
        AppsView.NONE);

    /** Ordinals go on the wire, so constants are only ever appended. */
    public enum Call {

        /** None, or one still ringing the other end. */
        NONE,
        /** One rings the phone: Home is its call app's Back, and a computer's offer waits. */
        RINGING,
        /** It's in one, and the status bar says so. */
        UP;

        private static final Call[] VALUES = values();

        static Call byOrdinal(int ordinal) {
            return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : NONE;
        }
    }

    /** A carried phone's battery, for the status bar: its charge of the most it holds, in EU. */
    public record Battery(long charge, long max) {

        public static final Battery NONE = new Battery(0, 0);

        public int percent() {
            return max <= 0 ? 0 : (int) Math.min(100, charge * 100 / max);
        }
    }

    /** What a carried phone's service comes through: the best of its ways in, and an antenna's tier. */
    public record Via(Kind kind, int tier) {

        public static final Via NONE = new Via(Kind.NONE, 0);

        /** Ordinals go on the wire, so constants are only ever appended. */
        public enum Kind {

            NONE,
            ANTENNA,
            SATELLITES,
            ME_NETWORK;

            private static final Kind[] VALUES = values();

            static Kind byOrdinal(int ordinal) {
                return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : NONE;
            }
        }
    }

    public void write(PacketBuffer buf) {
        buf.writeInt(number);
        buf.writeBoolean(on);
        buf.writeByte(call.ordinal());
        buf.writeByte(service.ordinal());
        buf.writeByte(
            via.kind()
                .ordinal());
        buf.writeByte(via.tier());
        buf.writeLong(battery.charge());
        buf.writeLong(battery.max());
        buf.writeBoolean(mePhone);
        AntennaView.writeString(buf, meNetwork);
        buf.writeBoolean(meInRange);
        buf.writeBoolean(rooted);
        apps.write(buf);
    }

    public static PhoneView read(PacketBuffer buf) {
        return new PhoneView(
            buf.readInt(),
            buf.readBoolean(),
            Call.byOrdinal(buf.readByte()),
            SignalLevel.byOrdinal(buf.readByte()),
            new Via(Via.Kind.byOrdinal(buf.readByte()), buf.readByte()),
            new Battery(buf.readLong(), buf.readLong()),
            buf.readBoolean(),
            AntennaView.readString(buf),
            buf.readBoolean(),
            buf.readBoolean(),
            AppsView.read(buf));
    }
}
