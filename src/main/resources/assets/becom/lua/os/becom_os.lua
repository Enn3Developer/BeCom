-- BeCom OS: runs a phone's Lua apps, a round at a time (docs/app-api.md §10.1). The EEPROM boots it from the phone's
-- read-only system disk, and hands over that disk's address. This file is only the machine's side: it loads the OS's
-- libraries, then trades outboxes for inboxes with the host through becom.round whenever there's something to say or
-- the host rings becom_wake, and fires the on-screen app's timer.every timers in between. lib/kernel.lua does the rest.
local disk = ...
local invoke = component.invoke

-- One of the OS's files, run with args. Its chunk is named "BeComOS/<path>", which apps' errors look past.
local function include(path, ...)
  local handle = assert(invoke(disk, "open", "/" .. path))
  local chunks = {}
  while true do
    local data = invoke(disk, "read", handle, math.huge)
    if not data then break end
    chunks[#chunks + 1] = data
  end
  invoke(disk, "close", handle)
  return assert(load(table.concat(chunks), "=BeComOS/" .. path, "t", _ENV))(...)
end

local blame = include("lib/blame.lua")
local serial = include("lib/serial.lua")
local state = include("lib/state.lua", blame)
local handlers = include("lib/handlers.lua", blame)
local ui = include("lib/ui.lua", blame)
local storage = include("lib/storage.lua", blame, serial)
local api = include("lib/api.lua", blame, serial, handlers)
local apps = include("lib/apps.lua", blame, state)
local kernel = include("lib/kernel.lua", serial, state, handlers, ui, api, apps)

local becom = component.proxy(component.list("becom")())
local files
for address in component.list("filesystem") do
  if address ~= disk and address ~= computer.tmpAddress() then
    files = component.proxy(address)
    break
  end
end
if not files then error("BeCom OS has no storage", 0) end

local schema = serial.decode(becom.ready())
local run = kernel.new({
  widgets = schema.widgets,
  system = schema.system,
  source = becom.source,
  store = storage.new(files),
  memory = function() return computer.freeMemory(), computer.totalMemory() end,
  uptime = computer.uptime,
})

while true do
  run.round(serial.decode(becom.round(serial.encode(run.take(), state.unwrap))))
  while not run.busy() do
    local due = run.next()
    local signal = computer.pullSignal(due and math.max(0, due - computer.uptime()) or math.huge)
    if signal == "becom_wake" then break end
    run.fire(computer.uptime())
  end
end
