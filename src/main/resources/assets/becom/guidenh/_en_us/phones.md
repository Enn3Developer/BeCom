---
navigation:
  title: Phones
  parent: index.md
  position: 50
  icon: becom:mobile_phone
item_ids:
  - becom:mobile_phone:*
  - becom:me_phone:*
  - becom:machine:25008
  - becom:machine:25009
quest_ids:
  - "Cs4eUVpnUBeevZzOvcInrw"
  - "1e_b8ZF0VRq1STROZstNIg"
  - "tmuzvF6QVE-ZigvcfAhM5Q"
  - "QTf-qLjuX5uncRhFsloOcg"
  - "SSBYl-CuVHeaS00Zgy5NWA"
  - "6JNs0PJ2W_2dWPcb8B5q0A"
  - "1FYiW9xFV5eNdWDcFL6cbw"
---

# Phones

Any phone on your network can call any other phone it can reach. Up to **8 players** can join the same call — anyone already in the call can add more people from the keypad or contacts.

Call quality is always limited by the weakest link along the route and by the two phones in the call.

## Mobile Phone

The <ItemLink id="becom:mobile_phone" showIcon="left">Mobile Phone</ItemLink> lets you make and receive calls anywhere you have signal — either from antennas (about 64 blocks from a T1 in open terrain) or from satellites under an open sky ([Space and other dimensions](space.md)). Call quality goes up to **High**.

**Getting started**
- Pick it up to claim it: it gets its 6-digit number and owner the first time you carry it.
- Keep it in your inventory or a bauble slot — you don't need to hold it to receive calls.
- Charge it in any **HV or higher** GregTech charger or battery buffer (holds 1,200,000 EU; uses 4 EU/t on standby, 16 EU/t in a call). If it runs out of power, you'll need to turn it back on manually after recharging.

**Controls & HUD**
- Press <KeyBind id="key.becom.phone">N</KeyBind> to answer a call, hang up, or open the phone screen. Sneak + <KeyBind id="key.becom.phone">N</KeyBind> declines an incoming call. This key also answers a nearby ringing Telephone or Videophone.
- When your phone rings, nearby players can hear it unless **Silent mode** is on (in silent mode, only you feel the vibration). An on-screen notice shows who's calling and the keys to answer or decline.
- Holding the phone shows your signal bars next to the hotbar (or the current call's quality during a call).
- Use **Settings** for power, silent mode, do-not-disturb, unlisted mode, and blocked players.
- Use **Signal** to see what's serving you and what's weakening your reception, just like a [Signal Analyzer](analyzer.md).

## Videophone

The <ItemLink id="becom:machine:25009" showIcon="left">Videophone</ItemLink> is a wall-mounted speakerphone with a screen for wired networks (MV, 32 EU/t). Connect it to a Router with Phone Cable just like a Telephone.

- Right-click it to dial, answer, hang up, toggle the **Camera**, or use its 3 speed-dial keys (M1–M3).
- Everyone within **4 blocks** is automatically in the call and on camera; the speaker can be heard up to **16 blocks** away.
- It hangs up automatically 30 seconds after everyone walks away.

## Video calls

Mobile Phones, ME Phones, and Videophones all support video calls:
- **Front camera:** shows your character moving and nodding as you speak.
- **Rear camera:** shows your first-person view (Mobile and ME Phones only, in 1-on-1 calls at **High** quality or better; starts off by default). Videophones can still watch the other player's rear camera.

During a call, a small video window appears in the corner. Open the phone's **Video** tab to view it full-size, toggle cameras, or hide the window.

| Signal level | Front camera | Rear camera |
| --- | --- | --- |
| **Low** | Frozen ("Weak signal"); voice keeps working | Off |
| **Medium** | Low-res (48px), 5 fps, noisy | Off |
| **High** | Clearer (96px), 12 fps, slight noise | 2 fps |
| **Max** *(ME Phones only)* | Sharp (192px), full framerate, clean | 5 fps |

## ME Phone & ME Bridge

The <ItemLink id="becom:me_phone" showIcon="left">ME Phone</ItemLink> is a Mobile Phone tied into your AE2 network. Link it at an **ME Security Terminal** (just like a Wireless Terminal) and charge it in an **ME Charger**.

- Inside your ME Wireless Access Points' range, it gets **Max** signal — and ME Phones on the same ME network can call each other with no antennas at all.
- Outside ME range, it falls back to normal Mobile Phone behavior (antennas and satellites, up to High quality).
- Its apps can browse your ME storage and request autocrafting while in range (respecting your AE2 security and Craft permissions).

To call regular phones outside your ME network, place an <ItemLink id="becom:machine:25008" showIcon="left">ME Bridge</ItemLink>:
- Attach it to an ME cable (uses 1 channel) and wire any face to a Router or Exchange (the cable's tier sets its bandwidth).
- Powered by your ME network (64 AE/t + 16 AE/t per active call), it handles up to **8 calls** at Max quality.
- If your ME network spans dimensions via a Quantum Network Bridge, a single ME Bridge covers all of them.
