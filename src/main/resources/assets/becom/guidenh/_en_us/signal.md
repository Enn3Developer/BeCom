---
navigation:
  title: How signal works
  parent: index.md
  position: 90
  icon: becom:signal_analyzer
---

# How signal works

Every call or radio transmission travels hop by hop (for example: phone → antenna → antenna → satellite). Each wireless hop has a signal strength measured in **dB (SNR)**. Your connection is always as good as its **weakest hop**, capped by what the devices at each end support.

## Signal levels

| Level | Minimum SNR | Audio quality |
| --- | --- | --- |
| **None** | Below 6 dB | No connection; new links cannot start |
| **Low** | 6 dB | Narrow, gritty, and noisy, but intelligible |
| **Medium** | 12 dB | Clearer, band-limited, light static |
| **High** | 18 dB | Wide and crisp, faint noise |
| **Max** | 24 dB | Crystal clean |

**Device quality caps:** Telephone (**Low**), Radios (**Medium**), Mobile Phone & Videophone (**High**), ME Phone (**Max**). A call between two phones uses the lower cap of the two.

## Breaking up & dropping

- **Static & dropouts:** Between **6 and 12 dB**, parts of speech cut out (up to 30% at 6 dB, smoothing out by 12 dB).
- **Anti-flicker buffer:** Once a link reaches a level, it stays there until signal drops **2 dB below** the threshold (so Low stays audible down to 4 dB). Below 4 dB, audio goes silent.
- **Grace period:** If a link stays below **6 dB** for ~3–4 seconds:
  - A 1-on-1 call hangs up (in a group call, only the disconnected player drops out).
  - A ringing phone stops ringing.
  - A radio channel simply goes quiet until signal returns to 6 dB.

## Wired vs. wireless

- **Wired cables** are digital and lose **0 dB**. Only cable length and bandwidth limit them ([The wired network](wired.md)).
- **Wireless hops** start from a link budget and lose dB to five factors:

| Factor | Effect |
| --- | --- |
| **Distance** | Loses **6 dB** every time distance doubles (so +6 dB budget = 2× range on open ground). |
| **Terrain** | Hills or buildings blocking the straight line between ends (up to **40 dB**). |
| **Cover** | Light-blocking blocks overhead (roofs, leaves, water — **glass doesn't count**). Costs **1.5 dB/block** on radio (VHF) and **2.5 dB/block** on phones (UHF), up to 40 dB. Deep underground, signal vanishes. |
| **Weather** | **3 dB** in rain, **6 dB** in a thunderstorm (where rain/snow falls; deserts stay clear). Affects phone band and satellite hops only. |
| **Noise** | Flat **10 dB** penalty in skylight-free dimensions like the Nether (where terrain and cover aren't counted). |

**VHF vs. UHF:** Radios use the VHF band, which bends around hills better. Phones use UHF, which needs a clearer line of sight.

> Antennas update within a couple of seconds when you build or break blocks in their reach (with a periodic fallback scan every **5 minutes**).
