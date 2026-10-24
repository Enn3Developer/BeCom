-- BeCom OS booted whole (becom_os.lua), as the EEPROM boots it: its files read off the system disk, its rounds traded
-- with a host that answers from a script, in a machine of fakes.
local check = require("check")
local serial = check.load("lib/serial.lua")
local eq = check.eq

local NOTES = [[
local app = becom.app { api = 1, id = "notes", name = "Notes" }
function app.on.app.start(state, msg) state.write().reason = msg.reason end
function app.view(state) return { ui.text { text = "started for " .. state.reason } } end
return app
]]

local SCHEMA = serial.encode({
  widgets = { text = { fields = { key = "key", text = "text" }, required = { "text" }, children = false } },
  system = { app = { "start", "open", "close" } },
})

local STOP = {}

-- Boots BeCom OS; inboxes are what the host answers its rounds with, in turn. Returns the outboxes it sent, decoded.
local function boot(inboxes)
  local sent = {}
  local handles = {}
  local becom = {
    ready = function() return SCHEMA end,
    round = function(bytes)
      sent[#sent + 1] = serial.decode(bytes)
      return serial.encode(inboxes[#sent] or { snapshot = inboxes[#inboxes].snapshot, messages = {} })
    end,
    source = function(id) return id == "notes" and { ["main.lua"] = NOTES } or nil end,
  }
  local storage = require("fakes").disk()
  local addresses = { becom = { "becom-1" }, filesystem = { "system-disk", "storage-1" } }
  local proxies = { ["becom-1"] = becom, ["storage-1"] = storage }
  local env = setmetatable({}, { __index = _G })
  env.component = {
    list = function(kind)
      local i = 0
      return function()
        i = i + 1
        return addresses[kind][i]
      end
    end,
    proxy = function(address) return proxies[address] end,
    invoke = function(address, method, a, b)
      assert(address == "system-disk", "only the system disk is invoked")
      if method == "open" then
        local file = assert(io.open(check.os .. a:sub(2), "rb"))
        handles[#handles + 1] = { data = file:read("a"), done = false }
        file:close()
        return #handles
      elseif method == "read" then
        local handle = handles[a]
        if handle.done then return nil end
        handle.done = true
        return handle.data
      elseif method == "close" then
        handles[a] = nil
      end
    end,
  }
  env.computer = {
    tmpAddress = function() return nil end,
    freeMemory = function() return 1000 end,
    totalMemory = function() return 1000 end,
    uptime = function() return 0 end,
    pullSignal = function() error(STOP) end,
  }
  local ok, why = pcall(check.load, "becom_os.lua", env, "system-disk")
  assert(not ok and why == STOP, tostring(why))
  return sent
end

local tests = {}

function tests.it_rounds_until_the_host_has_nothing_more_and_draws_the_app_opened()
  local snapshot = { number = 1, time = 0, signal = { level = 4, name = "max" }, rooted = false, foreground = "notes",
    limits = { message = 4096, text = 256 }, storage = { capacity = 4096, apps = 0 },
    apps = { notes = { seq = 1, start = "install", uses = {}, notices = {} } } }
  local sent = boot({ { snapshot = snapshot, messages = { { app = "notes", tree = "on", msg = { type = "app.open" } } } } })
  eq({ 2, { { type = "text", text = "started for install" } }, { "notes" } }, { #sent, sent[2].views.notes, sent[2].started })
end

function tests.its_first_round_says_nothing()
  local snapshot = { number = 1, time = 0, signal = { level = 4, name = "max" }, rooted = false,
    limits = { message = 4096, text = 256 }, storage = { capacity = 4096, apps = 0 }, apps = {} }
  local sent = boot({ { snapshot = snapshot, messages = {} } })
  eq({ views = {}, huds = {}, effects = {}, logs = {}, crashes = {}, verdicts = {}, evicted = {}, started = {},
    loaded = {} }, sent[1])
end

return tests
