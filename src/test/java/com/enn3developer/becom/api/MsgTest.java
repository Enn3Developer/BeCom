package com.enn3developer.becom.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.enn3developer.becom.logic.app.AppTree;

/** Declared messages (docs/app-api.md §4.5), the system's (§4.2), and where their data sits on the wire. */
class MsgTest {

    static final Msg<String> EDIT = Msg.on("notes", "edit", Codec.STRING);
    static final Msg<String> SET = Msg.remote("notes", "set", Codec.STRING);
    static final Msg<Long> PICK = Msg.on("list", "pick", Codec.LONG);

    @Test
    void an_apps_own_message_is_named_namespace_dot_name() {
        assertEquals(
            "notes.add",
            Msg.on("notes", "add")
                .type());
    }

    @Test
    void an_inbox_message_lands_at_its_path_in_the_apps_tree() {
        assertEquals(List.of(Msg.Tree.REMOTE, "notes", "set"), List.of(SET.tree(), SET.namespace(), SET.path()));
    }

    @Test
    void a_message_in_a_system_namespace_is_refused() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Msg.on("app", "start"));
        assertEquals("'app.start' is in the system's app namespace", e.getMessage());
    }

    @Test
    void an_inbox_message_for_what_isnt_an_app_id_is_refused() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Msg.phone("Notes", "set"));
        assertEquals("id 'Notes' is 1 to 32 of a-z, 0-9 and _", e.getMessage());
    }

    @Test
    void a_name_of_65_characters_is_refused() {
        String name = "x".repeat(59);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Msg.on("notes", name));
        assertEquals("'notes." + name + "' isn't a message name: dotted words, like notes.add", e.getMessage());
    }

    @Test
    void a_name_of_64_characters_is_a_message() {
        String name = "x".repeat(58);

        assertEquals(
            64,
            Msg.on("notes", name)
                .type()
                .length());
    }

    @Test
    void a_widgets_choice_is_read_from_value() {
        assertEquals("hi", EDIT.decode(Value.table("type", "notes.edit", "value", "hi")));
    }

    @Test
    void sent_data_is_read_from_data() {
        assertEquals("hi", SET.decode(Value.table("type", "notes.set", "data", "hi")));
    }

    @Test
    void data_that_doesnt_fit_doesnt_decode() {
        Value.Mismatch e = assertThrows(
            Value.Mismatch.class,
            () -> SET.decode(Value.table("type", "notes.set", "data", 5)));
        assertEquals("a string, not an integer", e.getMessage());
    }

    @Test
    void bound_data_travels_in_data() {
        assertEquals(
            Lua.t("type", "list.pick", "data", 3L),
            PICK.message(3L)
                .plain());
    }

    @Test
    void a_message_that_carries_nothing_takes_no_data() {
        Msg<Void> add = Msg.on("notes", "add");

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> add.message(null));
        assertEquals("notes.add carries nothing", e.getMessage());
    }

    @Test
    void a_confirm_result_reads_yes_from_the_message() {
        Msg<Sys.Confirmed> clear = Msg.on("notes", "clear", Sys.CONFIRMED);

        assertEquals(
            new Sys.Confirmed(true, null, true),
            clear.decode(Value.table("type", "notes.clear", "ok", true, "yes", true)));
    }

    @Test
    void a_failed_result_carries_its_reason() {
        Msg<Sys.Confirmed> clear = Msg.on("notes", "clear", Sys.CONFIRMED);

        assertEquals(
            new Sys.Confirmed(false, Reason.NOT_FOREGROUND, false),
            clear.decode(Value.table("type", "notes.clear", "ok", false, "reason", "not_foreground")));
    }

    @Test
    void a_result_is_filled_in_by_the_effect_not_the_app() {
        Msg<Sys.Confirmed> clear = Msg.on("notes", "clear", Sys.CONFIRMED);

        assertThrows(IllegalArgumentException.class, () -> clear.message(new Sys.Confirmed(true, null, true)));
    }

    @Test
    void a_speed_result_reads_its_rate_and_level() {
        Msg<Sys.Speed> speed = Msg.on("net", "speed_of", Sys.SPEED);

        assertEquals(
            new Sys.Speed(true, null, 12, 3),
            speed.decode(Value.table("type", "net.speed_of", "ok", true, "kbps", 12, "level", 3)));
    }

    @Test
    void app_start_reads_its_reason() {
        assertEquals(
            new Sys.AppStart("install"),
            Sys.APP_START.decode(Value.table("type", "app.start", "reason", "install")));
    }

    @Test
    void app_key_reads_char_code_and_shift() {
        assertEquals(
            new Sys.AppKey("a", 30, true),
            Sys.APP_KEY.decode(Value.table("type", "app.key", "char", "a", "code", 30, "shift", true)));
    }

    @Test
    void a_keyed_choice_reads_its_key_and_value() {
        Msg<Keyed<Boolean>> toggle = Msg.on("settings_x", "switch", Keyed.of(Codec.BOOL));

        assertEquals(
            new Keyed<>("net", true),
            toggle.decode(Value.table("type", "settings_x.switch", "key", "net", "value", true)));
    }

    @Test
    void sys_declares_every_system_message_and_no_other() throws IllegalAccessException {
        Set<String> declared = new TreeSet<>();
        for (Field f : Sys.class.getFields()) {
            if (Modifier.isStatic(f.getModifiers()) && f.get(null) instanceof Msg<?>msg) declared.add(msg.type());
        }
        Set<String> system = new TreeSet<>();
        AppTree.SYSTEM.forEach((namespace, names) -> names.forEach(name -> system.add(namespace + "." + name)));

        assertEquals(system, declared);
    }
}
