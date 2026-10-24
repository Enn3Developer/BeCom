-- Plain data as BeCom keeps and sends it: nil, booleans, integers, floats, strings and tables of those, in the encoding
-- the server's Values reads and writes byte for byte the same. A table's keys are written in one order (booleans,
-- then numbers, then strings), so equal values are equal bytes.
--   n  nil            t, f  booleans          i-12;  integer        d + 8 bytes  float, IEEE 754 big-endian
--   s5:hello  string  { k v k v ... }  table
local serial = {}

local MAX_DEPTH = 64
local NAN = "d\127\248\0\0\0\0\0\0"
local pack, unpack, format = string.pack, string.unpack, string.format
local mtype, sort, concat = math.type, table.sort, table.concat
local type, pairs, getmetatable, setmetatable, error, tostring = type, pairs, getmetatable, setmetatable, error, tostring

-- A value already encoded, written as it is.
local RAW = {}
function serial.raw(bytes)
  return setmetatable({ bytes }, RAW)
end

local RANK = { boolean = 1, number = 2, string = 3 }
local byte, min = string.byte, math.min

-- Strings by their bytes, as the server sorts them: Lua's own < goes by the locale.
local function bytewise(a, b)
  for i = 1, min(#a, #b) do
    local x, y = byte(a, i), byte(b, i)
    if x ~= y then return x < y end
  end
  return #a < #b
end

local function before(a, b)
  local ta, tb = type(a), type(b)
  if ta ~= tb then return RANK[ta] < RANK[tb] end
  if ta == "boolean" then return not a and b end
  if ta == "string" then return bytewise(a, b) end
  return a < b
end

-- unwrap, when given, turns a value into the table to write in its place: a read-only view into what it shows.
local function write(out, v, path, depth, unwrap)
  local t = type(v)
  if t == "nil" then
    out[#out + 1] = "n"
  elseif t == "boolean" then
    out[#out + 1] = v and "t" or "f"
  elseif t == "number" then
    if mtype(v) == "integer" then
      out[#out + 1] = format("i%d;", v)
    elseif v ~= v then
      out[#out + 1] = NAN
    else
      out[#out + 1] = "d" .. pack(">d", v)
    end
  elseif t == "string" then
    out[#out + 1] = format("s%d:", #v)
    out[#out + 1] = v
  elseif t == "table" then
    if getmetatable(v) == RAW then
      out[#out + 1] = v[1]
      return
    end
    if unwrap then v = unwrap(v) end
    if depth >= MAX_DEPTH then error("tables nested more than " .. MAX_DEPTH .. " deep", 0) end
    if path[v] then error("a table that holds itself can't be saved or sent", 0) end
    path[v] = true
    local keys = {}
    for k in pairs(v) do
      local kt = type(k)
      if not RANK[kt] then error("a " .. kt .. " can't be a key in saved or sent data", 0) end
      if k ~= k then error("NaN can't be a key", 0) end
      keys[#keys + 1] = k
    end
    sort(keys, before)
    out[#out + 1] = "{"
    for i = 1, #keys do
      local k = keys[i]
      write(out, k, path, depth + 1, unwrap)
      write(out, v[k], path, depth + 1, unwrap)
    end
    out[#out + 1] = "}"
    path[v] = nil
  else
    error("a " .. t .. " can't be saved or sent: only plain data can", 0)
  end
end

--- The encoding of v. Throws for anything but plain data.
function serial.encode(v, unwrap)
  local out = {}
  write(out, v, {}, 0, unwrap)
  return concat(out)
end

local function read(s, at, depth)
  local tag = s:sub(at, at)
  if tag == "n" then return nil, at + 1 end
  if tag == "t" then return true, at + 1 end
  if tag == "f" then return false, at + 1 end
  if tag == "i" then
    local stop = s:find(";", at + 1, true)
    if not stop then error("an integer with no end, at " .. at, 0) end
    local n = math.tointeger(tonumber(s:sub(at + 1, stop - 1)))
    if not n then error("not an integer at " .. at, 0) end
    return n, stop + 1
  end
  if tag == "d" then
    if #s < at + 8 then error("a float past the end, at " .. at, 0) end
    return (unpack(">d", s, at + 1)), at + 9
  end
  if tag == "s" then
    local colon = s:find(":", at + 1, true)
    local length = colon and tonumber(s:sub(at + 1, colon - 1))
    if not length or mtype(length) ~= "integer" or length < 0 or colon + length > #s then
      error("a bad string at " .. at, 0)
    end
    return s:sub(colon + 1, colon + length), colon + length + 1
  end
  if tag == "{" then
    if depth >= MAX_DEPTH then error("tables nested more than " .. MAX_DEPTH .. " deep", 0) end
    local t = {}
    at = at + 1
    while true do
      local c = s:sub(at, at)
      if c == "}" then return t, at + 1 end
      if c == "" then error("a table with no end", 0) end
      local k, v
      k, at = read(s, at, depth + 1)
      if k == nil or type(k) == "table" or k ~= k then error("a bad key, before " .. at, 0) end
      v, at = read(s, at, depth + 1)
      t[k] = v
    end
  end
  error("unknown tag " .. tostring(tag) .. " at " .. at, 0)
end

--- The value s encodes. Throws when s isn't exactly one encoded value.
function serial.decode(s)
  local v, at = read(s, 1, 0)
  if at ~= #s + 1 then error("bytes after the value, at " .. at, 0) end
  return v
end

return serial
