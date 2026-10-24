package com.enn3developer.becom.api;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import com.enn3developer.becom.logic.app.AppManifest;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * A message, declared once (docs/app-api.md §4.5): its name, the handler tree it lands in, and what it carries.
 *
 * <pre>
 * 
 * static final Msg&lt;Void&gt; ADD = Msg.on(ID, "add"); // on.&lt;id&gt;.add, no data
 * static final Msg&lt;String&gt; EDIT = Msg.on(ID, "edit", Codec.STRING); // an input's text
 * static final Msg&lt;String&gt; SET = Msg.remote(ID, "set", Codec.STRING); // inbox.remote.set
 * </pre>
 *
 * Where its data sits in the message's table is the one Lua uses: a widget's choice in {@code value}, anything else
 * in {@code data}; system messages and results read their fields from the whole table.
 */
public final class Msg<T> {

    /** The handler trees (docs/app-api.md §4). */
    public enum Tree {

        /** The app's own messages: its widgets, timers, effect results, and the system's. */
        ON,
        /** From the other apps on the same phone. */
        PHONE,
        /** From the network. */
        REMOTE;

        /** As the round protocol names it: {@code "on"}, {@code "phone"} or {@code "remote"}. */
        public String word() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final Tree tree;
    private final String type;
    private final Codec<T> codec;

    private Msg(Tree tree, String type, Codec<T> codec) {
        this.tree = tree;
        this.type = type;
        this.codec = codec;
    }

    // region Declaring

    /** One of the app's own messages, carrying nothing: {@code on.<namespace>.<name>}. */
    public static Msg<Void> on(String namespace, String name) {
        return new Msg<>(Tree.ON, own(namespace, name), null);
    }

    /** One of the app's own messages, carrying a {@code T}. */
    public static <T> Msg<T> on(String namespace, String name, Codec<T> codec) {
        return new Msg<>(Tree.ON, own(namespace, name), carried(codec));
    }

    /** A message for app {@code app} on the same phone, carrying nothing: its {@code inbox.phone.<name>}. */
    public static Msg<Void> phone(String app, String name) {
        return new Msg<>(Tree.PHONE, inbox(app, name), null);
    }

    public static <T> Msg<T> phone(String app, String name, Codec<T> codec) {
        return new Msg<>(Tree.PHONE, inbox(app, name), carried(codec));
    }

    /** A message for app {@code app} over the network, carrying nothing: its {@code inbox.remote.<name>}. */
    public static Msg<Void> remote(String app, String name) {
        return new Msg<>(Tree.REMOTE, inbox(app, name), null);
    }

    public static <T> Msg<T> remote(String app, String name, Codec<T> codec) {
        return new Msg<>(Tree.REMOTE, inbox(app, name), carried(codec));
    }

    /** One of the system's messages, which {@link Sys} declares: no app may declare one. */
    static <T> Msg<T> system(String type, Codec<T> codec) {
        return new Msg<>(Tree.ON, type, codec);
    }

    private static String own(String namespace, String name) {
        String type = namespace + "." + name;
        String bad = AppTree.badMessage(type);
        if (bad != null) throw new IllegalArgumentException(bad);
        return type;
    }

    private static String inbox(String app, String name) {
        String bad = app == null ? "an inbox message needs the app it's for" : AppManifest.badId(app);
        if (bad != null) throw new IllegalArgumentException(bad);
        return own(app, name);
    }

    private static <T> Codec<T> carried(Codec<T> codec) {
        if (codec == null) throw new IllegalArgumentException("a message that carries data needs its codec");
        return codec;
    }

    // endregion

    // region What it is

    public Tree tree() {
        return tree;
    }

    /** Its dotted name: {@code "examplemod_notes.add"}. */
    public String type() {
        return type;
    }

    /** Its first segment: the app an inbox message is for, or an app's own message's namespace. */
    public String namespace() {
        return type.substring(0, type.indexOf('.'));
    }

    /** Its name past the first segment: an inbox message's path in its app's tree. */
    public String path() {
        return type.substring(type.indexOf('.') + 1);
    }

    /** Whether it carries data: false for a {@code Msg<Void>}. */
    public boolean carries() {
        return codec != null;
    }

    /** Whether its codec reads the whole table, as a result or a system message does, rather than its data. */
    boolean whole() {
        return codec instanceof WholeCodec<?>;
    }

    // endregion

    // region On the wire

    /**
     * What a message of this kind carries, read from its table: the whole table for a result or a system message,
     * else its {@code value}, as a widget sends it, or its {@code data}.
     *
     * @throws Value.Mismatch when it doesn't carry a {@code T}
     */
    public T decode(Value message) {
        if (codec == null) return null;
        if (whole()) return codec.decode(message);
        Value value = message.get("value");
        return codec.decode(value.isNil() ? message.get("data") : value);
    }

    /** The message itself, carrying nothing: {@code {type = "notes.add"}}, as a widget or an effect names it. */
    public Value message() {
        return Value.table("type", type);
    }

    /**
     * The message carrying {@code data}, in its {@code data}: as a widget binds it, a timer fires it, an app sends it.
     *
     * @throws IllegalArgumentException for a message that carries nothing, or one whose fields are the protocol's
     */
    public Value message(T data) {
        if (codec == null) throw new IllegalArgumentException(type + " carries nothing");
        if (whole()) throw new IllegalArgumentException(type + " is filled in by what sends it");
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("type", type);
        t.put("data", codec.encode(data));
        return Value.of(t);
    }

    /**
     * The message as its key-bound form: {@code {type, key}}, as a value widget sends it with its choice added.
     *
     * @throws IllegalArgumentException for a message that isn't a {@code Msg<Keyed<V>>}
     */
    Value keyed(String key) {
        if (!whole()) throw new IllegalArgumentException(type + " isn't keyed: declare it with Keyed.of");
        if (key == null || key.isEmpty()) throw new IllegalArgumentException(type + ": a key is 1 or more characters");
        return Value.table("type", type, "key", key);
    }

    /**
     * Checks it's one of the app's own messages, as what sends it ({@code what}: a widget's field, an effect's result,
     * a timer) needs.
     *
     * @throws IllegalArgumentException when it's an inbox message
     */
    public void requireOwn(String what) {
        if (tree != Tree.ON) throw new IllegalArgumentException(
            what + " sends one of the app's own messages: " + type + " is an inbox." + tree.word() + " message");
    }

    // endregion

    @Override
    public String toString() {
        return (tree == Tree.ON ? "on." : "inbox." + tree.word() + ".") + (tree == Tree.ON ? type : path());
    }
}
