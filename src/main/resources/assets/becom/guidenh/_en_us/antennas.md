---
navigation:
  title: Antennas
  parent: index.md
  position: 75
  icon: becom:machine:25004
item_ids:
  - becom:machine:25004
  - becom:machine:25005
  - becom:machine:25006
quest_ids:
  - "UYdKN4lyUKWOiqsyX6luCQ"
  - "BRsUHvwqVhSei0mx4y1eWg"
  - "fia8emGdXIqzunSxVhLBng"
---

# Antennas

Antennas bring your network over the air. A working antenna:
- Gives service to **walkie-talkies** (radio band) and **phones** (phone band) within range *(except ME Phones already inside their ME network)*.
- Repeats all **16 radio channels**.
- Automatically links to **other antennas** in range (separately for radio and phone calls, as long as signal is at least Low).
- Acts as a **Router** for any cable buses attached to its Line Hatches — so wiring a Telephone or Router to an antenna bridges your wired and wireless networks.

## Tiers & specs

| Antenna | Controller | Structure | Casings | Mast height | Power | Calls | Open-ground reach |
| --- | --- | --- | --- | --- | --- | --- | --- |
| **T1** (LV) | <ItemImage id="becom:machine:25004">Antenna T1 Head</ItemImage> | Guyed mast, 1 dipole | LV Machine Casings | 6–32 Steel Frames | 24 EU/t | 4 | ~64 blocks |
| **T2** (MV) | <ItemImage id="becom:machine:25005">Antenna T2 Head</ItemImage> | Taller guyed mast, 2 crossed dipoles | MV Machine Casings | 8–32 Aluminium Frames | 96 EU/t | 8 | ~128 blocks |
| **T3** (HV) | <ItemImage id="becom:machine:25006">Antenna T3 Head</ItemImage> | Lattice tower, panel antennas | HV Machine Casings | 10–32 Stainless Steel Frames | 384 EU/t | 16 | ~256 blocks |

## Building tips

- **Height matters:** The head sits at the top of the mast. Building a tall mast on a hilltop gives dramatically better coverage than placing the same antenna in a valley.
- **Check NEI** for the exact block-by-block layout. T1 and T2 use three guy lines anchored to casing pads; T3 is a self-supporting lattice tower. The **Energy Hatch** and any **Line Hatches** go in the equipment shelter in front of the base.
- **Power & overclocking:** Antennas must be chunk-loaded and powered to work. Supplying extra power via Energy Hatches automatically overclocks them (**2× calls for 4× power**, same reach).

## Antenna screen & team locking

Right-click the **Antenna Head** to open its screen:
- View linked antennas and connected Line Hatch buses.
- Inspect a **coverage map** showing expected ground-level signal around the tower, for either radios or phones.
- **Team lock:** The owner, their team (ServerUtilities *My Team*, excluding allies and the `"singleplayer"` team on dedicated servers), or a server operator can lock the antenna to their team. Locked antennas only serve team members' devices, but still relay network calls between antennas.

> Antennas scan surrounding terrain when formed, refresh automatically within a couple of seconds whenever blocks change the skyline nearby, and run a periodic fallback scan every **5 minutes**.
