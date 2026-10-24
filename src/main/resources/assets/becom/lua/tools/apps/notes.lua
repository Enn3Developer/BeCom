-- Notes, an example BeCom app (docs/app-api.md §13.1). Install it with: becom install /mnt/xxx/apps/notes.lua <number>
-- Then, from any computer with a BeCom Card: becom send <number> notes.set Hello
local app = becom.app {
  api = 1, id = "notes", name = "Notes", version = "2.0",
  about = "A note kept on the phone, and a counter.",
  accent = 0x2a6aaa,
  uses = { "storage", "notify", "net" },
  icon = {
    "........",
    "..aaaa..",
    ".a....a.",
    ".a.ff.a.",
    ".a....a.",
    ".a.ff.a.",
    "..aaaa..",
    "........",
  },
}
local on, inbox = app.on, app.inbox

local function save(state)
  storage.write("state", state)
end

function on.app.start(state)
  local saved = storage.read("state") or {}
  local s = state.write()
  s.note, s.count = saved.note or "", saved.count or 0
end

function on.notes.edit(state, msg) state.write().note = msg.value; save(state) end
function on.notes.add(state)
  local s = state.write()
  s.count = s.count + 1
  save(state)
end
function on.notes.clear(state, msg)
  if not msg.yes then return end             -- "no": no write(), no view
  local s = state.write()
  s.note, s.count = "", 0
  save(state)
end
function on.notes.ask_clear()                -- no write(): no view runs
  phone.confirm("Clear?", "The note and the counter go.", "notes.clear")
end

-- Anyone may send "notes.set" to this phone over the network; the sender is told it arrived.
function inbox.remote.set(state, msg)
  state.write().note = tostring(msg.data)
  save(state)
  log.info("note set by", msg.from.number)
  phone.notify("note", "Note from " .. msg.from.number, state.note)
end

function app.view(state)
  return ui.page {
    title = "Notes",
    ui.input { value = state.note, hint = "Write a note", on = "notes.edit" },
    ui.value { text = "Counter", value = state.count },
    ui.row {
      ui.button { text = "Add one", on = "notes.add", style = "go" },
      ui.button { text = "Clear", on = "notes.ask_clear", style = "danger" },
    },
  }
end

return app
