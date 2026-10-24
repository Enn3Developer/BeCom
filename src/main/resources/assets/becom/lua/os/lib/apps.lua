-- Loading an app (docs/app-api.md §3.1): its package runs in an environment of its own, main.lua first, and every
-- module main.lua requires, transitively, before app.start. All of an app's files share that environment, and each
-- chunk is named "<id>/<path>", so tracebacks name the file. Handlers, view and hud are defined only while loading;
-- after it, require only returns what's loaded, and the sources are let go.
local blame, state = ...
local apps = {}

local type, pairs, ipairs, tostring, setmetatable, concat, load = type, pairs, ipairs, tostring, setmetatable,
  table.concat, load

local function copy(lib)
  if type(lib) ~= "table" then return nil end
  local out = {}
  for k, v in pairs(lib) do out[k] = v end
  return out
end

-- Lua's own, for every app a copy of its own: nothing an app does to its globals reaches the OS or another app.
local BASE = { "assert", "error", "ipairs", "next", "pairs", "pcall", "xpcall", "rawequal", "rawget", "rawlen",
  "rawset", "select", "setmetatable", "getmetatable", "tonumber", "tostring", "type", "checkArg", "_VERSION" }
local LIBS = { "string", "table", "math", "utf8", "unicode", "coroutine" }

local function sandbox()
  local env = {}
  for _, name in ipairs(BASE) do env[name] = _ENV[name] end
  for _, name in ipairs(LIBS) do env[name] = copy(_ENV[name]) end
  env.os = { clock = os.clock, date = os.date, difftime = os.difftime, time = os.time }
  env.debug = { traceback = debug.traceback }
  -- Text only, and in the app's environment unless it names another.
  env.load = function(chunk, name, _, e) return load(chunk, name, "t", e or env) end
  env._G = env
  return env
end

-- Module names: up to 3 words of [a-z0-9_], dotted; "ui.compose" is ui/compose.lua.
local function module_path(name)
  if type(name) ~= "string" then return nil end
  local depth = 0
  for segment in (name .. "."):gmatch("(.-)%.") do
    depth = depth + 1
    if not segment:find("^[a-z0-9_]+$") then return nil end
  end
  if depth > 3 then return nil end
  return name:gsub("%.", "/") .. ".lua"
end

--- Loads app id from its files, {[path] = source}. globals are the app's own (net, phone, ui...), on top of Lua's
--- libraries; reg is its handler trees (lib/handlers.lua). Returns {object = the app table, surfaces = {view, hud},
--- used = files that ran, files = files there are}. Throws what the app's code threw.
function apps.load(id, files, globals, reg)
  local env = sandbox()
  for name, value in pairs(globals) do env[name] = value end
  local object
  local surfaces, where = {}, {}
  local open = true
  local cache, stack, ran = {}, { "main" }, {}

  local function make(manifest)
    local fields = { manifest = state.readonly("the manifest is read-only")(manifest), on = reg.on,
      inbox = reg.inbox }
    return setmetatable({}, {
      __index = function(_, k)
        local v = fields[k]
        if v ~= nil then return v end
        if k == "view" or k == "hud" then return surfaces[k] end
        blame("app has no field '" .. tostring(k) .. "'")
      end,
      __newindex = function(_, k, f)
        if k ~= "view" and k ~= "hud" then
          if fields[k] ~= nil then blame("app." .. k .. " is the system's: it can't be replaced") end
          blame("app has no field '" .. tostring(k) .. "'")
        end
        if not open then blame("app." .. k .. " is defined while the app loads") end
        if type(f) ~= "function" then blame("app." .. k .. " is a function") end
        if surfaces[k] then blame("app." .. k .. " is defined twice: " .. where[k] .. " and " .. reg.file) end
        surfaces[k], where[k] = f, reg.file
      end,
      __metatable = "app",
    })
  end

  env.becom = {
    app = function(manifest)
      if reg.file ~= "main.lua" then blame("only main.lua may call becom.app") end
      if object then blame("becom.app is called once, at the top of main.lua") end
      if type(manifest) ~= "table" or manifest.id ~= id then
        blame("becom.app: this is " .. id .. "'s main.lua, not " .. tostring(type(manifest) == "table" and manifest.id))
      end
      object = make(manifest)
      return object
    end,
  }

  local function run(path, ...)
    local chunk, why = load(files[path], "=" .. id .. "/" .. path, "t", env)
    if not chunk then error(why, 0) end
    local before = reg.file
    reg.file = path
    ran[path] = true
    local result = chunk(...)
    reg.file = before
    return result
  end

  function env.require(name)
    local path = module_path(name)
    if not path then blame("require: '" .. tostring(name) .. "' isn't a module name, like ui.compose") end
    local cached = cache[name]
    if cached ~= nil then return cached end
    if not open then blame("require at load time: " .. name) end
    for i, loading in ipairs(stack) do
      if loading == name then blame("require cycle: " .. concat(stack, " → ", i) .. " → " .. name) end
    end
    if files[path] == nil then blame("require: there's no " .. path .. " in " .. id) end
    stack[#stack + 1] = name
    local result = run(path, object, name)
    stack[#stack] = nil
    if result == nil then result = true end
    cache[name] = result
    return result
  end

  if files["main.lua"] == nil then error(id .. " has no main.lua", 0) end
  local result = run("main.lua")
  if not object then error(id .. "/main.lua must start with becom.app { ... }", 0) end
  if result ~= object then error(id .. "/main.lua must end with return app", 0) end
  open = false
  reg.open = false
  local used, total = 0, 0
  for path in pairs(files) do
    total = total + 1
    if ran[path] then used = used + 1 end
  end
  files = nil
  return { object = object, surfaces = surfaces, used = used, files = total }
end

return apps
