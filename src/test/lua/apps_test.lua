-- Loading an app's package (lib/apps.lua, docs/app-api.md §3.1).
local check = require("check")
local blame = check.load("lib/blame.lua")
local state = check.load("lib/state.lua", nil, blame)
local handlers = check.load("lib/handlers.lua", nil, blame)
local apps = check.load("lib/apps.lua", nil, blame, state)
local eq, raises = check.eq, check.raises

local SYSTEM = handlers.system({ app = { "start" } })
local MANIFEST = 'local app = becom.app { api = 1, id = "notes", name = "Notes" }\n'

-- Loads app notes from files; returns what load returned and its handler trees.
local function load_app(files, globals)
  local reg = handlers.new("notes", SYSTEM)
  return apps.load("notes", files, globals or {}, reg), reg
end

-- What loading files threw, as Lua put it: with the file and line.
local function load_error(files)
  local ok, why = pcall(load_app, files)
  assert(not ok, "it loaded")
  return why
end

local tests = {}

function tests.the_app_is_what_becom_app_made()
  local loaded = load_app({ ["main.lua"] = MANIFEST .. "return app" })
  eq("Notes", loaded.object.manifest.name)
end

function tests.the_manifest_is_read_only()
  local loaded = load_app({ ["main.lua"] = MANIFEST .. "return app" })
  raises("the manifest is read-only", function() loaded.object.manifest.name = "x" end)
end

function tests.require_passes_the_app_and_the_modules_name()
  local seen = {}
  local loaded = load_app({
    ["main.lua"] = MANIFEST .. 'require("ui.compose")\nreturn app',
    ["ui/compose.lua"] = "local app, name = ...\nseen.app, seen.name = app, name",
  }, { seen = seen })
  eq({ true, "ui.compose" }, { seen.app == loaded.object, seen.name })
end

function tests.require_runs_a_module_once()
  local count = { n = 0 }
  load_app({
    ["main.lua"] = MANIFEST .. 'require("net")\nrequire("net")\nreturn app',
    ["net.lua"] = "count.n = count.n + 1",
  }, { count = count })
  eq(1, count.n)
end

function tests.require_returns_what_the_module_returned()
  local got = {}
  load_app({
    ["main.lua"] = MANIFEST .. 'got.value = require("history")\nreturn app',
    ["history.lua"] = "return 42",
  }, { got = got })
  eq(42, got.value)
end

function tests.require_returns_true_for_a_module_that_returns_nothing()
  local got = {}
  load_app({
    ["main.lua"] = MANIFEST .. 'got.value = require("net")\nreturn app',
    ["net.lua"] = "",
  }, { got = got })
  eq(true, got.value)
end

function tests.a_module_not_in_the_package_throws()
  eq("notes/main.lua:2: require: there's no ui/compose.lua in notes",
    load_error({ ["main.lua"] = MANIFEST .. 'require("ui.compose")\nreturn app' }))
end

function tests.a_require_cycle_throws_naming_it()
  eq("notes/history.lua:1: require cycle: net → history → net", load_error({
    ["main.lua"] = MANIFEST .. 'require("net")\nreturn app',
    ["net.lua"] = 'require("history")',
    ["history.lua"] = 'require("net")',
  }))
end

function tests.a_module_name_isnt_a_path()
  eq("notes/main.lua:2: require: 'ui/compose' isn't a module name, like ui.compose",
    load_error({ ["main.lua"] = MANIFEST .. 'require("ui/compose")\nreturn app' }))
end

function tests.after_loading_require_returns_what_loaded()
  local _, reg = load_app({
    ["main.lua"] = MANIFEST .. 'require("net")\nfunction app.on.notes.get() return require("net") end\nreturn app',
    ["net.lua"] = "return 7",
  })
  eq(7, reg.find("on", "notes.get")())
end

function tests.after_loading_require_of_a_module_never_loaded_throws()
  local _, reg = load_app({
    ["main.lua"] = MANIFEST .. 'function app.on.notes.get() return require("ui.settings") end\nreturn app',
    ["ui/settings.lua"] = "return 1",
  })
  raises("require at load time: ui.settings", reg.find("on", "notes.get"))
end

function tests.only_main_lua_may_call_becom_app()
  eq("notes/net.lua:1: only main.lua may call becom.app", load_error({
    ["main.lua"] = MANIFEST .. 'require("net")\nreturn app',
    ["net.lua"] = 'becom.app { api = 1, id = "notes", name = "Notes" }',
  }))
end

function tests.becom_app_is_called_once()
  eq("notes/main.lua:2: becom.app is called once, at the top of main.lua", load_error({
    ["main.lua"] = MANIFEST .. 'becom.app { api = 1, id = "notes", name = "Notes" }\nreturn app',
  }))
end

function tests.main_lua_must_call_becom_app()
  eq("notes/main.lua must start with becom.app { ... }", load_error({ ["main.lua"] = "return {}" }))
end

function tests.main_lua_must_return_the_app()
  eq("notes/main.lua must end with return app", load_error({ ["main.lua"] = MANIFEST }))
end

function tests.the_app_has_no_field_it_doesnt_know()
  eq("notes/main.lua:2: app has no field 'colour'", load_error({ ["main.lua"] = MANIFEST .. "app.colour = 1\nreturn app" }))
end

function tests.reading_a_field_the_app_doesnt_have_throws()
  eq("notes/main.lua:2: app has no field 'veiw'", load_error({ ["main.lua"] = MANIFEST .. "local v = app.veiw\nreturn app" }))
end

function tests.app_on_cant_be_replaced()
  eq("notes/main.lua:2: app.on is the system's: it can't be replaced",
    load_error({ ["main.lua"] = MANIFEST .. "app.on = {}\nreturn app" }))
end

function tests.view_is_kept_as_a_surface()
  local loaded = load_app({ ["main.lua"] = MANIFEST .. "function app.view() return 1 end\nreturn app" })
  eq(1, loaded.surfaces.view())
end

function tests.view_defined_twice_names_both_files()
  eq("notes/ui.lua:2: app.view is defined twice: main.lua and ui.lua", load_error({
    ["main.lua"] = MANIFEST .. 'function app.view() end\nrequire("ui")\nreturn app',
    ["ui.lua"] = "local app = ...\nfunction app.view() end",
  }))
end

function tests.view_defined_after_loading_throws()
  local _, reg = load_app({
    ["main.lua"] = MANIFEST .. "function app.on.notes.go() function app.view() end end\nreturn app",
  })
  raises("app.view is defined while the app loads", reg.find("on", "notes.go"))
end

function tests.a_handler_defined_twice_across_files_names_both()
  eq("notes/net.lua:2: on.notes.add is defined twice: main.lua and net.lua", load_error({
    ["main.lua"] = MANIFEST .. 'function app.on.notes.add() end\nrequire("net")\nreturn app',
    ["net.lua"] = "local app = ...\nfunction app.on.notes.add() end",
  }))
end

function tests.files_share_one_environment()
  local got = {}
  load_app({
    ["main.lua"] = MANIFEST .. 'require("net")\ngot.value = shared\nreturn app',
    ["net.lua"] = "shared = 5",
  }, { got = got })
  eq(5, got.value)
end

function tests.an_error_names_its_file_and_line()
  eq("notes/net.lua:2: boom", load_error({
    ["main.lua"] = MANIFEST .. 'require("net")\nreturn app',
    ["net.lua"] = '\nerror("boom")',
  }))
end

function tests.a_file_that_doesnt_parse_names_itself()
  local why = load_error({ ["main.lua"] = MANIFEST .. 'require("net")\nreturn app', ["net.lua"] = "x =" })
  eq("notes/net.lua:1:", why:match("^notes/net.lua:%d+:"))
end

function tests.the_files_that_ran_are_counted()
  local loaded = load_app({
    ["main.lua"] = MANIFEST .. 'require("net")\nreturn app',
    ["net.lua"] = "",
    ["dead.lua"] = "",
  })
  eq({ 2, 3 }, { loaded.used, loaded.files })
end

function tests.the_oss_own_globals_stay_out()
  local got = {}
  load_app({ ["main.lua"] = MANIFEST .. "got.io, got.require = io ~= nil, require ~= nil\nreturn app" }, { got = got })
  eq({ io = false, require = true }, got)
end

function tests.load_defaults_to_the_apps_environment()
  local got = {}
  load_app({ ["main.lua"] = MANIFEST .. 'secret = 3\ngot.value = load("return secret")()\nreturn app' }, { got = got })
  eq(3, got.value)
end

return tests
