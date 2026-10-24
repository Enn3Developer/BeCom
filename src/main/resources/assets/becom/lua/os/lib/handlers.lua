-- An app's handlers (docs/app-api.md §4): three trees, on, inbox.phone and inbox.remote, each a flat map from a
-- message's path to its handler, reached through namespace proxies so that `function on.notes.add(state, msg)` defines
-- "notes.add" without on.notes being declared first. Handlers are defined only while the app loads; a duplicate, a
-- bad name or a system message that doesn't exist throws there, at the line that defined it. Calling a namespace calls
-- its handler: on.notes.add(state, msg) runs it from another.
local blame = ...
local handlers = {}

local type, tostring, setmetatable, pairs = type, tostring, setmetatable, pairs

-- Message names: dotted words of [a-z0-9_], at most 64 characters (AppTree's rule, which the host applies too).
local MAX_NAME = 64
local SEGMENT = "^[a-z0-9_]+$"

--- Why an app may not use type as one of its own messages (a widget's, a result's, a timer's), or nil when it may.
--- system is the host's system messages by namespace: their namespaces are the system's.
function handlers.bad(type_, system)
  if type(type_) ~= "string" or #type_ > MAX_NAME or not type_:find("^[a-z0-9_]+%.[a-z0-9_.]+$")
    or type_:find("%.%.") or type_:find("%.$") then
    return "'" .. tostring(type_) .. "' isn't a message name: dotted words, like notes.add"
  end
  local namespace = type_:match("^[^.]+")
  if system[namespace] then return "'" .. type_ .. "' is in the system's " .. namespace .. " namespace" end
end

local TREES = { on = "on", phone = "inbox.phone", remote = "inbox.remote" }

--- The handler trees of app id. system: the host's system messages, {[namespace] = {[name] = true}}.
function handlers.new(id, system)
  local reg = { open = true, file = "main.lua" }
  local defined = { on = {}, phone = {}, remote = {} }
  local where = { on = {}, phone = {}, remote = {} }

  -- The message a definition at path makes, and why it can't be one.
  local function check(tree, path)
    if tree == "on" then
      local namespace, rest = path:match("^([^.]+)%.(.+)$")
      if not namespace then return "'" .. path .. "' isn't a message name: dotted words, like notes.add" end
      local names = system[namespace]
      if names then
        if not names[rest] then return namespace .. " has no message '" .. rest .. "'" end
        return nil
      end
      if #path > MAX_NAME then return "'" .. path .. "' is longer than " .. MAX_NAME .. " characters" end
      return nil
    end
    if #id + 1 + #path > MAX_NAME then return "'" .. id .. "." .. path .. "' is longer than " .. MAX_NAME .. " characters" end
  end

  local function namespace(tree, path)
    local children = {}
    local proxy = {}
    local function name(k)
      return TREES[tree] .. "." .. (path == "" and k or path .. "." .. k)
    end
    setmetatable(proxy, {
      __index = function(_, k)
        if type(k) ~= "string" or not k:find(SEGMENT) then
          blame("'" .. tostring(k) .. "' isn't a message name: dotted words, like notes.add")
        end
        local child = children[k]
        if not child then
          child = namespace(tree, path == "" and k or path .. "." .. k)
          children[k] = child
        end
        return child
      end,
      __newindex = function(_, k, f)
        if type(k) ~= "string" or not k:find(SEGMENT) then
          blame("'" .. tostring(k) .. "' isn't a message name: dotted words, like notes.add")
        end
        local full = path == "" and k or path .. "." .. k
        if not reg.open then blame("handlers are defined while the app loads: " .. name(k)) end
        if type(f) ~= "function" then blame(name(k) .. " is a handler: a function") end
        local why = check(tree, full)
        if why then blame(why) end
        if defined[tree][full] then
          blame(name(k) .. " is defined twice: " .. where[tree][full] .. " and " .. reg.file)
        end
        defined[tree][full] = f
        where[tree][full] = reg.file
      end,
      __call = function(_, ...)
        local f = path ~= "" and defined[tree][path]
        if not f then blame("there's no handler " .. TREES[tree] .. (path == "" and "" or "." .. path)) end
        return f(...)
      end,
      __metatable = "handlers",
    })
    return proxy
  end

  reg.on = namespace("on", "")
  local trees = { phone = namespace("phone", ""), remote = namespace("remote", "") }
  reg.inbox = setmetatable({}, {
    __index = function(_, k)
      local tree = trees[k]
      if not tree then blame("inbox has no tree '" .. tostring(k) .. "'; use inbox.phone or inbox.remote") end
      return tree
    end,
    __newindex = function(_, k)
      if trees[k] then blame("inbox." .. k .. " is a tree: define handlers in it, like inbox." .. k .. ".set") end
      blame("inbox has no tree '" .. tostring(k) .. "'; use inbox.phone or inbox.remote")
    end,
    __metatable = "handlers",
  })

  --- The handler for message type in tree ("on", "phone" or "remote"), or nil. In the inbox trees the first segment
  --- names the app the message is for, and the rest is the path.
  function reg.find(tree, type_)
    if tree ~= "on" then type_ = type_:match("^[^.]+%.(.+)$") end
    return type_ and defined[tree][type_]
  end

  --- Whether the app handles type, one of its own messages.
  function reg.handles(type_)
    return defined.on[type_] ~= nil
  end

  return reg
end

--- The host's system messages, {[namespace] = {names...}}, as sets.
function handlers.system(lists)
  local out = {}
  for namespace, names in pairs(lists) do
    local set = {}
    for _, n in pairs(names) do set[n] = true end
    out[namespace] = set
  end
  return out
end

return handlers
