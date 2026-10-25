package com.enn3developer.becom.apps;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;

import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.logic.PhoneNumbers;
import com.enn3developer.becom.logic.SignalLevel;
import com.enn3developer.becom.logic.app.Values;
import com.enn3developer.becom.logic.call.Call;
import com.enn3developer.becom.logic.call.CallBook;
import com.enn3developer.becom.logic.phone.PhoneKind;
import com.enn3developer.becom.logic.phone.PhoneRecord;
import com.enn3developer.becom.logic.video.VideoPlan;
import com.enn3developer.becom.server.BeComServer;
import com.enn3developer.becom.server.CallService;
import com.enn3developer.becom.server.PhoneScreenActions;
import com.enn3developer.becom.server.PhoneService;
import com.enn3developer.becom.server.VideoService;

/**
 * {@code calls} (docs/app-api.md §6.8, §9.3): the phone's call as its holder is in it, and what the call app does to
 * it, as the holder would from the phone. A call's changes reach the apps with {@code calls} as they happen, and one
 * that rings, goes out or connects brings the call app forward.
 */
final class CallsUse {

    private final CallService calls;
    private final VideoService video;
    private final PhoneService phones;
    private final AppHost host;
    // The phones whose call changed this tick: their apps hear it once, as the tick ends.
    private final Set<Integer> changed = new HashSet<>();
    // How each phone stood in its call when its apps last heard, of stateOf's: a new state brings the call app.
    private final Map<Integer, String> stood = new HashMap<>();

    CallsUse(CallService calls, VideoService video, PhoneService phones, AppHost host) {
        this.calls = calls;
        this.video = video;
        this.phones = phones;
        this.host = host;
    }

    // region The query

    void snapshot(int number, Map<Object, Object> s, SystemUses.Holding h) {
        Map<Object, Object> section = new LinkedHashMap<>();
        Map<Object, Object> current = currentOf(number, h);
        if (current != null) section.put("current", current);
        s.put("calls", section);
    }

    /**
     * How phone {@code number} stands in {@code call}, its call: {@code "ringing_in"}, {@code "ringing_out"} or
     * {@code "connected"}; null for none.
     */
    private static String stateOf(Call call, int number) {
        Call.Leg own = call == null ? null : call.legOf(number);
        if (own == null || own.state() == Call.Leg.State.LEFT) return null;
        if (own.state() == Call.Leg.State.RINGING) return "ringing_in";
        return call.state() == Call.State.RINGING ? "ringing_out" : "connected";
    }

    /** Who rings phone {@code number}, which {@code call} rings: whoever added it, or else the first one in it. */
    private static Map<Object, Object> ringer(BeComServer becom, Call call, int number) {
        Call.Leg ringer = call.legOf(
            call.legOf(number)
                .invitedBy());
        if (ringer == null && !call.activeLegs()
            .isEmpty())
            ringer = call.activeLegs()
                .get(0);
        return ringer == null ? null : party(ringer.phone(), PhoneScreenActions.nameOn(becom, ringer));
    }

    /** The call as phone {@code number}'s holder is in it, null with none: a ringing one shows only who calls. */
    private Map<Object, Object> currentOf(int number, SystemUses.Holding h) {
        BeComServer becom = BeComServer.get();
        Call call = calls.book()
            .callOfPhone(number);
        String state = stateOf(call, number);
        if (becom == null || state == null) return null;
        Call.Leg own = call.legOf(number);
        Map<Object, Object> out = new LinkedHashMap<>();
        out.put("state", state);
        List<Object> members = new ArrayList<>();
        if (state.equals("ringing_in")) {
            Map<Object, Object> ringer = ringer(becom, call, number);
            if (ringer != null) out.put("other", ringer);
        } else {
            for (Call.Leg leg : call.legs()) {
                if (leg == own || leg.state() == Call.Leg.State.LEFT) continue;
                boolean talking = own.state() == Call.Leg.State.ACTIVE && leg.state() == Call.Leg.State.ACTIVE;
                SignalLevel level = talking ? call.level(leg, own) : SignalLevel.NONE;
                if (leg.speakerphone() && !leg.players()
                    .isEmpty()) {
                    // Everyone in a Videophone's room is in the call, each by name.
                    String owner = phones.name(leg.phone());
                    for (UUID inRoom : leg.players())
                        members.add(member(leg.phone(), calls.nameOf(inRoom, owner), level, false));
                    continue;
                }
                members.add(
                    member(
                        leg.phone(),
                        PhoneScreenActions.nameOn(becom, leg),
                        level,
                        leg.state() == Call.Leg.State.RINGING));
            }
            if (!members.isEmpty()) {
                Map<?, ?> first = (Map<?, ?>) members.get(0);
                out.put("other", party((int) (long) (Long) first.get("number"), (String) first.get("name")));
            }
        }
        out.put("members", Values.sequence(members));
        out.put("video", video(h, call, own));
        return out;
    }

    /**
     * The call's video as its holder has it: whether the phone has a camera; their own switches; whether a rear
     * camera means anything in this call, which is two people on carried phones; and whether they see anyone now.
     */
    private Map<Object, Object> video(SystemUses.Holding h, Call call, Call.Leg own) {
        PhoneRecord record = h.record();
        boolean capable = h.player() != null && record != null
            && record.kind()
                .video();
        UUID id = capable ? h.player()
            .getUniqueID() : null;
        VideoPlan.Cameras cameras = capable ? video.camerasOf(id) : null;
        boolean onIt = capable && own.state() == Call.Leg.State.ACTIVE
            && own.players()
                .contains(id);
        Map<Object, Object> cams = new LinkedHashMap<>();
        cams.put("capable", capable);
        cams.put("call", call.video());
        cams.put("front", cameras == null || cameras.front());
        cams.put("rear", cameras != null && cameras.rear());
        cams.put(
            "rear_possible",
            onIt && call.state() == Call.State.CONNECTED
                && call.activeLegs()
                    .size() == 2
                && call.participants()
                    .size() == 2);
        cams.put(
            "active",
            onIt && !video.plan()
                .tilesOf(id)
                .isEmpty());
        return cams;
    }

    private static Map<Object, Object> party(int number, String name) {
        Map<Object, Object> p = new LinkedHashMap<>();
        p.put("number", (long) number);
        p.put("name", name);
        return p;
    }

    private static Map<Object, Object> member(int number, String name, SignalLevel level, boolean ringing) {
        Map<Object, Object> m = party(number, name);
        m.put("level", (long) level.ordinal());
        m.put("ringing", ringing);
        return m;
    }

    // endregion

    // region Effects

    void apply(AppEffects.Effect e, SystemUses.Holding h) {
        if (!e.allowed(Use.CALLS)) return;
        EntityPlayerMP holder = h.player();
        if (holder == null) {
            e.fail("no_holder");
            return;
        }
        int number = e.number;
        switch (e.name) {
            case "calls.answer" -> {
                if (!calls.isRinging(number)) e.fail("nothing");
                else if (calls.answerCarried(holder, number)) e.ok(null);
                else e.fail("refused");
            }
            case "calls.decline" -> {
                if (calls.isRinging(number) && calls.rejectCarried(holder, number)) e.ok(null);
                else e.fail("nothing");
            }
            case "calls.hang_up" -> {
                Call call = calls.book()
                    .callOf(holder.getUniqueID());
                Call.Leg own = call == null ? null : call.legOf(holder.getUniqueID());
                if (own == null || own.phone() != number) {
                    e.fail("nothing");
                    return;
                }
                calls.hangUp(holder);
                e.ok(null);
            }
            case "calls.dial" -> {
                int to = target(e);
                if (to < 0) return;
                if (calls.book()
                    .callOfPhone(number) != null) {
                    e.fail("in_call");
                    return;
                }
                dialled(e, calls.dialCarried(holder, number, to, Boolean.TRUE.equals(e.args.get("video"))));
            }
            case "calls.add" -> {
                int to = target(e);
                if (to < 0) return;
                Call call = calls.book()
                    .callOfPhone(number);
                if (call == null || call.state() != Call.State.CONNECTED) {
                    e.fail("nothing");
                    return;
                }
                dialled(e, calls.dialCarried(holder, number, to));
            }
            case "calls.cameras" -> {
                if (!(e.args.get("front") instanceof Boolean front) || !(e.args.get("rear") instanceof Boolean rear)) {
                    e.invalid("needs front and rear, each true or false");
                    return;
                }
                PhoneKind kind = calls.kindOf(number);
                Call call = calls.book()
                    .callOf(holder.getUniqueID());
                Call.Leg own = call == null ? null : call.legOf(holder.getUniqueID());
                if (kind == null || !kind.video() || own == null || own.phone() != number) {
                    e.fail("nothing");
                    return;
                }
                video.setFront(holder.getUniqueID(), front);
                video.setRear(holder.getUniqueID(), rear);
                // Its switches are in calls.current(): the call's apps hear they moved.
                changed(number);
                e.ok(null);
            }
            default -> e.unknown();
        }
    }

    private static int target(AppEffects.Effect e) {
        int to = e.args.get("number") instanceof Long l && l >= 0 && l <= Integer.MAX_VALUE ? (int) (long) l : -1;
        if (to < 0 || !PhoneNumbers.isValid(to)) {
            e.invalid("needs a phone's number");
            return -1;
        }
        return to;
    }

    private static void dialled(AppEffects.Effect e, CallBook.DialResult result) {
        switch (result) {
            case RINGING -> e.ok(null);
            case BUSY, FULL, RATE_LIMITED -> e.fail("busy");
            case INVALID -> e.fail("invalid");
            default -> e.fail("unreachable");
        }
    }

    // endregion

    // region News

    /** Phone {@code number}'s call changed: its apps with {@code calls} hear it as the tick ends. */
    void changed(int number) {
        changed.add(number);
    }

    /**
     * The tick's changes, told; a call that rang, went out or connected since brings the call app forward, which a
     * ring tells who calls (docs/app-api.md §9.3).
     */
    void tell() {
        if (changed.isEmpty()) return;
        List<Integer> numbers = new ArrayList<>(changed);
        changed.clear();
        BeComServer becom = BeComServer.get();
        for (int number : numbers) {
            host.tell(number, Use.CALLS, AppHost.message("calls.changed"));
            Call call = calls.book()
                .callOfPhone(number);
            String now = stateOf(call, number);
            String was = now == null ? stood.remove(number) : stood.put(number, now);
            if (now == null || now.equals(was)) continue;
            Map<Object, Object> incoming = null;
            if (now.equals("ringing_in") && becom != null) {
                incoming = AppHost.message("calls.incoming");
                Map<Object, Object> ringer = ringer(becom, call, number);
                if (ringer != null) incoming.putAll(ringer);
            }
            host.callCame(number, incoming);
        }
    }

    /** Whether phone {@code number}'s call stands at {@code state} as its apps last heard, of stateOf's. */
    boolean stands(int number, String state) {
        return state.equals(stood.get(number));
    }

    /** Whether phone {@code number} is in a call, ringing included, as its apps last heard. */
    boolean inCall(int number) {
        return stood.containsKey(number);
    }

    void forget(int number) {
        stood.remove(number);
    }

    // endregion
}
