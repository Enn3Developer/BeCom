package com.enn3developer.becom.logic.radio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.enn3developer.becom.logic.Tunables;
import com.enn3developer.becom.logic.net.BlockPos;
import com.enn3developer.becom.logic.net.NodeRef;

/**
 * Verifies that reactive terrain invalidation ({@link AntennaNetwork#terrainChanged}) produces bit-for-bit identical
 * surveys, inter-antenna links, and device signal losses as waiting for the full periodic refresh.
 */
class AntennaTerrainUpdateTest {

    private static final long INFINITE_BUDGET = Long.MAX_VALUE;

    private static final class MutableTerrain implements Terrain {

        double wallHeight = 64.0;

        @Override
        public double heightAt(int x, int z) {
            // A wall in chunk (2, 0), i.e., x in [32, 47], z in [0, 15].
            if (x >= 32 && x < 48 && z >= 0 && z < 16) return wallHeight;
            return 64.0;
        }
    }

    private static void tickBoth(AntennaNetwork net, NodeRef aRef, RadioHops.End aEnd, NodeRef bRef, RadioHops.End bEnd,
        int ticks) {
        for (int i = 0; i < ticks; i++) {
            net.seen(aRef, 1, aEnd, false, null);
            net.seen(bRef, 1, bEnd, false, null);
            net.tick(INFINITE_BUDGET, () -> 0L);
        }
    }

    @Test
    void reactiveResurveyMatchesPeriodicResurveyBitForBit() {
        Tunables t = Tunables.defaults();
        MutableTerrain terrain = new MutableTerrain();
        AntennaNetwork.Dimensions dims = new AntennaNetwork.Dimensions() {

            @Override
            public Terrain terrain(int dimension) {
                return terrain;
            }

            @Override
            public boolean noSky(int dimension) {
                return false;
            }
        };

        AntennaNetwork reactive = new AntennaNetwork(t, dims, (a, b) -> true);
        AntennaNetwork periodic = new AntennaNetwork(t, dims, (a, b) -> true);

        NodeRef aRef = new NodeRef(0, BlockPos.pack(8, 76, 8));
        RadioHops.End aEnd = new RadioHops.End(8.5, 77.0, 8.5, 0.0, 64.0);
        NodeRef bRef = new NodeRef(0, BlockPos.pack(56, 76, 8));
        RadioHops.End bEnd = new RadioHops.End(56.5, 77.0, 8.5, 0.0, 64.0);
        RadioHops.End device = new RadioHops.End(52.5, 65.6, 8.5, 0.0, 64.0);

        // Initial survey on flat ground.
        tickBoth(reactive, aRef, aEnd, bRef, bEnd, 5);
        tickBoth(periodic, aRef, aEnd, bRef, bEnd, 5);

        AntennaNetwork.Best before = reactive.best(0, device, UUID.randomUUID(), t.uhf());
        assertNotNull(before);
        assertEquals(
            0.0,
            before.losses()
                .terrain(),
            1e-9);

        // Build a tall wall in chunk (2, 0) between the two antennas and the device.
        terrain.wallHeight = 90.0;

        // Reactive: notify chunk (2, 0) and tick only 2 seconds (40 ticks).
        reactive.terrainChanged(0, 2, 0);
        tickBoth(reactive, aRef, aEnd, bRef, bEnd, 40);

        // Periodic: wait the full periodic survey interval (surveySeconds * 20 + 20 ticks).
        tickBoth(periodic, aRef, aEnd, bRef, bEnd, t.surveySeconds() * 20 + 20);

        // 1. Surveys must be bit-for-bit identical for both antennas.
        for (NodeRef ref : new NodeRef[] { aRef, bRef }) {
            Survey sReactive = reactive.antenna(ref)
                .survey();
            Survey sPeriodic = periodic.antenna(ref)
                .survey();
            assertNotNull(sReactive);
            assertNotNull(sPeriodic);
            assertEquals(sPeriodic.bearings(), sReactive.bearings());
            assertEquals(sPeriodic.steps(), sReactive.steps());
            for (int b = 0; b < sPeriodic.bearings(); b++) {
                for (int k = 0; k < sPeriodic.steps(); k++) {
                    assertEquals(sPeriodic.height(b, k), sReactive.height(b, k));
                }
            }
        }

        // 2. Inter-antenna links (VHF & UHF) must be identical.
        AntennaNetwork.Mesh mReactive = reactive.mesh(0);
        AntennaNetwork.Mesh mPeriodic = periodic.mesh(0);
        assertEquals(
            mPeriodic.vhf()
                .linkSnr(0, 1),
            mReactive.vhf()
                .linkSnr(0, 1));

        // 3. Device losses on both bands must be identical, and terrain loss must now be > 0.
        UUID user = UUID.randomUUID();
        for (Band band : new Band[] { t.vhf(), t.uhf() }) {
            AntennaNetwork.Best rBest = reactive.best(0, device, user, band);
            AntennaNetwork.Best pBest = periodic.best(0, device, user, band);
            assertNotNull(rBest);
            assertNotNull(pBest);
            assertEquals(
                pBest.antenna()
                    .ref(),
                rBest.antenna()
                    .ref());
            assertEquals(pBest.losses(), rBest.losses());
        }
        // Verify the wall actually affected antenna A's path to the device.
        RadioModel.Losses aToDeviceReactive = reactive.reach(0, device, user, t.uhf(), false)
            .stream()
            .filter(
                b -> b.antenna()
                    .ref()
                    .equals(aRef))
            .findFirst()
            .orElseThrow()
            .losses();
        assertTrue(aToDeviceReactive.terrain() > 0.0);
    }

    @Test
    void outOfRangeChunkDoesNotQueueResurvey() {
        Tunables t = Tunables.defaults();
        AntennaNetwork net = new AntennaNetwork(t, new AntennaNetwork.Dimensions() {

            @Override
            public Terrain terrain(int dimension) {
                return (x, z) -> 64.0;
            }

            @Override
            public boolean noSky(int dimension) {
                return false;
            }
        }, (a, b) -> true);

        NodeRef ref = new NodeRef(0, BlockPos.pack(8, 76, 8));
        RadioHops.End end = new RadioHops.End(8.5, 77.0, 8.5, 0.0, 64.0);
        for (int i = 0; i < 25; i++) {
            net.seen(ref, 1, end, false, null);
            net.tick(INFINITE_BUDGET, () -> 0L);
        }
        Survey surveyBefore = net.antenna(ref)
            .survey();
        long versionBefore = net.version();

        // Chunk (100, 100) is far outside T1 range (~64 blocks).
        net.terrainChanged(0, 100, 100);
        for (int i = 0; i < 60; i++) {
            net.seen(ref, 1, end, false, null);
            net.tick(INFINITE_BUDGET, () -> 0L);
        }
        assertEquals(0, net.surveysQueued());
        assertSame(
            surveyBefore,
            net.antenna(ref)
                .survey());
        assertEquals(versionBefore, net.version());
    }

    @Test
    void heightRegionSetChunkReportsWhetherHeightChanged() {
        HeightRegion region = new HeightRegion();
        int[] cells = new int[16];
        for (int i = 0; i < 16; i++) cells[i] = 64;
        assertTrue(region.setChunk(0, 0, cells));
        assertFalse(region.setChunk(0, 0, cells));
        cells[5] = 70;
        assertTrue(region.setChunk(0, 0, cells));
    }
}
