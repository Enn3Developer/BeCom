-- What BeCom OS's tests assert with, and how they load the OS's own files.
local check = {}

local function show(v, seen)
  if type(v) == "string" then
    -- Bytes that aren't printable show as \xNN, so an encoding reads as it is.
    return '"' .. v:gsub("[^\32-\126]", function(c) return string.format("\\x%02X", c:byte()) end) .. '"'
  end
  if type(v) ~= "table" then return tostring(v) end
  seen = seen or {}
  if seen[v] then return "<cycle>" end
  seen[v] = true
  local keys = {}
  for k in pairs(v) do keys[#keys + 1] = k end
  table.sort(keys, function(a, b) return tostring(a) < tostring(b) end)
  local parts = {}
  for _, k in ipairs(keys) do parts[#parts + 1] = "[" .. show(k, seen) .. "] = " .. show(v[k], seen) end
  seen[v] = nil
  return "{" .. table.concat(parts, ", ") .. "}"
end
check.show = show

local function same(a, b)
  if type(a) ~= type(b) then return false end
  if type(a) == "number" and math.type(a) ~= math.type(b) then return false end
  if type(a) ~= "table" then return a == b or (a ~= a and b ~= b) end
  for k, v in pairs(a) do if not same(v, b[k]) then return false end end
  for k in pairs(b) do if a[k] == nil then return false end end
  return true
end

--- Fails unless actual is expected: tables by value, numbers by value and by kind (integer or float).
function check.eq(expected, actual, what)
  if not same(expected, actual) then
    error((what and (what .. ": ") or "") .. "expected " .. show(expected) .. " but was " .. show(actual), 2)
  end
end

--- Fails unless fn throws, with exactly message when one is given (without the "file:line: " Lua puts before it).
function check.raises(message, fn, ...)
  local ok, why = pcall(fn, ...)
  if ok then error("expected it to throw " .. show(message) .. ", but it returned", 2) end
  local text = type(why) == "string" and why:gsub("^[^:]*:%d+: ", "") or why
  if message ~= nil and text ~= message then
    error("expected it to throw " .. show(message) .. " but it threw " .. show(text), 2)
  end
  return text
end

--- One of BeCom OS's files, loaded as the OS loads it (its chunk named "BeComOS/<path>"), with env as its globals.
function check.load(path, env, ...)
  local file = assert(io.open(check.os .. path, "rb"))
  local source = file:read("a")
  file:close()
  local chunk = assert(load(source, "=BeComOS/" .. path, "t", env or _ENV))
  return chunk(...)
end

return check
