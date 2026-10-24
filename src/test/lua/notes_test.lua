-- The Notes example (tools/apps/notes.lua, docs/app-api.md §13.1) runs on BeCom OS as the spec shows it.
local check = require("check")
local blame = check.load("lib/blame.lua")
local serial = check.load("lib/serial.lua")
local state = check.load("lib/state.lua", nil, blame)
local handlers = check.load("lib/handlers.lua", nil, blame)
local ui = check.load("lib/ui.lua", nil, blame)
local storage = check.load("lib/storage.lua", nil, blame, serial)
local api = check.load("lib/api.lua", nil, blame, serial, handlers)
local apps = check.load("lib/apps.lua", nil, blame, state)
local kernel = check.load("lib/kernel.lua", nil, serial, state, handlers, ui, api, apps)
local eq = check.eq

local file = assert(io.open(check.os .. "../tools/apps/notes.lua", "rb"))
local NOTES = file:read("a")
file:close()

-- The widgets Notes uses, as AppTree has them.
local STYLES = { "plain", "go", "warn", "danger", "on", "flat", "key" }
local WIDGETS = {
  page = { fields = { key = "key", title = "text", bar = "bool", foot = "widgets" }, required = {}, children = true },
  row = { fields = { key = "key", gap = "count" }, required = {}, children = true },
  value = { fields = { key = "key", text = "text", value = "text" }, required = { "text" }, children = false },
  input = { fields = { key = "key", enabled = "bool", value = "text", hint = "text", on = "message" },
    required = { "on" }, children = false },
  button = { fields = { key = "key", enabled = "bool", text = "text", on = "message", style = STYLES },
    required = { "on" }, children = false },
}

local function phone()
  local fs = require("fakes").disk()
  local os = kernel.new({
    widgets = WIDGETS,
    system = { app = { "start", "open", "close" } },
    source = function() return { ["main.lua"] = NOTES } end,
    store = storage.new(fs),
    memory = function() return 1000, 1000 end,
    uptime = function() return 0 end,
  })
  return os, fs
end

local SNAPSHOT = { number = 1234, time = 0, signal = { level = 4, name = "max" }, rooted = false, foreground = "notes",
  limits = { message = 4096, text = 256 }, storage = { capacity = 4096, apps = 0 },
  apps = { notes = { seq = 1, uses = { storage = true, notify = true, net = true }, notices = {} } } }

local function round(os, ...)
  os.round({ snapshot = SNAPSHOT, messages = { ... } })
  return serial.decode(serial.encode(os.take(), state.unwrap))
end

local function on(type_, fields)
  local msg = fields or {}
  msg.type = type_
  return { app = "notes", tree = "on", msg = msg }
end

local tests = {}

function tests.its_page_shows_the_note_the_counter_and_two_buttons()
  local os = phone()
  eq({
    type = "page", title = "Notes",
    { type = "input", value = "", hint = "Write a note", on = "notes.edit" },
    { type = "value", text = "Counter", value = 0 },
    { type = "row",
      { type = "button", text = "Add one", on = "notes.add", style = "go" },
      { type = "button", text = "Clear", on = "notes.ask_clear", style = "danger" } },
  }, round(os, on("app.open")).views.notes)
end

function tests.add_one_counts_and_saves()
  local os, fs = phone()
  round(os, on("app.open"))
  local out = round(os, on("notes.add"))
  eq({ 1, "{s5:counti1;s4:notes0:}" }, { out.views.notes[2].value, fs.files["/data/notes/state"] })
end

function tests.clear_asks_first_and_draws_nothing()
  local os = phone()
  round(os, on("app.open"))
  local out = round(os, on("notes.ask_clear"))
  eq({ { { app = "notes", effect = "phone.confirm", title = "Clear?", text = "The note and the counter go.",
    result = { type = "notes.clear" } } }, nil }, { out.effects, out.views.notes })
end

function tests.a_note_from_the_network_is_shown_saved_and_notified()
  local os = phone()
  round(os, on("app.open"))
  local out = round(os, { app = "notes", tree = "remote", ack = 3,
    msg = { type = "notes.set", from = { number = 77, kind = "computer" }, data = "Hello" } })
  eq({ "Hello", { { ack = 3, verdict = "ok" } }, "note set by 77",
    { app = "notes", effect = "phone.notify", key = "note", title = "Note from 77", text = "Hello" } },
    { out.views.notes[1].value, out.verdicts, out.logs[1].text, out.effects[1] })
end

function tests.it_starts_from_what_it_saved()
  local os, fs = phone()
  fs.dirs["/data/notes"] = true
  fs.files["/data/notes/state"] = serial.encode({ note = "kept", count = 4 })
  eq("kept", round(os, on("app.open")).views.notes[1].value)
end

return tests
