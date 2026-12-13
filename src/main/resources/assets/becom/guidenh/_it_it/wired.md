---
navigation:
  title: La rete cablata
  parent: index.md
  position: 80
  icon: becom:telephone
item_ids:
  - becom:telephone:*
  - becom:phone_cable:*
  - becom:machine:25001
  - becom:machine:25002
  - becom:machine:25003
  - becom:machine:25013
  - becom:machine:25016
  - becom:machine:25017
  - becom:machine:25018
  - becom:machine:25019
  - becom:machine:25020
  - becom:machine:25021
quest_ids:
  - "IHTr1EMRVx6vQQ7722eirw"
  - "8C-I8ufyVLmVIcogX6I1Ug"
  - "_xekW5q3V6-D2yESxW4Bqw"
  - "Dd10sdc7U-eNKPKXD7E0Ig"
  - "EXDKXjgxXWGVm2xGizbPmw"
---

# La rete cablata

La tua prima rete di comunicazione parte in **LV** con Telefoni fissi e cavi. I collegamenti via cavo sono digitali: non perdono mai qualità del segnale, né col sole né con la pioggia. Sul cavo contano solo la **lunghezza della tratta** e la **banda** (quante chiamate ci stanno insieme).

## Telefono

Il <ItemLink id="becom:telephone" showIcon="left">Telefono</ItemLink> è un blocco fisso. Appena lo piazzi ottiene il suo numero a 6 cifre e diventa tuo.

- **Clic destro** per alzare la cornetta (o rispondere se sta squillando). Se sulla rete c'è un solo altro telefono raggiungibile, lo chiama subito; altrimenti apre la schermata di composizione.
- **Allontanati** (oltre 1 blocco circa) o fai di nuovo **clic destro** per riagganciare.
- **Accovacciati + clic destro** per aprire lo schermo senza alzare la cornetta (impostazioni e registro chiamate).
- La qualità audio è limitata al livello **Basso** (voce stretta e ruvida, da vecchio telefono fisso).

**Tastiera e menu**
- **M1–M4 (Chiamata rapida):** Clic sinistro per chiamare il numero salvato. Clic destro per salvare il numero digitato (o svuotare lo slot se non hai scritto nulla). Solo il proprietario, la sua squadra o un operatore possono modificare i tasti rapidi.
- **Richiama** chiama l'ultimo numero composto.
- **Chiamate** scorre le chiamate recenti (una spia arancione indica quelle perse). Premi **Chiama** per richiamare, oppure premi **C** due volte per bloccare quel giocatore.
- **Menu** scorre **Non disturbare**, **Non in elenco** e la lista dei **bloccati**. Premi **Chiama** per cambiare l'impostazione mostrata, o **C** per sbloccare un giocatore.

## Cavi e bus

Esistono tre livelli di cavo. Ogni cavo si collega solo a cavi dello **stesso livello**, funziona come un cavo GregTech (usa le **tronchesi** per aprire o chiudere i lati) e non viene spazzato via dall'acqua.

| Cavo | Livello | Banda | Lunghezza max bus |
| --- | --- | --- | --- |
| <ItemLink id="becom:phone_cable:0" showIcon="left">Cavo telefonico</ItemLink> | LV | 16 KB/s | 128 blocchi |
| <ItemLink id="becom:phone_cable:1" showIcon="left">Cavo coassiale</ItemLink> | MV | 64 KB/s | 512 blocchi |
| <ItemLink id="becom:phone_cable:2" showIcon="left">Cavo in fibra</ItemLink> | HV | 256 KB/s | 4096 blocchi |

Una chiamata vocale usa **2 KB/s**, una videochiamata **8 KB/s**.

**Come funzionano i bus:**
- Un **bus** è una tratta continua di cavo dello stesso livello insieme a tutto ciò che vi è collegato.
- Ogni bus ha bisogno di un **Router** (o Centrale/Antenna) funzionante e smette del tutto di funzionare se supera la lunghezza massima del suo cavo.
- Tutto ciò che sta sullo stesso bus ne condivide la banda (una chiamata tra due telefoni sullo stesso bus lo attraversa due volte: verso il router e ritorno).
- Un Router **chiude** un bus: il cavo su un'altra faccia riparte da 0 blocchi. Tira un cavo tra due Router per collegare edifici diversi.

## Router

Un <ItemLink id="becom:machine:25003" showIcon="left">Router</ItemLink> smista le chiamate tra tutti i bus collegati alle sue facce. Accetta qualsiasi cavo fino al proprio livello:

| Router | Accetta cavi fino a | Chiamate max | Energia |
| --- | --- | --- | --- |
| <ItemLink id="becom:machine:25003" showIcon="left">Router</ItemLink> (LV) | Cavo telefonico | 8 | 8 EU/t |
| <ItemLink id="becom:machine:25002" showIcon="left">Router (MV)</ItemLink> | Cavo coassiale | 16 | 32 EU/t |
| <ItemLink id="becom:machine:25013" showIcon="left">Router (HV)</ItemLink> | Cavo in fibra | 32 | 128 EU/t |

Fai clic destro su un Router per vedere le chiamate attive, ogni bus collegato (tipo di cavo, lunghezza e carico) e tutti i telefoni o gateway su quei bus. Eventuali errori compaiono in rosso in fondo (o in arancione se sono avvisi).

## Line Hatch

I multiblocchi si collegano ai bus di cavo tramite le **Line Hatch**: <ItemLink id="becom:machine:25016" showIcon="left">Line Hatch (LV)</ItemLink>, <ItemLink id="becom:machine:25017" showIcon="left">Line Hatch (MV)</ItemLink> e <ItemLink id="becom:machine:25018" showIcon="left">Line Hatch (HV)</ItemLink>.

Ogni hatch accetta un solo cavo sulla **faccia frontale** (fino al proprio livello) e collega quel bus al multiblocco — smistando chiamate per una Centrale o un'Antenna, oppure facendo da dorsale per una Parabola satellitare. La sua spia si accende quando la struttura è attiva.

## Centrale

Una <ItemLink id="becom:machine:25001" showIcon="left">Centrale</ItemLink> è una sala di commutazione multiblocco per reti grandi — in pratica un Router espandibile ad alta capacità.

**Costruire la sala (larga 3 × alta 5 × profonda 5–19)**
- Costruisci una testata frontale (con il controller al centro della seconda fila) e una testata posteriore in casing.
- In mezzo inserisci **da 1 a 8 sezioni di rack**, separate da montanti di Frame Box, con una passerella di Frame Box lungo il colmo del tetto.
- Tutti i casing e i Frame Box devono essere dello **stesso livello** (LV + Steel, MV + Aluminium o HV + Stainless Steel). Mescolare livelli impedisce alla struttura di formarsi; per salire di livello devi cambiare i casing.
- Posiziona almeno un **Energy Hatch** e una **Line Hatch** su testate, tetto o pavimento.
- È supportata dallo **Structure Projector**: la dimensione dello stack (o il canale length) sceglie il numero di sezioni, mentre il canale machine casing sceglie il livello.

**Rack di commutazione e capacità**
Ogni sezione ospita fino a **4 Rack di commutazione** (due per parete laterale), fino al livello della sala:
- <ItemLink id="becom:machine:25019" showIcon="left">Rack di commutazione (LV)</ItemLink>: 8 chiamate (+4 EU/t)
- <ItemLink id="becom:machine:25020" showIcon="left">Rack di commutazione (MV)</ItemLink>: 16 chiamate (+16 EU/t)
- <ItemLink id="becom:machine:25021" showIcon="left">Rack di commutazione (HV)</ItemLink>: 32 chiamate (+64 EU/t)

Il consumo base della sala è **16 EU/t** (LV), **64 EU/t** (MV) o **256 EU/t** (HV) — così una sezione piena da 4 rack usa esattamente **1 A** del suo livello (32 / 128 / 512 EU/t). Gli Energy Hatch devono coprire il carico massimo della sala, ma i rack inattivi non consumano nulla: ogni rack assorbe i suoi EU/t solo mentre gestisce chiamate attive (in sincrono con le spie dei rack che si accendono dal davanti verso il fondo). Fai clic destro sul controller per vedere carico, stato dei rack e bus delle Line Hatch.

## Numeri, privacy e squadre

- Ogni telefono ottiene un **numero unico a 6 cifre** (al piazzamento per i fissi, o quando viene portato la prima volta per i portatili) e appartiene al proprio proprietario.
- Le impostazioni di privacy (**Non disturbare**, **Non in elenco**, **Bloccati**) possono essere cambiate solo dal proprietario, dalla sua squadra o da un operatore del server. Chi chiama ha al massimo 5 tentativi al minuto.
- Le **squadre** usano ServerUtilities (*My Team* accanto all'inventario): contano proprietario, moderatori e membri, non gli alleati. Sui server dedicati, la squadra predefinita `"singleplayer"` viene ignorata.
