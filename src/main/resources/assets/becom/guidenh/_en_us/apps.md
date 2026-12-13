---
navigation:
  title: Phone apps
  parent: index.md
  position: 45
  icon: becom:becom_card
item_ids:
  - becom:becom_card:*
  - becom:machine:25022
  - becom:machine:25023
quest_ids:
  - "n3P0tSabXDS4eCuzXQVCYQ"
  - "9ik2e6GIVgGCXcNG0L49mw"
  - "iAOfLdCzXrOtpSbV0Nzv7g"
  - "52tJ4JT8Uce8rZt_sBSe_Q"
  - "QaLrDIgjWOK04PfoiKKbCQ"
---

# Phone apps

Mobile Phones and ME Phones can run custom **Lua apps**. Under the hood, each phone runs a lightweight OpenComputers instance that wakes up when you open an app (or when a background app has work) and shuts down when idle. Running apps draw **8 EU/t** from the phone's battery — check **Settings › Battery** to see today's breakdown by Standby, Calls, Video, Screen, and individual apps.

## Installing & managing apps

A phone holds up to **16 apps**. You can get them in two ways:
- **App Store:** Open the App Store tile on your home screen while your phone can reach an **App Store Mirror**. Browse **Popular**, **New**, or **Installed** apps, review permissions before installing, or **Report** bad apps to operators. Any player can publish up to 32 apps (public or team-only) from a computer after confirming on their phone.
- **Direct from a computer:** An OpenComputers computer with a BeCom Card can send an app offer directly to a phone's number. You'll see who sent it and what permissions it requests before accepting. *Only install apps from people you trust.*

In **Settings › Apps**, you can toggle **Run in background**, revoke individual permissions under **It can** (Network, Notifications, Calls, Camera), check battery/storage usage, view crash logs, or **Uninstall** an app.

## App Store Mirror

The App Store is shared across the whole server, but phones can only connect to it through an <ItemLink id="becom:machine:25022" showIcon="left">App Store Mirror</ItemLink> (HV, **64 EU/t**).

- Wire any face to a bus your phones can reach (via routers, antennas, satellites, etc.).
- Downloads use leftover bandwidth after voice calls — a 64 KB app takes ~16 seconds at Low signal, or instants on Fibre. If you lose signal mid-download, it stops. One download runs at a time.
- Computers also need a reachable mirror to run `becom publish`.
- Installed apps keep working without a mirror; you only need one to browse, install, or update.
- Right-click with a **Screwdriver** to toggle team-only access.

## ME App Store Mirror

For AE2 bases, the <ItemLink id="becom:machine:25023" showIcon="left">ME App Store Mirror</ItemLink> is an **EV multiblock** (5×3×3: two EV Machine Casing server cabinets flanking two Fluix Blocks behind Quartz Glass under a Titanium Frame Box, with the controller at the bottom center).

- Once formed, the controller connects directly to ME cable on any side (uses **1 channel**) — no phone cables or routers needed for ME Phones and ME cards anywhere on that ME network.
- Draws **1,536 EU/t** and serves at **64 KB/s**, overclocking like a GT multiblock (**2× speed for 4× power**).
- If your ME network has an ME Bridge, regular phones on your BeCom network can download from it too. Use a **Screwdriver** to toggle team-only access.

## BeCom Cards (OpenComputers)

Install a BeCom Card in an OpenComputers computer to give it a phone number and the `becom` component:
- <ItemLink id="becom:becom_card:0" showIcon="left">BeCom Card (Radio)</ItemLink>: connects wirelessly like a Mobile Phone at the computer's location.
- <ItemLink id="becom:becom_card:1" showIcon="left">BeCom Card (Wired)</ItemLink>: connects at **Max** quality to a BeCom cable attached to the computer.
- <ItemLink id="becom:becom_card:2" showIcon="left">BeCom Card (ME)</ItemLink>: link it at an ME Security Terminal like an ME Phone to connect at **Max** within Wireless Access Point range. It can read and craft on the ME network using the permissions of the first player to carry it after linking.

To get the **becom** tools disk, craft any OpenComputers loot disk (like OpenOS) with a wrench repeatedly until it cycles to `becom`. Its CLI commands:

| Command | Purpose |
| --- | --- |
| `becom number` | Show this computer's number and signal |
| `becom install <app> <number>` | Offer a `.lua` file or app folder to a phone |
| `becom publish <app>` | Prompt the nearest player's phone to publish an app |
| `becom send <number> <app.name> <text>` | Send a data message to a phone app or computer |
| `becom listen` | Print incoming data messages |
| `becom root <number>` / `becom unroot <number>` | Prompt the phone's owner to root or unroot *(wipes the phone)* |
| `becom root install <app id> <number>` | Install a mod-provided app onto a rooted phone |
| `becom man [page]` | Read the full app & card API manual |

> **Rooting:** A rooted phone starts completely blank (no built-in apps) and lets you grant system-level permissions (handling calls, changing settings, managing apps) to custom apps. Both rooting and unrooting wipe the phone completely. Servers can disable rooting via `allowRoot`.

## Sending data

Apps and computers can send messages up to **8 KB** by phone number over any reachable network path. Transfer speed matches the slowest hop (4 / 16 / 64 / 256 KB/s on radio from Low to Max, or the bus rate on cable). Voice calls always have priority over data. Background apps wake up for incoming data at most once per minute.

## Writing your first app

An app is either a single `.lua` file or a folder with `main.lua` and any `require`d files (up to **64 KB** total). Here's a minimal counter app:

```lua
local app = becom.app {
  api = 1, id = "counter", name = "Counter", accent = 0x2a8a4a,
  icon = { "........", ".aaaaaa.", ".a....a.", ".a.ff.a.", ".a.ff.a.", ".a....a.", ".aaaaaa.", "........" },
}
local on = app.on

function on.counter.add(state)
  local s = state.write()
  s.count = (s.count or 0) + 1
end

function app.view(state)
  return ui.page {
    title = "Counter",
    ui.value { text = "Pressed", value = state.count or 0 },
    ui.button { text = "Press", on = "counter.add", style = "go" },
  }
end

return app
```

Save it as `counter.lua` on a computer with a BeCom Card and run `becom install counter.lua <number>`. Re-installing updates it in place.

**Key concepts:**
- **Manifest (`becom.app { ... }`):** Must use literal values only (no variables or expressions), since the server reads it without running code. `id` (1–32 chars: `a-z`, `0-9`, `_`) identifies the app across updates; `icon` is an 8×8 grid of Minecraft color codes (`1`–`f`, `.` for transparent).
- **Messages & handlers:** Every event triggers a named handler in `app.on` (e.g. `counter.add`, or built-in events like `on.app.start` and `on.app.open`).
- **State & view:** Handlers receive read-only `state` and call `state.write()` to modify it and trigger a redraw. `app.view(state)` must only read state and return UI widgets.
- **Permissions (`uses`):** Declare extra capabilities like `uses = { "net", "notify", "storage" }` in the manifest.
- **Async effects:** Calls like `net.send`, `phone.notify`, and `timer.after` never block — results return later as messages.
- **Persistence & debugging:** Temporary `state` can reset after updates, crashes, or low memory; save important data in `storage`. Use `print` to write to the app's log (visible under **Settings › Apps**).

Check `apps/notes.lua` on the tools disk for a fuller example, and run `becom man` for the complete API reference.
