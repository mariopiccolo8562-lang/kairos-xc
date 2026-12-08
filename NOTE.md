# NOTE — Kairos XC 3.5.0, ramo `sicurezza` (lavoro unito il 6 dicembre 2026)

Copia di lavoro: `/private/tmp/claude-501/s/927703171041/scratchpad/xc-src`, ramo `sicurezza` sopra `main` = 2915fa5 (3.4.59).
Nessun push, `versione.txt` NON toccato (resta 3.4.59). Qui dentro sono uniti con `git merge` due lavori fatti in parallelo
sullo stesso punto di partenza: «rete e sicurezza» (sezione A sotto) e «lettore e cambio server» (sezione B, dal ramo
`lettore/sicurezza` = copia `xc-lettore`). Lo stato per il titolare, con l'ordine delle cose da fare, è in
`/private/tmp/claude-501/s/927703171041/scratchpad/STATO-XC.md`.

## 3.5.2 stabilità (8 dicembre 2026) — ramo `claude/xc-352-stabilita` dal tag v3.5.1, solo pre-release «prova-3.5.2»
Nessun cambio a `versione.txt`, a main o ai tag v*. APK di prova: `workflow_dispatch` con `prova=3.5.2` (versionCode 30502, stessa firma).
Percorso `app/src/main/java/com/kairos/xc/`; un commit per punto.
1. Quadretti verdi tolti: via `Garbage.kt`/`GarbageTest.kt`, `checkGarbage`, `FixLadder.GREEN`. `SurfaceFix` (Players.kt): chiave
   `surfaceFixReset352` in «lite», alla prima lettura cancella `surfaceFixLearned` una volta.
2. `StartGuard`: `ALT_DEF=0`, `NA_DEF=10`, minimo 10 s (`MIN_SEC`); `altMarksTried` (FmtPref.tried solo per guasti veri).
   `checkStartGuard`: se `Http.httpsUsed` → `Http.tryClear` e si riapre prima di tutto.
3. `FixLadder`: avvio lento `alt, server, reload, lighter` (semplice: `same, same, alt, lighter, server`), `serverMarksBad`;
   `Portals.next(p, playing, mark)`; nel passo «server» il veto Wi-Fi debole vale anche per l'avvio lento (solo `netErr` lo salta).
4. `PortalCands.complete(given, cleartextOk)`: in «auto» niente gemelli; `staleTwin` + `Portals.choice` scartano la scelta gemello.
   Tolti `Portals.twinOk`, `Http.twinUseful`.
5. `Http.probePool` (2 thread «kx-https»), connessione e lettura corte alla prima prova di `open` (vedi L3, S2 e Q1),
   `NetPolicy.probeNo`, `NetPolicy.rootError` false per rifiutata/timeout.
6. `PlayerActivity.startPlayback` chiamato anche da `onActivityResult` (RESULT_FAILED) se la schermata è già avviata; `VlcBack`
   (blocco 3 minuti dopo un ritorno fallito, `ok` su uscita normale) al posto di `vlcFallbacks`; `giveUpR` ritunes se mancano gli URL.
7. `State.vpnStrict` assente = false, salvato nella copia di Store; `VpnGate.strict` solo con true.
8. `Panel.register`: `altDone`/`altFails`/`altNextAt`, `Identity.altOutcome` + `altDelayMs` (30 s → 15 min).
9. `GiveUp` (MAX 3, 30 s, messaggi finali) in PlayerActivity e VlcActivity.
10. `PlayerActivity.stopTimers` + `tuneSeq++` in onStop; `AutoClean` senza killBackground e permesso tolto; `Yt.navOk` in
    `TrailerActivity.shouldOverrideUrlLoading`; `IspProbe.probe` verifica il nome (HostnameVerifier di serie).
Prove JVM aggiornate o nuove: FixLadderTest, StartGuardTest, PortalCandsTest, NetPolicyTest, VlcBackTest, VpnGateTest, IdentityTest,
GiveUpTest, TrailersTest, IspProbeTest. Da provare sulla TV: vedi le note della pre-release «prova-3.5.2».
Rifinitura dopo la verifica avversaria (stesso ramo):
- L1 `VlcBack.allowed(key, now, autoRetry)` + `PlayerActivity.vlcRetry` (acceso al ritorno da VLC fallito, spento da OK o dal primo
  «pronto»): durante i tentativi automatici nessun rimando a VLC → finiti i 3 tentativi resta `GiveUp.FINAL_*`.
- L2 `StartGuard.altInLadder(err, startAltDone)`: avvio lento con l'altro formato già chiesto → il passo «alt» si salta.
- L3 `Http.open`: alla prima prova solo la connessione è corta (lettura di chi chiama; dalla terza rifinitura anche la lettura,
  vedi Q1); `NetPolicy.probeNo` non ricorda «no» per una lettura scaduta (tempo >= readMs).
- L4 `Portals.next(mark=false)` non salva `setPortalChoice`; il lettore sposta solo gli URL del canale (`Portals.rebaseUrl`).
- L5/R2 commenti 10 s e `Store.altSecret`; R1 `Identity.altOutcome`: 5xx = "retry".
Seconda rifinitura (stesso ramo, dopo la seconda verifica):
- S1 `GiveUp.resetsCount(variant, retry)`: `tune(..., variant = true)` (scala: versione più leggera, altra copia) e
  `tune(curId, retry = true)` da `giveUpR` non azzerano `giveUps` → dopo 3 tentativi resta davvero `GiveUp.FINAL_*`.
- S2 `Http.open`: prima prova https caduta per lettura scaduta (`NetPolicy.probeSlow`, 443 muta nella stretta di mano TLS) →
  `HttpsMemo.Book.firstSlow` (per 30 minuti `firstDue` falso: richieste subito in http) + `probeLater` (lettura corta, scrive «no»).
- S3 StartGuard: tolto `keepGuardClock`, anche l'altro formato chiesto da StartGuard ha il suo conteggio (voci 6/12: server a 22 s).
- S4 `onActivityResult` RESULT_FAILED con lettore già aperto (schermata ricreata): niente `vlcFailed`, solo `vlcRetry`;
  `vlcKey` salvato in `onSaveInstanceState`.
- S5 `onStop`: dopo `stopTimers` si nascondono subito avviso, barra, rotellina e numero digitato.
- S6 OK in diretta con «non risponde» a schermo riprova (`retryByHand`, usato anche da `togglePlay`).
- S7 `probePool` 2 thread veri (core 2 + `allowCoreThreadTimeOut`). S8 `VpnGate.waitMs`: 6 s senza strict (3.4.59), 8 s con strict.
Quarta rifinitura (stesso ramo):
- Q1 `Http.open`: la prima prova https ha la lettura corta (`NetPolicy.firstReadMs`, 6 s) su tutta la connessione: su Android
  HttpURLConnection è OkHttp e `readTimeout` cambiato dopo `responseCode` non vale sul socket già aperto (la terza rifinitura lo
  faceva: corpo di get.php/xmltv.php a pezzi lenti caduto a metà). Ora con prova buona `book.put(url, true)`, chiusura e stessa
  richiesta (solo GET senza corpo) di nuovo in https col tempo pieno (`NetPolicy.reopenFull`), solo la prima volta per il server.
  Se la seconda apertura fallisce è un errore normale: niente «no» sull'https, niente http.

## https quando il server lo ha (6 dicembre 2026, sera) — commit locale sul ramo `sicurezza`, nessun push
Problema provato sulla TV del titolare: con il chiaro vietato dal sistema molti clienti avevano «lista non aggiornata» e zero canali, perché
tanti server delle linee (fornitori terzi) non hanno un https valido sulla 443. Decisione: come le altre app Kairos (http e https), ma https
ogni volta che il server lo ha valido. Percorso `app/src/main/java/com/kairos/xc/`.
- **Sistema**: `res/xml/network_security_config.xml` `cleartextTrafficPermitted="true"` (trust-anchors solo `system`, nessun certificato
  utente), Manifest `usesCleartextTraffic=true`. La politica la fa il codice.
- **`NetPolicy.kt`**: `httpsOnly` (nuovo, dal register; assente = false = «auto»); `allowHttp` resta ma non decide più niente; `fix` in «auto»
  lascia l'http com'è e mette `http://` davanti agli indirizzi senza schema, in «solo https» fa come prima; `pick` (gemello https se la
  prova è andata bene), `httpsKey` (origine del gemello), `clearOk(strict)`, `redirectOk(from, to, clearOk)`, `httpsAnswer`, `wrongPage`,
  `httpsError`. Tolto `clearPossible` (il sistema non blocca più niente).
- **`HttpsMemo.kt` (nuovo, logica pura)**: esito della prova https per origine, 24 h se valido, 6 h se no; `Store.httpsMemo` /
  `setHttpsMemo` (chiave `hs_` + impronta dell'origine, niente nomi di server nelle preferenze).
- **`Http.kt`**: `open(..., strict)`. `strict` (o il nome `UA_PANEL`) = pannello / aggiornamenti / rekey: solo https, redirect verso http
  rifiutati. Linee in «auto»: un GET `http://` va prima al gemello https; se l'esito non è ricordato la richiesta vera fa da prova
  (connessione 4 s) e l'esito si ricorda. Se l'https non va o risponde male (`NetPolicy.lineAnswer`: 400, 404, 5xx, pagina web), anche
  se era ricordato valido, si rifà la stessa richiesta in http; «no» si ricorda solo se l'http risponde (errore TLS + http che risponde,
  oppure https che risponde male + http che risponde bene); se anche l'http risponde male vale la risposta https. `lineUrl` (solo memoria,
  per lettori e immagini; un «valido» scaduto vale ancora; se non si sa, prova della radice `https://host/` in sottofondo: mai con la
  VPN rigida giù, una ogni 30 minuti per server, scrive solo se non si sa niente, `NetPolicy.rootAnswer`/`rootError`), `httpsUsed`,
  `tryClear`/`clearWorked` (lettori), `twinUseful` (Portals). Chiamate con `strict = true`: `Panel.post` (register, battito, rekey…),
  ping del nuovo pannello, `privacyText`, `updFeed`, `Updater.fetchOne` (APK), `Events`, `Trend`, `Trailers`.
- **Lettori**: `Players.build` decide `httpsOnly` quando crea la sorgente: `setAllowCrossProtocolRedirects(!httpsOnly)`; nel `Resolver`
  un http si rifiuta con «solo https» (poi `onPlayerError` prova una volta in https come prima) o va a `Http.lineUrl` in «auto».
  `PlayerActivity.onPlayerError`: se il flusso andava al gemello https e non parte (errore 2000-2999 prima del «pronto», non «linea
  occupata») → `Http.tryClear` (90 s di http senza ricordare) e si riprova subito lo stesso indirizzo; al «pronto» `Http.clearWorked`
  ricorda «https no» solo se è partito proprio quel flusso. `VlcActivity`: rifiuto solo con «solo https», apre `Http.lineUrl`; stessa
  prova dell'http in `fail()` (prima di «Playing») e `clearWorked` a «Playing».
- **Altro**: `Img.load` → `Http.lineUrl(NetPolicy.fix(url))`; `Portals.cleartextOk = { !NetPolicy.httpsOnly }`, `Portals.cands` passa
  `Http.twinUseful` a `PortalCands.complete(…, twinOk)` (gemello solo se dell'https non si sa niente); `Panel.State.httpsOnly`
  (+ `loadCached`/`register`); `Epg`: guida di riserva n. 2 di nuovo in `http://` passata da `NetPolicy.fix` (in «auto» prova prima https).
- **Prove**: `NetPolicyTest` riscritta (contratto nuovo di `fix`, scelta auto/solo-https, https mai giù, pannello e aggiornamenti mai in
  http, redirect, risposte del gemello, prova della radice più stretta), `HttpsMemoTest` nuova (scadenze 24 h / 6 h, origine, memoria ad
  app chiusa, «valido» scaduto che resta, radice che non copre la prova vera, http «senza ricordare» dopo un flusso rotto),
  `PortalCandsTest` (gemello in «auto» solo se dell'https non si sa niente). 73 verdi con kotlinc + junit4.
- **Limiti e rischi**:
  1. In «auto» i server senza https valido vanno in chiaro, come nelle altre app (utente e password della linea leggibili sulla rete).
     Per non averne: la linea deve avere un https valido sulla 443, o passare dal Ponte / VPN.
  2. Il pannello deve offrire la voce «Solo https» per cliente che manda `httpsOnly: true` nello stato di register (da aggiungere in
     Kairos Control e in `CONTRATTO-STATO.md`, che sta fuori da questa copia). Finché non c'è, tutti sono in «auto».
  3. Con «solo https» il sistema non ferma più il chiaro: lo ferma il codice in `Http.open`, nel lettore ExoPlayer e in VLC. Restano fuori
     i redirect https→http seguiti da Glide (immagini) e da libVLC: con «solo https» un'immagine o un flusso VLC rimandato a http passa.
  4. Prova https «sbagliata» (sulla 443 un altro sito, un CDN, una pagina del fornitore): la prova della radice non scrive niente con
     una pagina web, 404 o 5xx; se scrive «valido» a torto (risposta non HTML), le liste si correggono da sole alla prima richiesta
     (https risponde male, http bene → «no» per 6 ore), i flussi con `tryClear`/`clearWorked` (ExoPlayer e VLC). Le immagini non hanno
     un ritorno proprio: tornano giuste appena una lista o un flusso corregge l'esito.
  5. Lettori e immagini usano solo la memoria: un server mai passato da `Http.open` (flussi M3U su un altro host) parte in http e
     passa a https dalla visione dopo la prova in sottofondo (solo se la radice risponde «valido» senza pagina web).
  6. Chi sta in mezzo sulla rete (operatore, Wi-Fi pubblico) può sempre far scendere a http una linea in «auto»: basta che blocchi la
     443 o rompa il TLS mentre l'http risponde, e per 6 ore utente e password vanno in chiaro. Il «no» ora si ricorda solo se l'http
     risponde davvero (un errore passeggero con il server spento non conta più), ma contro un attacco vero l'unica difesa è
     «Solo https» (o il Ponte / la VPN).
  7. Prima prova lenta: la prova accorcia solo la connessione (4 s); se la 443 accetta la connessione ma non completa il TLS, la prima
     lista aspetta il tempo di lettura di chi chiama (30-120 s), una volta ogni 6 ore. Non accorciato: in HttpURLConnection lo stesso
     tempo vale anche per l'attesa della risposta, e le M3U grandi ci mettono decine di secondi a partire (si perderebbe l'https buono).
  8. Rinforzo possibile, non fatto: «mai http» per il pannello dipende da `strict = true` in ogni chiamata (oggi tutte lo hanno; una
     chiamata nuova senza `strict` andrebbe in «auto»). Si potrebbe considerare `strict` anche per gli host di `Panel.base`/`DL_BASE`
     o generare un `domain-config` senza chiaro per quei domini alla compilazione.
  9. Non compilato con Gradle: media3 (`DataSpec.withUri`, `spec.uri`) e Glide non sono sul classpath di kotlinc. Con kotlinc +
     android.jar su tutto `app/src/main` gli errori sono gli stessi di prima delle correzioni (solo librerie assenti, 1110).
  10. `CONTRATTO-STATO.md` (fuori da questa copia) è ancora da aggiornare con `httpsOnly` (e `allowHttp` che non decide più niente).

## «Aggiornamenti app» decisi dal titolare (6 dicembre 2026, sera) — commit locale sul ramo `sicurezza`, nessun push
Decisione del titolare: da oggi è LUI a decidere, dispositivo per dispositivo o di massa, chi riceve un aggiornamento. Contratto app ↔ pannello
in `scratchpad/CONTRATTO-UPD.md`; il lato pannello in `scratchpad/cf-gate/` (`NOTE.md` lì). Percorso `app/src/main/java/com/kairos/xc/`.
- **`UpdGate.kt` (nuovo, logica pura)**: `norm` (sconosciuto/vuoto = `auto`), `fromRegister` (assente = `auto`), `fromBeat` (assente = resta),
  `autoCheck`/`manualCheck` (solo `auto`), `panelCheck` (`auto` e `ask`), `canOffer` (non `block`), `dropPending` (verso `block`),
  `settingsHint`, testi `MANAGED` = «Aggiornamenti gestiti dal fornitore», `BLOCKED_INFO`.
- `Store.kt`: `updMode` (chiave `updMode`, di serie `auto`), sotto `updSeen`.
- `Panel.kt`: `State.updMode` (campo `updMode` del register, vuoto se manca) e in `register()` `Updater.setMode(UpdGate.fromRegister(s.updMode))`
  subito dopo `NetPolicy.allowHttp`.
- `Pulse.kt` `handle()`: il campo `um` del battito si legge PRIMA di `Remote.onBeat` (così `upd` e il comando «update» dello stesso battito
  trovano già il valore giusto); assente = nessun cambio.
- `Updater.kt`: `setMode()` + `forget()` (verso «Bloccati»: `pending`/`ready` via, `Store.saveUpd(0…)`, `Quiet.cancel()`, finestre chiuse, il
  contenuto che aspettava parte); `restore()` dimentica la versione salvata con `block`; `maybeCheck()` solo con `auto`; `fromPanel()` rifiuta
  con `block` (`done(false, BLOCKED_INFO)`), con `ask` è il via; `checkNow()` dalle Impostazioni solo con `auto` (altrimenti toast `MANAGED`),
  da soli solo con `auto`; `must()`/`offer()`/`now()` fermi con `block`.
- `SettingsActivity.kt` riga «Aggiornamenti dell'app»: con `block`/`ask` e niente in attesa si legge «Versione installata X · Aggiornamenti
  gestiti dal fornitore» e il tocco dice lo stesso; una versione già arrivata col via si installa come sempre. `HomeActivity.kt` `update()`:
  il controllo dell'app parte solo con `auto` (il cliente ha chiesto le liste: niente avvisi).
- Prove: `app/src/test/java/com/kairos/xc/UpdGateTest.kt` (6 prove) nel banco «rete» JVM (kotlinc + JUnit 4 di Android Studio, senza Gradle):
  **50 verdi / 0 rosse** (`scratchpad/upd-gate-work/jvm-rete.log`). kotlinc + `android.jar` su tutto `app/src/main`: 1104 → 1105 errori, l'unico
  in più è `BuildConfig` (generato da Gradle, assente) sulla riga nuova di `SettingsActivity.kt`; nessun riferimento interno rotto.
- Compatibilità: 3.4.59 con pannello nuovo = ignora i campi (ma controlla da sola il file degli aggiornamenti: il blocco vero vale dalla 3.5.0);
  3.5.0 con pannello vecchio = campo assente = `auto`, come oggi. Lingua: l'app è solo in italiano (nessun `strings.xml` tradotto), quindi
  niente testi EN da aggiungere.
- Non fatto: Gradle sempre assente, niente APK, non provato su TV.

## Integrazione: cosa ho unito e come (file:riga nella copia unita)
- Conflitti risolti a mano in 3 punti di `app/src/main/java/com/kairos/xc/PlayerActivity.kt` e 1 di `VlcActivity.kt`:
  - `onPlayerError` (~649-675): PRIMA il «nome non risolto» del lettore (evento `dns`, `DnsShield.noteFail`, versione del lettore),
    POI il blocco del chiaro (`NetPolicy.cleartextError` → un tentativo https, poi `NetPolicy.CLEAR_MSG`); indirizzo corrente da `curUrl()`.
  - `tune()` (~1570) e `startVod()` (~1745): misura dell'attesa `w0` del lettore + VPN fail-closed della rete
    (`if (!Vpns.awaitForced()) { … VpnGate.BLOCKED_MSG … vpnRetryR 5 s; return@bg }`), nell'ordine: `w0`, VPN, `Panel.stream`, `waited`.
  - `VlcActivity.play()` (~314-318): controllo `NetPolicy.isClear/clearPossible` della rete + azzeramento `errTries`/`giveUps` del lettore.
- Gancio chiesto dal lettore: `Portals.cleartextOk` ora vale `{ NetPolicy.allowHttp }` (`Portals.kt:21-26`). Con `allowHttp=false`
  (di serie) `Portals.origin` passa già da `Playlist.fixUrl` → `NetPolicy.fix`, quindi i server arrivano a `PortalCands.complete`
  già in https; con `allowHttp=true` restano http:8080 e il gemello https:443 si aggiunge in coda.
- `Pulse.kt` unito senza conflitti: `Panel.rekey()` e `Portals.probe` (rete) + `Telemetry.flush()` e `EngineReg.silence()` (lettore).
- `CHANGELOG.md`: voce 3.5.0 con anche la parte «lettore».

## Nomi e significati controllati fra app e Kairos Control (worker.js in `scratchpad/cf-src`)
| Campo | App | Worker | Esito |
|---|---|---|---|
| `allowHttp` (stato register, 1º livello) | `State.parse` `j.optBoolean("allowHttp", false)` → `NetPolicy.allowHttp` | `allowHttp: eff.rc['net.http'] === 'allow'` (15702), voce RC `net.http` deny/allow (13332) | uguali, default «solo https» |
| `vpn.strict` (dentro `vpn`) | `vpn.optBoolean("strict", true)` → `VpnGate.strict(mode, strict)` | `strict: eff.rc['vpn.strict'] !== 'off'` (15721), voce RC `vpn.strict` on/off (13333) | uguali, default rigido |
| `sdns` | `Remote.sdns = str("sdns") == "on"` | voce RC `sdns` on/off, `NEW_DEV_RC = { sdns: 'on', dnsMode: 'auto' }` (6577) | uguali |
| `mode` della playlist | `Playlist.mode` main/alt/rot/auto → `Portals.host` | `portalsOf` con `dnsMode='auto'` forza la scelta automatica (7860-7881) | uguali |
| rekey | `POST /api/player/rekey {code, secret, newSecret, ver}`; `Rekey.outcome`: 2xx ok → nuovo; 401/403 → tiene il vecchio; 400/404/405/501 → domani; 0/429/5xx → 1 h | `playerRekey` 15589-15616: regex `^[A-Za-z0-9_-]{32,100}$` (i segreti dell'app sono Base64 URL-safe da 43 caratteri, vecchio e nuovo), `{ok:true}` / `{ok:true,already:true}` / 400 / 403 / 429 / 503 | coincidono con `CONTRATTO-REKEY.md` |
| feed `xc.json` | `UpdFeed.sha` legge `sha256` (hex 64, anche `sha256:`), `size` facoltativo, `mirrors` solo con impronta | `feedClean`/`xcFeed` 665-698 passano `sha256`/`size` dalla CI | coincidono con `CONTRATTO-FEED.md` |
Unica sbavatura trovata: il testo della voce `vpn.strict` nel pannello diceva «dopo 6 secondi»; l'app 3.5 aspetta 8 s (`VpnGate.WAIT_MS`).
Corretto il testo in `cf-src/cloudflare/src/worker.js:13333` («pochi secondi (6 fino alla 3.4, 8 dalla 3.5)»); nessuna prova lo controlla.

## Prove fatte sull'albero unito (6 dicembre 2026)
- Gradle NON c'è su questo Mac (niente `gradle`, niente `gradlew` nel repository, niente `~/.gradle`): `:app:testDebugUnitTest` e
  `:app:assembleDebug` NON eseguiti, APK NON compilato. Java c'è: `/Applications/Android Studio.app/Contents/jbr/Contents/Home`.
- Banco «rete» (kotlinc + JUnit 4, `scratchpad/kt-prova/Runner.kt`, classi in `kt-prova/out-integ`): **44 verdi, 0 rosse**.
- Banco «lettore» (`scratchpad/xc-lettore-prove/prove-integ.sh`, stesso script del collega puntato su `xc-src`): **OK (57 tests)**.
- Compilazione di TUTTO `app/src/main/java/com/kairos/xc/*.kt` con kotlinc + `android.jar` (SDK 36) in `scratchpad/tutto-integ/log.txt`:
  1101 errori, TUTTI riferimenti alle librerie assenti (R, BuildConfig, media3, RecyclerView, Glide, libvlc, WireGuard) e i loro
  effetti a catena, identici per tipo e numero al registro di base del collega (`xc-lettore-prove/tutto/log.txt`); nessun riferimento
  interno all'app irrisolto (NetPolicy, VpnGate, FixLadder, FmtPref, Telemetry, EventQueue, StartGuard, EngineReg, PortalCands, IspWhy…).
  Non sostituisce la compilazione vera: la CI (`gradle testReleaseUnitTest assembleRelease`) va lanciata su un ramo di prova, MAI su main.
- Kairos Control: `npm test` → 1001 verdi, 4 rosse pre-esistenti d'ambiente (script del deploy, `stat` GNU), come prima.
  Motore: 141 verdi, 2 rosse note («HLS parallele», «kick e disable … blocco ISP»).

## Correzioni dopo le due revisioni (integratore, 6 dicembre 2026, sera)
Copia di sicurezza PRIMA delle correzioni: `/private/tmp/claude-501/s/927703171041/scratchpad/prima-corr-1/` (xc-src, cf-src, STATO-XC.md,
build-yml-proposta.yml). Testo preso dalle patch dei revisori (`rev-sicurezza-1/correzioni.patch`, `rev-funzione-1/correzioni.diff`),
riletto riga per riga nel codice unito. Percorsi relativi a `app/src/main/java/com/kairos/xc/` salvo dove scritto.

| # | Difetto (revisore) | Correzione | Dove |
|---|---|---|---|
| 1 | CI non passava `KAIROS_SERVER_URL_OLD` e `KAIROS_PANEL_HOSTS` a Gradle (entrambi i revisori) | due righe `env` nel passo «Prove e compilazione APK» | `.github/workflows/build.yml:74-75`; `scratchpad/build-yml-proposta.yml:98-99` |
| 2 | VLC apriva il flusso senza aspettare la VPN rigida (sicurezza) | `play()` → `bg { Vpns.awaitForced() … ui { open() } }`; l'apertura libVLC è in `open(value, position)` | `VlcActivity.kt:321-328` (play), `:344-354` (open) |
| 3 | VPN rigida caduta a visione partita non fermava nessun lettore (sicurezza) | `checkVpn()` nel tick di VLC (`vpnHalted` una volta per apertura; `open()` lo azzera e toglie il `retryR` rimasto in coda) e nel `tickR` di ExoPlayer (`p.stop()` se non già IDLE, `showMsg(VpnGate.BLOCKED_MSG)`, `vpnRetryR` 5 s) | `VlcActivity.kt:75`, `:332-342`; `PlayerActivity.kt:348`, `:1891-1899` |
| 4 | Loghi/locandine `http://…:8080` bloccati dal sistema → Home senza immagini (sicurezza) | `loadNow(v, NetPolicy.fix(url), …)` | `Img.kt:97-99` |
| 5 | Guasto passeggero del portachiavi all'avvio → segreto rigenerato → TV `locked` per sempre (funzione) | `Vault.usable()` (chiave dei dati disponibile); in `Store.init` `newIdentity` e `prepareRekey` solo se `vaultOk` (installazione nuova senza codice: identità comunque) | `Vault.kt:51-53`, `Store.kt:19-26` |
| 6 | Motore: `backup_restore` perdeva `settings.public_http` → porta 8080 riaperta al riavvio (sicurezza) | `replaceAll` tiene il valore in memoria; prova nuova; README: solo il MAIN, LB uno per uno | `cf-src/motore/motore.js:584-586`, `motore/test/porta-chiaro-ripristino.test.js`, `motore/README.md:52-56` |

Da dire al titolare (in `STATO-XC.md`, capitolo 1): reinstallazione/«Svuota dati» → `locked`; finestra di rischio del rekey; «Chiudi la porta
8080» solo MAIN; feed senza `sha256` ancora accettato.

### Prove rifatte dopo le correzioni (script e registri in `scratchpad/corr-1-prove/`)
- Gradle NON c'è sul Mac (`gradle`, `gradlew`, `~/.gradle` assenti; `JAVA_HOME` vuoto, `/usr/libexec/java_home` non trova nulla); Java c'è
  (`/Applications/Android Studio.app/Contents/jbr`), SDK in `~/Library/Android/sdk` (android-37.0). Quindi `:app:testDebugUnitTest` e
  `:app:assembleDebug` NON eseguiti, APK NON compilato. La CI su un ramo di prova (mai `main`) resta obbligatoria.
- Compilazione di tutto `app/src/main` con kotlinc + `android.jar` (`kt-tutto.sh`): albero PRIMA delle correzioni **1099** errori
  (`kt-all-base.log`), albero corretto **1103** (`kt-all-mod.log`). I 4 in più sono tutti sulle righe nuove e sono solo riferimenti alle
  librerie assenti (`Player` +1, `playbackState` +1, `stop` +2 di ExoPlayer/libVLC); l'insieme dei messaggi, tolti i numeri di riga, è
  altrimenti identico (`base-msgs.txt` / `mod-msgs.txt`). `Img.kt`, `Store.kt`, `Vault.kt`: stesso numero di errori di prima. Nessun
  riferimento interno irrisolto. (I revisori contavano 1101/1105 con un conteggio leggermente diverso: la differenza +4 è la stessa.)
- Banco «rete» (`jvm-rete.sh`, kotlinc + JUnit 4): **44 verdi, 0 rosse**. Banco «lettore» (`xc-lettore-prove/prove-integ.sh`): **OK (57 tests)**.
- `build.yml` e `build-yml-proposta.yml`: YAML valido (ruby), il passo «Prove e compilazione APK» legge 10 variabili, comprese
  `KAIROS_SERVER_URL_OLD` e `KAIROS_PANEL_HOSTS`.
- Kairos Control `npm test`: **1001 verdi, 4 rosse pre-esistenti d'ambiente** (2 «script del deploy», 2 «aggiornamento Ponte»), le stesse di prima.
- Motore `node --test --test-concurrency=2 motore/test/`: **142 verdi, 2 rosse note** («HLS parallele», «kick e disable … blocco ISP»),
  4 saltate; la prova nuova `porta-chiaro-ripristino` è verde. Sulla copia PRIMA della correzione (`prima-corr-1/cf-src`) la stessa prova
  è rossa («dopo il ripristino la porta deve risultare ancora chiusa: true !== false»). `node --check motore.js` ok.
- Privacy: `git grep -i` sui file tracciati con il vecchio dominio del pannello, il nome dell'account GitHub del titolare e `workers.dev`
  → nulla (le parole cercate non si scrivono qui: anche questo file è nel repository).
- Non provato: su una TV vera (staccare la VPN a visione partita: il lettore deve fermarsi con «Connessione protetta non disponibile ·
  riprovo…» e ripartire da solo); compilazione Gradle.

## Correzioni dopo le revisioni n. 2 (integratore, 6 dicembre 2026, notte) — commit locale sul ramo `sicurezza`, nessun push
Percorso `app/src/main/java/com/kairos/xc/`. Copia PRIMA di queste correzioni: `scratchpad/prima-corr-2/`; registri: `scratchpad/corr-2-prove/`.
- **VPN «sempre attiva» rigida davvero fail-closed verso il server della linea** (revisione sicurezza n. 2, difetto 3). Prima, con la VPN giù,
  erano fermi liste e flussi ma uscivano fuori dal tunnel la guida xmltv (con utente e password), loghi/locandine e la sonda ISP.
  `Vpn.kt:147` `Vpns.gateClosed() = strict() && KxVpn.state != "on"`; `Epg.kt:336` primo ramo di `deferMs()` → 20 s con la VPN giù (la guida
  aspetta come le liste); `IspProbe.kt:63` `check()` esce subito; `Img.kt:114-122` Glide `onlyRetrieveFromCache(true)` sulla richiesta
  principale E su quella di riserva (`err`, l'indirizzo originale: senza, con la misura piccola assente dalla cache Glide sarebbe andato in
  rete per l'originale — aggiunta dell'integratore rispetto alla proposta del revisore).
- **Film che ripartiva dal punto di partenza dopo la VPN caduta** (revisione funzione n. 2, difetto 1): `PlayerActivity.kt:1895-1897`
  `checkVpn()` aggiorna `startPos` con `maxOf(p.currentPosition, lastGoodPos)` prima di fermare il lettore, così `vpnRetryR → startVod()`
  riparte dal punto in cui si era (come fa `onStop`).
- **Privacy** (revisione sicurezza n. 2, difetto 4): la riga della privacy qui sopra non contiene più i nomi cercati (questo file è tracciato).
- Prove (`scratchpad/corr-2-prove/`): banco «rete» 44 verdi / 0 rosse; banco «lettore» OK (57 tests; stub `Vpns.gateClosed()=false` nel banco,
  perché `IspProbe.kt` ora lo chiama); kotlinc + `android.jar` su tutto `app/src/main`: 1103 errori prima → 1104 dopo, l'unico in più è
  `currentPosition` (ExoPlayer assente) sulla riga nuova; insieme dei messaggi altrimenti identico (`base-msgs.txt` / `mod-msgs.txt`).
  Gradle sempre assente: le righe Kotlin NON sono compilate davvero (`onlyRetrieveFromCache` è API Glide 4 di `RequestBuilder`): CI su un
  ramo di prova prima di unire.
- Non corretto (solo documentato in `STATO-XC.md`): VLC e il chiaro dentro il flusso (libVLC non è fermato dal sistema: redirect https→http o
  segmenti http in una playlist https passano finché la 8080 del MAIN è aperta); `Store.kt:124` indirizzo del pannello salvato non
  ricontrollato (teorico); VLC due attese VPN sovrapposte in `play()`/`checkVpn()` (solo estetico, un attimo di nero).

# ============================================================================
# A) Note del lavoro «rete e sicurezza» (come lasciate dal collega)
# ============================================================================

# NOTE — App XC · rete e sicurezza (ramo `sicurezza`, verso la 3.5.0)

Lavoro SOLO in locale su questa copia (`/private/tmp/claude-501/s/927703171041/scratchpad/xc-src`). Nessun push, `versione.txt`
non toccato (3.4.59). Commit locali piccoli sul ramo `sicurezza`. Tutti i percorsi sotto sono relativi a
`app/src/main/java/com/kairos/xc/` salvo dove scritto.

## Stato
| Punto | Stato | Dove |
|---|---|---|
| A · niente chiaro | fatto | `res/xml/network_security_config.xml:8`, `AndroidManifest.xml:43`, `NetPolicy.kt` (nuovo), `Panel.kt` `Playlist.fixUrl` (→ `NetPolicy.fix`), `State.allowHttp` + `State.parse`, `Http.kt:23-27` (rifiuto http e redirect https→http), `Players.kt:93`, `PlayerActivity.kt` `Play.liveUrls/movieUrl/vod/resume` e `onPlayerError` (messaggio chiaro + un tentativo https), `VlcActivity.kt` `play()`, `Epg.kt:48` e `sourceUrls` |
| B · nome anonimo | fatto | `Ua.kt` (nuovo), `Http.kt` `UA` / `UA_PANEL` / parametro `ua`, `Panel.post` (solo lì `UA_PANEL`), `SpeedTest.kt:96`, `Remote.streamUa` vale anche per `Http.open`; `register` manda anche `ver` |
| C · segreto vero | fatto lato app | `Store.kt` `init/newIdentity/secret/rekey*`, `Rekey.kt` (nuovo), `Panel.rekey`, chiamata in `Pulse.refresh`; contratto in `/private/tmp/claude-501/s/927703171041/scratchpad/CONTRATTO-REKEY.md` (il collega di Kairos Control implementa la rotta) |
| D · VPN fail-closed | fatto | `VpnGate.kt` (nuovo), `Vpn.kt` `awaitForced(): Boolean`, `restart/fallen/retryR`, `apply` (stato REALE a `DnsShield.sync`, `DnsShield.stop()` prima della WireGuard), `onStateChange DOWN → Vpns.fallen()`; chiamanti: `Sync.kt` `run()`+`markFailed` (riprova 20 s, `vpnWaiting`), `PlayerActivity.kt` `tune()`/`startVod()` (`vpnRetryR` 5 s), `LiveActivity.kt` anteprima, `Remote.kt` speed test, `HomeActivity.kt` `showSync`; `vpn.strict=false` = comportamento di prima |
| E · DNS cifrato | fatto | `PlayerActivity.onPlayerError` → `DnsShield.noteFail`; `DnsShield.report("on")` → `Sync.force(quiet)`; `Pulse.applyState` → `Portals.probe` su thread `net` fuori visione |
| F · aggiornamenti sicuri | fatto lato app | `UpdFeed.kt` `sha/hex/shaOk/mirrorsOk`, `Panel.updFeed`, `Updater.kt` `Upd.sha`, `sha256(File)`, `fetchOne`, `staged`, `ApkCheck.verify` (certificati non leggibili = errore), `Store.updSha`; `.github/workflows/build.yml` scrive `sha256` e `size`; contratto `CONTRATTO-FEED.md` |
| G · pannello spostabile | fatto | `PanelHosts.kt` (nuovo), `Panel.register` (`serverUrl` solo se `PanelHosts.allowed`), `app/build.gradle.kts` `KAIROS_PANEL_HOSTS` → `BuildConfig.PANEL_HOSTS` |
| Privacy nel codice | fatto | `app/build.gradle.kts:8-20`: default neutro `https://api.store-k.download` (dominio «per le app» del Worker, APP_HOSTS), `KAIROS_SERVER_URL_OLD` (riserva per le TV installate, `Panel.fallbacks`), nessun nome di persona; `README.md` link senza utente |
| README / CHANGELOG | fatto | `README.md` (VLC c'è, APK ~45 MB, aggiornamenti dal dominio dei download, variabili), `CHANGELOG.md` voce 3.5.0 |
| Prove JVM | 44 verdi | `NetPolicyTest`, `UaTest`, `PanelHostsTest`, `FeedShaTest`, `RekeyTest`, `VpnGateTest` (nuove) + `UpdFeedTest` |

## Come l'ho provato (su questo Mac non c'è Gradle)
- Java: `/Applications/Android Studio.app/Contents/jbr/Contents/Home` (OpenJDK 25). Nel repository NON c'è `gradlew`, sul Mac non c'è
  `gradle` né `~/.gradle`: `:app:testDebugUnitTest` e `:app:assembleDebug` NON sono stati eseguiti (avrebbero richiesto di
  scaricare Gradle e le librerie). L'APK NON è stato compilato.
- Fatto invece: compilazione con il `kotlinc` di Android Studio (2.4.0) dei file puri (`NetPolicy`, `Ua`, `PanelHosts`, `Rekey`,
  `VpnGate`, `UpdFeed`) e delle 7 classi di prova, ed esecuzione con un mini-runner JUnit 4 (`scratchpad/kt-prova/Runner.kt`):
  **44 prove verdi, 0 rosse**. Comando: vedi «Ripetere le prove» sotto.
- I file che toccano Android (`Panel`, `Store`, `Http`, `Vpn`, `Updater`, `PlayerActivity`, `Sync`, …) sono stati solo riletti con
  attenzione dopo ogni modifica: la compilazione vera la farà la CI (`gradle testReleaseUnitTest assembleRelease`).

### Ripetere le prove
```
cd /private/tmp/claude-501/s/927703171041/scratchpad
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"; export PATH="$JAVA_HOME/bin:$PATH"
KC="/Applications/Android Studio.app/Contents/plugins/Kotlin/kotlinc"; JUNIT="/Applications/Android Studio.app/Contents/lib/junit4.jar"
SRC=xc-src/app/src/main/java/com/kairos/xc; TST=xc-src/app/src/test/java/com/kairos/xc
"$KC/bin/kotlinc" -cp "$JUNIT" -d kt-prova/out -jvm-target 17 $SRC/NetPolicy.kt $SRC/Ua.kt $SRC/PanelHosts.kt $SRC/Rekey.kt $SRC/VpnGate.kt $SRC/UpdFeed.kt \
  $TST/NetPolicyTest.kt $TST/UaTest.kt $TST/PanelHostsTest.kt $TST/FeedShaTest.kt $TST/RekeyTest.kt $TST/VpnGateTest.kt $TST/UpdFeedTest.kt kt-prova/Runner.kt
java -cp "kt-prova/out:$JUNIT:$KC/lib/kotlin-stdlib.jar" RunnerKt com.kairos.xc.NetPolicyTest com.kairos.xc.UaTest com.kairos.xc.PanelHostsTest \
  com.kairos.xc.FeedShaTest com.kairos.xc.RekeyTest com.kairos.xc.VpnGateTest com.kairos.xc.UpdFeedTest
```

## Decisioni prese (e perché)
- (Le due voci qui sotto sono superate dal 6 dicembre 2026, sera: vedi «https quando il server lo ha» in cima.)
- **allowHttp = solo messaggio chiaro.** Il file di sicurezza della rete si legge all'installazione: nessun «domain-config» a
  runtime. Con `allowHttp` l'indirizzo http resta e, dove il sistema blocca (Android 6+), il cliente legge la frase chiara; su
  Android 5.1 (Fire TV gen 1-2) il chiaro passa davvero perché lì il sistema non lo blocca (`NetPolicy.clearPossible`).
- **Upgrade automatico (proposta I)**: senza `allowHttp`, `http://host:8080` diventa `https://host` PRIMA di provare (non dopo
  un errore): così non si manda mai in rete niente in chiaro. La porta si toglie solo se è una porta tipica del chiaro
  (80, 8080, 8000, 8880, 2082, 2086, 25461); `:8443` resta.
- **UA verso il pannello resta `KairosXC/…`**: il pannello riconosce l'app dallo User-Agent (`worker.js` `appFrom`, riga 15316);
  `register` manda ora anche `ver`. Verso tutto il resto: browser generico o `o.ua`.
- **Default del pannello**: `https://api.store-k.download` è il dominio «per le app» già previsto dal Worker (`APP_HOSTS`,
  4 dicembre 2026). NON ho verificato che il DNS di quel nome sia già attivo: prima di compilare, impostare `KAIROS_SERVER_URL`
  con l'indirizzo vero e `KAIROS_SERVER_URL_OLD` con quello attuale (workers.dev), così le TV installate che non hanno mai
  ricevuto `serverUrl` ricadono su di lui (`Panel.fallbacks`). Allowlist G: `KAIROS_PANEL_HOSTS` + i domini di quelle due variabili.
- **Allowlist solo per i NUOVI serverUrl**: un indirizzo già salvato nelle preferenze (`Store.server`) resta valido come oggi,
  per non far cadere le TV se la variabile fosse incompleta.
- **VPN fail-closed anche all'avvio senza pannello**: la configurazione VPN non è in cache (scelta di sicurezza di prima), quindi
  con `force` e pannello irraggiungibile le TV restano su «Connessione protetta non disponibile · riprovo…» finché il pannello
  risponde. Prima partivano in chiaro. Il pannello può mettere `vpn.strict=false`.
- **DnsShield con VPN**: lo scudo DNS si spegne prima di accendere la WireGuard (un solo VpnService per volta) e riceve «VPN su»
  solo se lo stato reale è `on`/`connecting`.

## Limiti e rischi noti (da dire al titolare)
1. **Segreto nella cassaforte**: se il portachiavi Android perde la chiave (azzeramento del sistema), o l'app viene reinstallata
   DOPO che il cambio del segreto è già avvenuto, il segreto casuale è perso: l'app prova quello di una volta (`Identity.legacySecret`)
   ma il pannello ha già quello casuale e non accetta un secondo cambio → `locked` finché il titolare non scollega la TV. Serve in
   Kairos Control un «Ricollega TV» (azzera `secret_hash` e `rekey_t`). Una TV reinstallata PRIMA del cambio invece si ricollega da
   sola (6 dicembre 2026, sera). Dettagli in `CONTRATTO-REKEY.md`.
2. **Dipendenze dal pannello**: senza la rotta `/api/player/rekey` le TV restano col segreto vecchio (funzionano, riprovano ogni
   giorno). Senza `sha256` nel feed gli aggiornamenti funzionano ma i «mirrors» non si ricordano più.
3. **Linee che non rispondono in https**: (dal 6 dicembre 2026, sera, vale solo per i clienti in «Solo https») con «solo https» quelle liste non si caricano (errore di rete, non il messaggio del chiaro,
   perché l'app ha già cambiato l'indirizzo). Il titolare deve pubblicare `https://` (Caddy 443) prima del rollout, come deciso.
4. **Guida di riserva n. 2**: dal 6 dicembre 2026 (sera) di nuovo in http, in «auto» prova prima https; con «solo https» si salta se il sito non ha https valido.
5. **VLC e redirect**: libVLC fa la rete da sé: i redirect https→http dentro VLC non li posso vietare; l'app gli dà solo indirizzi
   https e rifiuta quelli http (`VlcActivity.play`).
6. **Non compilato con Gradle** (vedi sopra): possibili errori di compilazione nei file Android non coperti dalle prove pure; la CI
   li mostrerebbe al primo push su un ramo di prova (mai su main).
7. `Updater`: un file degli aggiornamenti vecchio (senza `sha256`) passa ancora, per compatibilità; quando il feed avrà sempre
   l'impronta si può rendere obbligatoria (`UpdFeed.shaOk`: una riga).

## File contratto per i colleghi (fuori dal repository)
- `/private/tmp/claude-501/s/927703171041/scratchpad/CONTRATTO-REKEY.md`
- `/private/tmp/claude-501/s/927703171041/scratchpad/CONTRATTO-FEED.md`
- `/private/tmp/claude-501/s/927703171041/scratchpad/CONTRATTO-STATO.md` (campi `allowHttp`, `vpn.strict`, opzione «solo https»)

# ============================================================================
# B) Note del lavoro «lettore e cambio server» (come lasciate dal collega; i «ganci per il collega» sono stati fatti, vedi sopra)
# ============================================================================

# APP XC · lettore e cambio server — note di lavoro (6 dicembre 2026)

Copia di lavoro: `/private/tmp/claude-501/s/927703171041/scratchpad/xc-lettore`, ramo locale `sicurezza` (da `main` = 3.4.59, commit 2915fa5).
Nessun push (l'URL di push del remoto è stato disabilitato apposta: `git remote -v`). `versione.txt` NON toccato.
Il collega che fa Panel/Http/Store/Vpn/DnsShield trova in fondo le due righe di aggancio che lo riguardano.

## Stato

Fatto in locale, con prove JVM verdi (57 prove, vedi «Prove»). NON compilato l'APK: sul Mac non c'è Gradle (né `gradlew` nel
repository, né `~/.gradle`), quindi `:app:assembleDebug` e `:app:testDebugUnitTest` non si sono potuti lanciare. Verifica fatta:
kotlinc di Android Studio su tutto `app/src/main` con `android.jar`: sulle righe nuove o cambiate restano SOLO i riferimenti alle
librerie assenti (media3, libvlc, androidx, R); tutti i riferimenti interni all'app (Db, K, Store, Remote, Line, Pulse, Panel…) si
risolvono. Serve una compilazione vera (CI o un Mac con Gradle) prima di qualunque pubblicazione.

## Cosa è cambiato (file:riga nella copia)

### 1) Scala dei rimedi → `FixLadder.kt` (nuovo, regole pure) + `PlayerActivity.kt`
- `FixLadder.ladder` (FixLadder.kt:36-80): errore di rete pura (codici ExoPlayer 2000/2001/2002/2007, nome non risolto) o
  «avvio lento» ⇒ «server» al 1º o 2º posto, anche in modalità semplice. Risposte HTTP, decoder, immagine ferma: scala di prima.
- `FixLadder.serverAllowed` (:88-93): il Wi-Fi debole (RSSI -120..-76) ferma il cambio server solo per i problemi di banda.
- `FixLadder.vlcAllowed` (:96): VLC mai per un errore di rete pura.
- PlayerActivity: `recover()` ha i parametri `net`/`connect` e usa `FixLadder.ladder` (PlayerActivity.kt, cerca «FixLadder.ladder»);
  prima di VLC chiama `IspProbe.check` e VLC solo se `FixLadder.vlcAllowed` (cerca «vlcAllowed»); `applyFix("server")` usa
  `FixLadder.serverAllowed` (cerca «serverAllowed»); `onPlayerError` passa `net`/`connect` dai codici (cerca «FixLadder.netCode»).
- Tempi: errore di connessione ⇒ server subito dopo il timeout di 8 s; canale che non parte ⇒ StartGuard a 12 s ⇒ server (vedi 6).

### 2) Candidato https:443 → `PortalCands.kt` (nuovo) + `Portals.kt`
- `PortalCands.complete` (PortalCands.kt:52-57): dopo i server del pannello, il gemello `https://host` di ogni `http://host:8080`;
  con `cleartextOk = false` restano SOLO gli https (gemelli di tutti gli http + quelli già https).
- `Portals.cands` (Portals.kt:24-33) delega a `PortalCands.complete(given(p), cleartextOk())`; `Portals.given` = solo quelli del pannello.
- `Portals.hostKey` ora distingue lo schema (Portals.kt:14-15): `http://x:8080` e `https://x` sono due server diversi.
- Effetto collaterale da sapere: con un solo server http:8080 dal pannello, `Portals.cands(p).size` passa da 1 a 2 (RotBadge, PortalReach
  lo vedono come «con riserva»). `Store.portalKey` (non toccato) toglie lo schema: un `http://x` (porta 80) segnato giù segnerebbe giù
  anche `https://x`; il gemello si crea solo per la porta 8080 (chiave `x:8080` ≠ `x`), quindi oggi non succede.

### 3) VLC → `VlcActivity.kt` (riscritto)
- `root.keepScreenOn = true` (VlcActivity.kt:95).
- `fail()` (:262-290): errore, flusso chiuso, timer ⇒ stesso indirizzo dopo 2-3-4 s (3 volte); poi, se si è arrivati da ExoPlayer
  (`extra fromExo`), `setResult(RESULT_FAILED)` e PlayerActivity riprova ogni 30 s (PlayerActivity `onActivityResult` + `onStart`,
  cerca «vlcFailed»); altrimenti «Riprovo tra poco» ogni 30 s, massimo 10.
- `checkTimers()` (:253-259): Buffering > 12 s a visione partita, Opening > 20 s ⇒ come un errore.
- Eventi al pannello anche da VLC (`vev`, :293-303, motore «vlc»); `Pulse.stats` con `buffers` ed `errors`.
- `Stoppable` + `EngineReg.add/remove` (:120, :219).

### 4) TS/HLS → `FmtPref.kt` (nuovo) + `PlayerActivity.kt`
- Preferenza per CANALE (chiave playlist|canale), salvata solo dopo 30 s di visione senza blocchi (`checkFmtGood`), valida 30 min.
- «Formato già provato» per canale per 10 min (`FmtPref.tried/nextAlt`): `applyFix("alt")` lo segna e non ci torna ⇒ niente ping-pong.
- Tolta la mappa statica `fmtPref` per portale (companion di PlayerActivity); `tune()` usa `FmtPref.startIdx` (cerca «FmtPref.startIdx»).

### 5) Telemetria → `EventQueue.kt`, `Telemetry.kt` (nuovi) + `Pulse.kt` + `PlayerActivity.kt` + `IspProbe.kt`
- Coda unica rotante (ultimi 60), pacchetti da 20 (il worker salva al massimo 20 voci per invio: `items.slice(0, 20)`).
- `Pulse.beat` svuota la coda dopo ogni battito (Pulse.kt, cerca «Telemetry.flush»); anche in `gone()` (app in sfondo);
  `PlayerActivity.tickR` chiama `Telemetry.flushIfStale()` (≥ 60 s).
- Evento «dns» su `UnknownHostException` (`onPlayerError`, cerca «dnsHost»): `err = "dns · nome non risolto · host"`, chiamata a
  `DnsShield.noteFail(host)` (funzione esistente, non modificata) ed evento problem «dns» (il worker lo salva come «error»: ok).
- Attesa prima dell'avvio misurata (`waitMs`: VPN «sempre attiva» + `Panel.stream`) in `stats()` («wait») e negli eventi («wait»).
- `IspProbe.probe` (IspProbe.kt:103-137): TCP connect + GET breve (`/`, UA = `Remote.streamUa()`), TLS se https; classificazione in
  `IspWhy.classify` (IspWhy.kt): nome non risolto / rifiutato / timeout / dati tagliati. La segnalazione «unreach» porta i campi nuovi
  facoltativi `why` e, se il server è http:8080, `p443` (esito della prova sulla 443 dello stesso host). `looksNetwork` accetta anche
  «avvio lento» (il controllo poi decide da solo).

### 6) Dal Player → `StartGuard.kt`, `EngineReg.kt` (copiati, stessa logica, package com.kairos.xc)
- PlayerActivity `checkStartGuard()` (cerca «checkStartGuard»): prima del primo «pronto», a 6 s altro formato (una volta per canale,
  senza riazzerare il conteggio), a 12 s «avvio lento» ⇒ `recover` ⇒ server per primo. Voci pannello `o.startAlt` / `o.startNa`
  (secondi, 0 = mai), lette con `Remote.rc().optInt` (assenti = 6 e 12). `checkStuck` non conta più prima del primo «pronto»
  (prima scattava a 10 s con una scala diversa); `checkStall` a 20 s resta come riserva.
- `EngineReg.silence()` chiamato da `Pulse.foreground(false)` (Pulse.kt, cerca «EngineReg.silence»); PlayerActivity e VlcActivity
  sono `Stoppable`.

## Compatibilità
- Campi nuovi negli eventi/stats (`wait`, `why`, `p443`, `buffers`, `errors`, problem «dns»): facoltativi, i pannelli vecchi li
  ignorano o li mappano («dns» → «error»). Nessun cambio ai percorsi API. Voci pannello nuove (`o.startAlt`, `o.startNa`,
  `Portals.cleartextOk`) hanno un default uguale al comportamento voluto se assenti.
- `Portals.cands` più lungo di prima solo se c'è un `http://…:8080`.

## Righe di aggancio per il collega (Panel/Http/Store/Vpn/DnsShield) — io NON ho toccato quei file
1. Politica «niente chiaro»: una riga dove si decide la politica, es. `Portals.cleartextOk = { Http.cleartextOk() }`
   (Portals.kt:21-22). Finché manca vale `true` (http permesso + gemello https in coda).
2. `DnsShield.noteFail(host)` viene già chiamata dal lettore su UnknownHostException: nessuna modifica richiesta lato DnsShield.
3. Privacy (regola 6, `app/build.gradle.kts:9` con il nome del titolare nel default del pannello): NON fatto da me perché richiede il
   fallback compatibile in Panel.kt/Store.kt (file del collega) oltre al gradle. Da fare insieme a quel lavoro.

## Prove
- Nuove: `FixLadderTest`, `FmtPrefTest`, `EventQueueTest`, `StartGuardTest`, `EngineRegTest`, `PortalCandsTest`; `IspProbeTest`
  esteso (classificazione, «avvio lento», prova 443). Tutte in `app/src/test/java/com/kairos/xc/`.
- Eseguite senza Gradle con kotlinc + junit4.jar di Android Studio e stub minimi (hamcrest, org.json, Panel, Remote):
  `/private/tmp/claude-501/s/927703171041/scratchpad/xc-lettore-prove/prove.sh` → `OK (57 tests)` (comprese StartCushionTest e
  VariantPickTest come controllo del banco di prova). Le altre prove esistenti (XmltvTest, UpdFeedTest…) non girano in questo banco
  perché vogliono org.json/kxml veri: con Gradle in CI girano come prima.
- Non provato su una TV vera. Da verificare in CI: `gradle testReleaseUnitTest assembleRelease` (build.yml) compila tutto.

## Non fatto / da decidere
- `Players.kt` non toccato (nessuna modifica necessaria per i punti 1-6; il connect timeout resta 8 s).
- Telemetria da VLC: solo errori/riaperture/timer, non gli stalli brevi.
- `Net.type()` fresco in `onPlayerError` (difetto 12 dell'analisi): fuori dal mio compito.
