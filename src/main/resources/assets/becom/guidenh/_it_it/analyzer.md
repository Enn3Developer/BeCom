---
navigation:
  title: L'Analizzatore di segnale
  parent: index.md
  position: 65
  icon: becom:signal_analyzer
item_ids:
  - becom:signal_analyzer:*
quest_ids:
  - "8sQY72VCXU2ZURqIKp1zVw"
---

# L'Analizzatore di segnale

Tieni in mano un <ItemLink id="becom:signal_analyzer" showIcon="left">Analizzatore di segnale</ItemLink> per vedere in sovrimpressione la tua ricezione wireless, aggiornata ogni secondo. Non consuma energia. *(Gli operatori del server possono anche usare `/becom signal` in chat.)*

Misura entrambe le bande wireless nel punto in cui ti trovi:
- **Radio (VHF):** ciò che riceverebbe un Walkie-talkie da antenne e satelliti.
- **Telefoni (UHF):** ciò che riceverebbe un Telefono cellulare.

## Vista rapida vs. vista dettagliata

**A colpo d'occhio:** ogni banda mostra le tacche di segnale, l'SNR in dB (colorato per livello) e la **perdita maggiore** — il primo problema da risolvere. Se nulla ti ostacola, mostra invece cosa ti sta servendo (antenna T1/T2/T3 o satelliti). *"Nessun servizio"* indica che un telefono qui non ha campo (nota: i Walkie-talkie possono comunque parlare tra loro direttamente fino a ~80 blocchi, cosa che l'analizzatore non mostra).

**Tieni premuto Accovacciati** per il dettaglio completo:
- Mostra l'antenna che ti serve (con distanza e freccia direzionale) oppure i satelliti in orbita.
- Disegna una barra per il **bilancio iniziale** (T1: 42 dB, T2: 48 dB, T3: 54 dB; oppure forza dei satelliti), seguita da tutte le perdite ordinate dalla più grande, e quanti dB mancano per salire al livello successivo ([Come funziona il segnale](signal.md)).

## Risolvere i problemi di segnale

- **La perdita maggiore è il terreno:** c'è una collina o un edificio in mezzo. Alza l'antenna su un albero più alto o spostala in cima a un'altura.
- **La perdita maggiore è la distanza:** avvicinati, passa a un'antenna di livello superiore o metti un'antenna intermedia a metà strada.
- **Nessun segnale sotto terra (Copertura):** la roccia sopra di te blocca più dB di quanto qualsiasi antenna possa compensare. Porta giù un cavo dalla Line Hatch di un'antenna in superficie e piazza un Telefono fisso.
- **Prende fuori, cade dentro:** la copertura conta ogni blocco dai tuoi occhi fino alla cima del tetto (anche un tetto di 1 blocco sopra una stanza alta 2 costa ~3,5 dB sui telefoni, e soffitti più alti costano ancora di più). Esci all'aperto, usa lucernari in vetro o avvicina un'antenna.
- **Perdita da meteo:** pioggia o temporale su di te o sull'antenna (colpisce telefoni e satelliti). Passerà da sola.
- **Rumore (10 dB):** penalità fissa nelle dimensioni senza cielo, come il Nether.
