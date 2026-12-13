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
  - "9ik2e6GIVgGCXcNG0L49mw"
  - "iAOfLdCzXrOtpSbV0Nzv7g"
  - "52tJ4JT8Uce8rZt_sBSe_Q"
  - "QaLrDIgjWOK04PfoiKKbCQ"
---

# App del telefono

Telefono cellulare e Telefono ME possono eseguire **app personalizzate scritte in Lua**. Sotto il cofano, ogni telefono ha un piccolo computer OpenComputers che si accende quando apri un'app (o quando un'app in background ha lavoro) e si spegne quando non serve. Mentre le app girano consumano **8 EU/t** dalla batteria — apri **Settings › Battery** per vedere i consumi di oggi divisi tra Standby, Calls, Video, Screen e singole app.

## Installare e gestire le app

Un telefono tiene fino a **16 app**. Puoi ottenerle in due modi:
- **App Store:** apri l'icona App Store sulla home mentre il telefono raggiunge un **Mirror dell'App Store**. Puoi sfogliare **Popular**, **New** o **Installed**, controllare i permessi prima di installare o usare **Report** per segnalare app problematiche agli operatori. Chiunque può pubblicare fino a 32 app (pubbliche o solo per la squadra) da un computer, confermando dal proprio telefono.
- **Direttamente da un computer:** un computer OpenComputers con una Scheda BeCom può inviare un'offerta d'installazione al numero di un telefono. Prima di accettare vedrai chi l'ha mandata e quali permessi richiede. *Installa solo app di persone di cui ti fidi.*

In **Settings › Apps** puoi attivare o disattivare **Run in background**, revocare singoli permessi sotto **It can** (Network, Notifications, Calls, Camera), controllare batteria, memoria e log di errore, oppure disinstallare con **Uninstall**.

## Mirror dell'App Store

L'App Store è condiviso da tutto il server, ma i telefoni vi accedono solo tramite un <ItemLink id="becom:machine:25022" showIcon="left">Mirror dell'App Store</ItemLink> (HV, **64 EU/t**).

- Collega una faccia qualsiasi con un cavo a un bus raggiungibile dai tuoi telefoni (tramite router, antenne, satelliti, ecc.).
- I download usano la banda lasciata libera dalle chiamate vocali: un'app da 64 KB impiega circa 16 secondi con segnale Basso, oppure un attimo su fibra. Se perdi il segnale a metà, il download si ferma. Si scarica un'app alla volta.
- Anche i computer hanno bisogno di un mirror raggiungibile per usare `becom publish`.
- Le app già installate funzionano anche senza mirror; ti serve solo per sfogliare, installare o aggiornare.
- Fai clic destro con un **cacciavite** per riservare il mirror alla tua squadra (o riaprirlo a tutti).

## Mirror dell'App Store ME

Per le basi AE2, il <ItemLink id="becom:machine:25023" showIcon="left">Mirror dell'App Store ME</ItemLink> è un **multiblocco EV** (5×3×3: due armadi server in EV Machine Casing ai lati di due Fluix Block dietro Quartz Glass, sotto una Titanium Frame Box, con il controller in basso al centro).

- Una volta formato, il controller si collega direttamente al cavo ME su qualsiasi faccia (usa **1 canale**) — niente cavi telefonici né router per i Telefoni ME e le schede ME su quella rete.
- Consuma **1.536 EU/t** e serve a **64 KB/s**, andando in overclock come un multiblocco GT (**2× velocità per 4× energia**).
- Se sulla stessa rete ME c'è un Ponte ME, anche i telefoni normali della tua rete BeCom possono scaricare da qui. Usa un **cacciavite** per l'accesso riservato alla squadra.

## Schede BeCom (OpenComputers)

Inserisci una Scheda BeCom in un computer OpenComputers per dargli un numero di telefono e il componente `becom`:
- <ItemLink id="becom:becom_card:0" showIcon="left">Scheda BeCom (radio)</ItemLink>: si collega via etere come un Telefono cellulare nella posizione del computer.
- <ItemLink id="becom:becom_card:1" showIcon="left">Scheda BeCom (cablata)</ItemLink>: si collega a qualità **Massima** a un cavo BeCom attaccato al computer.
- <ItemLink id="becom:becom_card:2" showIcon="left">Scheda BeCom (ME)</ItemLink>: collegala a un Terminale di sicurezza ME come un Telefono ME per avere segnale **Massimo** nella portata dei Punti d'accesso wireless. Legge e crafta sulla rete ME usando i permessi del primo giocatore che la porta con sé dopo il collegamento.

Per ottenere il disco degli strumenti **becom**, combina qualsiasi disco loot di OpenComputers (come OpenOS) con una chiave inglese più volte, finché non diventa `becom`. I suoi comandi principali:

| Comando | A cosa serve |
| --- | --- |
| `becom number` | Mostra numero e segnale del computer |
| `becom install <app> <numero>` | Offre un file `.lua` o una cartella app a un telefono |
| `becom publish <app>` | Chiede al giocatore più vicino, sul telefono, di pubblicare un'app |
| `becom send <numero> <app.nome> <testo>` | Invia un messaggio dati a un'app su un telefono o a un computer |
| `becom listen` | Stampa i messaggi dati in arrivo |
| `becom root <numero>` / `becom unroot <numero>` | Chiede al proprietario di fare o togliere il root *(cancella il telefono)* |
| `becom root install <id app> <numero>` | Installa l'app di una mod su un telefono con root |
| `becom man [pagina]` | Apre il manuale completo dell'API (in inglese) |

> **Root:** un telefono con il root parte completamente vuoto (nessuna app di sistema) e ti permette di concedere permessi di sistema (gestire chiamate, cambiare impostazioni, gestire altre app) alle app personalizzate. Sia fare che togliere il root cancella tutti i dati del telefono. I server possono disabilitarlo con `allowRoot`.

## Invio dati

App e computer possono scambiarsi messaggi fino a **8 KB** tramite numero di telefono su qualsiasi percorso di rete raggiungibile. La velocità dipende dal tratto più lento (4 / 16 / 64 / 256 KB/s via radio da Basso a Massimo, oppure la banda del cavo). Le chiamate vocali hanno sempre la priorità sui dati. Le app in background si svegliano per i dati in arrivo al massimo una volta al minuto.

## Scrivere la tua prima app

Un'app è un singolo file `.lua` oppure una cartella con `main.lua` e i file caricati con `require` (fino a **64 KB** in totale). Ecco un'app contatore minimale:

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

Salvala come `counter.lua` su un computer con una Scheda BeCom ed esegui `becom install counter.lua <numero>`. Installarla di nuovo la aggiorna.

**Concetti chiave:**
- **Manifesto (`becom.app { ... }`):** deve usare solo valori letterali (niente variabili o calcoli), perché il server lo legge senza eseguire codice. `id` (1–32 caratteri tra `a-z`, `0-9`, `_`) identifica l'app tra gli aggiornamenti; `icon` è una griglia 8×8 di codici colore Minecraft (`1`–`f`, `.` per trasparente).
- **Messaggi e handler:** ogni evento esegue una funzione con lo stesso nome in `app.on` (es. `counter.add`, oppure eventi di sistema come `on.app.start` e `on.app.open`).
- **Stato e vista:** gli handler ricevono `state` in sola lettura e chiamano `state.write()` per modificarlo e ridisegnare lo schermo. `app.view(state)` deve solo leggere lo stato e restituire widget UI.
- **Permessi (`uses`):** dichiara capacità extra nel manifesto, come `uses = { "net", "notify", "storage" }`.
- **Effetti asincroni:** funzioni come `net.send`, `phone.notify` e `timer.after` non bloccano mai l'esecuzione: i risultati arrivano dopo come messaggi.
- **Salvataggio e debug:** lo `state` temporaneo può azzerarsi dopo aggiornamenti, crash o poca memoria; salva i dati importanti in `storage`. Usa `print` per scrivere nel log dell'app (visibile in **Settings › Apps**).

Guarda `apps/notes.lua` sul disco degli strumenti per un esempio più completo, ed esegui `becom man` per tutta la documentazione API (in inglese).
