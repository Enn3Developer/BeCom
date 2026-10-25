-- becom: talk to BeCom from a computer with a BeCom Card (docs/app-api.md §11).
--   becom number                          this computer's number and signal
--   becom install <dir|file> <number>     offer a Lua app to a phone; its holder accepts or declines
--   becom publish <dir|file>              publish a Lua app to the App Store; you confirm on your phone
--   becom send <number> <app.path> <text> send to an app, or to a computer, and wait for its verdict
--   becom listen                          print messages as they arrive, until Ctrl+C
--   becom root <number>                   root a phone, which wipes it; its owner confirms on it
--   becom unroot <number>                 unroot a phone, which wipes it; its owner confirms on it
--   becom root install <app id> <number>  install a mod's app on a rooted phone; its owner confirms on it
--   becom man [page]                      BeCom's manual, from the card: its pages, or one of them
-- An app is a folder with a main.lua and the files it requires, or one .lua file.
local component = require("component")
local event = require("event")
local filesystem = require("filesystem")
local serialization = require("serialization")
local shell = require("shell")

if not component.isAvailable("becom") then
  io.stderr:write("No BeCom Card in this computer.\n")
  return 1
end
local becom = component.becom
local args = shell.parse(...)
local command = args[1]

local function fail(message)
  io.stderr:write(message .. "\n")
  os.exit(1)
end

-- A refusal as the card gave it: its reason code, and for invalid what's wrong.
local function refused(what, reason, detail)
  fail(what .. ": " .. tostring(reason) .. (detail and (" (" .. tostring(detail) .. ")") or ""))
end

local function readFile(path)
  local file, reason = io.open(path, "r")
  if not file then fail(tostring(reason)) end
  local source = file:read("*a")
  file:close()
  return source
end

-- Every .lua file under dir, by its path in the package: "main.lua", "ui/compose.lua".
local function readDir(dir, prefix, files)
  for name in filesystem.list(dir) do
    local path = filesystem.concat(dir, name)
    if name:sub(-1) == "/" then
      readDir(path, prefix .. name, files)
    elseif name:sub(-4) == ".lua" then
      files[prefix .. name] = readFile(path)
    else
      fail("Only .lua files go in an app: " .. prefix .. name)
    end
  end
  return files
end

-- A folder is a package; one file is a one-file app.
local function read(path)
  path = shell.resolve(path)
  if not filesystem.exists(path) then fail("No such file or folder: " .. path) end
  if not filesystem.isDirectory(path) then return readFile(path) end
  local files = readDir(path, "", {})
  if not files["main.lua"] then fail("No main.lua in " .. path) end
  return files
end

local function size(app)
  if type(app) == "string" then return #app end
  local bytes, count = 0, 0
  for _, source in pairs(app) do
    bytes, count = bytes + #source, count + 1
  end
  return bytes, count
end

-- Waits for signal name about request: what it says after the request id, or nothing on Ctrl+C.
local function answer(name, request)
  while true do
    local signal = table.pack(event.pullMultiple(name, "interrupted"))
    if signal[1] == "interrupted" then return end
    if signal[2] == request then return table.unpack(signal, 3, signal.n) end
  end
end

local function show(data)
  if type(data) == "table" then return serialization.serialize(data) end
  return tostring(data)
end

if command == "number" then
  local number, why = becom.number()
  local level, name = becom.signal()
  print((number and ("Number " .. number) or ("No number: " .. tostring(why))) .. ", signal " .. name .. " ("
    .. level .. "/4)" .. (becom.wired() and ", wired" or ""))
elseif command == "install" and args[2] and tonumber(args[3]) then
  local app = read(args[2])
  local request, reason, detail = becom.install(tonumber(args[3]), app)
  if not request then refused("Can't offer it", reason, detail) end
  local bytes, count = size(app)
  print(bytes .. " bytes" .. (count and (" in " .. count .. " files") or "") .. ". Asking phone " .. args[3] .. "...")
  local number, result, why = answer("becom_install", request)
  if not result then return end
  print("Phone " .. tostring(number) .. ": " .. result .. (why and (" (" .. tostring(why) .. ")") or ""))
elseif command == "publish" and args[2] then
  local request, reason, detail = becom.publish(read(args[2]))
  if not request then refused("Can't publish it", reason, detail) end
  print("Asking you on your phone...")
  local result, why = answer("becom_publish", request)
  if not result then return end
  print("App Store: " .. result .. (why and (" (" .. tostring(why) .. ")") or ""))
elseif command == "root" and args[2] == "install" and args[3] and tonumber(args[4]) then
  local request, reason, detail = becom.rootInstall(tonumber(args[4]), args[3])
  if not request then refused("Can't offer it", reason, detail) end
  print("Asking the owner of phone " .. args[4] .. "...")
  local number, result, why = answer("becom_install", request)
  if not result then return end
  print("Phone " .. tostring(number) .. ": " .. result .. (why and (" (" .. tostring(why) .. ")") or ""))
elseif (command == "root" or command == "unroot") and tonumber(args[2]) then
  local ask = command == "root" and becom.root or becom.unroot
  local request, reason, detail = ask(tonumber(args[2]))
  if not request then refused("Can't " .. command .. " it", reason, detail) end
  print("This wipes phone " .. args[2] .. ". Asking its owner...")
  local number, result = answer("becom_root", request)
  if not result then return end
  print("Phone " .. tostring(number) .. ": " .. result)
elseif command == "send" and tonumber(args[2]) and args[3] and args[4] then
  local request, reason, detail = becom.send(tonumber(args[2]), args[3], table.concat(args, " ", 4))
  if not request then refused("Not sent", reason, detail) end
  local ok, why = answer("becom_sent", request)
  if ok == nil then return end
  print(ok and "Delivered." or ("Not delivered: " .. tostring(why)))
elseif command == "man" then
  local text = becom.man(args[2])
  if not text then fail("No page " .. args[2] .. ". becom man lists them.") end
  -- Paged as OpenOS's man pages a file.
  local path = os.tmpname()
  local file = assert(io.open(path, "w"))
  file:write(text)
  file:close()
  os.execute((os.getenv("PAGER") or "less") .. " " .. path)
  filesystem.remove(path)
elseif command == "listen" then
  print("Listening. Ctrl+C stops.")
  while true do
    local name = event.pullMultiple("becom_message", "interrupted")
    if name == "interrupted" then break end
    -- Taking a message is its sender's ok.
    local message = becom.receive()
    while message do
      local from = message.from
      print(string.format("%s [%s] %s: %s", tostring(from.number), tostring(from.app or from.kind), message.type,
        show(message.data)))
      message = becom.receive()
    end
  end
else
  print("Usage:")
  print("  becom number")
  print("  becom install <folder|file> <phone number>")
  print("  becom publish <folder|file>")
  print("  becom send <number> <app.path> <text>")
  print("  becom listen")
  print("  becom root <phone number>")
  print("  becom unroot <phone number>")
  print("  becom root install <app id> <phone number>")
  print("  becom man [page]")
end
