-- The conformance suite's app (docs/app-api.md §14.2, step 4), as ParityApp has it in Java: the same handlers and the
-- same page, so the same rounds must give the same outboxes.
local app = becom.app { api = 1, id = "examplemod_parity", name = "Parity", uses = { "notify", "net", "me" } }
local on, inbox = app.on, app.inbox

function on.app.start(state, msg) state.write().start = msg.reason end

function on.examplemod_parity.add(state)
  local count = (state.count or 0) + 1
  state.write().count = count
  log.info("count", count)
  phone.notify("count", "Count", tostring(count))
end

function on.examplemod_parity.ask() phone.confirm("Reset?", "The count goes.", "examplemod_parity.reset") end
function on.examplemod_parity.reset(state, msg) if msg.yes then state.write().count = 0 end end
function on.examplemod_parity.rename(state, msg) state.write().name = msg.value end
function on.examplemod_parity.boom() error("boom") end
function inbox.remote.name(state, msg) state.write().name = msg.data end

function on.examplemod_parity.stock()
  log.info("me", me.online())
  me.items({ kind = "item", search = "iron", sort = "name", per_page = 8 }, "examplemod_parity.stocked")
  me.find("minecraft:iron_ingot", "examplemod_parity.found")
  me.status("examplemod_parity.status")
  me.plan("minecraft:stick", 4, "examplemod_parity.planned")
  me.craft("p1", "examplemod_parity.crafting")
  me.jobs("examplemod_parity.jobs")
  me.cancel("j1")
  me.watch("minecraft:iron_ingot", { below = 64 }, "examplemod_parity.low", "iron")
  me.unwatch("iron")
end

function on.examplemod_parity.stocked(state, msg) log.info("stocked", msg.total, msg.items[1].name, msg.items[1].amount) end
function on.examplemod_parity.found(state, msg) log.info("found", msg.entry.key, msg.entry.amount) end
function on.examplemod_parity.status(state, msg)
  log.info("status", msg.network, msg.power.stored, msg.storage.items.bytes_used, msg.cpus[1].co_processors)
end
function on.examplemod_parity.planned(state, msg)
  log.info("planned", msg.plan.id, msg.plan.bytes, msg.plan.missing[1].entry.name, msg.plan.missing[1].amount)
end
function on.examplemod_parity.crafting(state, msg) log.info("crafting", msg.ok, msg.reason) end
function on.examplemod_parity.jobs(state, msg) log.info("jobs", #msg.jobs, msg.jobs[1].progress) end
function on.examplemod_parity.low(state, msg) log.info("low", msg.entry.name, msg.entry.amount) end

-- Two watches at most: a key set again replaces its watch, and the third throws.
function on.examplemod_parity.watches()
  me.watch("minecraft:iron_ingot", { below = 64 }, "examplemod_parity.low", "iron")
  me.watch("minecraft:iron_ingot", { above = 999 }, "examplemod_parity.low", "iron")
  me.watch("fluid:water", { below = 1000 }, "examplemod_parity.low")
  me.watch("minecraft:dirt", { below = 1 }, "examplemod_parity.low", "dirt")
end

function app.view(state)
  return ui.page {
    title = "Parity",
    ui.value { text = "Count", value = state.count or 0 },
    ui.value { text = "Name", value = state.name or "" },
    ui.value { text = "Start", value = state.start or "" },
    ui.row {
      ui.button { text = "Add", on = "examplemod_parity.add", style = "go" },
      ui.button { text = "Reset", on = "examplemod_parity.ask", style = "danger" },
    },
    ui.input { value = state.name or "", hint = "Name", on = "examplemod_parity.rename" },
  }
end

return app
