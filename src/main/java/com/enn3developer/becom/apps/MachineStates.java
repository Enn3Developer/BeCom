package com.enn3developer.becom.apps;

import java.io.File;
import java.io.IOException;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.DimensionManager;

import com.enn3developer.becom.BeCom;

/**
 * Where a sleeping phone's machine is kept (how phone apps work): its state in a file of its own in the world's save,
 * written the moment it goes to sleep, so it never lags the kernel image OpenComputers writes for it, and read when the
 * phone's next machine wakes from it. A phone's machine keeps one address for good, and files its kernel image in one
 * fixed place, so each sleep writes over the last.
 */
final class MachineStates {

    private static final String DIR = "becom-phones";
    // OpenComputers files a machine's kernel image by the chunk its host stands in. A phone's machine says it stands
    // here while it saves, where no computer stands: one folder for every phone, which never moves.
    static final int ANCHOR = -30_000_000;
    private static final String[] IMAGES = { "_kernel", "_stack", "_tmp" };

    private MachineStates() {}

    /** Phone {@code number}'s sleeping machine, or null when it has none or it can't be read. */
    static NBTTagCompound load(int number) {
        File file = file(number);
        if (file == null || !file.isFile()) return null;
        try {
            return CompressedStreamTools.read(file);
        } catch (IOException e) {
            BeCom.LOG.warn("Couldn't read phone {}'s sleeping machine: it starts afresh", number, e);
            return null;
        }
    }

    static void save(int number, NBTTagCompound state) {
        File file = file(number);
        if (file == null) return;
        try {
            java.nio.file.Files.createDirectories(
                file.getParentFile()
                    .toPath());
            CompressedStreamTools.safeWrite(state, file);
        } catch (IOException e) {
            BeCom.LOG.warn("Couldn't keep phone {}'s machine as it went to sleep: it starts afresh", number, e);
        }
    }

    /** Forgets phone {@code number}'s sleeping machine: it woke, or it starts afresh. */
    static void discard(int number) {
        File file = file(number);
        if (file != null && file.isFile() && !file.delete())
            BeCom.LOG.warn("Couldn't delete phone {}'s sleeping machine", number);
    }

    /** Forgets phone {@code number}'s sleeping machine, and the kernel images OpenComputers wrote for it. */
    static void forget(int number, String machineAddress) {
        discard(number);
        File root = DimensionManager.getCurrentSaveRootDirectory();
        if (root == null) return;
        File images = new File(root, "opencomputers/state/0/" + (ANCHOR >> 4) + "." + (ANCHOR >> 4));
        for (String image : IMAGES) {
            File f = new File(images, machineAddress + image);
            if (f.isFile() && !f.delete()) BeCom.LOG.warn("Couldn't delete {}", f);
        }
    }

    private static File file(int number) {
        File root = DimensionManager.getCurrentSaveRootDirectory();
        return root == null ? null : new File(new File(root, DIR), number + ".dat");
    }
}
