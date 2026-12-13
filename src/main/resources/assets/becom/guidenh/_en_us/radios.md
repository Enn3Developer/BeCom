---
navigation:
  title: Radios
  parent: index.md
  position: 70
  icon: becom:walkie_talkie
item_ids:
  - becom:walkie_talkie:*
  - becom:machine:25007
quest_ids:
  - "VdecT0iBUsCxBEbIo6xNeA"
  - "82uwmy_wU3eMPoGqyurVlw"
  - "gNOxxRElWUebInHOkYOeQw"
---

# Radios

Unlocked at **MV**, radios give you **16 open voice channels**. Anyone tuned to the same channel hears what's said, and nobody can be blocked. Hold <KeyBind id="key.becom.radio">Caps Lock</KeyBind> (push-to-talk) to speak.

## Walkie-Talkie

The <ItemLink id="becom:walkie_talkie" showIcon="left">Walkie-Talkie</ItemLink> is a handheld radio powered by an internal MV battery (charge it in any **MV or higher** GT charger or battery buffer).

- **Works from inventory or a bauble slot.** If the battery runs dry, it turns off and stays off after recharging until you switch it back on.
- **Change channel:** Right-click to pick a channel or power it off, or **Sneak + scroll** while holding it to switch quickly (a channel strip appears above the hotbar).
- **Talking:** Hold push-to-talk — a red **TX** indicator and channel number appear above the hotbar while transmitting.
- **Range & speaker:** Reaches about **80 blocks** directly in open terrain, and much further through [Antennas](antennas.md). Anyone within **6 blocks** of a receiving Walkie-Talkie hears the audio too.

## Transceiver

The <ItemLink id="becom:machine:25007" showIcon="left">Transceiver</ItemLink> is a stationary base-station radio (MV, 32 EU/t).

- Stand within **2 blocks** and hold push-to-talk to transmit through it instead of your Walkie-Talkie.
- Its loudspeaker broadcasts incoming audio to everyone within **16 blocks**.
- Reaches about **125 blocks** directly in open terrain, and further via antennas.

## How radio reception works

- **Best path wins:** You automatically hear a speaker via whichever path is stronger — direct radio-to-radio, through [Antennas](antennas.md), or through satellites. Radio quality is capped at **Medium**.
- **One speaker at a time:** If two people transmit simultaneously, you hear only the stronger signal. Once someone is talking, another speaker only overrides them if their signal is at least **3 dB stronger**.
- **Satellite relay:** Under open sky, once **5 satellites** orbit your dimension, radios can reach each other at any distance ([Space and other dimensions](space.md)). At 5 satellites the link is barely Low (rain or a roof will cut it); **14 satellites** keep it reliably at Medium. Radio never crosses dimensions.
- **Close range:** Within **16 blocks**, you hear players directly through GTNH Voice as normal, and BeCom stays out of the way.
