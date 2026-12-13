package com.enn3developer.becom.server;

import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.DimensionManager;

import com.enn3developer.becom.logic.radio.Terrain;

/**
 * Every loaded dimension's height cache: filled from chunks as they load and save, written next to the
 * dimension's own saves when the world saves. Server thread only.
 */
public final class HeightCaches {

    private static final String DIR = "becom_heights";
    // A region nobody read for ten minutes leaves memory after the next save; it's on disk.
    private static final long IDLE_TICKS = 10 * 60 * 20;

    /** Notified when a chunk's cached terrain height actually changed. */
    @FunctionalInterface
    public interface TerrainListener {

        void onTerrainChanged(int dimension, int chunkX, int chunkZ);
    }

    private final Map<Integer, HeightCache> caches = new HashMap<>();
    // Chunks whose blocks changed this tick; re-read on the next tick once BreakEvent/PlaceEvent have updated
    // heightMap.
    private final Map<Integer, Set<Long>> dirtyChunks = new HashMap<>();
    private long tick;

    /** The cache of a loaded world's dimension, made on first use. */
    public HeightCache of(World world) {
        return caches.computeIfAbsent(world.provider.dimensionId, d -> create(world));
    }

    /** The terrain of a dimension; sea level everywhere when it isn't loaded. */
    public Terrain terrain(int dimension) {
        HeightCache cache = caches.get(dimension);
        if (cache != null) return cache;
        WorldServer world = DimensionManager.getWorld(dimension);
        return world != null ? of(world) : (x, z) -> 64;
    }

    private static HeightCache create(World world) {
        File dir = null;
        if (world instanceof WorldServer server && server.getChunkSaveLocation() != null) {
            dir = new File(server.getChunkSaveLocation(), DIR);
        }
        // "Terrain that was never loaded is assumed to be at sea level", as a heightmap would read it.
        return new HeightCache(dir, world.provider.getAverageGroundLevel());
    }

    public boolean chunkChanged(World world, Chunk chunk) {
        if (world.isRemote) return false;
        return of(world).update(chunk);
    }

    /** Marks a chunk to be re-read from its heightmap on the next server tick. */
    public void markDirty(World world, int chunkX, int chunkZ) {
        if (world.isRemote) return;
        dirtyChunks.computeIfAbsent(world.provider.dimensionId, d -> new HashSet<>())
            .add(ChunkCoordIntPair.chunkXZ2Int(chunkX, chunkZ));
    }

    public void worldSaved(World world) {
        if (world.isRemote) return;
        HeightCache cache = caches.get(world.provider.dimensionId);
        if (cache == null) return;
        cache.save();
        cache.evict(IDLE_TICKS);
    }

    public void worldUnloaded(World world) {
        if (world.isRemote) return;
        dirtyChunks.remove(world.provider.dimensionId);
        HeightCache cache = caches.remove(world.provider.dimensionId);
        if (cache != null) cache.save();
    }

    public void tick() {
        tick(null);
    }

    public void tick(TerrainListener listener) {
        tick++;
        for (HeightCache cache : caches.values()) cache.setNow(tick);
        if (dirtyChunks.isEmpty()) return;
        for (Map.Entry<Integer, Set<Long>> entry : dirtyChunks.entrySet()) {
            int dim = entry.getKey();
            WorldServer world = DimensionManager.getWorld(dim);
            if (world == null) continue;
            HeightCache cache = of(world);
            for (long packed : entry.getValue()) {
                int cx = (int) packed;
                int cz = (int) (packed >> 32);
                if (!world.getChunkProvider()
                    .chunkExists(cx, cz)) continue;
                Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
                if (cache.update(chunk) && listener != null) {
                    listener.onTerrainChanged(dim, cx, cz);
                }
            }
        }
        dirtyChunks.clear();
    }

    /** Writes everything, as the server stops. */
    public void saveAll() {
        for (HeightCache cache : caches.values()) cache.save();
    }

    public int dimensions() {
        return caches.size();
    }
}
