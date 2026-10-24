package com.enn3developer.becom.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Turns a {@code T} into plain data and back (docs/app-api.md §4.5): how state fields, messages and their data are
 * typed in Java while staying the tables a Lua app has.
 *
 * <pre>
 * 
 * static final Codec&lt;Pin&gt; PIN = Codec
 *     .object(Pin::new, Codec.field("x", Codec.LONG, Pin::x), Codec.field("z", Codec.LONG, Pin::z));
 * </pre>
 *
 * Decoding never trusts its input: data that doesn't fit throws {@link Value.Mismatch}, naming where. Decoded lists
 * and maps are unmodifiable.
 */
public interface Codec<T> {

    /** {@code value} as plain data. @throws IllegalArgumentException for a value the codec can't write, as null */
    Value encode(T value);

    /** The {@code T} plain data holds. @throws Value.Mismatch when it doesn't hold one */
    T decode(Value value);

    Codec<String> STRING = of(Value::of, Value::asString);
    /** An integer; a float with a whole value reads as one, as Lua's {@code math.tointeger} reads it. */
    Codec<Long> LONG = of(Value::of, Value::asLong);
    /** Any number. */
    Codec<Double> DOUBLE = of(Value::of, Value::asDouble);
    Codec<Boolean> BOOL = of(Value::of, Value::asBoolean);
    /** Raw, untyped data, as it came: nil included. */
    Codec<Value> VALUE = new Codec<>() {

        @Override
        public Value encode(Value value) {
            return value == null ? Value.NIL : value;
        }

        @Override
        public Value decode(Value value) {
            return value;
        }
    };

    /** A codec of the two functions. Neither sees null: nil is never a {@code T} but through {@link #optional}. */
    static <T> Codec<T> of(Function<T, Value> encode, Function<Value, T> decode) {
        return new Codec<>() {

            @Override
            public Value encode(T value) {
                if (value == null) throw new IllegalArgumentException("null isn't a value this codec writes");
                return encode.apply(value);
            }

            @Override
            public T decode(Value value) {
                return decode.apply(value);
            }
        };
    }

    /** A list: a table keyed 1, 2, 3..., read as Lua's {@code ipairs} reads it. */
    static <T> Codec<List<T>> list(Codec<T> items) {
        return of(list -> {
            List<Object> out = new ArrayList<>(list.size());
            for (T item : list) out.add(items.encode(item));
            return Value.of(out);
        }, value -> {
            List<T> out = new ArrayList<>();
            int i = 1;
            for (Value item : value.list()) {
                try {
                    out.add(items.decode(item));
                } catch (Value.Mismatch e) {
                    throw e.at("[" + i + "]");
                }
                i++;
            }
            return Collections.unmodifiableList(out);
        });
    }

    /** A map: a table with string keys only. */
    static <T> Codec<Map<String, T>> map(Codec<T> values) {
        return of(map -> {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<String, T> e : map.entrySet()) out.put(e.getKey(), values.encode(e.getValue()));
            return Value.of(out);
        }, value -> {
            Map<String, Value> fields = value.fields();
            if (fields.size() != value.size()) throw new Value.Mismatch("a map has only string keys");
            Map<String, T> out = new LinkedHashMap<>();
            for (Map.Entry<String, Value> e : fields.entrySet()) {
                try {
                    out.put(e.getKey(), values.decode(e.getValue()));
                } catch (Value.Mismatch x) {
                    throw x.at(e.getKey());
                }
            }
            return Collections.unmodifiableMap(out);
        });
    }

    /** A value that may be nil. */
    static <T> Codec<Optional<T>> optional(Codec<T> codec) {
        return of(
            optional -> optional.map(codec::encode)
                .orElse(Value.NIL),
            value -> value.isNil() ? Optional.empty() : Optional.of(codec.decode(value)));
    }

    // region Objects, field by field

    /** One field of an object: its name in the table, its codec, and how to get it from the object. */
    record Field<T, F> (String name, Codec<F> codec, Function<T, F> get) {

        public Field {
            if (name == null || name.isEmpty()) throw new IllegalArgumentException("a field needs a name");
        }

        F read(Value table) {
            try {
                return codec.decode(table.get(name));
            } catch (Value.Mismatch e) {
                throw e.at(name);
            }
        }
    }

    static <T, F> Field<T, F> field(String name, Codec<F> codec, Function<T, F> get) {
        return new Field<>(name, codec, get);
    }

    interface Make3<A, B, C, T> {

        T make(A a, B b, C c);
    }

    interface Make4<A, B, C, D, T> {

        T make(A a, B b, C c, D d);
    }

    interface Make5<A, B, C, D, E, T> {

        T make(A a, B b, C c, D d, E e);
    }

    interface Make6<A, B, C, D, E, F, T> {

        T make(A a, B b, C c, D d, E e, F f);
    }

    static <T, A> Codec<T> object(Function<A, T> make, Field<T, A> a) {
        return ObjectCodec.of(t -> make.apply(a.read(t)), a);
    }

    static <T, A, B> Codec<T> object(BiFunction<A, B, T> make, Field<T, A> a, Field<T, B> b) {
        return ObjectCodec.of(t -> make.apply(a.read(t), b.read(t)), a, b);
    }

    static <T, A, B, C> Codec<T> object(Make3<A, B, C, T> make, Field<T, A> a, Field<T, B> b, Field<T, C> c) {
        return ObjectCodec.of(t -> make.make(a.read(t), b.read(t), c.read(t)), a, b, c);
    }

    static <T, A, B, C, D> Codec<T> object(Make4<A, B, C, D, T> make, Field<T, A> a, Field<T, B> b, Field<T, C> c,
        Field<T, D> d) {
        return ObjectCodec.of(t -> make.make(a.read(t), b.read(t), c.read(t), d.read(t)), a, b, c, d);
    }

    static <T, A, B, C, D, E> Codec<T> object(Make5<A, B, C, D, E, T> make, Field<T, A> a, Field<T, B> b, Field<T, C> c,
        Field<T, D> d, Field<T, E> e) {
        return ObjectCodec.of(t -> make.make(a.read(t), b.read(t), c.read(t), d.read(t), e.read(t)), a, b, c, d, e);
    }

    static <T, A, B, C, D, E, F> Codec<T> object(Make6<A, B, C, D, E, F, T> make, Field<T, A> a, Field<T, B> b,
        Field<T, C> c, Field<T, D> d, Field<T, E> e, Field<T, F> f) {
        return ObjectCodec
            .of(t -> make.make(a.read(t), b.read(t), c.read(t), d.read(t), e.read(t), f.read(t)), a, b, c, d, e, f);
    }

    // endregion
}
