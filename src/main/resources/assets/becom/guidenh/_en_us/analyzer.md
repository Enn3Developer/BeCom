---
navigation:
  title: The Signal Analyzer
  parent: index.md
  position: 65
  icon: becom:signal_analyzer
item_ids:
  - becom:signal_analyzer:*
quest_ids:
  - "8sQY72VCXU2ZURqIKp1zVw"
---

# The Signal Analyzer

Hold a <ItemLink id="becom:signal_analyzer" showIcon="left">Signal Analyzer</ItemLink> to display a live HUD of your wireless reception, updated every second. It requires no power. *(Server operators can also run `/becom signal` in chat.)*

It measures both wireless bands at your current position:
- **Radios (VHF):** What a Walkie-Talkie would receive from antennas and satellites.
- **Phones (UHF):** What a Mobile Phone would receive.

## Compact view vs. detailed view

**At a glance:** Each band shows signal bars, SNR in dB (color-coded by level), and your **biggest loss** — the main thing to fix first. If nothing is blocking you, it shows what's serving you instead (T1/T2/T3 antenna or satellites). *"No service"* means a phone has no reception here (note: Walkie-Talkies can still talk directly radio-to-radio up to ~80 blocks, which isn't shown).

**Hold Sneak** for the full breakdown:
- Shows which antenna serves you (with distance and direction arrow) or the satellites overhead.
- Shows a starting bar for the **link budget** (T1: 42 dB, T2: 48 dB, T3: 54 dB; or satellite strength), followed by each active loss sorted largest-first, and how many dB you need for the next level ([How signal works](signal.md)).

## Troubleshooting with the Analyzer

- **Terrain is the biggest loss:** A hill or building is in the way. Raise the antenna on a taller mast, or move it onto high ground.
- **Distance is the biggest loss:** Move closer, upgrade to a higher-tier antenna, or place a relay antenna halfway.
- **No signal underground (Cover):** Rock overhead blocks more dB than any antenna can overcome. Run cable down from a surface antenna's Line Hatch and place a wired Telephone underground.
- **Works outside, drops indoors:** Cover counts every block from your eyes up to the top of the roof (even a 1-block roof above a 2-block room costs ~3.5 dB on phones, and higher ceilings cost more). Step outside, use glass skylights, or bring an antenna closer.
- **Weather loss:** Rain or a storm is hitting you or the antenna (affects phones and satellites). Wait it out.
- **Noise (10 dB):** Flat penalty in dimensions without a sky, like the Nether.
