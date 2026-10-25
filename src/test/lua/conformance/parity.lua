-- The conformance suite's app (docs/app-api.md §14.2, step 4), as ParityApp has it in Java: the same handlers and the
-- same page, so the same rounds must give the same outboxes.
local app = becom.app { api = 1, id = "examplemod_parity", name = "Parity", uses = { "notify", "net" } }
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
