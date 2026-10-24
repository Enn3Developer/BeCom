package com.enn3developer.becom.api;

/**
 * A value widget's choice, with the key that says which widget it was (docs/app-api.md §4.5): one toggle message for
 * every switch in a list, each bound to its own key.
 *
 * <pre>
 * static final Msg&lt;Keyed&lt;Boolean&gt;&gt; SWITCH = Msg.on(ID, "switch", Keyed.of(Codec.BOOL));
 * Ui.toggle("Network")
 *     .value(on)
 *     .on(SWITCH, "net"); // the handler reads msg.data().key() and .value()
 * </pre>
 *
 * On the wire the key is the message's {@code key} and the choice its {@code value}, as a Lua app reads them.
 */
public record Keyed<V> (String key, V value) {

    /** The codec of a keyed {@code V}, read from a message's {@code key} and {@code value}. */
    public static <V> Codec<Keyed<V>> of(Codec<V> value) {
        Codec<Keyed<V>> fields = Codec.object(
            Keyed::new,
            Codec.field("key", Codec.STRING, Keyed::key),
            Codec.field("value", value, Keyed::value));
        return new WholeCodec<>(fields);
    }
}
