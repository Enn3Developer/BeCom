package com.enn3developer.becom.api;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** An object's codec, field by field: {@link Codec#object}'s. */
final class ObjectCodec<T> implements Codec<T> {

    private final Function<Value, T> read;
    private final List<Codec.Field<T, ?>> fields;

    private ObjectCodec(Function<Value, T> read, List<Codec.Field<T, ?>> fields) {
        this.read = read;
        this.fields = fields;
    }

    @SafeVarargs
    static <T> Codec<T> of(Function<Value, T> read, Codec.Field<T, ?>... fields) {
        for (int i = 0; i < fields.length; i++) for (int j = 0; j < i; j++) if (fields[i].name()
            .equals(fields[j].name()))
            throw new IllegalArgumentException("field '" + fields[i].name() + "' is there twice");
        return new ObjectCodec<>(read, List.of(fields));
    }

    @Override
    public Value encode(T value) {
        if (value == null) throw new IllegalArgumentException("null isn't an object this codec writes");
        Map<String, Object> table = new LinkedHashMap<>();
        for (Codec.Field<T, ?> field : fields) table.put(field.name(), write(field, value));
        return Value.of(table);
    }

    private static <T, F> Value write(Codec.Field<T, F> field, T value) {
        try {
            return field.codec()
                .encode(
                    field.get()
                        .apply(value));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(field.name() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public T decode(Value value) {
        if (!value.isTable()) throw new Value.Mismatch("a table, not " + value.kind());
        return read.apply(value);
    }
}
