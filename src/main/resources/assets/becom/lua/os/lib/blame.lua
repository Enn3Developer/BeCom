-- Throws at the app's line (docs/app-api.md §2: programmer mistakes throw at the line that made them): the nearest
-- caller that is neither a C function, as table.insert is between an app and a state proxy, nor BeCom OS's own code,
-- whose chunks are named "=BeComOS/<path>" (an app's are "=<id>/<path>", and no app id has capitals).
local OS = "=BeComOS/"

-- OC's sandbox wraps debug.getinfo in a Lua function of its own, one more frame to look past: there, level 1 is that
-- wrapper rather than this chunk.
local OFFSET = debug.getinfo(1, "S").what == "main" and 0 or 1
local getinfo, error, sub = debug.getinfo, error, string.sub

return function(message)
  local level = 2
  while true do
    local info = getinfo(level + OFFSET, "S")
    if not info or info.what ~= "C" and sub(info.source, 1, #OS) ~= OS then break end
    level = level + 1
  end
  error(message, level)
end
