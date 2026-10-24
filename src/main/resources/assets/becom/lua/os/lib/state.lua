-- An app's state (docs/app-api.md §4.1): the read-only view its handlers and view get, and the writable handle
-- state.write() returns, which sets the app's dirty flag and expires when the handler that took it returns. Both are
-- proxies over the app's real table, which only holds plain data: nil, booleans, numbers, strings and tables of those.
-- Lua 5.3's table library goes through metamethods, so table.insert on a view throws as an assignment does, and ipairs,
-- # and table.concat see through. rawset on a proxy is the one hole.
local blame = ...
local state = {}

local type, next, pairs, rawequal, getmetatable, setmetatable, tostring = type, next, pairs, rawequal, getmetatable,
  setmetatable, tostring
local mtype = math.type

-- What every view and handle shows: proxy -> real table. Weak, so a proxy nobody holds goes.
local real = setmetatable({}, { __mode = "k" })

--- The table a view or handle shows, or t itself: what the serializer writes in a proxy's place.
function state.unwrap(t)
  return real[t] or t
end

local KEY_TYPES = { boolean = true, number = true, string = true }

-- Why v can't go into the table target, or nil when it can. A proxy anywhere in v is replaced by the table it shows,
-- so state never holds a proxy; v must not reach target, as that would make the state hold itself.
local function plain(v, target, path)
  local t = type(v)
  if t ~= "table" then
    if t == "nil" or t == "boolean" or t == "number" or t == "string" then return nil, v end
    return "a " .. t .. " can't be in state: only plain data can"
  end
  v = real[v] or v
  if getmetatable(v) ~= nil then return "a table with a metatable can't be in state: only plain data can" end
  if rawequal(v, target) or path[v] then return "a table that holds itself can't be in state" end
  path[v] = true
  for k, x in next, v do
    if not KEY_TYPES[type(k)] then return "a " .. type(k) .. " can't be a key in state" end
    local why, y = plain(x, target, path)
    if why then return why end
    if not rawequal(x, y) then v[k] = y end
  end
  path[v] = nil
  return nil, v
end

local function key(k)
  if not KEY_TYPES[type(k)] then return "a " .. type(k) .. " can't be a key in state" end
  if k ~= k then return "NaN can't be a key in state" end
end

--- A maker of read-only views: each table shown through one view, so views of the same table are equal; writes throw
--- message. extra(t, k), when given, answers a read before the table does (the state's write).
function state.readonly(message, extra)
  local cache = setmetatable({}, { __mode = "k" })
  local view
  local mt = {
    __index = function(v, k)
      if extra then
        local x = extra(real[v], k)
        if x ~= nil then return x end
      end
      local x = real[v][k]
      if type(x) == "table" then return view(x) end
      return x
    end,
    __newindex = function() blame(message) end,
    __len = function(v) return #real[v] end,
    __pairs = function(v)
      local t = real[v]
      return function(_, k)
        local nk, nx = next(t, k)
        if type(nx) == "table" then nx = view(nx) end
        return nk, nx
      end, v, nil
    end,
    __metatable = "read-only",
  }
  view = function(t)
    local v = cache[t]
    if not v then
      v = setmetatable({}, mt)
      real[v] = t
      cache[t] = v
    end
    return v
  end
  return view
end

--- One app's state, starting as {}. begin() and finish() bracket each handler, view and hud: writable says whether
--- state.write() works in it.
function state.new()
  local space = { dirty = false }
  local root = {}
  local generation = 0
  local writable = false
  local handles = {}
  local born = setmetatable({}, { __mode = "k" })

  local handle
  local function live(h)
    if born[h] ~= generation then blame("stale write handle") end
    return real[h]
  end
  local hmt = {
    __index = function(h, k)
      local x = live(h)[k]
      if type(x) == "table" then return handle(x) end
      return x
    end,
    __newindex = function(h, k, v)
      local t = live(h)
      local why = key(k)
      if not why and rawequal(t, root) and k == "write" then
        why = "write is reserved: state.write() is how a handler changes state"
      end
      if not why then why, v = plain(v, t, {}) end
      if why then blame(why) end
      t[k] = v
    end,
    __len = function(h) return #live(h) end,
    __pairs = function(h)
      local t = live(h)
      return function(_, k)
        local nk, nx = next(t, k)
        if type(nx) == "table" then nx = handle(nx) end
        return nk, nx
      end, h, nil
    end,
    __metatable = "state",
  }
  handle = function(t)
    local h = handles[t]
    if not h then
      h = setmetatable({}, hmt)
      real[h] = t
      born[h] = generation
      handles[t] = h
    end
    return h
  end

  local function write()
    if not writable then blame("state.write() works only in handlers: view and hud draw state, they don't change it") end
    space.dirty = true
    return handle(root)
  end

  local view = state.readonly("state is read-only; use state.write()", function(t, k)
    if k == "write" and rawequal(t, root) then return write end
  end)
  space.view = view(root)

  function space.begin(handler)
    generation = generation + 1
    handles = {}
    writable = handler
  end

  function space.finish()
    generation = generation + 1
    handles = {}
    writable = false
  end

  return space
end

return state
