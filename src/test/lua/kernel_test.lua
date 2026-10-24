-- BeCom OS's rounds (lib/kernel.lua; docs/app-api.md §10.1 the round, §1.4 cold starts, §1.5 memory, §4 handlers and
-- redrawing, §5.1 verdicts, §6 effects, §6.4 timers, §8.6 the HUD). Each test runs whole rounds as the host would:
-- an inbox in, and the outbox read back as the host reads it, encoded and decoded.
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
local disk = require("fakes").disk
local eq = check.eq

local WIDGETS = {
  text = { fields = { key = "key", text = "text" }, required = { "text" }, children = false },
  button = { fields = { key = "key", text = "text", on = "message" }, required = { "on" }, children = false },
  hud = { fields = { key = "key", anchor = { "corner" } }, required = {}, children = true },
}
local SYSTEM = { app = { "start", "open", "close", "back", "key", "failed", "allowed" }, phone = { "signal" } }

local function head(id)
  return 'local app = becom.app { api = 1, id = "' .. id .. '", name = "N" }\nlocal on, inbox = app.on, app.inbox\n'
end

-- notes keeps why it started, a count and a note, and shows all three. Its line numbers matter to some tests.
local NOTES = head("notes") .. [[
function on.app.start(state, msg) state.write().reason = msg.reason end
function on.notes.add(state) local s = state.write() s.count = (s.count or 0) + 1 end
function on.notes.noop() end
function on.notes.boom() error("boom") end
function on.app.close() log.info("closed") end
function inbox.remote.set(state, msg) state.write().note = msg.data end
function inbox.remote.boom() error("boom") end
function inbox.phone.set(state, msg) state.write().note = "phone " .. msg.data end
function app.view(state)
  return { ui.text { text = state.reason .. " " .. (state.count or 0) .. " " .. tostring(state.note) } }
end
return app
]]

-- A phone running packages, {[id] = main.lua's source, or {[path] = source}}. p.free and p.total are its memory,
-- p.now its uptime, p.sources how many packages it was handed.
local function phone(packages)
  local p = { sources = 0, free = 1000, total = 1000, now = 0 }
  p.os = kernel.new({
    widgets = WIDGETS,
    system = SYSTEM,
    source = function(id)
      p.sources = p.sources + 1
      local package = packages[id]
      if type(package) == "string" then return { ["main.lua"] = package } end
      return package
    end,
    store = storage.new(disk()),
    memory = function() return p.free, p.total end,
    uptime = function() return p.now end,
  })
  return p
end

-- A round's snapshot with apps installed, {[id] = {seq, start, uses}}; uses default to net, hud and storage.
local function snap(installed, foreground)
  local s = { number = 1234, time = 100, signal = { level = 3, name = "high" }, rooted = false, foreground = foreground,
    limits = { message = 64, text = 256 }, storage = { capacity = 4096, apps = 0 }, apps = {} }
  for id, a in pairs(installed) do
    s.apps[id] = { seq = a.seq or 1, start = a.start, uses = a.uses or { net = true, hud = true, storage = true },
      notices = a.notices or {} }
  end
  return s
end

local function on(id, type_, fields)
  local msg = fields or {}
  msg.type = type_
  return { app = id, tree = "on", msg = msg }
end

local function remote(id, type_, data, ack)
  return { app = id, tree = "remote", msg = { type = type_, from = { number = 5, kind = "phone" }, data = data }, ack = ack }
end

-- One round; returns the outbox it leaves, as the host reads it.
local function round(p, snapshot, messages, refused)
  p.os.round({ snapshot = snapshot, messages = messages or {}, refused = refused })
  return serial.decode(serial.encode(p.os.take(), state.unwrap))
end

local function shown(p, id, snapshot)
  return round(p, snapshot or snap({ [id] = {} }, id), { on(id, "app.open") })
end

-- A crash's first line, without the file and line it names.
local function why(crash)
  return (crash.trace:match("^[^\n]*"):gsub("^[^:]+:%d+: ", ""))
end

local tests = {}

-- region cold starts (§1.4)

function tests.an_app_starts_with_boot_when_nothing_else_says_why()
  local p = phone({ notes = NOTES })
  eq({ { type = "text", text = "boot 0 nil" } }, shown(p, "notes").views.notes)
end

function tests.the_hosts_start_reason_comes_first_and_is_reported_as_told()
  local p = phone({ notes = NOTES })
  local out = shown(p, "notes", snap({ notes = { start = "install" } }, "notes"))
  eq({ "install 0 nil", { "notes" } }, { out.views.notes[1].text, out.started })
end

function tests.an_app_that_crashed_starts_again_with_crash()
  local p = phone({ notes = NOTES })
  round(p, snap({ notes = {} }), { on("notes", "notes.boom") })
  eq("crash 0 nil", shown(p, "notes").views.notes[1].text)
end

function tests.a_start_reason_already_told_isnt_told_again()
  local p = phone({ notes = NOTES })
  local s = snap({ notes = { start = "install" } }, "notes")
  round(p, s, { on("notes", "app.open"), on("notes", "notes.boom") })
  eq("crash 0 nil", round(p, s, { on("notes", "app.open") }).views.notes[1].text)
end

function tests.an_app_installed_again_drops_its_memory_and_starts_with_the_hosts_reason()
  local p = phone({ notes = NOTES })
  round(p, snap({ notes = { seq = 1 } }, "notes"), { on("notes", "app.open"), on("notes", "notes.add") })
  local out = shown(p, "notes", snap({ notes = { seq = 2, start = "update" } }, "notes"))
  eq("update 0 nil", out.views.notes[1].text)
end

function tests.memory_survives_between_rounds()
  local p = phone({ notes = NOTES })
  round(p, snap({ notes = {} }), { on("notes", "notes.add") })
  eq("boot 1 nil", shown(p, "notes").views.notes[1].text)
end

function tests.an_uninstalled_app_is_dropped()
  local p = phone({ notes = NOTES })
  round(p, snap({ notes = {} }), { on("notes", "notes.noop") })
  eq({}, round(p, snap({})).loaded)
end

function tests.the_outbox_lists_the_apps_loaded()
  local p = phone({ notes = NOTES })
  eq({ "notes" }, round(p, snap({ notes = {} }), { on("notes", "notes.noop") }).loaded)
end

function tests.a_package_with_a_file_never_required_says_so_in_the_log()
  local p = phone({ notes = { ["main.lua"] = head("notes") .. "return app", ["dead.lua"] = "" } })
  local out = round(p, snap({ notes = {} }), { on("notes", "notes.x") })
  eq({ app = "notes", level = "info", text = "loaded 1 of 2 files" }, out.logs[1])
end

function tests.system_messages_that_tell_nothing_dont_load_an_app()
  local p = phone({ notes = NOTES })
  local out = round(p, snap({ notes = {} }), {
    on("notes", "app.allowed", { use = "net", on = false }),
    on("notes", "phone.signal", { level = 1, name = "low" }),
  })
  eq({ {}, 0 }, { out.loaded, p.sources })
end

function tests.an_app_whose_surface_the_host_refused_starts_again_with_crash()
  local p = phone({ notes = NOTES })
  local s = snap({ notes = {} }, "notes")
  round(p, s, { on("notes", "app.open"), on("notes", "notes.add") })
  local out = round(p, s, { on("notes", "app.open") }, { notes = "view: bad" })
  eq("crash 0 nil", out.views.notes[1].text)
end

-- endregion

-- region crashes (§2)

function tests.a_crash_names_the_apps_file_and_line()
  local p = phone({ notes = NOTES })
  local out = round(p, snap({ notes = {} }), { on("notes", "notes.boom") })
  eq("notes/main.lua:6: boom", out.crashes[1].trace:match("^[^\n]*"))
end

function tests.a_crash_comes_with_its_traceback()
  local p = phone({ notes = NOTES })
  local out = round(p, snap({ notes = {} }), { on("notes", "notes.boom") })
  eq("stack traceback:", out.crashes[1].trace:match("\n([^\n]*)"))
end

function tests.messages_for_an_app_that_crashed_this_round_dont_start_it_again()
  local p = phone({ notes = NOTES })
  local out = round(p, snap({ notes = {} }), { on("notes", "notes.boom"), remote("notes", "notes.set", "x", 9) })
  eq({ { { ack = 9, verdict = "crashed" } }, 1 }, { out.verdicts, p.sources })
end

function tests.a_handler_that_yields_crashes_its_app()
  local p = phone({ notes = head("notes") .. "function on.notes.wait() coroutine.yield() end\nreturn app" })
  local out = round(p, snap({ notes = {} }), { on("notes", "notes.wait") })
  eq("a handler can't yield: it runs within a round", why(out.crashes[1]))
end

function tests.an_app_that_doesnt_parse_crashes_and_its_message_is_crashed()
  local p = phone({ notes = head("notes") .. "function (" })
  local out = round(p, snap({ notes = {} }), { remote("notes", "notes.set", "x", 4) })
  eq({ "notes", { { ack = 4, verdict = "crashed" } } }, { out.crashes[1].app, out.verdicts })
end

function tests.a_crash_in_app_start_crashes_the_message_that_started_it()
  local p = phone({ notes = head("notes") .. 'function on.app.start() error("no") end\nfunction inbox.remote.set() end\nreturn app' })
  local out = round(p, snap({ notes = {} }), { remote("notes", "notes.set", "x", 4) })
  eq({ { ack = 4, verdict = "crashed" } }, out.verdicts)
end

function tests.a_round_out_of_time_stops_and_the_rest_wait_for_the_next()
  local p = phone({
    slow = head("slow") .. 'function on.slow.go() error("too long without yielding", 0) end\nreturn app',
    other = head("other") .. 'function on.other.hi() log.info("hi") end\nreturn app',
  })
  local s = snap({ slow = {}, other = {} })
  local first = round(p, s, { on("slow", "slow.go"), on("other", "other.hi") })
  local second = round(p, s)
  eq({ {}, "hi" }, { first.logs, second.logs[1].text })
end

-- endregion

-- region delivery and verdicts (§4, §5.1)

function tests.a_remote_message_handled_is_ok()
  local p = phone({ notes = NOTES })
  local out = round(p, snap({ notes = {} }), { remote("notes", "notes.set", "hi", 7) })
  eq({ { ack = 7, verdict = "ok" } }, out.verdicts)
end

function tests.a_remote_message_with_no_handler_is_unhandled()
  local p = phone({ notes = NOTES })
  local out = round(p, snap({ notes = {} }), { remote("notes", "notes.nope", "hi", 7) })
  eq({ { ack = 7, verdict = "unhandled" } }, out.verdicts)
end

function tests.a_remote_message_for_an_app_without_net_is_refused()
  local p = phone({ notes = NOTES })
  local out = round(p, snap({ notes = { uses = {} } }), { remote("notes", "notes.set", "hi", 7) })
  eq({ { ack = 7, verdict = "refused" } }, out.verdicts)
end

function tests.a_message_for_an_app_not_installed_is_no_such_app()
  local p = phone({})
  local out = round(p, snap({}), { remote("notes", "notes.set", "hi", 7) })
  eq({ { ack = 7, verdict = "no_such_app" } }, out.verdicts)
end

function tests.a_message_for_an_app_the_host_has_no_package_of_is_no_such_app()
  local p = phone({})
  local out = round(p, snap({ notes = {} }), { remote("notes", "notes.set", "hi", 7) })
  eq({ { { ack = 7, verdict = "no_such_app" } }, {} }, { out.verdicts, out.crashes })
end

function tests.a_message_whose_handler_throws_is_crashed()
  local p = phone({ notes = NOTES })
  local out = round(p, snap({ notes = {} }), { remote("notes", "notes.boom", "hi", 7) })
  eq({ { ack = 7, verdict = "crashed" } }, out.verdicts)
end

function tests.a_phone_message_goes_to_inbox_phone()
  local p = phone({ notes = NOTES })
  local s = snap({ notes = {} }, "notes")
  local out = round(p, s, { on("notes", "app.open"), { app = "notes", tree = "phone", msg = { type = "notes.set", data = "x" } } })
  eq("boot 0 phone x", out.views.notes[1].text)
end

function tests.a_timer_whose_message_lost_its_handler_is_reported_as_app_failed()
  local p = phone({ notes = head("notes") .. 'function on.app.failed(_, m) log.warn(m.effect, m.reason) end\nreturn app' })
  local out = round(p, snap({ notes = {} }), { { app = "notes", tree = "on", msg = { type = "notes.gone" }, effect = "timer.after" } })
  eq({ "dropped notes.gone: no handler", "timer.after unhandled" }, { out.logs[1].text, out.logs[2].text })
end

function tests.an_unhandled_system_message_is_ignored()
  local p = phone({ notes = head("notes") .. "return app" })
  local out = round(p, snap({ notes = {} }), { on("notes", "app.key", { char = "a", code = 30, shift = false }) })
  eq({ {}, {} }, { out.logs, out.crashes })
end

-- endregion

-- region on screen (§4.1, §4.4)

function tests.app_open_always_draws()
  local p = phone({ notes = head("notes") .. 'function app.view() return { ui.text "hi" } end\nreturn app' })
  eq({ { type = "text", text = "hi" } }, shown(p, "notes").views.notes)
end

function tests.an_app_with_no_view_draws_an_empty_page()
  local p = phone({ notes = head("notes") .. "return app" })
  eq({}, shown(p, "notes").views.notes)
end

function tests.a_handler_that_doesnt_write_draws_nothing()
  local p = phone({ notes = NOTES })
  shown(p, "notes")
  eq(nil, round(p, snap({ notes = {} }, "notes"), { on("notes", "notes.noop") }).views.notes)
end

function tests.a_handler_that_writes_redraws_the_app_on_screen()
  local p = phone({ notes = NOTES })
  shown(p, "notes")
  eq("boot 1 nil", round(p, snap({ notes = {} }, "notes"), { on("notes", "notes.add") }).views.notes[1].text)
end

function tests.an_app_off_screen_doesnt_draw()
  local p = phone({ notes = NOTES })
  eq(nil, round(p, snap({ notes = {} }), { on("notes", "notes.add") }).views.notes)
end

function tests.a_widget_sending_a_message_nobody_handles_crashes_its_app_at_first_draw()
  local p = phone({ notes = head("notes") .. 'function app.view() return { ui.button { on = "notes.ad" } } end\nreturn app' })
  eq("view: a widget sends notes.ad, and there's no handler on.notes.ad", why(shown(p, "notes").crashes[1]))
end

function tests.an_effect_in_view_crashes_its_app()
  local p = phone({ notes = head("notes") .. 'function app.view() net.send(1, "a.b", 1) end\nreturn app' })
  eq("net.send can't run in view: it draws state, nothing else", why(shown(p, "notes").crashes[1]))
end

function tests.app_close_reaches_only_the_app_on_screen()
  local p = phone({ notes = NOTES })
  round(p, snap({ notes = {} }), { on("notes", "notes.noop") })
  eq({}, round(p, snap({ notes = {} }), { on("notes", "app.close") }).logs)
end

function tests.an_app_the_host_no_longer_shows_hears_app_close()
  local p = phone({ notes = NOTES })
  shown(p, "notes")
  eq("closed", round(p, snap({ notes = {} })).logs[1].text)
end

function tests.consume_in_app_back_keeps_the_app_open()
  local p = phone({ notes = head("notes") .. "function on.app.back() phone.consume() end\nreturn app" })
  shown(p, "notes")
  eq(true, round(p, snap({ notes = {} }, "notes"), { on("notes", "app.back") }).consumed)
end

function tests.consume_outside_app_back_throws()
  local p = phone({ notes = head("notes") .. "function on.notes.go() phone.consume() end\nreturn app" })
  local out = round(p, snap({ notes = {} }), { on("notes", "notes.go") })
  eq("notes/main.lua:3: phone.consume() works only in an app.back handler", out.crashes[1].trace:match("^[^\n]*"))
end

function tests.app_back_is_answered_at_once_even_unhandled()
  local p = phone({ notes = head("notes") .. "return app" })
  shown(p, "notes")
  p.os.round({ snapshot = snap({ notes = {} }, "notes"), messages = { on("notes", "app.back") } })
  eq(true, p.os.busy())
end

function tests.a_round_with_nothing_to_say_isnt_busy()
  local p = phone({ notes = NOTES })
  round(p, snap({ notes = {} }), { on("notes", "notes.noop") })
  p.os.round({ snapshot = snap({ notes = {} }), messages = { on("notes", "notes.noop") } })
  eq(false, p.os.busy())
end

-- endregion

-- region the HUD (§8.6)

local HUD = head("notes") .. [[
function on.notes.on(state) state.write().on = true end
function on.notes.off(state) state.write().on = false end
function app.hud(state) if state.on then return { ui.hud { anchor = "corner", ui.text "hi" } } end end
return app
]]

function tests.a_hud_draws_when_state_changes_even_off_screen()
  local p = phone({ notes = HUD })
  local out = round(p, snap({ notes = {} }), { on("notes", "notes.on") })
  eq({ { type = "hud", anchor = "corner", { type = "text", text = "hi" } } }, out.huds.notes)
end

function tests.a_hud_that_returns_nothing_is_taken_down()
  local p = phone({ notes = HUD })
  eq(false, round(p, snap({ notes = {} }), { on("notes", "notes.off") }).huds.notes)
end

function tests.no_hud_draws_without_the_hud_use()
  local p = phone({ notes = HUD })
  eq(nil, round(p, snap({ notes = { uses = {} } }), { on("notes", "notes.on") }).huds.notes)
end

function tests.a_crashed_apps_hud_is_taken_down()
  local p = phone({ notes = head("notes") .. 'function on.notes.boom() error("x") end\nfunction app.hud() end\nreturn app' })
  eq(false, round(p, snap({ notes = {} }), { on("notes", "notes.boom") }).huds.notes)
end

-- endregion

-- region effects and queries (§6)

local function effects_of(source, snapshot)
  local p = phone({ notes = head("notes") .. source .. "\nreturn app" })
  return round(p, snapshot or snap({ notes = {} }), { on("notes", "notes.go") })
end

function tests.net_send_queues_its_data_and_result()
  local out = effects_of('function on.notes.sent() end\nfunction on.notes.go() net.send({ number = 5 }, "chat.say", "hi", "notes.sent") end')
  eq({ { app = "notes", effect = "net.send", to = 5, name = "chat.say", data = "hi", result = { type = "notes.sent" } } },
    out.effects)
end

function tests.an_effects_data_is_what_it_was_when_sent()
  local out = effects_of('function on.notes.go() local t = { 1 } phone.send("maps.pin", t) t[1] = 2 end')
  eq({ 1 }, out.effects[1].data)
end

function tests.a_result_message_nobody_handles_throws()
  local out = effects_of('function on.notes.go() net.send(5, "chat.say", "hi", "notes.sent") end')
  eq("net.send: there's no handler on.notes.sent", why(out.crashes[1]))
end

function tests.data_past_the_message_limit_throws()
  local out = effects_of('function on.notes.go() net.send(5, "chat.say", string.rep("x", 61)) end')
  eq("net.send: its data is 65 bytes; the most is 64", why(out.crashes[1]))
end

function tests.data_at_the_message_limit_goes()
  local out = effects_of('function on.notes.go() net.send(5, "chat.say", string.rep("x", 60)) end')
  eq("net.send", out.effects[1].effect)
end

function tests.a_send_into_a_system_namespace_throws()
  local out = effects_of('function on.notes.go() phone.send("app.open", 1) end')
  eq("phone.send: 'app.open' is in the system's app namespace", why(out.crashes[1]))
end

function tests.timer_after_queues_its_message_and_key()
  local out = effects_of('function on.notes.ring() end\nfunction on.notes.go() timer.after(30, { type = "notes.ring", n = 1 }, "r") end')
  eq({ { app = "notes", effect = "timer.after", seconds = 30, msg = { type = "notes.ring", n = 1 }, key = "r" } }, out.effects)
end

function tests.phone_queries_answer_from_the_snapshot()
  local out = effects_of('function on.notes.go() local level, name = phone.signal()\n'
    .. 'log.info(phone.number(), level, name, phone.time(), phone.foreground()) end')
  eq("1234 3 high 100 false", out.logs[1].text)
end

function tests.phone_notices_lists_the_apps_unread_notifications()
  local notices = { { key = "k", title = "T", text = "x", time = 9 } }
  local out = effects_of('function on.notes.go() local n = phone.notices()[1] log.info(n.key, n.title, n.time) end',
    snap({ notes = { notices = notices } }))
  eq("k T 9", out.logs[1].text)
end

function tests.print_is_log_info()
  local out = effects_of('function on.notes.go() print("a", 1, nil) end')
  eq({ app = "notes", level = "info", text = "a 1 nil" }, out.logs[1])
end

function tests.me_is_never_online_yet()
  local out = effects_of('function on.notes.go() log.info(me.online()) end')
  eq("false no_me", out.logs[1].text)
end

-- endregion

-- region timer.every (§6.4)

local TICKER = head("notes") .. [[
function on.app.open() timer.every(1, "notes.tick", "t") end
function on.notes.tick(state) local s = state.write() s.ticks = (s.ticks or 0) + 1 end
function on.notes.after() timer.after(5, "notes.tick", "t") end
function app.view(state) return { ui.text { text = tostring(state.ticks or 0) } } end
return app
]]

function tests.an_every_timer_is_due_its_seconds_after_it_was_set()
  local p = phone({ notes = TICKER })
  p.now = 10
  shown(p, "notes")
  eq(11, p.os.next())
end

function tests.an_every_timer_fires_and_the_view_redraws()
  local p = phone({ notes = TICKER })
  shown(p, "notes")
  p.os.fire(1)
  eq("1", serial.decode(serial.encode(p.os.take(), state.unwrap)).views.notes[1].text)
end

function tests.an_every_timer_isnt_due_before_its_time()
  local p = phone({ notes = TICKER })
  shown(p, "notes")
  p.os.fire(0.5)
  eq(nil, serial.decode(serial.encode(p.os.take(), state.unwrap)).views.notes)
end

function tests.an_every_timer_floors_at_a_quarter_second()
  local p = phone({ notes = head("notes") .. 'function on.app.open() timer.every(0.01, "notes.t") end\nfunction on.notes.t() end\nreturn app' })
  shown(p, "notes")
  eq(0.25, p.os.next())
end

function tests.an_every_timer_is_still_off_screen()
  local p = phone({ notes = TICKER })
  shown(p, "notes")
  round(p, snap({ notes = {} }), { on("notes", "app.close") })
  eq(nil, p.os.next())
end

function tests.every_with_a_key_takes_back_an_after_of_that_key()
  local out = shown(phone({ notes = TICKER }), "notes")
  eq({ { app = "notes", effect = "timer.cancel", key = "t" } }, out.effects)
end

function tests.an_after_with_an_every_timers_key_replaces_it()
  local p = phone({ notes = TICKER })
  shown(p, "notes")
  round(p, snap({ notes = {} }, "notes"), { on("notes", "notes.after") })
  eq(nil, p.os.next())
end

-- endregion

-- region memory (§1.5)

local function two_apps()
  local p = phone({ notes = NOTES, other = head("other") .. "function on.other.noop() end\nreturn app" })
  round(p, snap({ notes = {}, other = {} }), { on("notes", "notes.noop"), on("other", "other.noop") })
  p.free = 100
  return p
end

-- Rounds with memory short, n of them; returns every app evicted in them.
local function short_rounds(p, n, foreground)
  local evicted = {}
  for _ = 1, n do
    for _, id in ipairs(round(p, snap({ notes = {}, other = {} }, foreground)).evicted) do evicted[#evicted + 1] = id end
  end
  return evicted
end

function tests.the_least_recently_used_app_goes_once_memory_stays_short_through_a_collection()
  eq({ "notes" }, short_rounds(two_apps(), 11))
end

function tests.memory_short_for_less_than_a_collection_evicts_nothing()
  eq({}, short_rounds(two_apps(), 10))
end

function tests.the_app_on_screen_is_never_evicted()
  local p = two_apps()
  round(p, snap({ notes = {}, other = {} }, "notes"), { on("notes", "app.open") })
  eq({ "other" }, short_rounds(p, 11, "notes"))
end

function tests.an_evicted_app_starts_again_with_evicted()
  local p = two_apps()
  short_rounds(p, 11)
  p.free = 1000
  eq("evicted 0 nil", shown(p, "notes", snap({ notes = {}, other = {} }, "notes")).views.notes[1].text)
end

-- endregion

return tests
