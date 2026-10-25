package com.enn3developer.becom.logic.phone;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** A root or an unroot wipes the phone, and keeps what the phone is (docs/app-api.md §7.1). */
class PhoneRecordTest {

    @Test
    void a_wipe_sets_every_setting_back_and_forgets_the_calls_but_keeps_what_the_phone_is() {
        UUID owner = new UUID(1, 2);
        PhoneRecord record = new PhoneRecord(1234, PhoneKind.MOBILE, owner, "Alex");
        record.setLocation(-1, 42);
        record.setRooted(true);
        record.setSilent(true);
        record.setDoNotDisturb(true);
        record.setHidden(true);
        record.setCamera(false);
        record.setVideoCorner("bottom_left");
        record.setCallApp("dialer");
        record.block(new UUID(3, 4), "Sam");
        record.addHistory(new PhoneRecord.HistoryEntry(10, 5678, "Sam", PhoneRecord.Direction.MISSED, null));
        record.setMissedSeen(10);

        record.wipe();

        assertEquals(
            List.of(1234, PhoneKind.MOBILE, owner, "Alex", -1, 42L, true),
            List.of(
                record.number(),
                record.kind(),
                record.owner(),
                record.ownerName(),
                record.dimension(),
                record.pos(),
                record.rooted()),
            "what the phone is");
        assertEquals(
            List.of(false, false, false, true, "top_right", "", 0, 0, 0L),
            List.of(
                record.silent(),
                record.doNotDisturb(),
                record.hidden(),
                record.camera(),
                record.videoCorner(),
                record.callApp(),
                record.blocked()
                    .size(),
                record.history()
                    .size(),
                record.missedSeen()),
            "its settings and calls");
    }
}
