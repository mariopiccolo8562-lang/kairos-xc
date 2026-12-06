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
