-- The widget constructors (lib/ui.lua, docs/app-api.md §8), made from a schema shaped as the host's AppTree.schema().
local check = require("check")
local blame = check.load("lib/blame.lua")
local handlers = check.load("lib/handlers.lua", nil, blame)
local ui = check.load("lib/ui.lua", nil, blame)
local eq, raises = check.eq, check.raises

local SYSTEM = handlers.system({ app = { "open" } })
local TONES = { "plain", "dim", "good" }
local SCHEMA = {
  page = { fields = { key = "key", title = "text", tone = TONES, foot = "widgets" }, required = {}, children = true },
  row = { fields = { key = "key", gap = "count" }, required = {}, children = true },
  text = { fields = { key = "key", text = "text", tone = TONES }, required = { "text" }, children = false },
  divider = { fields = { key = "key" }, required = {}, children = false },
  button = { fields = { key = "key", enabled = "bool", text = "text", on = "message" }, required = { "on" },
    children = false },
  entry = { fields = { key = "key", text = "text", on = "message", action = "action", menu = "menu" },
    required = { "text" }, children = false },
}

local w = ui.new(SCHEMA, function(name) return handlers.bad(name, SYSTEM) end)

local function handles(set)
  return function(name) return set[name] == true end
end

local tests = {}

function tests.a_widget_is_a_table_with_its_type_and_fields()
  eq({ type = "text", text = "hi", tone = "dim" }, w.text { text = "hi", tone = "dim" })
end

function tests.a_single_string_is_the_text()
  eq({ type = "text", text = "hi" }, w.text "hi")
end

function tests.a_number_is_text_too()
  eq({ type = "text", text = 5 }, w.text(5))
end

function tests.children_follow_the_fields()
  local a, b = w.text "a", w.divider()
  eq({ type = "row", gap = 2, a, b }, w.row { gap = 2, a, b })
end

function tests.a_string_for_a_widget_with_no_text_throws()
  raises("ui.divider takes a table", w.divider, "x")
end

function tests.a_field_the_widget_doesnt_have_throws()
  raises("ui.text has no field 'txt'", w.text, { text = "a", txt = "b" })
end

function tests.a_field_of_the_wrong_kind_throws()
  raises("ui.button.text is a boolean, not text", w.button, { text = true, on = "notes.add" })
end

function tests.a_choice_that_isnt_one_throws()
  raises("ui.text.tone is 'loud', not one of plain, dim, good", w.text, { text = "a", tone = "loud" })
end

function tests.a_required_field_left_out_throws()
  raises("ui.button needs 'on'", w.button, { text = "Add" })
end

function tests.widgets_in_one_that_holds_none_throw()
  raises("ui.text holds no widgets", w.text, { text = "a", w.divider() })
end

function tests.a_child_that_isnt_a_widget_throws()
  raises("widget 2 of ui.row is text, not a widget", w.row, { w.divider(), "x" })
end

function tests.a_message_name_that_isnt_one_throws()
  raises("ui.button.on: 'add' isn't a message name: dotted words, like notes.add", w.button, { on = "add" })
end

function tests.a_message_in_a_system_namespace_throws()
  raises("ui.button.on: 'app.open' is in the system's app namespace", w.button, { on = "app.open" })
end

function tests.a_message_may_be_a_table_with_its_type()
  eq({ type = "button", on = { type = "list.pick", n = 3 } }, w.button { on = { type = "list.pick", n = 3 } })
end

function tests.the_error_names_the_apps_line()
  local chunk = assert(load("\nlocal t = ui.text { txt = 1 }", "=notes/main.lua", "t", { ui = w }))
  local _, why = pcall(chunk)
  eq("notes/main.lua:2: ui.text has no field 'txt'", why)
end

function tests.unhandled_is_nil_when_every_message_has_a_handler()
  local page = w.page { w.row { w.button { on = "notes.add" } } }
  eq(nil, ui.unhandled(page, handles({ ["notes.add"] = true })))
end

function tests.unhandled_finds_a_nested_widgets_message()
  local page = w.page { w.row { w.button { on = "notes.add" }, w.button { on = { type = "notes.ad" } } } }
  eq("notes.ad", ui.unhandled(page, handles({ ["notes.add"] = true })))
end

function tests.unhandled_finds_an_entrys_action()
  local page = w.page { w.entry { text = "Ann", action = { glyph = "phone", on = "list.call" } } }
  eq("list.call", ui.unhandled(page, handles({})))
end

function tests.unhandled_finds_a_menu_items_message()
  local page = w.page { w.entry { text = "Ann", menu = { { text = "Delete", on = "list.rm" } } } }
  eq("list.rm", ui.unhandled(page, handles({})))
end

function tests.unhandled_finds_the_foots_message()
  local page = w.page { foot = { w.button { on = "notes.rm" } } }
  eq("notes.rm", ui.unhandled(page, handles({})))
end

return tests
