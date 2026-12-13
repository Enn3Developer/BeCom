---
navigation:
  title: Better Communications
  position: 100
  icon: becom:mobile_phone
---

# Better Communications

Better Communications brings telephones, radios, mobile phones, and satellites to GregTech. Every call and radio channel uses real voice chat via **GTNH Voice**. How clearly you hear someone depends on the path between you: distance, hills or buildings in the way, how deep underground you are, and the weather.

Follow the **Better Communications** tab in your quest book to progress step by step, and use this guide whenever you need details. Point at any BeCom item or quest and hold <KeyBind id="key.guidenh.open_guide">G</KeyBind> to jump straight to its page.

> Numbers in this guide are BeCom's defaults — your server may configure them differently. Check machine tooltips for your server's exact values.

## Progression by tier

| Tier | What you unlock | Guide page |
| --- | --- | --- |
| **LV** | Wired Telephones, Routers, Exchanges, and the T1 Antenna | [The wired network](wired.md), [Antennas](antennas.md) |
| **MV** | T2 Antenna, Walkie-Talkies, Transceiver, Signal Analyzer, Videophone, and Portal Relay | [Antennas](antennas.md), [Radios](radios.md), [The Signal Analyzer](analyzer.md), [Phones](phones.md), [Space and other dimensions](space.md) |
| **HV** | T3 Antenna, Mobile Phone, App Store Mirror, BeCom Cards, Satellites, Launch Pad, Satellite Dish, and Rocket Radio Receiver | [Antennas](antennas.md), [Phones](phones.md), [Phone apps](apps.md), [Space and other dimensions](space.md) |
| **EV** | ME Phone, ME Bridge, ME App Store Mirror, and BeCom Card (ME) | [Phones](phones.md), [Phone apps](apps.md) |

For crafting rules and intermediate components, see [Parts and recipes](parts.md).

## Signal quality at a glance

Every connection in BeCom ends up at one of five quality levels, from **None** to **Max**. See [How signal works](signal.md) for how signal is calculated, and use the [Signal Analyzer](analyzer.md) to check reception wherever you stand.

## Checking machines (WAILA & Scanner)

Look at any BeCom machine with WAILA, or right-click it with a GregTech Scanner, to see its status:

- **Green** means it's working; **red** tells you what's wrong (for example **Not formed**, **Switched off**, or **No power**).
- A **Telephone** shows **Ringing** or **Handset lifted** in orange, or **Ready** otherwise.
- Below the status line you'll see key stats such as mast height, active calls, or cable bus usage.

## Rain hazards

Just like other GregTech machines that store power, BeCom machines can **catch fire or explode in the rain**:

- **Affected:** Router, Transceiver, Videophone, ME Bridge, Portal Relay, and the **Energy Hatches** of Antennas, the Satellite Launch Pad, and the Satellite Dish.
- **Safe:** Multiblock controllers, Line Hatches, and other non-energy hatches.

A face is exposed if nothing covers it from above (for the top) or beside it at the same height or higher (for sides). Place a **cover** on any exposed face to waterproof it — cables already shield the face they connect to, and covers don't block the open sky needed by the Launch Pad or Satellite Dish.
