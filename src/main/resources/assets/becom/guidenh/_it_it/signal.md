---
navigation:
  title: Come funziona il segnale
  parent: index.md
  position: 90
  icon: becom:signal_analyzer
---

# Come funziona il segnale

Ogni chiamata o trasmissione radio viaggia tratto per tratto (ad esempio: telefono → antenna → antenna → satellite). Ogni tratto wireless ha una forza espressa in **dB (SNR)**. Il collegamento finale vale quanto il suo **tratto più debole**, e non supera mai il limite massimo dei dispositivi ai due capi.

## Livelli di segnale

| Livello | SNR minimo | Qualità audio |
| --- | --- | --- |
| **Nessuno** | Sotto 6 dB | Nessuna connessione; non puoi avviare collegamenti |
| **Basso** | 6 dB | Voce stretta, ruvida e rumorosa, ma comprensibile |
| **Medio** | 12 dB | Più chiara, banda limitata, leggero fruscio |
| **Alto** | 18 dB | Ampia e nitida, rumore appena percettibile |
| **Massimo** | 24 dB | Pulita |

**Limiti dei dispositivi:** Telefono fisso (**Basso**), Radio (**Medio**), Telefono cellulare e Videotelefono (**Alto**), Telefono ME (**Massimo**). Una chiamata tra due telefoni prende sempre il limite più basso dei due.

## Disturbi e caduta della linea

- **Voce a scatti:** tra **6 e 12 dB** brevi pezzi di voce spariscono (fino al 30% a 6 dB, poi migliora fino a scomparire a 12 dB).
- **Margine anti-sfarfallio:** una volta raggiunto un livello, il collegamento lo mantiene finché non scende **2 dB sotto** la soglia (quindi il livello Basso resta udibile fino a 4 dB). Sotto 4 dB non si sente più nulla.
- **Tempo di grazia:** se il segnale resta sotto **6 dB** per circa 3–4 secondi:
  - Una chiamata 1-a-1 cade (in una chiamata di gruppo esce solo chi ha perso il segnale).
  - Un telefono che stava squillando smette di squillare.
  - Su un canale radio la voce resta semplicemente muta finché non torna a 6 dB.

## Cavo vs. wireless

- I **cavi** sono digitali e perdono **0 dB**. Contano solo lunghezza e banda ([La rete cablata](wired.md)).
- I **tratti wireless** partono da un bilancio iniziale e perdono dB per cinque fattori:

| Fattore | Effetto |
| --- | --- |
| **Distanza** | Perde **6 dB** ogni volta che la distanza raddoppia (+6 dB di bilancio = portata raddoppiata in campo aperto). |
| **Terreno** | Colline o edifici che bloccano la linea retta tra i due capi (fino a **40 dB**). |
| **Copertura** | Blocchi che fermano la luce sopra la testa (tetti, foglie, acqua — **il vetro non conta**). Costa **1,5 dB/blocco** sulla banda radio (VHF) e **2,5 dB/blocco** sui telefoni (UHF), fino a 40 dB. Sotto terra il segnale sparisce. |
| **Meteo** | **3 dB** con la pioggia, **6 dB** con un temporale (dove cade pioggia/neve; i deserti restano sereni). Colpisce solo telefoni e satelliti. |
| **Rumore** | Penalità fissa di **10 dB** nelle dimensioni senza cielo, come il Nether (dove terreno e copertura non contano). |

**VHF vs. UHF:** le radio usano la banda VHF, che aggira meglio le colline. I telefoni usano la banda UHF, che richiede una linea di vista più libera.

> Le antenne si aggiornano entro un paio di secondi quando piazzi o rompi blocchi nel loro raggio (con una riscansione periodica di sicurezza ogni **5 minuti**).
