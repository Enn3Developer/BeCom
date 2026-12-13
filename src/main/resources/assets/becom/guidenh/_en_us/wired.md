---
navigation:
  title: The wired network
  parent: index.md
  position: 80
  icon: becom:telephone
item_ids:
  - becom:telephone:*
  - becom:phone_cable:*
  - becom:machine:25001
  - becom:machine:25002
  - becom:machine:25003
  - becom:machine:25013
  - becom:machine:25016
  - becom:machine:25017
  - becom:machine:25018
  - becom:machine:25019
  - becom:machine:25020
  - becom:machine:25021
quest_ids:
  - "IHTr1EMRVx6vQQ7722eirw"
  - "8C-I8ufyVLmVIcogX6I1Ug"
  - "_xekW5q3V6-D2yESxW4Bqw"
  - "Dd10sdc7U-eNKPKXD7E0Ig"
  - "EXDKXjgxXWGVm2xGizbPmw"
---

# The wired network

Your first communications network starts at **LV** with wired Telephones and cables. Wired links are digital — they never lose signal quality, rain or shine. What matters on wire is **cable length** and **bandwidth** (how many calls fit at once).

## Telephone

The <ItemLink id="becom:telephone" showIcon="left">Telephone</ItemLink> is a placed landline block. It gets its own 6-digit number as soon as you place it, and belongs to you.

- **Right-click** to pick up the handset (or answer if it's ringing). If there's only one other reachable phone on the network, it rings that phone immediately; otherwise, the dial screen opens.
- **Walk away** (more than about 1 block) or **right-click again** to hang up.
- **Sneak + right-click** to open its screen without lifting the handset (for settings and call history).
- Audio quality is capped at **Low** (narrow and gritty, like an old landline).

**Keypad & menu**
- **M1–M4 (Speed dial):** Left-click to call the stored number. Right-click to save the number you typed (or clear the slot if empty). Only the owner, their team, or a server operator can edit speed dials.
- **Redial** calls your last dialed number.
- **Calls** cycles through recent calls (an orange light marks missed calls). Press **Dial** to call back, or press **C** twice to block that caller.
- **Menu** cycles through **Do not disturb**, **Unlisted**, and your **Blocked** list. Press **Dial** to toggle a setting, or **C** to unblock a player.

## Cables & buses

There are three tiers of communication cable. Each only connects to cables of the **same tier**, works like a GregTech cable (use **Wire Cutters** to open or close sides), and isn't washed away by water.

| Cable | Tier | Bandwidth | Max bus length |
| --- | --- | --- | --- |
| <ItemLink id="becom:phone_cable:0" showIcon="left">Phone Cable</ItemLink> | LV | 16 KB/s | 128 blocks |
| <ItemLink id="becom:phone_cable:1" showIcon="left">Coaxial Cable</ItemLink> | MV | 64 KB/s | 512 blocks |
| <ItemLink id="becom:phone_cable:2" showIcon="left">Fibre Cable</ItemLink> | HV | 256 KB/s | 4096 blocks |

A voice call uses **2 KB/s**, and a video call uses **8 KB/s**.

**How buses work:**
- A **bus** is a continuous run of same-tier cable along with everything attached to it.
- Every bus needs a working **Router** (or Exchange/Antenna) on it, and stops working completely if it exceeds its cable's max length.
- Everything on the same bus shares its bandwidth (a call between two phones on the same bus uses the bus twice — to the router and back).
- A Router **ends** a bus: cable attached to another face starts a fresh bus from 0 blocks. Run a cable between two Routers to link separate buildings.

## Router

A <ItemLink id="becom:machine:25003" showIcon="left">Router</ItemLink> connects and routes calls across all buses attached to its faces. It accepts any cable up to its own tier:

| Router | Accepts cables up to | Max calls | Power |
| --- | --- | --- | --- |
| <ItemLink id="becom:machine:25003" showIcon="left">Router</ItemLink> (LV) | Phone Cable | 8 | 8 EU/t |
| <ItemLink id="becom:machine:25002" showIcon="left">Router (MV)</ItemLink> | Coaxial Cable | 16 | 32 EU/t |
| <ItemLink id="becom:machine:25013" showIcon="left">Router (HV)</ItemLink> | Fibre Cable | 32 | 128 EU/t |

Right-click a Router to inspect active calls, each connected bus (cable type, length, and load), and every phone or gateway on those buses. Any errors appear in red (or orange for warnings) at the bottom.

## Line Hatch

Multiblocks connect to cable buses through **Line Hatches**: <ItemLink id="becom:machine:25016" showIcon="left">Line Hatch (LV)</ItemLink>, <ItemLink id="becom:machine:25017" showIcon="left">Line Hatch (MV)</ItemLink>, and <ItemLink id="becom:machine:25018" showIcon="left">Line Hatch (HV)</ItemLink>.

Each hatch takes one cable on its **front face** (up to its tier) and links that bus to its multiblock — routing calls for an Exchange or Antenna, or acting as backhaul for a Satellite Dish. Its lamp lights up when the multiblock is running.

## Exchange

An <ItemLink id="becom:machine:25001" showIcon="left">Exchange</ItemLink> is a multiblock switching hall for large networks — essentially a high-capacity Router you can expand.

**Building the hall (3 wide × 5 tall × 5–19 deep)**
- Build a front wall (with the controller centered on the second row) and a back wall out of casings.
- Between them, place **1 to 8 rack slices**, separated by frame posts, with a line of Frame Boxes along the top ridge.
- Every casing and frame must match a **single tier** (LV + Steel, MV + Aluminium, or HV + Stainless Steel). Mixing tiers prevents it from forming; upgrading requires recasing.
- Place at least one **Energy Hatch** and one **Line Hatch** on the end walls, roof, or floor.
- The **Structure Projector** supports it: stack size (or the length channel) sets the number of slices, and the casing channel sets the tier.

**Switching Racks & capacity**
Each rack slice holds up to **4 Switching Racks** (two per side wall), up to the hall's tier:
- <ItemLink id="becom:machine:25019" showIcon="left">Switching Rack (LV)</ItemLink>: 8 calls (+4 EU/t)
- <ItemLink id="becom:machine:25020" showIcon="left">Switching Rack (MV)</ItemLink>: 16 calls (+16 EU/t)
- <ItemLink id="becom:machine:25021" showIcon="left">Switching Rack (HV)</ItemLink>: 32 calls (+64 EU/t)

Base hall power is **16 EU/t** (LV), **64 EU/t** (MV), or **256 EU/t** (HV) — so one full 4-rack slice uses exactly **1 A** of its tier (32 / 128 / 512 EU/t). Your Energy Hatches must cover the hall's peak load, but idle racks draw nothing: each rack only pulls its EU/t while active calls are using it (matching the rack lamps lighting up from front to back). Right-click the controller to view call load, rack layout, and every Line Hatch bus.

## Numbers, privacy & teams

- Every phone gets a unique **6-digit number** (when placed for wired phones, or when first carried for mobile phones) and belongs to its owner.
- Settings like **Do not disturb**, **Unlisted**, and **Blocked** can only be changed by the owner, their team, or a server operator. Callers are limited to 5 attempts per minute.
- **Teams** use ServerUtilities (*My Team* next to your inventory): owners, moderators, and members count, while allies do not. On dedicated servers, the default `"singleplayer"` team is ignored.
