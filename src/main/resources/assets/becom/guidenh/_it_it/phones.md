---
navigation:
  title: Telefoni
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

# Telefoni

Qualsiasi telefono sulla tua rete può chiamare qualunque altro telefono raggiungibile. Una chiamata può includere fino a **8 giocatori**: chiunque sia già in chiamata può aggiungere altri contatti dalla tastiera o dalla rubrica.

La qualità della chiamata dipende sempre dal tratto più debole del percorso e dal limite dei due telefoni collegati.

## Telefono cellulare

Il <ItemLink id="becom:mobile_phone" showIcon="left">Telefono cellulare</ItemLink> ti permette di chiamare e ricevere ovunque ci sia campo — tramite antenne (circa 64 blocchi da una T1 in campo aperto) oppure tramite satelliti a cielo aperto ([Lo spazio e le altre dimensioni](space.md)). La qualità arriva fino al livello **Alto**.

**Per iniziare**
- Ti basta tenerlo nell'inventario una volta: ottiene subito il suo numero a 6 cifre e diventa tuo.
- Funziona sia dall'inventario che da uno slot bauble, senza bisogno di tenerlo in mano per ricevere chiamate.
- Si ricarica in un qualsiasi caricatore o battery buffer GregTech di livello **HV o superiore** (batteria da 1.200.000 EU; consuma 4 EU/t in standby e 16 EU/t in chiamata). Se si scarica del tutto, dopo la ricarica dovrai riaccenderlo a mano.

**Comandi e interfaccia**
- Premi <KeyBind id="key.becom.phone">N</KeyBind> per rispondere, riagganciare o aprire lo schermo del telefono. Premi **Maiusc + <KeyBind id="key.becom.phone">N</KeyBind>** per rifiutare una chiamata. Lo stesso tasto risponde anche a un Telefono fisso o a un Videotelefono vicino che sta squillando.
- Quando squilla, lo sentono anche i giocatori vicini, a meno che non attivi la **modalità silenziosa** (in quel caso senti solo la vibrazione). Un avviso a schermo mostra chi chiama e i tasti per rispondere o rifiutare.
- Tenendolo in mano vedi le tacche del segnale accanto alla hotbar (o la qualità della chiamata in corso).
- In **Settings** trovi accensione, modalità silenziosa, non disturbare, modalità non in elenco e lista bloccati.
- In **Signal** vedi a cosa sei agganciato e cosa ti sta indebolendo il segnale, esattamente come con l'[Analizzatore di segnale](analyzer.md).

## Videotelefono

Il <ItemLink id="becom:machine:25009" showIcon="left">Videotelefono</ItemLink> è un vivavoce con schermo pensato per le reti cablate (MV, 32 EU/t). Si collega a un Router con Cavo telefonico, esattamente come un Telefono fisso.

- Fai clic destro per comporre un numero, rispondere, riagganciare, accendere o spegnere la **Camera** o usare i 3 tasti rapidi (M1–M3).
- Chiunque si trovi entro **4 blocchi** entra automaticamente nella chiamata e nell'inquadratura; l'altoparlante si sente fino a **16 blocchi**.
- Riaggancia da solo 30 secondi dopo che tutti si sono allontanati.

## Videochiamate

Telefoni cellulari, Telefoni ME e Videotelefoni supportano le videochiamate:
- **Fotocamera frontale:** mostra il tuo personaggio, che si muove e annuisce mentre parli.
- **Fotocamera posteriore:** mostra ciò che vedi in prima persona (solo su Telefono cellulare e Telefono ME, nelle chiamate 1-a-1 con segnale **Alto** o superiore; parte spenta). Il Videotelefono può comunque vedere la fotocamera posteriore dell'altro giocatore.

Durante una chiamata compare una piccola finestra video in un angolo. Dalla scheda **Video** del telefono puoi ingrandirla a tutto schermo, gestire le fotocamere o nasconderla.

| Livello segnale | Fotocamera frontale | Fotocamera posteriore |
| --- | --- | --- |
| **Basso** | Bloccata ("Segnale debole"); la voce continua | Spenta |
| **Medio** | Bassa risoluzione (48px), 5 fps, disturbata | Spenta |
| **Alto** | Più nitida (96px), 12 fps, leggero rumore | 2 fps |
| **Massimo** *(solo Telefoni ME)* | Nitida (192px), fluida, pulita | 5 fps |

## Telefono ME e Ponte ME

Il <ItemLink id="becom:me_phone" showIcon="left">Telefono ME</ItemLink> è un Telefono cellulare integrato nella tua rete AE2. Collegalo a un **Terminale di sicurezza ME** (come un Terminale wireless) e ricaricalo in un **Caricatore ME**.

- Nel raggio dei tuoi Punti d'accesso wireless ME ha segnale **Massimo**, e i Telefoni ME sulla stessa rete si chiamano tra loro senza bisogno di antenne.
- Fuori dal raggio ME funziona come un normale Telefono cellulare (antenne e satelliti, fino a segnale Alto).
- Quando è in rete, le sue app possono leggere le scorte e avviare crafting automatici (rispettando i tuoi permessi di sicurezza e Craft di AE2).

Per chiamare telefoni esterni alla rete ME, ti serve un <ItemLink id="becom:machine:25008" showIcon="left">Ponte ME</ItemLink>:
- Collegalo a un cavo ME (usa 1 canale) e cabla una faccia qualsiasi a un Router o a una Centrale (il livello del cavo decide la banda).
- Usa l'energia della rete ME (64 AE/t + 16 AE/t per chiamata attiva) e gestisce fino a **8 chiamate** a qualità Massima.
- Se la tua rete ME attraversa più dimensioni con un Quantum Network Bridge, un solo Ponte ME copre tutto.
