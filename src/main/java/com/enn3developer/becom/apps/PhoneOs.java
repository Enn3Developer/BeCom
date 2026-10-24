package com.enn3developer.becom.apps;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;

import net.minecraft.item.ItemStack;

import com.enn3developer.becom.BeCom;

import li.cil.oc.api.Driver;
import li.cil.oc.api.Items;
import li.cil.oc.api.fs.FileSystem;
import li.cil.oc.api.fs.Handle;
import li.cil.oc.api.fs.Mode;

/**
 * BeCom OS's pieces OpenComputers needs: the EEPROM that boots a phone, and the BeCom Card's driver and tools disk.
 * Registered once at init, on both sides.
 */
public final class PhoneOs {

    private static ItemStack eeprom;
    private static String version;

    private PhoneOs() {}

    public static void init() {
        byte[] bios = resource("/assets/becom/lua/bios.lua");
        if (bios == null) {
            BeCom.LOG.error("BeCom OS's EEPROM code is missing from the jar: phone apps won't run");
        } else {
            eeprom = Items.registerEEPROM("EEPROM (BeCom OS)", bios, null, true);
        }
        Driver.add(new BecomCardDriver());
        Items.registerFloppy(
            "becom",
            11,
            () -> li.cil.oc.api.FileSystem.fromClass(BeCom.class, BeCom.MODID, "lua/tools"),
            true);
    }

    /** A copy of the phone's EEPROM, or null when its code was missing. */
    static ItemStack eeprom() {
        return eeprom == null ? null : eeprom.copy();
    }

    /**
     * What BeCom OS is, as a hash of its EEPROM code and every file on its system disk: a sleeping phone's machine
     * resumes only on the OS it went to sleep on, never an old kernel against new code.
     */
    static synchronized String version() {
        if (version == null) {
            try {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                byte[] bios = resource("/assets/becom/lua/bios.lua");
                if (bios != null) digest.update(bios);
                FileSystem disk = li.cil.oc.api.FileSystem.fromClass(BeCom.class, BeCom.MODID, "lua/os");
                if (disk != null) {
                    hash(digest, disk, "");
                    disk.close();
                }
                version = HexFormat.of()
                    .formatHex(digest.digest());
            } catch (NoSuchAlgorithmException | IOException e) {
                // Without a version no machine is ever resumed: each one starts afresh.
                BeCom.LOG.warn("Couldn't hash BeCom OS: phones' apps start afresh every time", e);
                version = "";
            }
        }
        return version;
    }

    private static void hash(MessageDigest digest, FileSystem disk, String dir) throws IOException {
        String[] names = disk.list(dir);
        if (names == null) return;
        Arrays.sort(names);
        for (String name : names) {
            String path = dir + name;
            digest.update(path.getBytes(StandardCharsets.UTF_8));
            if (disk.isDirectory(path)) {
                hash(digest, disk, path.endsWith("/") ? path : path + "/");
                continue;
            }
            int handle = disk.open(path, Mode.Read);
            try {
                Handle file = disk.getHandle(handle);
                byte[] buffer = new byte[8192];
                int read;
                while ((read = file.read(buffer)) > 0) digest.update(buffer, 0, read);
            } finally {
                disk.getHandle(handle)
                    .close();
            }
        }
    }

    private static byte[] resource(String path) {
        try (InputStream in = PhoneOs.class.getResourceAsStream(path)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            return null;
        }
    }
}
