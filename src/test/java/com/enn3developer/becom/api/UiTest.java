package com.enn3developer.becom.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.enn3developer.becom.logic.app.AppTree;

/** The widget builders (docs/app-api.md §8, §4.5): the trees a Lua app's ui constructors make, checked by AppTree. */
class UiTest {

    private static final Set<Use> NO_USES = EnumSet.noneOf(Use.class);
    private static final Msg<String> EDIT = Msg.on("notes", "edit", Codec.STRING);
    private static final Msg<Void> ADD = Msg.on("notes", "add");
    private static final Msg<Void> ASK_CLEAR = Msg.on("notes", "ask_clear");

    @Test
    void the_notes_page_is_the_tree_the_lua_notes_app_draws() {
        // §13.2's view, against the tree src/test/lua/notes_test.lua sees §13.1's draw.
        Page page = Ui.page(
            "Notes",
            Ui.input()
                .value("")
                .hint("Write a note")
                .on(EDIT),
            Ui.value("Counter", 0L),
            Ui.row(
                Ui.button("Add one")
                    .on(ADD)
                    .style(Style.GO),
                Ui.button("Clear")
                    .on(ASK_CLEAR)
                    .style(Style.DANGER)));

        assertEquals(
            Lua.t(
                "type",
                "page",
                "title",
                "Notes",
                Lua.t("type", "input", "value", "", "hint", "Write a note", "on", "notes.edit"),
                Lua.t("type", "value", "text", "Counter", "value", 0L),
                Lua.t(
                    "type",
                    "row",
                    Lua.t("type", "button", "text", "Add one", "on", "notes.add", "style", "go"),
                    Lua.t("type", "button", "text", "Clear", "on", "notes.ask_clear", "style", "danger"))),
            page.toValue()
                .plain());
    }

    @Test
    void a_fraction_past_one_is_refused_where_its_set() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Ui.progress(1.5));
        assertEquals("ui.progress.value is 1.5, not 0 to 1", e.getMessage());
    }

    @Test
    void a_widget_that_sends_an_inbox_message_is_refused() {
        Msg<Void> set = Msg.remote("notes", "set");

        IllegalArgumentException e = assertThrows(
            IllegalArgumentException.class,
            () -> Ui.button("Go")
                .on(set));
        assertEquals(
            "ui.button.on sends one of the app's own messages: notes.set is an inbox.remote message",
            e.getMessage());
    }

    @Test
    void bound_data_goes_in_the_messages_data() {
        Msg<Long> pick = Msg.on("list", "pick", Codec.LONG);

        assertEquals(
            Lua.t("type", "list.pick", "data", 3L),
            Ui.button("Third")
                .on(pick, 3L)
                .toValue()
                .get("on")
                .plain());
    }

    @Test
    void a_keyed_toggle_sends_its_key() {
        Msg<Keyed<Boolean>> toggle = Msg.on("settings_x", "switch", Keyed.of(Codec.BOOL));

        assertEquals(
            Lua.t("type", "settings_x.switch", "key", "net"),
            Ui.toggle("Network")
                .on(toggle, "net")
                .toValue()
                .get("on")
                .plain());
    }

    @Test
    void an_untitled_page_is_titled_with_the_apps_name() {
        Object view = Ui.page(Ui.text("hi"))
            .toValue()
            .plain();

        assertEquals(
            "Notes",
            AppTree.page(view, "Notes", NO_USES)
                .text("title"));
    }

    @Test
    void the_foot_holds_its_widgets() {
        Object view = Ui.page("Notes")
            .foot(
                Ui.button("Uninstall")
                    .on(ADD))
            .toValue()
            .plain();

        AppTree.Node page = AppTree.page(view, "Notes", NO_USES);
        assertEquals(1, ((List<?>) page.get("foot")).size());
    }

    @Test
    void every_widget_makes_a_tree_the_phone_draws() {
        Msg<Boolean> on = Msg.on("x", "on", Codec.BOOL);
        Msg<Double> volume = Msg.on("x", "volume", Codec.DOUBLE);
        Msg<String> tab = Msg.on("x", "tab", Codec.STRING);
        Msg<Long> page = Msg.on("x", "page", Codec.LONG);
        Msg<Long> number = Msg.on("x", "number", Codec.LONG);
        List<Ui.Widget<?>> all = new ArrayList<>(
            List.of(
                Ui.row(Ui.text("a"))
                    .gap(2),
                Ui.column(Ui.text("b")),
                Ui.grid(Ui.text("c"))
                    .columns(2),
                Ui.section("Section", Ui.text("d")),
                Ui.list(
                    Ui.entry("Alice")
                        .key("alice")
                        .on(ADD))
                    .rows(3)
                    .paged(true),
                Ui.divider(),
                Ui.space()
                    .size(4),
                Ui.heading("Heading"),
                Ui.text("Text")
                    .tone(Tone.DIM)
                    .small(true)
                    .align(Ui.Align.CENTER),
                Ui.big("85%")
                    .sub("of 744k EU"),
                Ui.value("Counter", 3L),
                Ui.badge("new")
                    .glyph(Glyph.MISSED),
                Ui.progress(0.5)
                    .text("half"),
                Ui.share("Calls", 0.25)
                    .label("25%"),
                Ui.meter(0.75),
                Ui.bars(3)
                    .big(true),
                Ui.chart(1, 2, 3)
                    .kind(Ui.ChartKind.BAR),
                Ui.item("minecraft:iron_ingot")
                    .value(64),
                Ui.face("Notch"),
                Ui.image("ab", "cd")
                    .scale(2),
                Ui.appicon("notes")
                    .size(Ui.IconSize.LARGE),
                Ui.time(1000)
                    .style(Ui.TimeStyle.AGO),
                Ui.duration(155),
                Ui.display("123")
                    .cursor(true),
                Ui.button("Go")
                    .on(ADD)
                    .glyph(Glyph.PHONE)
                    .progress(0.1),
                Ui.link("More")
                    .on(ADD),
                Ui.entry("Bob")
                    .chip("TEL")
                    .inline("1234")
                    .sub("missed")
                    .subTone(Tone.BAD)
                    .badge("ringing", Tone.GOOD)
                    .action(Glyph.PHONE, ADD)
                    .menu(
                        Ui.menuItem("Block", ADD)
                            .tone(Tone.BAD))
                    .chevron(true)
                    .count(2),
                Ui.toggle("Network")
                    .value(true)
                    .on(on),
                Ui.control(Glyph.CAMERA)
                    .text("Camera")
                    .large(true)
                    .keys("Shift", "N")
                    .on(ADD),
                Ui.input()
                    .on(EDIT),
                Ui.search()
                    .hint("Search")
                    .on(EDIT),
                Ui.numberInput()
                    .value(5)
                    .on(number),
                Ui.slider(0, 10)
                    .step(0.5)
                    .on(volume),
                Ui.stepper(0, 10)
                    .value(3)
                    .on(volume),
                Ui.choice(Ui.option("a", "A"), Ui.option("b", "B"))
                    .value("a")
                    .columns(2)
                    .on(tab),
                Ui.tabs(Ui.option("a", "A"))
                    .on(tab),
                Ui.pager(3)
                    .page(1)
                    .on(page)));
        Object view = Ui.page("All", all.toArray(new Ui.Widget<?>[0]))
            .toValue()
            .plain();

        List<String> drawn = AppTree.page(view, "X", NO_USES)
            .children()
            .stream()
            .map(AppTree.Node::type)
            .toList();
        assertEquals(
            List.of(
                "row",
                "column",
                "grid",
                "section",
                "list",
                "divider",
                "space",
                "heading",
                "text",
                "big",
                "value",
                "badge",
                "progress",
                "share",
                "meter",
                "bars",
                "chart",
                "item",
                "face",
                "image",
                "appicon",
                "time",
                "duration",
                "display",
                "button",
                "link",
                "entry",
                "toggle",
                "control",
                "input",
                "input",
                "input",
                "slider",
                "stepper",
                "choice",
                "tabs",
                "pager"),
            drawn);
    }

    @Test
    void a_hud_of_no_panels_is_nil() {
        assertEquals(Value.NIL, Hud.NONE.toValue());
    }

    @Test
    void a_hud_panel_is_drawn_at_its_anchor() {
        Hud hud = Hud.of(
            Ui.hud(Ui.text("Ringing"), Ui.keycap(Ui.Bind.PHONE))
                .anchor(Ui.Anchor.CORNER)
                .border(Tone.GOOD));

        List<AppTree.Node> panels = AppTree.hud(
            hud.toValue()
                .plain(),
            NO_USES);
        assertEquals(
            List.of("corner", "good"),
            List.of(
                panels.get(0)
                    .text("anchor"),
                panels.get(0)
                    .text("border")));
    }

    @Test
    void the_enums_name_the_choices_apptree_takes() {
        Map<?, ?> schema = AppTree.schema();
        List<Object[]> pairs = List.of(
            new Object[] { "text", "tone", Tone.class },
            new Object[] { "button", "style", Style.class },
            new Object[] { "button", "glyph", Glyph.class },
            new Object[] { "text", "align", Ui.Align.class },
            new Object[] { "chart", "kind", Ui.ChartKind.class },
            new Object[] { "appicon", "size", Ui.IconSize.class },
            new Object[] { "time", "style", Ui.TimeStyle.class },
            new Object[] { "hud", "anchor", Ui.Anchor.class },
            new Object[] { "hud", "when", Ui.When.class },
            new Object[] { "keycap", "bind", Ui.Bind.class });

        List<String> wrong = new ArrayList<>();
        for (Object[] pair : pairs) {
            Map<?, ?> fields = (Map<?, ?>) ((Map<?, ?>) schema.get(pair[0])).get("fields");
            List<Object> choices = new ArrayList<>(((Map<?, ?>) fields.get(pair[1])).values());
            List<Object> words = new ArrayList<>();
            for (Object e : ((Class<?>) pair[2]).getEnumConstants()) words.add(
                ((Enum<?>) e).name()
                    .toLowerCase(Locale.ROOT));
            if (!choices.equals(words)) wrong.add(pair[0] + "." + pair[1] + ": " + choices + " vs " + words);
        }
        assertEquals(List.of(), wrong);
    }
}
