package com.enn3developer.becom.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;

import com.enn3developer.becom.gui.DeskPhoneView;
import com.enn3developer.becom.logic.PhoneNumbers;
import com.enn3developer.becom.logic.call.Call;
import com.enn3developer.becom.logic.phone.PhoneRecord;
import com.enn3developer.becom.logic.phone.PhoneRegistry;

/**
 * What a Telephone's or a Videophone's screen may do, checked on the server. Every action re-checks that the player
 * can use the phone where it stands and is allowed to do it, whatever their client sent.
 */
public final class DeskPhoneScreenActions {

    private DeskPhoneScreenActions() {}

    public static DeskPhoneView view(EntityPlayer player, PhoneHandle handle) {
        BeComServer becom = BeComServer.get();
        int number = handle.number();
        // A phone the player can't use shows nothing: its calls are private.
        if (becom == null || number < 0 || handle instanceof PhoneHandle.CarriedPhone || !handle.usableBy(player))
            return DeskPhoneView.EMPTY;
        PhoneRecord record = becom.phones.record(number);
        if (record == null) return DeskPhoneView.EMPTY;
        boolean manage = Ownership.mayManage(player, record.owner());
        Call call = becom.calls.book()
            .callOfPhone(number);
        Call.Leg own = call == null ? null : call.legOf(number);
        // Calls are private to the people in them: anyone else at a Telephone or a Videophone in a
        // call sees only that it's in use.
        boolean outsider = own != null && own.state() == Call.Leg.State.ACTIVE
            && !call.participants()
                .contains(player.getUniqueID());
        DeskPhoneView.State state;
        List<DeskPhoneView.Member> members = new ArrayList<>();
        if (outsider) {
            state = DeskPhoneView.State.IN_USE;
        } else if (own != null && own.state() == Call.Leg.State.RINGING) {
            // A ringing phone shows who calls, as its notice does, and none of the rest of the call.
            state = DeskPhoneView.State.RINGING_IN;
            Call.Leg ringer = call.legOf(own.invitedBy());
            if (ringer == null && !call.activeLegs()
                .isEmpty())
                ringer = call.activeLegs()
                    .get(0);
            if (ringer != null) {
                members.add(new DeskPhoneView.Member(ringer.phone(), PhoneScreenActions.nameOn(becom, ringer)));
            }
        } else if (own != null) {
            state = call.state() == Call.State.RINGING ? DeskPhoneView.State.RINGING_OUT
                : DeskPhoneView.State.CONNECTED;
            for (Call.Leg leg : call.legs()) {
                if (leg == own || leg.state() == Call.Leg.State.LEFT) continue;
                if (leg.speakerphone() && !leg.players()
                    .isEmpty()) {
                    // Everyone in a Videophone's room is in the call, each by name.
                    String owner = becom.phones.name(leg.phone());
                    for (UUID inRoom : leg.players()) {
                        members.add(new DeskPhoneView.Member(leg.phone(), becom.calls.nameOf(inRoom, owner)));
                    }
                    continue;
                }
                members.add(new DeskPhoneView.Member(leg.phone(), PhoneScreenActions.nameOn(becom, leg)));
            }
        } else if (handle instanceof PhoneHandle.Telephone) {
            UUID holder = becom.calls.holderOf(number);
            state = holder == null ? DeskPhoneView.State.IDLE
                : holder.equals(player.getUniqueID()) ? DeskPhoneView.State.OFF_HOOK : DeskPhoneView.State.IN_USE;
        } else {
            state = DeskPhoneView.State.IDLE;
        }
        DeskPhoneView.Member first = members.isEmpty() ? null : members.get(0);
        List<DeskPhoneView.Contact> contacts = new ArrayList<>();
        for (PhoneRegistry.Contact contact : becom.phones.registry()
            .contacts(player.getUniqueID(), number, becom.calls.reachableFrom(number)))
            contacts.add(new DeskPhoneView.Contact(contact.number(), contact.ownerName()));
        // Calls are private to the people in them: a phone's history is for its owner and their team.
        List<DeskPhoneView.Recent> recent = new ArrayList<>();
        List<DeskPhoneView.Blocked> blocked = new ArrayList<>();
        if (manage) {
            for (PhoneRecord.HistoryEntry entry : record.history()) {
                recent.add(
                    new DeskPhoneView.Recent(entry.time(), entry.otherNumber(), entry.otherName(), entry.direction()));
            }
            for (Map.Entry<UUID, String> entry : record.blocked()
                .entrySet()) blocked.add(new DeskPhoneView.Blocked(entry.getKey(), entry.getValue()));
        }
        return new DeskPhoneView(
            number,
            record.ownerName(),
            manage,
            state,
            first == null ? "" : first.name(),
            first == null ? -1 : first.number(),
            record.doNotDisturb(),
            record.hidden(),
            contacts,
            recent,
            blocked,
            members,
            handle instanceof PhoneHandle.Videophone && !becom.calls.videophoneWorking(number),
            manage ? record.missedSeen() : 0,
            speedDialOf(record),
            handle instanceof PhoneHandle.Videophone ? becom.calls.hereAt(number) : 0,
            record.camera());
    }

    private static List<Integer> speedDialOf(PhoneRecord record) {
        List<Integer> keys = new ArrayList<>(PhoneRecord.SPEED_DIAL_KEYS);
        for (int i = 0; i < PhoneRecord.SPEED_DIAL_KEYS; i++) keys.add(record.speedDial(i));
        return keys;
    }

    /** Stores {@code target} on a desk phone's speed-dial key, or clears the key for 0; its owner and team only. */
    public static void setSpeedDial(EntityPlayer player, PhoneHandle handle, int key, int target) {
        if (handle instanceof PhoneHandle.CarriedPhone) return;
        PhoneRecord record = managed(player, handle);
        if (record == null || key < 0 || key >= PhoneRecord.SPEED_DIAL_KEYS) return;
        if (target != 0 && !PhoneNumbers.isValid(target)) return;
        record.setSpeedDial(key, target);
        BeComServer.get().phones.registry()
            .changed();
    }

    /** A Videophone's Camera key: whether its calls start as video calls; its owner and team only. */
    public static void setVideophoneCamera(EntityPlayer player, PhoneHandle handle, boolean on) {
        if (!(handle instanceof PhoneHandle.Videophone)) return;
        PhoneRecord record = managed(player, handle);
        if (record == null) return;
        record.setCamera(on);
        BeComServer.get().phones.registry()
            .changed();
    }

    /** {@code player} looked at the phone's missed calls: they aren't new any more. */
    public static void missedSeen(EntityPlayer player, PhoneHandle handle) {
        BeComServer becom = BeComServer.get();
        if (becom == null || !handle.usableBy(player)) return;
        PhoneRecord record = becom.phones.record(handle.number());
        if (record == null || !Ownership.mayManage(player, record.owner()) || !record.seeMissed()) return;
        becom.phones.registry()
            .changed();
    }

    /**
     * Dials {@code target} from a desk phone: from a Telephone, taking its handset if needed; from a Videophone, or
     * adds it to the call. A carried phone's calls are its call app's (docs/app-api.md §9.3).
     */
    public static void dial(EntityPlayer player, PhoneHandle handle, int target) {
        BeComServer becom = BeComServer.get();
        if (becom == null || !(player instanceof EntityPlayerMP mp) || !handle.usableBy(player)) return;
        if (!PhoneNumbers.isValid(target)) return;
        if (handle instanceof PhoneHandle.Videophone) {
            becom.calls.dialVideophone(mp, handle.number(), target);
            return;
        }
        if (handle instanceof PhoneHandle.Telephone telephone) {
            Integer held = becom.calls.handsetOf(player.getUniqueID());
            if (held == null) {
                if (becom.calls.takeHandset(mp, telephone.tile()) != CallService.Pickup.TAKEN) return;
            } else if (held != handle.number()) {
                return;
            }
            becom.calls.dial(mp, handle.number(), target);
        }
    }

    /**
     * Picks up a desk phone: answers a ringing Videophone, or takes a Telephone's handset, answering it if it rings.
     */
    public static void pickUp(EntityPlayer player, PhoneHandle handle) {
        BeComServer becom = BeComServer.get();
        if (becom == null || !(player instanceof EntityPlayerMP mp) || !handle.usableBy(player)) return;
        if (handle instanceof PhoneHandle.Videophone) {
            becom.calls.answerVideophone(mp, handle.number());
            return;
        }
        if (handle instanceof PhoneHandle.Telephone telephone) becom.calls.takeHandset(mp, telephone.tile());
    }

    /** Hangs up a desk phone: puts a Telephone's handset back, or ends a Videophone's call or turns down its ring. */
    public static void hangUp(EntityPlayer player, PhoneHandle handle) {
        BeComServer becom = BeComServer.get();
        if (becom == null || !(player instanceof EntityPlayerMP mp) || !handle.usableBy(player)) return;
        if (handle instanceof PhoneHandle.Videophone) {
            becom.calls.hangUpVideophone(mp, handle.number());
            return;
        }
        if (handle instanceof PhoneHandle.Telephone) {
            Integer held = becom.calls.handsetOf(player.getUniqueID());
            if (held != null && held == handle.number()) becom.calls.hangUpHandset(player.getUniqueID());
        }
    }

    /**
     * Switches {@code player}'s own camera during their call at a Videophone. Each switch re-plans every video call,
     * so it shares the settings' rate limit; a carried phone's cameras are its call app's.
     */
    public static void setFront(EntityPlayer player, PhoneHandle handle, boolean on) {
        BeComServer becom = BeComServer.get();
        if (becom == null || !(handle instanceof PhoneHandle.Videophone) || !handle.usableBy(player)) return;
        UUID id = player.getUniqueID();
        Call call = becom.calls.book()
            .callOf(id);
        Call.Leg own = call == null ? null : call.legOf(id);
        if (own == null || own.phone() != handle.number() || !PhoneScreenActions.mayChange(player)) return;
        becom.video.setFront(id, on);
    }

    private static PhoneRecord managed(EntityPlayer player, PhoneHandle handle) {
        BeComServer becom = BeComServer.get();
        if (becom == null || !handle.usableBy(player) || !PhoneScreenActions.mayChange(player)) return null;
        PhoneRecord record = becom.phones.record(handle.number());
        if (record == null || !Ownership.mayManage(player, record.owner())) return null;
        return record;
    }

    public static void setDoNotDisturb(EntityPlayer player, PhoneHandle handle, boolean on) {
        PhoneRecord record = managed(player, handle);
        if (record == null) return;
        record.setDoNotDisturb(on);
        BeComServer.get().phones.registry()
            .changed();
    }

    public static void setHidden(EntityPlayer player, PhoneHandle handle, boolean on) {
        PhoneRecord record = managed(player, handle);
        if (record == null) return;
        record.setHidden(on);
        BeComServer.get().phones.registry()
            .changed();
    }

    /** Blocks whoever the recent call at {@code time} with {@code number} recorded on the other end. */
    public static void blockRecent(EntityPlayer player, PhoneHandle handle, long time, int number) {
        PhoneRecord record = managed(player, handle);
        if (record == null) return;
        block(
            player,
            record,
            BeComServer.get().phones.registry()
                .recentTarget(record, time, number));
    }

    private static void block(EntityPlayer player, PhoneRecord record, PhoneRegistry.Blockable target) {
        if (target == null) return;
        if (!record.block(target.player(), target.name())) {
            player.addChatMessage(new ChatComponentTranslation("becom.phone.block_full", PhoneRecord.MAX_BLOCKED));
            return;
        }
        BeComServer.get().phones.registry()
            .changed();
    }

    public static void unblock(EntityPlayer player, PhoneHandle handle, UUID blocked) {
        PhoneRecord record = managed(player, handle);
        if (record == null) return;
        if (record.unblock(blocked)) BeComServer.get().phones.registry()
            .changed();
    }
}
