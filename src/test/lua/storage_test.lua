-- Apps' files (lib/storage.lua, docs/app-api.md §6.5), on a disk in memory that answers as OC's filesystem does.
local check = require("check")
local blame = check.load("lib/blame.lua")
local serial = check.load("lib/serial.lua")
local state = check.load("lib/state.lua", nil, blame)
local storage = check.load("lib/storage.lua", nil, blame, serial)
local disk = require("fakes").disk
local eq, raises = check.eq, check.raises

-- A round's snapshot: the phone's share is capacity bytes, the installed apps take apps of it.
local function snapshot(capacity, apps)
  return {
    storage = { capacity = capacity, apps = apps },
    apps = { notes = { uses = { storage = true } }, other = { uses = { storage = true } } },
  }
end

local function files_of(fs, s, id)
  return storage.new(fs).api(id or "notes", function() return s end, state.unwrap)
end

-- A string whose encoding is exactly n bytes: "s<length>:" and the characters.
local function sized(n)
  local length = n - 4
  assert(#tostring(length) == 2)
  return string.rep("x", length)
end

local tests = {}

function tests.a_written_value_reads_back()
  local files = files_of(disk(), snapshot(1000, 0))
  files.write("state", { note = "hi", count = 2 })
  eq({ note = "hi", count = 2 }, files.read("state"))
end

function tests.write_returns_true()
  local files = files_of(disk(), snapshot(1000, 0))
  eq(true, files.write("a", 1))
end

function tests.a_file_never_written_reads_as_nil()
  local files = files_of(disk(), snapshot(1000, 0))
  eq(nil, files.read("missing"))
end

function tests.a_value_is_kept_in_its_encoding_under_data_and_the_apps_id()
  local fs = disk()
  files_of(fs, snapshot(1000, 0)).write("a", "hello")
  eq("s5:hello", fs.files["/data/notes/a"])
end

function tests.a_bad_name_throws()
  local files = files_of(disk(), snapshot(1000, 0))
  raises("storage.write: '../x' isn't a file name: up to 64 letters, digits, _, - and .", files.write, "../x", 1)
end

function tests.dots_alone_arent_a_name()
  local files = files_of(disk(), snapshot(1000, 0))
  raises("storage.read: '..' isn't a file name: up to 64 letters, digits, _, - and .", files.read, "..")
end

function tests.a_function_cant_be_written()
  local files = files_of(disk(), snapshot(1000, 0))
  raises("storage.write: a function can't be saved or sent: only plain data can", files.write, "a", print)
end

function tests.a_state_view_is_written_as_what_it_shows()
  local fs = disk()
  local space = state.new()
  space.begin(true)
  space.view.write().note = "hi"
  space.finish()
  files_of(fs, snapshot(1000, 0)).write("state", space.view)
  eq("{s4:notes2:hi}", fs.files["/data/notes/state"])
end

function tests.a_write_that_fills_the_share_exactly_fits()
  local fs = disk()
  fs.files["/data/other/big"] = string.rep("o", 800)
  fs.dirs["/data/other"] = true
  local files = files_of(fs, snapshot(1000, 100))
  eq(true, files.write("a", sized(100)))
end

function tests.a_write_one_byte_past_the_share_is_full()
  local fs = disk()
  fs.files["/data/other/big"] = string.rep("o", 800)
  fs.dirs["/data/other"] = true
  local files = files_of(fs, snapshot(1000, 100))
  eq({ nil, "full" }, { files.write("a", sized(101)) })
end

function tests.a_full_write_leaves_the_old_file_as_it_was()
  local fs = disk()
  local files = files_of(fs, snapshot(100, 0))
  files.write("a", 1)
  files.write("a", sized(101))
  eq(1, files.read("a"))
end

function tests.replacing_a_file_counts_only_what_it_adds()
  local fs = disk()
  local files = files_of(fs, snapshot(100, 0))
  files.write("a", sized(99))
  eq(true, files.write("a", sized(100)))
end

function tests.a_disk_that_refuses_the_write_is_full()
  local fs = disk(50)
  local files = files_of(fs, snapshot(1000, 0))
  eq({ nil, "full" }, { files.write("a", sized(60)) })
end

function tests.used_says_the_apps_bytes_and_the_phones_free_bytes()
  local fs = disk()
  fs.files["/data/other/big"] = string.rep("o", 300)
  fs.dirs["/data/other"] = true
  local files = files_of(fs, snapshot(1000, 100))
  files.write("a", sized(50))
  eq({ 50, 550 }, { files.used() })
end

function tests.list_names_the_apps_files_in_order()
  local files = files_of(disk(), snapshot(1000, 0))
  files.write("b", 1)
  files.write("a", 1)
  eq({ "a", "b" }, files.list())
end

function tests.a_removed_file_reads_as_nil()
  local files = files_of(disk(), snapshot(1000, 0))
  files.write("a", 1)
  files.remove("a")
  eq(nil, files.read("a"))
end

function tests.remove_returns_true_for_a_file_that_isnt_there()
  local files = files_of(disk(), snapshot(1000, 0))
  eq(true, files.remove("a"))
end

function tests.every_call_is_denied_while_storage_is_switched_off()
  local s = snapshot(1000, 0)
  s.apps.notes.uses.storage = nil
  local files = files_of(disk(), s)
  eq({ { nil, "denied" }, { nil, "denied" }, { nil, "denied" }, { nil, "denied" }, { nil, "denied" } },
    { { files.read("a") }, { files.write("a", 1) }, { files.remove("a") }, { files.list() }, { files.used() } })
end

function tests.a_folder_is_listed_once_then_kept_as_the_os_writes()
  local fs = disk()
  local files = files_of(fs, snapshot(1000, 0))
  files.write("a", 1)
  files.write("b", 2)
  files.used()
  eq(2, fs.lists, "one list for notes, one for other")
end

function tests.a_folder_forgotten_is_listed_again()
  local fs = disk()
  local store = storage.new(fs)
  local s = snapshot(1000, 0)
  local files = store.api("notes", function() return s end, state.unwrap)
  files.write("a", 1)
  fs.files["/data/notes/a"] = nil
  store.forget("notes")
  eq({}, files.list())
end

return tests
