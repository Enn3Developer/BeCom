---
navigation:
  title: Parts and recipes
  parent: index.md
  position: 85
  icon: becom:part:3
item_ids:
  - becom:part:*
---

# Parts and recipes

BeCom follows standard GregTech crafting conventions:
- **Intermediate parts:** Crafted in the **Assembler**, or in the **Circuit Assembler** one voltage tier lower.
- **Placeable machines:** Crafted in a crafting table around a machine hull of their tier, or made cheaper in the **Assembler** (half the circuits, GT cables, plates, and BeCom cables).
- **Handhelds, Line Hatches, Switching Racks, and ME items:** **Assembler** only.

**Fluid substitutes** follow GTNH defaults (check NEI for every option):

| Fluid | Accepted alternatives |
| --- | --- |
| **Plastic** | Polyethylene; PTFE (½ amount); PBI (1/16 amount) |
| **Rubber** | Rubber; Styrene-Butadiene Rubber (¾ amount); Silicone Rubber (½ amount) |
| **Solder** | Soldering Alloy; Tin (2× amount); Lead (4× amount) |

## Cables

Because communication cables run over long distances, each Assembler recipe outputs **4 cables** using a quarter of the usual GT insulation:

| Cable | Tier | Recipe (yields 4) |
| --- | --- | --- |
| <ItemLink id="becom:phone_cable:0" showIcon="left">Phone Cable</ItemLink> | LV | 8 Fine Copper Wire + 144 L Rubber |
| <ItemLink id="becom:phone_cable:1" showIcon="left">Coaxial Cable</ItemLink> | MV | 4 Fine Annealed Copper Wire + 1 Aluminium Foil + 144 L Plastic |
| <ItemLink id="becom:phone_cable:2" showIcon="left">Fibre Cable</ItemLink> | HV | 4 Glass Fiber + 144 L Plastic |

## Audio parts

<ItemLink id="becom:part:0" showIcon="left">Loudspeaker</ItemLink> and <ItemLink id="becom:part:1" showIcon="left">Microphone</ItemLink> are used directly in the Walkie-Talkie, Transceiver, and Mobile Phone. Combine them on a cord to make a <ItemLink id="becom:part:2" showIcon="left">Handset</ItemLink> for the Telephone and Videophone.

<RecipeFor id="becom:part:0" />
<RecipeFor id="becom:part:1" />
<RecipeFor id="becom:part:2" />

## RF Modules

Each RF Module pairs a tier's Emitter and Sensor on a circuit board — the core of every wireless device:

| Module | Used in |
| --- | --- |
| <ItemLink id="becom:part:3" showIcon="left">RF Module (LV)</ItemLink> | Antenna T1 |
| <ItemLink id="becom:part:4" showIcon="left">RF Module (MV)</ItemLink> | Antenna T2, Transceiver, Walkie-Talkie, Portal Relay, BeCom Card (Radio) |
| <ItemLink id="becom:part:5" showIcon="left">RF Module (HV)</ItemLink> | Antenna T3, Mobile Phone, Portal Relay (HV), Satellite, Rocket Radio Receiver, Satellite Launch Pad, Satellite Dish |
| <ItemLink id="becom:part:6" showIcon="left">RF Module (EV)</ItemLink> | ME Phone, ME Bridge, Portal Relay (EV) |

<RecipeFor id="becom:part:3" />
<RecipeFor id="becom:part:4" />
<RecipeFor id="becom:part:5" />
<RecipeFor id="becom:part:6" />

## Switching parts

| Part | Tier | Used in |
| --- | --- | --- |
| <ItemLink id="becom:part:7" showIcon="left">Crossbar Switch</ItemLink> | LV | Router, Switching Rack (LV), Exchange |
| <ItemLink id="becom:part:8" showIcon="left">Switching Board</ItemLink> | MV | Router (MV), Switching Rack (MV), Portal Relay |
| <ItemLink id="becom:part:9" showIcon="left">Packet Switch</ItemLink> | HV | Router (HV), Switching Rack (HV), Portal Relay (HV & EV), App Store Mirror |

<RecipeFor id="becom:part:7" />
<RecipeFor id="becom:part:8" />
<RecipeFor id="becom:part:9" />
