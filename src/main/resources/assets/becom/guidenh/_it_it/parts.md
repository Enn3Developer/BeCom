---
navigation:
  title: Componenti e ricette
  parent: index.md
  position: 85
  icon: becom:part:3
item_ids:
  - becom:part:*
---

# Componenti e ricette

BeCom segue le convenzioni di crafting di GregTech:
- **Componenti intermedi:** si fanno nell'**Assembler**, oppure nel **Circuit Assembler** un livello di tensione più in basso.
- **Macchine piazzabili:** si fanno al banco attorno a uno scafo del loro livello, oppure costano meno nell'**Assembler** (metà circuiti, cavi GT, piastre e cavi BeCom).
- **Dispositivi portatili, Line Hatch, Rack di commutazione e tutto ciò che è ME:** solo nell'**Assembler**.

I **fluidi sostitutivi** seguono le regole standard di GTNH (controlla NEI per tutte le opzioni):

| Fluido | Alternative accettate |
| --- | --- |
| **Plastica** | Polietilene; PTFE (½ quantità); PBI (1/16 quantità) |
| **Gomma** | Gomma; Gomma stirene-butadiene (¾ quantità); Gomma siliconica (½ quantità) |
| **Lega per saldatura** | Lega per saldatura; Stagno (2× quantità); Piombo (4× quantità) |

## Cavi

Dato che i cavi di comunicazione coprono lunghe distanze, ogni ricetta nell'Assembler produce **4 cavi** usando solo un quarto dell'isolante rispetto ai cavi GT:

| Cavo | Livello | Ricetta (ne produce 4) |
| --- | --- | --- |
| <ItemLink id="becom:phone_cable:0" showIcon="left">Cavo telefonico</ItemLink> | LV | 8 fili sottili di rame + 144 L Gomma |
| <ItemLink id="becom:phone_cable:1" showIcon="left">Cavo coassiale</ItemLink> | MV | 4 fili sottili di rame ricotto + 1 lamina d'alluminio + 144 L Plastica |
| <ItemLink id="becom:phone_cable:2" showIcon="left">Cavo in fibra</ItemLink> | HV | 4 fibre di vetro + 144 L Plastica |

## Componenti audio

<ItemLink id="becom:part:0" showIcon="left">Altoparlante</ItemLink> e <ItemLink id="becom:part:1" showIcon="left">Microfono</ItemLink> si usano direttamente nel Walkie-talkie, nel Ricetrasmettitore e nel Telefono cellulare. Combinali su un filo per ottenere la <ItemLink id="becom:part:2" showIcon="left">Cornetta</ItemLink>, usata nel Telefono e nel Videotelefono.

<RecipeFor id="becom:part:0" />
<RecipeFor id="becom:part:1" />
<RecipeFor id="becom:part:2" />

## Moduli RF

Ogni Modulo RF unisce l'Emitter e il Sensor di un livello su una scheda: è il cuore di tutto ciò che trasmette via radio:

| Modulo | Usato in |
| --- | --- |
| <ItemLink id="becom:part:3" showIcon="left">Modulo RF (LV)</ItemLink> | Testa d'antenna T1 |
| <ItemLink id="becom:part:4" showIcon="left">Modulo RF (MV)</ItemLink> | Testa d'antenna T2, Ricetrasmettitore, Walkie-talkie, Ripetitore di portale, Scheda BeCom (radio) |
| <ItemLink id="becom:part:5" showIcon="left">Modulo RF (HV)</ItemLink> | Testa d'antenna T3, Telefono cellulare, Ripetitore di portale (HV), Satellite, Ricevitore radio per razzi, Rampa di lancio per satelliti, Parabola satellitare |
| <ItemLink id="becom:part:6" showIcon="left">Modulo RF (EV)</ItemLink> | Telefono ME, Ponte ME, Ripetitore di portale (EV) |

<RecipeFor id="becom:part:3" />
<RecipeFor id="becom:part:4" />
<RecipeFor id="becom:part:5" />
<RecipeFor id="becom:part:6" />

## Componenti di commutazione

| Componente | Livello | Usato in |
| --- | --- | --- |
| <ItemLink id="becom:part:7" showIcon="left">Commutatore crossbar</ItemLink> | LV | Router, Rack di commutazione (LV), Centrale |
| <ItemLink id="becom:part:8" showIcon="left">Scheda di commutazione</ItemLink> | MV | Router (MV), Rack di commutazione (MV), Ripetitore di portale |
| <ItemLink id="becom:part:9" showIcon="left">Commutatore di pacchetto</ItemLink> | HV | Router (HV), Rack di commutazione (HV), Ripetitore di portale (HV ed EV), Mirror dell'App Store |

<RecipeFor id="becom:part:7" />
<RecipeFor id="becom:part:8" />
<RecipeFor id="becom:part:9" />
