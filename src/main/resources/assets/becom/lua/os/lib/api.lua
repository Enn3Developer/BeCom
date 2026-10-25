-- What an app calls (docs/app-api.md §6): effects, which queue and return at once, their results coming back as
-- messages; queries, answered from the round's snapshot; the log; and OS-run timers. Misuse throws at the app's line.
-- An effect's data is encoded as it's called, so what's sent is what the app passed, whatever it changes later.
local blame, serial, handlers = ...
local api = {}

local type, select, tostring, ipairs, pairs, concat, pack, tointeger, max = type, select, tostring, ipairs, pairs,
  table.concat, table.pack, math.tointeger, math.max

local MAX_KEY = 64
-- A log line the OS sends at most: the host keeps 128 characters of it.
local MAX_LINE = 512
-- The soonest timer.every fires again.
local EVERY_FLOOR = 0.25
-- The longest timer.after waits: thirty days, as the host keeps it.
local MAX_AFTER = 30 * 24 * 3600

local function kind_of(v)
  if v == nil then return "nil" end
  if type(v) == "string" then return "text" end
  return "a " .. type(v)
end

local function number(v)
  if type(v) == "table" then v = v.number end
  local n = tointeger(v)
  if n and n >= 0 and n <= 0x7fffffff then return n end
end

local function text(v)
  if type(v) == "number" then return tostring(v) end
  return v
end

-- What a query hands an app: a copy of the snapshot's, which the round's other apps read too.
local function copy(v)
  if type(v) ~= "table" then return v end
  local out = {}
  for key, value in pairs(v) do out[key] = copy(value) end
  return out
end

local UUID = "^%x%x%x%x%x%x%x%x%-%x%x%x%x%-%x%x%x%x%-%x%x%x%x%-%x%x%x%x%x%x%x%x%x%x%x%x$"
local TABS = { popular = true, new = true, installed = true }

--- App id's globals. k is what the OS tells its API: snapshot(), phase() ("load", "handler", "view", "hud"),
--- effect(record), log(level, text), handles(name), shown(), backing(), consume(), every(key, seconds, msg),
--- unevery(key), unwrap and system.
function api.new(id, k)
  local unwrap, system = k.unwrap, k.system

  -- Effects run in handlers and while loading; view and hud only draw.
  local function act(what)
    local phase = k.phase()
    if phase == "view" or phase == "hud" then
      blame(what .. " can't run in " .. phase .. ": it draws state, nothing else")
    end
  end

  local function encode(v, what)
    local ok, bytes = pcall(serial.encode, v, unwrap)
    if not ok then blame(what .. ": " .. bytes) end
    return bytes
  end

  local function data(v, what)
    local bytes = encode(v, what)
    local limit = k.snapshot().limits.message
    if #bytes > limit then blame(what .. ": its data is " .. #bytes .. " bytes; the most is " .. limit) end
    return serial.raw(bytes)
  end

  -- A message the app sends itself, a name or a table with a type, as plain data: it must have a handler.
  local function own(v, what)
    local name = type(v) == "table" and v.type or v
    local why = handlers.bad(name, system)
    if why then blame(what .. ": " .. why) end
    if not k.handles(name) then blame(what .. ": there's no handler on." .. name) end
    local msg = type(v) == "table" and serial.decode(encode(v, what)) or {}
    msg.type = name
    return msg
  end

  local function result(v, what, required)
    if v == nil then
      if required then blame(what .. " needs a result message") end
      return nil
    end
    return serial.raw(serial.encode(own(v, what)))
  end

  -- Another app's message: its id first, then the path in its inbox.
  local function target(v, what)
    local why = handlers.bad(v, system)
    if why then blame(what .. ": " .. why) end
    return v
  end

  local function key(v, what, optional)
    if v == nil and optional then return nil end
    if type(v) ~= "string" or #v == 0 or #v > MAX_KEY then
      blame(what .. ": a key is text of 1 to " .. MAX_KEY .. " characters, not " .. kind_of(v))
    end
    return v
  end

  local function effect(record)
    record.app = id
    k.effect(record)
  end

  -- region net

  local net = {}

  function net.send(to, name, value, result_)
    act("net.send")
    local n = number(to)
    if not n then blame("net.send: to is a number or an address, not " .. kind_of(to)) end
    effect({ effect = "net.send", to = n, name = target(name, "net.send"), data = data(value, "net.send"),
      result = result(result_, "net.send") })
  end

  function net.speed(to, result_)
    act("net.speed")
    local n = number(to)
    if not n then blame("net.speed: to is a number or an address, not " .. kind_of(to)) end
    effect({ effect = "net.speed", to = n, result = result(result_, "net.speed", true) })
  end

  function net.storeSpeed(result_)
    act("net.storeSpeed")
    effect({ effect = "net.storeSpeed", result = result(result_, "net.storeSpeed", true) })
  end

  -- endregion

  -- region phone

  local phone = {}

  function phone.notify(key_, title, body, result_)
    act("phone.notify")
    key(key_, "phone.notify")
    title, body = text(title), text(body)
    if type(title) ~= "string" then blame("phone.notify: the title is text, not " .. kind_of(title)) end
    if body ~= nil and type(body) ~= "string" then blame("phone.notify: the text is text, not " .. kind_of(body)) end
    effect({ effect = "phone.notify", key = key_, title = title, text = body or "",
      result = result(result_, "phone.notify") })
  end

  function phone.clear(key_)
    act("phone.clear")
    effect({ effect = "phone.clear", key = key(key_, "phone.clear", true) })
  end

  function phone.send(name, value, result_)
    act("phone.send")
    effect({ effect = "phone.send", name = target(name, "phone.send"), data = data(value, "phone.send"),
      result = result(result_, "phone.send") })
  end

  function phone.call(to, result_)
    act("phone.call")
    local n = number(to)
    if not n then blame("phone.call: the number is a number, not " .. kind_of(to)) end
    effect({ effect = "phone.call", number = n, result = result(result_, "phone.call") })
  end

  function phone.look(result_)
    act("phone.look")
    effect({ effect = "phone.look", result = result(result_, "phone.look", true) })
  end

  function phone.confirm(title, body, result_)
    act("phone.confirm")
    title, body = text(title), text(body)
    if type(title) ~= "string" then blame("phone.confirm: the title is text, not " .. kind_of(title)) end
    if body ~= nil and type(body) ~= "string" then blame("phone.confirm: the text is text, not " .. kind_of(body)) end
    effect({ effect = "phone.confirm", title = title, text = body or "",
      result = result(result_, "phone.confirm", true) })
  end

  function phone.consume()
    if not k.backing() then blame("phone.consume() works only in an app.back handler") end
    k.consume()
  end

  function phone.number() return k.snapshot().number end

  function phone.signal()
    local signal = k.snapshot().signal
    return signal.level, signal.name
  end

  function phone.radio() return copy(k.snapshot().radio) end

  function phone.time() return k.snapshot().time end

  function phone.foreground() return k.shown() end

  function phone.rooted() return k.snapshot().rooted == true end

  function phone.limits()
    local limits = k.snapshot().limits
    return { message = limits.message, text = limits.text, digits = limits.digits }
  end

  function phone.notices()
    local out = {}
    for i, n in ipairs(k.snapshot().apps[id].notices) do
      out[i] = { key = n.key, title = n.title, text = n.text, time = n.time }
    end
    return out
  end

  -- endregion

  -- region timer

  local timer = {}

  local function seconds(v, what)
    if type(v) ~= "number" or v ~= v or v <= 0 or v == math.huge then
      blame(what .. ": seconds is a number above 0, not " .. (type(v) == "number" and tostring(v) or kind_of(v)))
    end
    return v
  end

  function timer.after(s, msg, key_)
    act("timer.after")
    s = seconds(s, "timer.after")
    if s > MAX_AFTER then blame("timer.after: at most 30 days, not " .. s .. " seconds") end
    key_ = key(key_, "timer.after", true)
    msg = own(msg, "timer.after")
    if key_ then k.unevery(key_) end
    effect({ effect = "timer.after", seconds = s, msg = serial.raw(serial.encode(msg)), key = key_ })
  end

  function timer.every(s, msg, key_)
    act("timer.every")
    s = max(EVERY_FLOOR, seconds(s, "timer.every"))
    key_ = key(key_, "timer.every", true)
    msg = own(msg, "timer.every")
    -- One key names one timer, whichever kind: an after with this key goes.
    if key_ then effect({ effect = "timer.cancel", key = key_ }) end
    k.every(key_, s, msg)
  end

  function timer.cancel(key_)
    act("timer.cancel")
    key(key_, "timer.cancel")
    k.unevery(key_)
    effect({ effect = "timer.cancel", key = key_ })
  end

  -- endregion

  -- region log

  local log = {}
  local function logger(level)
    return function(...)
      local n = select("#", ...)
      local parts = {}
      for i = 1, n do parts[i] = tostring((select(i, ...))) end
      local line = concat(parts, " ")
      if #line > MAX_LINE then line = line:sub(1, MAX_LINE) end
      k.log(level, line)
    end
  end
  log.debug, log.info, log.warn, log.error = logger("debug"), logger("info"), logger("warn"), logger("error")

  -- endregion

  -- region The system uses' services (docs/app-api.md §6.8). A query answers from the snapshot's section for its use,
  -- which is there while any of the round's apps may have it, so each checks its own app may; the host checks every
  -- effect again.

  local function section(name, use)
    local s = k.snapshot()
    if not s.apps[id].uses[use] or s[name] == nil then return nil, "denied" end
    return s[name]
  end

  local function query(name, use)
    return function()
      local s, why = section(name, use)
      if s == nil then return nil, why end
      return copy(s)
    end
  end

  -- An effect that answers with ok or a reason: its arguments, then its result message.
  local function done(what, record, result_)
    act(what)
    record.effect = what
    record.result = result(result_, what)
    effect(record)
  end

  local function to(v, what)
    local n = number(v)
    if not n then blame(what .. ": the number is a number, not " .. kind_of(v)) end
    return n
  end

  local function flag(v, what)
    if type(v) ~= "boolean" then blame(what .. ": on or off is true or false, not " .. kind_of(v)) end
    return v
  end

  local function app_id(v, what)
    if type(v) ~= "string" or not v:find("^[a-z0-9_]+$") or #v > 32 then
      blame(what .. ": '" .. tostring(v) .. "' isn't an app's id")
    end
    return v
  end

  local function player(v, what)
    if type(v) ~= "string" or not v:find(UUID) then blame(what .. ": '" .. tostring(v) .. "' isn't a player's UUID") end
    return v
  end

  local contacts = { list = query("contacts", "contacts") }

  local history = { list = query("history", "history") }

  function history.seen(result_) done("history.seen", {}, result_) end

  local calls = {}

  function calls.current()
    local s, why = section("calls", "calls")
    if s == nil then return nil, why end
    return copy(s.current)
  end

  function calls.answer(result_) done("calls.answer", {}, result_) end

  function calls.decline(result_) done("calls.decline", {}, result_) end

  function calls.hang_up(result_) done("calls.hang_up", {}, result_) end

  function calls.dial(n, options, result_)
    if options ~= nil and type(options) ~= "table" then
      blame("calls.dial: its options are a table, {video = true}, not " .. kind_of(options))
    end
    done("calls.dial", { number = to(n, "calls.dial"), video = options ~= nil and options.video == true }, result_)
  end

  function calls.add(n, result_) done("calls.add", { number = to(n, "calls.add") }, result_) end

  function calls.cameras(front, rear, result_)
    done("calls.cameras", { front = flag(front, "calls.cameras"), rear = flag(rear, "calls.cameras") }, result_)
  end

  local settings = { get = query("settings", "settings"), blocked = query("blocked", "settings") }

  function settings.set(key_, value, result_)
    if type(key_) ~= "string" then blame("settings.set: the key is text, not " .. kind_of(key_)) end
    if type(value) ~= "boolean" and type(value) ~= "string" then
      blame("settings.set: the value is true, false or text, not " .. kind_of(value))
    end
    done("settings.set", { key = key_, value = value }, result_)
  end

  function settings.block(who, result_)
    if type(who) == "string" then
      done("settings.block", { player = player(who, "settings.block") }, result_)
    else
      done("settings.block", { number = to(who, "settings.block") }, result_)
    end
  end

  function settings.unblock(who, result_)
    done("settings.unblock", { player = player(who, "settings.unblock") }, result_)
  end

  local apps = { list = query("installed", "apps"), battery = query("battery", "apps") }

  function apps.allow(app, use, on, result_)
    if type(use) ~= "string" then blame("apps.allow: the use is text, not " .. kind_of(use)) end
    done("apps.allow", { id = app_id(app, "apps.allow"), use = use, on = flag(on, "apps.allow") }, result_)
  end

  function apps.background(app, on, result_)
    done("apps.background", { id = app_id(app, "apps.background"), on = flag(on, "apps.background") }, result_)
  end

  function apps.uninstall(app, result_) done("apps.uninstall", { id = app_id(app, "apps.uninstall") }, result_) end

  function apps.log(app)
    app_id(app, "apps.log")
    local logs, why = section("logs", "apps")
    if logs == nil then return nil, why end
    if logs[app] == nil then return nil, "no_such_app" end
    return copy(logs[app])
  end

  local store = {}

  function store.query(tab, find, page, result_)
    act("store.query")
    if not TABS[tab] then blame("store.query: the tab is \"popular\", \"new\" or \"installed\", not " .. kind_of(tab)) end
    local n = tointeger(page)
    if not n or n < 0 then blame("store.query: the page is a whole number from 0, not " .. kind_of(page)) end
    find = text(find)
    if find ~= nil and type(find) ~= "string" then blame("store.query: the text is text, not " .. kind_of(find)) end
    effect({ effect = "store.query", tab = tab, text = find or "", page = n,
      result = result(result_, "store.query", true) })
  end

  function store.install(app, result_) done("store.install", { id = app_id(app, "store.install") }, result_) end

  function store.report(app, why, result_)
    why = text(why)
    if why ~= nil and type(why) ~= "string" then blame("store.report: why is text, not " .. kind_of(why)) end
    done("store.report", { id = app_id(app, "store.report"), why = (why or ""):sub(1, 256) }, result_)
  end

  -- endregion

  -- region me (docs/app-api.md §6.6): online() answers from the snapshot, the rest are effects, whose results come back
  -- as messages. The host checks them again.

  local me = {}
  local MAX_WHAT, MAX_ID, MAX_SEARCH, MAX_PER_PAGE = 256, 64, 64, 64
  local QUERY = { kind = true, search = true, craftable = true, sort = true, page = true, per_page = true }

  function me.online()
    local s, why = section("me", "me")
    if s == nil then return false, why end
    if s.network then return true, s.network end
    return false, s.reason
  end

  local function what_(v, what)
    if type(v) ~= "string" or #v == 0 or #v > MAX_WHAT then
      blame(what .. ": what is an entry's key or an id, text of 1 to " .. MAX_WHAT .. " characters, not " .. kind_of(v))
    end
    return v
  end

  local function id_(v, what, name)
    if type(v) ~= "string" or #v == 0 or #v > MAX_ID then
      blame(what .. ": " .. name .. " is an id, text of 1 to " .. MAX_ID .. " characters, not " .. kind_of(v))
    end
    return v
  end

  local function whole(v, from)
    local n = tointeger(v)
    if n and n >= from then return n end
  end

  -- The query's fields, those given, as the host reads them.
  local function query_(q)
    if q == nil then return {} end
    if type(q) ~= "table" then blame("me.items: a query is a table, not " .. kind_of(q)) end
    local out = {}
    for field in pairs(q) do
      if not QUERY[field] then blame("me.items: a query has no field " .. tostring(field)) end
    end
    if q.kind ~= nil and q.kind ~= "item" and q.kind ~= "fluid" then
      blame("me.items: kind is \"item\" or \"fluid\", not " .. kind_of(q.kind))
    end
    local search = text(q.search)
    if search ~= nil and (type(search) ~= "string" or #search > MAX_SEARCH) then
      blame("me.items: search is text of up to " .. MAX_SEARCH .. " characters, not " .. kind_of(q.search))
    end
    if q.craftable ~= nil and type(q.craftable) ~= "boolean" then
      blame("me.items: craftable is true or false, not " .. kind_of(q.craftable))
    end
    if q.sort ~= nil and q.sort ~= "amount" and q.sort ~= "name" then
      blame("me.items: sort is \"amount\" or \"name\", not " .. kind_of(q.sort))
    end
    local page = q.page ~= nil and whole(q.page, 0)
    if q.page ~= nil and not page then blame("me.items: page is a whole number from 0, not " .. kind_of(q.page)) end
    local per_page = q.per_page ~= nil and whole(q.per_page, 1)
    if q.per_page ~= nil and not (per_page and per_page <= MAX_PER_PAGE) then
      blame("me.items: per_page is 1 to " .. MAX_PER_PAGE .. ", not " .. kind_of(q.per_page))
    end
    out.kind, out.search, out.craftable, out.sort = q.kind, search, q.craftable, q.sort
    if page then out.page = page end
    if per_page then out.per_page = per_page end
    return out
  end

  -- An effect with its arguments and its result message, required or not.
  local function me_effect(what, record, result_, required)
    act(what)
    record.effect = what
    record.result = result(result_, what, required)
    effect(record)
  end

  function me.items(q, result_)
    act("me.items")
    me_effect("me.items", { query = query_(q) }, result_, true)
  end

  function me.find(v, result_)
    act("me.find")
    me_effect("me.find", { what = what_(v, "me.find") }, result_, true)
  end

  function me.status(result_) me_effect("me.status", {}, result_, true) end

  function me.plan(v, amount, result_)
    act("me.plan")
    local n = whole(amount, 1)
    if not n then blame("me.plan: the amount is a whole number from 1, not " .. kind_of(amount)) end
    me_effect("me.plan", { what = what_(v, "me.plan"), amount = n }, result_, true)
  end

  function me.craft(plan, result_)
    act("me.craft")
    if type(plan) == "table" then plan = plan.id end
    me_effect("me.craft", { plan = id_(plan, "me.craft", "the plan") }, result_, true)
  end

  function me.jobs(result_) me_effect("me.jobs", {}, result_, true) end

  function me.cancel(job, result_)
    act("me.cancel")
    me_effect("me.cancel", { job = id_(job, "me.cancel", "the job") }, result_, false)
  end

  -- The app's watches as this round's handlers left them: the snapshot's, and what they did since. Nil while it may
  -- not use me, which the host answers.
  local watched = {}

  local function watches()
    local s = k.snapshot()
    if not s.apps[id].uses.me or s.me == nil then return nil end
    if watched.snapshot ~= s then
      local w = s.apps[id].watches or {}
      local keys = {}
      for key in pairs(w.keys or {}) do keys[key] = true end
      watched = { snapshot = s, count = w.count or 0, keys = keys, most = s.me.watches }
    end
    return watched
  end

  function me.watch(v, limit, msg, key_)
    act("me.watch")
    local record = { effect = "me.watch", what = what_(v, "me.watch") }
    local below, above = type(limit) == "table" and whole(limit.below, 0), type(limit) == "table" and whole(limit.above, 0)
    local fields = 0
    if type(limit) == "table" then for _ in pairs(limit) do fields = fields + 1 end end
    if fields ~= 1 or not (below or above) then
      blame("me.watch: the limit is {below = n} or {above = n}, n a whole number from 0, not " .. kind_of(limit))
    end
    record.limit = below and { below = below } or { above = above }
    record.msg = serial.raw(serial.encode(own(msg, "me.watch")))
    record.key = key(key_, "me.watch", true)
    local w = watches()
    if w and not (record.key and w.keys[record.key]) then
      if w.count >= w.most then
        blame("me.watch: an app may have " .. w.most .. " watches, and this one is past them")
      end
      w.count = w.count + 1
      if record.key then w.keys[record.key] = true end
    end
    effect(record)
  end

  function me.unwatch(key_)
    act("me.unwatch")
    key(key_, "me.unwatch")
    local w = watches()
    if w and w.keys[key_] then w.keys[key_], w.count = nil, w.count - 1 end
    effect({ effect = "me.unwatch", key = key_ })
  end

  -- endregion

  -- region mod

  local mod = {}

  function mod.call(name, value, result_)
    act("mod.call")
    if type(name) ~= "string" or not name:find("^[%w_]+%.[%w_.]+$") then
      blame("mod.call: '" .. tostring(name) .. "' isn't a service name, like examplemod.reactor")
    end
    effect({ effect = "mod.call", name = name, data = data(value, "mod.call"), result = result(result_, "mod.call") })
  end

  -- endregion

  return { net = net, phone = phone, timer = timer, log = log, print = log.info, me = me, mod = mod,
    contacts = contacts, history = history, calls = calls, settings = settings, apps = apps, store = store }
end

return api
