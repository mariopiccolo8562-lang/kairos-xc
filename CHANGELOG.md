# Novità di Kairos XC

## 3.6.5 — modalità pulita: il canale partito si lascia andare (13 dicembre 2026)

- Il titolare: «la XC si blocca, non è fluida come MirkoTeam». Controllando il codice: a visione partita, quando la scorta
  finiva, erano i controlli dell'app a peggiorare le cose. Il video aveva bisogno di ~8 s per ripartire e a 10 s l'app chiudeva
  il canale e lo riapriva; dopo qualche blocco cambiava formato e server, e alla fine fermava tutto con «il canale non risponde».
  Un lettore di serie (MirkoTeam) in quei casi aspetta e basta.
- Nuova voce del pannello **«Modalità pulita»** (`o.plain`: `on` / `off`). **Se la voce non c'è è spenta e l'app fa esattamente
  come la 3.6.4.** Si accende e si spegne dal pannello, senza un altro aggiornamento dell'app; vale dal canale successivo.
  Accesa, vale solo per la TV in diretta e solo dopo che il canale ha mostrato il video (prima non cambia niente):
  - rotellina: si interviene dopo 30 s fermi (prima 10-12), e i secondi in cui stanno arrivando dati non contano;
  - l'unico rimedio è riaprire lo stesso indirizzo, al massimo una volta al minuto, tenendo a video l'ultima immagine. Mai
    altro formato, altro server, altra versione, VLC, né «il canale non risponde» finché la connessione è viva;
  - un canale che però non mostra più il video per circa 2 minuti di fila (4 attese da 30 s) non resta a girare per sempre:
    lì torna la scala dei rimedi di sempre (altro formato, altro server, e alla fine il messaggio);
  - connessione caduta davvero (errore di rete, flusso chiuso dal server, risposte 403/404/5xx): stesso indirizzo, subito la
    prima volta, poi con pause crescenti; dopo 5 riaperture di fila senza 45 s buoni torna la scala dei rimedi di sempre;
  - immagine ferma: al massimo 2 ricariche per canale in 10 minuti; immagine a scatti: solo la riga nel registro del pannello.
    Video nero con l'audio ed errori del decoder restano come prima (lì la rete non c'entra).
    **Da sapere:** dopo le 2 ricariche, se l'immagine resta ferma con l'audio che va, l'app non fa altro (niente VLC né
    decodifica software come nella 3.5.4) finché il cliente non cambia canale; nel registro del pannello resta una riga al
    minuto. Se sul campo capita, si spegne la voce dal pannello e torna tutto come prima;
  - niente cuscinetto, niente discesa anticipata, niente cambi di qualità da soli;
  - dopo un blocco il video riparte con 4 s di scorta invece di 8 (la scorta prima di partire resta com'è);
  - i tentativi dopo «non risponde» si azzerano solo dopo 45 s di visione buona, non ogni volta che il canale riparte.
  Nel registro del pannello le righe dicono quello che è successo davvero («attesa sulla stessa connessione», «riaperto lo
  stesso canale», «nuovo tentativo…»): mai un «risolto» finto. L'app riporta al pannello se la modalità è in uso (`o.plain`).
- Correzioni che valgono sempre, anche con la modalità pulita spenta:
  - **DNS cifrato che non risponde**: su alcune reti ogni cambio canale aspettava 7-15 s prima di passare al DNS normale. Ora
    l'app se lo ricorda per 5 minuti e tiene la risposta del DNS normale per 60 s. Il riparo automatico resta quello di prima.
    Per prudenza se lo ricorda solo alla seconda volta di fila (una sola può essere il Wi-Fi caduto per un attimo), e se il
    collegamento al server poi non riesce lo dimentica subito: alla riapertura chiede di nuovo al DNS cifrato.
  - **Passaggio a VLC**: prima di aprire VLC il flusso di ExoPlayer si chiude, così verso la linea non ci sono mai due connessioni.
  - **Comandi dal pannello**: «Riavvia», «Svuota cache» e «Ripristina impostazioni» non chiudono più l'app mentre il cliente
    guarda: aspettano la fine della visione (come già liste e speed test).
  - **Liste**: se il cliente apre un canale mentre una parte delle liste si sta scaricando, lo scaricamento si ferma e riparte a
    visione finita (prima finiva insieme al video). Le liste di prima restano al loro posto.
- Prove: `PlainTest`, `DnsInAppTest`, `CmdBookTest`.

## 3.5.9 — niente messaggi dei rimedi sullo schermo (9 dicembre 2026)

- Il titolare: «sta fermo così, togli solo i messaggi che vede il cliente». Solo questo, nient'altro cambia. Non compaiono più:
  «Qualità ridotta per la tua connessione», «Passo a un'altra versione del canale», «Riprovo la qualità piena…», «Ricarico…»,
  «Provo la decodifica software…», «Provo il formato alternativo…», «Passo a un altro server…», «Provo con VLC…»,
  «Connessione tornata, riprendo…». I rimedi restano uguali e finiscono nel registro del pannello. Restano i messaggi che
  servono al cliente (canale non trovato, contenuto non più in playlist, canale che non risponde, audio non supportato).

## 3.5.8 — anche VLC col DNS cifrato (9 dicembre 2026)

- VLC apre i canali attraverso il ponte del DNS cifrato (`:http-proxy`), così anche lui non chiede più il nome del server
  all'operatore. Se un canale non parte così, VLC lo riapre subito senza ponte, come prima: mai peggio di prima.

## 3.5.7 — liste sempre (9 dicembre 2026)

- Se una lista (o guida, o film) non arriva attraverso il ponte del DNS cifrato, la stessa richiesta si rifà subito diretta:
  il DNS cifrato non può mai essere la causa di zero canali.

## 3.5.6 — riparo automatico del DNS cifrato (9 dicembre 2026)

- Se gli indirizzi dati dal DNS cifrato non rispondono, l'app prova da sola quelli del DNS normale, collegamento per
  collegamento: il DNS cifrato non può mai rendere irraggiungibile un server. Se il ponte interno si ferma, l'app torna subito
  al collegamento diretto. Niente da accendere o spegnere a mano.

## 3.5.5 — la RAM vera decide (9 dicembre 2026)

- Il titolare: «riconosci da sola la RAM: con almeno 1,3 GB un'impostazione, con 1 GB un'altra». La XC ora manda al pannello la
  memoria vera (campo «ram» dell'apertura) e il pannello mette il profilo Piano (720p, leggera) solo fino a 1,3 GB. Prima la XC
  non la mandava e il pannello decideva dal nome del modello: una chiavetta da 2 GB con un nome «da 1 GB» (AFTSS) finiva su Piano.
- Anche nell'app la classe «debole» viene dalla memoria vera; l'elenco dei modelli vale solo se Android non la dice.

## 3.5.4 — DNS cifrato dentro l'app, senza consenso (9 dicembre 2026)

- Il titolare: «il DNS nelle app è in chiaro e lo bloccano? app sicure, e l'app non deve chiedere il consenso». Fino alla 3.5.3 il
  DNS cifrato passava da una VPN interna di Android che chiede il permesso con una finestra; per non mostrarla, su 98 TV XC su 269
  restava spento e l'app chiedeva gli indirizzi dei server al DNS dell'operatore, in chiaro (bloccabile sul nome).
- Ora il DNS cifrato è **dentro l'app** (`DnsInApp.kt`): un ponte solo su 127.0.0.1 a cui passano liste, guida, lettore ExoPlayer,
  immagini e aggiornamenti. Gli indirizzi si chiedono a 1.1.1.1 / 8.8.8.8 / 9.9.9.9 con DNS su HTTPS. **Nessun permesso di
  Android, nessuna finestra**: la richiesta non compare più da sola in nessun caso.
- https: il ponte apre solo il tunnel (certificati e cifratura restano tra app e server). http: una richiesta per collegamento.
- Mai peggio di prima: se il DNS su HTTPS non risponde si usa il DNS normale. Il pannello Kairos non passa dal ponte: la voce
  «DNS cifrato» del pannello resta l'interruttore (spenta = tutto come nella 3.5.3, entro un minuto).
- VLC non passa dal ponte (resta com'era): da provare a parte.
- **Passaggio automatico a VLC**: con immagine ferma, nera o a scatti (audio che va) la XC, dopo la ricarica, passa subito a VLC
  (prima solo in fondo, dopo 4-5 altri rimedi). Se VLC non si può usare, restano i rimedi di prima.
- Prove: `DnsInAppTest`.

## 3.5.3 — come MirkoTeam (9 dicembre 2026)

- **Scorta come MirkoTeam, di serie**: 8 s di video prima di partire e dopo un blocco (prima 0,8-1,5 s e 3-6 s). MirkoTeam (app
  OTTRun) ha 10 s: parte qualche secondo dopo ma non si ferma a ogni calo. La sera dell'8 dicembre la XC 3.5.2 aveva 4-29 clienti
  bloccati ogni 10 minuti (di solito 0,5). Vale quando il pannello non sceglie un altro «Buffer di rete» (voce p.buffer: «mt»).
- L'«avvio lento» e l'altro formato con questa scorta scattano solo dopo 20 s (non mentre la scorta si riempie).
- Modalità semplice corretta: dopo un blocco ripartiva con 1 s di video; ora usa la stessa scorta grande.
- Prove: `MtBufferTest`.

## 3.5.2 — stabilità (pubblicata l'8 dicembre 2026 con l'ok del titolare)

Solo stabilità, nessuna funzione nuova. Dove la 3.5 aveva peggiorato si torna al comportamento della 3.4.59.
- **Quadretti verdi tolti del tutto** (decisione del titolare): via `Garbage`, `checkGarbage` e il ramo «quadretti verdi» della scala
  dei rimedi. Il rimedio del decoder imparato (`SurfaceFix`) si azzera una volta alla prima apertura: un falso allarme poteva averlo
  acceso per sempre (i modelli Fire TV fissi restano).
- **Avvio dei canali come nella 3.4.59**: nessun intervento prima di 10 s; un canale solo lento non segna il formato come «già provato»,
  ogni passo (anche l'altro formato) ha i suoi secondi prima del successivo, e se l'altro formato è già stato provato in quella
  apertura la scala non ci torna ma passa al server.
- **Cambio server**: per un canale lento il server di riserva torna al secondo posto (prima l'altro formato), il Wi-Fi debole lo ferma
  di nuovo, e UN canale lento non segna più giù per 30 minuti il server principale né lo cambia per gli altri canali: il server di
  riserva vale solo per quel canale.
- **https**: il gemello https dello stesso server non è più un server di riserva (e se era stato salvato come scelta si scarta);
  prove https su un esecutore loro, connessione e lettura corte alla prima prova (se l'https risponde bene la richiesta si rifà subito
  col tempo normale: guida e liste grandi non si interrompono a metà), «no» ricordato se la 443 rifiuta o non risponde (non se il server è solo lento); se la 443 resta muta
  durante la stretta di mano le richieste vanno subito in http per 30 minuti, senza una nuova attesa lunga ognuna; se il canale
  in https non parte si torna subito all'http anche quando scatta il controllo dell'avvio.
- **Ritorno da VLC fallito**: niente più schermo nero muto (Android 12+), compare il messaggio e si riprova; un canale che va solo in
  VLC può tornarci (prima bloccato per tutta la sessione). Durante i nuovi tentativi automatici VLC non si riapre: niente giro senza
  fine ExoPlayer → VLC → ExoPlayer, alla fine resta il messaggio chiaro.
- **VPN «Sempre attiva»** rigida solo con `vpn.strict: true` esplicito dal pannello (assente = non rigida, anche nella copia salvata);
  senza strict si aspetta la VPN al massimo 6 s come nella 3.4.59.
- **«Codice già usato»**: la prova con l'altro segreto si ripete con attesa crescente se è caduta per rete, 429 o errore del pannello (5xx).
- **Tentativi** dopo «non risponde»: al massimo 3, uno ogni 30 s, poi resta un messaggio chiaro (anche quando la scala passa a
  un'altra versione del canale); in diretta OK riprova subito.
- **Piccole cose sicure**: un solo punto che ferma tutti i timer del lettore (e uscendo dall'app avvisi e barra non restano a schermo); la pulizia automatica non chiude più le altre app (tolto
  il permesso KILL_BACKGROUND_PROCESSES); la pagina dei trailer naviga solo verso YouTube; la sonda dell'operatore controlla il nome
  nel certificato https.

## 3.5.1 — quadretti verdi e aggiornamento a un tocco (pubblicata il 7 dicembre 2026 con l'ok del titolare)

- **Quadretti verdi** (`Garbage`, `PlayerActivity.checkGarbage`): sulle chiavette deboli, nel primo minuto di ogni canale, ogni 3 s
  un ritaglio 160×90 dal centro del video (PixelCopy). Due ritagli di fila a mosaico verde → guasto del decoder: altra versione del
  canale, altro formato, ricarica, poi VLC; l'errore «quadretti verdi» arriva al pannello. Soglie stimate (non provate su una TV vera). **Tolti del tutto nella 3.5.2.**
- **Aggiornamento a un tocco** (`UpdDirect`, `Reopen`): sotto Android 12, con la versione già scaricata, dritti alla schermata
  «Installa» di Android (una volta per versione) e, fino ad Android 9, l'app si riapre da sola dopo l'installazione.

## 3.5.0 — rete e sicurezza (pubblicata il 7 dicembre 2026 con l'ok del titolare)

**Revisione di sicurezza del 7 dicembre**
- Riserve del pannello anche quando all'indirizzo c'è una pagina d'errore (come la 404 di Cloudflare di workers.dev del 4 dicembre),
  una pagina non JSON o un errore 5xx; una riserva vale solo se risponde da pannello (`PanelReply`).
- Spostamento del pannello solo se `/api/player/ping` risponde `{"service":"kairos"}`.
- Risposte lette in memoria fermate oltre 24 MB (`Http.Capped`) invece di chiudere l'app.

Il titolare ha deciso: app sicura e senza traffico in chiaro. Ordine di uscita: prima questa app nuova e il «passa a https» a
tutti dal pannello, poi il contatore delle app vecchie, poi la chiusura della porta 8080.

**https quando il server lo ha (6 dicembre 2026, sera)**
- Prova sulla TV del titolare: con il chiaro vietato del tutto («Niente chiaro» qui sotto) tanti clienti avevano «lista non aggiornata» e
  zero canali. I server delle linee sono di fornitori terzi e molti NON hanno un https valido sulla 443 (certificato autofirmato o
  intestato a un altro nome; oppure la 443 chiede un certificato cliente e risponde 400 «No required SSL certificate was sent»). Il campo
  `allowHttp` del pannello non serviva, perché il sistema bloccava comunque il chiaro. Le altre app Kairos vanno sia in http sia in https.
- Ora il sistema permette il chiaro (`network_security_config.xml` con `cleartextTrafficPermitted="true"`, solo le autorità di sistema,
  nessun certificato utente; Manifest `usesCleartextTraffic=true`) e la politica la fa il codice (`NetPolicy.kt`).
- **«auto», di serie** per i server delle linee (liste, player_api, get.php, xmltv, flussi live/film/serie, loghi e locandine): si usa
  https se il server lo ha VALIDO (certificato verificato dal sistema, nessuna eccezione al controllo), altrimenti l'indirizzo http come
  lo dà il pannello, porta compresa (es. `:8080`). Un indirizzo che il pannello dà già in https resta https. Senza schema: prima https,
  poi http. La prima richiesta a un server fa da prova (connessione corta, 4 s); TLS/certificato sbagliato, 400, 404, 5xx o una pagina web
  al posto delle API valgono «https no». L'esito si ricorda per origine (schema + host + porta): https valido 24 ore, non valido 6 ore
  (`HttpsMemo.kt`, salvato in `Store`), così l'avvio non rallenta e non c'è un doppio tentativo a ogni richiesta. Se l'https ricordato
  si rompe (lista o flusso), si prova subito lo stesso indirizzo in http e «https no» si ricorda per 6 ore solo se in http va. I redirect
  da https a http dei server delle linee si seguono (bilanciatori dei fornitori, come nelle altre app).
- Correzioni dopo le due revisioni (stessa sera):
  - la prova https in sottofondo di lettori e immagini non esce più dalla VPN rigida (con la VPN giù non parte);
  - un «https valido» scaduto vale ancora per lettori e immagini finché una prova nuova non dice «no» (prima il primo canale dopo 24 ore
    andava in chiaro con utente e password nel percorso);
  - la prova della radice `https://server/` (lettori e immagini) è più stretta (una pagina web, un 404 o un 5xx non dicono niente) e non
    copre mai l'esito della prova vera delle liste; un «https valido» sbagliato si corregge da solo alla prima lista che risponde male in
    https e bene in http (prima «lista non aggiornata» fino a 24 ore). Una pagina web al posto di una lista vale «risposta sbagliata»
    per tutti i percorsi, non solo `.php`;
  - un canale spento dal fornitore non spegne più l'https di tutto il server: il «no» si ricorda solo se lo stesso flusso parte in http.
    Lo fa anche VLC (prima restava sul gemello https rotto);
  - il gemello https di un server http:8080 resta fra i server di riserva solo finché dell'https di quel server non si sa niente: con
    la 443 rotta il gradino «server» non passa più al gemello segnando giù per 30 minuti l'http che va.
- **«Solo https» per cliente**: se lo stato di register porta `httpsOnly: true` (assente = false) tutto va in https, un http si rifiuta
  con la frase «Questa lista è in chiaro (http): chiedi al fornitore l'indirizzo https.», redirect verso http rifiutati in `Http` e in
  ExoPlayer (`setAllowCrossProtocolRedirects(!httpsOnly)`, deciso quando si crea il lettore). Differenza dalla 3.5.0 di prima: il sistema
  non ferma più il chiaro, quindi un redirect da https a http seguito da Glide (loghi e locandine) o da libVLC passa (vedi NOTE).
- Il vecchio campo `allowHttp` si legge ancora ma non decide più niente.
- **Sempre https, in tutte e due le modalità**: pannello Kairos Control (register, battito, rekey, eventi, tendenze, trailer, privacy,
  spostamento del pannello), file degli aggiornamenti e APK (`Http.open(..., strict = true)`: un http o un redirect verso http si rifiuta).
- Restano come prima: VPN rigida, segreto e rekey, Identity, PanelHosts, impronta sha256 degli aggiornamenti, UpdGate, EmptyGuard.
- Prove: `NetPolicyTest` (riscritta per il nuovo contratto di `NetPolicy.fix`), `HttpsMemoTest` (nuova), `PortalCandsTest` (gemello in «auto»).

**Niente PIN genitori di serie (6 dicembre 2026, sera)**
- Il titolare: «eliminare la richiesta del pin genitori». Il controllo genitori è ora SPENTO di serie (`Store.parental` false):
  le categorie per adulti non chiedono il PIN. Lo decide il pannello con «Blocca contenuti per adulti» (`o.lockAdult`,
  `Remote.lockAdult`); se il pannello non lo manda vale la scelta del cliente in Impostazioni. Con la voce imposta dal pannello
  le Impostazioni dicono «· fornitore» e non si cambia dall'app.

**VLC di nuovo automatico come nella 3.4.59 (6 dicembre 2026, sera)**
- Prova del titolare: «i canali fhd non li apre». La 3.5.0 non passava a VLC quando l'errore di ExoPlayer sembrava «di rete»
  (apertura fallita, tempo scaduto, chiaro rifiutato): proprio il caso di molti FHD. Ora VLC è di nuovo SEMPRE l'ultimo rimedio dopo
  la scala dei rimedi, come nella 3.4.59 (`FixLadder.vlcAllowed`). Nessuna scelta da fare sulla TV.

**TV reinstallata: si ricollega da sola (6 dicembre 2026, sera)**
- Prova sulla TV del titolare: «xc 3.5.0 mi dice lista zero canali». Nel pannello: una fila di «Tentativo con codice già in uso». Causa:
  l'app installata da zero (non come aggiornamento sopra la 3.4) aveva il codice di sempre ma un segreto casuale nuovo; il pannello
  conosceva la TV con il segreto della 3.4 e rispondeva `locked`, quindi niente linea.
- Ora un'installazione da zero si presenta prima con il segreto «di una volta» (`Identity.legacySecret`, lo stesso calcolo della 3.4),
  il pannello la riconosce, e al primo battito passa da sola al segreto casuale (`Panel.rekey`). Una TV davvero nuova viene creata con
  quello vecchio e cambiata subito dopo.
- Se il pannello risponde `locked`, `Panel.register` prova UNA volta (per esecuzione) con l'altro segreto (`Store.altSecret`): il nuovo
  della cassaforte se stavamo mandando il vecchio, quello di una volta se non c'era un vecchio. Se passa, da lì in avanti si usa quello
  (`Store.adoptSecret`). Così si ricollegano anche le TV che hanno installato la 3.5.0 di prova di oggi.
- Resta fuori (serve il pannello): TV che aveva già fatto il cambio del segreto e poi viene reinstallata. Il segreto casuale è perso con i
  dati dell'app e il pannello non accetta un secondo cambio. Da aggiungere in Kairos Control un «Ricollega TV» nella scheda del
  dispositivo (azzera il segreto, la prossima app che si presenta col codice si lega).
- Prove: `IdentityTest` (5).

**Aggiornamenti decisi dal fornitore (6 dicembre 2026)**
- Il pannello dice all'app, dispositivo per dispositivo, come trattare gli aggiornamenti (campo `updMode` nello stato di register, `um` in
  ogni battito; salvato in `Store.updMode`, così vale anche offline; logica pura in `UpdGate.kt`, contratto in `CONTRATTO-UPD.md`):
  «Automatici» (di serie, come oggi), «Bloccati» (resta sulla versione che ha: nessun controllo, nemmeno dalle Impostazioni, dove si legge
  «Aggiornamenti gestiti dal fornitore»; una versione già trovata si dimentica) o «Solo con il mio via» (si aggiorna solo quando dal pannello
  arriva «Invia aggiornamento» o il comando «update»).
- Pannello vecchio che non manda il campo = «Automatici», come oggi. Le app 3.4 non leggono il campo e continuano come prima.

**Niente chiaro** (superato il 6 dicembre 2026, sera: vedi «https quando il server lo ha»; resta così solo con «Solo https»)
- Il sistema non permette più l'http (`network_security_config.xml`, Manifest `usesCleartextTraffic=false`).
- Un indirizzo di lista senza schema (`dominio:8080`) o in `http://` diventa `https://dominio` (la porta del chiaro si toglie: lo
  stesso motore risponde sulla 443). Vale per liste Xtream e M3U, server di riserva, indirizzi salvati, guida esterna (`NetPolicy.kt`).
- Il pannello può concedere il chiaro a un singolo dispositivo (campo facoltativo `allowHttp`, di serie spento = «solo https»):
  l'indirizzo resta http e, dove il sistema lo blocca (Android 6+), il cliente legge «Questa lista è in chiaro (http): chiedi al
  fornitore l'indirizzo https.» invece di un errore muto. Solo su Android 5.1 il chiaro passa davvero.
- I redirect da https a http non si seguono più (liste, EPG, ExoPlayer). VLC fa la rete da sé: l'app gli dà solo indirizzi https
  e rifiuta quelli http con la stessa frase.
- La guida TV di riserva `epgitalia.tv` si chiede in https.

**Nome anonimo**
- Verso linee, guide, flussi e speed test l'app si presenta come un browser qualunque (`Ua.kt`), o con il nome «o.ua» scelto dal
  pannello, che ora vale anche per le liste scaricate (prima solo per il lettore). L'identità `KairosXC/…` va SOLO al pannello,
  in https, insieme al campo `ver` (ora anche all'apertura).

**Segreto vero del dispositivo**
- Il segreto è casuale (32 byte) e sta nella cassaforte (Vault / AndroidKeyStore); prima si ricavava dall'identificativo Android
  con costanti nel codice ed era in chiaro su disco. Il codice visibile della TV non cambia.
- Le TV già installate passano al segreto nuovo da sole: `POST /api/player/rekey {code, secret, newSecret}` dopo la prima apertura
  riuscita; solo con «ok» l'app cambia. Con un pannello vecchio (rotta assente) resta tutto com'è e si riprova il giorno dopo
  (`Rekey.kt`, `CONTRATTO-REKEY.md`).

**VPN «Sempre attiva» a prova di caduta**
- Con `vpn.mode = force` e VPN non attiva NON si aprono liste né flussi: «Connessione protetta non disponibile · riprovo…» e
  nuovo tentativo da soli (liste dopo 20 s, canale dopo 5 s). Prima, dopo 6 s di attesa, tutto partiva in chiaro.
- La VPN caduta si riaccende da sola: dopo 5 s, poi 15, poi ogni 30.
- Lo scudo DNS riceve lo stato REALE della VPN: con la VPN caduta o negata resta almeno il DNS cifrato.
- Il pannello può tornare al comportamento di prima con `vpn.strict = false` (`VpnGate.kt`).

**DNS cifrato**
- Il «nome del server non trovato» dal lettore (ExoPlayer) conta come dalle liste: può far partire la richiesta del DNS cifrato.
- Quando lo scudo passa a «on» le liste ferme si riprovano subito (prima si aspettavano 30 minuti).
- Il controllo dei server di riserva (`Portals.probe`, ogni 6 ore per playlist) ora gira davvero, nei menu e fuori visione.

**Aggiornamenti sicuri**
- Il file degli aggiornamenti porta `sha256` dell'APK: un APK diverso si rifiuta, anche se arriva da una riserva. I «mirrors» si
  accettano solo da un file con l'impronta. Certificati non leggibili = errore (prima il controllo di firma si saltava).
- `build.yml` scrive `sha256` e `size` nel `kairos-xc.json` (`CONTRATTO-FEED.md`).

**Pannello spostabile solo verso domini conosciuti**
- Un nuovo `serverUrl` dal pannello si accetta solo se il dominio è nella lista compilata (`KAIROS_PANEL_HOSTS` + domini di
  `KAIROS_SERVER_URL` e `KAIROS_SERVER_URL_OLD`), sottodomini compresi (`PanelHosts.kt`).

**Privacy nel codice**
- L'indirizzo predefinito del pannello non contiene più nomi di persone: `https://api.store-k.download` (dominio «per le app» del
  Worker), con `KAIROS_SERVER_URL` che lo sostituisce e `KAIROS_SERVER_URL_OLD` come riserva per le TV già installate.

**Lettore e cambio server (contro i blocchi degli operatori)**
- Scala dei rimedi (`FixLadder.kt`): con un errore di rete pura (connessione rifiutata, tempo scaduto, nome non risolto) o un
  canale che non parte, il passo «server» (dominio o server di riserva) arriva per primo o secondo, anche in Modalità semplice;
  il Wi-Fi debole non lo ferma più (vale solo per i problemi di banda). VLC non si usa più come rimedio per gli errori di rete;
  prima di passare a VLC parte il controllo `IspProbe`.
- Server di riserva automatico (`PortalCands.kt`): per ogni server `http://host:8080` del pannello c'è in coda il gemello
  `https://host` (443, lo stesso motore dietro Caddy). Con «solo https» restano solo gli https.
- Canale che non parte (`StartGuard.kt`, dal Player): a 6 s l'altro formato, a 12 s «avvio lento» ⇒ server (voci pannello
  `o.startAlt` / `o.startNa`, 0 = mai).
- Formato TS/HLS per canale (`FmtPref.kt`): si ricorda solo dopo 30 s di visione senza blocchi, scade dopo 30 minuti; un formato
  già provato non si ritenta per 10 minuti (stop al ping-pong TS↔HLS).
- VLC (`VlcActivity.kt` riscritta): schermo acceso, recupero anche fuori dalla Modalità semplice e nei film (2-3-4 s, poi ogni 30 s),
  timer su «Buffering» > 12 s e «Opening» > 20 s, dopo 3 fallimenti torna a ExoPlayer; eventi al pannello anche da VLC.
- Telemetria in tempo reale (`EventQueue.kt`, `Telemetry.kt`): gli eventi del lettore partono a ogni battito (prima solo alla
  chiusura, massimo 20); evento «dns» con il nome del server; attesa prima dell'avvio (VPN, limite visioni) misurata e inviata
  (`wait`); `IspProbe` fa anche una GET breve e dice il motivo (`why`: nome non risolto / rifiutato / tempo scaduto / dati tagliati)
  e prova la 443 (`p443`). Tutti i campi nuovi sono facoltativi.
- Motori video fermi quando l'app va in sfondo (`EngineReg.kt`).

**Prove JVM nuove**: `NetPolicyTest`, `UaTest`, `PanelHostsTest`, `FeedShaTest`, `RekeyTest`, `VpnGateTest`, `FixLadderTest`,
`FmtPrefTest`, `EventQueueTest`, `StartGuardTest`, `EngineRegTest`, `PortalCandsTest` (+ `IspProbeTest` esteso).

**Correzioni dopo le due revisioni (6 dicembre 2026, sera; ramo `sicurezza`, non pubblicate)**
- La CI (`.github/workflows/build.yml`) passa a Gradle anche `KAIROS_SERVER_URL_OLD` e `KAIROS_PANEL_HOSTS`: prima le due variabili
  del repository non arrivavano all'APK (`BuildConfig.SERVER_URL_OLD` vuoto, riserva per le TV installate assente).
- VPN «Sempre attiva» rigida anche con VLC: `VlcActivity.play()` aspetta la VPN come il lettore normale (`Vpns.awaitForced`),
  altrimenti «Connessione protetta non disponibile · riprovo…» e nuovo tentativo tra 5 s. Prima VLC apriva il flusso fuori dal tunnel.
- VPN rigida caduta A VISIONE PARTITA: ExoPlayer e VLC si fermano entro un secondo (`checkVpn` nel tick), stessa frase, ripartono
  da soli tra 5 s quando la VPN è tornata. Prima i segmenti successivi passavano dalla rete normale finché non si cambiava canale.
- Loghi e locandine (`Img.kt`): l'indirizzo passa da `NetPolicy.fix` come le liste; senza, con il chiaro vietato la Home restava senza immagini.
- Segreto del dispositivo: se la cassaforte Android è guasta solo in quell'avvio (eccezione del portachiavi) l'app NON rigenera il
  segreto (`Vault.usable()` in `Store.init`); prima un guasto passeggero scollegava la TV per sempre («locked»).
- (Superato la sera del 6 dicembre, vedi sopra) reinstallando l'app o con «Svuota dati» il pannello rispondeva `locked`.

**Da fare prima di pubblicare**: Kairos Control deve avere la rotta `/api/player/rekey`, i campi `allowHttp` e `vpn.strict`
(`CONTRATTO-STATO.md`) e il `sha256` nel file degli aggiornamenti; le variabili `KAIROS_SERVER_URL`, `KAIROS_SERVER_URL_OLD` e
`KAIROS_PANEL_HOSTS` vanno impostate nel repository; le linee devono rispondere in https (443).
