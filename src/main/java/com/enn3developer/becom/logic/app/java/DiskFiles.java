package com.enn3developer.becom.logic.app.java;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * A phone's app files on its disk, as a Java app's round reaches them (docs/app-api.md §6.5): each app's in a folder
 * of its own under the phone's data folder, where BeCom OS keeps Lua apps' files, so both runtimes share the one disk.
 * A file weighs its bytes, as the host counts it. Files may come and go under it, written by the phone's machine: one
 * that went counts nothing.
 */
public final class DiskFiles implements AppFiles {

    private final File data;
    private final long room;

    /**
     * The files under {@code data}, on a disk with {@code room} bytes for them: the phone's share, less what the
     * installed apps take.
     */
    public DiskFiles(File data, long room) {
        this.data = data;
        this.room = room;
    }

    private File folder(String app) {
        return new File(data, app);
    }

    @Override
    public byte[] read(String app, String name) throws IOException {
        File file = new File(folder(app), name);
        return file.isFile() ? Files.readAllBytes(file.toPath()) : null;
    }

    @Override
    public void write(String app, String name, byte[] bytes) throws IOException {
        File folder = folder(app);
        Files.createDirectories(folder.toPath());
        Files.write(new File(folder, name).toPath(), bytes);
    }

    @Override
    public void remove(String app, String name) throws IOException {
        Files.deleteIfExists(new File(folder(app), name).toPath());
    }

    @Override
    public List<String> list(String app) {
        List<String> names = new ArrayList<>();
        File[] files = folder(app).listFiles();
        if (files != null) for (File file : files) if (file.isFile()) names.add(file.getName());
        return names;
    }

    @Override
    public long size(String app, String name) {
        return new File(folder(app), name).length();
    }

    @Override
    public long used(String app) {
        return bytes(folder(app));
    }

    @Override
    public long free() {
        return Math.max(0, room - bytes(data));
    }

    // The bytes of every file under a folder; 0 for none.
    private static long bytes(File folder) {
        File[] files = folder.listFiles();
        if (files == null) return 0;
        long total = 0;
        for (File file : files) total += file.isDirectory() ? bytes(file) : file.length();
        return total;
    }
}
