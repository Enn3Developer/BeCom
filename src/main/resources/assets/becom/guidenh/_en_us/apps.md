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
  - "Ed7TlqNoXOadd-3GRGTobw"
  - "183gZQtdWIyw-FukK6qBAA"
---

# Phone apps

Mobile Phones and ME Phones run apps written in Lua. Each phone holds an OpenComputers computer that starts when an app
opens, or when a background app has work, and stops when nothing needs it. While it runs, apps draw 8 EU/t from the
phone's battery: **Settings › Battery** lists today's drain by use, Standby, Calls, Video and Screen, and each app by
name, with its share.

## Getting apps

- **App Store:** the App Store tile on the home screen, while the phone reaches an App Store Mirror (below). Its tabs
  list the **Popular** apps, the **New** ones and the ones **Installed** on your phone. An app's page says what it may do, when it was last updated and who sees it, and has
  **Report** to flag it to the operators. Anyone can publish an app from a computer: their phone asks them first, for
  everyone or for their team only, and it goes in under their name, 32 apps each at most. Operators can list the
  reports, hide an app, read its source, or take it out for good.
- **From a computer:** a computer with a BeCom Card offers an app to a phone by its number. The holder sees the offer on
  the home screen, with who sent it, from where and what it may do, and installs or cancels it. Only install apps from
  people you trust.

A phone holds 16 apps. **Settings › Apps** lists them. Each app's page there has a **Run in background** switch, how
often it woke and how much battery it used today, a switch under **It can** for each thing the app declares (Network,
Notifications, Calls, Camera), how much of its storage it uses, and **Uninstall**. Switching one off denies it to the
app even though it asked for it. An app that can't reach its computer, out of signal or with the computer off, has
**Retry**; one that crashed shows the error it stopped at.

## The App Store Mirror

The App Store is the whole server's, but phones get to it only through an
<ItemLink id="becom:machine:25022" showIcon="left">App Store Mirror</ItemLink>: an HV machine, 64 EU/t, cabled on any
face to a bus. A phone with a path to a working mirror, through antennas, routers and everything else that carries a
call, opens the store; with none, the store says so. Every mirror leads to the same store.

An install is a download: the app comes down from the mirror the phone reaches fastest, at that path's rate, and the
button fills as it does. It takes what calls leave of each link, like any data, so a 64 KB app takes 16 seconds at
Low and moments on fibre. Out of reach halfway, it stops. A phone downloads one app at a time. Installed apps run
without a mirror; updating one is a download again.

A computer publishes through a mirror too: `becom publish` needs one in the computer's reach. A screwdriver keeps a
mirror for its owner's team, and again opens it to everyone. Its screen and WAILA show the downloads it serves now and
today.

## The ME App Store Mirror

An ME network gets the store through an
<ItemLink id="becom:machine:25023" showIcon="left">ME App Store Mirror</ItemLink>, with no cable, router or bridge: ME
Phones and ME cards online in that network, in any dimension it reaches, browse, download and publish through it. It's
an EV multiblock, 5 wide, 3 tall and 3 deep: two server cabinets of EV Machine Casings either side of a column of two
Fluix Blocks, behind Quartz Glass under a Titanium Frame Box, with the controller at the bottom of the column. Energy
Hatches go on any casing.

Its controller is its link to ME: while formed, it joins ME cable on any side and takes one channel; unformed, it
joins nothing. It draws 1536 EU/t and serves at 64 KB/s, and its Energy Hatches overclock it the way GT's multiblocks
overclock a recipe: each overclock is twice the rate for four times the power. Through an ME Bridge on the same
network, the rest of BeCom reaches it too. A screwdriver locks it to its owner's team, as on the other mirror.

## The BeCom Card

<ItemLink id="becom:becom_card:0" showIcon="left">BeCom Card (Radio)</ItemLink>,
<ItemLink id="becom:becom_card:1" showIcon="left">BeCom Card (Wired)</ItemLink> and
<ItemLink id="becom:becom_card:2" showIcon="left">BeCom Card (ME)</ItemLink> are OpenComputers cards. They give the
computer a number and the `becom` component. The radio card has signal like a Mobile Phone held where the computer
stands. The wired card joins the bus whose cable is joined to the computer, at Max and at its cable's rate. The ME card,
linked to an ME network in its Security Station like an ME Phone, joins that network at Max while the computer stands
in its Wireless Access Points' reach. It reads and crafts on that network as an ME Phone's apps do. For AE2's security
it acts as the first player to carry it after it's linked; until someone has, it can't craft.

The tools disk, **becom**, is an OpenComputers loot disk: craft any loot disk, such as OpenOS, with a wrench, and
again, until it turns into this one. Its `becom` program does the common jobs:

| Command | What it does |
| --- | --- |
| `becom number` | This computer's number and signal |
| `becom install <app> <number>` | Offers an app, its folder or its one file, to a phone, and waits for the answer |
| `becom publish <app>` | Asks the nearest player, on their phone, to publish an app under their name |
| `becom send <number> <app.name> <text>` | Sends a message to an app on a phone, or to a computer |
| `becom listen` | Prints data as it arrives |
| `becom root <number>` | Asks a phone's owner, on it, to root it, which wipes it |
| `becom unroot <number>` | Asks a phone's owner, on it, to unroot it, which wipes it |
| `becom root install <app id> <number>` | Asks a rooted phone's owner, on it, to install a mod's app |
| `becom man [page]` | BeCom's manual, the whole app API and the card's, a page at a time |

A rooted phone trusts its owner's choices. It comes with no apps at all, not even Phone, and any app on it may do what
only BeCom's own apps can (take calls, change the phone's settings, manage other apps, use the App Store) once its owner
allows it, in the install prompt or in a Settings app. It rings for calls once a Settings app has chosen its call app.
Unrooting brings BeCom's own apps back. Both wipe the phone: its apps and their files, its calls, its blocked list and
its settings. A server can switch rooting off with `allowRoot`.

## Data

Apps and computers send each other data by number, up to 8 KB at a time. Data travels like a call, so both ends need a
path between them, and its speed is the slower end's rate: 4, 16, 64 or 256 KB/s by radio from Low to Max, or a
bus's rate on cable. A sender's messages go one after another at that rate. Data takes what calls leave of each link: calls
always come first, and when they fill a link, data waits. The Router, the Exchange and every backhaul show what
data takes. An app in the background wakes for data at most once a minute, and data waits for it until then. The
sender hears whether the app took it, and if not, why: the phone hasn't got the app, the app may not use `net`, or no
answer came in time.

## Writing an app

An app is Lua: one `.lua` file, or a folder with a `main.lua` and the files it `require`s, up to 64 KB in all. This one
counts presses:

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

Save it as `counter.lua` on a computer with a BeCom Card, run `becom install counter.lua <number>`, accept on the
phone, and it's on the home screen. Installing it again updates it.

- **The manifest.** `becom.app { ... }` opens `main.lua`, written out plainly: no variables and no sums, as the server
  reads it without running anything. `id` is 1 to 32 of a-z, 0-9 and _, and stays the same from one version to the
  next; `name` is under the tile; `icon` is 8 rows of 8, each a Minecraft colour code from 1 to f, `.` for none.
- **Messages.** Everything that happens to an app is a message, which runs the function named after it. The button
  sends `counter.add`, so pressing it runs `on.counter.add`. The phone sends its own: `on.app.start` runs when the app
  loads, `on.app.open` when it comes on screen.
- **State.** Handlers get the app's state read-only. `state.write()` returns it writable, and that is what redraws:
  after the handlers, `view` builds the page from the state, out of widgets. `view` reads only its state, and changes
  nothing.
- **Uses.** `uses = { "net", "notify", "storage" }` in the manifest says what else the app may do: send data, notify,
  keep files, and so on. The phone lists them before it installs the app, and each can be switched off later.
- **Effects.** `net.send`, `phone.notify`, `timer.after` and the like never wait. Their answers come back as messages,
  to the handler you name.
- **What lasts.** The state survives the phone sleeping and the server restarting, mostly: an update, a crash or a
  phone short of memory starts the app afresh, with its state empty. What must last goes in `storage`.
- **Mistakes.** A mistake stops the app at its line, and the phone shows where. `print` writes to the app's log, which
  **Settings › Apps** shows.

The tools disk's `apps/notes.lua` is a fuller example: files, a question, and notes sent from other computers.
Everything else is in the manual: `becom man` on any computer with a BeCom Card lists its pages.
