---
navigation:
  title: App del telefono
  parent: index.md
  position: 45
  icon: becom:becom_card
item_ids:
  - becom:becom_card:*
  - becom:machine:25022
  - becom:machine:25023
quest_ids:
  - "n3P0tSabXDS4eCuzXQVCYQ"
  - "Ed7TlqNoXOadd-3GRGTobw"
  - "183gZQtdWIyw-FukK6qBAA"
---

# App del telefono

Telefono cellulare e Telefono ME eseguono app scritte in Lua. Ogni telefono contiene un computer di OpenComputers che si
accende quando si apre un'app, o quando un'app in background ha da fare, e si spegne quando non serve. Finché è acceso,
le app consumano 8 EU/t dalla batteria del telefono: **Settings › Battery** elenca il consumo di oggi per uso,
Standby, Calls, Video e Screen, e ogni app per nome, con la sua quota.

## Avere le app

- **App Store:** il riquadro App Store nella schermata home, finché il telefono raggiunge un Mirror dell'App Store (più
  sotto). Le sue schede elencano le app più popolari (**Popular**), le nuove (**New**) e quelle installate sul tuo telefono (**Installed**). La pagina di un'app dice cosa può fare, quando è stata aggiornata e chi la
  vede, e ha **Report** per segnalarla agli operatori. Chiunque può pubblicare un'app da un computer: prima glielo
  chiede il suo telefono, per tutti o solo per la sua squadra, e va a suo nome, al massimo 32 app a testa. Gli operatori
  possono elencare le segnalazioni, nascondere un'app, leggerne la sorgente o toglierla per sempre.
- **Da un computer:** un computer con una Scheda BeCom offre un'app a un telefono tramite il suo numero. Chi lo porta vede
  l'offerta nella home, con chi la manda, da dove e cosa può fare, e la installa o la annulla. Installa solo app di
  persone di cui ti fidi.

Un telefono tiene 16 app. **Settings › Apps** le elenca. La pagina di ogni app ha un interruttore **Run in background**,
quante volte si è svegliata e quanta batteria ha usato oggi, sotto **It can** un interruttore per ogni cosa che l'app
dichiara (Network, Notifications, Calls, Camera), quanta memoria occupa e **Uninstall**. Spegnerne uno nega quella cosa
all'app, anche se l'ha chiesta. Un'app che non raggiunge il suo computer, senza segnale o col computer spento, ha
**Retry**; un'app andata in errore mostra l'errore su cui si è fermata.

## Il Mirror dell'App Store

L'App Store è di tutto il server, ma i telefoni ci arrivano solo attraverso un
<ItemLink id="becom:machine:25022" showIcon="left">Mirror dell'App Store</ItemLink>: una macchina HV, 64 EU/t,
collegata con il cavo su qualsiasi faccia a un bus. Un telefono con un percorso verso un mirror in funzione, attraverso
antenne, router e tutto ciò che porta una chiamata, apre lo store; senza, lo store lo dice. Ogni mirror porta allo
stesso store.

Un'installazione è un download: l'app scende dal mirror che il telefono raggiunge più in fretta, alla velocità di quel
percorso, e il pulsante si riempie man mano. Prende ciò che le chiamate lasciano di ogni collegamento, come ogni dato,
quindi un'app da 64 KB ci mette 16 secondi a Basso e un attimo sulla fibra. Se a metà il mirror esce di portata, si
ferma. Un telefono scarica un'app alla volta. Le app installate funzionano senza mirror; aggiornarne una è di nuovo un
download.

Anche un computer pubblica attraverso un mirror: `becom publish` ne vuole uno alla portata del computer. Un cacciavite
riserva un mirror alla squadra del suo proprietario, e di nuovo lo apre a tutti. Il suo schermo e WAILA mostrano i
download che serve ora e oggi.

## Il Mirror dell'App Store ME

Una rete ME arriva allo store attraverso un
<ItemLink id="becom:machine:25023" showIcon="left">Mirror dell'App Store ME</ItemLink>, senza cavi, router né ponti: i
Telefoni ME e le schede ME collegati a quella rete, in ogni dimensione che raggiunge, ci navigano, scaricano e
pubblicano. È una struttura EV, larga 5, alta 3 e profonda 3: due armadi server di EV Machine Casing ai lati di una
colonna di due Fluix Block, dietro un Quartz Glass sotto una Titanium Frame Box, con il controller in fondo alla colonna.
Le Energy Hatch vanno su qualsiasi casing.

Il suo controller è il suo collegamento a ME: finché è formata si unisce al cavo ME su qualsiasi faccia e prende un
canale; non formata, non si unisce a niente. Consuma 1536 EU/t e serve a 64 KB/s, e le sue Energy Hatch la mandano in
overclock come le strutture di GT con una ricetta: ogni overclock è il doppio della velocità per quattro volte
l'energia. Attraverso un Ponte ME sulla stessa rete ci arriva anche il resto di BeCom. Un cacciavite la riserva alla
squadra del suo proprietario, come l'altro mirror.

## La Scheda BeCom

<ItemLink id="becom:becom_card:0" showIcon="left">Scheda BeCom (radio)</ItemLink>,
<ItemLink id="becom:becom_card:1" showIcon="left">Scheda BeCom (cablata)</ItemLink> e
<ItemLink id="becom:becom_card:2" showIcon="left">Scheda BeCom (ME)</ItemLink> sono schede di OpenComputers. Danno al
computer un numero e il componente `becom`. La scheda radio ha il segnale di un Telefono cellulare tenuto dove sta il
computer. Quella cablata si unisce al bus il cui cavo è collegato al computer, a Massimo e alla velocità del suo cavo.
La scheda ME, collegata a una rete ME nella sua Security Station come un Telefono ME, si unisce a quella rete a Massimo
finché il computer sta nella portata dei suoi Punti d'accesso wireless. Legge e crafta su quella rete come le app di un
Telefono ME. Per la sicurezza di AE2 agisce come il primo giocatore che la porta con sé dopo il collegamento; finché
nessuno l'ha fatto, non può craftare.

Il disco degli strumenti, **becom**, è un disco loot di OpenComputers: combina un qualsiasi disco loot, come OpenOS,
con una chiave inglese, più volte, finché non diventa questo. Il suo programma `becom` fa i lavori comuni:

| Comando | Cosa fa |
| --- | --- |
| `becom number` | Il numero e il segnale di questo computer |
| `becom install <app> <numero>` | Offre un'app, la sua cartella o il suo unico file, a un telefono e aspetta la risposta |
| `becom publish <app>` | Chiede al giocatore più vicino, sul suo telefono, di pubblicare un'app a suo nome |
| `becom send <numero> <app.nome> <testo>` | Manda un messaggio a un'app su un telefono, o a un computer |
| `becom listen` | Stampa i dati man mano che arrivano |
| `becom root <numero>` | Chiede al proprietario di un telefono, sul telefono, di fargli il root, che lo cancella |
| `becom unroot <numero>` | Chiede al proprietario di un telefono, sul telefono, di togliergli il root, che lo cancella |
| `becom root install <id app> <numero>` | Chiede al proprietario di un telefono con il root di installarci l'app di una mod |
| `becom man [pagina]` | Il manuale di BeCom, tutta l'API delle app e della scheda, una pagina per volta (in inglese) |

Un telefono con il root si fida delle scelte del suo proprietario. Arriva senza nessuna app, nemmeno Telefono, e ogni
app può fare ciò che fanno solo le app di BeCom (ricevere chiamate, cambiare le impostazioni del telefono, gestire le
altre app, usare l'App Store) quando il proprietario glielo permette, nella richiesta d'installazione o in un'app
Impostazioni. Squilla per le chiamate quando un'app Impostazioni ha scelto la sua app per le chiamate. Togliere il root
riporta le app di BeCom. Entrambi cancellano il telefono: le sue app e i loro file, le chiamate, i bloccati e le
impostazioni. Un server può disattivare il root con `allowRoot`.

## Dati

App e computer si mandano dati tramite numero, fino a 8 KB per volta. I dati viaggiano come una chiamata: serve un
percorso tra i due capi, e la velocità è quella del capo più lento: 4, 16, 64 o 256 KB/s via radio da Basso a Massimo, o la
velocità di un bus sul cavo. I messaggi di chi manda partono uno dopo l'altro, a quella velocità. I dati
prendono ciò che le chiamate lasciano di ogni collegamento: le chiamate vengono sempre prima, e quando riempiono un
collegamento i dati aspettano. Il Router, la Centrale e ogni dorsale mostrano quanto prendono i dati.
Un'app in background si sveglia per i dati al massimo una volta al minuto, e fino ad allora i dati la aspettano. Chi
manda sa se l'app li ha presi, e se no perché: il telefono non ha l'app, l'app non può usare `net`, o la risposta non è
arrivata in tempo.

## Scrivere un'app

Un'app è Lua: un solo file `.lua`, o una cartella con un `main.lua` e i file che carica con `require`, fino a 64 KB in
tutto. Questa conta le pressioni:

```lua
local app = becom.app {
  api = 1, id = "counter", name = "Counter", accent = 0x2a8a4a,
  icon = { "........", ".aaaaaa.", ".a....a.", ".a.ff.a.", ".a.ff.a.", ".a....a.", ".aaaaaa.", "........" },
}
local on = app.on

function on.counter.add(state)
  local s = state.write()
  s.count = (s.count or 0) + 1
end

function app.view(state)
  return ui.page {
    title = "Counter",
    ui.value { text = "Pressed", value = state.count or 0 },
    ui.button { text = "Press", on = "counter.add", style = "go" },
  }
end

return app
```

Salvala come `counter.lua` su un computer con una BeCom Card, lancia `becom install counter.lua <numero>`, accetta sul
telefono, ed è nella schermata home. Installarla di nuovo la aggiorna.

- **Il manifesto.** `becom.app { ... }` apre `main.lua`, scritto per esteso: niente variabili né calcoli, perché il
  server lo legge senza eseguire nulla. `id` va da 1 a 32 tra a-z, 0-9 e _, e resta lo stesso da una versione
  all'altra; `name` sta sotto il riquadro; `icon` è di 8 righe da 8, ognuna un codice colore di Minecraft da 1 a f, `.`
  per nessuno.
- **I messaggi.** Tutto ciò che succede a un'app è un messaggio, che esegue la funzione col suo nome. Il pulsante manda
  `counter.add`, quindi premerlo esegue `on.counter.add`. Il telefono manda i suoi: `on.app.start` quando l'app si
  carica, `on.app.open` quando arriva sullo schermo.
- **Lo stato.** Le funzioni ricevono lo stato dell'app in sola lettura. `state.write()` lo restituisce scrivibile, ed è
  questo che ridisegna: dopo le funzioni, `view` costruisce la pagina dallo stato, con i widget. `view` legge solo il
  suo stato, e non cambia nulla.
- **Gli usi.** `uses = { "net", "notify", "storage" }` nel manifesto dice cos'altro può fare l'app: mandare dati,
  notificare, tenere file e così via. Il telefono li elenca prima di installare l'app, e ognuno si può disattivare in
  seguito.
- **Gli effetti.** `net.send`, `phone.notify`, `timer.after` e simili non aspettano mai. Le loro risposte tornano come
  messaggi, alla funzione che indichi.
- **Cosa resta.** Lo stato sopravvive al telefono che dorme e al server che si riavvia, quasi sempre: un aggiornamento,
  un crash o un telefono a corto di memoria fanno ripartire l'app da zero, con lo stato vuoto. Ciò che deve restare va
  in `storage`.
- **Gli errori.** Un errore ferma l'app alla sua riga, e il telefono mostra dove. `print` scrive nel registro dell'app,
  che **Settings › Apps** mostra.

`apps/notes.lua` sul disco degli strumenti è un esempio più completo: file, una domanda, e note mandate da altri
computer. Tutto il resto è nel manuale, in inglese: `becom man`, su un qualsiasi computer con una BeCom Card, ne
elenca le pagine.
