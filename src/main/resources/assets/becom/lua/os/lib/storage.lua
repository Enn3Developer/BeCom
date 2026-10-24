-- Apps' files (docs/app-api.md §6.5): plain data under /data/<id>/<name> on the phone's own disk, which apps share
-- with each other and with the installed apps themselves. The OS keeps every app's file sizes, listed once and kept
-- up to date as it writes: OC's list, makeDirectory and remove each cost a tick, its reads and writes none. A file
-- weighs its bytes, as the host counts it; the disk itself is bigger than the phone's share, so its own count, which
-- charges every file and folder something extra, never refuses a write the phone allowed.
local blame, serial = ...
local storage = {}

local type, pairs, ipairs, tostring, concat, sort, max, huge = type, pairs, ipairs, tostring, table.concat, table.sort,
  math.max, math.huge

local MAX_NAME = 64

local function bad(name)
  if type(name) ~= "string" or #name > MAX_NAME or not name:find("^[%w_%-%.]+$") or name:find("^%.+$") then
    return "'" .. tostring(name) .. "' isn't a file name: up to " .. MAX_NAME .. " letters, digits, _, - and ."
  end
end

--- The files on disk fs, an OC filesystem (or a proxy that acts like one).
function storage.new(fs)
  local store = {}
  -- [id] = {[name] = bytes}, absent until listed; [id] = true when /data/<id> exists.
  local index, dirs = {}, {}

  local function files(id)
    local listed = index[id]
    if listed then return listed end
    listed = {}
    local dir = "/data/" .. id .. "/"
    local names = fs.list(dir)
    dirs[id] = names ~= nil
    for _, name in ipairs(names or {}) do
      if name:sub(-1) ~= "/" then listed[name] = fs.size(dir .. name) end
    end
    index[id] = listed
    return listed
  end

  local function bytes(id)
    local total = 0
    for _, size in pairs(files(id)) do total = total + size end
    return total
  end

  -- What's left of the phone's share after the installed apps and all their files.
  local function free(snapshot)
    local used = snapshot.storage.apps
    for id in pairs(snapshot.apps) do used = used + bytes(id) end
    return max(0, snapshot.storage.capacity - used)
  end

  local function read(path)
    local handle, why = fs.open(path, "r")
    if not handle then error("storage: can't read " .. path .. ": " .. tostring(why), 0) end
    local chunks = {}
    while true do
      local data = fs.read(handle, huge)
      if not data then break end
      chunks[#chunks + 1] = data
    end
    fs.close(handle)
    return concat(chunks)
  end

  --- App id's folder changed behind the OS's back (the host deleted it): it's listed again when next needed.
  function store.forget(id)
    index[id], dirs[id] = nil, nil
  end

  --- App id's storage global. snapshot() is the round's snapshot; unwrap turns a state view into its table.
  function store.api(id, snapshot, unwrap)
    local api = {}
    local dir = "/data/" .. id .. "/"

    local function denied()
      local app = snapshot().apps[id]
      return not (app and app.uses.storage)
    end

    function api.read(name)
      local why = bad(name)
      if why then blame("storage.read: " .. why) end
      if denied() then return nil, "denied" end
      if not files(id)[name] then return nil end
      local ok, value = pcall(serial.decode, read(dir .. name))
      if not ok then error("storage: " .. name .. " is damaged: " .. tostring(value), 2) end
      return value
    end

    function api.write(name, value)
      local why = bad(name)
      if why then blame("storage.write: " .. why) end
      if denied() then return nil, "denied" end
      local ok, encoded = pcall(serial.encode, value, unwrap)
      if not ok then blame("storage.write: " .. encoded) end
      local listed = files(id)
      if #encoded - (listed[name] or 0) > free(snapshot()) then return nil, "full" end
      if not dirs[id] then
        fs.makeDirectory(dir)
        dirs[id] = true
      end
      local handle, failed = fs.open(dir .. name, "w")
      local wrote = handle ~= nil
      if handle then
        wrote, failed = fs.write(handle, encoded)
        fs.close(handle)
      end
      listed[name] = fs.size(dir .. name)
      if wrote then return true end
      if failed == "not enough space" then return nil, "full" end
      error("storage: can't write " .. name .. ": " .. tostring(failed), 2)
    end

    function api.remove(name)
      local why = bad(name)
      if why then blame("storage.remove: " .. why) end
      if denied() then return nil, "denied" end
      local listed = files(id)
      if listed[name] then
        fs.remove(dir .. name)
        listed[name] = nil
      end
      return true
    end

    function api.list()
      if denied() then return nil, "denied" end
      local names = {}
      for name in pairs(files(id)) do names[#names + 1] = name end
      sort(names)
      return names
    end

    function api.used()
      if denied() then return nil, "denied" end
      return bytes(id), free(snapshot())
    end

    return api
  end

  return store
end

return storage
