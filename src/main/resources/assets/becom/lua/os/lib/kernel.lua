-- BeCom OS's side of a round (docs/app-api.md §10.1): what the host hands over, the inbox, goes to the apps' handlers
-- in order, each in a coroutine of its own so one that throws, yields or runs too long crashes alone; then the
-- surfaces of the apps whose state changed are drawn, the least recently used app goes if memory is short, and what
-- the apps did waits in the outbox for the next round. Apps load when a message needs them, with app.start first.
local serial, state, handlers, ui, api, apps = ...
local kernel = {}

local type, pairs, ipairs, next, tostring, sort, move, resume, create, status, traceback = type, pairs, ipairs, next,
  tostring, table.sort, table.move, coroutine.resume, coroutine.create, coroutine.status, debug.traceback

-- System messages that tell an app nothing worth loading it for.
local LAZY = { ["app.allowed"] = true, ["phone.signal"] = true, ["app.close"] = true }
local TOO_LONG = "too long without yielding"
-- Memory counts as short below an eighth of it, through as many rounds as OC takes to collect the garbage once.
local LOW = 1 / 8
local GC_ROUNDS = 10

local function fresh()
  return { views = {}, huds = {}, effects = {}, logs = {}, crashes = {}, verdicts = {}, evicted = {}, started = {} }
end

local function copy(t)
  local out = {}
  for k, v in pairs(t) do out[k] = v end
  return out
end

--- The OS's rounds. options: widgets and system, the schema the host's ready() returned; source(id), an app's files;
--- store, the apps' files (lib/storage.lua); memory(), free and total bytes; uptime(), seconds.
function kernel.new(options)
  local k = {}
  local system = handlers.system(options.system)
  local function bad(name) return handlers.bad(name, system) end
  local widgets = ui.new(options.widgets, bad)
  local store, uptime = options.store, options.uptime

  local snapshot
  local out = fresh()
  local loaded = {}   -- [id] = the app, running
  local history = {}  -- [id] = "crash" or "evicted": why its next cold start happens, when the host doesn't say
  local started = {}  -- [id] = the seq whose start reason it was told
  local seen = {}     -- [id] = the seq it was last seen at: its files are listed again when that changes
  local crashed = {}  -- [id] = true for apps that crashed this round: they don't start again until the next
  local shown         -- the app on screen, as the app was told
  local pending = {}  -- messages a round cut short left
  local running       -- {app, phase, back}: whose code runs now
  local clock, rounds, low = 0, 0, nil
  local overtime, answered, changed = false, false, false

  local function log(id, level, text)
    out.logs[#out.logs + 1] = { app = id, level = level, text = text }
  end

  local function drop(id, why)
    if loaded[id] then
      loaded[id] = nil
      changed = true
    end
    history[id] = why
  end

  local function crash(app, trace)
    out.crashes[#out.crashes + 1] = { app = app.id, trace = trace }
    if app.surfaces and app.surfaces.hud then out.huds[app.id] = false end
    crashed[app.id] = true
    drop(app.id, "crash")
  end

  -- Runs fn(...) as app's code in phase, in a coroutine; false when it crashed the app.
  local function run(app, phase, back, fn, ...)
    local before = running
    running = { app = app, phase = phase, back = back }
    local co = create(fn)
    local ok, result = resume(co, ...)
    running = before
    if ok and status(co) == "dead" then return true, result end
    local why = ok and "a handler can't yield: it runs within a round" or tostring(result)
    if why == TOO_LONG then overtime = true end
    crash(app, traceback(co, why))
    return false
  end

  local function handle(app, fn, msg, back)
    clock = clock + 1
    app.used = clock
    app.space.begin(true)
    local ok = run(app, "handler", back, fn, app.space.view, msg)
    app.space.finish()
    return ok
  end

  -- What app's API asks of the OS (lib/api.lua).
  local function context(app)
    return {
      unwrap = state.unwrap,
      system = system,
      snapshot = function() return snapshot end,
      phase = function() return running and running.app == app and running.phase or nil end,
      effect = function(record) out.effects[#out.effects + 1] = record end,
      log = function(level, text) log(app.id, level, text) end,
      handles = function(name) return app.reg.handles(name) end,
      shown = function() return shown == app.id end,
      backing = function() return running ~= nil and running.app == app and running.back end,
      consume = function() out.consumed = true end,
      every = function(key, seconds, msg)
        if not key then
          app.unkeyed = app.unkeyed + 1
          key = "\0" .. app.unkeyed
        end
        app.every[key] = { seconds = seconds, bytes = serial.encode(msg), due = uptime() + seconds }
      end,
      unevery = function(key) app.every[key] = nil end,
    }
  end

  -- Cold-starts app id: it loads, then hears app.start, with why. Nil and a verdict when it can't: it crashed, or the
  -- host has no such app any more.
  local function load(id)
    local entry = snapshot.apps[id]
    local files = options.source(id)
    if not files then return nil, "no_such_app" end
    local app = { id = id, seq = entry.seq, every = {}, unkeyed = 0, used = clock }
    app.reg = handlers.new(id, system)
    app.space = state.new()
    local globals = api.new(id, context(app))
    globals.ui = copy(widgets)
    globals.storage = store.api(id, function() return snapshot end, state.unwrap)
    local ok, result = run(app, "load", false, apps.load, id, files, globals, app.reg)
    files = nil
    if not ok then return nil, "crashed" end
    app.object, app.surfaces = result.object, result.surfaces
    if result.used < result.files then log(id, "info", "loaded " .. result.used .. " of " .. result.files .. " files") end
    loaded[id] = app
    changed = true
    local reason = history[id] or "boot"
    if entry.start and started[id] ~= entry.seq then
      reason = entry.start
      started[id] = entry.seq
      out.started[#out.started + 1] = id
    end
    history[id] = nil
    local start = app.reg.find("on", "app.start")
    if start and not handle(app, start, { type = "app.start", reason = reason }) then return nil, "crashed" end
    return app
  end

  local function verdict(m, v)
    if m.ack then out.verdicts[#out.verdicts + 1] = { ack = m.ack, verdict = v } end
  end

  local function deliver(m)
    local id, tree, msg = m.app, m.tree, m.msg
    local entry = snapshot.apps[id]
    if not entry then return verdict(m, "no_such_app") end
    local t = type(msg) == "table" and msg.type
    if type(t) ~= "string" then return verdict(m, "unhandled") end
    local on = tree == "on"
    if on and t == "app.close" then
      if shown ~= id then return end
      shown = nil
    end
    if on and t == "app.open" then shown = id end
    if on and t == "app.back" then answered = true end
    if tree == "remote" and not entry.uses.net then return verdict(m, "refused") end
    if crashed[id] then return verdict(m, "crashed") end
    local app = loaded[id]
    if not app then
      if on and LAZY[t] then return end
      local why
      app, why = load(id)
      if not app then return verdict(m, why) end
    end
    if on and t == "app.open" then app.space.dirty = true end
    local fn = app.reg.find(tree, t)
    if fn then
      local ok = handle(app, fn, msg, on and t == "app.back")
      return verdict(m, ok and "ok" or "crashed")
    end
    if not on then return verdict(m, "unhandled") end
    -- A system message nobody handles is ignored; an app's own one is one its new version no longer has.
    if system[t:match("^[^.]+")] then return end
    log(id, "warn", "dropped " .. t .. ": no handler")
    local failed = m.effect and app.reg.find("on", "app.failed")
    if failed then handle(app, failed, { type = "app.failed", effect = m.effect, reason = "unhandled" }) end
  end

  -- Apps uninstalled or installed again since they loaded go; what's on disk for them may have changed too.
  local function sync()
    for id, app in pairs(loaded) do
      local entry = snapshot.apps[id]
      if not entry or entry.seq ~= app.seq then
        loaded[id] = nil
        changed = true
      end
    end
    for id, entry in pairs(snapshot.apps) do
      if seen[id] ~= entry.seq then
        if seen[id] then store.forget(id) end
        seen[id] = entry.seq
        history[id] = nil
      end
    end
    for id in pairs(seen) do
      if not snapshot.apps[id] then
        seen[id], history[id], started[id] = nil, nil, nil
        store.forget(id)
      end
    end
  end

  local function encoded(app, what, tree)
    local ok, bytes = pcall(serial.encode, tree, state.unwrap)
    if ok then return serial.raw(bytes) end
    crash(app, what .. ": " .. bytes)
  end

  local function draw(app)
    local tree = {}
    if app.surfaces.view then
      app.space.begin(false)
      local ok, result = run(app, "view", false, app.surfaces.view, app.space.view)
      app.space.finish()
      if not ok then return end
      tree = result
    end
    local missing = ui.unhandled(tree, app.reg.handles)
    if missing then return crash(app, "view: a widget sends " .. missing .. ", and there's no handler on." .. missing) end
    out.views[app.id] = encoded(app, "view", tree)
  end

  local function hud(app)
    app.space.begin(false)
    local ok, panels = run(app, "hud", false, app.surfaces.hud, app.space.view)
    app.space.finish()
    if not ok then return end
    if panels == nil then
      out.huds[app.id] = false
    else
      out.huds[app.id] = encoded(app, "hud", panels)
    end
  end

  -- Every app whose state changed draws: its view if it's on screen, its HUD if it has one and may.
  local function surfaces()
    local dirty = {}
    for id, app in pairs(loaded) do
      if app.space.dirty then dirty[#dirty + 1] = app end
    end
    for _, app in ipairs(dirty) do
      app.space.dirty = false
      if shown == app.id then draw(app) end
      if loaded[app.id] and app.surfaces.hud and snapshot.apps[app.id].uses.hud then hud(app) end
    end
  end

  -- The least recently used app off screen goes when memory is short, one a while, so the garbage of the ones
  -- before is collected and counted first.
  local function evict()
    local free, total = options.memory()
    if free >= total * LOW then
      low = nil
      return
    end
    if not low then
      low = rounds
      return
    end
    if rounds - low < GC_ROUNDS then return end
    low = rounds
    local victim
    for id, app in pairs(loaded) do
      if id ~= shown and (not victim or app.used < victim.used) then victim = app end
    end
    if not victim then return end
    out.evicted[#out.evicted + 1] = victim.id
    drop(victim.id, "evicted")
  end

  --- One round: inbox is what the host's round returned, decoded.
  function k.round(inbox)
    rounds = rounds + 1
    overtime = false
    crashed = {}
    snapshot = inbox.snapshot or snapshot
    sync()
    for id in pairs(inbox.refused or {}) do drop(id, "crash") end
    local queue = pending
    pending = {}
    for _, m in ipairs(inbox.messages or {}) do queue[#queue + 1] = m end
    for i, m in ipairs(queue) do
      if overtime then
        -- The machine's time ran out: the rest wait for the next round, which comes at once.
        move(queue, i, #queue, 1, pending)
        return
      end
      deliver(m)
    end
    if overtime then return end
    -- The host says it's off screen, and the app wasn't told: it left while the machine slept, or its close was lost.
    if shown and snapshot.foreground ~= shown then deliver({ app = shown, tree = "on", msg = { type = "app.close" } }) end
    surfaces()
    evict()
  end

  --- The outbox so far, with the apps loaded now; the next starts empty.
  function k.take()
    local o = out
    local ids = {}
    for id in pairs(loaded) do ids[#ids + 1] = id end
    sort(ids)
    o.loaded = ids
    out, answered, changed = fresh(), false, false
    return o
  end

  --- Whether a round is due now: the outbox has something the host is waiting on, or messages wait.
  function k.busy()
    if pending[1] or answered or changed or out.consumed then return true end
    for _, part in pairs(out) do
      if type(part) == "table" and next(part) ~= nil then return true end
    end
    return false
  end

  --- When the next of the on-screen app's timer.every timers is due, in uptime() seconds; nil for none.
  function k.next()
    local app = shown and loaded[shown]
    if not app then return nil end
    local soonest
    for _, t in pairs(app.every) do
      if not soonest or t.due < soonest then soonest = t.due end
    end
    return soonest
  end

  --- Fires the on-screen app's timer.every timers due by now, then draws what changed.
  function k.fire(now)
    local app = shown and loaded[shown]
    if not app then return end
    local due = {}
    for key, t in pairs(app.every) do
      if t.due <= now then due[#due + 1] = key end
    end
    sort(due)
    for _, key in ipairs(due) do
      local t = app.every[key]
      if t and loaded[app.id] then
        t.due = now + t.seconds
        local msg = serial.decode(t.bytes)
        local fn = app.reg.find("on", msg.type)
        if fn then handle(app, fn, msg, false) end
      end
    end
    surfaces()
  end

  return k
end

return kernel
