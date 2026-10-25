package com.enn3developer.becom.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.UUID;

import net.minecraft.network.PacketBuffer;

import org.junit.jupiter.api.Test;

import com.enn3developer.becom.logic.SignalLevel;
import com.enn3developer.becom.logic.phone.PhoneRecord;

import io.netty.buffer.Unpooled;

/** A phone screen's view reaches the client as the server built it: what one writes, the other reads back. */
class PhoneViewsTest {

    @Test
    void a_shell_view_reads_back_as_it_was_written() {
        PhoneView view = new PhoneView(
            482913,
            true,
            PhoneView.Call.UP,
            SignalLevel.HIGH,
            new PhoneView.Via(PhoneView.Via.Kind.ANTENNA, 2),
            new PhoneView.Battery(744_000, 1_000_000),
            true,
            "Base",
            false,
            true,
            AppsView.NONE);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());

        view.write(buf);

        assertEquals(view, PhoneView.read(buf));
    }

    @Test
    void a_desk_view_reads_back_as_it_was_written() {
        DeskPhoneView view = new DeskPhoneView(
            300417,
            "Alex",
            true,
            DeskPhoneView.State.CONNECTED,
            "Sam",
            482913,
            true,
            false,
            List.of(new DeskPhoneView.Contact(482913, "Sam")),
            List.of(new DeskPhoneView.Recent(1234, 482913, "Sam", PhoneRecord.Direction.MISSED)),
            List.of(new DeskPhoneView.Blocked(new UUID(1, 2), "Pat")),
            List.of(new DeskPhoneView.Member(482913, "Sam"), new DeskPhoneView.Member(482913, "Robin")),
            true,
            1200,
            List.of(482913, 0, 0),
            3,
            false);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());

        view.write(buf);

        assertEquals(view, DeskPhoneView.read(buf));
    }
}
