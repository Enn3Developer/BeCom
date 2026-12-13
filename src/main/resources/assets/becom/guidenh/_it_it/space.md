---
navigation:
  title: Lo spazio e le altre dimensioni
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

# Lo spazio e le altre dimensioni

Le antenne coprono solo aree locali in una singola dimensione. Per coprire un intero mondo — o chiamare amici nel Nether, nell'End o su altri pianeti — ti servono **satelliti** e **Ripetitori di portale**.

## Satelliti e Rampa di lancio

Combina un <ItemLink id="becom:satellite" showIcon="left">Satellite</ItemLink> con i pezzi del razzo di Galacticraft per costruire un <ItemLink id="becom:satellite_rocket" showIcon="left">Razzo per satelliti</ItemLink>, poi lancialo da una <ItemLink id="becom:machine:25010" showIcon="left">Rampa di lancio per satelliti</ItemLink>.

**Costruire e usare la Rampa di lancio**
- Costruita in **Clean Stainless Steel Machine Casing** e **Stainless Steel Frame Box** (controlla NEI per la rampa 7×7, la fossa di scarico, la torre di servizio, il serbatoio e i parafulmini).
- **Hatch:** Energy Hatch e Maintenance Hatch sul bordo anteriore accanto al controller; Input Bus (per i razzi) alla base della torre di servizio; Input Hatch (per il carburante) sul serbatoio del propellente.
- **Cielo aperto:** qualsiasi blocco che blocca la luce sopra la fossa mette il lancio in pausa *(il vetro va bene)*.
- **Costo del lancio:** **30 secondi** a **480 EU/t** e **1.000 L** di carburante per satellite. Va in overclock come i multiblocchi GT (**metà tempo per 4× energia**); i problemi di manutenzione lo rallentano.
- **Durata in orbita:** i satelliti rientrano dopo circa **100 giorni di Minecraft** (~33 ore di server acceso; dormire non accelera il rientro), quindi continua a lanciarne di nuovi.

Apri lo schermo della rampa per vedere lo stato del lancio, il carburante e la scheda **Orbita** — con la costellazione di ogni dimensione, le chiamate attive e una previsione a 60 giorni che ti avvisa prima che il livello del segnale cali.

## Copertura satellitare

Quando ci sono satelliti in orbita sopra una dimensione, ogni Telefono cellulare, Walkie-talkie e Ricetrasmettitore a **cielo aperto** può agganciarli (i Telefoni ME li usano solo fuori dalla portata ME; le dimensioni senza cielo, come il Nether, non possono avere satelliti).

| Satelliti in orbita | Livello segnale |
| --- | --- |
| **5** | Basso *(proprio al limite — pioggia o un tetto lo tagliano)* |
| **14** | Medio *(stabile)* |
| **37** | Alto |
| **100** | Massimo *(tetto massimo)* |

- **Capacità:** ogni satellite gestisce **2 chiamate simultanee**, condivise da tutto ciò che usa il cielo di quella dimensione (telefoni, parabole e ricevitori planetari).
- **Meteo e copertura:** i tetti indeboliscono il segnale; la pioggia costa **3 dB** e i temporali **6 dB**. Sotto terra il segnale satellitare sparisce.
- **Radio:** a cielo aperto, le radio si raggiungono a qualsiasi distanza nella stessa dimensione tramite i satelliti (senza però attraversare dimensioni).

## Parabola satellitare

Una <ItemLink id="becom:machine:25011" showIcon="left">Parabola satellitare</ItemLink> collega la tua rete cablata a ogni altra Parabola satellitare nella stessa dimensione — e nell'Overworld anche a qualsiasi pianeta con un Ricevitore radio per razzi.

- **Struttura:** una parabola di Clean Stainless Steel larga 7 rivolta verso l'alto, con un illuminatore su quattro sostegni in Stainless Steel Frame Box e un basamento ai piedi con controller, Energy Hatch, Maintenance Hatch e **una sola Line Hatch**. Richiede cielo aperto sopra l'intera parabola.
- **Dorsale (Backhaul):** collega la Line Hatch con un cavo a un Router o a una Centrale (il livello del cavo determina la banda).
- **Energia e capacità:** **384 EU/t** per un massimo di **32 chiamate** (overclock **2× chiamate per 4× energia**), limitato anche dal livello del segnale satellitare (Basso: 4 KB/s / 2 chiamate, Medio: 16 KB/s, Alto: 64 KB/s, Massimo: 256 KB/s).
- **Meteo e manutenzione:** la pioggia costa **3 dB**, i temporali **6 dB** e ogni problema di manutenzione **2 dB**. Fai clic destro sul controller per verificare segnale, cielo, manutenzione e dorsale.

## Ricevitore radio per razzi (altri pianeti)

Per collegare una luna, un pianeta o una stazione spaziale all'Overworld:
1. Parcheggia un razzo di Galacticraft *(costruito con dei bauli per avere una stiva)* su una piattaforma di lancio di Galacticraft.
2. Metti un <ItemLink id="becom:rocket_radio_receiver" showIcon="left">Ricevitore radio per razzi</ItemLink> nella sua stiva *(se sei appena atterrato, prendi il razzo dalla sua cassa e piazzalo prima su una piattaforma)*.
3. Tieni caricato il chunk del razzo.

Il razzo parcheggiato diventa un'**antenna T1** (~64 blocchi di portata, **4 chiamate**) collegata ai satelliti dell'Overworld a qualità **Alta** (servono almeno **5 satelliti** sopra l'Overworld).
- I telefoni nell'Overworld a cielo aperto e le reti con una Parabola satellitare possono chiamare quel pianeta; due pianeti con ricevitori si chiamano tra loro passando per l'Overworld.
- I razzi non accettano cavi direttamente: per collegare la rete cablata di un pianeta, piazza un'antenna a portata del razzo e cabla la base alla sua Line Hatch.

## Ripetitore di portale

Un <ItemLink id="becom:machine:25012" showIcon="left">Ripetitore di portale</ItemLink> unisce le reti attraverso portali del **Nether**, dell'**End**, del **Twilight Forest** e di **Personal Space** a qualità **Alta**.

**Come accoppiarli:**
1. Piazza un Ripetitore di portale entro **4 blocchi** da un portale e collegalo su qualsiasi faccia a un Router o a una Centrale.
2. Attraversa il portale, piazza un secondo ripetitore entro 4 blocchi dall'uscita e collegalo a un Router o a una Centrale da quel lato.
3. Si accoppiano automaticamente appena entrambi sono alimentati ai due lati dello stesso portale.

| Ripetitore | Energia | Chiamate max | Banda |
| --- | --- | --- | --- |
| <ItemLink id="becom:machine:25012" showIcon="left">Ripetitore di portale</ItemLink> (MV) | 32 EU/t | 16 | 64 KB/s |
| <ItemLink id="becom:machine:25014" showIcon="left">Ripetitore di portale (HV)</ItemLink> | 128 EU/t | 32 | 128 KB/s |
| <ItemLink id="becom:machine:25015" showIcon="left">Ripetitore di portale (EV)</ItemLink> | 512 EU/t | 64 | 256 KB/s |

La coppia lavora sempre al livello del ripetitore **più basso**.

## Riepilogo: chiamate tra dimensioni

- **Overworld ↔ Pianeta:** satelliti sull'Overworld + un **Ricevitore radio per razzi** sul pianeta.
- **Pianeta ↔ Pianeta:** attraverso i satelliti dell'Overworld, con un ricevitore su ciascun pianeta.
- **Overworld ↔ Nether / End / Twilight Forest / Personal Space:** una coppia di **Ripetitori di portale** ai due lati del portale.
- **Catene più lunghe:** puoi combinarli (es. Nether → Overworld → Luna). Le altre dimensioni non sono ancora raggiungibili e i canali radio restano sempre nella propria dimensione.
