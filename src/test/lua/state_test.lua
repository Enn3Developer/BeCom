-- An app's state (lib/state.lua, docs/app-api.md §4.1): read-only everywhere but through state.write(), whose handle
-- expires with its handler, and plain data only.
local check = require("check")
local blame = check.load("lib/blame.lua")
local state = check.load("lib/state.lua", nil, blame)
local serial = check.load("lib/serial.lua")
local eq, raises = check.eq, check.raises

local READ_ONLY = "state is read-only; use state.write()"

-- A state holding note = "hi" and lines = {"a", "b"}, written by a handler that's over.
local function filled()
  local space = state.new()
  space.begin(true)
  local s = space.view.write()
  s.note = "hi"
  s.lines = { "a", "b" }
  space.finish()
  space.dirty = false
  return space
end

-- Runs source as app code, in a file named name, with state as a global; returns what it threw.
local function app_error(source, name, view)
  local chunk = assert(load(source, "=" .. name, "t", { state = view, table = table }))
  local ok, why = pcall(chunk)
  assert(not ok, "it didn't throw")
  return why
end

local tests = {}

function tests.state_starts_empty()
  local space = state.new()
  eq("{}", serial.encode(space.view, state.unwrap))
end

function tests.reads_work_at_any_depth()
  local space = filled()
  eq("b", space.view.lines[2])
end

function tests.a_write_to_the_view_throws()
  local space = filled()
  raises(READ_ONLY, function() space.view.note = "x" end)
end

function tests.a_write_to_a_table_inside_the_view_throws()
  local space = filled()
  raises(READ_ONLY, function() space.view.lines[1] = "x" end)
end

function tests.table_insert_on_the_view_throws()
  local space = filled()
  raises(READ_ONLY, function() table.insert(space.view.lines, "c") end)
end

function tests.table_remove_on_the_view_throws()
  local space = filled()
  raises(READ_ONLY, function() table.remove(space.view.lines, 1) end)
end

function tests.the_error_names_the_apps_line_even_through_table_insert()
  local space = filled()
  local why = app_error("\n\ntable.insert(state.lines, 'c')", "notes/main.lua", space.view)
  eq("notes/main.lua:3: " .. READ_ONLY, why)
end

function tests.write_sets_the_dirty_flag()
  local space = filled()
  space.begin(true)
  space.view.write()
  space.finish()
  eq(true, space.dirty)
end

function tests.a_write_through_the_handle_shows_in_the_view()
  local space = filled()
  space.begin(true)
  space.view.write().note = "new"
  space.finish()
  eq("new", space.view.note)
end

function tests.table_insert_through_the_handle_writes_into_the_state()
  local space = filled()
  space.begin(true)
  table.insert(space.view.write().lines, "c")
  space.finish()
  eq({ "a", "b", "c" }, serial.decode(serial.encode(space.view.lines, state.unwrap)))
end

function tests.appending_at_the_length_writes_into_the_state()
  local space = filled()
  space.begin(true)
  local s = space.view.write()
  s.lines[#s.lines + 1] = "c"
  space.finish()
  eq("c", space.view.lines[3])
end

function tests.write_in_view_throws()
  local space = filled()
  space.begin(false)
  raises("state.write() works only in handlers: view and hud draw state, they don't change it",
    function() space.view.write() end)
end

function tests.a_handle_kept_past_its_handler_is_stale()
  local space = filled()
  space.begin(true)
  local kept = space.view.write()
  space.finish()
  space.begin(true)
  raises("stale write handle", function() kept.note = "late" end)
end

function tests.a_table_read_through_a_kept_handle_is_stale_too()
  local space = filled()
  space.begin(true)
  local lines = space.view.write().lines
  space.finish()
  space.begin(true)
  raises("stale write handle", function() return lines[1] end)
end

function tests.write_is_a_reserved_key()
  local space = filled()
  space.begin(true)
  raises("write is reserved: state.write() is how a handler changes state", function() space.view.write().write = 1 end)
end

function tests.write_is_an_ordinary_key_inside_a_nested_table()
  local space = filled()
  space.begin(true)
  space.view.write().lines.write = 1
  space.finish()
  eq(1, space.view.lines.write)
end

function tests.a_function_cant_go_in_state()
  local space = filled()
  space.begin(true)
  raises("a function can't be in state: only plain data can", function() space.view.write().f = print end)
end

function tests.a_table_that_reaches_the_table_it_goes_into_is_refused()
  local space = filled()
  space.begin(true)
  local s = space.view.write()
  raises("a table that holds itself can't be in state", function() s.lines.back = { up = s } end)
end

function tests.a_table_holding_itself_is_refused()
  local space = filled()
  space.begin(true)
  local loop = {}
  loop.me = loop
  raises("a table that holds itself can't be in state", function() space.view.write().loop = loop end)
end

function tests.a_table_with_a_metatable_is_refused()
  local space = filled()
  space.begin(true)
  raises("a table with a metatable can't be in state: only plain data can",
    function() space.view.write().t = setmetatable({}, {}) end)
end

function tests.a_table_key_is_refused()
  local space = filled()
  space.begin(true)
  raises("a table can't be a key in state", function() space.view.write()[{}] = 1 end)
end

function tests.a_view_written_into_state_is_stored_as_the_table_it_shows()
  local space = filled()
  space.begin(true)
  space.view.write().copy = { space.view.lines }
  space.finish()
  eq("{s4:copy{i1;{i1;s1:ai2;s1:b}}s5:lines{i1;s1:ai2;s1:b}s4:notes2:hi}", serial.encode(space.view, state.unwrap))
end

function tests.the_serializer_writes_what_the_view_shows()
  local space = filled()
  eq("{s5:lines{i1;s1:ai2;s1:b}s4:notes2:hi}", serial.encode(space.view, state.unwrap))
end

function tests.views_of_one_table_are_equal()
  local space = filled()
  eq(true, space.view.lines == space.view.lines)
end

function tests.ipairs_sees_through_the_view()
  local space = filled()
  local seen = {}
  for i, line in ipairs(space.view.lines) do seen[i] = line end
  eq({ "a", "b" }, seen)
end

function tests.the_length_and_concat_see_through_the_view()
  local space = filled()
  eq("2 a,b", #space.view.lines .. " " .. table.concat(space.view.lines, ","))
end

function tests.pairs_lists_the_fields_but_not_write()
  local space = filled()
  local keys = {}
  for k in pairs(space.view) do keys[#keys + 1] = k end
  table.sort(keys)
  eq({ "lines", "note" }, keys)
end

function tests.the_views_metatable_is_protected()
  local space = filled()
  raises("cannot change a protected metatable", setmetatable, space.view, {})
end

return tests
