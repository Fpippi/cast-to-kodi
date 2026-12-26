# Novità

Ogni rilascio ha qui una sezione `## X.Y.Z`: la prima in alto dà il nome alla versione (in app e su GitHub) e il suo
elenco diventa la descrizione della release. Prima della PR `develop` → `main` si aggiunge la sezione nuova in cima:

- **X** (1.0.0 → 2.0.0) per i cambi grossi, che cambiano il modo di usare l'app;
- **Y** (1.0.0 → 1.1.0) per le funzioni nuove;
- **Z** (1.0.0 → 1.0.1) per le correzioni.

## 2.7.7
- **Film con un link che dura pochi minuti** (alcuni player): dopo **Manda a Kodi** il telefono rinnova il link per tutto il film, così Kodi non si ferma dopo 3 minuti. Il telefono deve restare acceso e sul Wi-Fi (lo schermo può spegnersi); una notifica dice quante volte il link è stato rinnovato e si chiude da sola quando Kodi smette di chiedere il video.
- Se il player ha preso il video da più di 2 minuti, **Manda a Kodi** avvisa che il link potrebbe essere scaduto e propone di ricaricare la pagina: su alcuni siti il link vale pochi minuti e Kodi non partirebbe.

- **Video con l'audio a parte che Kodi non apriva**: Kodi passa al lettore solo gli header che conosce e scartava in
  silenzio Sec-Fetch-*, che alcuni server vogliono anche sui singoli pezzi del video (senza, rispondono con una pagina
  di errore al posto del pezzo). Ora l'app li manda con il prefisso che Kodi lascia passare.
- **Diario**: dopo *Manda a Kodi* il telefono riprova a 1, 3, 5 e 8 minuti il pezzo che Kodi starebbe scaricando e
  scrive nel diario cosa risponde il server, per capire perché alcuni film saltano in avanti e si chiudono dopo pochi minuti.
- **Diario**: per qualche minuto dopo l'avvio del player sul telefono l'app annota quali richieste fa la pagina (solo
  indirizzi senza token né valori), per capire come il player tiene valido il link del video.

## 2.7.6

- **Video con l'audio a parte, ancora più indizi**: nel diario, accanto al primo pezzo, l'app scrive cosa risponde il
  sito se lo stesso pezzo si chiede senza cookie, senza alcune intestazioni o come lo chiede Kodi. Serve a capire cosa
  manca a Kodi per ricevere i pezzi giusti.

## 2.7.5

- **Riprendi su Kodi ed episodio dopo, sui siti di anime con player VixCloud**: funzionano anche se il sito cambia il
  nome del player nella pagina o lo toglie, leggendo l'elenco degli episodi in un altro modo. Se la pagina cambia
  ancora, il diario degli errori dice dove si trova adesso l'elenco, così la correzione è più rapida.

## 2.7.4

- **Video con l'audio a parte, più indizi**: quando manda a Kodi uno di questi video, l'app scrive nel diario degli
  errori com'è fatto il primo pezzo del video e dell'audio (tipo, dimensione, primi byte), senza indirizzi completi.
  Serve a capire perché Kodi non riconosce i pezzi audio di alcuni siti.
- Video e audio passati dal telefono non possono più finire sullo stesso file.

## 2.7.3

- **Video con l'audio in una traccia a parte**: prima Kodi riceveva la playlist con tutte le qualità e tutte le
  lingue, e sulla Fire TV si fermava con *Playback failed* prima di partire. Ora il telefono gli passa solo la
  qualità migliore con la traccia audio predefinita, come già faceva per gli altri video. I sottotitoli di questi
  video per ora non passano dal telefono.

## 2.7.2

- **Video che il sito dà solo al browser, secondo tentativo**: l'app e Kodi chiedono la playlist con le stesse
  intestazioni che aggiunge il browser (provenienza della richiesta e lingua). Alcuni player le controllano e senza
  rifiutavano il video.

## 2.7.1

- **Video rifiutati, più indizi**: quando un sito rifiuta all'app la playlist che dà al browser, il diario degli errori
  annota quali intestazioni ha mandato l'app e cosa ha risposto il sito (senza cookie, token, indirizzi né il modello del
  telefono). *⋮ → Impostazioni → Aiuto → Segnala un problema* lo condivide e aiuta a capire se si può sistemare.

## 2.7.0

- **Fire TV o altro dispositivo**: al primo avvio l'app chiede su cosa gira Kodi (Fire TV, Android TV o Google TV,
  oppure PC, Raspberry Pi, Xbox…) e adatta le spiegazioni. Su un altro dispositivo spariscono le funzioni che passano
  dal debug ADB (accensione della TV, log di Kodi, timer che spegne la TV). Si cambia in *⋮ → Impostazioni →
  Dispositivo*; chi aveva già l'app resta su Fire TV.
- **Più Kodi in casa**: in *⋮ → Impostazioni → Aggiungi un altro Kodi* ne salvi più di uno, ognuno con il suo nome
  ("Salotto", "Camera") e le sue credenziali. Tenendo premuta la barra di Kodi in fondo (o il riquadro di Kodi nella
  pagina iniziale) scegli a quale mandare i video; *Cerca in rete* aggiunge con un tocco quelli che si annunciano.
- **Episodio nuovo**: una volta al giorno, col Wi-Fi, l'app guarda se è uscito l'episodio dopo delle serie che segui sui
  siti di anime che conosce e manda una notifica con *Manda a Kodi* e *Apri*. Si sceglie in *⋮ → Impostazioni →
  Avvisami degli episodi nuovi* e per ogni serie nel suo pannello.
- **Episodi successivi automatici anche sui siti con pagine `-ep-<numero>`**: se li accendi, dopo l'invio l'app accoda
  da sola gli episodi dopo, fermandosi al primo non ancora uscito.
- **Controllo dell'impianto**: *⋮ → Impostazioni → Aiuto → Controllo dell'impianto* verifica con un tocco Wi-Fi, rete,
  Kodi, utente e password, versione di Kodi, il passaggio dei file dal telefono e il debug ADB, e accanto a ogni ✗ dice
  cosa fare.
- **Segnala un problema**: l'app tiene un diario degli errori e delle chiusure improvvise; *⋮ → Impostazioni → Aiuto →
  Segnala un problema* lo condivide insieme al log di Kodi, senza password, cookie né token dei link. Dopo una chiusura
  improvvisa lo propone da sola al primo avvio.
- **Il sito è cambiato**: se un sito cambia le sue pagine e Riprendi su Kodi, gli episodi successivi o Continua a
  guardare smettono di funzionare, l'app lo dice e mette nel diario cosa ha trovato nella pagina.
- **Copertina da MyAnimeList**: se il sito non dà la copertina della serie, in Continua a guardare compare quella di
  MyAnimeList.
- **Video che il sito dà solo al browser**: se un sito rifiuta la playlist quando la chiede l'app, il player sul
  telefono riprova da solo e riparte; all'invio l'app dice che il telefono non è riuscito a leggere il video, con il
  motivo, invece di mandare a Kodi in silenzio un link che non si apre.

## 2.6.3

- **Preferiti e ultima pagina sul dominio giusto**: quando un sito cambia dominio, i preferiti e l'ultima pagina si
  riaprono sull'ultimo dominio visto di quel sito invece che su quello salvato, così non si finisce su pagine vecchie.

## 2.6.2

- **Sfondo della serie più comodo**: nel pannello della serie, sotto *Copertina* e *Immagine dell'episodio*, ci sono
  sempre due cursori *Da %* e *A %* (a passi di 5) al posto della riga *Cambia intervallo…*. L'immagine si aggiorna
  mentre li muovi e la scelta si salva anche chiudendo il pannello con indietro.

## 2.6.1

- **Episodio dopo anche su altri siti di anime**: sui siti con pagine `/<serie>-ep-<numero>/` ⏭ a coda finita, il
  widget e **Riprendi su Kodi** mandano l'episodio dopo senza aprire la pagina: l'app la apre di nascosto e prende il
  link del video dal player, anche quando il player sta in un riquadro di un altro sito. Se l'episodio dopo non è
  ancora uscito lo dice.
- In **Continua a guardare** la serie e il numero dell'episodio si riconoscono dall'indirizzo anche su questi siti.

## 2.6.0

- **Widget con i tasti del telecomando**: sempre la fila ⏮ −10 ⏯ +10 ⏭ ⏹ e Salta sigla. Con un video in corso
  comandano Kodi (⏮ e ⏭ cambiano video nella coda, a coda finita ⏭ manda l'episodio dopo, ⏹ ferma Kodi); con Kodi
  fermo il tasto grande riprende su Kodi la serie a cui sei arrivato e ⏭ manda l'episodio dopo. Si stringe fino a una
  riga sola.
- **Salta sigla automatico o manuale**: in *Automatico* (AniSkip) il tasto si accende solo da 5 secondi prima di
  riassunto, sigla o titoli di coda e porta alla loro fine, così un tocco prima della sigla non fa perdere niente; i
  tratti sono segnati sotto la barra del tempo e la pressione lunga mostra dove funziona. In *Manuale* fa il salto fisso.
  Si sceglie in *⋮ → Impostazioni* e per ogni serie.
- **Parte 1 e parte 2**: se il sito divide una stagione che su MyAnimeList è una sola, nel pannello della serie c'è
  *Episodi su MyAnimeList* ("l'episodio 1 del sito è il 13"); quando il titolo dice *part 2* l'app lo propone da sola.
- Sito: widget, scorciatoie e Salta sigla nell'elenco delle funzioni.

## 2.5.0

- **Salta sigla al punto giusto**: con un anime che [AniSkip](https://aniskip.com) conosce, il tasto porta alla fine
  della sigla (o del riassunto) da qualunque punto prima, e verso la fine diventa **Salta titoli di coda**. La serie si
  riconosce dalla pagina o cercandola su AniList; se non è certa la scegli nel pannello della serie. Se i tempi mancano
  resta il salto fisso di prima. Vale nel telecomando, nella tendina e nel widget; si spegne in *⋮ → Impostazioni*.
- **Widget sulla schermata Home**: con Kodi fermo mostra la serie da riprendere, con **Riprendi su Kodi**, l'episodio
  dopo, *Altre serie* e l'accensione della TV; con un video in corso diventa un piccolo telecomando (Salta sigla, −10 s,
  pausa, +10 s). Si aggiorna mentre usi l'app o c'è il player nella tendina, quindi a schermo spento non consuma.
- **Scorciatoie sull'icona**: tenendo premuta l'icona di Couch Cast ci sono *Accendi la TV*, *Telecomando*, *Riprendi*
  l'ultima serie e *Coda di Kodi*. Ognuna si può trascinare sulla Home.

## 2.4.0

- **Couch Cast parla anche inglese**: l'app segue la lingua del telefono (italiano se il telefono è in italiano,
  altrimenti inglese). Si cambia in *⋮ → Impostazioni → Lingua dell'app*, e la scelta va nel backup.
- Guida, README e sito con le animazioni anche in inglese.

## 2.3.0

- **Aggiornamento con un tocco**: all'avvio, se c'è una versione nuova, si apre un pannello con le novità e
  **Aggiorna** scarica l'APK e lo installa sopra quello vecchio. La prima volta Android chiede di consentire a Couch
  Cast di installare app.
- **Backup**: in *⋮ → Impostazioni* c'è **Salva un backup**, che mette preferiti, serie di Continua a guardare (con le
  immagini) e impostazioni in un file `.zip` dove vuoi (Drive, Download…), e se vuoi lo riscrive da solo ogni settimana.
  **Ripristina da un backup** lo riapre su un altro telefono, con *Unisci* o *Sostituisci tutto*. Password di Kodi e
  chiave della Fire TV non vanno nel file.
- **Tendina**: mentre Kodi riproduce, nella tendina e sulla schermata di blocco c'è il player di Android con Salta
  sigla, −10 s, pausa, +10 s e Prossimo. Con lo schermo spento non parla con Kodi, quindi non consuma. In più il
  riquadro **Couch Cast** delle impostazioni rapide mette in pausa con un tocco (*⋮ → Impostazioni → Aggiungi il
  riquadro*).
- **Timer di spegnimento** nel telecomando: alla fine dell'episodio, della coda, tra 30 minuti, 1 ora o quanto vuoi,
  poi pausa, stop o TV spenta. Lo tiene la Fire TV, così il telefono si può spegnere.
- **Sottotitoli**: con *Manda a Kodi* il telefono passa a Kodi anche i sottotitoli della playlist e quelli che il sito
  carica a parte (`.vtt`, `.srt`); nella scelta del video **CC** dice quali lingue ci sono. Nel telecomando la pillola
  **Sottotitoli** apre un pannello, e per ogni serie si può scegliere **Accendili sempre**. Se il video non ne ha,
  **Cerca con l'add-on di Kodi** apre la ricerca dei sottotitoli sulla TV.
- Sito: download in evidenza, i tre passi per iniziare e il nome giusto su Google.

## 2.2.10

- **Continua a guardare**: l'immagine dell'episodio si prende da un punto a caso tra il 25% e il 60% del video, dopo la
  sigla, e se viene quasi nera se ne prova un'altra. Prima veniva spesso dalla sigla e sembravano tutte uguali.
- Nel pannello di ogni serie ci sono le **Impostazioni della serie**:
  - **Nome**, da scrivere a mano;
  - **Sfondo**: la copertina oppure l'immagine dell'episodio, con l'intervallo da cui prenderla (*Cambia intervallo…*);
  - **Salta sigla**, il tempo di quella serie;
  - **Riprendi** dal punto esatto o qualche secondo prima;
  - **Episodi successivi** accodati da soli per quella serie (sui siti di anime con player VixCloud).
- Le scelte (Sfondo, Salta sigla) si aprono in un pannello dal basso, con le immagini da confrontare per lo sfondo.

## 2.2.9

- La barra di Kodi in fondo e il telecomando mostrano l'immagine della serie (o dell'episodio) che sta andando, al
  posto del quadrato con ▶.
- **Continua a guardare**: l'immagine dell'episodio ora si legge anche dai video che il telefono prima non riusciva ad
  aprire (pezzi con dati in più all'inizio, o dove il punto scelto non si trova).

## 2.2.8

- **Salta sigla**: al primo tocco su una serie l'app chiede di quanto saltare e poi se lo ricorda per quella serie.
  Il pulsante **Cambia** non c'è più: per cambiare il tempo si tiene premuto il tasto.
- Se l'immagine di un episodio non si riesce a prendere dal video, l'app lo dice e spiega perché.

## 2.2.7

- **Salta sigla**: accanto c'è il pulsante **Cambia** per scegliere quanto salta, anche con un tempo scritto a mano
  (*Altro tempo…*, es. `1:12` o `72` secondi). Prima si cambiava solo tenendo premuto il tasto.
- **Continua a guardare**: ogni episodio ha la sua immagine, presa dal suo video quando lo mandi a Kodi. La scheda
  mostra quella dell'episodio a cui sei; se il fotogramma non arriva (alcuni video sono protetti) resta la copertina
  della serie.

## 2.2.6

- **Riprendi su Kodi** salta al minuto solo quando il video sta già andando, poi controlla che Kodi ci sia arrivato
  e, se no, ci riprova (Kodi accettava il salto mentre apriva ancora il video e poi partiva da capo).
- Se la ripresa non riesce, l'app lo dice e spiega perché, invece di lasciar partire l'episodio dall'inizio in silenzio.

## 2.2.5

- **Salta sigla** nel telecomando: va avanti di 1:25 da dove sei. Tenendolo premuto scegli quanto, e vale per quella
  serie di Continua a guardare (o per tutti i video). Non salta da solo, perché la sigla non parte sempre allo stesso punto.
- **⏭** nel telecomando, con la coda finita, sui siti di anime con player VixCloud manda a Kodi l'episodio dopo della
  serie, senza aprire la pagina. L'accodamento automatico resta spento.

## 2.2.4

- Copertina delle serie più nitida: prima veniva rimpicciolita troppo prima di essere tagliata per la scheda. Quelle
  già salvate si riscaricano al prossimo episodio mandato.
- L'icona di un sito nei preferiti e in **Continua a guardare** si aggiorna davvero quando lo visiti, anche se il
  preferito era salvato su un altro dominio dello stesso sito (prima poteva restare quella di Google).

## 2.2.3

- **Riprendi su Kodi** e il rinvio di un episodio a metà ripartono dal minuto anche quando Kodi, mentre apre il video,
  per qualche secondo risponde con un errore (prima la ripresa si arrendeva al primo errore).
- Se la copertina della serie non arriva, l'app dice perché (pagina che non la indica, scaricamento fallito).

## 2.2.2

- **Continua a guardare**: la scheda della serie ha la copertina presa dal sito (i siti di anime con player VixCloud dalla pagina della serie,
  gli altri siti dall'immagine di anteprima della pagina). Il fotogramma del video resta solo se la copertina manca.
- I preferiti non prendono più l'icona di Google quando si salvano appena arrivati da una ricerca, e quelli che
  l'avevano presa si correggono alla prossima visita del sito.
- Il nome di pagine e video non comincia più con il nome del sito e "~" (ultima pagina, barra di Kodi, coda, nuovi preferiti).

## 2.2.1

- **Continua a guardare** sul sito di anime con player VixCloud: la serie non compariva. Il sito cambia episodio senza caricare una pagina nuova,
  e l'app restava ferma all'indirizzo di prima (spesso la pagina della serie, che non contava come episodio). Ora segue
  l'indirizzo, e anche un episodio mandato dalla pagina della serie entra nella fila.
- Se su quel sito la serie non si salva, l'app ora lo dice con il motivo, invece di tacere.
- Il nome della serie non comincia più con il nome del sito e "~".

## 2.2.0

- **Continua a guardare** nella pagina iniziale: una scheda per ogni serie mandata a Kodi, ferma all'episodio e al minuto
  giusti (*Ep. 12 · fermo a 12:40*). Un episodio è visto quando Kodi passa il 95% o mancano meno di 2 minuti (la sigla),
  e la scheda passa al prossimo. Una serie finita resta con **Finita** finché non la togli.
- Toccando una serie: episodio prima, in corso e prossimo, **Riprendi su Kodi** (sito di anime con player VixCloud: parte senza aprire la
  pagina, dal minuto in cui eri) e **Apri qui**. Rimandando un episodio a metà da qualunque sito, Kodi riparte da lì.
- La **✕** sulla scheda chiede conferma (la scheda diventa rossa per 4 secondi), poi c'è ancora **Annulla**.
- **Ultima pagina** con la ✕ per toglierla, al posto di "Riprendi" che non si poteva cancellare.
- Sul sito, se apri un altro episodio di una serie che stai guardando: **Eri all'episodio 12** con **Vai**.
- La serie si riconosce anche quando il sito cambia dominio, e si riapre sull'ultimo dominio visto.
- **Impostazioni → Cronologia**: *Ricorda dove sono arrivato* e *Cancella la cronologia*.

## 2.1.2

- **Condividi → Couch Cast**: da Chrome, WhatsApp o un'altra app un link si apre nell'app, dove il video si trova come
  al solito. Se nel testo c'è una frase si prende il primo link; senza link il testo si cerca su Google.
- Se il link condiviso è già un video (`.m3u8`, `.mp4`) un pannello propone **Manda a Kodi** subito o **Apri qui**.
- README e guida aggiornati all'interfaccia 2.1, in italiano e in inglese, con le animazioni ridisegnate.

## 2.1.1

- **Barra di Kodi** in fondo rifatta come nel mockup: immagine a sinistra, nome e stato con il pallino (acceso o
  spento), play/pausa e telecomando della stessa misura, tutto centrato su una riga; l'avanzamento è una linea sottile
  sul bordo in basso. Stesso colore e stessi margini della barra in alto.

## 2.1.0

L'interfaccia come nel mockup scelto, meno piatta, e il telecomando a portata di dito.

- **Barra di Kodi sempre in fondo**: cosa riproduce Kodi, "niente in riproduzione" o, se è spento, il pulsante per
  accenderlo. Toccandola si apre il telecomando, senza passare dal menu.
- **Telecomando a schermo intero** con le schede *Telecomando* e *Coda*: il video in corso con l'ora in cui finisce,
  play/pausa grande tra −10 e +10 s, la croce tonda con OK, tasti tondi per Indietro, Home e volume, il resto in una
  fila che scorre. Si chiude con ⌄, con indietro o trascinandolo giù.
- **Coda** con l'ora in cui parte ogni episodio ("Parte alle 22:16"), i link che scadono in rosso e ⋮ accanto a ogni
  video per farlo partire o toglierlo.
- **Scelta del video** con immagini grandi e la durata sopra: il primo è già scelto, con *Manda* e *In coda* sotto; i
  video sotto il minuto sono sbiaditi.
- Barra in alto più pulita: solo il nome del sito (l'indirizzo intero torna toccandola) e niente ⏻, che ora sta nella
  barra di Kodi.

## 2.0.0

Nuova interfaccia: l'app cambia nel modo in cui si usa. Riassume anche la 1.3.0.

- **Pagina iniziale** all'avvio: Kodi (acceso, spento o cosa sta riproducendo, con *Accendi* o *Telecomando*),
  **Riprendi** con l'ultima pagina guardata e i preferiti come icone.
- **Telecomando** di Kodi nell'app e **barra di Kodi** in fondo mentre un video è in riproduzione (nome, tempo,
  play/pausa; toccandola si apre il telecomando).
- **Impostazioni** (⋮ → Impostazioni) al posto del dialogo "Dov'è Kodi?": Kodi e accesso, accensione della TV, episodi
  successivi automatici, log di Kodi, guida e versione (con "cerca aggiornamenti"). Ogni voce dice com'è adesso.
- Il menu ⋮ ora ha Telecomando, Coda di Kodi, Pagina iniziale e Impostazioni.
- Barra in alto a pillola con l'icona del sito e lo scudo dei popup bloccati; **Manda a Kodi** compare solo quando c'è
  un video; pannelli dal basso per scelta del video, preferiti, coda, telecomando e impostazioni.

## 1.3.0

- Interfaccia nuova. All'avvio c'è una **pagina iniziale** con Kodi (acceso, spento o cosa sta riproducendo, con il
  pulsante *Accendi* o *Telecomando*), **Riprendi** con l'ultima pagina guardata e i preferiti come icone.
- **Telecomando** di Kodi nell'app (⋮ → Telecomando): barra di avanzamento, salti di ±10 e ±30 s, vai al minuto,
  play/pausa/stop, episodio precedente e successivo, velocità, audio e sottotitoli, volume, frecce/OK/Indietro/Home/Menu,
  testo dalla tastiera e accensione.
- **Barra di Kodi** in fondo quando Kodi riproduce un video: nome, tempo, play/pausa; toccandola si apre il telecomando.
- Barra in alto a pillola con l'icona del sito; i popup bloccati si contano in uno scudo (toccalo per vedere quali)
  invece di un avviso a ogni blocco. Pulsanti tondi ★ (piena se la pagina è tra i preferiti), ⏻ e ⋮ (il vecchio
  pulsante "Kodi").
- **Manda a Kodi** e **+ Coda** compaiono sopra il sito solo quando c'è un video, invece della striscia grigia.
- Scelta del video, preferiti, coda e telecomando si aprono come pannelli dal basso; gli avvisi brevi compaiono in fondo
  allo schermo.
- Indietro dalla prima pagina di un sito torna alla pagina iniziale.

## 1.2.4

- Elenco dei video più chiaro: ogni voce dice cos'è ("Video completo, tutte le qualità (consigliato)", "Solo la
  qualità 720p", …) e da quale sito arriva; le singole qualità di un video non compaiono più a parte.
- Accanto a ogni video dell'elenco un'immagine presa dal video e la durata, per distinguere l'episodio da un trailer
  (sui video protetti può esserci solo la durata).
- README e tutorial anche in inglese.

## 1.2.3

- Coda di Kodi: se Kodi sta riproducendo un video partito fuori dalla coda, compare in cima con il motivo per cui la
  coda non lo segue, invece di una lista vuota senza spiegazioni.
- Tenendo premuto **+ Coda** si apre la coda; dopo "+ Coda" l'avviso dice dove trovarla (Kodi → Coda di Kodi).

## 1.2.2

- Il pulsante di accensione ha la stessa altezza di ★ e Kodi.
- L'accodamento automatico degli episodi successivi parte spento (si accende da Kodi → Dov'è Kodi?). Anche chi
  l'aveva già acceso lo ritrova spento una volta.
- Tutorial passo passo con animazioni in docs/TUTORIAL.md, collegato dal README.
- Test con un Kodi finto e un sito finto che provano invio, coda e password.

## 1.2.1

- Siti con player vidxgo: le playlist del video le scarica l'app al posto del browser e se ne tiene una
  copia, così all'invio Kodi la riceve dal telefono invece di richiederla al sito, che rispondeva 403.

## 1.2.0

- Manda a Kodi: all'avvio il telefono scarica la playlist e la chiave del video e le passa a Kodi in rete locale. La
  Fire TV ci metteva 10-20 secondi per ognuna e Kodi rinuncia dopo 30 ("Playback failed"). I pezzi del video Kodi li
  prende sempre dal sito: il telefono serve solo nei primi secondi.
- Manda a Kodi: con il video si mandano anche Origin e cookie del sito, come fa il browser (un sito con il
  player vidxgo rispondeva 403).
- Manda a Kodi e + Coda restano spenti, con "Invio a Kodi…", finché Kodi non risponde: i tocchi ripetuti non mandano
  altri video.
- Niente più avviso "Popup bloccato" sopra al pulsante: i popup restano bloccati, in silenzio.
- Pulsante Kodi → Coda di Kodi: elenco dei video in coda con quando parte ognuno; si può far partire o togliere un
  video, o svuotare la coda tranne quello in corso.

## 1.1.2

- Manda a Kodi: tolto il controllo "è partito?" aggiunto nella 1.0.2. Con Kodi lento a rispondere riapriva lo stesso
  video mentre si stava ancora caricando, e la seconda apertura interrompeva la prima.

## 1.1.1

- Manda a Kodi: per i video HLS (es. player VixCloud) l'app manda a Kodi una sola qualità, la migliore, invece della
  playlist con tutte: Kodi sulla Fire TV le apriva tutte per scegliere e andava oltre il suo limite di 30 secondi
  ("Playback failed").
- Manda a Kodi: niente più seconda apertura dello stesso video mentre Kodi lo sta ancora caricando (interrompeva la prima).

## 1.1.0

- Log di Kodi: nel dialogo **Kodi** il pulsante *Log di Kodi* legge le ultime righe del log dalla Fire TV via ADB e le
  fa condividere, così si vede perché Kodi non riproduce un video senza installare add-on.

## 1.0.3

- Popup: invece di rifiutarli, l'app dà ai popup una finestra finta e invisibile che non scarica niente. I player che
  partono solo dopo aver aperto il popup pubblicitario (dove prima compariva solo "Popup bloccato" e il video restava
  a caricare) ora partono, e la pubblicità resta fuori lo stesso.

## 1.0.2

- Manda a Kodi: se Kodi non riesce a far partire il video dalla sua playlist ("Playback failed", es. con il
  player VixCloud), l'app lo riapre direttamente come nelle prime build. In quel caso il video parte senza coda dietro.

## 1.0.1

- Pulsante di accensione: trova la Fire TV da solo anche senza l'IP di Kodi salvato (prova l'ultimo IP e poi cerca in
  rete sulla porta 5555), e dopo il risveglio chiede alla TV di passare all'ingresso della Fire TV.

## 1.0.0

Prima versione con un numero al posto di "Build N" (l'ultima era la Build 18).

- Le release si chiamano "Versione X.Y.Z" e hanno l'elenco delle novità; il link per scaricare l'APK resta lo stesso.
- L'avviso di aggiornamento confronta le versioni (es. "Installata: 1.0.0, ultima: 1.1.0").
- Il pulsante di accensione ha un'icona vera: il carattere ⏻ sul telefono non si vedeva.
- Nel README la lista dei dispositivi compatibili.
- Tutto quello che c'era fino alla Build 18: browser con blocco dei popup, invio del video a Kodi, coda nella playlist
  di Kodi, episodi successivi automatici sui siti di anime, preferiti, credenziali di Kodi cifrate, ricerca da Google
  e pulsante ⏻ per accendere la TV.
