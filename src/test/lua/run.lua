-- BeCom OS's tests, under a stock Lua 5.3, the version phones run:
--   lua5.3 src/test/lua/run.lua [name...]
-- Each *_test.lua returns its tests by name; this runs them all, or the files named, and fails if any test does.
local here = arg[0]:match("^(.*)/[^/]*$") or "."
package.path = here .. "/?.lua;" .. package.path

local check = require("check")
check.os = here .. "/../../main/resources/assets/becom/lua/os/"

local files = {}
if #arg > 0 then
  for i = 1, #arg do files[#files + 1] = arg[i] end
else
  local list = io.popen('ls "' .. here .. '"')
  for name in list:lines() do
    local test = name:match("^(.-_test)%.lua$")
    if test then files[#files + 1] = test end
  end
  list:close()
end
table.sort(files)

local passed, failed = 0, 0
for _, file in ipairs(files) do
  local tests = require(file)
  local names = {}
  for name in pairs(tests) do names[#names + 1] = name end
  table.sort(names)
  for _, name in ipairs(names) do
    local ok, why = xpcall(tests[name], debug.traceback)
    if ok then
      passed = passed + 1
    else
      failed = failed + 1
      io.stderr:write("FAIL " .. file .. ": " .. name .. "\n" .. tostring(why) .. "\n\n")
    end
  end
end
print(string.format("%d passed, %d failed", passed, failed))
os.exit(failed == 0 and 0 or 1)
