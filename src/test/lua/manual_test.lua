-- BeCom's manual (assets/becom/man) names every function an app calls, on its namespace's page.
local check = require("check")
local blame = check.load("lib/blame.lua")
local serial = check.load("lib/serial.lua")
local handlers = check.load("lib/handlers.lua", nil, blame)
local storage = check.load("lib/storage.lua", nil, blame, serial)
local api = check.load("lib/api.lua", nil, blame, serial, handlers)
local eq = check.eq

-- The system uses' services share a page; every other namespace has its own.
local PAGE = { contacts = "system", history = "system", calls = "system", settings = "system", apps = "system",
  store = "system" }

local function page(name)
  local file = assert(io.open(check.os .. "../../man/" .. name .. ".txt", "rb"))
  local text = file:read("a")
  file:close()
  return text
end

local tests = {}

function tests.every_function_an_app_calls_is_on_its_page()
  local globals = api.new("notes", {})
  globals.storage = storage.new({}).api("notes")
  local missing = {}
  for namespace, functions in pairs(globals) do
    if type(functions) == "table" then
      local text = page(PAGE[namespace] or namespace)
      for name in pairs(functions) do
        local call = namespace .. "." .. name
        if not text:find(call .. "(", 1, true) then missing[#missing + 1] = call end
      end
    end
  end
  table.sort(missing)
  eq({}, missing)
end

return tests
