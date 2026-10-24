package com.enn3developer.becom.apps;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import net.minecraft.world.World;

import com.enn3developer.becom.BeCom;
import com.enn3developer.becom.data.AppsSavedData;
import com.enn3developer.becom.logic.Tunables;
import com.enn3developer.becom.logic.net.BlockPos;
import com.enn3developer.becom.logic.net.CallGraph;
import com.enn3developer.becom.logic.net.NodeRef;
import com.enn3developer.becom.logic.phone.PhoneKind;
import com.enn3developer.becom.logic.phone.PhoneRecord;
import com.enn3developer.becom.server.CallService;
import com.enn3developer.becom.server.CarriedPhones;
import com.enn3developer.becom.server.MeAccess;
import com.enn3developer.becom.server.MeGrids;
import com.enn3developer.becom.server.NetworkService;
import com.enn3developer.becom.server.PhoneService;
import com.enn3developer.becom.server.RadioService;

/**
 * The computers with a BeCom Card (joining a computer to BeCom): each running one keeps its number, a wired card joins
 * the cable it touches, an ME card its ME network while in range, and a radio card the antennas around it. A computer
 * gone long enough gives its number back.
 */
public final class Computers {

    private final Tunables t;
    private final PhoneService phones;
    private final CarriedPhones carried;
    private final NetworkService network;
    private final MeGrids meGrids;
    private final AppClock clock;
    private final Supplier<AppsSavedData> data;

    private final Map<Integer, BecomCard> computers = new HashMap<>();
    private final Map<Integer, List<CallGraph.Entry>> entries = new HashMap<>();
    private final Map<NodeRef, Integer> wired = new HashMap<>();

    Computers(Tunables t, PhoneService phones, CarriedPhones carried, CallService calls, NetworkService network,
        MeGrids meGrids, AppClock clock, Supplier<AppsSavedData> data) {
        this.t = t;
        this.phones = phones;
        this.carried = carried;
        this.network = network;
        this.meGrids = meGrids;
        this.clock = clock;
        this.data = data;
        calls.setComputerEntries(this::entries);
    }

    /** The running computer with {@code number}, or null. */
    BecomCard card(int number) {
        return computers.get(number);
    }

    /** Where a computer reaches the network: its cable, its ME network or the antennas around it; empty for none. */
    List<CallGraph.Entry> entries(int number) {
        return entries.getOrDefault(number, List.of());
    }

    /** A BeCom Card's computer is running: it keeps its number, and a wired card joins the cable it touches. */
    void here(BecomCard card) {
        World world = card.world();
        if (world == null || world.isRemote) return;
        int dimension = world.provider.dimensionId;
        long pos = card.pos();
        PhoneRecord record = card.number() > 0 ? phones.record(card.number()) : null;
        if (record == null || record.kind() != PhoneKind.COMPUTER) {
            record = phones.registerBlockPhone(PhoneKind.COMPUTER, world, pos, null, "");
            card.setNumber(record.number());
        } else if (record.dimension() != dimension || record.pos() != pos) {
            record.setLocation(dimension, pos);
            phones.registry()
                .changed();
        }
        int number = card.number();
        BecomCard other = computers.get(number);
        if (other != null && other != card && other.world() != null) {
            // Two computers with one card's number: a copied card. The newer one gets a number of its own.
            record = phones.registerBlockPhone(PhoneKind.COMPUTER, world, pos, null, "");
            card.setNumber(record.number());
            number = card.number();
        }
        computers.put(number, card);
        data.get()
            .seen(number, clock.totalDay());
        if (card.wired()) {
            NodeRef at = new NodeRef(dimension, pos);
            if (!Integer.valueOf(number)
                .equals(wired.get(at))) {
                unwire(number);
                wired.put(at, number);
                network.busChanged(dimension, pos);
            }
            entries.put(number, CallGraph.Entry.of(number));
        } else if (card.me()) {
            // The ME card: its ME network, at Max, while the computer stands in that network's wireless range.
            unwire(number);
            appeng.api.networking.IGrid grid = MeAccess.gridInRange(card.meKey(), world, card.x(), card.y(), card.z());
            entries.put(
                number,
                grid == null ? List.of()
                    : List
                        .of(new CallGraph.Entry(new CallGraph.MeVertex(meGrids.idOf(grid)), Double.POSITIVE_INFINITY)));
        } else {
            unwire(number);
            entries.put(
                number,
                carried.entriesAt(
                    world,
                    RadioService.endOf(world, BlockPos.x(pos), BlockPos.y(pos), BlockPos.z(pos)),
                    null));
        }
    }

    void gone(BecomCard card) {
        if (computers.get(card.number()) != card) return;
        computers.remove(card.number());
        entries.remove(card.number());
        unwire(card.number());
    }

    /** Forgets where a computer's wired card was, and tells the bus that reached it there. */
    private void unwire(int number) {
        Iterator<Map.Entry<NodeRef, Integer>> it = wired.entrySet()
            .iterator();
        while (it.hasNext()) {
            Map.Entry<NodeRef, Integer> entry = it.next();
            if (entry.getValue() != number) continue;
            it.remove();
            network.busChanged(
                entry.getKey()
                    .dimension(),
                entry.getKey()
                    .pos());
        }
    }

    /** The number of the computer with a wired BeCom Card at a spot, or -1: a device on the cable that touches it. */
    public int wiredComputerAt(int dimension, long pos) {
        Integer number = wired.get(new NodeRef(dimension, pos));
        return number == null ? -1 : number;
    }

    /** A computer that hasn't run for {@code computerForgetDays} gives its number back. */
    void forgetStale(long today) {
        for (PhoneRecord record : List.copyOf(
            phones.registry()
                .all())) {
            if (record.kind() != PhoneKind.COMPUTER || computers.containsKey(record.number())) continue;
            Long seen = data.get()
                .seenOn(record.number());
            if (seen != null && today - seen > t.computerForgetDays()) {
                phones.unregister(record.number());
                BeCom.LOG.info("Computer {} hasn't run for {} days; its number is free", record.number(), today - seen);
            }
        }
    }

    /** Forgets when computers whose numbers are gone last ran. */
    void forgetGoneSeen() {
        AppsSavedData apps = data.get();
        for (int number : List.copyOf(apps.seenNumbers())) {
            if (phones.record(number) == null) apps.forget(number);
        }
    }
}
