-- becom: talk to BeCom from a computer with a BeCom Card.
--   becom number                          this computer's number and signal
--   becom install <dir|file> <number>     offer an app to a phone; its holder accepts or declines
--   becom publish <dir|file>              publish an app to the App Store; you confirm on your phone
--   becom send <number> <app> <text>      send data to an app on a phone, or to a computer
--   becom listen                          print data as it arrives, until Ctrl+C
-- An app is a folder with a main.lua and the files it requires, or one .lua file.
local component = require("component")
local event = require("event")
local filesystem = require("filesystem")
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

if command == "number" then
  print("Number " .. tostring(becom.number()) .. ", signal " .. becom.signal())
elseif command == "install" and args[2] and tonumber(args[3]) then
  local app = read(args[2])
  local ok, reason = becom.install(tonumber(args[3]), app)
  if not ok then
    io.stderr:write("Can't offer it: " .. tostring(reason) .. "\n")
    return 1
  end
  local bytes, count = size(app)
  print(bytes .. " bytes" .. (count and (" in " .. count .. " files") or "") .. ". Asking phone " .. args[3] .. "...")
  local _, number, result = event.pull(70, "becom_install")
  print(result and ("Phone " .. tostring(number) .. ": " .. result) or "No answer.")
elseif command == "publish" and args[2] then
  local ok, reason = becom.publish(read(args[2]))
  if not ok then
    io.stderr:write("Can't publish it: " .. tostring(reason) .. "\n")
    return 1
  end
  print("Asking you on your phone...")
  local _, _, result = event.pull(70, "becom_publish")
  print(result and ("App Store: " .. tostring(result)) or "No answer.")
elseif command == "send" and tonumber(args[2]) and args[3] and args[4] then
  local ok, reason = becom.send(tonumber(args[2]), args[3], table.concat(args, " ", 4))
  print(ok and "Sent." or ("Not sent: " .. tostring(reason)))
elseif command == "listen" then
  print("Listening. Ctrl+C stops.")
  while true do
    local name, from, app, data = event.pullMultiple("becom_message", "interrupted")
    if name == "interrupted" then break end
    print(string.format("%s [%s]: %s", tostring(from), tostring(app), tostring(data)))
  end
else
  print("Usage:")
  print("  becom number")
  print("  becom install <folder|file> <phone number>")
  print("  becom publish <folder|file>")
  print("  becom send <number> <app> <text>")
  print("  becom listen")
end
