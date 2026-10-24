package com.enn3developer.becom.logic.app.java;

import java.io.IOException;
import java.util.List;

/**
 * A phone's app files, as a Java app's {@code storage} reaches them (docs/app-api.md §6.5): the same folders Lua apps'
 * are in, on the phone's own disk. Called from a round's worker.
 */
public interface AppFiles {

    /** The file's bytes; null when there's no such file. */
    byte[] read(String app, String name) throws IOException;

    void write(String app, String name, byte[] bytes) throws IOException;

    void remove(String app, String name) throws IOException;

    /** The app's files' names. */
    List<String> list(String app) throws IOException;

    /** The bytes of one of the app's files; 0 for none. */
    long size(String app, String name);

    /** The bytes the app's files take. */
    long used(String app);

    /** The bytes left on the phone: what neither the installed apps nor any app's files take. */
    long free();
}
