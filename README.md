# Kairos XC

App IPTV **nativa** per **Fire TV, Android TV, Google TV e telefoni**, con la **struttura di MirkoTeam** (Home a cerchi, portali, icone in alto e in basso) ma grafica moderna con i **colori del logo** (prugna scuro, arancio → rosa) e **molto più leggera e veloce**.
Pacchetto `com.kairos.xc`: si installa **accanto** a Kairos Pro, Kairos TV e Kairos Lite e usa lo **stesso pannello Kairos** (stesso tipo di codice di attivazione `KX..-....`).

![logo](docs/logo-512.png)

## Perché è più leggera di MirkoTeam

| | MirkoTeam 7.0 | Kairos XC |
|---|---|---|
| Lettori video | 3 (VLC, FFmpeg, ExoPlayer) | 2: ExoPlayer, e VLC (libVLC) come riserva automatica o scelto dal pannello (`o.engLive` / `o.engMovie` / `o.engSeries`) |
| VPN | OpenVPN (librerie native pesanti) | WireGuard dal pannello |
| Dimensione APK | ~97 MB | circa 45 MB (libVLC e WireGuard pesano; senza VLC sarebbe 4-5 MB) |
| Avvio | attese fisse di 2-5 secondi | nessuna attesa: logo immediato, Home già pronta |
| Liste | in memoria | su disco (SQLite), letta solo la parte visibile |

## Apertura istantanea

- **Logo all'istante**: il logo è lo sfondo della finestra, lo disegna Android nel momento in cui si preme l'icona.
- **Home leggerissima**: solo pulsanti e un'immagine di sfondo piccola (960×540), nessuna lista da caricare.
- **Portali**: le liste del portale in uso e di quello usato prima restano sul disco, quindi tornare indietro è immediato.
- **Abbonamento**: si parte con l'ultimo stato salvato, il pannello si ricontrolla in sottofondo.
- **Profilo di avvio** (Baseline Profile): Android compila in anticipo il codice usato all'apertura e nelle liste (Android 7 e successivi).
- Modalità leggera automatica sulle chiavette con poca memoria, nessuna WebView, nessuna animazione.

## Cosa c'è

- **Home come MirkoTeam**: in alto logo Kairos XC, nome del portale in uso e scadenza, **Cerca · VPN · MSG · UPDATE**; al centro **Diretta Live TV · Film On Demand · Serie TV**; in basso **Account · Favorite** e **Settings**.
- **Account = portali**: i portali sono le playlist assegnate al cliente nel pannello (chiamale per esempio `SERVER-1-OTT`, `SERVER-2-ATL`…). Da *Account* il cliente sceglie il portale; l'app ne usa uno alla volta. Se nel pannello il permesso «cambio playlist» è spento, il portale lo decide il fornitore.
- **Live TV** con categorie e guida adesso/dopo: primo OK = anteprima nel riquadro, secondo OK = schermo intero (si può spegnere nelle Impostazioni).
- **Film e Serie TV** come MirkoTeam: categorie a sinistra e locandine a griglia (con Preferiti e «Continua a guardare»), schede, stagioni ed episodi, ricerca, profili (anche bambini).
- Dal pannello: attivazione e scadenza, portali/playlist, cambio DNS, *Disconnetti*, visioni contemporanee, permessi, profili, collegamento di altre TV, messaggi (MSG), VPN, errori. In *Utenti online* la versione compare come `xc …`.
- **Controllo remoto → Comandi**: riavvia, svuota cache e riavvia, aggiorna le liste, apri le impostazioni, aggiorna l'app, speed test (Cloudflare: il risultato torna al pannello), permesso per gli aggiornamenti, reimposta PIN, chiudi. Sono invisibili al cliente: nessun avviso che citi il fornitore o il pannello (dopo «Reimposta PIN» l'app chiede subito un PIN nuovo, come al primo avvio); durante la visione liste, permesso, speed test e scelta del PIN aspettano la chiusura del lettore.
- **Aggiornamenti automatici** dal dominio dei download (`https://store-k.download/get/xc.json`, poi le riserve): niente pannello né GitHub (vedi `UpdFeed.kt`). Dalla 3.5.0 il file porta l'impronta SHA-256 dell'APK e l'app rifiuta un APK diverso (`CONTRATTO-FEED.md`).

## Qualità dell'immagine (versioni dello stesso canale 4K / FHD / HD / SD)

Con la linea buona la qualità non si tocca, **anche sulle chiavette da 1 GB** (regole in `QualityPolicy.kt`, provate in `QualityPolicyTest`):

- **Il canale parte nella versione scelta.** La chiavetta non abbassa la qualità da sola: decide solo che il 4K non serve (le chiavette deboli non lo decodificano; sugli schermi non 4K si parte dal FHD, che sembra uguale). «Qualità video: Massima» tiene il 4K anche sugli schermi 1080p.
- **La linea abbassa la qualità solo con prove recenti:** blocchi su almeno 2 canali nell'ultima mezz'ora (solo in memoria: dopo mezz'ora senza blocchi la qualità torna piena) oppure banda misurata da meno di 2 ore sotto i 4 Mbps (SD solo sotto i 2,5 Mbps). Prima un giudizio valeva 12 ore e una banda vecchia poteva far partire tutto in SD per sempre.
- **Discesa anticipata** solo con un calo vero e costante del buffer verso lo stallo (non per un vuoto del Wi-Fi) e solo sul canale in onda. Dopo 3 blocchi in 90 s i canali dei 10 minuti successivi partono un gradino sotto.
- **Risalita**: dopo 6 minuti senza blocchi si riprova la versione piena per il dispositivo.
- **Chiavette che non reggono il FHD**: se l'immagine va a scatti (con la decodifica hardware) su 2 canali diversi in 7 giorni, i canali partono in HD per 7 giorni, poi si riprova.
- **«Massima»**: la linea non abbassa mai la qualità. **«1080p / 720p / 480p»**: tetto anche sulle versioni del canale. **«Qualità adattiva» spenta dal pannello**: nessun cambio automatico.
- Il dispositivo debole tiene solo i buffer più piccoli (memoria); i flussi HLS a più qualità seguono la linea, non la chiavetta.
- Anteprima nella lista canali: i canali FHD e 4K in HD se la playlist ce l'ha (prima l'SD).

Non ci sono, di proposito: radio, catch up, multischermo, sveglia, registrazioni, guida TV a griglia, speed test nei menu (c'è solo quello chiesto dal pannello). VLC c'è (`VlcActivity`), ma solo come riserva quando ExoPlayer non ce la fa o se il pannello lo impone; l'anteprima nel riquadro della lista canali c'è (primo OK).

## Adulti fuori dalla Home

Voce `adult` del controllo remoto (spunta del pannello «Nascondi gli adulti dalla Home»), uguale in tutte le app Kairos:
- Diversa da `on`, anche assente o vuota: la Home a cerchi non mostra titoli né canali, quindi lì non c'è niente da togliere.
- Negli elenchi (Film, Serie TV, Live TV) le categorie per adulti vanno in fondo, come quelle nascoste, e restano raggiungibili. Ricerca, guida TV e zapping non cambiano; il PIN del controllo genitori resta com'è.
- `on`: tutto come prima, vale solo la lista «Categorie nascoste dalla Home» (`home.hide`). Quella lista vale sempre, in aggiunta al riconoscimento automatico.

Riconoscimento in `AdultFilter.kt` (normalizzazione NFKD e le espressioni del contratto comune: «Adult Swim» resta; in XC serve solo quella delle categorie, perché la Home non ha titoli), regole in `HomeCfg.kt`. Prove: `AdultFilterTest` (i 94 esempi di `src/test/resources/adult-vectors.json`) e `HomeCfgTest`. Ogni categoria si riconosce una volta sola (cache per nome) e solo quando si apre un elenco: nessun peso in più per le chiavette da 1 GB; niente lavoro in più durante la visione.

## Riquadro della qualità nel lettore

Voce `qbox` del controllo remoto, uguale in tutte le app Kairos, per il riquadro in alto a destra dei canali in diretta («FHD · 1080p · 50 fps»: ~6 s all'apertura del canale, ~4 s a ogni cambio di risoluzione e sempre con la barra informazioni):
- `off`: il riquadro non compare mai, come con il permesso «resInd» del cliente bloccato.
- `noq`: il riquadro resta senza la sigla di qualità: «1080p · 50 fps».
- `noq` e `off`: anche l'etichetta in cima alla barra informazioni perde la sigla («LIVE» invece di «FHD · LIVE»; su film e serie sparisce).
- `full`, vuota, assente o qualsiasi altro valore: come prima.

Il permesso «resInd» bloccato lo nasconde sempre. Non cambiano i nomi dei canali, gli avvisi, la qualità adattiva, e i dati mandati al pannello (risoluzione e FPS in «Online ora»). Una voce cambiata durante la visione vale dal prossimo aggiornamento del riquadro. Il lettore VLC non ha questo riquadro (come prima). Regole in `QBox.kt`, prove in `QBoxTest`; nessun peso in più per le chiavette.

## Cuscinetto d'avvio (3.4.49, 30 novembre 2026)
Il titolare: «non risolvi il problema della visione: avere un'app che non dia mai problemi». Nello storico dei blocchi del pannello un cliente aveva un blocco su otto canali diversi in dieci minuti: ogni canale parte con circa un secondo di video già scaricato, e alla prima esitazione del flusso si ferma.

- Il «cuscinetto crescente» che c'era arriva **dopo** il blocco e vale solo per quel canale: al canale successivo si ricominciava da capo.
- Ora la lezione resta (`StartCushion.kt`): se nell'ultima mezz'ora **almeno due canali diversi** si sono bloccati entro un minuto dalla partenza, i canali successivi partono solo quando hanno **3 secondi** di video da parte (5 secondi da quattro canali in su). Attesa massima alla partenza: 4 secondi. Il cliente vede il caricamento un attimo più lungo al posto della rotellina a metà visione.
- Vale solo per chi ha avuto blocchi: per tutti gli altri i canali partono veloci come prima. Dopo mezz'ora senza blocchi, o riaprendo l'app, si torna alla partenza veloce.
- Solo per un canale nuovo (`tune` senza `variant`): i cambi di versione dello stesso canale e le ricariche dei rimedi restano rapidi.
- Con il buffer «Veloce» scelto dal pannello (`p.buffer = fast`) non si fa.
- Limite: non può mostrare un video che non arriva. Copre le esitazioni del flusso più brevi del video messo da parte.
- Prove: `StartCushionTest` (8).

## «Eventi ora» nella Home (3.4.50, 30 novembre 2026)
Il titolare: «aggiungiamo ad xc eventi ora?». XC aveva già la schermata Eventi (icona «EVENTI» in alto, dalla 3.4.33); fra le proposte ha scelto la **riga nella Home**: le partite in corso e le prossime in vista senza entrare.

- **Dov'è**: una riga di solo testo fra i tre cerchi e i pulsanti in basso, con la scritta «EVENTI ORA» e al più **tre** eventi. Prima quelli in corso («● 67'  Inter 2-1 Milan»: minuto in rosso, risultato in mezzo ai nomi), poi i prossimi («21:00  Juventus – Roma»; «mar 18:30» se non è oggi). Sono gli stessi eventi della schermata Eventi, nello stesso ordine del pannello.
- **OK su un evento** = «Dove vederla», la stessa finestra della schermata Eventi (`EventUi.where`). L'icona «EVENTI» resta, per vederli tutti.
- **Quali eventi e come scriverli**: `EventNow.kt` (solo conti, senza Android). In corso, oppure da due ore e mezza fa a 36 ore da adesso.
- **Leggera** (XC gira anche sulle chiavette con poca memoria): niente loghi né immagini. La prima lettura dal pannello parte 2,5 secondi dopo l'apertura della Home e riusa quello letto negli ultimi 5 minuti; poi si rilegge ogni 2 minuti con un evento in corso, ogni 5 altrimenti, **solo con la Home in vista**.
- **Home lasciata accesa**: dopo 15 minuti senza toccare il telecomando non si rilegge più e la riga si nasconde (un minuto fermo sarebbe sbagliato); al primo tasto riparte. Eventi letti da più di 20 minuti non si mostrano.
- **Quando non c'è**: senza eventi (o con gli sport spenti dal pannello), in «Leggerissima», e dove non c'è posto fra i cerchi e i pulsanti in basso (telefoni in orizzontale: lì resta l'icona «EVENTI»).
- Prove: `EventNowTest` (10). Non provata su una TV vera.

## Ricerca per nome e «Ultimi visti» (3.4.51, 30 novembre 2026)

Il titolare: «la xc ha gli ultimi visti? e favoriti, poi fammi la ricerca del nome canale in base alla lista, dopo la ricerca mi fai uscire tutti i canali con quel nome».

- **Ricerca** (la lente): si scrive un nome ed escono **tutti** i canali che lo contengono (fino a 300; prima erano 60), ognuno con la sua cartella sotto il nome. Contano le parole, in qualunque ordine («sky uno» trova «SKY SPORT UNO»); spazi, trattini e punti non contano («moto gp» trova «MotoGP»). Davanti i canali il cui nome comincia con la parola cercata. Sotto la casella il conto: «12 canali · 3 film · 1 serie». Film e serie restano 60 per tipo, anche loro con le parole in qualunque ordine. La regola è in `SearchRule.kt` (prove: `SearchRuleTest`), la lettura dell'archivio in `Db.search`.
- **«Ultimi visti»**: terza cartella fissa nella lista dei canali, dopo «Tutti i canali» e «Preferiti». Dentro ci sono gli ultimi 20 canali guardati a schermo intero, dal più recente, per profilo. Un canale rimasto acceso meno di 15 secondi (zapping) non entra e non sposta gli altri. Non ci finiscono mai i canali per adulti. La regola è in `RecentLive.kt` (prove: `RecentLiveTest`); salva `Store.setLastLive`, legge `Db.live` con la cartella `Db.REC`.
- I **Preferiti** c'erano già (OK tenuto premuto su un canale o su una locandina), e anche «Continua a guardare» per film e serie: non sono cambiati.
- Peso: nessuna tabella nuova e nessuna richiesta in rete. L'elenco degli ultimi visti sono al più 20 chiavi nelle preferenze.

## Lista vuota dal server: i canali non spariscono più (3.4.52, 30 novembre 2026)

Il titolare: «nonostante ci sta la lista, XC e Smarters risultano zero canali, sta succedendo spesso».

- **Il difetto.** Quando il server della linea, in un momento di affanno, rispondeva alla richiesta dei canali con una lista vuota (o con una risposta senza canali dentro), l'app la prendeva per buona: cancellava i canali che aveva, segnava le liste come aggiornate e non riprovava per 12 ore. La linea era a posto ma l'app restava a zero canali, senza avviso. Le liste si riscaricano ogni 12 ore e a ogni cambio di utente o password della linea: ogni volta era un'occasione.
- **Adesso** (regola in `EmptyGuard.kt`, prove `EmptyGuardTest`; la applica `Sync.run`):
  - una risposta vuota si richiede subito una seconda volta, dopo 4 secondi;
  - canali vuoti e prima c'erano: **restano quelli di prima**; in Home compare «Liste non aggiornate» e si riprova dopo mezz'ora;
  - canali vuoti e non ce n'erano: si riprova **da soli** dopo 2, 5, 15 e poi 30 minuti, anche restando fermi sulla Home; film e serie intanto si scaricano;
  - una linea davvero senza canali (solo film) si riconosce dopo 6 risposte vuote di fila: da lì non si insiste più;
  - film o serie vuoti e prima c'erano: restano quelli di prima; alla terza volta di fila si prende per vero.
- **Chi è già rimasto a zero** con una versione vecchia: appena apre la 3.4.52 l'app vede che mancano i canali e li riscarica subito, senza aspettare le 12 ore.
- Le liste M3U avevano già la protezione («la playlist è vuota o non è una M3U valida»).

## Messa in funzione (una volta sola)

1. Crea su GitHub il repository **`kairos-xc`** e carica questi file (può anche essere privato: le app installate scaricano gli aggiornamenti dal dominio dei download, non da GitHub).
2. **Chiave di firma**: in *Settings → Secrets and variables → Actions* crea `ANDROID_KEYSTORE_B64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_PASSWORD`, `ANDROID_KEY_ALIAS`. Puoi riusare gli stessi valori di Kairos TV, oppure crearne di nuovi con *Actions → Prepara segreti → Run workflow*.
   > ⚠️ Se perdi la chiave di firma non potrai più aggiornare l'app sui dispositivi dei clienti.
3. In *Variables*: `KAIROS_SERVER_URL` (indirizzo del pannello per le app: predefinito `https://api.store-k.download`, il dominio «per le app» del Worker; **mettere qui l'indirizzo vero**), `KAIROS_SERVER_URL_OLD` (indirizzi precedenti del pannello, separati da virgola: le TV già installate li provano se quello nuovo non risponde; vuoto di serie), `KAIROS_PANEL_HOSTS` (domini verso cui il pannello può spostare le app con «serverUrl», sottodomini compresi; di serie i domini degli indirizzi qui sopra). Facoltativi: `XC_APP_NAME` (nome sotto l'icona, predefinito «Kairos XC»), `KAIROS_DL_BASE` (indirizzo dei download e degli aggiornamenti; predefinito `https://store-k.download`), `KAIROS_DL_BASE2` (riserva). Nel codice non c'è nessun nome di persona né indirizzo personale: stanno tutti nelle variabili.

## Pubblicare una versione

**Da sola:** cambia il numero in `versione.txt` su `main` (per esempio da `3.4.4` a `3.4.5`). La compilazione di quella modifica crea il tag `v3.4.5` e pubblica la release, senza passare da GitHub. La regola sta in `.github/scripts/versione.sh` (provata a ogni compilazione da `versione_test.sh`): pubblica solo da `main` e solo se la versione è nuova e più alta dell'ultima pubblicata; con un numero non valido, più basso o già pubblicato esce solo l'APK di prova. Le altre modifiche a `main` non pubblicano nulla.

**A mano, come prima:** *Releases → Draft a new release* → tag `v1.0.0` (poi `v1.0.1`, `v1.1.0`…) → *Publish*. Dopo pochi minuti alla release sono allegati `kairos-xc.apk` e `kairos-xc.json`.

- Link fisso per **Downloader** e per lo store: `https://github.com/<utente>/kairos-xc/releases/latest/download/kairos-xc.apk` (o, meglio, il link dello Store sul dominio dei download).
- Le app installate chiedono gli aggiornamenti SOLO a `https://store-k.download/get/xc.json` (indirizzo dei download `DL_BASE` in `app/build.gradle.kts`, variabile `KAIROS_DL_BASE`) e poi alle riserve (`KAIROS_DL_BASE2` e i «mirrors» annunciati dal file, che valgono solo se il file porta l'impronta `sha256`); scaricano l'APK dal link che c'è dentro (se non riesce, dalle basi successive), ne controllano impronta, pacchetto, versione e firma, e propongono l'aggiornamento da sole (Android 12+: si installa da sola all'uscita). Né il pannello né GitHub sono più nella catena degli aggiornamenti (`UpdFeed.kt`, `UpdFeedTest`). Il `kairos-xc.json` della release è la copia da pubblicare sul dominio dei download; dalla 3.5.0 contiene `sha256` e `size` (`CONTRATTO-FEED.md`).

## Pannello

L'app si presenta al pannello (solo lì, in https) con il nome `KairosTV/… KairosXC/…` e il campo `ver` = `xc …`: il pannello la riconosce da quelli. Verso le linee, le guide e lo speed test, dalla 3.5.0, si presenta come un browser qualunque (`Ua.kt`). Gli aggiornamenti arrivano dal dominio dei download, non da questo repository.

## Struttura

| Cartella | Cosa contiene |
|---|---|
| `app/src/main/java/com/kairos/xc/` | `HomeActivity` (Home a cerchi, portali), `VodActivity` (Film/Serie a griglia), `LiveActivity`, `DetailActivity`, `PlayerActivity`, `Sync`/`Db` (liste su disco, per portale), `Panel` (pannello Kairos) |
| `app/src/main/res/` | Grafica: colori, layout, logo |
| `app/src/main/baseline-prof.txt` | Profilo di avvio |
| `docs/` | Logo e banner (SVG e PNG), `src/grafica.py` (sfondi e cerchi 3D) e `src/pulsanti.py` (pulsanti in rilievo) |
| `.github/workflows/` | Compilazione e pubblicazione, preparazione dei segreti |

## Kairos XC 3.4.53 — il permesso «Installa app sconosciute» non si chiede più se c'è il Kairos Store (1 dicembre 2026)

Il titolare: «quando installano lo Store e le mie app troppo macchinoso, la questione dei permessi te li chiede troppe volte».

- Nella Home l'app mostrava «Aggiornamenti automatici… premi Apri e attiva Consenti da questa fonte» a chi non aveva dato il permesso all'app, e la riproponeva ogni settimana. Ma dal 25 novembre gli aggiornamenti li installa il Kairos Store, che quel permesso ce l'ha già: la finestra non serviva più.
- Ora, se sul dispositivo c'è un Kairos Store che installa gli aggiornamenti, la finestra non compare mai. Senza Store resta come prima.
- Il comando «permesso per gli aggiornamenti» dal pannello non cambia: lo manda il titolare quando vuole.
- Regola in `PermAsk.kt`, provata in `PermAskTest.kt`.


## DNS cifrato: la richiesta di Android non compare più al primo avvio (1 dicembre 2026)

Il titolare, con la foto della finestra «Richiesta di connessione… desidera configurare una connessione VPN» sulla TV di un cliente: «tutti questi messaggi devono sparire ed attivarsi in automatico, confonde il cliente».

Quella finestra è di Android: nessuna app può toglierla o accettarla al posto del cliente. L'app adesso non la fa comparire quando non serve (`DnsAsk`):
- se Android il permesso l'ha già dato, il DNS cifrato si accende da solo, in silenzio, come prima;
- se non l'ha mai dato, al primo avvio non si chiede più niente. Si chiede solo quando serve davvero: l'app non trova l'indirizzo di un server mentre il resto di internet risponde (è il DNS dell'operatore che non lo dà), oppure il cliente tocca lui la voce «DNS cifrato»;
- la VPN «sempre attiva» decisa dal fornitore resta com'era: per quella Android chiede sempre il permesso, una volta.

Prove: `DnsAskTest`.

## Controllo dell'operatore, cliente per cliente e in silenzio (1 dicembre 2026)

Il titolare: «questo voglio che lo facciano tutte in modo preciso ed impeccabile… devono poterlo fare subito», e prima: «l'avviso solo a me, non al cliente».

Quando un canale o un film non parte per un errore di rete, l'app controlla da sola, senza mostrare niente (`IspProbe`):
1. il dispositivo raggiunge il server della linea? Se sì, non è un blocco;
2. se no, lo chiede al pannello (`/api/player/reach`). Se il pannello non risponde non si sa, e non si segnala niente;
3. se il pannello lo raggiunge e il dispositivo no, l'app manda al pannello la segnalazione «unreach». La prova la tiene il pannello, che avvisa il titolare (Telegram e pagina «Problemi»). Al cliente non compare niente.

Al massimo una volta ogni 5 minuti. Non cambia niente di come l'app apre i canali. Prove: `IspProbeTest`.

## Canale fermo: l'app prova da sola le altre versioni dello stesso canale (1 dicembre 2026)

Il titolare: «canale rotto che prova da solo le altre versioni (HD, SD, copie di riserva)». Prima l'app passava solo alle versioni più leggere. Ora, in diretta, quando ha già provato tutto il resto e il canale è ancora fermo, come ultimo passo prova una alla volta le altre versioni dello stesso canale non ancora scartate (`VariantPick`, `switchOther`): prima le copie della stessa qualità, poi le più vicine, a parità prima la più leggera. Mai una HEVC al posto di un canale che non lo è. La versione che non andava non si riprova finché non si cambia canale. Chi non ha problemi non se ne accorge: il passo scatta solo a canale fermo. Prove: `VariantPickTest`.
