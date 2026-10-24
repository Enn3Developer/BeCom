-- An app's handler trees (lib/handlers.lua, docs/app-api.md §4 and §3.1).
local check = require("check")
local blame = check.load("lib/blame.lua")
local handlers = check.load("lib/handlers.lua", nil, blame)
local eq, raises = check.eq, check.raises

local SYSTEM = handlers.system({ app = { "start", "open", "close" }, phone = { "signal" }, mod = {} })

local function noop() end

local tests = {}

function tests.a_handler_defines_without_its_namespace_declared()
  local reg = handlers.new("notes", SYSTEM)
  function reg.on.notes.add() end
  eq(true, reg.handles("notes.add"))
end

function tests.find_in_on_takes_the_whole_name()
  local reg = handlers.new("notes", SYSTEM)
  reg.on.notes.add = noop
  eq(noop, reg.find("on", "notes.add"))
end

function tests.find_in_an_inbox_tree_takes_the_name_past_the_apps_id()
  local reg = handlers.new("notes", SYSTEM)
  reg.inbox.remote.pin.add = noop
  eq(noop, reg.find("remote", "notes.pin.add"))
end

function tests.the_phone_and_remote_trees_are_apart()
  local reg = handlers.new("notes", SYSTEM)
  reg.inbox.remote.set = noop
  eq(nil, reg.find("phone", "notes.set"))
end

function tests.a_system_message_that_exists_may_be_handled()
  local reg = handlers.new("notes", SYSTEM)
  reg.on.app.start = noop
  eq(noop, reg.find("on", "app.start"))
end

function tests.a_system_message_that_doesnt_exist_throws()
  local reg = handlers.new("notes", SYSTEM)
  raises("app has no message 'strat'", function() reg.on.app.strat = noop end)
end

function tests.a_namespace_with_no_system_messages_takes_no_handler()
  local reg = handlers.new("notes", SYSTEM)
  raises("mod has no message 'call'", function() reg.on.mod.call = noop end)
end

function tests.a_handler_defined_twice_names_both_files()
  local reg = handlers.new("notes", SYSTEM)
  reg.on.notes.add = noop
  reg.file = "net.lua"
  raises("on.notes.add is defined twice: main.lua and net.lua", function() reg.on.notes.add = noop end)
end

function tests.a_handler_defined_after_loading_throws()
  local reg = handlers.new("notes", SYSTEM)
  reg.open = false
  raises("handlers are defined while the app loads: on.notes.add", function() reg.on.notes.add = noop end)
end

function tests.a_handler_is_a_function()
  local reg = handlers.new("notes", SYSTEM)
  raises("inbox.phone.set is a handler: a function", function() reg.inbox.phone.set = 1 end)
end

function tests.a_message_of_one_word_in_on_throws()
  local reg = handlers.new("notes", SYSTEM)
  raises("'add' isn't a message name: dotted words, like notes.add", function() reg.on.add = noop end)
end

function tests.a_capital_in_a_name_throws_where_it_is_read()
  local reg = handlers.new("notes", SYSTEM)
  raises("'Notes' isn't a message name: dotted words, like notes.add", function() return reg.on.Notes end)
end

function tests.an_inbox_message_past_64_characters_with_the_id_throws()
  local reg = handlers.new("notes", SYSTEM)
  local long = string.rep("a", 59)
  raises("'notes." .. long .. "' is longer than 64 characters", function() reg.inbox.remote[long] = noop end)
end

function tests.an_inbox_message_of_64_characters_with_the_id_is_fine()
  local reg = handlers.new("notes", SYSTEM)
  local longest = string.rep("a", 58)
  reg.inbox.remote[longest] = noop
  eq(noop, reg.find("remote", "notes." .. longest))
end

function tests.inbox_has_only_phone_and_remote()
  local reg = handlers.new("notes", SYSTEM)
  raises("inbox has no tree 'say'; use inbox.phone or inbox.remote", function() reg.inbox.say = noop end)
end

function tests.an_inbox_tree_cant_be_replaced()
  local reg = handlers.new("notes", SYSTEM)
  raises("inbox.phone is a tree: define handlers in it, like inbox.phone.set", function() reg.inbox.phone = {} end)
end

function tests.calling_a_namespace_calls_its_handler()
  local reg = handlers.new("notes", SYSTEM)
  reg.on.notes.add = function(_, msg) return msg.n + 1 end
  eq(3, reg.on.notes.add(nil, { n = 2 }))
end

function tests.calling_a_namespace_with_no_handler_throws()
  local reg = handlers.new("notes", SYSTEM)
  raises("there's no handler on.notes.add", function() reg.on.notes.add() end)
end

function tests.bad_refuses_a_system_namespace()
  eq("'app.go' is in the system's app namespace", handlers.bad("app.go", SYSTEM))
end

function tests.bad_refuses_a_name_with_an_empty_word()
  eq("'notes..add' isn't a message name: dotted words, like notes.add", handlers.bad("notes..add", SYSTEM))
end

function tests.bad_takes_a_name_of_64_characters()
  eq(nil, handlers.bad("n." .. string.rep("a", 62), SYSTEM))
end

function tests.bad_refuses_a_name_of_65_characters()
  local name = "n." .. string.rep("a", 63)
  eq("'" .. name .. "' isn't a message name: dotted words, like notes.add", handlers.bad(name, SYSTEM))
end

return tests
