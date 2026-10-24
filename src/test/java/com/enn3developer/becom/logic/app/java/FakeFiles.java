package com.enn3developer.becom.logic.app.java;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A phone's app files in memory, with room for {@code capacity} bytes. */
final class FakeFiles implements AppFiles {

    final Map<String, byte[]> files = new LinkedHashMap<>();
    long capacity;

    FakeFiles(long capacity) {
        this.capacity = capacity;
    }

    @Override
    public byte[] read(String app, String name) {
        return files.get(app + "/" + name);
    }

    @Override
    public void write(String app, String name, byte[] bytes) {
        files.put(app + "/" + name, bytes);
    }

    @Override
    public void remove(String app, String name) {
        files.remove(app + "/" + name);
    }

    @Override
    public List<String> list(String app) {
        List<String> out = new ArrayList<>();
        for (String path : files.keySet()) if (path.startsWith(app + "/")) out.add(path.substring(app.length() + 1));
        return out;
    }

    @Override
    public long size(String app, String name) {
        byte[] bytes = files.get(app + "/" + name);
        return bytes == null ? 0 : bytes.length;
    }

    @Override
    public long used(String app) {
        long used = 0;
        for (String name : list(app)) used += size(app, name);
        return used;
    }

    @Override
    public long free() {
        long used = 0;
        for (byte[] bytes : files.values()) used += bytes.length;
        return Math.max(0, capacity - used);
    }
}
