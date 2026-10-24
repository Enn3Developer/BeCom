package com.enn3developer.becom.api;

/**
 * A field of an app's state (docs/app-api.md §4.5), declared once with its codec and the value it reads as when the
 * state doesn't have it:
 *
 * <pre>
 * 
 * static final Key&lt;String&gt; NOTE = Key.of("note", Codec.STRING, "");
 * </pre>
 *
 * Two keys of the same name are the same field: if they disagree about its type, reading it as the wrong one throws
 * {@code IllegalStateException}.
 */
public final class Key<T> {

    private final String name;
    private final Codec<T> codec;
    private final T fallback;

    private Key(String name, Codec<T> codec, T fallback) {
        this.name = name;
        this.codec = codec;
        this.fallback = fallback;
    }

    /** @param fallback what the field reads as while the state doesn't have it; null for nothing */
    public static <T> Key<T> of(String name, Codec<T> codec, T fallback) {
        if (name == null || name.isEmpty()) throw new IllegalArgumentException("a key needs a name");
        if (codec == null) throw new IllegalArgumentException("key " + name + " needs a codec");
        return new Key<>(name, codec, fallback);
    }

    public String name() {
        return name;
    }

    public Codec<T> codec() {
        return codec;
    }

    public T fallback() {
        return fallback;
    }

    @Override
    public String toString() {
        return "Key(" + name + ")";
    }
}
