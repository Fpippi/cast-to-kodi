<p align="center">
  <img src="docs/icon.svg" width="112" alt="Icona di Couch Cast: un telefono davanti a una TV con il tasto play">
</p>

<h1 align="center">Couch Cast</h1>

<p align="center">🇮🇹 Italiano · <a href="README.md">🇬🇧 English</a></p>

<p align="center">
  Dal telefono alla Fire TV, gratis e senza pubblicità.<br>
  Apri il sito sul telefono, il video parte su <b>Kodi</b>.
</p>

<p align="center">
  <a href="https://github.com/Fpippi/cast-to-kodi/releases/latest"><img src="https://img.shields.io/github/v/release/Fpippi/cast-to-kodi?label=ultima%20build&color=0D5563" alt="Ultima build"></a>
  <a href="https://github.com/Fpippi/cast-to-kodi/actions/workflows/apk.yml"><img src="https://github.com/Fpippi/cast-to-kodi/actions/workflows/apk.yml/badge.svg?branch=main" alt="APK"></a>
  <a href="https://github.com/Fpippi/cast-to-kodi/actions/workflows/test.yml"><img src="https://github.com/Fpippi/cast-to-kodi/actions/workflows/test.yml/badge.svg" alt="Test"></a>
  <img src="https://img.shields.io/badge/Android-13%2B-3DDC84?logo=android&logoColor=white" alt="Android 13+">
  <img src="https://img.shields.io/badge/Kotlin-senza%20dipendenze-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin">
</p>

<p align="center">
  <a href="https://github.com/Fpippi/cast-to-kodi/releases/latest/download/CastToKodi.apk"><b>📥 Scarica l'APK</b></a> · <a href="docs/TUTORIAL.md"><b>📖 Come si usa</b></a> · <a href="https://fpippi.github.io/cast-to-kodi/"><b>🌐 Sito</b></a>
</p>

---

App Android personale (Android 13 o più recente) per guardare i video dei siti di streaming sulla Fire TV. Sul telefono si chiama **Couch Cast**; repo, release e APK (`CastToKodi.apk`) mantengono il vecchio nome, così aggiornamenti e Obtainium continuano a funzionare.

> [!NOTE]
> L'app parla italiano e inglese: segue la lingua del telefono (italiano se il telefono è in italiano, altrimenti inglese) e si cambia in **⋮ → Impostazioni → Lingua dell'app**.

## ✨ Come funziona

```
📱 Telefono (browser + telecomando)  ──link del video──▶  📺 Kodi sulla Fire TV  ──▶  🌐 sito di streaming
```

- 🔎 Il telefono fa da browser: apri il sito nell'app e avvii il player.
- 🎯 L'app intercetta il flusso video (`.m3u8` / `.mp4`) e lo manda a **Kodi**, che lo riproduce direttamente.
- 🔋 Il video non passa dal telefono: qualità piena e telefono che si può bloccare. Solo all'avvio il telefono passa a Kodi la playlist e la chiave, che la Fire TV da sola scarica troppo lentamente.
- 🚫 Popup, `window.open` e salti verso altri domini vengono bloccati: sono quasi tutta la pubblicità di quei siti. Lo scudo 🛡 nella barra in alto conta i blocchi e, toccandolo, apre quello che serviva.
- 📋 Coda degli episodi nella playlist di Kodi, e su alcuni siti di anime, se vuoi, gli episodi successivi si accodano da soli.
- ⏯️ **Continua a guardare**: l'app ricorda a che episodio di ogni serie sei arrivato e a che minuto, anche quando il sito cambia dominio. Sui siti di anime che conosce ti avvisa con una notifica quando esce l'episodio dopo.
- 🎮 Telecomando di Kodi nell'app: la barra di Kodi in fondo c'è sempre e lo apre a schermo intero, con la coda accanto.

<p align="center"><img src="docs/img/manda-a-kodi.gif" width="640" alt="Animazione: ricerca su Google, apertura dell'episodio, avvio del player, Manda a Kodi e video sulla TV"></p>

<p align="center"><sub>Un disegno dell'interfaccia, non una registrazione. Le altre animazioni sono nella <a href="docs/TUTORIAL.md">guida</a>.</sub></p>

## 📺 Dispositivi compatibili

L'app parla con **Kodi**, non con la TV: funziona su qualunque dispositivo dove gira Kodi con il controllo remoto via HTTP. Il pulsante **⏻** invece usa ADB in rete (porta 5555) e l'HDMI-CEC, quindi va solo su Fire OS e Android TV.

| Dispositivo | Kodi | Manda a Kodi | ⏻ Accendi |
|---|---|---|---|
| Fire TV Stick / Cube con **Fire OS**, TV con Fire TV integrata | APK con Downloader | ✅ | ✅ Debug ADB in rete già previsto |
| Fire TV con **Vega OS** (Stick 4K Select, Stick HD 2026) | ❌ non si installa | ❌ | ❌ |
| **Android TV** (Sony Bravia, Philips, TCL, Hisense Android, Sharp…) | Play Store | ✅ | ⚠️ dipende dal modello: serve il debug ADB sulla porta 5555 |
| **Nvidia Shield TV** | Play Store | ✅ | ✅ *Opzioni sviluppatore → Debug di rete* |
| Box Android generici (Xiaomi Mi Box, Homatics, Onn…) | Play Store o APK | ✅ | ⚠️ come Android TV |
| **Google TV** (Chromecast con Google TV, Google TV Streamer, TV Google TV) | Play Store | ✅ | ⚠️ di solito no: il *Debug wireless* usa l'abbinamento con codice e una porta che cambia, non la 5555 |
| PC Windows / Mac / Linux collegato alla TV | kodi.tv | ✅ | ❌ |
| Raspberry Pi, LibreELEC, CoreELEC, OSMC | kodi.tv / immagine dedicata | ✅ | ❌ |
| Xbox One / Series | Microsoft Store | ✅ | ❌ |
| **LG webOS** | ⚠️ solo port della comunità (Homebrew, modalità sviluppatore), webOS 4+ | ⚠️ in teoria sì, non provato | ❌ |
| **Apple TV** (HD e 4K) | ⚠️ solo sideload con Xcode da un Mac, da rifirmare | ⚠️ in teoria sì, non provato | ❌ |
| **Samsung Tizen**, **Roku**, Chromecast senza Google TV | ❌ Kodi non esiste | ❌ | ❌ |

- ✅ = funziona, ⚠️ = funziona con limiti o non verificato, ❌ = no. Provato davvero solo sulla Fire TV con Fire OS. L'hai provata su un altro dispositivo? [Raccontami com'è andata](https://github.com/Fpippi/cast-to-kodi/issues/new?template=dispositivo.yml); hai trovato un problema? [Segnalalo](https://github.com/Fpippi/cast-to-kodi/issues/new?template=problema.yml).
- Su TV Samsung, LG, Roku si può comunque attaccare all'HDMI un dispositivo della lista (es. una Fire TV Stick con Fire OS o un Chromecast con Google TV).
- **⏻ su Android TV / Google TV**: l'app si collega in ADB "classico" alla porta 5555. Se il dispositivo ha solo il *Debug wireless* di Android 11+, la 5555 si può aprire una volta da un PC (`adb tcpip 5555`), ma si richiude a ogni riavvio. In sonno profondo molti dispositivi spengono la rete: lì il pulsante non ha nessuno da svegliare.

## 🛠️ Preparazione (una volta sola)

### 📺 Fire TV

0. Serve una Fire TV con **Fire OS** (es. Fire TV Stick 4K Max e precedenti): controlla in *Impostazioni → La mia Fire TV → Info*. I modelli con **Vega OS** (Fire TV Stick 4K Select, Fire TV Stick HD 2026) non permettono di installare Kodi.
1. Kodi non è nell'Appstore Amazon: installa l'app **Downloader** dall'Appstore, abilitala alle "app da origini sconosciute" (in *La mia Fire TV → Opzioni sviluppatore*; se non le vedi, tocca 7 volte il nome del dispositivo in *Info*) e scarica da kodi.tv l'APK Android ARM a 32 bit.
2. In Kodi: *Impostazioni → Servizi → Controllo*, attiva **Consenti il controllo remoto via HTTP**. Annota porta (di solito 8080), utente e password.
3. In Kodi: *Impostazioni → Servizi → Generale*, attiva **Annuncia servizi ad altri sistemi**: così l'app trova Kodi da sola. Se non funziona, annota l'IP della Fire TV (*Impostazioni → La mia Fire TV → Info → Rete*) e scrivilo a mano.
4. Per accendere la TV dal telefono (pulsante di accensione nella barra di Kodi in fondo): attiva *La mia Fire TV → Opzioni sviluppatore → **Debug ADB***, *Impostazioni → Display e audio → **Controllo dispositivi HDMI CEC*** e l'HDMI-CEC sulla TV (Anynet+, SimpLink, Bravia Sync… a seconda della marca). Se con Alexa la TV si accende già sull'ingresso giusto, il CEC è a posto.

### 📱 App sul telefono, senza PC

1. A ogni push su `main` GitHub Actions compila l'APK e lo pubblica come release "Versione X.Y.Z" (tag `vX.Y.Z`), con l'elenco delle novità preso da [CHANGELOG.md](CHANGELOG.md). Dal telefono apri [releases/latest](https://github.com/Fpippi/cast-to-kodi/releases/latest) e scarica `CastToKodi.apk`.
2. Le build sono firmate con una chiave fissa (secrets `KEYSTORE_BASE64` e `KEYSTORE_PASSWORD` del repo; l'originale non è nel repo), quindi ogni APK si installa sopra il precedente. Se la chiave si perde, ne serve una nuova e va disinstallata l'app una volta.
3. 🔔 All'avvio l'app avvisa se c'è una versione nuova, con le novità: **Aggiorna** la scarica e la installa sopra quella vecchia (la prima volta Android chiede di consentire a Couch Cast di installare app). Funziona anche **Obtainium** con l'indirizzo del repo.
4. 🧪 **Versione di prova** (per provare quello che c'è su `develop` prima del rilascio): *Actions → Versione di prova → Run workflow* (branch `develop`), aspetta qualche minuto e dal telefono scarica [CastToKodi.apk della versione di prova](https://github.com/Fpippi/cast-to-kodi/releases/download/prova/CastToKodi.apk). È una pre-release che sostituisce la precedente, firmata con la stessa chiave, quindi si installa sopra l'app; gli altri non ricevono l'avviso e `releases/latest` resta sulla release vera, che poi si installa sopra la prova.

<details>
<summary>💻 Con il PC e Android Studio (in alternativa)</summary>

**PC**
1. Installa Android Studio (developer.android.com/studio). Al primo avvio scarica da solo SDK e JDK.
2. *File → Open* sulla cartella del progetto e aspetta la sincronizzazione Gradle.

**Telefono**
1. *Impostazioni → Info sul telefono*: tocca 7 volte "Numero build" per sbloccare le Opzioni sviluppatore.
2. *Impostazioni → Sistema → Opzioni sviluppatore*: attiva **Debug USB**.
3. Collega il telefono via USB, sceglilo in Android Studio e premi ▶️ Run.

</details>

## ▶️ Uso

> [!TIP]
> Prima volta? C'è una guida passo passo, con esempi e soluzioni ai problemi comuni: **[📖 Come si usa Couch Cast](docs/TUTORIAL.md)**.

1. 📡 Al primo avvio l'app chiede **su cosa gira Kodi**: Fire TV, Android TV o Google TV, oppure un altro dispositivo (PC, Raspberry Pi, Xbox…; lì il pulsante di accensione, il log di Kodi e il timer che spegne la TV non ci sono). Si cambia dopo con **⋮ → Impostazioni → Dispositivo**. Poi si apre **Dov'è Kodi?**: in *Automatico* l'app cerca Kodi in rete e lo selezioni; in *Manuale* scrivi `IP:porta` (es. `192.168.1.50:8080`). Sotto, utente e password se impostati in Kodi (se mancano, l'app li chiede al primo invio). Si cambia dopo con **⋮ → Impostazioni → Kodi**. Più Kodi in casa? **⋮ → Impostazioni → Aggiungi un altro Kodi**, dagli un nome ("Camera") e poi **tieni premuta la barra di Kodi** in fondo per scegliere a quale mandare i video, ognuno con le sue credenziali. Se la Fire TV cambia IP, all'invio l'app la ritrova da sola. Le credenziali restano sul telefono, con la password cifrata, legate a quel Kodi e alla rete di casa: su un'altra rete si richiedono.
2. 🔌 Con la TV spenta premi il **pulsante di accensione** nella barra di Kodi in fondo (o *Accendi* nella pagina iniziale): l'app trova da sola la Fire TV in rete (anche senza Kodi aperto), la sveglia, la TV si accende e dopo qualche secondo passa sul suo ingresso, poi si apre Kodi; quando risponde l'app scrive "Kodi è pronto". La prima volta la TV chiede di consentire il debug da questo telefono: spunta *Consenti sempre* e premi OK. Se la Fire TV è in sonno profondo non risponde in rete: lì servono Alexa o il telecomando.
3. 🏠 All'avvio si apre la **pagina iniziale**: lo stato di Kodi con il pulsante per accenderlo o aprire il telecomando, **Continua a guardare** con una scheda per ogni serie, ferma all'episodio e al minuto giusti (la ✕ la toglie, con conferma), l'**ultima pagina** aperta (anche lei con la ✕) e i preferiti come icone (pressione lunga per rinominarli o toglierli). Come funziona la fila delle serie: [guida](docs/TUTORIAL.md#continua-a-guardare). Ci si torna con indietro dalla prima pagina di un sito o con **⋮ → Pagina iniziale**. Nella barra in alto scrivi un indirizzo o una ricerca (es. `jojo episodio 1`, va su Google). Con **★** salvi la pagina nei preferiti (con un nome a scelta) e li riapri; con **⋮** accanto a un preferito lo rinomini o lo togli.
4. 🎬 Vai all'episodio e **avvia il player** (il flusso si rileva solo quando parte). Se la pagina l'hai trovata in Chrome o in un'altra app, **Condividi → Couch Cast** la apre qui; se il link è già un video (`.m3u8`, `.mp4`) l'app propone di mandarlo subito a Kodi. Poi in basso a destra, sopra il sito, compaiono **Manda a Kodi** e il pulsante tondo **+ Coda**.
5. 📤 Premi **Manda a Kodi**. La pubblicità è già scartata; se restano più video si apre un pannello dal basso con un'immagine grande presa da ognuno e la durata sopra, così un episodio si distingue da un trailer (sui video protetti l'immagine può mancare). Il primo, "Video completo", è quasi sempre quello giusto ed è già scelto, con *Manda* e *In coda* sotto; i video sotto il minuto sono sbiaditi e le singole qualità dello stesso video non compaiono a parte. Se il video ha sottotitoli (nella playlist o in un file `.vtt`/`.srt` caricato dalla pagina) sull'immagine c'è **CC** con le lingue: il telefono li passa a Kodi all'avvio insieme al video, e l'avviso dice "con sottotitoli in italiano".
6. 📋 **Coda**: tutto passa dalla playlist video di Kodi e non viene mai cancellata. *Manda a Kodi* inserisce il video subito dopo quello in corso e parte; **+ Coda** lo mette in fondo. Se l'episodio non potrebbe partire (video in corso non avviato dall'app, link che scade prima del suo turno) l'app non lo accoda e spiega perché. La vedi nella scheda **Coda** del telecomando (o tenendo premuto **+ Coda**): il video in corso (▶) e quando finisce, quelli già visti, l'ora in cui parte ognuno e, in rosso, i link che scadono prima del loro turno; con ⋮ accanto a un video lo fai partire o lo togli, **Svuota la coda** toglie tutto tranne quello in corso. Se Kodi sta riproducendo un video partito fuori dalla coda, compare in cima con il motivo per cui la coda non lo segue.
7. 🎮 **Telecomando**: in fondo c'è sempre la barra di Kodi (cosa riproduce con il tempo, play/pausa e una linea che avanza; un pallino acceso se Kodi risponde; "niente in riproduzione" o, se Kodi è spento, il pulsante per accenderlo); toccala, o tocca il pulsante del telecomando a destra, e il telecomando si apre a schermo intero, con le schede **Telecomando** e **Coda**. Si chiude con ⌄, con indietro o trascinando giù. In alto il video con la barra per andare al punto preciso e l'ora in cui finisce, poi precedente, −10 s, play/pausa grande, +10 s e successivo (a coda finita, sui siti di anime che l'app conosce, l'episodio dopo), **Salta sigla** (in *Automatico*, con un anime che AniSkip conosce, si accende solo dentro riassunto, sigla e titoli di coda, segnati in colore sulla barra del tempo, e porta alla loro fine; fuori è spento e la pressione lunga dice dove funziona e salta a mano. In *Manuale* va avanti di quanto scegli al primo tocco, ricordato per ogni serie; pressione lunga per cambiarlo), la croce tonda con OK, Indietro, Home e volume; sotto, in una fila che scorre: **Timer** di spegnimento (fine dell'episodio, fine della coda, tra 30 minuti, 1 ora o quanto vuoi; poi pausa, stop o TV spenta; lo tiene la Fire TV, così il telefono si può spegnere), accensione, ±30 s, vai al minuto, audio, sottotitoli, velocità, muto, menu, testo dalla tastiera e stop. Si apre anche da **⋮ → Telecomando**. Senza aprire l'app: mentre Kodi riproduce, nella tendina e sulla schermata di blocco c'è il player di Android con Salta sigla, −10 s, pausa, +10 s e Prossimo (con lo schermo spento non parla con Kodi, quindi non consuma), e il riquadro **Couch Cast** delle impostazioni rapide mette in pausa con un tocco (**⋮ → Impostazioni → Aggiungi il riquadro**). Sulla schermata Home c'è anche il **widget Couch Cast** (tieni premuto uno spazio vuoto → *Widget*): ha i tasti del telecomando (⏮ −10 ⏯ +10 ⏭ ⏹ e Salta sigla): con un video in corso comandano Kodi, con Kodi fermo il tasto grande riprende su Kodi la serie a cui sei arrivato e ⏭ manda l'episodio dopo. Tenendo premuta l'icona dell'app ci sono le scorciatoie **Accendi la TV**, **Telecomando**, **Riprendi** l'ultima serie e **Coda di Kodi**.
8. 🩺 Se qualcosa non va, **⋮ → Impostazioni → Controllo dell'impianto** controlla con un tocco Wi-Fi, rete, Kodi, utente e password, versione di Kodi, il passaggio dei file dal telefono a Kodi e il debug ADB, e accanto a ogni ✗ dice cosa fare. 🪵 Se Kodi dice *Playback failed*: **⋮ → Impostazioni → Log di Kodi**. L'app legge le ultime righe del log dalla Fire TV via ADB (come il pulsante di accensione, niente add-on) e con **Condividi** le mandi dove serve. Se invece è l'app a dare errore o a chiudersi da sola: **⋮ → Impostazioni → Segnala un problema** condivide il diario degli errori dell'app insieme al log di Kodi, senza password, cookie né i token dei link dei video; dopo una chiusura improvvisa l'app lo propone da sola al primo avvio. Se un sito cambia le sue pagine e una funzione che le legge (Riprendi su Kodi, episodi successivi, Continua a guardare) smette di andare, l'app lo dice con l'avviso **il sito è cambiato** e mette nel diario cosa ha trovato nella pagina, così si sistema subito.
9. 💾 **Backup**: **⋮ → Impostazioni → Salva un backup** mette preferiti, serie di Continua a guardare (con le immagini) e impostazioni in un file `.zip`, dove vuoi (Drive, Download…), e se vuoi lo riscrive da solo ogni settimana. Su un altro telefono o dopo aver reinstallato l'app: **Ripristina da un backup**, scegli il file e poi *Unisci* (aggiunge quello che manca) o *Sostituisci tutto*. Password di Kodi e chiave della Fire TV non vanno nel file: dopo il ripristino si richiedono una volta.

> [!IMPORTANT]
> Telefono e Fire TV devono essere sulla stessa rete Wi-Fi.

## 🧩 Addon per siti

Funzioni in più che valgono solo per alcuni siti o player. Il resto dell'app funziona su qualunque sito che serve `.m3u8` o `.mp4`.

### ⏭️ Siti di anime con player VixCloud

- Se lo accendi, dopo l'invio l'app accoda da sola gli episodi successivi (fino a 3, si sceglie in **⋮ → Impostazioni** o per ogni serie nel suo pannello; 0 = spento, ed è così di default). Solo sulle pagine degli episodi del sito di anime che l'app conosce.
- Legge l'elenco degli episodi dalla pagina e il link di ognuno dal player VixCloud: se il sito cambia struttura l'app avvisa e resta **+ Coda** a mano.
- In **Continua a guardare** la serie si riconosce dall'indirizzo (`/anime/1234-jojo`, uguale su ogni dominio) e **Riprendi su Kodi** manda l'episodio senza aprire la pagina, dal minuto in cui eri.
- **Episodio nuovo**: una volta al giorno, col Wi-Fi, l'app legge l'elenco degli episodi dalla pagina della serie e, quando esce quello dopo, manda una notifica con **Manda a Kodi** e **Apri** (**⋮ → Impostazioni → Avvisami degli episodi nuovi**, o per ogni serie nel suo pannello).

### ⏭️ Siti di anime con pagine `/<serie>-ep-<numero>/`

- **Episodio nuovo**: una volta al giorno, col Wi-Fi, l'app guarda se la pagina `-ep-<numero+1>` c'è e, quando compare, manda la notifica con **Manda a Kodi** e **Apri**.
- In **Continua a guardare** la serie e il numero dell'episodio si riconoscono dall'indirizzo (`/<serie>-ep-<numero>/`, oppure `/ep/<serie>-ep-<numero>` con il player in una pagina a parte `/watch?file=…`, che l'app lega alla pagina dell'episodio da cui ci sei arrivato).
- ⏭ a coda finita, **Riprendi su Kodi** e il widget mandano l'episodio senza aprire la pagina: l'app apre l'episodio dopo (`-ep-<numero+1>`) in un WebView invisibile e prende il link del video dal player, anche quando il player sta in un riquadro di un altro sito. Se l'episodio dopo non è ancora uscito lo dice.
- Se lo accendi (stessa scelta di sopra: **⋮ → Impostazioni**, o per ogni serie nel suo pannello; spento di default), dopo **Manda a Kodi** l'app accoda da sola allo stesso modo gli episodi successivi (`-ep-<numero+1>`, `-ep-<numero+2>`…), fino a 3. Si ferma in silenzio al primo che non è ancora uscito.

### 🎞️ Player VixCloud (su qualunque sito lo usi)

- Riconosce la playlist anche senza `.m3u8` (`/playlist/<id>`) e scarta i suoi pezzi (audio, video, singole qualità), così resta solo la playlist principale.
- Il link ha un token che scade (`expires=`): **+ Coda** e l'accodamento automatico non mettono in coda un episodio che partirebbe dopo la scadenza.

### 🔍 Google

- Dai risultati di Google si può aprire qualunque sito: il blocco dei salti verso altri domini lì è spento.

### ⏩ AniSkip (anime)

- **Salta sigla** usa i tempi di [AniSkip](https://aniskip.com), un archivio gratuito dove gli utenti segnano inizio e fine di sigla, riassunto e titoli di coda di ogni episodio. In modalità *Automatico* il tasto si accende solo da 5 secondi prima di un tratto fino alla sua fine e porta alla fine di quel tratto: **Salta riassunto**, **Salta sigla** o **Salta titoli di coda**, che porta alla fine dell'episodio (e Kodi passa al video dopo in coda). Così un tocco prima della sigla non fa perdere i minuti che ci sono prima. Fuori dai tratti il tasto è spento: la pressione lunga mostra dove funziona in quell'episodio e permette di saltare a mano. In modalità *Manuale* il tasto va avanti dei secondi scelti, come prima. La modalità si sceglie in **⋮ → Impostazioni → Salta sigla** e, per ogni serie, nel suo pannello.
- La serie si riconosce dall'id MyAnimeList della pagina (ogni stagione e parte ha il suo) o, se manca, cercandola per nome su AniList; se non è certa, la scegli tu nel pannello della serie (**Tempi da AniSkip**), dove puoi anche scegliere *Nessuna*. Se il sito divide una stagione in *part 1* e *part 2* che su MyAnimeList è una sola, nel pannello c'è **Episodi su MyAnimeList** ("l'episodio 1 del sito è il 13"): l'app lo propone da sola quando il titolo dice *part 2*.
- I tempi valgono solo se la durata del video su Kodi è quella dell'episodio su cui sono stati segnati (±10 secondi); se no, o se l'episodio non c'è, resta il salto fisso.
- **Copertina** della serie in Continua a guardare: se il sito non la dà (o non si scarica), l'app la prende da MyAnimeList con lo stesso id, tramite [Jikan](https://jikan.moe) o, se non risponde, AniList. Quella del sito resta la prima scelta, perché è larga come la scheda.
- Ad AniSkip, AniList e Jikan l'app manda solo l'id della serie (o il suo nome) e il numero dell'episodio. Con *Manuale* non chiede niente da sola.

## 🧪 Test

Le regole dell'app che non dipendono da Android (barra degli indirizzi, blocco dei salti, riconoscimento di video e pubblicità) stanno in `Rules.kt`, quelle dei singoli siti (gli addon qui sopra) in `sites/`, e sono provate in `app/src/test`. Invio, coda e passaggio dal telefono (`Kodi.kt`, `Streams.kt`) si provano contro un **Kodi finto** (`FakeKodi`, risponde al JSON-RPC e tiene la sua playlist) e un **sito di streaming finto** (`FakeSite`: playlist con due qualità, chiave AES, link che vale una volta sola), senza Fire TV; il telecomando in `RemoteTest`, il passaggio dal telefono in `RelayTest` e il pulsante di accensione contro un adbd finto (`AdbTest`). Gli script che l'app esegue dentro le pagine dei siti (nome della serie, numero dell'episodio, episodio dopo, link del player) girano in un Chromium vero, lo stesso motore del WebView, su pagine finte con la struttura dei siti (`app/src/test/js`, `node --test app/src/test/js/*.test.js`). Una volta a settimana il workflow **Servizi esterni** legge le risposte vere di AniSkip, AniList, Jikan e GitHub con il codice dell'app (`ServiziVeriTest`) e fallisce se una cambia formato. Su ogni PR verso `develop` il workflow **Test** esegue `./gradlew testDebugUnitTest` e gli script delle pagine; verso `main` anche `assembleDebug`, e lì andranno i controlli più pesanti; con Android Studio si lanciano con il ▶️ accanto alla classe di test.

## 🌿 Branch

- **`develop`** è dove si lavora: ogni modifica parte da qui e ci torna con una PR.
- **`main`** è solo per i rilasci: una PR da `develop` a `main` pubblica una nuova versione (il workflow APK parte solo con i push su `main`).
- Prima di quella PR si aggiunge in cima a [CHANGELOG.md](CHANGELOG.md) la sezione `## X.Y.Z` con le novità: il primo numero per i cambi grossi, il secondo per le funzioni nuove, il terzo per le correzioni. Se manca, il controllo **test** della PR lo dice.
- Il README c'è in due lingue: questo e [README.md](README.md) in inglese, quello che GitHub mostra di default. Una modifica a uno va riportata anche nell'altro.

<details>
<summary>⚙️ Impostazioni su GitHub (una volta sola)</summary>

1. *Settings → General → Default branch*: scegli `develop`, così le PR nuove puntano lì da sole.
2. *Settings → Rules → Rulesets → New branch ruleset*, con target `develop` e `main`: attiva **Restrict deletions**, **Require a pull request before merging** e **Require status checks to pass** con il controllo **test**. Così una PR con i test rossi non si può unire e nessuno pusha direttamente sui due branch.

</details>

---

<sub>Couch Cast non è affiliato né approvato da Kodi o dalla XBMC Foundation. Kodi® è un marchio registrato della XBMC Foundation. Fire TV è un marchio di Amazon.</sub>
