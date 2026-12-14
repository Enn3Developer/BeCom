# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/2.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.1] - 2026-12-14

### Changed

- Updated the `gtnh-voice` dependency to `v0.12.0`.

## [1.0.0] - 2026-12-13

Initial release of **Better Communications (BeCom)** for Minecraft 1.7.10 (GT New Horizons), powered by **GTNH Voice**.

### Added

- **Wired networks (LV):** Phone Cable with side-by-side connections (toggled with wire cutters), cable buses, **Telephone**, **Router**, **Line Hatch**, and the modular **Exchange** multiblock with Switching Rack hatches and dynamic per-rack power scaling.
- **Voice & signal simulation:** Real voice calls and radio channels routed through GTNH Voice (`becom:call` and `becom:radio.1`–`becom:radio.16`), with link budgets, terrain knife-edge diffraction (reactively updated on terrain changes), underground attenuation, weather loss (rain/storms), signal levels with hysteresis, and level-based voice bandwidth/codec filtering.
- **Antennas & radio (LV–HV):** **Antenna** multiblocks (T1–T3) with coverage map UI, VHF radio repeaters, UHF call bridging, and team locks; **Walkie-Talkie** and **Transceiver** across 16 open radio channels with push-to-talk (Caps Lock) and capture effect; **Signal Analyzer** overlay and `/becom signal`.
- **Phones & group calls (MV–EV):** **Videophone** for wired video calls, **Mobile Phone** (HV) and **ME Phone** (EV) handhelds with Baubles Expanded support, battery drain, silent mode, Phone key (`N`), 6-digit numbers, contacts, block lists, and group calls for up to 8 participants.
- **Interdimensional & space (MV–HV):** **Portal Relay** (Nether, End, Twilight Forest, Personal Space), **Satellite Launch Pad** and orbital **Satellites**, **Satellite Dish**, and **Rocket Radio Receiver** (Galacticraft) for cross-planet links.
- **AE2 integration (EV):** **ME Bridge** for bridging ME networks to phone networks, **ME App Store Mirror**, and **BeCom Card (ME)** for ME-aware phone apps (stock reading, crafting, and item watching).
- **BeCom OS, Phone Apps & OpenComputers (HV–EV):** Sandboxed Lua 5.3 (**BeCom OS**) and Java app runtime with widget/HUD rendering, **App Store Mirror** multiblock, **BeCom Cards** for OpenComputers (`becom man` / `becom.man`), phone rooting/unrooting, and a public Java App API for third-party mods.
- **Progression, docs & integrations:** GregTech 5 Unofficial recipes and multiblock overclocking, **BetterQuesting** questline tab (with custom multiplayer discovery tasks), **GuideNH** in-game guide (English & Italian), **WAILA** and GregTech Scanner status info, **ServerUtilities** team support, operator commands (`/becom calls`, `/becom hangup`, `/becom signal`, `/becom satellites`), and the **Modernity** resource pack add-on (`Modernity-GTNHAddon-BeCom.zip`).
