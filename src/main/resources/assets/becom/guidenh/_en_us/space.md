---
navigation:
  title: Space and other dimensions
  parent: index.md
  position: 40
  icon: becom:satellite
item_ids:
  - becom:satellite:*
  - becom:satellite_rocket:*
  - becom:rocket_radio_receiver:*
  - becom:machine:25010
  - becom:machine:25011
  - becom:machine:25012
  - becom:machine:25014
  - becom:machine:25015
quest_ids:
  - "oNm-cIc3Xoy6hejGu6UM7Q"
  - "78j3bHKHWF6_v27ljQ8cYg"
  - "CW6Vyi4yXYClMf9my2HQKQ"
  - "J3UFmY7aUkyD5jAJI7lDBw"
  - "aEl8W97yVGeFRBy0p4O4ZA"
  - "iphLiVwwUKakj8QR4PH2-w"
  - "Ww6rBsobWMmbyc-M1rYILg"
---

# Space and other dimensions

Antennas only cover local areas in a single dimension. To cover an entire world — or call friends in the Nether, the End, or on other planets — you need **satellites** and **Portal Relays**.

## Satellites & Launch Pad

Combine a <ItemLink id="becom:satellite" showIcon="left">Satellite</ItemLink> with Galacticraft rocket parts to build a <ItemLink id="becom:satellite_rocket" showIcon="left">Satellite Rocket</ItemLink>, then launch it from a <ItemLink id="becom:machine:25010" showIcon="left">Satellite Launch Pad</ItemLink>.

**Building & running the Launch Pad**
- Built from **Clean Stainless Steel Machine Casings** and **Stainless Steel Frame Boxes** (check NEI for the 7×7 pad, flame pit, service tower, propellant tank, and lightning masts).
- **Hatches:** Energy Hatch and Maintenance Hatch on the front edge beside the controller; Input Bus (for rockets) at the base of the service tower; Input Hatch (for rocket fuel) on the propellant tank.
- **Clear sky:** Any light-blocking block over the flame pit pauses the launch *(glass is fine)*.
- **Launch cost:** **30 seconds** at **480 EU/t** and **1,000 L** of rocket fuel per satellite. Overclocks like a GT multiblock (**half time for 4× power**); maintenance issues slow it down.
- **Orbit lifetime:** Satellites deorbit after roughly **100 Minecraft days** (~33 hours of server uptime; sleeping does not speed this up), so keep launching replacements.

Open the pad's screen to check launch status, fuel, and the **Orbit** tab — which shows every dimension's constellation, active calls, and a 60-day decay forecast warning you before your signal tier drops.

## Satellite coverage

Once satellites orbit a dimension, every Mobile Phone, Walkie-Talkie, and Transceiver under **open sky** can connect to them (ME Phones use them only outside ME range; skylight-free dimensions like the Nether cannot have satellites).

| Satellites in orbit | Signal level |
| --- | --- |
| **5** | Low *(right at the edge — rain or a roof will cut it)* |
| **14** | Medium *(reliable)* |
| **37** | High |
| **100** | Max *(cap)* |

- **Capacity:** Each satellite handles **2 simultaneous calls**, shared by everything in that dimension (phones, dishes, and planetary receivers).
- **Weather & cover:** Roofs reduce signal by cover loss; rain costs **3 dB** and thunderstorms **6 dB**. Underground, satellite signal disappears.
- **Radios:** Under open sky, radios reach each other across the entire dimension through satellites (still limited to their own dimension).

## Satellite Dish

A <ItemLink id="becom:machine:25011" showIcon="left">Satellite Dish</ItemLink> links your wired network to every other Satellite Dish in the same dimension — and in the Overworld, to any planet with a Rocket Radio Receiver.

- **Structure:** A 7-wide Clean Stainless Steel bowl facing straight up, with a feed horn on Stainless Steel Frame struts and a plinth at the foot holding the controller, Energy Hatch, Maintenance Hatch, and **one Line Hatch**. Needs open sky over the entire dish.
- **Backhaul:** Wire its Line Hatch to a Router or Exchange (the cable tier sets its bandwidth).
- **Power & capacity:** **384 EU/t** for up to **32 calls** (overclocks at **2× calls for 4× power**), also limited by your satellite signal level (Low: 4 KB/s / 2 calls, Medium: 16 KB/s, High: 64 KB/s, Max: 256 KB/s).
- **Weather & maintenance:** Rain costs **3 dB**, storms **6 dB**, and each maintenance issue **2 dB**. Right-click the controller to check signal, sky status, maintenance, and backhaul.

## Rocket Radio Receiver (other planets)

To connect a moon, planet, or space station back to the Overworld:
1. Park a Galacticraft rocket *(built with chests for cargo)* on a Galacticraft launch pad there.
2. Put a <ItemLink id="becom:rocket_radio_receiver" showIcon="left">Rocket Radio Receiver</ItemLink> inside its cargo *(if you just landed, place the rocket from your Parachest onto a pad first)*.
3. Keep the rocket's chunk loaded.

The parked rocket becomes a **T1 antenna** (~64-block reach, **4 calls**) linked to the Overworld's satellites at **High** quality (requires at least **5 satellites** over the Overworld).
- Overworld phones under open sky and networks with a Satellite Dish can call that planet, and two planets with receivers can call each other through the Overworld.
- Rockets don't accept cables directly — to link a planet's wired base, place an antenna within reach of the rocket and wire your base to its Line Hatch.

## Portal Relay

A <ItemLink id="becom:machine:25012" showIcon="left">Portal Relay</ItemLink> bridges networks across **Nether**, **End**, **Twilight Forest**, and **Personal Space** portals at **High** quality.

**How to pair:**
1. Place a Portal Relay within **4 blocks** of a portal and wire any face to a Router or Exchange.
2. Go through the portal, place a second relay within 4 blocks of the exit, and wire it to a Router or Exchange on that side.
3. They pair automatically once both are powered and positioned at matching portal ends.

| Relay | Power | Max calls | Bandwidth |
| --- | --- | --- | --- |
| <ItemLink id="becom:machine:25012" showIcon="left">Portal Relay</ItemLink> (MV) | 32 EU/t | 16 | 64 KB/s |
| <ItemLink id="becom:machine:25014" showIcon="left">Portal Relay (HV)</ItemLink> | 128 EU/t | 32 | 128 KB/s |
| <ItemLink id="becom:machine:25015" showIcon="left">Portal Relay (EV)</ItemLink> | 512 EU/t | 64 | 256 KB/s |

A pair always runs at the tier of its **lower** relay.

## Summary: calling across dimensions

- **Overworld ↔ Planet:** Overworld satellites + a **Rocket Radio Receiver** on the planet.
- **Planet ↔ Planet:** Through the Overworld's satellites, with a receiver on each planet.
- **Overworld ↔ Nether / End / Twilight Forest / Personal Space:** A paired **Portal Relay** on each side of the portal.
- **Longer chains:** You can combine these (e.g., Nether → Overworld → Moon). Other dimensions aren't reachable yet, and radio channels always stay in their own dimension.
