# Novità di Kairos XC

## 4.1.27 — prova (26 dicembre 2026): la 4.1.26 riguardata da capo prima di darla a tutti

Due revisioni della 4.1.26 hanno trovato casi in cui i rimedi per l'immagine ferma potevano andare peggio della 4.1.24. Questa versione li
chiude. La regola è una: mai peggio della 4.1.24. Niente di nuovo da vedere per il cliente. I punti da 1 a 8 stanno sotto la stessa voce
`x.fermo` (con `off` resta la 4.1.25); la schermata rossa e le parti «Guida, film in pausa e Partite fluide» e «Fire TV vecchie» più
sotto no.

1. **Il cambio di formato dopo 4 secondi resta, ma è una prova.** Se l'altro formato non va, per qualunque motivo (errore, 404, rifiuto,
   muto, fermo), si torna subito all'indirizzo di partenza con i 10 secondi di sempre, prima di ogni altro rimedio: un canale che parte da
   solo dopo 5-9 secondi si vede. L'altro formato ha circa 8 secondi per far vedere qualcosa, non 15.
   - Se era una prova chiara (immagine ferma, 404, formato rotto) l'app si segna per tre giorni che lì l'altro formato non serve, non lo
     prova più dopo 4 secondi e lo tiene per ultimo.
   - Se non diceva niente (linea occupata, rete, HLS lento a partire) non è una bocciatura: se l'indirizzo di partenza resta fermo per tutti
     i suoi 10 secondi, l'altro formato è subito il rimedio dopo, con tutto il suo tempo e con le pause per la linea occupata. Se invece il
     canale parte da solo, l'appunto vale un giorno.
2. **Un formato imparato che peggiora si lascia** (`FermoFmt.kt`): dopo due aperture di fila senza immagine (ferma all'inizio, 404, muta),
   dopo tre guai in un quarto d'ora anche se in mezzo andava per qualche minuto (un HLS che si ferma ogni 70-180 secondi), o dopo qualche
   rifiuto di fila per almeno 8 secondi (14 se il canale è appena stato scelto). Prima erano 24 riaperture in dieci minuti. Quando poi il
   canale va con il formato di partenza lo si scrive: la volta dopo c'è una sola apertura.
   Niente avanti e indietro: si torna al formato lasciato solo se l'ultima volta aveva mostrato davvero qualcosa e quello di partenza va
   peggio. Se non aveva mostrato niente ha un tentativo solo, e poi una pausa che si allunga (1, 5, 15 minuti). Gli errori di rete e i 5xx
   dell'indirizzo di partenza non contano: passano da soli.
3. **Quando un rimedio ricordato si toglie, il conto dei rifiuti e dei tentativi riparte da zero**, e **«Canale non disponibile» dipende solo
   dai tentativi dell'indirizzo di partenza**: un HLS rotto messo dall'app non ferma più un canale che sta per ripartire.
4. **Un solo stallo, o un solo avvio lento, non insegna più niente per 14 giorni.** In quel momento si resta sul formato che va, ma lo si
   ricorda solo se succede di nuovo, almeno dieci minuti dopo. Un'immagine rimasta ferma per tutti i 10 secondi, o dopo un po' di visione, e
   guarita dal formato si ricorda subito, come prima.
5. **Dall'anteprima**: se il video del riquadro si sta muovendo si allarga e basta, come nella 4.1.24, senza una seconda apertura. Il
   rimedio ricordato si mette solo se il riquadro non si muove, oppure se poi l'immagine si ferma (e allora è il primo).
6. **Linee con un solo collegamento**: dopo un canale che l'app aveva messo in HLS, per 40 secondi una risposta «occupato» (403, 458, 509)
   sul canale dopo si aspetta, con pause da 2 a 5 secondi, invece di diventare «Collegamento rifiutato». Vale anche nell'anteprima, e quando
   l'app lascia un formato sullo stesso canale. Se poi l'indirizzo di partenza sa solo rifiutare, si torna al formato che qualcosa mostrava.
7. **La radio con la copertina che cambia ogni qualche secondo non è un'immagine ferma**: se non si sa quanti fotogrammi al secondo ha e
   arrivano pochi dati, o al decoder non arriva quasi niente (radio da 700-1500 kbit/s), o i fotogrammi arrivano uno ogni tanto, valgono
   sempre i 10 secondi della 4.1.24.
8. **Nessun vicolo cieco**: per provare l'altro formato conta che cosa si è visto con quello in uso, non con l'altro, e un formato tolto non
   si esclude più: resta l'ultimo dei rimedi. Con «Come MirkoTeam» senza `x.vero`, che dopo un errore gira da solo l'indirizzo:
   - se di là l'immagine resta ferma e il formato imparato fino a un attimo prima andava, si torna subito a quello;
   - se il formato imparato non va più e il canale va senza, il ricordo si toglie: subito con una prova chiara, se no la seconda volta;
   - se trova solo la linea occupata si aspetta, non si gira.
9. **La schermata rossa «CANALE NON DISPONIBILE» solo quando l'app si è fermata davvero.** Finché scrive «Riprovo da solo» c'è il riquadro
   di testo della 4.1.24.

In più: un canale che parte da un rimedio ricordato ha 10 secondi, non 4, prima che il rimedio si tolga (se no un canale lento a partire lo
faceva dimenticare); finiti i rimedi su un formato imparato si prova quello di partenza prima di riposarsi un minuto; e il riposo si fa
sull'indirizzo di partenza, non sull'ultimo formato provato rimasto a schermo.

**Quanto costa, quando va male** (tempi della simulazione, la prima volta; poi il canale è segnato e riparte come nella 4.1.24):
- canale lento a partire (7 secondi) su una linea con un solo collegamento: prima immagine dopo circa 20 secondi, fino a una trentina se il
  fornitore conta il collegamento chiuso per 15 secondi. Nella 4.1.24 erano 8;
- HLS ricordato che il server adesso rifiuta (403): da 17 a 25 secondi. Con 404 o errore 500 da 2 a 12, secondo il profilo e il server;
- TS sempre fermo e HLS buono, un solo collegamento contato a lungo: da 30 a 50 secondi (80 se il fornitore lo conta per mezzo minuto).
  Nella 4.1.24 quel canale non si vedeva;
- HLS imparato che si ferma ogni uno-tre minuti: circa un minuto di immagine in meno, una volta, prima di lasciarlo.

**Limiti**: provata con le prove automatiche e con una simulazione delle riaperture, **mai su una TV vera**. Su 20.000 casi inventati a caso il
messaggio finale non esce mai dove la 4.1.24 non lo dava, e in media si vede più immagine. Non sempre però: in dieci minuti, in circa un caso
su otto si perdono più di dieci secondi rispetto alla 4.1.24, e in circa uno su cento più di un minuto (quasi sempre un formato ricordato che
peggiora, o un canale che cambia comportamento proprio mentre l'app sta provando).
Il comportamento con un decoder vero, con le linee da un solo collegamento e con le radio va guardato su una TV vera prima di darla a tutti.

**Guida, film in pausa e «Partite fluide»: i difetti trovati in due revisioni, corretti** (`EpgRows.kt`, `Epg.kt`, `LiveActivity.kt`,
`Fluid.kt`, `FluidScreen.kt`, `PlayerActivity.kt`; prove: `EpgRowsTest`, `EpgReserveTest`, `EpgWarmTest`, `FluidTest`, `FilmTest`).

*Per tutte le TV:*
1. **La guida non dà più per «in onda» un programma che deve ancora cominciare.** Dalla 4.1.25 in memoria ci sono i programmi delle
   prossime tre ore, e su un canale con un buco nella guida la lista e il cerchio LIVE della Home mostravano già la partita della sera. Ora
   si vede solo il programma cominciato davvero; con un buco la riga resta senza titolo e la Home scrive il nome del canale. Lo stesso nel
   lettore: il programma che deve cominciare va in «Dopo», con la sua ora. Il riquadro a destra della lista resta com'era (l'ora la dice).
2. **I titoli escono anche se all'apertura della lista la guida la stava già leggendo l'app** (il caso più comune: Home e subito
   DIRETTA). Prima restavano fuori finché non si scorreva. E quando arriva la guida di riserva i titoli si rileggono subito; valgono anche
   per chi ha un fornitore senza guida sua, che prima i titoli della riserva non li vedeva.
   - Chi ha una lista M3U, o un fornitore che la guida non la dà (o ha smesso di darla), adesso li vede **anche il giorno dopo**. La riserva
     si scaricava ogni 8 ore ma saltava i canali che avevano un programma qualsiasi, anche finito: dopo un giorno la guida restava vuota e
     non tornava più (era così anche nella 4.1.24). Ora si rinnova quando restano meno di 12 ore di programmi; quelli vecchi si
     sostituiscono, senza doppioni. I canali con la guida del fornitore non si toccano.
   - I canali con programmi cortissimi (cartoni da 6-10 minuti) tengono fino a 14 ore di titoli (12 sulle chiavette da 1 GB con la guida
     del fornitore): il limite di 60 programmi bastava per poche ore e poi il titolo spariva fino al giro dopo. Vale per una sessantina di
     canali da 6 minuti, una trentina sulle chiavette da 1 GB. Gli altri canali non perdono niente.
   - Se la prima guida di riserva si interrompe a metà, la seconda adesso riempie tutti i canali. Prima quelli già letti restavano vuoti
     per otto ore (era così anche nella 4.1.24).
   - Tornando indietro nella lista hanno il titolo anche le righe appena uscite dallo schermo (prima restavano com'erano, vuote).
3. **Rileggendo la guida i titoli non spariscono più**: prima si legge, poi si sostituiscono. Se la lettura fallisce restano quelli di prima.
4. **Un film messo in pausa resta in pausa.** Se si premeva OK mentre girava la rotellina, finita la scorta il film ripartiva da solo
   (anche nella 4.1.24). Ora no, neanche se nel frattempo il server è lento più di 20 secondi o chiude il collegamento: OK lo riprende da lì.

*Solo con «Partite fluide» (`x.fluid`) accesa; spenta non cambia niente:*

5. **Il cambio di Hz non mette più in pausa il canale.** Su certi box, quando lo schermo cambia frequenza cade per un attimo l'audio HDMI;
   Android lo annuncia come «cuffie staccate» e il lettore si metteva in pausa, senza dirlo. Dove lo schermo ha i 50 Hz quell'annuncio non
   si ascolta più. Limite: lì, staccando delle cuffie Bluetooth, l'audio passa alla TV senza fermarsi.
6. **Lo schermo non cambia più due volte a ogni cambio di canale.** I 50 Hz si chiedono subito solo entrando nel lettore; poi lo schermo
   resta com'è finché non si sa quante immagini al secondo ha il canale nuovo, e cambia una volta sola se serve.
7. **30 o 60 immagini si riconoscono anche con il riquadro della risoluzione spento dal pannello**, e non basta più una lettura: ne servono
   cinque uguali di fila, senza contare i secondi in cui la chiavetta butta fotogrammi. Prima due secondi lenti di una partita bastavano
   per togliere i 50 Hz. Nei canali TS si contano anche i fotogrammi che il lettore salta: con lo schermo a 50 Hz un canale a 60 ne mostra
   50, e a contare solo quelli sembrava un canale a 50 (i 50 Hz restavano, e scattava più di prima). Il riquadro scrive 60.
8. **Il pannello legge gli Hz giusti** (`_hz`): dopo un canale la TV risultava a 50 anche se nei menu sta a 60.

**Fire TV vecchie con Android 5.1: le impostazioni del pannello adesso restano** (`VaultBox.kt`, `Vault.kt`, `Store.kt`; prove:
`VaultBoxTest`). Trovato sulla TV simulata; il difetto c'era già nella 4.1.24.
- Lì l'app cifrava i suoi dati in un modo e li rileggeva in un altro (Android 5.1 mette un numero iniziale di 16 byte, l'app ne
  leggeva 12): niente si riapriva mai. Le impostazioni decise dal pannello non valevano, quindi niente «Come MirkoTeam» o «Come
  MaxPlayer» e nessun rimedio per l'immagine ferma, e «Continua a guardare» restava vuoto.
- Ora il numero iniziale lo mette sempre l'app: 12 byte a caso, nuovo ogni volta. La cifratura è la stessa di prima (AES-256-GCM).
- **Da Android 6 in poi non cambia niente**: il formato sul disco è quello di sempre e i dati che ci sono si leggono come prima.
- Su Android 5.1 dopo l'aggiornamento si riaprono i dati dell'ultima volta che l'app è stata aperta; quelli più vecchi sono persi (la
  loro chiave non c'è più), valgono «vuoto» come adesso e tornano dal pannello. Codice della TV, preferiti e PIN non erano cifrati così:
  restano dove sono.
- Se Android per un momento non dice l'identificativo del dispositivo, l'app non rifà la chiave sopra quella buona: riprova dopo 5 secondi.
- Da sapere: queste TV ora fanno anche il cambio del segreto con il pannello, come tutte le altre dalla 3.5. Se il cliente disinstalla l'app
  o svuota i dati, il pannello la ricollega da solo se l'indirizzo internet di casa è ancora quello dell'ultimo collegamento (con molti
  operatori cambia spesso) e la TV si è vista negli ultimi 30 giorni, una volta al giorno; se no va in «Da ricollegare». È lo stesso
  delle altre TV.

Provato solo con le prove automatiche. Prima di accendere «Partite fluide» a un cliente va guardata su una TV vera: anteprima, secondo OK,
poi un canale a 60 immagini.

## 4.1.26 — prova, solo per le TV scelte dal titolare (22 dicembre 2026; il titolare: «Trova la causa, sistema tutto una volta per sempre»)

Il titolare ha mandato un video e una foto di clienti (nel video una Fire TV Stick 4K): il canale si apre, si vede un'immagine sola,
l'audio va avanti e l'immagine resta ferma; dopo un po' lo schermo diventa nero, il canale si riapre e si ferma di nuovo allo stesso
modo. Nella foto il messaggio «Canale non disponibile… (OK per riprovare)» sopra un'immagine ferma.

**Che cosa succedeva** (letto nel codice): con «Come MirkoTeam» e «Come MaxPlayer» l'app aveva una risposta sola a un'immagine ferma:
aspettare 10 secondi e riaprire lo STESSO indirizzo con lo STESSO lettore. Se si fermava di nuovo, uguale; dopo quattro volte senza dieci
secondi buoni, il messaggio. I rimedi veri (altra lettura, decodifica software, altro formato) c'erano solo senza profilo, e dal 20
dicembre tutte le XC hanno un profilo.

**«Immagine ferma: rimedi veri» (`x.fermo`), accesa di serie con uno dei due profili; il pannello la spegne con `off`** (`Fermo.kt`,
`FermoMemo.kt`, `FermoTest`). I profili restano com'erano: si aggiunge solo che cosa fare quando l'immagine si ferma.
- **TS che non va → HLS, HLS che non va → TS, da sola** (il titolare, il 22 dicembre: «se cerca ts e non va passa a hls, e se poi hls
  non va passa al ts»; sulla sua TV di prova con «Formato HLS» acceso a mano l'immagine non si fermava più). Con «Come le app vere» la
  4.1.24 restava sempre sullo stesso indirizzo: era questo lo sbaglio. Ora, se l'immagine si ferma appena aperto il canale, dopo 4
  secondi (non 10: «il cliente cambia prima») si passa all'altro formato. Anche un canale che non parte per niente (si apre ma non arriva nulla, errore di
  formato) prova l'altro formato ogni due tentativi; non quando il server rifiuta o è occupato, perché lì cambiare formato non serve.
- **Se l'immagine si ferma dopo un po' di visione**, la prima volta si riapre lo stesso canale così com'è: è il controllo, se basta era un
  singhiozzo del server e l'app non impara niente.
- **Se si ferma di nuovo, ogni riapertura cambia una cosa**, e ci si accorge dopo 6 secondi invece di 10 (restano 10 se il decoder sta
  buttando fotogrammi: è vivo, è solo in ritardo). In quest'ordine: 1) l'altro formato; 2) «lettura semplice del video» (il TS letto
  come fa ExoPlayer di serie, e come fa MaxPlayer: senza le due opzioni speciali; il riattacco sotto il lettore della 4.1.24 resta);
  3) decodifica software, solo su video H.264 fino a 1080 righe e solo se poi l'immagine è fluida (almeno 12 fotogrammi al secondo,
  pochi buttati): se va a scatti il rimedio si toglie. Un rimedio che non serve si toglie prima di provare il successivo; uno che non si può
  fare su quella TV si salta. Se la lettura semplice non mostra proprio niente (certi canali hanno bisogno di quella speciale per
  partire) si torna indietro da soli.
- **Finiti i rimedi non si martella il server**: il canale resta com'è per un minuto, con il suo audio e l'ultima immagine, e una riga
  piccola senza OK: «L'immagine non arriva: riprovo tra poco». Poi si ricomincia.
- **Mai più «Canale non disponibile» su un canale già visto**: se da quando il cliente l'ha scelto si è vista un'immagine (o si è sentita
  una radio) il messaggio non esce più per i tentativi falliti, con o senza «Come le app vere», e il canale non passa a VLC (VLC ha il suo
  «Canale non disponibile»). Il messaggio resta per il canale che non ha mai mostrato niente (lì, se l'immagine è nera, prima si provano
  i rimedi, e per ultimo VLC) e per il server che rifiuta di continuo (401, 403). Perché il server non venga richiesto una volta al
  secondo per sempre, dal quinto tentativo di fila l'attesa cresce: 2, 4, 8, 16, 30 secondi.
- **Riaprendo da solo lo stesso canale resta a video l'ultima immagine**, non il nero (quando il rimedio rifà il lettore c'è un attimo di
  nero, come per la decodifica software di sempre); e dopo un'immagine ferma non si riapre mai prima di 0,8 secondi.
- **L'app impara**: il rimedio che ha rimesso in moto l'immagine (la riapertura semplice no: quella non insegna niente) si ricorda per
  quel canale su quella TV (14 giorni dall'ultimo uso, al massimo 150 canali): riaprendo il canale si parte già
  da lì, in silenzio. Se con il rimedio ricordato il canale non parte, si dimentica. I canali dell'Area riservata non si ricordano.
  L'app NON cambia lettura a tutta la TV da sola: lo dirà il pannello, quando le righe di qualche giorno avranno detto qual è la causa.
- **Il pannello sa tutto**: una riga «applicato» per ogni rimedio provato (solo nel primo giro, non una riga ogni minuto per tutta la
  notte), una riga «risolto» con il rimedio che ha funzionato, e una riga «non risolto» («il canale continua a fermarsi: l'app riprova
  da sola»), una sola per canale scelto. Ogni riga «immagine ferma» comincia come prima e in coda porta le prove: fotogrammi mostrati
  da quell'apertura, dati dati al decoder, fotogrammi buttati, riattacchi (e da quanto), lettura semplice o speciale, decoder hw o sw.

**Quello che NON si sa ancora, detto chiaro.** Perché l'immagine si ferma su quella TV non è provato. Il sospetto forte sono le due
opzioni speciali con cui la XC legge il TS (già tolte nella 3.6.2 sulle chiavette da 1 GB proprio perché «sui decoder MediaTek possono
lasciare l'immagine ferma con l'audio»): MaxPlayer non le ha. Per questo il primo rimedio è la lettura semplice, e per questo ogni riga
porta i contatori: dopo qualche giorno di prova su quella TV il pannello dice quale rimedio guarisce, e la causa è misurata. Sulla TV
simulata il decoder non si blocca mai da solo: lì si prova che cosa fa l'app quando l'immagine si ferma, non perché si ferma.

**Limiti**: la prima volta che un canale si ferma appena aperto ci vogliono una decina di secondi prima del cambio di formato, poi il
canale se lo ricorda (canale per canale: che una TV parta in HLS per tutti i canali lo decide il pannello, con «Formato HLS»); un canale con il rimedio ricordato, aperto dall'anteprima, si riapre entrando a schermo intero (il lettore
dell'anteprima è fatto com'è di serie) e nel riquadro dell'anteprima può restare fermo; se il fornitore manda solo l'audio per più di
una ventina di secondi l'app può «imparare» un rimedio che non serviva (non fa danni: la lettura semplice va lo stesso, la decodifica
software vale solo se fluida, e un rimedio con cui il canale non parte si dimentica).

Con `x.fermo` = `off` tutto resta come nella 4.1.25. Senza profilo, film, serie, VLC, anteprima, «Partite fluide» e «Film stabili»
non cambiano.

## 4.1.25 — prova, solo per le TV scelte dal titolare (21 dicembre 2026; il titolare: «fai tutto e la xc di prova per me»)

Il titolare, su due clienti con un blocco al minuto su un film e su una serie, Wi-Fi ottimo: «cercare di avere una stabilità maggiore anche se
il server possa emettere un flusso non efficace al massimo».

**«Film stabili» (`x.film`), spenta finché non la accende il pannello** (`Film.kt`, `FilmTest`):
- Film e serie non hanno un profilo: dopo un blocco ripartivano con 6-12 secondi di video da parte. Se il film arriva appena più piano di
  quanto si guarda, quei secondi durano un minuto e il blocco torna. Con la voce accesa, durante il blocco si misura quanto film arriva e si
  riparte con la scorta che serve per guardare una decina di minuti (da 10 secondi a un minuto). A video c'è la percentuale; OK fa
  ripartire subito. Sono meno pause, più lunghe: nessuna app può far arrivare il film più in fretta.
- Il lettore di film e serie può tenere da parte più video (fino a due minuti e mezzo, 128 MB dove la memoria c'è), con il freno sulla
  memoria che ha già la diretta (`SafeLoad`).

**Per tutte le TV con questa versione** (solo una misura, non cambia la visione):
- Nei film e nelle serie la riga del blocco porta al pannello i Mbps ricevuti durante il blocco (`bw`) e quelli che servivano per non
  fermarsi (`br`): il pannello può dire se il film arrivava più piano di quanto serve (`FilmMeter` conta i byte arrivati al lettore).

Con la voce spenta film e serie fanno come nella 4.1.24. I canali in diretta non cambiano.

**«Partite fluide» (`x.fluid`), spenta finché non la accende il pannello** (`Fluid.kt`, `FluidScreen.kt`, `FluidTest`; il titolare, con 300
mega: «immagine delle partite non sono fluidi ma fanno dei micro scatti»):
- la TV italiana va a 25 o 50 immagini al secondo e lo schermo delle chiavette resta a 60 Hz: con la voce accesa, **mentre va un canale in
  diretta a schermo intero**, l'app chiede allo schermo i 50 Hz, se la TV li ha alla risoluzione in uso. Solo lì: nei menu e nei film lo
  schermo resta com'è, e se il canale risulta a 30 o 60 immagini al secondo la richiesta si toglie;
- entrando e uscendo dal lettore lo schermo cambia modalità (un attimo di nero su molte TV); cambiando canale dentro il lettore no
  (non era vero per i canali a 30 e 60 immagini: corretto nella 4.1.27);
- nei canali HLS in diretta la velocità resta sempre 1 (sulle linee «normali» prima arrivava a 1,02); la distanza dalla diretta non cambia;
- al pannello l'app dice a quanti Hz è lo schermo nei menu e se i 50 ci sono (`_hz`: «60/50», «60», «50»).
Sulla TV simulata si può provare solo che non rompe niente: se l'immagine è più fluida si vede soltanto su una TV vera.

**Corretto dopo la revisione (22 dicembre 2026), prima di qualunque prova:** i 50 Hz erano chiesti da ogni schermata (da Android 10 lo
schermo sarebbe tornato a 60 e poi a 50 a ogni cambio di schermata) e valevano anche per i film; «Film stabili» contava come «film lento»
anche un vuoto di pochi secondi e chiedeva sempre la scorta massima (ora conta solo il tempo in cui i dati arrivano, e la scorta scende se
il film arriva in fretta); la scritta della scorta restava dopo Home e spegneva altri messaggi; sulle TV in modalità leggera la memoria
dei film resta quella di prima; la schermata «CANALE NON DISPONIBILE» non copre più un canale che sta andando; l'icona Area riservata sta
a destra di SETTINGS. Con il lettore VLC resta il riquadro di testo di prima.

**Per tutte le TV con questa versione** (il titolare, la stessa sera):
- **PIN dell'Area riservata**: il campo accetta solo 4 cifre («fa inserire numeri all'infinito, no solo 4 come dovrebbe essere il PIN»).
- **Area riservata nella Home**: icona in basso a destra, accanto a SETTINGS; apre la stessa strada delle Impostazioni, con il PIN. C'è
  solo se il pannello non l'ha spenta e mai nel profilo bambini. La voce in Impostazioni resta.
- **Schermata «CANALE NON DISPONIBILE»** (`UnavailView`): quando un canale in diretta non va, al posto del riquadro di testo su fondo
  nero c'è una schermata animata con la scritta KAIROS in una cornice luminosa e la scritta rossa; sotto, in piccolo, il consiglio di
  prima. Disegnata dall'app, senza immagini né video. Film, serie e gli altri messaggi restano come sono.

## 4.1.24 — per tutti i clienti (20 dicembre 2026; il titolare: «manda aggiornamento della xc a tutti»)

Contiene tutte le prove dalla 4.1.20 alla 4.1.23. «Come le app vere» (`x.vero`) resta spenta finché non la accende il pannello.

Il titolare: sulle stesse linee MirkoTeam e MaxPlayer vanno, la XC si blocca e fa la rotellina. I comportamenti messi a confronto, uno per uno.

**Per tutte le TV** (erano difetti):
- **Il canale parte subito**: l'avvio (anteprima e schermo intero) ha i suoi thread. Prima aspettava dietro alla guida TV, alle prove dei DNS, al
  pannello e agli invii: con il fornitore lento anche 25 secondi di rotellina. La guida TV chiede una cosa alla volta, al massimo 4 + 4
  secondi, lascia la richiesta se il cursore si sposta e non chiede niente mentre un canale si apre (`Turno`, `Epg.ask`).
- **Limite di visioni del pannello**: si chiede mentre il canale parte, una volta per canale; se è un no il canale si ferma con la scritta del
  pannello. Prima il canale aspettava la risposta, al primo OK e di nuovo al secondo (`Limite`).
- **Server muto**: in diretta si lascia dopo 10 secondi, non 20 (8 dove erano già 8).
- **Liste**: mai scaricate né riscritte mentre si guarda, a schermo intero o nel riquadro. Tolto il limite di 30 minuti; una parte già
  cominciata si lascia a metà (restano i dati di prima) e si rifà nei menu (`Calma`).
- **Prove dei DNS**: solo fuori dalla visione. Il DNS in uso si lascia solo se dice «no» due volte di fila: un server lento o un 403 solo non
  bastano. Dal lettore il controllo parte dopo 3 «vietato» di fila sullo stesso canale, e non tiene fermo il canale.
- **Anteprima**: riprova come lo schermo intero (`Riapri`). Prima al primo errore scriveva «Anteprima non disponibile», e se il server chiudeva
  restava ferma sull'ultima immagine. Con `x.unico` = `off` chiude il suo collegamento prima che lo schermo intero apra il suo.
- **App ripartita da sola**: la prima volta il canale non si incolpa («L'app si è riavviata da sola. Puoi riaprire il canale.»). Resta «non
  disponibile» per mezz'ora solo se succede due volte sullo stesso canale in un'ora.
- **Scorta**: tutta la diretta conta prima i secondi, con il freno se la memoria sta finendo (prima solo i due profili, e non con la tolleranza
  ai cali né con la «Scorta»). Senza profilo, sulle chiavette e sui box in modalità leggera il tetto di memoria resta quello di prima.

**Con «Come MirkoTeam» e «Come MaxPlayer», solo se il pannello manda `x.vero` = `on`** (spenta di serie: senza, tutto come nella 4.1.23; `Vero`):
- il server chiude il TS: si richiede subito lo stesso indirizzo mentre va avanti la scorta. Una chiusura più corta della scorta non si vede;
- errore: si riapre lo stesso indirizzo. Il formato (TS o HLS) è una scelta del pannello, non un rimedio;
- per la rete non ci si ferma mai: MirkoTeam riapre subito, MaxPlayer dopo 2, 4, 8, 16 e 30 secondi, con la riga «Il canale non risponde:
  riprovo da solo» (senza OK). Il messaggio con OK resta solo dopo 4 rifiuti del server (401, 403) di fila in almeno 20 secondi
  («Collegamento rifiutato…») e, come prima, per un canale mai partito che la TV non sa leggere (decoder, formato);
- l'anteprima apre il canale scelto, non la sua versione HD (resta la versione sotto solo per un 4K su una chiavetta che non lo decodifica).
L'app dice al pannello `x.vero` = `on` oppure `off` tra le sue impostazioni: `on` solo se la voce è arrivata e c'è uno dei due profili.

**Dopo le due verifiche** (correzioni a quanto scritto sopra, una riga l'una).

Per tutte le TV:
- **Limite di visioni**: la TV dice al pannello «sto guardando» solo dopo il suo sì, e se arriva un no dice subito che non guarda più.
  Prima una TV rifiutata risultava in visione, e la TV che guardava davvero veniva rifiutata al primo cambio di canale. Il no vale
  per il canale scelto anche se intanto l'app ne ha cambiato la versione, e un cambio di versione non lo riapre (`Limite`).
- **Dopo un no del pannello** il canale successivo aspetta la risposta prima di partire, come nella 4.1.23, finché il pannello non dice
  sì (o per 10 minuti). Così una TV oltre il limite non riapre il collegamento con il fornitore a ogni OK: su certe linee con un solo
  collegamento farebbe cadere il canale di chi sta guardando (`StreamOnce.wary`).
- **Chiusura da sola** (`x.idle`): le liste ferme ad aspettare i menu non la bloccano più. Prima, con l'anteprima rimasta accesa, l'app non
  si chiudeva mai e la linea restava occupata (`Idle.busy`).
- **Anteprima**: dopo due minuti senza video il riquadro si ferma con «Anteprima non disponibile · OK: schermo intero». Prima, con un
  profilo, una TV lasciata sulla lista con un canale spento riapriva senza fine (`Riapri.previewOver`).
- **Liste**: una parte lasciata a metà per un canale partito non si ricomincia ogni 15 secondi di menu: ogni volta si aspettano menu più
  lunghi (30 secondi, 1, 2, 4, al massimo 5 minuti). Se durante l'attesa cambia il portale l'archivio non si tocca (`Calma.quietFor`).
- **Prove dei DNS**: partono dopo 15 secondi di menu, non nell'attimo fra l'anteprima che si spegne e lo schermo intero che si apre
  (`App.calm`). Al primo caricamento, se i canali non arrivano, anche un server che resta muto si lascia per la riserva: la TV non
  resta a zero canali.
- **Guida TV**: la richiesta si lascia davvero quando il cursore si sposta, anche mentre aspetta un fornitore lento (prima solo quando
  la risposta era già cominciata).

Con `x.vero` = `on`:
- il server che risponde e chiude senza mandare video (canale che riparte, server pieno) è un guaio del server: si riapre senza
  messaggio. Prima al quarto tentativo, dopo 3 secondi, c'era «Canale non disponibile» con OK. Una pagina d'errore al posto del video
  resta come prima (`Vero.early`);
- l'anteprima apre il canale scelto ma rispetta «Leggerissima», «Qualità video» e la qualità adattiva, come lo schermo intero aperto
  senza anteprima. Prima li saltava tutti (`QualityPolicy.previewPick`);
- dopo un riattacco, senza la tolleranza ai cali, si aspetta il server quanto le due app (8 o 10 secondi), non 5 (`Players.againReadMs`);
- il controllo dell'operatore («è la rete del cliente che non arriva al server?») parte lo stesso al quarto tentativo fallito: prima
  partiva solo da «Canale non disponibile», che con la voce non compare più;
- un canale partito solo dopo quattro o più riaperture resta nel diario dei blocchi come «avvio · ripartito», con la sua durata vera
  (`Diario.longTries`);
- l'avviso «nome non risolto» al pannello parte per i primi quattro errori di fila, non a ogni riapertura (`Vero.tell`).

Cose da sapere, non corrette: con un limite di visioni, la TV in più tocca il fornitore una volta (circa un secondo) prima che arrivi
il no; con `x.vero` e «Come MirkoTeam» un canale spento viene richiesto circa una volta al secondo finché il cliente resta lì; su un server
muto, quando l'app riapre, il collegamento di prima può restare aperto ancora per qualche secondo.

Contiene tutta la 4.1.23. Mai provata su una TV vera.

## 4.1.23 — prova (20 dicembre 2026)

Correzioni trovate dalla revisione, tutte sulla TV in diretta con «Come MirkoTeam» e «Come MaxPlayer» tranne le ultime due.
- **Versione più leggera morta**: se l'HD o l'SD scelto dall'app dà errore, resta muto, nero o fermo, si torna da soli alla versione che andava
  (`Ritorno`). Prima la rotellina girava senza fine. Un rifiuto subito dopo il cambio (linea con un solo collegamento) si riprova dopo 1, 2 e 3 secondi.
- **Discesa di qualità a canale fermo**: si scende mentre il cliente vede la rotellina, mai sopra un'immagine ripartita né in pausa, e la
  riapertura non conta come un altro blocco.
- **Scorta e Buffer** aggiunti al profilo valgono anche sul primo canale aperto dall'anteprima; si parte veloci come prima.
- **Blocchi falsi**: cambiando canale con il pannello lento il video di prima non conta più per il canale nuovo.
- **VLC**: un film finito non conta più un blocco fino a «Indietro».
- **Seconda verifica**: con tre versioni si ricorda tutta la strada del ritorno (FHD → HD → SD morta → HD che muore → FHD). Con «linea già
  occupata» (429, 458, 509) si aspetta fino a 15 secondi prima di scartare la versione leggera. Una rimasta muta o nera si salta per 10 minuti,
  non per sempre: può essere stato il server.
- **Liste aggiornate mentre si guarda**: il cambio di versione deciso dall'app non apre mai un altro canale.
- **Altri blocchi falsi**: dopo «Canale non disponibile» il canale scelto dopo non prende più la riga di quello di prima; un film che in VLC non
  parte non passa per finito. La pausa premuta mentre l'app cambia versione resta.

## 4.1.20 — prova, solo per la TV scelta dal titolare (20 dicembre 2026)

Il titolare: «mettiamoci dentro tutto quello che può servire per eliminare i blocchi e soprattutto i falsi errori».
- **Diario dei blocchi**: un blocco = il video non va avanti, dall'inizio alla fine, una riga sola con durata, canale, lettore, TS o HLS e com'è
  finita. Pausa, film mandato avanti, TV in standby e attese sotto i 3 secondi non sono blocchi. Vale anche con VLC.
- **Niente errori falsi**: un rimedio riuscito o interrotto da un cambio di canale non è più «non risolto» o «chiuso».
- **Scorta in 4K** con «Come MirkoTeam» e «Come MaxPlayer»: gli stessi secondi del FHD (prima si fermava a 16-32 MB), con il freno se la
  memoria sta finendo.
- **Canale muto** in TS: si riapre dopo 10 secondi senza dati invece di 25; immagine ferma dopo 10 invece di 15.
- **MirkoTeam, canale che si blocca di continuo**: al secondo tentativo l'altro formato (TS/HLS), al terzo una versione più leggera se c'è.
- Scorta di MirkoTeam Medio e Piano anche entrando dall'anteprima; aggiornamento obbligatorio da solo nei menu su Android 12 e successivi.

## 4.1.19 — per tutti i clienti (19 dicembre 2026; il titolare: «pubblica la .19 per tutti»)

Contiene tutte le prove dalla 4.1.13 alla 4.1.18, più:
- **VLC**: la compattazione toglieva la libreria e con VLC l'app si chiudeva e si riapriva all'infinito (schermo nero). Corretto.
- **Uscita al primo OK**, abbonamento sotto il nome, icone nuove.
- Temi (anche Horror), «Chiedi al fornitore» e chiusura da sola nei menu: spenti di serie, li accende il pannello.

## 4.1.16 — prova, solo per la TV scelta dal titolare (19 dicembre 2026)

Il titolare: «quando ritorna nel menu o nella ricerca apre la cartella che aveva aperto precedentemente».
- **Dal menu e dalla ricerca si riparte dall'inizio**: chi torna alla Home dell'app o apre la ricerca e poi rientra nella TV in diretta trova
  «Tutti i canali», in cima. Solo di ritorno da un canale resta nella sua cartella. «Ultimo canale» in Home non cambia.
- Contiene tutta la 4.1.15.

## 4.1.15 — prova, solo per la TV scelta dal titolare (19 dicembre 2026)

Il titolare: «quando spengo e poi riapro l'app mi ritorna all'ultimo canale aperto, invece voglio che torna all'inizio della lista».
- **TV in diretta dall'inizio**: chi esce dall'app e rientra trova «Tutti i canali», in cima alla lista. Finché resta nell'app ritrova la
  cartella e il canale che stava guardando, come prima. «Ultimo canale» in Home e «Ultimi visti» non cambiano (`LiveStart`).
- Contiene tutta la 4.1.14.

## 4.1.14 — prova, solo per la TV scelta dal titolare (18 dicembre 2026)

Un cliente con una Fire TV vede l'anteprima, ma a schermo intero l'immagine resta ferma; con altre app sulla stessa chiavetta va.
- **Un lettore solo**: al 2° OK il riquadro dell'anteprima si allarga a tutto schermo. Stesso lettore, stesso collegamento al server, stessa
  versione del canale: prima si chiudeva tutto e si riapriva da capo. Cambio canale e rimedi ai blocchi restano quelli di sempre (`PvLend`).
- Si spegne dal pannello con `x.unico` = `off`. Con VLC scelto dal pannello resta tutto come prima.
- Di conseguenza un canale FHD o 4K con la sua versione HD, aperto dall'anteprima, resta in HD anche a schermo intero.
- **«Come MirkoTeam» e «Come MaxPlayer»** (i pulsanti che il pannello ha già) nella TV in diretta valgono per intero (`Modo`):
  - canale fermo senza errore: si aspetta 15 secondi (HLS) o 25 (TS), poi si riapre lo stesso canale;
  - errore: MirkoTeam riapre subito, HLS e TS a turno, senza limite; MaxPlayer riprova aspettando ogni volta di più (da 2 a 30 secondi);
  - «Canale non disponibile» solo se il video non parte dopo 4 tentativi;
  - scorta: MirkoTeam 10 secondi, parte con 2,5 e riparte con 5; MaxPlayer parte con 1-1,5 secondi.
  Le TV con un altro profilo, i film e le serie restano come prima.
- Anteprima che non parte: il secondo OK apre lo schermo intero, come dice la scritta (prima riprovava l'anteprima).
- Contiene tutta la 4.1.13.

## 4.1.13 — prova, solo sulla TV del titolare (18 dicembre 2026)

Il titolare: «a me interessa che i film adulti sia solo ed esclusivamente adulto a vederli», «area riservata a tutti con il pin 0000, poi lui
appena accede chiede di cambiarlo», «non deve restare né le parole e né la cronologia».
- **Area riservata** (Impostazioni): canali, film e serie per adulti stanno solo lì; nel resto dell'app non compaiono più, con nessun profilo.
- **PIN**: 0000 la prima volta e va cambiato subito; si rimette per ogni canale, film o episodio. Cinque errori = 5 minuti di attesa.
- **Nessuna traccia**: niente cronologia, preferiti, posizione o parole cercate; quella vecchia si cancella. Al pannello solo «Area riservata».
- **PIN solo sul porno** («cartelle xxx, adulti, insomma solo sui film hard porno»): «Erotici», «Sexy», «Horror VM18», «Animazione per adulti» e
  il film «xXx» restano nelle liste normali. Altre cartelle si aggiungono dal pannello (`x.areaCat`).
- Comando del pannello **«Cancella cronologia adulti»** (`adultclr`): via solo i contenuti per adulti, in tutti i profili.
- **Immagine ferma in diretta**: se dopo l'altra versione l'immagine è ancora ferma (audio che va), si prova VLC prima di «Canale non disponibile».
  Vale anche con il lettore su «ExoPlayer», tranne sulle chiavette da 1 GB.
- **Chiusura improvvisa col DNS cifrato**: un collegamento chiuso a metà («Socket is closed») non chiude più l'app.
- **Aggiornamento**: il file scaricato si controlla in sottofondo; prima le chiavette lente restavano ferme anche 8 secondi.
- Voci del pannello: `x.area` (off = niente area e niente adulti), `x.areaCat` (altre categorie da nascondere). Il vecchio «Controllo genitori»
  (`o.lockAdult`) non serve più da questa versione.

## 4.1.12 — per tutti (18 dicembre 2026)

Il titolare: «controlla perché alcuni non gli arriva l'aggiornamento», «la scorta della Pro posso scegliere io», «niente prova, fai e pubblica».
- **Perché l'aggiornamento non arriva**: a ogni battito l'app dice al pannello a che punto è (sta scaricando, download non riuscito e
  perché, pronta e in attesa di «Installa», permesso mancante, spazio libero). Solo uno stato da un elenco chiuso: niente indirizzi.
- **Download che riprova**: dopo tre download non riusciti si riprova da capo dopo 2 ore (prima solo alla riapertura dell'app).
- **Visione stabile** (voce `x.stab`, le stesse scelte della Pro, spenta di serie): senza scorta, o scorta di 10, 20, 30 secondi con
  riempimento dolce (1%) o veloce (3%); con la linea veloce la qualità non scende per i blocchi del canale.

## 3.6.12 — per tutti (16 dicembre 2026)

Pubblicata dal titolare a tutti dopo le prove 3.6.7 – 3.6.12 sulle TV scelte. Dentro tutto quello delle prove qui sotto, più:
- **✨ Migliora la visione** in Home (visibile solo se il pannello lo accende, voce `h.tune`): controllo di internet, server della lista,
  TV, decoder, Wi-Fi e fermate, e tutte le voci del lettore decise insieme; da solo la prima volta, ogni giorno e dopo 3 fermate in un'ora;
  «COME PRIMA» rossa con conferma.
- **🧭 Prova le strade senza Ponte** (comando del pannello, una TV alla volta): il server vero della linea in modi diversi, risultato in parole.
- **ROTAX**: passa al DNS di riserva anche quando il server risponde «vietato» (403/401/451) all'accesso, all'apertura dell'app
  (al massimo ogni 10 minuti) e sul canale; un canale «vietato» con l'accesso che va non fa cambiare DNS.
- **ROTAX visibile**: nel battito quale DNS usa ogni lista e l'ultimo cambio con il motivo (niente indirizzi): il pannello lo mostra in
  «DNS e server» e in «Online ora».

## Prova — scorta a scelta e liste complete (14 dicembre 2026)

- **Scorta prima di partire** (solo TV in diretta): 3, 5, 6, 7 o 8 secondi, decisa dal pannello (voce `p.start`). Vale alla partenza e
  dopo un blocco; il lettore non la allunga più da solo. Di serie «Automatica»: tutto come nella 3.6.6.
- Con la scorta in secondi la **Modalità semplice** non impone più gli 8 secondi: resta solo il modo di reagire ai blocchi (riapre lo
  stesso canale prima di cambiare formato o versione).
- **Tolleranza ai cali del server** (voce `p.solid`, spenta di serie, solo diretta in TS): se il server chiude o tace, XC si riattacca
  allo stesso canale mentre va avanti il video già scaricato; riempimento dolce (1%) fino a 10 secondi; Wi-Fi sveglio durante la visione.
- **http di serie** (voce `net.scheme` del pannello): l'app usa l'indirizzo dei server così come lo dà il pannello e non passa più a
  https da sola. Con «Automatico» torna il comportamento della 3.6.6 (prova l'https del server); «https» lo decide il pannello.
- **Liste**: se film o serie non arrivano, gli altri pezzi si scaricano lo stesso e quello mancato si richiede una volta alla fine.

## 3.6.6 — ritorno alla 3.6.4 (13 dicembre 2026)

- La 3.6.5 («modalità pulita») sulle TV dei primi clienti era lenta ad aprirsi e si bloccava. Questa versione riporta
  l'app esattamente com'era la 3.6.4 (con FFmpeg per l'audio): nessuna delle modifiche della 3.6.5 è rimasta.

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
