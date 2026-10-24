-- Stand-ins for what BeCom OS talks to in a phone: its disk.
local fakes = {}

-- An OC filesystem in memory. limit: the bytes its own count allows, nil for no limit. Reads come in 3-byte chunks,
-- as OC's come in its buffer's size. lists counts list calls, which cost a tick each in OC.
function fakes.disk(limit)
  local fs = { files = {}, dirs = { ["/data"] = true }, lists = 0 }
  local handles, last = {}, 0
  local function bare(path) return (path:gsub("/$", "")) end
  local function used()
    local n = 0
    for _, content in pairs(fs.files) do n = n + #content end
    return n
  end
  function fs.list(path)
    fs.lists = fs.lists + 1
    path = bare(path)
    if not fs.dirs[path] then return nil end
    local names = {}
    for file in pairs(fs.files) do
      if file:sub(1, #path + 1) == path .. "/" and not file:sub(#path + 2):find("/") then
        names[#names + 1] = file:sub(#path + 2)
      end
    end
    for dir in pairs(fs.dirs) do
      if dir:sub(1, #path + 1) == path .. "/" and not dir:sub(#path + 2):find("/") then
        names[#names + 1] = dir:sub(#path + 2) .. "/"
      end
    end
    return names
  end
  function fs.size(path) return #(fs.files[path] or "") end
  function fs.makeDirectory(path)
    fs.dirs[bare(path)] = true
    return true
  end
  function fs.remove(path)
    fs.files[path] = nil
    return true
  end
  function fs.open(path, mode)
    if mode == "r" and not fs.files[path] then return nil, path end
    if mode == "w" then fs.files[path] = "" end
    last = last + 1
    handles[last] = { path = path, at = 1 }
    return last
  end
  function fs.read(h)
    local handle = handles[h]
    local content = fs.files[handle.path]
    if handle.at > #content then return nil end
    local chunk = content:sub(handle.at, handle.at + 2)
    handle.at = handle.at + #chunk
    return chunk
  end
  function fs.write(h, data)
    if limit and used() + #data > limit then return nil, "not enough space" end
    local path = handles[h].path
    fs.files[path] = fs.files[path] .. data
    return true
  end
  function fs.close(h) handles[h] = nil end
  return fs
end

return fakes
