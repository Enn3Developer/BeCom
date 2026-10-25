# BeCom app API — draft 8

Status: **being implemented**, in the order of §14.2. This is **the only spec** for:

- phone apps written in **Lua** (players, computers);
- phone apps written in **Java** (other mods);
- **BeCom's own apps**: Phone, Contacts, Recent, Signal, Settings, App Store;
- the **BeCom Card** on computers.

It replaces everything apps, BeCom OS and the BeCom Card expose today. There is no compatibility layer, because nothing
was ever released. (`docs/java-app-api.md` was folded into this file and removed.)

Where Lua and Java differ only in syntax, the rule is stated once and both spellings follow. Where they differ in
substance, the section says so.

## 0. What forced the shape

Facts about the platform this design is built around, not preferences:

1. **OC can persist a running machine.** `Machine.save`/`load` serializes the kernel coroutine and everything it
   holds through Eris (`NativeLuaArchitecture.save`). That is how OC computers survive chunk unloads.
   `PhoneMachine` didn't use it: it `stop()`ped, which is why app state died.
2. **OC signals carry only flat values.** `Machine.convertArg` drops anything nested, and the queue is capped.
   Callback return values do carry nested tables. So signals are doorbells, and data is pulled through a callback.
3. **Every `becom` callback costs a server tick.** `PhoneComponent`'s callbacks aren't direct, so each call yields
   until the server thread runs it. The OS therefore talks to the server **once per round**, in one batched call
   (§10.1).
4. **The server must be the authority on permissions.** The OS caches them at load and goes stale (the
   storage-revoke bug).
5. **Rendering is remote.** The tree goes app → server → client, and a click comes back client → server → app. By
   the time a click arrives the app may have redrawn.
6. **The server has no Lua of its own.** Anything the store, the install prompt and the permission screen show must
   be readable from a Lua app's source in Java, without running it. Hence the literal manifest (§3.1).
7. **Parity between Lua and Java has to be structural.** If the two paths each implement routing, permissions,
   timers, acks, logs and storage, they drift by the second feature. So there is one **app host** and two **runtimes**,
   speaking one **round protocol** (§1.1).
8. **Java apps can't run on the server thread.** A slow or stuck mod app must not stall the tick, any more than a
   Lua app can. Minecraft's world isn't thread-safe, so a Java app reaches the world only through messages, and
   through its mod's *services* (§6.7).
9. **Today's built-in apps are client-side painters.** `PhoneUi`, `PhoneLists`, `PhoneSettingsPages` and
   `PhoneAppPages` paint from one synced `PhoneView` and send named actions to `PhoneScreenActions`. Moving them onto
   the API turns that client code into one widget renderer plus a thin shell (§9).
10. **The built-ins keep their layout.** If a built-in can't lay out its page roughly as it does now, the API is
    missing a widget, and the widget gets added for every app. There is no free-drawing canvas; apps get widgets
    only (§8).
11. **Widgets only, built on the server.** A Java app builds the same tree a Lua app does. A mod needs no client
    code, and nothing a Java app shows is out of reach for Lua.
12. **The phone's UI isn't only its screen.** Today the client also draws phone data on its own:
    - the incoming-call notice (`ClientPhone.onOverlay`);
    - the video corner window (`VideoRenderer.onOverlay`);
    - the home screen's tile badges (Recent's missed count) and its missed-call card;
    - the signal bars by the hotbar (`SignalBars`).

    The first two are the call app's, so they become an app **surface** beside the screen: the HUD (§8.6). The badges
    and cards are notifications, so they come from `phone.notify` (§8.7); a tile is only the app's icon and its
    unread count, and needs no surface. The signal bars are the OS's, like the status bar, and stay shell (§9.2).

## 1. Architecture

### 1.1 One host, two runtimes, one round protocol

```
                 ┌───────────────────────── AppHost (server thread) ───────────────────────┐
 network ──────▶ │ routing · permissions · timers · acks · log rings · storage · me ·      │ ──▶ client: shell +
 clicks  ──────▶ │ dirty flag · view revisions · battery billing · wake throttle · services│     widget renderer
                 └───────────────┬────────────────────────────────────────┬────────────────┘
                     inbox ▼ ▲ outbox                             inbox ▼ ▲ outbox
                       ┌──────────────────┐                     ┌──────────────────────┐
                       │ LuaRuntime       │                     │ JavaRuntime          │
                       │ OC machine       │                     │ worker threads,      │
                       │ (OC's own        │                     │ one round of an app  │
                       │  executor)       │                     │ at a time            │
                       └──────────────────┘                     └──────────────────────┘
```

- **A round** is the unit of work, for both runtimes:
    - the host hands a runtime an **inbox**: messages, clicks, results, and a snapshot of everything queries answer
      from;
    - the runtime runs the handlers in order, then `view` once if the dirty flag was set;
    - it hands back an **outbox**: effects, the surfaces (view, HUD), log lines, ack verdicts, a crash.
    - The host applies an outbox on the server thread, at the next tick.
- **`AppHost`** is the shared core cut out of the old `AppService`. It is the only code that touches the world or
  BeCom's state. It doesn't know which language an app is written in. Its neighbours, cut out of the same class, are
  `DataNet` (data between numbers, at the route's rate, and what data takes of each link), `StoreService` (the App
  Store, its mirrors and downloads), `Computers` (BeCom Card computers), `Offers` (what computers ask of holders),
  and `Apps`, which wires them and ticks them in order.
- **`LuaRuntime`** is the OC machine and BeCom OS. OC already runs Lua off the server thread, and `becom.round`
  (§10.1) is the round.
- **`JavaRuntime`** runs a Java app's round on a worker from a small pool (`appThreads`, default 2).
    - One app has one round in flight at a time, whichever phone it's for: its rounds never overlap, on one phone or
      across phones. Two apps' rounds may run in parallel.
    - So a Java app's handlers never race each other, and need no locks for anything the API gives them, nor for the
      fields of its `PhoneApp`, which every phone shares.
- **One app, one runtime.** Lua and Java apps talk to each other only through the network. The host doesn't care
  which runtime is on either end.
- **Latency:** a round trip is one tick, the same for both runtimes. A button press shows its effect on the next
  tick or the one after.

### 1.2 Lua: sleep, not death

The phone's OC machine is **suspended** when nothing needs it: `machine.save` into a state file of the phone's own,
then free it. It is **resumed** with `machine.load` when a Lua app is needed again. Lua state survives: every loaded
app's locals, upvalues and half-built tables. From an app's point of view the phone just paused and time jumped.

Mechanics:

- Suspend saves the machine only. Its environments are built fresh at every start and need nothing saved:
    - every node gets the **same address every time**, worked out from the phone's number and the node's role
      (`machine`, `os`, `storage`, `becom` …), so restored Lua finds its components where it left them;
    - the storage keeps its files on disk, the system disk is read-only, and `becom` and the power node hold no
      state.

  OC's Tablet is not the model: it never persists a running machine (it saves with `clearState`). OC's computer
  cases are, in one thing: the state loads before the machine's node joins its network.
- The suspend happens on the server thread between machine ticks. `Machine.save` saves nothing while
  `isExecuting`; that save is retried the next second, and is never followed by freeing the machine. As the server
  stops, each machine gets a second to stop executing, and one that doesn't boots afresh next time.
- The kernel image goes through OC's `SaveHandler`: written asynchronously, filed by the host's chunk and the
  machine's address. While it saves, a phone's machine says it stands at a fixed **anchor** far out in the
  overworld, where no computer stands, so every phone's image lives in one folder and each sleep writes over the
  last.
- The rest (OC's machine NBT, the OS's version, whether the OS was up) goes in `<world>/becom-phones/<number>.dat`,
  written the moment the machine sleeps, so it never lags the image. It's deleted at **every** start, woken or not:
  a machine that crashes, or a server that dies, boots afresh rather than waking from the same sleep twice.
- Every install and update of an app gets the phone's next number, its **seq**, and every round's snapshot carries
  each app's seq. An app whose seq changed, or that's gone, is dropped by the OS at its next round, however long the
  phone slept in between; nothing about it is kept in that file. A woken machine is told what's on screen now, not
  what was when it slept: an app the snapshot no longer shows, and that heard no `app.close`, hears one then.
- Cost: one image write per sleep, not per message.
- The OS reboots instead of resuming when:
    - the CPU runs LuaJ, whose `load` reboots;
    - OC's `debug.disablePersistence` is set;
    - the saved state fails to restore, or there is none;
    - BeCom OS itself changed (a mod update): its version is a hash of the EEPROM's code and the system disk. An old
      kernel is never resumed against new code.
- The CPU is pinned to the Lua 5.3 architecture (state tracking needs it, §4.1).
- A phone whose number is gone loses its state file and its images with its storage.

### 1.3 Awake, asleep, billed

The phone's *awake* state belongs to the host, not to the OC machine:

- A phone is awake while an app is on screen, or for `appAwakeSeconds` after a wake, as long as its holder carries
  it working: switched on and charged. Wakes are throttled by `appWakeSeconds`, and the battery saver allows none.
  This is today's rule.
- While a phone is asleep, messages for its apps queue in the host, for both runtimes, and neither runs a round. An
  app with `background` wakes the phone for them.
- The OC machine only runs while the phone is awake and a **Lua** app needs it: one is on screen, messages wait for
  one, or one took messages less than `appAwakeSeconds` ago. A phone woken only for a Java app never boots OC.
- A machine that fails to start stays down until the phone sleeps or a Lua app is opened, rather than retrying every
  tick.
- **Billing:**
    - Lua apps pay `phoneAppDrain` while the machine runs, split between the apps loaded on it, as today.
    - Java apps pay `appMessageEU` (config, default one tick of `phoneAppDrain`) **per handled message**, its `view`
      included.
    - Both show as the app's share on the Battery page.

### 1.4 What survives what

|                                                              | Lua app                  | Java app                    |
|--------------------------------------------------------------|--------------------------|-----------------------------|
| sleep, server restart                                        | memory survives (Eris)   | state survives (saved data) |
| install, update, crash                                       | cold start               | cold start                  |
| memory eviction (§1.5)                                       | cold start               | never: it uses no OC RAM    |
| OS reboot (§1.2)                                             | cold start               | —                           |
| `storage`, `timer.after`, `me.watch`, the log, notifications | survive all of the above | survive all of the above    |
| a root or unroot wipe (§7.1)                                 | gone                     | gone                        |

- A **cold start** means a fresh load. State starts as `{}` and the app gets `app.start`, with `reason` set to
  `"install"`, `"update"`, `"crash"`, `"evicted"` or `"boot"`.
- For a Java app, *update* means its mod's app version changed between two loads of the world.
- A Java app's memory is the host's: its state, whether its page is drawn, and its `timer.every`s, kept in BeCom's
  world data, where Lua's live in the machine. A cold start wipes it, as it drops a Lua app's.

### 1.5 Lua memory

All loaded Lua apps share one machine's RAM. After each round the OS checks `computer.freeMemory()`. Below an eighth
of the machine's memory, it **evicts the least-recently-used app** that isn't on screen, and keeps evicting until
it's above that.

- `freeMemory` counts garbage not yet collected, and OC collects it every ten resumes of the machine. So memory counts
  as short only once it stays short through ten rounds in a row, and the next app goes ten rounds after the last,
  once the memory the last one held has been collected and counted.

- An evicted app's memory is gone. Its storage, timers and log are kept, and its next message loads it with
  `app.start {reason = "evicted"}`.
- "Used" means a message was handled or the app was on screen.
- If the on-screen app alone runs the machine out, that app crashes with `out of memory` in its log. Nothing else
  is evicted for it.

A Java app's state is capped at `appStateKB` serialized (config, default 64) instead. A handler that grows it past
the cap crashes the app.

## 2. Principles

- **Message-driven.** Everything that happens to an app arrives as a message, handled by a function named after it.
  Nothing an app calls blocks: effects queue, and their results come back as messages.
- **Errors are split by cause.**
    - **Programmer mistakes throw**, at the line that made them: a wrong argument type, an unknown widget field, a
      widget sending a message nobody handles, a handler for a system message that doesn't exist, a missing or
      duplicate `key`.
        - In Java: `IllegalArgumentException` for bad arguments, unknown fields and malformed names;
          `IllegalStateException` for `write()` in `view`, a stale handle, or a context used after its round.
    - **The world saying no is a value**, never an exception:
        - a **message** with a stable reason code (§12), for effects;
        - `nil, code` from a synchronous call. In Java that's a `Result<T>`: `ok(value)` or `fail(reason)`, where
          `Reason` is an enum and `reason.code()` gives the string Lua sees.
    - **Nothing fails silently**: a failed effect that named no result message still produces `app.failed`.
    - A handler that throws **crashes the app**. The phone shows the traceback (Java: the top frames) and the app's
      last log lines, and the next open is a cold start for that app.
- **One vocabulary everywhere.** Same reason codes, same address shape, same message naming across both runtimes,
  the OS↔server boundary and the Card.
- **Nothing on a phone is translated.** Every text an app shows is a plain string it builds itself, and the shell
  (§9.2), the prompts and the HUD are plain English too. The `becom.ui.phone.*` lang keys go.

## 3. Apps

### 3.1 Lua apps: the manifest

```lua
local app = becom.app {
  api = 1,
  id = "notes",
  name = "Notes",
  version = "2.0",
  about = "A note kept on the phone, and a counter.",
  accent = 0x2a6aaa,
  uses = { "storage", "notify", "net" },
  icon = {
    "........",
    "..aaaa..",
    ".a....a.",
    ".a.ff.a.",
    ".a....a.",
    ".a.ff.a.",
    "..aaaa..",
    "........",
  },
}
```

- It **must be the file's first statement**, and the table must be a **literal**: strings, numbers (hex included),
  booleans, and tables of those. No variables, calls, concatenation or expressions.
- Java reads it with a small literal parser at install, publish and store time. The OS runs the same call, so the
  app sees exactly what the server saw, as `app.manifest`, read-only.
- Anything outside the literal subset refuses the install, with the line and a reason.
- Fields:
    - `api` (required, `1`). An unknown value refuses the install.
    - `id` (required, `[a-z0-9_]{1,32}`). It is stable across renames.
    - `name` (required).
    - `version`, `about`, `accent`.
    - `uses` (§7). An unknown word refuses the install.
    - `icon`: 8 rows of 8, one palette digit per pixel, `.` for none.
- Unknown fields refuse the install.
- The file ends with `return app`.

#### More than one file

A Lua app is a **package**: one or more `.lua` files. The manifest lives in **`main.lua`**, and the other files are
modules that `main.lua` pulls in with an app-scoped `require`. A module gets the app as its first argument, so it
can define handlers, `view` or `hud` exactly as `main.lua` does:

```
chat/
  main.lua          the manifest, then require the rest
  history.lua       the line buffer
  ui/compose.lua    the compose page
  net.lua           the inbox handlers
```

```lua
-- main.lua
local app = becom.app { api = 1, id = "chat", name = "Chat", uses = { "net", "notify" } }
require("net")                      -- defines the inbox handlers
local compose = require("ui.compose")

function app.view(state) return compose.page(state) end

return app
```

```lua
-- net.lua
local app = ...                     -- the app, handed in by require
local history = require("history")  -- modules can require each other
local inbox = app.inbox

function inbox.remote.say(state, msg)
  history.push(state.write(), msg.from.number .. ": " .. tostring(msg.data))
end
```

- **`require(name)`** is the app's own, not Lua's: it only finds the app's files. `"ui.compose"` is
  `ui/compose.lua`. It runs the file once, with `(app, name)` as its arguments, and returns what the file returned
  (`true` if nothing), cached, as Lua's does. A name that isn't in the package throws.
- **Everything loads while the app loads.** `main.lua` runs, and every `require` it makes runs, transitively, before
  `app.start`. Then the OS drops the sources from memory.
    - A `require` after load returns the cached module, or throws "require at load time: ui.settings" for one never
      loaded. So there is no lazy loading, and no half-loaded app.
    - **Handlers, `view` and `hud` are defined only while loading.** Defining one later throws. That keeps the
      checks of §4 (unknown system messages, duplicates) at load, wherever the file is.
    - Defining the same handler in two files is a duplicate and throws, naming both files.
    - A require cycle throws: "require cycle: net → history → net".
    - A file that is never required is dead weight. The OS logs "loaded 3 of 4 files" in the app's log (§6.3).
- **One app, one environment.** All of an app's files share its globals (`ui`, `net`, `phone` …), and any global one
  file sets is seen by the others. Keep things in locals and module returns.
- **Only `main.lua` may call `becom.app`.** Elsewhere it throws. The manifest is still a literal at the top of
  `main.lua`, so Java reads it without running anything (§0.6).
- **Tracebacks name the file:** `chat/net.lua:7: attempt to index a nil value`.
- **Files:**
    - paths are `[a-z0-9_]+` segments, joined by `/`, at most 3 deep, ending in `.lua`. Nothing but Lua goes in a
      package: data an app ships is a Lua table in a module;
    - at most `appFiles` files (config, default 32);
    - `appSourceKB` caps the **whole package**, all files together.
- A single file is still a package: `becom install notes.lua` installs it as `main.lua`.
- **Updates replace the whole package.** A file left out of the new version is gone.
- Java apps have nothing of this: they are Java packages already.

### 3.2 Java apps: registration

The API lives in `com.enn3developer.becom.api`. `gradle.properties` gets `apiPackage = api`, so the build also makes
a `-api.jar` that mods compile against, and `package-info.java` carries FML's `@API(owner = "becom", apiVersion =
"1")`.

```java
@Mod.EventHandler
public void init(FMLInitializationEvent e) {
  if (Loader.isModLoaded("becom")) {
    BeComApps.register(new NotesApp());
    BeComApps.service("examplemod.reactor", ReactorService::call);   // §6.7
  }
}
```

```java
public interface PhoneApp {
    Manifest manifest();                    // read once, at registration
    void handlers(Handlers handlers);       // called once, at registration
    Page view(State state);                 // no context: it can't call effects
    default Hud hud(State state) { return Hud.NONE; }   // §8.6
}
```

```java
Manifest.builder("examplemod_notes", "Notes")
    .version("2.0")
    .about("A note kept on the phone, and a counter.")
    .accent(0x2a6aaa)
    .uses(Use.STORAGE, Use.NOTIFY, Use.NET)
    .icon("........", "..aaaa..", ".a....a.", ".a.ff.a.", ".a....a.", ".a.ff.a.", "..aaaa..", "........")
    .build();
```

- `BeComApps.register` and `BeComApps.service` work during pre-init, init and post-init. After post-init they
  throw.
- Every registration is validated **at registration**: the manifest, the reserved names, and handlers for messages
  that don't exist. A broken app stops the game at startup with a clear message, never at a player's first click.
- The manifest has the Lua manifest's fields and rules, and `build()` throws on anything the Lua parser would
  refuse. There is no `api` field: the Java API's version is the package's `@API` version, and a binary mismatch
  fails at class loading.

### 3.3 Ids

- A Lua app's id is `[a-z0-9_]{1,32}`.
- A Java app's id must start with its mod id and an underscore: `examplemod_notes`.
- BeCom's own apps follow the same rule: `becom_dialer`, `becom_contacts`, `becom_recent`, `becom_signal`,
  `becom_settings`, `becom_store`.
- A Lua install or publish whose id matches a registered Java app's, or starts with `becom_`, is refused.

### 3.4 Getting onto a phone

- **Lua apps:**
    - from a computer with `becom install` (§11), which the holder accepts;
    - or from the App Store.
- **Java apps** appear **in the App Store**, listed under their mod's name and marked as mod apps. Holders install
  them like Lua apps, through the same permission prompt. On a rooted phone (§7.1) they can also be installed from
  a computer.
    - The store lists them while their mod is loaded, and keeps their install counts across restarts.
    - A mod's app takes its id from a Lua app published under it: the Lua entry goes, and the server log says so.
- **BeCom's own apps** are preinstalled on every *unrooted* phone and can't be uninstalled there. A rooted phone has
  none (§7.1).
- **When a mod goes away**, its installed apps stay installed but greyed out ("needs *Example Mod*"). Their state,
  storage, timers and log are kept, and uninstalling still works. When the mod comes back, so do they, with no cold
  start.
    - Meanwhile messages for them are refused: a sender waiting for an ack hears `no_such_app`. Their timers wait for
      the mod, and never wake the phone.
- Every declared ordinary use is **on by default**, and the holder can switch each one off.

### 3.5 How big an app is

Every app has a **size**, and it costs the same two things for Lua and Java:

- **Download time.** A store download takes `size` at the route's rate, through the best mirror, as it does now
  (`DataLink.ticks`). A computer install (`becom install`, `becom root install`) is not a download and takes no time.
- **Phone storage.** An installed app occupies its size on the phone's disk (`phoneStorageKB`, default 256), which
  its storage files and every other app's share (§6.5). An install that doesn't fit is refused with `full`, before
  the download starts.

What the size is:

- **A Lua app** weighs its package: all its files' bytes together, at most `appSourceKB` (default 64).
- **A Java app** weighs a flat **`javaAppKB`** (config, default 16), whatever the mod's jar holds.
    - The real size of Java code says nothing a player can see, and a size the mod declared would always be the
      smallest allowed, since nothing rewards a mod for declaring more. So it isn't measured, and it isn't declared:
      the server decides, once, for every mod app.
    - 16 KB sits above most Lua apps (a few KB) and well under the Lua cap, as a mod app is usually the bigger one.
- **BeCom's own apps** weigh nothing on an unrooted phone, and take none of its `appsPerPhone`: they're the system,
  and the holder can't remove them. On a rooted phone they weigh `javaAppKB`, like any mod app.
- The store and Settings show an app's size, and Settings shows how the disk is split between apps and their files.
- When a mod update or a config change makes the installed apps outgrow the disk, nothing is uninstalled: writes
  fail with `full` until the holder makes room.

## 4. Messages and handlers

Every message has a dotted name, `type`, like `app.open` or `notes.add`: words of `[a-z0-9_]`, at most 64 characters
in all. There are three handler trees, and the splits between them are security boundaries:

| tree           | gets                      | from                                                          | needs |
|----------------|---------------------------|---------------------------------------------------------------|-------|
| `on`           | the app's own messages    | the app itself: its widgets, timers, effect results; system   | —     |
| `inbox.phone`  | messages from this phone  | the other apps installed on the same phone (`phone.send`, §5) | —     |
| `inbox.remote` | messages from the network | other phones' apps and computers (`net.send`, §5)             | `net` |

- **Nothing outside the app reaches `on`.** No other app, local or remote, can press your buttons or fake an effect
  result.
- **`inbox.phone` is reachable only from this phone**, so an app can trust that a message there came from an app the
  holder installed. It needs no use, and works with `net` switched off.
- **`inbox.remote` is the network.** It needs `net`; with `net` off, remote messages are `refused`. A `net.send` to
  the phone's own number lands here too: it went over the network, so it is treated as network traffic.
- `inbox` has only those two trees. `function inbox.say` throws "inbox has no tree 'say'; use inbox.phone or
  inbox.remote". The name isn't `inbox.local` because `local` is a Lua keyword: `function inbox.local.say` doesn't
  parse.

```lua
local on, inbox = app.on, app.inbox

function on.app.start(state, msg) ... end          -- system: app namespace
function on.notes.add(state, msg) ... end          -- the app's own
function inbox.phone.set(state, msg) ... end       -- "notes.set" sent by another app on this phone
function inbox.remote.set(state, msg) ... end      -- "notes.set" sent over the network
```

In Java, a message's tree is part of its declaration (§4.5), so there is one registration call and no way to put a
handler in the wrong tree:

```java
public void handlers(Handlers h) {
    h.handle(Sys.APP_START, (ctx, state, msg) -> { ... });
    h.handle(ADD, (ctx, state, msg) -> { ... });           // ADD = Msg.on(ID, "add")
    h.handle(SET_REMOTE, (ctx, state, msg) -> { ... });    // SET_REMOTE = Msg.remote(ID, "set", Codec.STRING)
}
```

- **Namespaces auto-create** in Lua: `function on.notes.add` works without declaring `on.notes` first.
- **Reserved namespaces in `on`:** `app`, `phone`, `me`, `mod`, `calls`, `contacts`, `history`, `settings`, `apps`,
  `store`. A handler for a message that doesn't exist in one throws when it's defined: `on.app.strat` gives "app has
  no message 'strat'". Java checks this at registration. Apps may not send messages into reserved namespaces
  either.
- **Registering the same name twice** throws.
- **App messages are checked against handlers when the view is built.** A widget with `on = "notes.ad"` and no
  handler crashes the app on first draw, not on first click. Widget names can be built at run time, so first draw is
  where it is caught, in both runtimes.
- **Handlers take `(state, msg)` and return nothing.** Java handlers also get the context first: `(ctx, state,
  msg)`, where `msg` is typed by its declaration (§4.5). `state` is read-only; handlers change it through
  `state.write()` (§4.1) and call effects.
- **Unhandled system messages are ignored.**

### 4.1 State and redrawing

Most messages don't change anything on screen: a log line, a send that went through, a timer that found nothing to
do. Running `view` for those wastes the CPU and battery the phone bills apps for. So changing state is explicit:

- **The state handlers and `view` get is read-only.** Reading works at any depth. Any write to it or to a table
  inside it **throws**: "state is read-only; use state.write()". That includes a write made by `table.insert` or
  `table.remove`.
- **`state.write()` returns a writable state and sets the app's dirty flag.** Calling it is the change. The host
  doesn't compare values, so a write of the same value still redraws. If you didn't mean to change anything, don't
  call it.
- **After the round**, if the flag is set, the app's **surfaces** run in full and the flag clears:
    - `view(state)`, if the app is on screen;
    - `hud(state)`, if the app defines it (§8.6), whether or not it's on screen.

  If the flag isn't set, nothing runs. Both are pure functions of `state`, under the same rules: read-only,
  no effects.

```lua
function on.notes.add(state)
  local s = state.write()        -- the flag is set here
  s.count = s.count + 1
end

function on.notes.ping(state)
  log.info("ping")               -- no write(): view doesn't run
end
```

```java
h.handle(ADD, (ctx, state, msg) -> state.write().update(COUNT, n -> n + 1));
```

Rules:

- **Where `write()` works.** Only in handlers. In `view` it throws. State starts as `{}`, and `app.start` is where
  an app fills it, from `storage` or from defaults.
- **How long the handle lives.** The writable handle, and every table read through it, is good until the current
  handler returns. Using it later throws "stale write handle". So a write can't slip past the flag through a handle
  kept for later.
- **Writes through the handle go anywhere in the state.** `s.lines[#s.lines + 1] = x` and
  `table.insert(s.lines, x)` both work.
- **`write` is a reserved key** in Lua, since it's a method on `state`. A state field can't be called `write`;
  setting one throws.
- **Batching.** However many handlers call `write()` in a round, `view` runs at most once, and its whole tree goes
  to the server. Trees are small, a few dozen widgets, so there is no diffing.
- **Off screen**, `write()` still sets the flag and nothing runs. `app.open` always runs `view`.
- **What isn't state.** Locals, upvalues, fields and caches are the app's own business, invisible to the host. Keep
  in them what the screen doesn't show.
- **The trap.** If `view` reads something other than its `state` argument that a handler changes, the screen goes
  stale until the next `write()`. Neither runtime can detect that. The rule is short: **`view` reads only its
  `state` argument.**
- **Plain data only.** State holds nil, booleans, integers, floats, strings and tables of those, with no metatables.
  Writing a function or a cycle throws. A state view written into state is stored as the table it shows. That's why `storage.write("state", state)` works as is: the serializer unwraps the read-only
  view.

Costs and limits in Lua:

- `state` is a proxy, so each read is one `__index` hop. Hot loops over big tables belong in locals.
- Enforcing read-only against `table.insert`/`table.remove`, and making `ipairs` and `table.concat` see through the
  proxy, needs Lua 5.3, whose table library respects metamethods; hence the pinned CPU. `rawset` on a proxy is the
  one hole, and is documented as such.

The Java state API is typed (§4.5). Under it, the state is the same plain-data table a Lua app has, so storage,
persistence, read-only enforcement and the conformance suite (§14.2) treat both runtimes alike.

### 4.2 System messages

| message            | when                                                                                 | fields                                                                     | to           |
|--------------------|--------------------------------------------------------------------------------------|----------------------------------------------------------------------------|--------------|
| `app.start`        | cold start (§1.4)                                                                    | `reason`                                                                   | every app    |
| `app.open`         | the holder brought the app on screen                                                 | `notice`: the key of the notification tapped to open it, if one was (§8.7) | every app    |
| `app.close`        | it left the screen                                                                   | —                                                                          | every app    |
| `app.back`         | Back was pressed while it's on screen (§4.4)                                         | —                                                                          | every app    |
| `app.key`          | a key was pressed while it's on screen and no `input` has focus                      | `char`, `code` (LWJGL), `shift`                                            | every app    |
| `app.failed`       | an effect with no result message failed                                              | `effect` (`"net.send"`, …), `reason`                                       | every app    |
| `app.allowed`      | a use was switched or granted                                                        | `use`, `on` (boolean)                                                      | every app    |
| `phone.signal`     | the signal level changed                                                             | `level` (0–4), `name` (`"none"`…`"max"`)                                   | every app    |
| `me.connected`     | the device came into its ME network's range                                          | `network`                                                                  | `me`         |
| `me.disconnected`  | it left the range, or the network went down                                          | `reason`: `out_of_range` or `no_power`                                     | `me`         |
| `me.job`           | a crafting job this app started changed state                                        | `job`, `state` (`"done"` or `"cancelled"`), `target`, `amount`             | `me`         |
| `calls.incoming`   | a call rings this phone; on an open screen, the call app came forward (§9.3)         | `number`, `name`                                                           | the call app |
| `calls.changed`    | the call's state, members, levels or video changed                                   | —                                                                          | `calls`      |
| `calls.key`        | the holder pressed the Phone key while a call rings or runs (§9.3)                   | `sneak` (boolean)                                                          | the call app |
| `contacts.changed` | the contact list changed                                                             | —                                                                          | `contacts`   |
| `history.changed`  | a call was added to the history                                                      | —                                                                          | `history`    |
| `settings.changed` | a switch or the blocked list changed                                                 | —                                                                          | `settings`   |
| `apps.changed`     | an app was installed, updated, uninstalled or switched                               | —                                                                          | `apps`       |
| `store.changed`    | a download's progress, or an install finished                                        | `downloading`, `progress`                                                  | `store`      |

There is no `tick`. Use timers (§6.4).

### 4.3 From widgets

A widget's `on` is a message name (`on = "notes.add"`) or a table with a `type` (`on = {type = "list.pick",
n = 3}`), copied as given. In Java it's a declared message, with its data bound if it takes any:
`.on(PICK, 3L)` (§4.5). Interactive widgets add what the holder chose:

|   | widget                                              | message gets                                                         |   |
|---|-----------------------------------------------------|----------------------------------------------------------------------|---|
|   | `button`, `entry`, `link`, `control`, a `menu` item | nothing extra                                                        |   |
|   | `toggle`                                            | `value = true/false` (a boolean)                                     |   |
|   | `input`                                             | `value = "<text>"`, an integer for `kind = "number"`, sent on Enter  |   |
|   | `slider`, `stepper`                                 | `value = <number>`                                                   |   |
|   | `choice`, `tabs`, `pager`                           | `value = <the chosen option's key, or the page>`                     |   |

### 4.4 Navigation and keys

- **Sub-pages are just state**: `page = "battery"` in the state, and `view` draws it.
- **Back:**
    - When Back is pressed, the app gets `app.back`.
    - If its handler calls `phone.consume()`, the app stays open, and typically goes up one page.
    - Otherwise the shell closes the app, as today.
    - `phone.consume()` is valid only inside an `app.back` handler.
- **Keys:** `app.key` lets an app take keyboard input without an `input` field, as the dialer takes digits. Each
  key is a round trip, so a digit shows a tick or two after it is pressed.

### 4.5 Java: types

A Java app is checked by the compiler, not at run time, wherever it can be. The design is the same as in Lua; only
the spelling is typed. Nothing below exists for Lua: there, the same messages and state are plain tables.

- **`Codec<T>`** turns a `T` into a plain `Value` and back:
    - `Codec.STRING`, `LONG`, `DOUBLE`, `BOOL`, and `Codec.VALUE` for raw, untyped data;
    - `Codec.list(c)`, `Codec.map(c)` (string keys), `Codec.optional(c)`;
    - `Codec.object(...)` for an app's own classes, field by field:

      ```java
      static final Codec<Pin> PIN = Codec.object(Pin::new,
          Codec.field("x", Codec.LONG, Pin::x),
          Codec.field("z", Codec.LONG, Pin::z));
      ```

      BeCom is built as modern Java bytecode (`enableModernJavaSyntax = modern`), so a record does the job:
      `record Pin(long x, long z) {}`.
- **State fields are `Key<T>`s**, declared once with a codec and a default:

  ```java
  static final Key<String> NOTE = Key.of("note", Codec.STRING, "");
  static final Key<List<String>> LINES = Key.of("lines", Codec.list(Codec.STRING), Collections.emptyList());
  ```

    - `state.get(NOTE)` returns a `String`, the default if the field is missing. A field that holds the wrong type
      throws `IllegalStateException`; that only happens when two keys disagree about one name.
    - `state.write()` returns a `MutableState`, under the rules of §4.1: `set(KEY, v)`, `update(KEY, fn)`,
      `remove(KEY)` (each returns the state, so they chain), and `list(KEY)` for a writable `List<T>` view that expires with the handle.
    - Values are decoded copies, immutable where the codec can make them so (lists and maps are). Changing a decoded
      object of your own class changes nothing; `set` it back. Immutable classes avoid the question.
- **Messages are `Msg<T>`s**, declared once. How one is made says which tree it lands in, and `T` is what it carries:

  ```java
  static final Msg<Void>      ADD    = Msg.on(ID, "add");                     // on.<id>.add, no data
  static final Msg<String>    EDIT   = Msg.on(ID, "edit", Codec.STRING);      // an input's text
  static final Msg<Long>      PICK   = Msg.on(ID, "pick", Codec.LONG);        // data bound by the widget
  static final Msg<String>    SET    = Msg.phone(ID, "set", Codec.STRING);    // inbox.phone.set
  static final Msg<String>    SET_RE = Msg.remote(ID, "set", Codec.STRING);   // inbox.remote.set
  static final Msg<Confirmed> CLEAR  = Msg.on(ID, "clear", Sys.CONFIRMED);    // a phone.confirm result
  ```

    - A handler for a `Msg<T>` gets a `Message<T>`: `msg.data()` is a `T`. A `phone` or `remote` message also has
      `msg.from()`, an `Address`.
    - **Widgets take the message type they produce.** `Ui.button(...).on(Msg<Void>)`, or `.on(Msg<T>, T data)` to
      bind data, as a list entry binds its row. `Ui.toggle(...).on(Msg<Boolean>)`, `Ui.input(...).on(Msg<String>)`
      (`Msg<Long>` for a number input), `Ui.slider(...).on(Msg<Double>)`. A value widget that also needs to say which
      one it is takes `Msg<Keyed<V>>` and a key: `Ui.toggle(...).on(SWITCH, "net")`, and the handler reads
      `msg.data().key()` and `.value()`. A mismatch is a compile error.
    - **Effects take the result type they produce.** `ctx.phone().confirm(title, text, Msg<Confirmed>)`,
      `ctx.net().send(to, Msg<T> target, T data, Msg<Sent> result)`, `ctx.timer().after(Duration, Msg<T>, T data,
      key)`. A `Msg<Void>` drops the data argument everywhere: `.on(ADD)`, `after(Duration, REMIND, key)`.
    - **System messages are constants in `Sys`**, typed by their fields: `Sys.APP_START` is a `Msg<AppStart>` with
      `reason()`, `Sys.APP_OPEN` a `Msg<AppOpen>` with `notice()`, `Sys.CALLS_KEY` a `Msg<CallsKey>` with
      `sneak()`, and so on through §4.2. Results are `Sent`, `Confirmed`, `Seen`, `Planned` and the rest, one per
      effect.
    - **Talking to another app**, you declare its message yourself: `Msg.remote("othermod_chat", "say",
      Codec.STRING)` is your copy of its contract. Nothing checks the two copies agree at compile time; the receiver
      checks the data when it decodes it.
- **What's left at run time** is the boundary, and only the boundary:
    - data from another app or a computer is decoded by the receiver's codec. Data that doesn't fit is never handed
      to the handler: the sender gets the verdict `bad_data` (§5.1), and the receiver's log gets a line;
    - `storage` is untyped files (`Value`); decode with a codec;
    - `Codec.VALUE` opts out wherever an app wants raw data.
- **The wire is the same as Lua's**, so a Lua app and a Java app can talk to each other: a message's data is in
  `msg.data`, a value widget's choice is in `msg.value`, a `Keyed` key is in `msg.key`, and a result's fields are
  where §6 puts them for Lua. The conformance suite checks this.

## 5. Messaging between apps

There are two ways to message another app, and each lands in its own tree (§4):

| effect | to | lands in | needs |
|---|---|---|---|
| `phone.send(name, data [, result])` | an app on the same phone | `inbox.phone` | — |
| `net.send(to, name, data [, result])` | an app on any phone, or a computer, over the network | `inbox.remote` | `net`, both ends |

Either way the name is named like any other message. **Its first segment is the target app's id.** The rest is the
handler's path in that app's `inbox.phone` or `inbox.remote`.

```lua
phone.send("maps.pin.add", {x, z})       -- this phone's maps app: inbox.phone.pin.add
net.send(1234, "chat.say", "hello")      -- phone 1234's chat app: inbox.remote.say
net.send(1234, "maps.pin.add", {x, z})   -- phone 1234's maps app: inbox.remote.pin.add
net.send(msg.from, "chat.say", "back")   -- reply to whoever sent msg
```

The receiver gets:

```lua
function inbox.remote.say(state, msg)
  -- msg.type == "chat.say"
  -- msg.from == {number = 4321, kind = "phone", app = "chat"}   (app = nil when a computer sent it)
  -- msg.data == "hello"
end
```

- Any app can message any app: same id or another, Lua or Java, phone or computer. The namespace is the address.
- A remote message needs `net` at both ends. A phone message needs nothing: it never leaves the phone.
- A `phone.send` message's `from` is `{number = this phone, kind = "phone", app = <sender id>}`. Reply with
  `phone.send`; `net.send(msg.from, ...)` would go over the network into the sender's `inbox.remote`.
- A phone message is delivered like a remote one, minus the network: it wakes a sleeping phone only if the receiver
  has `background`, and otherwise waits for the next wake.
- **Addresses** have the same shape everywhere: `{number, kind = "phone" | "computer", app}`.

### 5.1 Delivery acks

Every message is acknowledged **by the receiver**. A send's result arrives once the receiver's verdict is in, so the
sender never has to guess:

1. The sender's server routes the message. Sender-side failures come back at once: `denied`, `no_signal`,
   `no_such_number`, `unreachable`, `busy`.
2. The receiving runtime dispatches it and puts a verdict in that round's outbox:
    - `ok`: the inbox handler ran and returned;
    - `no_such_app`: the phone doesn't have that app;
    - `unhandled`: that tree has no handler at that path;
    - `refused`: a remote message, and the app doesn't have `net`, or the holder switched it off;
    - `bad_data`: a Java receiver's codec rejected the data (§4.5);
    - `crashed`: the handler threw.

    For `phone.send`, step 1 is skipped and step 3 is local: the verdict comes back the next round.
3. The verdict travels back over the network as a small message, at the return route's rate. The sender gets its
   result message with `ok = true` or `ok = false, reason = ...`.
4. With no verdict after `appAckSeconds` (config, default 10), the sender gets `timeout`. That means *unknown*,
   not *lost*: a sleeping phone that wakes later may still handle it. Receivers that care about duplicates dedupe on
   data.

Notes:

- A computer acknowledges a message when its program calls `receive()` and takes it. A message the program never
  takes times out.
- Sleep counts against the timeout. A message to a phone whose app isn't allowed to wake (`background` off) waits
  until the phone is next woken for another reason, and probably times out.
- The runtime sends verdicts itself, never the app. An app doesn't write ack code.
- A dropped message is logged at the receiver as a warning (§6.3).

## 6. Effects and queries

Effects are calls that **queue and return at once**. They throw on misuse. Results come back as messages.

The last argument is an optional *result message*: a name or a table, like `on`. When given, it comes back with
`ok = true`, or `ok = false, reason = "<code>"`. When it is not given, only failures come back, as `app.failed`.

**Queries** are synchronous and side-effect free. They answer **from the round's snapshot**, which the host keeps
current, so a query never costs a tick, and both runtimes see the same values in the same round.

- In **Lua**, effects and queries are globals: `net`, `phone`, `timer`, `storage`, `log`, `me`, `mod`, and the
  services of §6.8.
- In **Java**, they are the context's services: `ctx.net()`, `ctx.phone()`, and so on. Signatures mirror the Lua
  ones, one for one. **The context is valid only during the handler call it was passed to, on that round's
  worker.** Keeping it, or using it from another thread, throws.

```java
ctx.net().send(to, CHAT_SAY, "hello", SENT);              // CHAT_SAY: Msg<String>, SENT: Msg<Sent>
ctx.phone().notify("note", "Note", text);
ctx.timer().after(Duration.ofSeconds(30), REMIND, "remind");         // REMIND: Msg<Void>
Result<Value> saved = ctx.storage().read("state");
ctx.log().info("note set by {}", msg.from().number());
```

### 6.1 `net`

```lua
net.send(to, name, data [, result])
net.speed(to, result)              -- result required; ok adds `kbps`, `level`. denied, no_signal, no_such_number
net.storeSpeed(result)             -- the same, to the App Store; ok adds `kbps`, `level`, `mirror`. denied, no_mirror
```

- `to`: a number, or an address (e.g. a received message's `from`).
- `name`: `"<app id>.<path in its inbox.remote>"`. A malformed name throws.
- `data`: any plain value, up to `appMessageKB` serialized. Too big, a function or a cycle throws.
- `ok = true` means **the receiving app's handler took it** (§5.1).

**`net.speed(to, result)`** asks how fast data would go from this phone to `to` right now:

- `kbps`: the rate a `net.send` started now would get: the slower end's, the route's radio level's, and what the
  route's busiest link has left after calls and other data, the same `min` that `send` uses. A message of `n` bytes
  takes about `n / (kbps * 1024)` seconds.
- `level`: the route's signal level, 0–4.
- It's a reading of the moment, not a promise. Traffic changes, and a send a tick later may get less.
- It is an **effect with a result, not a query.** Queries answer from the round's snapshot (§6), and the snapshot
  can't hold a route to every number on the server. Finding a route is server work, done once per ask on the
  server thread. Returning it at once in Lua would cost a tick per call anyway (§0.3), so a result message costs
  nothing more.
- It needs `net`. It sends nothing, so it costs no battery beyond the round.
- In Java: `ctx.net().speed(to, Msg<Speed>)`, where `Speed` has `kbps()` and `level()`.
- Computers get the same reading, synchronously, from the card: `becom.speed(to)` (§11).

**`net.storeSpeed(result)`** is the same reading to the App Store: the rate a store download started now would get.
It follows the rule downloads follow now (`StoreService.reachNow`):

- every working App Store Mirror is a candidate, except a locked one whose owner isn't on the **phone owner's** team;
- a mirror counts only if a route reaches it with a signal level above none;
- each one's rate is the same `min` as `net.speed`'s: the slower end, the route's radio level, what the route has
  left;
- the fastest wins. `mirror` is its number, and an install started now downloads from it.

With no mirror in reach the result is `no_mirror`. It reads the same cached reach the store's pages use (`reach`,
fresh within a second), so asking often costs nothing extra. It needs `net`, not `store`: it only says how fast,
and shows nothing of the store. In Java: `ctx.net().storeSpeed(Msg<StoreSpeed>)`, with `kbps()`, `level()` and
`mirror()`. On the card: `becom.storeSpeed()` (§11).

### 6.2 `phone`

```lua
phone.notify(key, title, text [, result])   -- post or replace a notification (§8.7). denied
phone.clear([key])                          -- take one back, or all of the app's
phone.send(name, data [, result])           -- to an app on this phone: its inbox.phone (§5). no_such_app, …
phone.call(number [, result])               -- denied, not_foreground, in_call, no_holder, unreachable
phone.look(result)                          -- result required; ok adds `seen`. denied, not_foreground, nothing
phone.confirm(title, text, result)          -- a system yes/no over the app; ok adds `yes`. not_foreground
phone.consume()                             -- only inside app.back: keep the app open (§4.4)
```

`seen` is `{kind = "block", name, id, meta, x, y, z, distance}` or `{kind = "entity", name, x, y, z, distance}`.

Queries:

```lua
phone.number()     -- this phone's number
phone.signal()     -- level 0–4, name
phone.radio()      -- the Signal Analyzer's reading for the phone's band (§6.8's shape below) | nil
phone.time()       -- world time in ticks, as of this round
phone.foreground() -- whether this app is on screen
phone.rooted()     -- whether this phone is rooted (§7.1)
phone.limits()     -- {message = bytes, text = chars, digits = how many a phone's number has}
phone.notices()    -- this app's unread notifications: {key, title, text, time}…, oldest first
```

`phone.radio()` is `{served, sky, tier, budget, snr, level, name, losses = {distance, terrain, cover, weather,
noise}, via, via_tier, network, in_range}`: whether an antenna or the sky serves the band, the tier the link starts
with, its budget, what it loses and the SNR that's left, in dB, at `level` 0–4; and what the service comes through,
`"antenna"` (of `via_tier`), `"satellites"`, `"me"` or `"none"`, with an ME Phone's network and whether it's in
range.

### 6.3 `log`

```lua
log.debug(...)   log.info(...)   log.warn(...)   log.error(...)
print(...)       -- = log.info
```

- Arguments are `tostring`ed and joined by spaces, like `print`. Java takes a format with `{}` placeholders. Lines
  are capped at 128 chars.
- Each app has a ring buffer of its last `appLogLines` lines (config, default 100) **kept by the host**. It survives
  cold starts and crashes, which is when it's needed.
- Lines are shown, with their world time and level:
    - on the crash screen (the last few);
    - through `apps.log(id)` (§6.8), which Settings shows as an app's Log page.
- The host adds its own lines to an app's log: a dropped inbox message, an eviction, a crash's traceback, a slow
  round.
- Logging is part of the round's outbox. A chatty app costs CPU and buffer space, never ticks.

### 6.4 `timer`

```lua
timer.after(seconds, msg [, key])  -- once; wakes a sleeping phone (needs `background`), else fires on next wake
timer.every(seconds, msg [, key])  -- repeating, only while the app is on screen; floor 0.25 s
timer.cancel(key)
```

- Setting a key that is already set replaces it. One key names one timer, of either kind: an `after` set with an
  `every`'s key replaces it, and the other way round. A key is 1 to 64 characters.
- `seconds` is above 0, and `after` waits at most 30 days. An app has at most 64 `after` timers: one past that fails
  with `busy`.
- `after` is kept by the host and survives cold starts. If its message has no handler by the time it fires (after
  an app update), it is dropped and reported as `app.failed`.
- `every` runs inside the runtime: off `pullSignal`'s timeout in Lua; in Java, the host runs the app's round when one
  is due while it's on screen, its `every`s kept with its state (§1.4). It needs no round per firing beyond the
  redraw that follows it.
- Java takes a `Duration`. Whole seconds go out as an integer, as `timer.after(30, ...)` does in Lua, and anything
  finer as a float.

### 6.5 `storage`

The durable part of an app: the only thing besides timers, watches and the log that survives a cold start. It is
synchronous. In Lua it's the phone's own disk: OC's reads and writes are direct and cost no tick, while listing a
folder, making one and removing a file each cost one. So the OS lists each app's folder once, and keeps its files'
sizes as it writes; a `remove` is the one call that costs a tick. In Java it's the same directory, through the host.

```lua
storage.read(name)          -- value | nil (absent) | nil, "denied"
storage.write(name, value)  -- true | nil, "full" | nil, "denied"
storage.remove(name)        -- true | nil, "denied"
storage.list()              -- {names} | nil, "denied"
storage.used()              -- this app's bytes, the phone's free bytes | nil, "denied"
```

- **Values are plain data, tables included.** The runtime serializes them.
- Names are `[%w_%-%.]+`. A bad name throws.
- **No per-app quota.** Apps share the phone's disk (`phoneStorageKB`) with each other and with the installed apps
  themselves (§3.5), and `full` means the phone is full. `appStorageKB` goes away.
- `storage.used()`'s free bytes are what's left after the installed apps' sizes and every app's files.
- A file weighs its bytes, as the host counts it for the store and Settings. The OS refuses a write that doesn't fit
  with `full`, before writing anything. OC's own disk is built at twice `phoneStorageKB`: OC charges every file and
  folder a fixed cost besides its bytes, and the disk is only the backstop, never the rule.
- **Permissions are live.** A switch reaches the app in its next round, with `app.allowed`.

### 6.6 `me`

Access to the AE2 network an **ME Phone** is linked to, at a Security Station. It is **online** only while the device
is in the wireless range of one of that network's access points, by AE2's own range rule and boosters
(`MeAccess.gridInRange`). Reading and crafting only: nothing moves items in or out of the network.

**`me` works on every device.** An app that declares it installs and runs on any phone, ME or not. On a phone that
isn't a linked ME Phone it is simply never online:

- `me.online()` returns `false, "no_me"`;
- every effect fails with `no_me`;
- `me.connected` never arrives.

An app checks `me.online()` and draws accordingly. It never needs to know the phone's kind.

```lua
me.online()                         -- query: true, network name | false, reason ("no_me", "out_of_range", "no_power", "denied")

me.items(query, result)             -- a page of the network's stock
me.find(what, result)               -- one entry; amount 0 when there is none
me.status(result)                   -- power, storage, crafting CPUs

me.plan(what, amount, result)       -- ask AE2 for a crafting plan
me.craft(plan, result)              -- start a plan on a CPU
me.jobs(result)                     -- the jobs this app started that are still running
me.cancel(job [, result])

me.watch(what, limit, msg [, key])  -- a message when the amount crosses a limit
me.unwatch(key)
```

**Everything but `online()` is an effect.** A network can hold thousands of types, far too much to copy into every
round's snapshot. So reads go out as effects and come back as result messages, like a send.

**What things are:**

- An *entry* is `{key, kind, id, meta, name, amount, craftable}`.
    - `kind` is `"item"` or `"fluid"`.
    - `id` is `"modid:name"` for an item, or `"fluid:<name>"` for a fluid.
    - `amount` is a count for items and mB for fluids, as an integer.
    - `key` is an opaque string that also tells apart items differing only by NBT.
- `what` is a `key` from an entry, or an `id` string (`"minecraft:iron_ingot"`, `"gregtech:gt.metaitem.01:11305"`,
  `"fluid:water"`). An id names the item with no NBT.

**Reading:**

- `query` is `{kind, search, craftable, sort, page, per_page}`. Every field is optional:
    - `search` matches the item's name, case-insensitively;
    - `sort` is `"amount"` (the default) or `"name"`;
    - `per_page` is at most 64, and 16 when it's left out;
    - `page` past the last is the last, and a field a query has none of throws.

  The result message carries `items` (a list of entries), `page`, `pages` and `total`.
- `status`'s result carries:
    - `network`, the name;
    - `power = {stored, max, usage}`, in AE;
    - `storage = {items = {bytes_used, bytes_total, types_used, types_total}, fluids = {...}}`;
    - `cpus = {{name, busy, bytes, co_processors}...}`.

**Crafting:**

- `plan`'s result carries `plan = {id, target, amount, bytes, missing = {{entry, amount}...}, uses = {{entry,
  amount}...}}`.
    - AE2 computes plans in the background, so the result arrives when AE2 is done.
    - A plan with anything `missing` can't be started.
- `craft(plan.id)` starts it on a free CPU big enough for it, and its result carries `job`.
    - Reasons: `missing`, `no_cpu`, `expired` (the plan was made more than 60 s ago, or the network changed under
      it).
- An app follows its jobs through `me.job` messages. `jobs` lists the jobs it started that are still running, with
  `progress` from 0 to 1. Jobs the holder started from a terminal belong to nobody's app.

**Watches:**

- `limit` is `{below = n}` or `{above = n}`. The watch fires `msg`, with `entry` added, once when the amount
  crosses the limit, and re-arms when the amount crosses back.
- The host checks every `meWatchSeconds` (config, default 5), and only while the device is connected. A watch
  survives sleep and cold starts like `timer.after`.
    - With `background`, a watch firing wakes a sleeping phone, under the same throttle as data.
    - Without it, the watch fires on the next wake.
- An app may have `meWatches` watches (config, default 16). One past that throws.
- A watch starts armed: one set past its limit fires at the first check. It's set while the phone is out of range
  too, and its `key` replaces a watch the app set under it. Watches go with their app, and with a wipe.
- A `what` that names nothing the game has is `invalid`, for `find`, `plan` and `watch`. A plan AE2 can't work out
  at all is `missing`; one it hasn't worked out in 60 s is `timeout`.
- `cancel` of a job that isn't the app's, or has ended, is `nothing`. Jobs are followed while the server runs: after a
  restart they still craft, but no app hears of them.

**Rights:**

- `me` is an ordinary use (§7).
- **AE2 security applies on top.** The phone acts as its holder. Reading follows the same check AE2 makes before
  it opens a wireless terminal for that player: the link, the range and the power, and no permission
  (`WirelessRegistry.performCheck`). `plan`, `craft` and `cancel` need `CRAFT`, as AE2's crafting screens do.
  Where AE2 says no, the result is `denied`.

**Load:** each app may have one `plan` in flight and two reads (`items`, `find`, `status`) per second; past that,
`busy`. Every read hits the network's live stock, with no snapshots to go stale, and the limits are what keeps that
affordable.

### 6.7 `mod`: services

No app, Lua or Java, can look at the world directly. A mod exposes what its apps need as **services**, run on the
server thread:

```java
// The mod, at init. The handler runs on the SERVER thread, and may look at the world.
BeComApps.service("examplemod.reactor", call -> {
    Reactor r = Reactors.of(call.holder(), call.data().getLong("id"));
    return r == null ? Result.fail(Reason.NOTHING) : Result.ok(Value.table("heat", r.heat(), "max", r.maxHeat()));
});
```

```lua
-- Any app, Lua or Java: an effect, with the answer as a result message.
mod.call("examplemod.reactor", { id = 42 }, "reactor.status")

function on.reactor.status(state, msg)
  if msg.ok then state.write().heat = msg.data.heat end
end
```

- A service name is `<modid>.<name>`, its own mod's. `BeComApps.service` throws for any other name, and for one
  registered already.
- The service gets the caller: the phone number, the app id, the holder, and whether the holder may manage the
  phone. It decides for itself whom to answer. The host only checks that the name exists, and returns `unhandled`
  when it doesn't; a name that isn't one is `invalid`.
- A service runs on the server thread, at most one call per tick per app. It must be quick; the host times it (§10.3).
    - An app may have 64 calls waiting on a phone; one past that is `busy`.
    - A service that throws, or answers null, answers `crashed`, and the server log gets its stack trace.
- **The other direction:** mod code pushes into an app with `BeComApps.post(number, msg, data)`, or
  `post(number, msg)` for a `Msg<Void>`. It is how a machine tells an app "the reactor is hot" without being asked.
    - `msg` is one of the app's `Msg.phone` messages: the post lands in its `inbox.phone`, from the phone itself
      (`from = {number, kind = "phone"}`, no app).
    - It is thread-safe, and queues the message for the app's next round, waking the phone for an app with
      `background`.
    - A phone without the app drops it, as there's no one to tell. Data over `appMessageKB` is dropped, and the
      server log says so.

### 6.8 Services of the system uses

Each needs its use (§7). They come with the built-ins that use them (§14.2, steps 6 and 7); BeCom OS has none of them
yet.

```
contacts.list()                        -- {number, name, kind}…                          query
history.list()                         -- {time, number, name, direction, unseen, player}…  query
history.seen([result])                 -- marks missed calls seen                        effect

calls.current()                        -- {state, other = {number, name}, members = {{number, name, level,
                                       --  ringing}…}, video = {capable, call, front, rear, rear_possible,
                                       --  active}} | nil
                                       -- state: "ringing_in", "ringing_out", "connected"
calls.answer([result])   calls.decline([result])   calls.hang_up([result])
calls.dial(number, {video = bool} [, result])     -- not only while on screen, unlike phone.call
calls.add(number [, result])
calls.cameras(front, rear [, result])

settings.get()                         -- {on, silent, dnd, hidden, saver, warns, camera_key, video_corner, call_app}
settings.set(key, value [, result])
settings.blocked()                     -- {player, name}…                                 query
settings.block(number_or_player [, result])   settings.unblock(player [, result])

apps.list()                            -- {id, name, version, author, about, accent, icon, runtime, origin,
                                       --  where, uses, allowed, background, missing, slow, woke, eu, size,
                                       --  files, room}…
apps.allow(id, use, on [, result])   apps.background(id, on [, result])   apps.uninstall(id [, result])
apps.log(id)                           -- that app's ring: {time, level, text}…            query
apps.battery()                         -- {charge, max, standby, call, charging, saving, uses = {{name, share}…},
                                       --  apps = {{name, share}…}}

store.query(tab, text, page, result)   -- tab: "popular" | "new" | "installed"; ok adds apps = {{id, name,
                                       --  version, author, about, installs, size, installed, icon, accent, uses,
                                       --  days, team, reported, mod}…}, page (from 0), pages, total,
                                       --  downloading, progress
store.install(id [, result])   store.report(id, why [, result])
```

- **Contacts are derived**, not stored: they are the phones in reach (`calls.reachableFrom`), as today.
- `settings.blocked()`, `apps.list()` and `apps.log(id)` are `denied` unless the holder is the phone's owner or of
  their team, as the old screens showed them nothing.
- **The video corner is the server's**: one of the phone's settings, which `HudPacket` carries to the holder's
  client with the HUD (§8.6). Nothing of it is a client setting any more.
- **`call_app`** is the phone's call app (§9.3). It's set through `settings.set("call_app", id)`, so only an app
  with `settings` (a Settings app) can choose it.
- **`apps.allow` on a root use** works only on a rooted phone, for its owner (§7.1).

## 7. Uses and root

| use          | grants                                                                                              | kind     |
|--------------|-----------------------------------------------------------------------------------------------------|----------|
| `net`        | send and receive messages                                                                           | ordinary |
| `notify`     | notifications, and with them the tile's badge and the home cards (§8.7)                             | ordinary |
| `storage`    | the app's files                                                                                     | ordinary |
| `call`       | `phone.call` while on screen                                                                        | ordinary |
| `camera`     | `phone.look` while on screen                                                                        | ordinary |
| `background` | wake the phone for data, timers and watches                                                         | ordinary |
| `me`         | the linked AE2 network (§6.6)                                                                       | ordinary |
| `contacts`   | read the holder's contacts                                                                          | ordinary |
| `history`    | read the call history, mark missed calls seen                                                       | ordinary |
| `hud`        | draw on the HUD (§8.6)                                                                              | ordinary |
| `calls`      | the call: answer, decline, hang up, add someone, cameras, video tiles                               | **root** |
| `settings`   | the phone's switches and the blocked list                                                           | **root** |
| `apps`       | other apps: list them, switch their uses and background, uninstall, read their logs, battery shares | **root** |
| `store`      | browse, search, install from and report to the App Store                                            | **root** |

- **Ordinary** uses are on by default, and the holder can switch each one off.
- **Root** uses:
    - On an **unrooted** phone, only BeCom's own apps have them. Any other app that declares one installs, but the
      use shows as "needs a rooted phone" and every call into it gets `denied`.
    - On a **rooted** phone, any app can have them, Lua or Java, once the owner grants them (§7.1).
- **The holder's rights still apply.** A use is about what the *app* may do. The server also checks what the *player*
  may do, as `Ownership.mayManage` does today. A teammate holding someone else's phone gets `denied` from
  the store.

### 7.1 Rooting

There is no admin list of trusted apps. Trust is a property of the *phone*, decided by its owner, from a computer:

- **Rooting:**
    - `becom root <number>` on a computer with a BeCom Card asks the phone.
    - The phone's **owner** confirms on the phone, with a prompt that says it wipes everything.
    - If `allowRoot` (config, default true) is off, the request fails with `denied` before anything is asked.
- **Unrooting:** `becom unroot <number>`, with the same confirmation. Unrooting is always allowed, whatever
  `allowRoot` says.
- **A root or an unroot wipes the phone.** Gone:
    - every installed app, with its state, storage, timers, watches, log and notifications;
    - the call history and the blocked list;
    - every setting, back to its default;
    - every root grant.

  Kept: the number, the owner, the phone's kind, its battery charge, its ME link. Contacts aren't stored, so they
  aren't wiped.
- **A rooted phone comes with no apps at all**, not even Phone or the App Store. Everything is installed
  deliberately:
    - `becom root install <app id> <number>` installs any registered Java app, BeCom's own included
      (`becom root install becom_dialer 1234`), with the owner confirming on the phone.
    - `becom install` works for Lua apps as on any phone.
    - Once an App Store app is installed, the store works too.
- **Granting root uses:**
    - Every install starts with its root uses off, BeCom's own preinstalled ones aside, and an update turns off a root
      use its old version didn't have.
    - The install prompt on a rooted phone lists the app's root uses as switches the owner sets there, each with a
      line saying plainly what it lets the app do. They start as the installed version has them.
    - Only the owner's answer sets them: a teammate's accepted install leaves them as they were.
    - Later changes go through `apps.allow`, so they need an installed app holding `apps` (a Settings app).
- **Unrooting** brings BeCom's own apps back, freshly installed. They cold start with `reason = "install"`.
- A rooted phone shows it: a `#` chip in the status bar, a line in its tooltip, and `phone.rooted()`.
- **If `allowRoot` is switched off** while phones are rooted, they stay rooted and keep their apps, but root uses
  are denied until the owner unroots. Nothing is wiped behind anyone's back.
- **Who's asked:** root, unroot and root install go to the owner only, holding the phone; with someone else holding
  it, the request is `denied`. Rooting a rooted phone, or unrooting an unrooted one, is `invalid`; a root install onto
  an unrooted phone is `denied`.

## 8. Widgets

Constructors under `ui` in Lua, and the same names as builders under `Ui` in Java. Each takes a table, or a single
string for its `text`.

- **Unknown fields, wrong types and unknown values throw.** One validator in `AppTree` is the authority for both
  runtimes. The Lua OS's own checks exist only to point at the right Lua line.
- Text over `limits().text` is cut with a visible `…`, never silently.
- **No free drawing.** There is no canvas and no raw colour. A layout an app can't make from these widgets is a
  missing widget, added for everyone.

Shared fields:

- `text` is what the widget says, `value` is its state, `on` is what it sends.
- `tone` (on text, badges, bars and sub-lines) is one of `plain`, `dim`, `good`, `info`, `warn`, `bad`, `accent`.
  `accent` is the app's manifest accent.
- `style` (on buttons) is one of `plain`, `go`, `warn`, `danger`, `on`, `flat`, `key`.
- `enabled = false` dims any interactive widget and makes it still.
- `key` names a widget across redraws (§10.1). It is **required on interactive widgets inside a `list`**; a missing
  one throws. Keys must be unique within a view, and a duplicate throws.
- `glyph` (on buttons, entries, badges and controls) names one of BeCom's built-in glyphs: `phone`, `contacts`,
  `recent`, `signal`, `settings`, `store`, `app`, `add`, `camera`, `rear`, `cross`, `back`, `network`, `notify`,
  `missed`, `incoming`, `outgoing`, `block`.

### 8.1 The page

`view` returns a page:

```lua
ui.page { title = "Settings", ...body..., foot = { ui.button { text = "Uninstall", style = "danger", on = "x.rm" } } }
```

- `title` is drawn in the app bar, on the manifest's `accent`. It's per page: "Add who?", "Settings of Notes".
- `bar = false` drops the app bar, leaving only the status bar over the page, as the incoming-call screen has it.
- `tone` tints the whole page's background, as the incoming-call screen's dark green (`good`).
- `foot` is pinned to the bottom of the screen: the dialer's Call, an app's Uninstall, the store's Report.
- A plain list of widgets is shorthand for `ui.page { title = <the app's name>, ... }`; in Java, `Ui.page(widgets...)`.

### 8.2 Layout

| constructor  | what                                                      | fields                                    |
|--------------|-----------------------------------------------------------|-------------------------------------------|
| `ui.row`     | children side by side, sharing the width                  | `{...}`, `gap`                            |
| `ui.column`  | children stacked (for columns inside a row)               | `{...}`                                   |
| `ui.grid`    | children in a grid, row by row                            | `{...}`, `columns`                        |
| `ui.section` | the boards' small-capitals heading, and the rows under it | `text`, `{...}`                           |
| `ui.list`    | rows that scroll, or turn pages                           | `{...}`, `rows` (visible height), `paged` |
| `ui.divider` | a line                                                    | —                                         |
| `ui.space`   | empty space                                               | `size`                                    |

- The page's body is a column.
- Rows, columns, grids and sections nest up to 4 deep. Lists don't nest in lists.
- `paged = true` shows a "1 / 3" count at the list's foot, and the wheel turns pages. Paging happens on the client,
  with no round trip.

### 8.3 Display

| constructor   | what                                                                         | fields                                                       |
|---------------|------------------------------------------------------------------------------|--------------------------------------------------------------|
| `ui.heading`  | a title                                                                      | `text`                                                       |
| `ui.text`     | wrapped text                                                                 | `text`, `tone`, `small`, `align` (`left`, `center`, `right`) |
| `ui.big`      | big text with small text on its baseline (`85%` "of 744k EU")                | `text`, `sub`, `tone`                                        |
| `ui.value`    | the boards' row with a grey value on the right ("14 times")                  | `text`, `value`, `tone`                                      |
| `ui.badge`    | a small coloured chip                                                        | `text`, `tone`, `glyph`                                      |
| `ui.progress` | a bar                                                                        | `text`, `value` (0–1), `tone`                                |
| `ui.share`    | a bar row: icon, name, bar, value on the right (battery uses, signal losses) | `image`, `text`, `value` (0–1), `label`, `tone`              |
| `ui.meter`    | a vertical gauge, as for energy or fluid                                     | `text`, `value` (0–1), `tone`                                |
| `ui.bars`     | signal bars, small or big, in the level's colour                             | `level` (0–4), `big`                                         |
| `ui.chart`    | a sparkline or bars                                                          | `values`, `kind` (`"line"` or `"bar"`), `min`, `max`, `tone` |
| `ui.item`     | an item's icon, name and count                                               | `item` (`"modid:name[:meta]"`), `text`, `value`              |
| `ui.face`     | a player's head                                                              | `player`, `text`                                             |
| `ui.image`    | pixel art, as the app icon; `#` cells take `tone`                            | `rows` (up to 32×32), `scale`, `tone`                        |
| `ui.appicon`  | an app's icon on its accent square                                           | `app` (an id), `size` (`small`, `medium`, `large`)           |
| `ui.time`     | a moment, kept current on the client: "now", "5 min ago", or a clock time    | `at` (ms), `style` (`"ago"` or `"clock"`)                    |
| `ui.duration` | "2 h 35 min", "39 min", "for ever"                                           | `minutes`                                                    |
| `ui.display`  | the dialer's typed number: big digits and a cursor                           | `text`, `cursor`                                             |
| `ui.video`    | the call's video tiles; needs `calls`                                        | —                                                            |

### 8.4 Interactive

| constructor  | what                                                                                                                                                                                                 | fields                                                                                 |
|--------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------|
| `ui.button`  | a button; can fill as a progress bar (a download)                                                                                                                                                    | `text`, `on`, `style`, `glyph`, `progress` (0–1), `enabled`                            |
| `ui.link`    | text that lights on hover                                                                                                                                                                            | `text`, `on`                                                                           |
| `ui.entry`   | the boards' row (below)                                                                                                                                                                              | see below                                                                              |
| `ui.toggle`  | the boards' row with a pill on the right                                                                                                                                                             | `text`, `sub`, `value`, `on`, `enabled`, `padded`                                      |
| `ui.control` | a square with a glyph and its name under it, lit when on (the call's controls); `large` is the incoming screen's Answer and Decline, with the keys that do the same drawn as key caps under the name | `glyph`, `text`, `value`, `style`, `on`, `enabled`, `large`, `keys` (`{"Shift", "N"}`) |
| `ui.input`   | a text field; `search` draws as the store's box                                                                                                                                                      | `value`, `hint`, `kind` (`"text"`, `"number"`, `"search"`), `on`                       |
| `ui.slider`  | a number in a range                                                                                                                                                                                  | `text`, `value`, `min`, `max`, `step`, `on`                                            |
| `ui.stepper` | − value +                                                                                                                                                                                            | `text`, `value`, `min`, `max`, `step`, `on`                                            |
| `ui.choice`  | one of a few; `columns` lays them out as a grid (the video-corner picker is a 2×2 choice)                                                                                                            | `value`, `options` (`{{key, text}, ...}`), `columns`, `on`                             |
| `ui.tabs`    | a tab strip, underlined in the accent; the app draws the chosen tab's content under it                                                                                                               | `value`, `options`, `on`                                                               |
| `ui.pager`   | "1 / 3" for pages the app fetches (the store's results)                                                                                                                                              | `page`, `pages`, `on`                                                                  |

**`ui.entry`** is the boards' row. Every part is optional except `text`:

- lead: `player` (a face), `chip` (a short label, as the TEL chip), `item`, `app` (an app icon), `glyph`, or `bars`;
- `text`, with `inline` after it in smaller grey (a contact's number);
- `sub`: a grey line under it, which wraps twice; `sub_tone` colours it (a missed call in red);
- trail:
    - `chevron` (with an optional `count` before it);
    - `badge` (`{text, tone}`, as "ringing");
    - `action` (`{glyph, on}`: the round call button);
- `on` for a tap; `menu = {{text, on, tone}...}` for the right-click menu;
- `padded` for the Battery and app-settings boards' taller rows; `enabled`.

All interactive widgets are **controlled**: the widget shows `value` as the app last drew it, and a change only
sticks once the app's handler stores it and the next view says so. Typing in an `input` is the exception: the text
is local to the client until Enter.

### 8.5 The renderer

**It is new code.** Today's paint helpers (`PhoneUi.row`/`paddedRow`/`section`, `PhoneLists.paintRow`/`paintFoot`/
`paintMenu`, `PhoneSettingsPages.pill`/`linkRow`/`useRow`/`termRow`, `PhoneAppPages.icon`/`paintInstallButton`/
`flat`, `PhoneUi.paintControl`/`goButton`, the keypad) are unreadable, and none of them moves over. They are the
**reference** for the layout: their sizes, spacing and colours are read off once, into the style, and they are
deleted with their pages (§14.2).

Its shape, in `gui/phone/widget`:

- **`PhoneStyle`** holds every measure and colour the renderer uses: paddings, row heights, the gaps, the tone
  colours, the button styles. One for the screen, one for the HUD. **No widget class has a magic number.** Changing
  the look of every row is one edit.
- **One class per widget kind**, all implementing one small interface:

  ```java
  interface WidgetPainter {
      Size measure(AppTree.Node node, float max, Layout.Measure m);   // pure: no GL, no state
      default boolean stretches(AppTree.Node node) { return false; }  // shares a row's room
      default void place(AppTree.Node node, String at, Box box, Layout.Place p) {}  // children, click boxes
      void paint(AppTree.Node node, Box box, Canvas canvas, Look look);
  }
  ```

  `Layout.Measure` has the style, the font text is measured in, the time and what only the client knows (a key
  cap's width). `Look` has the style, the app's accent, the hover and the client's state of the view.

  A painter knows its own widget and nothing else. Containers (`row`, `column`, `list`, `section`, `page`) only
  arrange their children's boxes; they never draw a child's parts.
- **Two passes, never mixed:** a layout pass turns the tree into boxes (`measure`, then place), and a paint pass
  draws the boxes. Paint never changes layout.
- **Clicks hit the layout, not the paint.** The layout pass leaves a list of boxes with the message each one sends,
  and a click is a lookup in that list. Hover comes from the same list. No painter handles input.
- **Layout is unit-tested without a client:** `measure` and placement are pure, so a test builds a tree and checks
  the boxes. A screenshot review only checks the look.
- **Small files.** A painter that grows past a screen or two is doing two jobs, and is split.
- Each built-in's port is reviewed against a screenshot of its old page, side by side. "The same" means the same
  layout, not the same pixels.
- Hover highlights are the renderer's business, never asked for.
- A row gives what has a width of its own (text, a badge, a key cap) that width, left to right, and shares what's
  left among what stretches (buttons, fields, lists, rows that stretch). A widget switched off is dimmed by the
  renderer and takes no clicks.
- The signal bars' and the key cap's shapes are `Paint`'s, as the shell draws them too; the renderer uses those.

### 8.6 The HUD

An app draws on the player's HUD through a second surface:

```lua
function app.hud(state)
  if not state.ringing then return nil end
  return {
    ui.hud { anchor = "corner", border = "good",
      ui.row { ui.text { text = state.ringing.name .. " is calling" },
               ui.text { text = tostring(state.ringing.number), tone = "dim" } },
      ui.row { ui.keycap { bind = "phone" }, ui.text { text = "Answer", tone = "good" },
               ui.keycap { bind = "sneak" }, ui.text { text = "+" }, ui.keycap { bind = "phone" },
               ui.text { text = "Decline", tone = "bad" } },
    },
  }
end
```

- **`hud(state)` returns a list of panels**, or nil for none. It is optional, and needs the `hud` use. The holder
  can switch an app's HUD off like any use.
- **A panel** is `ui.hud { anchor, when, border, ...widgets }`:
    - `anchor`:
        - `"top_left"`, `"top_right"`, `"bottom_left"` or `"bottom_right"`;
        - `"corner"` (the default), the phone's `video_corner` setting, resolved on the client. It shares that
          corner's stack with panels anchored there by name;
        - `"hotbar_right"`, beside the hotbar, past the OS's signal bars (§9.2). Panels there stack rightwards,
          bottoms level with the bars';
        - `"hotbar_above"`, over the armour and health rows, centred. Panels there stack upwards.
    - `when`:
        - `"carried"` (the default): while the phone is anywhere in the player's inventory or a bauble slot;
        - `"held"`: only while it's in hand. This is decided on the client each frame, so scrolling the hotbar doesn't
          wait for a round.
    - `border`: a tone for the panel's edge (`"plain"`, grey, by default), or `"none"` for no box at all, as the
      OS's hotbar bars are drawn.
- **Panels at the same anchor stack** away from their corner, in order: the call app's first, then other apps by
  install order, then each app's panels in the order it returned them. That is how the ring notice sits under the
  video window: both are the call app's, at `"corner"`.
- At most `hudPanels` panels show at each anchor (config, default 3). The rest wait. A `held` panel that isn't
  showing takes no place.
- **The HUD's widgets** are a subset, drawn at the HUD's scale in the HUD board's style:
    - `text`, `badge`, `bars` (with `word = true` for the level's name over them), `progress`, `value`, `face`,
      `item`, `image`, `row`, `column`;
    - `video`, the call's video tiles; it needs `calls`;
    - **`ui.keycap { bind }`**, new and HUD-only: a key cap showing the player's *own* binding, resolved on the
      client. `bind` is `"phone"` (BeCom's Phone key) or `"sneak"`.

  Anything else in a panel throws. The HUD takes no clicks; keys reach apps as `calls.key` (§9.3).
- **Which phone's HUD shows.** A player may carry several phones; only one's apps draw the HUD: **the first one
  carried**, in the order hotbar, then inventory, then bauble slots. Being held or in a call doesn't move a phone up
  that order. A call on any other phone shows nothing on the HUD: no ring notice, no video window. To see it, move
  that phone up.
- **Cost:** a HUD tree is sent when it changes and kept on the client until replaced. The phone needn't stay awake
  to show it, and it draws nothing on the battery.
- The HUD hides behind any open screen except chat, and with F1, as Minecraft's own does.

### 8.7 Notifications, tiles and home cards

A home tile is the app's icon (from its manifest) and a badge with its count of unread notifications. There is
nothing for the app to draw: the badge and the home cards come from its notifications.

```lua
phone.notify("missed." .. call.time, "Missed call", call.name .. ", " .. call.number)
phone.clear("missed." .. call.time)   -- called back from elsewhere: take it back
```

- **A notification** is `{key, title, text}`, posted by the app with `phone.notify`. It needs `notify`.
    - **`key`** names it within the app. Posting a key that's already there replaces it in place, still unread: a
      chat app that keys by sender shows one card per sender, with the latest line.
    - `title` and `text` are capped at `phone.limits().text`.
- **They're kept by the host**, per phone and per app, not by the app. They survive sleep, cold starts, crashes and
  server restarts (§1.4), so an app needn't be running for its badge to show. A root or unroot wipes them.
- **Unread until read.** A notification leaves the phone when:
    - the holder opens the app, any way: every notification it has is read. The app gets `app.open`, and
      `phone.notices()` in that round still lists what was just read, so it can act on it;
    - the holder taps its home card: the same, with `app.open { notice = key }`;
    - the app takes it back with `phone.clear(key)`, or all of its own with `phone.clear()`;
    - the app is uninstalled, or `notify` is switched off.

  There is no read list. A read notification is gone.
- **The badge** on the tile is the app's unread count, `9+` past nine, in the shell's own red. An app sets no tone or
  text for it.
- **The home cards** at the foot of the home screen are the newest `homeNotices` unread notifications across all
  apps (config, default 2), newest at the bottom. Each shows the app's name and icon, the title and the text.
- At most `appNotices` notifications per app are kept (config, default 20). Posting past that drops the oldest.
- **Chat:** a new key also goes to the holder's chat, at most once every `CHAT_EVERY_TICKS`, as today, so an app
  can't flood it. A replacement doesn't.
- In Java: `ctx.phone().notify(key, title, text)`, `ctx.phone().clear(key)`, `ctx.phone().notices()`.

## 9. BeCom's own apps, and the shell

### 9.1 The built-ins

| app       | id               | uses                                                           | what it replaced                                                                                            |
|-----------|------------------|----------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------|
| Phone     | `becom_dialer`   | `calls`, `contacts`, `hud`                                     | `PhoneUi` dialer, incoming-call and call pages; HUD: `ClientPhone.onOverlay`, `VideoRenderer.onOverlay`     |
| Contacts  | `becom_contacts` | `contacts`, `calls`, `settings` (block)                        | `PhoneLists.paintContacts`                                                                                  |
| Recent    | `becom_recent`   | `history`, `calls`, `settings` (block), `notify`, `background` | `PhoneLists.paintRecent`; the missed badge and card, as notifications (`PhoneUi.newMissed`, `paintNotices`) |
| Signal    | `becom_signal`   | —                                                              | `PhoneSettingsPages.paintSignal`                                                                            |
| Settings  | `becom_settings` | `settings`, `apps`                                             | `PhoneSettingsPages`, `PhoneAppPages` (installed, app settings, battery, logs)                              |
| App Store | `becom_store`    | `store`, `apps`                                                | `PhoneAppPages` (store, store app)                                                                          |

- They are Java apps in `com.enn3developer.becom.apps.builtin`, registered by BeCom itself, using only the public
  API. **No built-in may reach past the API into BeCom's internals.** If one needs something the API doesn't have,
  the API grows, for everyone.
- On an unrooted phone they're preinstalled, can't be uninstalled, hold their root uses, and take no slot of
  `appsPerPhone` (§3.5). On a rooted phone they're installed or not like any other app (§7.1).
- The "Add to call" picker is the Phone app's own page, using `contacts`.
- They lose their translations: nothing on a phone is translated (§2). Their text becomes plain English.
- **Recent's missed calls** are ordinary notifications. On `history.changed` it posts one per new missed call,
  keyed by the call's time; that count is the badge, and the newest is the card, as now. On `app.open` it calls
  `history.seen()`, which today's `MISSED_SEEN` does when the Recent page opens.

### 9.2 The shell

The shell isn't an app. It's hand-painted, in plain English like everything else on a phone (§2):

- the body and the status bar (with the `#` chip on a rooted phone);
- the **signal bars by the hotbar** (`SignalBars`), as now: the call's level during a call, otherwise the phone's
  service while it's held, with the level's word over them. They're the OS's, like the status bar, so a rooted phone
  with no call app still shows its service;
- the home screen: its grid of tiles (icon and unread badge) and the home cards, from the apps' notifications (§8.7);
- the install, publish and root prompts from computers;
- the off screen;
- Back and Home.

It works whatever apps are installed, crashed or missing. The incoming-call screen is **not** shell: it belongs to
the call app (§9.3).

- **After the move:**
    - `PhoneView` shrinks to what the shell needs: number, whether a call is up (for the status bar), battery,
      signal, prompts, the installed apps with their unread counts, and the home cards.
    - `PhoneActions` shrinks to the shell's own (power, prompt answers), plus `app_open`, `app_close`, `app_event`,
      `app_back` and `app_key`.
- **Desk phones** (`DeskPhoneUi`, the Telephone and the Videophone) run no apps, and are out of scope, their
  translations included.
- The chat line a new notification sends (§8.7) is plain English too: `[Notes] Note from 1234: hello`.

### 9.3 The call app

Calls, incoming ones included, belong to one app: the phone's **call app** (`call_app`, §6.8).

- **Which app it is:**
    - On an unrooted phone it's always `becom_dialer`.
    - On a rooted phone it's whatever a Settings app chose with `settings.set("call_app", id)`, among the installed
      apps with `calls` granted.
    - Until one is chosen there is none. So a rooted phone takes calls only once it has both a call app and a
      Settings app to choose it with.
    - If the call app is uninstalled, or its `calls` grant is switched off, there is none again, until it's back:
      the choice stays.
- **No call app, no ring.** A call to a phone with no call app doesn't ring there. The caller is told the phone is
  unreachable, as for a phone that's switched off. The call still goes into the phone's history as missed, so a
  call app installed later sees it.
- **An incoming call:**
    - The shell brings the call app to the foreground, over whatever is on screen. That app gets `app.close`, and
      the call app gets `app.open` and then `calls.incoming`.
    - The call app draws the ringing screen with widgets (`ui.page { bar = false, tone = "good" }`, `ui.face`,
      `ui.big`, two `large` controls), and answers or declines with `calls.answer()` and `calls.decline()`.
    - While a call rings, the shell keeps the call app in front: Home and Back go to the call app, as `app.back`, and
      don't leave it, and no other app opens.
    - With the phone's screen closed nothing comes forward, and the call app still hears `calls.incoming`: the ring
      is its HUD's.
- **Calls going out or connecting:** the shell brings the call app forward too, as the old call page came. A call
  started from Contacts or Recent therefore lands in the call app, with no app-to-app navigation needed.
- **The screen opens on the call app** while a call rings or runs.
- **The call app hears of its call wherever it is**, without `background`: `calls.changed` reaches it as it would
  a background app, and the phone stays awake while anything waits for it, so the news of a call's end reaches its
  HUD too.
- **The Phone key** (`PhoneKeyPacket`):
    - While a call rings or runs, it goes to the call app as `calls.key { sneak }`. The app decides what it means:
      `becom_dialer` answers, rejects with sneak, and hangs up during a call, as `calls.phoneKey` does now.
    - Otherwise it opens the phone screen, as now. With no call app, it does nothing during a call.
- **The call's HUD** is the call app's `hud` surface (§8.6). `becom_dialer`'s draws what the client drew before:
    - the ring notice, with the holder's own keys;
    - the video corner window (`ui.video` at `"corner"`), the notice stacked under it.

  On a rooted phone with no call app there is no call HUD, as there is no ring. The signal bars aren't the call
  app's: they're the shell's (§9.2).

## 10. Runtime internals

### 10.1 Lua: the OS ↔ server round

The app never sees this. Because every call costs a tick (§0.3), there is effectively one call:

```lua
local inbox = becom.round(outbox)
```

The **outbox** holds everything since the last round:

- for each app whose flag was set: its view `{rev, tree}` if it's on screen, and its HUD;
- effects `{id, effect}`;
- log lines `{id, level, text}`;
- crashes `{id, trace}`;
- verdicts on the inbox messages handled this round `{message id, ok or reason}`;
- evictions.

The **inbox** returns everything waiting:

- clicks `{rev, key or path, value}`, Back and keys;
- remote messages;
- effect results, and the acks for this phone's sends;
- timer and watch firings;
- opens and closes;
- use switches and grants;
- the snapshot the queries answer from.

Rounds:

- **Signal:** `becom_wake`, with no data. It means "call `round`". The OS also runs a round whenever its outbox is
  non-empty.
- **Other calls:** `becom.ready()` on a cold boot, which returns what the OS checks apps by: the widget schema and
  the system's messages (`AppTree.schema()` and `AppTree.system()`), so both have one owner, on the server; and
  `becom.source(id)` when loading an app, which returns the whole package, `{["main.lua"] = ...,
  ["ui/compose.lua"] = ...}`, in one call. Neither happens per message.
- **Click addressing** (both runtimes): every interactive widget is addressed by its `key` if it has one, otherwise
  by its position path (`"3.2"`), at the view revision it was drawn at.
    - A stale click whose `key` still exists is delivered.
    - A stale positional click is dropped.
    - Inside lists, keys are required (§8), so list clicks always survive redraws.
- **Permissions** are checked by the host when it runs an effect, against the switches as they are now.

### 10.2 Java: the worker round

- The host builds the same inbox and hands it to a worker. The worker runs the handlers in order, then `view` if
  the flag was set, collecting effects, log lines and verdicts into the outbox.
- The `AppContext` and every write handle are bound to that round and that worker thread. Use outside either throws
  `IllegalStateException`.
- Java state is persisted by the host in the phone's saved data, as plain data, after each round that called
  `write()`.

### 10.3 Trust and performance

- **A slow round doesn't stall the server**, in either runtime. It only delays that app's next round. The host
  times every Java round:
    - over `appSlowMillis` (config, default 50) it logs a warning to the app's log and the server log;
    - repeated offenders are marked `slow` in `apps.list()`.
- **A Java round stuck for `appHangSeconds`** (config, default 10) marks the app *hung*.
    - The app shows as crashed, and its messages stop being delivered.
    - Its worker is written off, because a stuck thread can't be stopped safely. The pool replaces it, up to a cap.
    - The stuck thread is lost until it returns by itself, and the server log says which app it was.
    - Messages waiting for it on every phone are answered `crashed`, and new ones are refused the same way. Its timers
      wait, and never wake the phone.
    - If the stuck round does return, the app is no longer hung. What the round did is thrown away, and the app
      cold-starts with reason `"crash"`.
- **Services** run on the server thread, so a slow service *does* stall the tick. The host warns about any over
  `appSlowMillis`. A mod's services are its own responsibility, like any of its tile entities.
- **The honest boundary.** The API's restrictions stop *mistakes*:
    - expired contexts and handles;
    - wrong-thread use;
    - read-only state;
    - `view` without effects;
    - permission checks in the host.

  They are not a sandbox against hostile mods. A mod is trusted code and can do anything the JVM can, as with every
  Forge API. Lua apps *are* sandboxed, by OC.

## 11. BeCom Card (computers)

```lua
becom.number()                     -- number | nil, "no_number"
becom.signal()                     -- level 0–4, name
becom.wired()                      -- boolean
becom.send(to, name, data)         -- name: "<app id>.<path in its inbox.remote>". request id | nil, code[, why]
becom.speed(to)                    -- kbps, level | nil, code: what a send to `to` would get now (§6.1)
becom.storeSpeed()                 -- kbps, level, mirror | nil, "no_mirror": the same, to the App Store
becom.receive()                    -- next message {type, from = address, data} | nil. Taking it is the ack
becom.install(to, package)         -- a Lua app: {[path] = source}, or one source for a one-file app. request id | nil, code[, why]
becom.publish(package)             -- the same. request id | nil, code[, why]
becom.root(to)                     -- request id | nil, code ("denied" when allowRoot is off)
becom.unroot(to)                   -- request id | nil, code
becom.rootInstall(to, appId)       -- a registered Java app, onto a rooted phone. request id | nil, code
becom.man([page])                  -- a page of BeCom's manual, or with none the list of them | nil, "nothing"
```

**The manual** is this API for the people who write apps and programs, a page a topic: `intro`, `manifest`,
`handlers`, `state`, `messages`, `ui`, `hud`, `net`, `phone`, `timer`, `storage`, `log`, `me`, `mod`, `system`, `uses`,
`root`, `reasons`, `card`, `becom` and `examples`.

- Each page is plain text, `assets/becom/man/<page>.txt`, laid out for an 80-column screen, and opens with its NAME
  line, `page - what it covers`, which the list of pages shows. `Manual` owns the pages and their order.
- `${name}` in a page is the server's tunable of that name, so the limits a page gives are the server's.
- `becom.man` is a direct callback: it costs no tick, and needs no number.
- `ManualTest` holds it to the API: every widget with its fields, every system message, reason and use, and every
  card callback; `manual_test.lua` every function an app calls.
- The tools disk's `usr/man/becom` points OpenOS's own `man becom` at it.

With an **ME card**, the computer gets the same ME access as an ME Phone (§6.6). It is online while the *computer* is
in its network's wireless range, and it acts, for AE2 security, as the player who linked the card.

```lua
becom.meOnline()                    -- true, network name | false, reason
becom.meItems(query)                -- {items, page, pages, total} | nil, code
becom.meFind(what)                  -- entry | nil, code
becom.meStatus()                    -- status table | nil, code
becom.mePlan(what, amount)          -- request id | nil, code; the plan arrives as becom_me_plan
becom.mePlanResult(request)         -- plan | nil, code
becom.meCraft(plan)                 -- job | nil, code
becom.meJobs()                      -- {job...} | nil, code
becom.meCancel(job)                 -- true | nil, code
becom.meWatch(what, limit, key)     -- true | nil, code; fires becom_me_watch
becom.meUnwatch(key)
```

- **Reads are synchronous** on the card, unlike in an app. A card callback can return nested tables and costs one
  tick, which is what an OC programmer expects from a component, and what OC's own AE2 drivers do.
- **Planning is asynchronous**, because AE2 plans in the background.
- **The linker.** AE2's Security Station doesn't say who linked an item (`ContainerSecurity` calls
  `setEncryptionKey` with no player), so a freshly linked card is *unclaimed*. The first player to hold it after the
  link records their AE2 player id on it. An unclaimed card in a computer gets `denied` from AE2 security until
  someone picks it up.

Signals, all flat:

- `becom_message(from_number, from_app, type)` is a doorbell. Call `receive()` for the data, because it may be
  nested.
- `becom_sent(request, ok, reason)`: a send's verdict (§5.1).
- `becom_install(request, number, result, why)`, `becom_publish(request, result, why)` and `becom_root(request,
  number, result)`, where `result` is `accepted`, `declined`, `timeout`, `denied`, `full` or `invalid`. `rootInstall`
  answers as `becom_install`.
- `why` is a sentence for a person, set with `invalid` (what's wrong with the app), `denied` and `full`; a program
  branches on `result`, never on it. `nil, "invalid", why` from a call is the same.
- `becom_me_plan(request, ok, reason)`: a plan is ready; call `mePlanResult(request)` for it.
- `becom_me_job(job, state)`: a job the card started is `done` or `cancelled`.
- `becom_me_watch(key, amount)`: a watch crossed its limit.
- `becom_me(connected, reason)`: the card came into or left its network's range.
- `mePlanResult` is `nil, "busy"` while AE2 works the plan out, and `nil, "nothing"` once it was taken, or for a
  request that never was. `meUnwatch` returns whether there was such a watch. A computer's watches and plans last
  while it runs.

A computer has no `inbox` tree. It gets every message and filters on `type` itself.

The `becom` CLI:

```
becom number                          this computer's number and signal
becom install <dir|file> <number>     offer a Lua app to a phone: a directory with main.lua, or one file
becom publish <dir|file>              publish a Lua app to the App Store, the same way
becom send <number> <app.path> <text> send to an app, or to a computer
becom listen                          print messages as they arrive, until Ctrl+C
becom root <number>                   root a phone (wipes it; its owner confirms)
becom unroot <number>                 unroot a phone (wipes it; its owner confirms)
becom root install <app id> <number>  install a registered Java app on a rooted phone
becom man [page]                      the manual: its pages, or one, through the pager
```

## 12. Reason codes

`denied`, `no_signal`, `no_number`, `no_such_number`, `no_such_app`, `unhandled`, `refused`, `bad_data`, `crashed`,
`unreachable`, `busy`, `full`, `not_foreground`, `in_call`, `no_holder`, `nothing`, `declined`, `timeout`,
`invalid`, `no_mirror`, `no_me`, `out_of_range`, `no_power`, `missing`, `no_cpu`, `expired`.

They are lower-case identifiers, never sentences, so apps can branch on them. An app that shows one to the holder
words it itself.

## 13. Examples

### 13.1 Notes, in Lua

```lua
local app = becom.app {
  api = 1, id = "notes", name = "Notes", version = "2.0",
  about = "A note kept on the phone, and a counter.",
  accent = 0x2a6aaa,
  uses = { "storage", "notify", "net" },
}
local on, inbox = app.on, app.inbox

local function save(state)
  storage.write("state", state)
end

function on.app.start(state)
  local saved = storage.read("state") or {}
  local s = state.write()
  s.note, s.count = saved.note or "", saved.count or 0
end

function on.notes.edit(state, msg) state.write().note = msg.value; save(state) end
function on.notes.add(state)
  local s = state.write()
  s.count = s.count + 1
  save(state)
end
function on.notes.clear(state, msg)
  if not msg.yes then return end             -- "no": no write(), no view
  local s = state.write()
  s.note, s.count = "", 0
  save(state)
end
function on.notes.ask_clear()                -- no write(): no view runs
  phone.confirm("Clear?", "The note and the counter go.", "notes.clear")
end

-- Anyone may send "notes.set" to this phone over the network; the sender is told it arrived.
function inbox.remote.set(state, msg)
  state.write().note = tostring(msg.data)
  save(state)
  log.info("note set by", msg.from.number)
  phone.notify("note", "Note from " .. msg.from.number, state.note)
end

function app.view(state)
  return ui.page {
    title = "Notes",
    ui.input { value = state.note, hint = "Write a note", on = "notes.edit" },
    ui.value { text = "Counter", value = state.count },
    ui.row {
      ui.button { text = "Add one", on = "notes.add", style = "go" },
      ui.button { text = "Clear", on = "notes.ask_clear", style = "danger" },
    },
  }
end

return app
```

### 13.2 Notes, in Java

```java
public final class NotesApp implements PhoneApp {

    private static final String ID = "examplemod_notes";

    private static final Key<String> NOTE = Key.of("note", Codec.STRING, "");
    private static final Key<Long> COUNT = Key.of("count", Codec.LONG, 0L);

    private static final Msg<String> EDIT = Msg.on(ID, "edit", Codec.STRING);
    private static final Msg<Void> ADD = Msg.on(ID, "add");
    private static final Msg<Void> ASK_CLEAR = Msg.on(ID, "ask_clear");
    private static final Msg<Confirmed> CLEAR = Msg.on(ID, "clear", Sys.CONFIRMED);
    private static final Msg<String> SET = Msg.remote(ID, "set", Codec.STRING);

    @Override
    public Manifest manifest() {
        return Manifest.builder(ID, "Notes")
            .version("2.0")
            .uses(Use.STORAGE, Use.NOTIFY, Use.NET)
            .build();
    }

    @Override
    public void handlers(Handlers h) {
        h.handle(Sys.APP_START, (ctx, state, msg) ->
            ctx.storage().read("state").ifOk(saved -> state.write().load(saved)));
        h.handle(EDIT, (ctx, state, msg) -> {
            state.write().set(NOTE, msg.data());
            save(ctx, state);
        });
        h.handle(ADD, (ctx, state, msg) -> {
            state.write().update(COUNT, n -> n + 1);
            save(ctx, state);
        });
        h.handle(ASK_CLEAR, (ctx, state, msg) ->
            ctx.phone().confirm("Clear?", "The note and the counter go.", CLEAR));
        h.handle(CLEAR, (ctx, state, msg) -> {
            if (!msg.data().yes()) return;                    // "no": no write(), no view
            state.write().set(NOTE, "").set(COUNT, 0L);
            save(ctx, state);
        });
        h.handle(SET, (ctx, state, msg) -> {                  // over the network: needs `net`
            state.write().set(NOTE, msg.data());
            save(ctx, state);
            ctx.phone().notify("note", "Note from " + msg.from().number(), msg.data());
        });
    }

    @Override
    public Page view(State state) {
        return Ui.page("Notes",
            Ui.input().value(state.get(NOTE)).hint("Write a note").on(EDIT),
            Ui.value("Counter", state.get(COUNT)),
            Ui.row(
                Ui.button("Add one").on(ADD).style(Style.GO),
                Ui.button("Clear").on(ASK_CLEAR).style(Style.DANGER)));
    }

    private static void save(AppContext ctx, State state) {
        ctx.storage().write("state", state.asValue());
    }
}
```

- `state.write().load(value)` replaces the whole state with a saved table. Fields it lacks read as their keys'
  defaults, so a save from an older version loads as is.
- `Ui.input().on(ADD)` wouldn't compile: an input sends a `String`, and `ADD` carries nothing.

### 13.3 Chat, in Lua

```lua
local app = becom.app {
  api = 1, id = "chat", name = "Chat",
  uses = { "net", "notify", "background" },
}
local on, inbox = app.on, app.inbox

local function push(s, line)
  table.insert(s.lines, line)
  if #s.lines > 20 then table.remove(s.lines, 1) end
end

function on.app.start(state)
  state.write().lines = {}
end

function on.chat.to(state, msg) state.write().to = msg.value end

function on.chat.say(state, msg)
  if not state.to then return end
  push(state.write(), "me: " .. msg.value)
  net.send(state.to, "chat.say", msg.value, "chat.sent")
end

function on.chat.sent(state, msg)
  if msg.ok then return end                  -- it reached their chat: no write(), no view
  push(state.write(), "! not delivered: " .. msg.reason)
end

function inbox.remote.say(state, msg)
  local s = state.write()
  push(s, msg.from.number .. ": " .. tostring(msg.data))
  s.to = s.to or msg.from.number
  phone.notify(tostring(msg.from.number), "Chat from " .. msg.from.number, tostring(msg.data))
end

function app.view(state)
  local rows = {}
  for i, line in ipairs(state.lines) do rows[i] = ui.text { text = line } end
  return ui.page {
    title = "Chat",
    ui.input { value = state.to and tostring(state.to) or "", hint = "Number", kind = "number", on = "chat.to" },
    ui.list(rows),
    ui.input { hint = "Say something", on = "chat.say" },
  }
end

return app
```

The rows in the chat list are display-only `ui.text`, so they need no `key`. An `entry` per contact would.

## 14. Implementation

### 14.1 What changes where

- `PhoneMachine`:
    - suspend and resume (`save`/`load` of the machine; its environments rebuilt with the same addresses);
    - a cold-boot fallback;
    - the CPU pinned to Lua 5.3;
    - the disk's capacity: twice `phoneStorageKB`, a backstop only. The share between apps and their files is the
      OS's to keep (§6.5), since OC fixes a disk's capacity when it's built (`FileSystem.fromSaveDirectory`), and
      rebuilding the disk on every install and uninstall would be the only other way.

  This is the riskiest piece.
- **`AppHost`** (the shared core) + **`LuaRuntime`** + **`JavaRuntime`**:
    - the round protocol;
    - `becom_wake`;
    - server-kept timers and watches through the wake throttle;
    - live use switches and root grants;
    - inbox routing by the first name segment, into `inbox.phone` or `inbox.remote`;
    - delivery acks, with `appAckSeconds` timeouts and `becom_sent` for computers;
    - per-app log rings;
    - request ids for offers and root prompts;
    - per-message billing for Java apps;
    - the worker pool, round timing, and hang detection;
    - the service registry and `BeComApps.post`.
- **`com.enn3developer.becom.api`** (new, shipped as `-api.jar`):
    - `BeComApps`, `PhoneApp`, `Manifest`, `Handlers`, `Handler`, `AppContext` and its services;
    - `State`, `MutableState`, `Key`, `Codec`, `Value`, `Msg`, `Message`, `Keyed`, `Sys` and its message types,
      `Result`, `Reason`, `Ui`, `Page`.
- `AppManifest`: a Lua table-literal parser instead of comment lines, run on `main.lua`; the Java builder shares
  its rules.
- **Packages** (§3.1): `PhoneApps.App`'s `source`, `AppStore.Entry`'s and `Offers.Offer`'s become a package
  (path → source), with the path, file-count and total-size checks in one place, shared by install, publish and the
  store. `becom.source(id)` returns the package.
- `AppTree`:
    - the full widget set, layout nesting, keys and revisions;
    - the one validator for both runtimes.

  It stays defensive, because the OS is Lua running on a player's machine.
- `MeService` (new), shared by apps and cards:
    - connection tracking on top of `MeAccess.gridInRange`;
    - paged reads from the grid's item and fluid monitors;
    - plans through `ICraftingGrid.beginCraftingJob` (its `Future`) and jobs through `submitJob`, with job links
      polled for `me.job`;
    - AE2 security through `ISecurityGrid.hasPermission`, by player for phones and by AE2 player id for cards;
    - watches every `meWatchSeconds`, and the per-app limits.
- `ItemBecomCard`: records the first holder after a link as the card's AE2 player.
- **Root**:
    - the phone's rooted flag;
    - the wipe;
    - the root, unroot and root-install prompts;
    - `call_app`, and no ring without one;
    - the `#` chip.
- **Client**:
    - the widget renderer, built from today's paint helpers (§8.5);
    - the HUD renderer (§8.6), built from `ClientPhone.onOverlay` and the window half of `VideoRenderer`, which it
      replaces. `SignalBars` stays: it's the shell's (§9.2). `ClientRadio`'s walkie HUD and `AnalyzerOverlay` belong to
      items, not phones, and stay as they are;
    - the shell, cut down from `PhoneUi`;
    - the video corner moved to a server-side setting;
    - `PhoneView` and `PhoneActions` cut down (§9.2).
- `becom_os.lua`, rewritten:
    - dispatch by dotted name into `on`, `inbox.phone` and `inbox.remote`, with verdicts;
    - the `state` proxy and expiring `write()` handles;
    - reserved-namespace checks;
    - the `ui` constructors;
    - the serializer;
    - batched rounds;
    - LRU eviction;
    - the app-scoped `require`, load-time-only definitions, and file names in tracebacks (§3.1);
    - xpcall.
- `becom.lua` (CLI): the commands of §11; `install` and `publish` read a directory into a package.
- Config:
    - removed: `appStorageKB`;
    - added: `javaAppKB`, `appFiles`, `appLogLines`, `appAckSeconds`, `appThreads`, `appStateKB`, `appSlowMillis`, `appHangSeconds`,
      `appMessageEU`, `meWatchSeconds`, `meWatches`, `allowRoot`, `hudPanels`, `homeNotices` and `appNotices`.

### 14.2 Order of work

Each step leaves the game working.

1. **Cut `AppService` into `AppHost` + `LuaRuntime`** (and `DataNet`, `StoreService`, `Computers`, `Offers`, wired by
   `Apps`), behaviour unchanged. This is the refactor-first step; nothing else is safe until the host exists. *Done.*
2. **Suspend and resume** for the OC machine, in isolation. *Done.*
3. **The new Lua API** on `LuaRuntime`: rounds, state, handlers, widgets, acks. *Done.*
4. **`JavaRuntime` and the public API**, with one test app and a **conformance suite**: the same scenario run
   against a Lua app and a Java app must produce identical trees, messages, acks and logs. That suite is what keeps
   parity honest. *Done.*
    - The suite is one app written twice, `ParityApp` and `conformance/parity.lua`. `ConformanceTest` runs the Java
      one and keeps `src/test/lua/conformance/rounds.lua`: what it was handed and what it did, round by round.
      BeCom OS's `conformance_test.lua` holds the Lua one to the same.
    - Each half runs where its runtime is, so the JVM build needs no Lua, and the Lua tests no JVM.
    - What each runtime tells the host of its own bookkeeping (`started`, `loaded`, `evicted`) isn't the app's doing
      and differs by design, and so does a crash's trace. Neither is compared.
5. **The widget renderer**, new code laid out as §8.5 says, with today's paint helpers as the reference for
   measures only, and the **HUD renderer** with it, on the same painters. *Done.*
    - An app's page goes to the client as its checked tree, as plain data, and the client checks it again. The
      check is idempotent, so the client draws exactly what the server checked.
    - `AppView` lays a page out every frame and draws it. Clicks go to the server as the ids of §10.1. Scrolling,
      a list's pages, a row's menu and typing in a field stay on the client until they send something.
    - `HudPacket` carries the first carried phone's panels when they change. `ClientHud` draws them, and
      `HudLayout` (pure, tested) places them.
    - Since the Phone's port (step 6), the ring notice and the video window are the Phone app's panels.
    - The built-ins' old pages and their paint helpers stay until each one's port deletes them.
6. **Built-ins, one at a time**, easiest first: Signal (read-only), Recent, Contacts, Settings, App Store, then
   Phone (calls and video, the hardest). *Done.*
    - Each port is reviewed against a screenshot of its old page.
    - Each port deletes its old page code and its `PhoneView` fields in the same change.
    - The API's query results carry their codecs (`AppContext.Radio.CODEC`…), in the snapshot's shape, so an app
      keeps one in its state as it came; the Java runtime reads the snapshot with the same codecs.
    - `PhoneUi` is the shell: the home screen, the off screen, an offer, and the app on screen. It follows the server
      when the server brings an app on by itself (`AppsView.Screen.brought`), as a call does its call app.
    - The client's own ring notice (`ClientPhone`, `RingPacket`) and video window (`VideoRenderer`) are gone, with
      the client's config file that held its corner: they are the Phone app's HUD panels, at the phone's
      `video_corner`, which `HudPacket` carries.
    - The App Store's pages name apps the phone hasn't installed: the server sends the icons of the store page a
      phone's apps were last shown (`AppsView.icons`).
    - `phone.limits()` has `digits`, how long a phone's number is, which the dialer stops typing at.
7. **Root**: the flag, the wipe, the prompts, `call_app` and no-ring-without-one, the CLI commands. *Done.*
    - The flag is the phone's record's, saved with it; the stack mirrors it for its tooltip. A copy of a phone is a
      new phone, unrooted.
    - `AppHost.root` wipes: the phone's app data is made afresh, with its count of installs going on, so a round in
      flight never lands on an app installed since; then its machine and files, the record's calls and settings
      (`PhoneRecord.wipe`), and the stack's own settings.
    - `PhoneApps` holds the grant rules: an app's denied uses are what was switched off and the root uses not granted.
    - Settings has a Call app page on a rooted phone, and its apps' root uses say "Needs a rooted phone" on an
      unrooted one.
    - The prompts are painted in plain English, as the rest of the shell will be (step 9).
8. **`me`**: `MeService`, then the app and card APIs on it. *Done.*
    - `MeService` is AE2's side, shared by `MeUse` (the apps') and `CardMe` (the card's): online, the reads, plans
      through `beginCraftingJob`, jobs through `submitJob` and their links, AE2 security, and the load limits.
      `MeAccess.reach` says `no_me`, `no_power` or `out_of_range`.
    - The pure rules are `logic/me`'s, tested: entries, `what` keys, queries and pages, and watches.
    - A phone's watches are kept with its timers (`PhoneAppData`), saved and wiped with them.
    - The snapshot's `me` is `{network}` or `{reason}`, with `watches`, the most an app may have; each app with `me`
      has its own `watches = {count, keys}` in `apps`, which the runtimes count against it to throw.
    - The conformance suite's twins run every `me` effect, read its results and hit the watch limit, so both runtimes
      are held to the same records.
    - An ME card records its claim in its NBT, and a new link clears it; its tooltip says when it's unclaimed.
9. **Shell cleanup**: the leftover `PhoneView` and `PhoneActions`. *Done.*
    - `PhoneView` is the shell's alone: the number, whether the phone is on, its call as `NONE`, `RINGING` or `UP`,
      its service and what that comes through, the battery, an ME Phone's network and whether it's in range, the
      root, and the apps. `PhoneActions` is power, the app actions and the answers.
    - The desk phones have their own `DeskPhoneView`, `DeskPhoneActions` and `DeskPhoneScreenActions`, as they were,
      less the fields they never read. Both views sync through `ViewSync`; `PhoneViewSync` is gone.
    - The shell's text, its app states and questions, and `SignalBars`' words are plain English. `Paint.levelWord` has
      the level words, for the shell, the widget renderer and `SignalBars`. The `becom.ui.phone.*`,
      `becom.ui.app_state.*`, `becom.ui.app_question.*` and `becom.hud.no_service` keys are gone.
    - The video tiles' labels stay translated: the Videophone shares them.
    - The Italian guide quotes the phone's labels in English, as the phone shows them.
    - A notification's chat line leaves out the colon when it has no text.

## 15. Open questions

None. Decided: only the first phone carried draws the HUD (§8.6).
