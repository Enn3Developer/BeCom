---
navigation:
  title: Radio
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

# Radio

Sbloccate in **MV**, le radio offrono **16 canali vocali aperti**. Chiunque sia sintonizzato sullo stesso canale sente tutto ciò che viene detto, e nessuno può essere bloccato. Tieni premuto <KeyBind id="key.becom.radio">Bloc Maiusc</KeyBind> (push-to-talk) per parlare.

## Walkie-talkie

Il <ItemLink id="becom:walkie_talkie" showIcon="left">Walkie-talkie</ItemLink> è una radio portatile con batteria MV integrata (si ricarica in qualsiasi caricatore o battery buffer GT di livello **MV o superiore**).

- **Funziona dall'inventario o da uno slot bauble.** Se si scarica del tutto, si spegne e dopo la ricarica va riacceso a mano.
- **Cambiare canale:** fai clic destro per scegliere il canale o spegnerlo, oppure **accovacciati + rotellina** mentre lo tieni in mano per cambiare al volo (sopra la hotbar compare una barra con i canali).
- **Trasmettere:** tieni premuto push-to-talk — mentre parli, sopra la hotbar compaiono una spia **TX** rossa e il numero del canale.
- **Portata e audio:** arriva a circa **80 blocchi** diretti in campo aperto, e molto più lontano tramite le [Antenne](antennas.md). Chiunque sia entro **6 blocchi** da un walkie-talkie che riceve sente anche lui l'audio.

## Ricetrasmettitore

Il <ItemLink id="becom:machine:25007" showIcon="left">Ricetrasmettitore</ItemLink> è una stazione radio fissa da base (MV, 32 EU/t).

- Avvicinati entro **2 blocchi** e tieni premuto push-to-talk per trasmettere con lui al posto del walkie-talkie.
- Il suo altoparlante diffonde il canale a chiunque sia entro **16 blocchi**.
- Arriva a circa **125 blocchi** diretti in campo aperto, e oltre tramite antenne.

## Come funziona la ricezione radio

- **Vince il percorso migliore:** senti sempre chi parla attraverso il segnale più forte — diretto radio-a-radio, tramite [Antenne](antennas.md) o tramite satelliti. La qualità radio arriva al massimo al livello **Medio**.
- **Uno alla volta:** se due persone parlano contemporaneamente, senti solo il segnale più forte. Finché qualcuno sta parlando, un altro giocatore gli passa davanti solo se il suo segnale è più forte di almeno **3 dB**.
- **Ponte satellitare:** a cielo aperto, con almeno **5 satelliti** in orbita sopra la tua dimensione, le radio si raggiungono a qualsiasi distanza ([Lo spazio e le altre dimensioni](space.md)). Con 5 satelliti il segnale è proprio al limite del Basso (pioggia o un tetto lo tagliano); **14 satelliti** lo tengono stabile al Medio. La radio resta sempre nella propria dimensione.
- **Distanza ravvicinata:** entro **16 blocchi** senti i giocatori direttamente tramite GTNH Voice, senza interferenze di BeCom.
