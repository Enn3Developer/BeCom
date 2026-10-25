package com.enn3developer.becom.apps;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.logic.app.Values;
import com.enn3developer.becom.logic.phone.PhoneRecord;
import com.enn3developer.becom.logic.phone.PhoneRegistry;
import com.enn3developer.becom.server.CallService;
import com.enn3developer.becom.server.PhoneService;

/**
 * {@code contacts} and {@code history} (docs/app-api.md §6.8). Contacts are derived, not stored: the phones in reach,
 * as the holder may call them. The history is the phone's own, for its owner and their team; calls are private to
 * the people in them.
 */
final class PeopleUse {

    private final PhoneService phones;
    private final CallService calls;
    private final AppHost host;
    private final Digests contacts = new Digests();
    private final Digests history = new Digests();

    PeopleUse(PhoneService phones, CallService calls, AppHost host) {
        this.phones = phones;
        this.calls = calls;
        this.host = host;
    }

    // region Queries

    void contacts(int number, Map<Object, Object> s, SystemUses.Holding h) {
        s.put("contacts", Values.sequence(contactsOf(number, h)));
    }

    private List<Object> contactsOf(int number, SystemUses.Holding h) {
        List<Object> out = new ArrayList<>();
        if (h.player() == null) return out;
        for (PhoneRegistry.Contact c : phones.registry()
            .contacts(
                h.player()
                    .getUniqueID(),
                number,
                calls.reachableFrom(number))) {
            PhoneRecord other = phones.record(c.number());
            Map<Object, Object> contact = new LinkedHashMap<>();
            contact.put("number", (long) c.number());
            contact.put("name", c.ownerName());
            contact.put(
                "kind",
                other == null ? "mobile"
                    : other.kind()
                        .name()
                        .toLowerCase(Locale.ROOT));
            out.add(contact);
        }
        return out;
    }

    void history(Map<Object, Object> s, SystemUses.Holding h) {
        if (h.manages()) s.put("history", Values.sequence(historyOf(h.record())));
    }

    private static List<Object> historyOf(PhoneRecord record) {
        List<Object> out = new ArrayList<>();
        for (PhoneRecord.HistoryEntry e : record.history()) {
            Map<Object, Object> call = new LinkedHashMap<>();
            call.put("time", e.time());
            call.put("number", (long) e.otherNumber());
            call.put("name", e.otherName());
            call.put(
                "direction",
                e.direction()
                    .name()
                    .toLowerCase(Locale.ROOT));
            call.put("unseen", record.unseen(e));
            if (e.otherPlayer() != null) call.put(
                "player",
                e.otherPlayer()
                    .toString());
            out.add(call);
        }
        return out;
    }

    // endregion

    // region Effects

    void apply(AppEffects.Effect e, SystemUses.Holding h) {
        if (!"history.seen".equals(e.name)) {
            e.unknown();
            return;
        }
        if (!e.allowed(Use.HISTORY)) return;
        if (!h.manages()) {
            e.fail("denied");
            return;
        }
        if (h.record()
            .seeMissed())
            phones.registry()
                .changed();
        e.ok(null);
    }

    // endregion

    /**
     * A phone's apps hear when its history changed, a call or a missed call seen, which may wake it; and while it's
     * awake, when its contacts did: who's in reach changes as its holder walks.
     */
    void everySecond(int number, SystemUses.Holding h, boolean awake) {
        if (h.manages() && host.anyAllowed(number, Use.HISTORY) && history.changed(number, historyOf(h.record())))
            host.tell(number, Use.HISTORY, AppHost.message("history.changed"));
        if (awake && host.anyAllowed(number, Use.CONTACTS) && contacts.changed(number, contactsOf(number, h)))
            host.tell(number, Use.CONTACTS, AppHost.message("contacts.changed"));
    }

    void forget(int number) {
        contacts.forget(number);
        history.forget(number);
    }
}
