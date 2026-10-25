-- The conformance suite (docs/app-api.md §14.2, step 4), BeCom OS's half: the same scenario, run against a Lua app
-- here and its Java twin by the JVM's ConformanceTest, must produce identical trees, messages, acks and logs.
-- conformance/rounds.lua is what the Java twin was handed and did, kept fresh by ConformanceTest.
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

local recorded = require("conformance.rounds")
local file = assert(io.open(assert(package.searchpath("conformance.parity", package.path)), "rb"))
local PARITY = file:read("a")
file:close()

-- What an app did, of an outbox, as ConformanceTest compares it: a crash's trace is each language's own.
local THE_APPS = { "views", "huds", "effects", "logs", "verdicts", "crashes", "consumed" }
local function did(outbox)
  local out = {}
  for _, part in ipairs(THE_APPS) do out[part] = outbox[part] end
  for _, crash in ipairs(out.crashes or {}) do crash.trace = nil end
  return out
end

local tests = {}

function tests.a_lua_app_does_in_every_round_what_its_java_twin_did()
  local phone = kernel.new({
    widgets = recorded.widgets,
    system = recorded.system,
    source = function() return { ["main.lua"] = PARITY } end,
    store = storage.new(require("fakes").disk()),
    memory = function() return 1000, 1000 end,
    uptime = function() return 0 end,
  })
  local java, lua = {}, {}
  for i, round in ipairs(recorded.rounds) do
    phone.round({ snapshot = round.snapshot, messages = round.messages })
    java[i], lua[i] = round.did, did(serial.decode(serial.encode(phone.take(), state.unwrap)))
  end
  check.eq(java, lua)
end

return tests
