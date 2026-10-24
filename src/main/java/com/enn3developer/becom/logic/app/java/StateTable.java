package com.enn3developer.becom.logic.app.java;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import com.enn3developer.becom.api.Key;
import com.enn3developer.becom.api.MutableState;
import com.enn3developer.becom.api.State;
import com.enn3developer.becom.api.Value;

/**
 * A Java app's state (docs/app-api.md §4.1): a plain-data table, the one a Lua app keeps, seen read-only by handlers
 * and surfaces, and written through a handle {@code write()} gives a handler, which sets the dirty flag and goes stale
 * when that handler returns. Each field holds plain data a key's codec wrote, so a stored value can't change behind
 * the state's back.
 */
final class StateTable {

    private Map<Object, Object> table;
    private boolean dirty;
    // A handle is good while the generation it was given in is current; begin and finish move it on.
    private long generation;
    private boolean writable;
    // How many times write() was called, so a round knows which handlers wrote.
    private long writes;
    private final State view = new View();

    StateTable(Map<Object, Object> table) {
        this.table = table;
    }

    /** The read-only state handlers and surfaces get. */
    State view() {
        return view;
    }

    boolean dirty() {
        return dirty;
    }

    void clean() {
        dirty = false;
    }

    long writes() {
        return writes;
    }

    /** Marks it to draw, as {@code app.open} does, whether or not anything was written. */
    void touch() {
        dirty = true;
    }

    /** Starts a handler ({@code writable}), or a surface, which may not write. */
    void begin(boolean writable) {
        generation++;
        this.writable = writable;
    }

    /** Ends what {@link #begin} started: its handles are stale from now on. */
    void finish() {
        generation++;
        writable = false;
    }

    /** The table, plain data. */
    Map<Object, Object> table() {
        return table;
    }

    private <T> T read(Key<T> key) {
        Object raw = table.get(key.name());
        if (raw == null) return key.fallback();
        try {
            return key.codec()
                .decode(Value.of(raw));
        } catch (Value.Mismatch e) {
            throw new IllegalStateException(
                "state." + key.name()
                    + " holds what "
                    + key
                    + " doesn't read: "
                    + e.getMessage()
                    + "; do two keys "
                    + "disagree about it?",
                e);
        }
    }

    private final class View implements State {

        @Override
        public <T> T get(Key<T> key) {
            return read(key);
        }

        @Override
        public MutableState write() {
            if (!writable) throw new IllegalStateException(
                "state.write() works only in handlers: view and hud draw state, they don't change it");
            dirty = true;
            writes++;
            return new Handle(generation);
        }

        @Override
        public Value asValue() {
            return Value.of(table);
        }
    }

    private final class Handle implements MutableState {

        private final long born;

        Handle(long born) {
            this.born = born;
        }

        private void live() {
            if (born != generation) throw new IllegalStateException("stale write handle");
        }

        @Override
        public <T> T get(Key<T> key) {
            live();
            return read(key);
        }

        @Override
        public MutableState write() {
            live();
            return this;
        }

        @Override
        public Value asValue() {
            live();
            return Value.of(table);
        }

        @Override
        public <T> MutableState set(Key<T> key, T value) {
            live();
            if (value == null) table.remove(key.name());
            else table.put(
                key.name(),
                key.codec()
                    .encode(value)
                    .plain());
            return this;
        }

        @Override
        public <T> MutableState update(Key<T> key, UnaryOperator<T> change) {
            live();
            return set(key, change.apply(read(key)));
        }

        @Override
        public MutableState remove(Key<?> key) {
            live();
            table.remove(key.name());
            return this;
        }

        @Override
        public <T> List<T> list(Key<List<T>> key) {
            live();
            return new Written<>(this, key);
        }

        @Override
        public MutableState load(Value saved) {
            live();
            if (saved == null || saved.isNil()) table = new LinkedHashMap<>();
            else if (saved.isTable()) table = new LinkedHashMap<>((Map<?, ?>) saved.plain());
            else throw new IllegalArgumentException("state loads from a table, not " + saved);
            return this;
        }
    }

    /** A list field, each change to which is written back: good as long as its handle. */
    private static final class Written<T> extends AbstractList<T> {

        private final Handle handle;
        private final Key<List<T>> key;

        Written(Handle handle, Key<List<T>> key) {
            this.handle = handle;
            this.key = key;
        }

        private List<T> now() {
            List<T> list = handle.get(key);
            return list == null ? List.of() : list;
        }

        private void write(List<T> list) {
            handle.set(key, list);
        }

        @Override
        public T get(int index) {
            return now().get(index);
        }

        @Override
        public int size() {
            return now().size();
        }

        @Override
        public T set(int index, T element) {
            List<T> list = new ArrayList<>(now());
            T old = list.set(index, element);
            write(list);
            return old;
        }

        @Override
        public void add(int index, T element) {
            List<T> list = new ArrayList<>(now());
            list.add(index, element);
            write(list);
            modCount++;
        }

        @Override
        public T remove(int index) {
            List<T> list = new ArrayList<>(now());
            T old = list.remove(index);
            write(list);
            modCount++;
            return old;
        }
    }
}
