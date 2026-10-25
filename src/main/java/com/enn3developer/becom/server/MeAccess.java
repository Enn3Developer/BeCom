package com.enn3developer.becom.server;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import appeng.api.AEApi;
import appeng.api.features.ILocatable;
import appeng.api.implementations.tiles.IWirelessAccessPoint;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.util.DimensionalCoord;
import appeng.tile.networking.TileWireless;

/**
 * Where an ME Phone has service: inside the wireless range of the ME network it's linked to,
 * by AE2's own rule, so GTNH's ranges and booster cards apply unchanged. AE2 keeps that rule for its own wireless
 * terminals, and an ME Phone isn't one, so this is the same test on the same access points.
 */
public final class MeAccess {

    private MeAccess() {}

    /**
     * How a spot stands with the ME network {@code key} links to: in its range, with {@code grid}; or {@code why}
     * not, {@code "no_me"} with no network to link to, {@code "no_power"} while it's unpowered, or
     * {@code "out_of_range"} (docs/app-api.md §6.6).
     */
    public record Reach(IGrid grid, String why) {

        public static final Reach NO_ME = new Reach(null, "no_me");
        static final Reach NO_POWER = new Reach(null, "no_power");
        static final Reach OUT_OF_RANGE = new Reach(null, "out_of_range");
    }

    /** The ME network {@code key} links to, if {@code player} stands in its wireless range; else null. */
    public static IGrid gridInRange(String key, EntityPlayer player) {
        return gridInRange(key, player.worldObj, player.posX, player.posY, player.posZ);
    }

    /** The ME network {@code key} links to, if a spot in {@code world} is in its wireless range; else null. */
    public static IGrid gridInRange(String key, World world, double x, double y, double z) {
        return reach(key, world, x, y, z).grid();
    }

    /** How a spot in {@code world} stands with the ME network {@code key} links to. */
    public static Reach reach(String key, World world, double x, double y, double z) {
        IGrid grid = linked(key);
        if (grid == null) return Reach.NO_ME;
        // An unpowered network's access points are all down: it's the power that's missing, not the range.
        if (!grid.<IEnergyGrid>getCache(IEnergyGrid.class)
            .isNetworkPowered()) return Reach.NO_POWER;
        for (IGridNode machine : grid.getMachines(TileWireless.class)) {
            if (machine.getMachine() instanceof IWirelessAccessPoint wap && wap.isActive()
                && reaches(wap, world, x, y, z)) {
                return new Reach(grid, null);
            }
        }
        return Reach.OUT_OF_RANGE;
    }

    /** The ME network whose Security Station {@code key} names, as AE2 wrote it: null for none. */
    private static IGrid linked(String key) {
        if (key == null || key.isEmpty()) return null;
        long serial;
        try {
            serial = Long.parseLong(key);
        } catch (NumberFormatException e) {
            return null;
        }
        ILocatable found = AEApi.instance()
            .registries()
            .locatable()
            .getLocatableBy(serial);
        if (!(found instanceof IGridHost host)) return null;
        IGridNode node = host.getGridNode(ForgeDirection.UNKNOWN);
        return node == null ? null : node.getGrid();
    }

    /** AE2's test: same world, and closer to the access point than its range, boosters counted. */
    private static boolean reaches(IWirelessAccessPoint wap, World world, double x, double y, double z) {
        DimensionalCoord at = wap.getLocation();
        if (at.getWorld() != world) return false;
        double range = wap.getRange();
        double dx = at.x - x;
        double dy = at.y - y;
        double dz = at.z - z;
        return dx * dx + dy * dy + dz * dz < range * range;
    }
}
