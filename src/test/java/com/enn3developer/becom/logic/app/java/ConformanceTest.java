package com.enn3developer.becom.logic.app.java;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.enn3developer.becom.logic.app.AppTree;
import com.enn3developer.becom.logic.app.Values;

/**
 * The conformance suite (docs/app-api.md §14.2, step 4), the Java half: the same scenario, run against a Lua app on
 * BeCom OS and the same app in Java, must produce identical trees, messages, acks and logs. This runs the Java twin
 * and keeps src/test/lua/conformance/rounds.lua what it was handed and did; BeCom OS's conformance_test.lua runs the
 * Lua twin on the same inboxes and must do the same. CI runs each half where its runtime is.
 */
class ConformanceTest {

    private static final String ID = ParityApp.ID;
    private static final Path ROUNDS = Path.of("src/test/lua/conformance/rounds.lua");

    @Test
    void the_rounds_becom_os_is_held_to_are_what_the_java_twin_does() throws IOException {
        Twin twin = new Twin();

        twin.round(twin.java.on("app.open"));
        twin.round(twin.java.on(ID + ".add"), twin.java.on(ID + ".add"));
        twin.round(twin.java.on(ID + ".ask"));
        twin.round(twin.java.on(ID + ".reset", "ok", true, "yes", false));
        twin.round(twin.java.on(ID + ".reset", "ok", true, "yes", true));
        twin.round(twin.java.on(ID + ".rename", "value", "Ann"));
        twin.round(twin.java.remote(ID + ".name", "Bo", 7), twin.java.remote(ID + ".nope", "Cy", 8));
        twin.round(twin.java.on(ID + ".boom"));
        twin.round(twin.java.on("app.open"));
        twin.round(twin.java.on(ID + ".stock"));
        Map<Object, Object> iron = entry("minecraft:iron_ingot", "Iron Ingot", 12);
        twin.round(
            twin.java.on(
                ID + ".stocked",
                "ok",
                true,
                "items",
                Values.sequence(List.of(iron)),
                "page",
                0L,
                "pages",
                1L,
                "total",
                1L),
            twin.java.on(ID + ".found", "ok", true, "entry", iron),
            twin.java.on(
                ID + ".status",
                "ok",
                true,
                "network",
                "Base",
                "power",
                Map.of("stored", 1000.5, "max", 2000.0, "usage", 3.25),
                "storage",
                Map.of("items", cells(), "fluids", cells()),
                "cpus",
                Values.sequence(List.of(Map.of("name", "Big", "busy", true, "bytes", 65536L, "co_processors", 4L)))),
            twin.java.on(
                ID + ".planned",
                "ok",
                true,
                "plan",
                Map.of(
                    "id",
                    "p1",
                    "target",
                    entry("minecraft:stick", "Stick", 0),
                    "amount",
                    4L,
                    "bytes",
                    1024L,
                    "missing",
                    Values.sequence(List.of(Map.of("entry", iron, "amount", 2L))),
                    "uses",
                    Values.sequence(List.of()))),
            twin.java.on(ID + ".crafting", "ok", false, "reason", "no_cpu"),
            twin.java.on(
                ID + ".jobs",
                "ok",
                true,
                "jobs",
                Values.sequence(List.of(Map.of("job", "j1", "target", iron, "amount", 4L, "progress", 0.5)))),
            twin.java.on(ID + ".low", "entry", iron));
        twin.round(twin.java.on(ID + ".watches"));

        assertEquals(
            kept(),
            fresh(twin.lua()),
            "the Java twin's rounds changed: if build/conformance/rounds.lua is right, copy it over " + ROUNDS
                + ", and BeCom OS's conformance_test.lua holds Lua to it");
    }

    /** An item's entry in an ME network, with no NBT. */
    private static Map<Object, Object> entry(String id, String name, long amount) {
        Map<Object, Object> e = new LinkedHashMap<>();
        e.put("key", id + ":0");
        e.put("kind", "item");
        e.put("id", id);
        e.put("meta", 0L);
        e.put("name", name);
        e.put("amount", amount);
        e.put("craftable", false);
        return e;
    }

    private static Map<Object, Object> cells() {
        return Map.of("bytes_used", 100L, "bytes_total", 1000L, "types_used", 3L, "types_total", 63L);
    }

    /** The Java twin through the rounds, each one's inbox kept with what the app did. */
    private static final class Twin {

        final RoundRig java = new RoundRig(new ParityApp());
        private final List<Object> rounds = new ArrayList<>();

        Twin() {
            java.foreground = ID;
        }

        void round(Map<?, ?>... messages) {
            Map<Object, Object> round = new LinkedHashMap<>();
            round.put("snapshot", java.snapshot());
            round.put("messages", Values.sequence(List.of(messages)));
            round.put(
                "did",
                did(
                    java.round(messages)
                        .outbox()));
            rounds.add(round);
        }

        /** The rounds as rounds.lua has them: the OS's schema as the host's ready() hands it over, then each round. */
        String lua() {
            Map<Object, Object> all = new LinkedHashMap<>();
            all.put("widgets", AppTree.schema());
            all.put("system", AppTree.system());
            all.put("rounds", Values.sequence(rounds));
            StringBuilder out = new StringBuilder(
                "-- What ConformanceTest's Java twin was handed and did, round by round (docs/app-api.md §14.2, step 4)."
                    + "\n-- ConformanceTest writes it: don't edit it by hand.\nreturn ");
            literal(out, Values.decode(Values.encode(all)), "");
            return out.append('\n')
                .toString();
        }
    }

    // What an app did, of an outbox: its surfaces, effects, log lines, ack verdicts, crashes and consumed keys. What a
    // runtime tells the host of its own bookkeeping (started, loaded, evicted) differs by design, and isn't compared.
    private static final List<String> THE_APPS = List
        .of("views", "huds", "effects", "logs", "verdicts", "crashes", "consumed");

    /** What the app did, of an outbox, with each crash's trace left out: that's each language's own. */
    private static Map<Object, Object> did(Map<?, ?> outbox) {
        Map<?, ?> plain = (Map<?, ?>) Values.decode(Values.encode(outbox));
        Map<Object, Object> did = new LinkedHashMap<>();
        for (String part : THE_APPS) if (plain.get(part) != null) did.put(part, plain.get(part));
        for (Object crash : Values.list(did.get("crashes"))) ((Map<?, ?>) crash).remove("trace");
        return did;
    }

    private static String kept() throws IOException {
        return Files.exists(ROUNDS) ? Files.readString(ROUNDS, StandardCharsets.UTF_8) : "";
    }

    /** {@code lua}, also written where the assertion's message says, to look at before it's copied over. */
    private static String fresh(String lua) throws IOException {
        Path out = Path.of("build/conformance/rounds.lua");
        Files.createDirectories(out.getParent());
        Files.writeString(out, lua, StandardCharsets.UTF_8);
        return lua;
    }

    // region Lua literals

    private static final Set<String> RESERVED = Set.of(
        "and",
        "break",
        "do",
        "else",
        "elseif",
        "end",
        "false",
        "for",
        "function",
        "goto",
        "if",
        "in",
        "local",
        "nil",
        "not",
        "or",
        "repeat",
        "return",
        "then",
        "true",
        "until",
        "while");

    // A table's keys in the serializer's order: booleans, then numbers, then strings by their bytes.
    private static final Comparator<Object> KEYS = Comparator.comparingInt(ConformanceTest::rank)
        .thenComparing(ConformanceTest::sameRank);

    /** {@code v}, plain data, as a Lua literal: a table's fields a line each, indented under {@code indent}. */
    private static void literal(StringBuilder out, Object v, String indent) {
        switch (v) {
            case Boolean b -> out.append(b);
            case Long l -> out.append(l);
            case Double d -> out.append(d);
            case String s -> quoted(out, s);
            case Map<?, ?>table when table.isEmpty() -> out.append("{}");
            case Map<?, ?>table -> {
                List<Object> keys = new ArrayList<>(table.keySet());
                keys.sort(KEYS);
                out.append("{\n");
                for (Object key : keys) {
                    out.append(indent)
                        .append("  ");
                    if (key instanceof String name && name.matches("[A-Za-z_][A-Za-z0-9_]*")
                        && !RESERVED.contains(name)) out.append(name);
                    else {
                        out.append('[');
                        literal(out, key, indent);
                        out.append(']');
                    }
                    out.append(" = ");
                    literal(out, table.get(key), indent + "  ");
                    out.append(",\n");
                }
                out.append(indent)
                    .append('}');
            }
            default -> throw new IllegalArgumentException("not plain data: " + v);
        }
    }

    /** A Lua string of {@code s}'s UTF-8 bytes: printable ASCII as it is, any other byte as \ddd. */
    private static void quoted(StringBuilder out, String s) {
        out.append('"');
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 0xff;
            if (c >= 32 && c < 127 && c != '"' && c != '\\') out.append((char) c);
            else out.append(String.format("\\%03d", c));
        }
        out.append('"');
    }

    private static int rank(Object key) {
        return key instanceof Boolean ? 0 : key instanceof Long ? 1 : 2;
    }

    private static int sameRank(Object a, Object b) {
        return switch (a) {
            case Boolean x -> Boolean.compare(x, (Boolean) b);
            case Long x -> Long.compare(x, (Long) b);
            default -> Arrays.compareUnsigned(
                ((String) a).getBytes(StandardCharsets.UTF_8),
                ((String) b).getBytes(StandardCharsets.UTF_8));
        };
    }

    // endregion
}
