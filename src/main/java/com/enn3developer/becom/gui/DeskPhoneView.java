package com.enn3developer.becom.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.network.PacketBuffer;

import com.enn3developer.becom.logic.Tunables;
import com.enn3developer.becom.logic.phone.PhoneRecord;

/**
 * Everything one player's desk phone screen shows, at a Telephone or a Videophone: its number and owner, whether the
 * player may manage it, its call and who is on it, its settings, contacts, recent calls and blocked players, whether a
 * Videophone has its line, when the owner last saw its missed calls, by the history's clock, its speed-dial numbers (0
 * for an empty key), how many players stand in a Videophone's room, and whether its camera is on. Built on the server
 * for that player and phone, and sent whole whenever it changes. The client never decides anything from it.
 */
public record DeskPhoneView(int number, String owner, boolean mayManage, State state, String otherName, int otherNumber,
    boolean doNotDisturb, boolean hidden, List<Contact> contacts, List<Recent> recent, List<Blocked> blocked,
    List<Member> members, boolean offline, long missedSeen, List<Integer> speedDial, int here, boolean camera) {

    // Caps on each list, so the view stays well inside one packet: about 11 KB of contacts at most, 5 KB of blocked
    // players, and the whole history.
    public static final int MAX_CONTACTS = 512;
    public static final int MAX_RECENT = PhoneRecord.HISTORY_SIZE;
    public static final int MAX_BLOCKED = PhoneRecord.MAX_BLOCKED;
    public static final int MAX_MEMBERS = Tunables.MAX_GROUP_CALL;

    public static final DeskPhoneView EMPTY = new DeskPhoneView(
        -1,
        "",
        false,
        State.IDLE,
        "",
        -1,
        false,
        false,
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        false,
        0,
        List.of(),
        0,
        true);

    /** Ordinals go on the wire, so constants are only ever appended. */
    public enum State {

        IDLE,
        OFF_HOOK,
        RINGING_OUT,
        RINGING_IN,
        CONNECTED,
        IN_USE;

        private static final State[] VALUES = values();

        static State byOrdinal(int ordinal) {
            return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : IDLE;
        }
    }

    /** A contact: its number and its owner's name. */
    public record Contact(int number, String name) {}

    /** A recent call; {@code time} names the row when the owner blocks from it. */
    public record Recent(long time, int number, String name, PhoneRecord.Direction direction) {}

    public record Blocked(UUID player, String name) {}

    /** Another phone in the call, and who is on it. */
    public record Member(int number, String name) {}

    public void write(PacketBuffer buf) {
        buf.writeInt(number);
        AntennaView.writeString(buf, owner);
        buf.writeBoolean(mayManage);
        buf.writeByte(state.ordinal());
        AntennaView.writeString(buf, otherName);
        buf.writeInt(otherNumber);
        buf.writeBoolean(doNotDisturb);
        buf.writeBoolean(hidden);
        List<Contact> c = cap(contacts, MAX_CONTACTS);
        buf.writeVarIntToBuffer(c.size());
        for (Contact contact : c) {
            buf.writeInt(contact.number());
            AntennaView.writeString(buf, contact.name());
        }
        List<Recent> r = cap(recent, MAX_RECENT);
        buf.writeVarIntToBuffer(r.size());
        for (Recent entry : r) {
            buf.writeLong(entry.time());
            buf.writeInt(entry.number());
            AntennaView.writeString(buf, entry.name());
            buf.writeByte(
                entry.direction()
                    .ordinal());
        }
        List<Blocked> b = cap(blocked, MAX_BLOCKED);
        buf.writeVarIntToBuffer(b.size());
        for (Blocked entry : b) {
            buf.writeLong(
                entry.player()
                    .getMostSignificantBits());
            buf.writeLong(
                entry.player()
                    .getLeastSignificantBits());
            AntennaView.writeString(buf, entry.name());
        }
        List<Member> m = cap(members, MAX_MEMBERS);
        buf.writeVarIntToBuffer(m.size());
        for (Member member : m) {
            buf.writeInt(member.number());
            AntennaView.writeString(buf, member.name());
        }
        buf.writeBoolean(offline);
        buf.writeLong(missedSeen);
        List<Integer> keys = cap(speedDial, PhoneRecord.SPEED_DIAL_KEYS);
        buf.writeByte(keys.size());
        for (int key : keys) buf.writeInt(key);
        buf.writeByte(Math.min(here, 255));
        buf.writeBoolean(camera);
    }

    public static DeskPhoneView read(PacketBuffer buf) {
        int number = buf.readInt();
        String owner = AntennaView.readString(buf);
        boolean mayManage = buf.readBoolean();
        State state = State.byOrdinal(buf.readByte());
        String otherName = AntennaView.readString(buf);
        int otherNumber = buf.readInt();
        boolean dnd = buf.readBoolean();
        boolean hidden = buf.readBoolean();
        int count = Math.min(buf.readVarIntFromBuffer(), MAX_CONTACTS);
        List<Contact> contacts = new ArrayList<>(count);
        for (int i = 0; i < count; i++) contacts.add(new Contact(buf.readInt(), AntennaView.readString(buf)));
        count = Math.min(buf.readVarIntFromBuffer(), MAX_RECENT);
        List<Recent> recent = new ArrayList<>(count);
        PhoneRecord.Direction[] directions = PhoneRecord.Direction.values();
        for (int i = 0; i < count; i++) {
            long time = buf.readLong();
            int n = buf.readInt();
            String name = AntennaView.readString(buf);
            int dir = buf.readByte();
            recent.add(new Recent(time, n, name, directions[Math.floorMod(dir, directions.length)]));
        }
        count = Math.min(buf.readVarIntFromBuffer(), MAX_BLOCKED);
        List<Blocked> blocked = new ArrayList<>(count);
        for (int i = 0; i < count; i++)
            blocked.add(new Blocked(new UUID(buf.readLong(), buf.readLong()), AntennaView.readString(buf)));
        count = Math.min(buf.readVarIntFromBuffer(), MAX_MEMBERS);
        List<Member> members = new ArrayList<>(count);
        for (int i = 0; i < count; i++) members.add(new Member(buf.readInt(), AntennaView.readString(buf)));
        boolean offline = buf.readBoolean();
        long missedSeen = buf.readLong();
        int keyCount = Math.min(buf.readUnsignedByte(), PhoneRecord.SPEED_DIAL_KEYS);
        List<Integer> speedDial = new ArrayList<>(keyCount);
        for (int i = 0; i < keyCount; i++) speedDial.add(buf.readInt());
        return new DeskPhoneView(
            number,
            owner,
            mayManage,
            state,
            otherName,
            otherNumber,
            dnd,
            hidden,
            contacts,
            recent,
            blocked,
            members,
            offline,
            missedSeen,
            speedDial,
            buf.readUnsignedByte(),
            buf.readBoolean());
    }

    private static <T> List<T> cap(List<T> list, int max) {
        return list.size() > max ? list.subList(0, max) : list;
    }
}
