package com.enn3developer.becom.api;

/**
 * A codec that reads a message's whole table, not its {@code data} or {@code value}: a result's {@code ok},
 * {@code reason} and fields, a system message's fields, a {@link Keyed} widget's {@code key} and {@code value}. Only
 * BeCom makes these, since where those fields sit is the protocol's business (docs/app-api.md §4.5).
 */
final class WholeCodec<T> implements Codec<T> {

    private final Codec<T> codec;

    WholeCodec(Codec<T> codec) {
        this.codec = codec;
    }

    @Override
    public Value encode(T value) {
        return codec.encode(value);
    }

    @Override
    public T decode(Value value) {
        return codec.decode(value);
    }
}
