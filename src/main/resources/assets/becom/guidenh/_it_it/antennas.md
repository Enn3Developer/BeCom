---
navigation:
  title: Antenne
  parent: index.md
  position: 75
  icon: becom:machine:25004
item_ids:
  - becom:machine:25004
  - becom:machine:25005
  - becom:machine:25006
quest_ids:
  - "UYdKN4lyUKWOiqsyX6luCQ"
  - "BRsUHvwqVhSei0mx4y1eWg"
  - "fia8emGdXIqzunSxVhLBng"
---

# Antenne

Le antenne portano la tua rete via etere. Un'antenna attiva:
- Dà segnale ai **walkie-talkie** (banda radio) e ai **telefoni** (banda telefonica) nel suo raggio *(tranne i Telefoni ME già dentro la loro rete ME)*.
- Ripete tutti i **16 canali radio**.
- Si collega automaticamente alle **altre antenne** a portata (separatamente per radio e chiamate, purché il segnale sia almeno Basso).
- Funziona come **Router** per tutti i bus collegati alle sue Line Hatch: collegando un Telefono o un Router a un'antenna unisci la rete cablata a quella wireless.

## Livelli e caratteristiche

| Antenna | Controller | Struttura | Casing | Altezza albero | Energia | Chiamate | Portata in campo aperto |
| --- | --- | --- | --- | --- | --- | --- | --- |
| **T1** (LV) | <ItemImage id="becom:machine:25004">Testa d'antenna T1</ItemImage> | Albero strallato, 1 dipolo | LV Machine Casing | 6–32 Steel Frame Box | 24 EU/t | 4 | ~64 blocchi |
| **T2** (MV) | <ItemImage id="becom:machine:25005">Testa d'antenna T2</ItemImage> | Albero strallato più alto, 2 dipoli incrociati | MV Machine Casing | 8–32 Aluminium Frame Box | 96 EU/t | 8 | ~128 blocchi |
| **T3** (HV) | <ItemImage id="becom:machine:25006">Testa d'antenna T3</ItemImage> | Traliccio autoportante, antenne a pannello | HV Machine Casing | 10–32 Stainless Steel Frame Box | 384 EU/t | 16 | ~256 blocchi |

## Consigli di costruzione

- **L'altezza conta molto:** la testa sta in cima all'albero. Un albero alto su una collina copre un'area enormemente più grande della stessa antenna piazzata in una valle.
- **Controlla NEI** per lo schema blocco per blocco. T1 e T2 hanno tre stralli ancorati a blocchi di casing; la T3 è un traliccio autoportante. L'**Energy Hatch** e le eventuali **Line Hatch** vanno nello shelter degli apparati davanti alla base.
- **Energia e overclock:** un'antenna funziona solo finché è alimentata e con il chunk caricato. Fornire più energia tramite Energy Hatch la manda automaticamente in overclock (**2× chiamate per 4× energia**, stessa portata).

## Schermata dell'antenna e blocco squadra

Fai clic destro sulla **Testa d'antenna** per aprire la sua interfaccia:
- Vedi le antenne collegate e i bus delle Line Hatch.
- Esplori la **mappa di copertura**, che mostra il segnale atteso a terra attorno alla torre (sia per radio che per telefoni).
- **Blocco squadra:** il proprietario, la sua squadra (ServerUtilities *My Team*, esclusi alleati e la squadra `"singleplayer"` sui server dedicati) o un operatore possono riservare l'antenna alla squadra. Un'antenna riservata serve solo i dispositivi della squadra, ma continua a fare da ponte per le chiamate tra antenne.

> Le antenne scansionano il terreno circostante quando si formano, si aggiornano entro un paio di secondi ogni volta che piazzi o rompi blocchi che cambiano il profilo del terreno nei dintorni, e fanno comunque una riscansione periodica ogni **5 minuti**.
