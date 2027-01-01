# Novità di Kairos XC

## 4.1.41 — per tutti (1 gennaio 2027): le prove 4.1.38, 4.1.39 e 4.1.40 insieme, e l'aggiornamento che dice a che punto è

(Il numero 4.1.42 è una versione per tornare indietro alla 4.1.36.) Il titolare: «Pubblica per tutti».

1. Tutto quello delle prove 4.1.38, 4.1.39 e 4.1.40 (qui sotto e più giù): lista ridotta, film che si riparano da soli, il motivo delle chiusure, ricerca nuova.
2. **Schermata dell'aggiornamento**: la percentuale si vede sempre; se lo scaricamento si ferma dice perché; appena il file è pronto si apre l'installazione
   (`UpdState.screen`; prove: `UpdStateTest`).

## 4.1.40 — prova (1 gennaio 2027): la ricerca nuova

Il titolare: la parola in qualunque punto del titolo, la parola scritta male, i titoli suggeriti; «premo invio mi apre il primo risultato, toglilo».
Contiene tutta la 4.1.39. La regola è la stessa della Kairos Pro 2.8.63.

1. **Parole in qualunque ordine e senza accenti** anche per film e serie, con davanti i titoli più giusti (`SearchRule.rank`; prove: `SearchRuleTest`).
2. **Parola scritta male**: «anellli» trova «Anelli», ma si prova solo se con le parole giuste non c'è niente (`SearchRule.fuzzy`). Non vale nell'Area riservata.
3. **Titoli suggeriti**, al massimo cinque, sotto la casella: sceglierne uno completa la scritta, non apre niente.
4. **Invio** chiude la tastiera e il cursore resta sulla casella, anche dentro Film, Serie e Area riservata (`EnterBox.kt`).

## 4.1.39 — prova (31 dicembre 2026): l'app dice perché si è chiusa, e il permesso degli aggiornamenti è obbligatorio

Il titolare: «la XC prova si riavvia da sola durante la visione dopo 50 minuti»; «metti solo Apri, scelta obbligatoria». Contiene tutta la 4.1.38.

1. **Perché si è chiusa.** Se l'app cade o la chiude Android mentre si usa, all'avvio dopo scrive al pannello il motivo, la memoria libera, il canale e da
   quanti minuti si guardava (`Chiusura.kt`; prove: `ChiusuraTest`). Mai il testo dell'errore. Questa versione non corregge il riavvio: serve a trovarne la causa.
2. **«Aggiornamenti automatici»: solo «Apri»**, e INDIETRO non la chiude. Dopo tre volte senza riuscirci, o se la TV non ha quella schermata, si entra lo stesso.

## 4.1.36 — per tutti (30 dicembre 2026), stesso codice della prova 4.1.34

(I numeri 4.1.35 e 4.1.37 sono versioni per tornare indietro.) Il titolare: «Pubblica tutto pannello e tutte le applicazioni, per tutti i clienti
in modo obbligatorio».

## 4.1.34 — prova (30 dicembre 2026): l'immagine che si ferma con l'audio che va, corretta alla causa

(I numeri 4.1.32 e 4.1.33 sono versioni per tornare indietro.) Il titolare: «trova la causa, sistema tutto una volta per sempre»; «sistema anche
XC». Contiene tutta la 4.1.31. «Come MirkoTeam», «Come MaxPlayer» e tutti i tempi restano come sono.

1. **I canali TS si leggono un'immagine alla volta.** L'app chiedeva a ExoPlayer di cercare da solo dove comincia ogni immagine
   (`FLAG_DETECT_ACCESS_UNITS`): serve ai pochi canali senza il separatore fra le immagini, ma spezza ogni immagine in più pacchetti, e certi
   decoder si piantano dopo pochi secondi mentre l'audio va avanti. Adesso si legge nel modo normale, e il separatore dove manca lo mette
   l'app. I canali che ce l'hanno non cambiano di un byte. Fino alla 4.1.31 il rimedio partiva dopo, a immagine già ferma
   (`TsRead.kt`, `Players.kt`; prove: `TsReadTest`).
2. **Sulle chiavette da 1 GB** quell'opzione non c'era già più dalla 3.6.2; adesso anche lì il separatore, dove manca, lo mette l'app.
3. **Il pannello la può spegnere** senza un'app nuova: regola `ts.sep` a 0 = lettura della 4.1.31 (`Regole.kt`).

## 4.1.31 — per tutti (preparata il 30 dicembre 2026, stesso codice della prova): l'operatore che dà un indirizzo finto si aggira da soli, e tempi e soglie si cambiano dal pannello

(Il numero 4.1.30 è la 4.1.24 ricompilata, per tornare indietro.) Il titolare: «sfuggire ai blocchi e segnalarmeli subito»; «devi trovare il
modo di modificare le app senza fare sempre gli aggiornamenti»; «non commettere errori con la 31». «Come MirkoTeam», «Come MaxPlayer» e tutti i
tempi restano quelli della 4.1.29, finché il pannello non ne manda altri.

1. **L'indirizzo finto dell'operatore.** Fino alla 4.1.29 l'app passava dal DNS cifrato solo se l'operatore non dava nessun indirizzo o ne dava
   uno impossibile. Certi operatori ne danno uno che sembra vero: lì c'è una pagina di blocco, oppure non risponde nessuno, e la lista o il
   canale non partivano. Adesso, **solo dopo un'apertura andata male**, l'app chiede l'indirizzo anche al DNS cifrato: se è diverso riapre lì, e
   se lì si apre quel server passa da quella strada per sei ore. Due indirizzi diversi da soli non bastano (certi server ne hanno tanti), e se
   nemmeno l'altro va si torna alla strada di sempre. Vale per liste, guida, canali, film e VLC; chi vede bene non fa nessuna domanda in più.
   VLC fa la rete da sé: se un canale non parte, l'app fa una domanda piccola allo stesso server (non un canale: il posto sulla linea non si
   occupa), e se è l'operatore riapre VLC dall'altra strada. Prima quella strada VLC non la prendeva: si passava come opzione che non legge.
   Una risposta del server vero (linea scaduta, occupata, sbagliata) non è mai scambiata per la pagina dell'operatore (`SmartDns.kt`, `Http.kt`,
   `DnsInApp.kt`; prove: `IndirizzoFintoTest`).
2. **Il pannello lo sa.** Riga «indirizzo finto aggirato», problema `info`, esito «risolto», con che cosa c'era all'indirizzo finto. Mai il nome
   né l'indirizzo del server. Due minuti dopo l'app ricontrolla: se l'operatore insiste la riga parte una seconda volta, così il pannello non
   avvisa per un caso. Se è bloccato anche l'indirizzo vero non si dice «aggirato» (`IspProbe.kt`).
3. **Tempi e soglie dal pannello, senza un'app nuova.** Trentaquattro numeri (dopo quanti secondi si lascia un canale nero o fermo, le scorte dei due
   profili, quante prove si fanno, il punto 1 acceso o spento) possono arrivare dal pannello, nella lettura dello stato e nel battito, campo
   `reg`: `{"v": 3, "r": {"nero.go": 6000}}`. L'app non si fida: ogni numero ha un minimo e un massimo, e insieme devono stare in piedi; se uno
   solo è sbagliato si rifiuta tutto. Mentre si guarda non cambia niente: valgono appena si esce dal canale. Versione 0 = i numeri dell'app
   (`Regole.kt`; prove: `RegoleTest`).
4. **Se il cliente vede peggio decide il pannello.** Il titolare: «non mi piace che dopo due blocchi passa alla 29, trova altra soluzione». Se dopo
   almeno mezz'ora di visione i blocchi sono più del doppio di prima, l'app non torna indietro: lo dice al pannello («3|3:blocchi»), che prova un
   rimedio alla volta e lo scrive. Da sola l'app torna alle regole di prima solo se non arriva ad aprirsi per due volte di seguito, perché se no il
   cliente resta fuori («0|3:avvio»). La versione dell'app resta sempre quella. Lo stato è nel battito (`cfg._rg`).

## 4.1.29 — prova (29 dicembre 2026): cinque secondi di nero, chi esce esce davvero, una sola connessione, il pannello interviene durante la visione

(Il numero 4.1.28 è la 4.1.24 ricompilata, per tornare indietro.) Le regole di «Come MirkoTeam», «Come MaxPlayer» e `x.fermo` restano come
sono, tranne una: il canale che resta nero quando si apre (punto 8). I tempi di prima, 10 secondi per il TS e 15 per l'HLS, scritti più sotto
nella 4.1.27, non valgono più.

Il titolare, 29 dicembre 2026: «controlla che se il cliente esce realmente e correttamente non rimanga ancora in visione e se apre su altro
dispositivo app gli dica ammessa una sola connessione esci dall'altro dispositivo»; «se il pannello capisce che anche durante la visione il
cliente ha blocchi rotella che gira o altro può intervenire anche durante la visione».

1. **Il «vado via» non si perde più.** Partiva una volta sola: se il Wi-Fi cadeva in quel momento il cliente risultava in visione per altri
   minuti. Adesso, senza risposta, si riprova: tre volte in 7 secondi e poi piano per 4 minuti, così arriva appena torna la rete (dopo quel
   tempo il pannello non conta più la TV da sé); non tiene sveglia la TV e chi esce non aspetta. Ogni richiesta al
   pannello porta due campi nuovi, `sid` (un nome a caso per ogni apertura dell'app) e `sq` (un numero che cresce): così una risposta partita
   prima dell'uscita e arrivata dopo non rimette più la TV in linea. Un pannello che non li conosce li ignora (`Sessione.kt`, `Pulse.kt`,
   `Panel.kt`; prove: `SessioneTest`).
2. **VLC: Home mentre il canale si apre, o fra una riprova e l'altra.** Il canale partiva lo stesso di nascosto e teneva occupata la linea;
   al ritorno restava lo schermo nero. Adesso uscendo non parte più niente e al ritorno il canale, o il film dal suo punto, si riapre
   (`Apertura.kt`, `VlcActivity.kt`; prove: `AperturaTest`).
3. **Davanti a una scritta non si «sta guardando».** Quando il lettore si arrende il collegamento col fornitore si chiude e il pannello lo sa
   subito; se poi l'immagine torna, da sola o con OK, lo si ridice. Dal messaggio dei film è sparito il motivo tecnico (`Annuncio.kt`,
   `PlayerActivity.kt`, `VlcActivity.kt`; prove: `AnnuncioTest`).
4. **Una sola connessione ammessa.** Quando il pannello dice di no il cliente legge il testo del pannello e la scritta resta, anche
   nell'anteprima, dove spariva dopo un attimo. OK richiede il posto subito, e l'app lo richiede da sola ogni 15 secondi finché si libera:
   chiede solo al pannello, il fornitore non si tocca. Da sola smette dopo 10 minuti senza tasti, poi basta OK: una TV dimenticata non deve
   portare via il posto a chi guarda. Una domanda senza risposta non è un sì; alla seconda di fila però il canale si apre, perché un pannello
   spento non deve chiudere fuori nessuno. Adesso chiede il permesso anche VLC, e chi sta già guardando non viene fermato se il pannello non
   risponde (`Attesa.kt`, `Posto.kt`, `Limite.kt`, `LiveActivity.kt`; prove: `AttesaTest`).
5. **Linea già in uso (429, 458, 509) che insiste.** Al posto della rotellina senza fine, dopo circa 40 secondi: «Collegamento rifiutato. La
   linea può essere già in uso su un altro dispositivo: esci da lì e riprova.» Servono almeno tre rifiuti di fila; il 503 non conta, perché è
   il server, e nemmeno la rete che manca. L'app riprova piano, ogni 15 secondi per 10 minuti, poi con OK. Al pannello arrivano la riga
   «linea già in uso: scritta al cliente, riprovo piano» e, quando passa, «la linea si è liberata» (`Occupata.kt`; prove: `OccupataTest`).
6. **Il pannello interviene durante la visione.** Se arrivano impostazioni nuove che contano per il lettore (formato, scorta, qualità, profilo,
   motore, tolleranza) e proprio in quel momento il canale in diretta è in difficoltà, l'app lo riapre da sola una volta con quelle. Se il
   canale va non si tocca niente, e valgono dal canale dopo; se si ferma di nuovo entro 2 minuti dal loro arrivo si usano lì. Mai i film, mai
   più di una volta ogni 2 minuti. Quando un canale entra in difficoltà il battito parte appena si può (uno ogni 15 secondi, come sempre) e
   dice da quanti secondi è fermo (`stats.stuck`). Riga al pannello: «impostazioni nuove del pannello · riaperto» (`Intervento.kt`,
   `Diario.kt`, `Play.kt`; prove: `InterventoTest`, `VistiTest`).
7. **TV spenta con la chiavetta accesa.** Il canale andava avanti per ore. Adesso si ferma, ma solo quando è sicuro: Android deve dirlo due
   volte (schermo spento e dispositivo in standby, oppure schermo spento e HDMI staccato) e per 3 minuti di fila. Allora la linea si libera, il
   pannello lo sa e quando la TV torna il canale riparte da solo; i film riprendono dal loro punto, come dopo Home. **Con un segnale solo non
   si ferma niente**: l'HDMI staccato è un avviso dell'audio e può arrivare con l'immagine a video. Parte solo una riga al pannello, «TV forse
   spenta: segnale non sicuro, la visione continua», e il canale va avanti come prima. Non contano, nemmeno per la riga: un buco più corto, un
   dispositivo che non lo segnala, una TV con l'app dentro (lì l'HDMI è quello della soundbar), l'audio nelle cuffie, le radio, uno stacco dopo
   il quale qualcuno usa il telecomando. Se dopo la riga il cliente usa il telecomando e l'HDMI non torna entro un minuto, su quel dispositivo
   l'HDMI non si guarda più. Riga quando si ferma: «TV spenta: visione fermata, linea libera» (`TvSpenta.kt`, `TvGuardia.kt`; prove:
   `TvSpentaTest`).
8. **Canale nero: si cambia formato dopo 5 secondi, non 10.** Il titolare, per la terza volta: «se il cliente apre un canale non aspetta 10
   secondi, cambia prima il canale… meglio 4/5 secondi e poi se il canale va bene tiene il nuovo ts o hls». Vale da TS a HLS e da HLS a TS, a
   schermo intero e nell'anteprima (i secondi passati lì contano), con i due profili, con `x.vero` e senza profilo. Con `x.fermo` su «off» è tutto
   come prima.
   - A 3 secondi l'app chiede al server se l'HLS c'è, mentre il TS continua a provare; a 5, se è ancora nero e l'HLS c'è, cambia.
     Se il server non ha ancora risposto si aspetta la risposta; se dice che l'HLS non c'è, o che è vietato, il TS non si tocca. Dall'HLS al TS
     non si chiede: sarebbe un collegamento in più, e su una linea da uno solo farebbe danni.
   - Se il server dice subito che il formato aperto non c'è (404, 410, lista rotta) si cambia subito, senza le tre richieste in più
     che il lettore faceva da solo (quasi 4 secondi). Anche senza profilo con l'HLS scelto dal pannello: lì si aspettavano ancora 3 secondi
     (trovato con la TV simulata; prova: `HlsNoTest`).
   - Se il video sta già arrivando si aspettano ancora due secondi, e con «Medio» e «Piano» quelli della loro scorta, ma solo finché cresce. È
     l'errore della 3.5.0, che interrompeva i canali solo lenti: non deve tornare.
   - Se la linea ha un solo collegamento il server dice «occupato» perché lo tiene il nostro TS nero: si chiude e si passa all'HLS lo stesso.
     Trovato con la TV simulata: il TS che taceva si chiudeva solo mentre si chiedeva già l'HLS, il server a volte diceva ancora «occupato» e si
     perdeva più di un secondo. Adesso si chiude appena si decide il cambio, mezzo secondo prima (`Filo.kt`; prova: `FiloTest`).
   - Se il nuovo formato va, si tiene. Tornando sul canale si riparte da quello, ma solo finché l'app resta aperta: sul disco non si scrive
     niente, e dell'Area riservata non resta traccia nemmeno in memoria.
   - Si impara solo se il primo formato ha avuto la sua occasione: nero da 5 secondi, o il server dice che non c'è. Una linea occupata per un
     attimo non insegna niente, e il «Formato» messo dal pannello resta quello.
   - Tornando sul canale con la linea ancora occupata da quello di prima, il formato che andava bene non si butta: si aspetta lì fino a 10 secondi.
     Se quel formato va ma parte piano (4 secondi o più) alla riapertura ha 10 secondi, non 5.
   - Se l'HLS che andava bene non c'è più (404) si dimentica del tutto: la volta dopo il canale è come mai visto, 5 secondi e non 7 (trovato con la
     TV simulata).
   - Un canale con l'HLS vietato (403) non toglie più il cambio agli altri canali della stessa linea, se lì un HLS si è già visto: il canale nero dopo
     restava nero (trovato con la TV simulata).
   - Immagine vista e poi ferma: resta com'era. Quando il server tace alla domanda e intanto si passa all'HLS dopo 10 secondi, l'appunto «non si sa» si
     scrive come prima (si era perso, trovato con la TV simulata).
   - Se non va nessuno dei due un cambio solo, poi si riprova come sempre: niente avanti e indietro.
     Senza profilo, se tutti e due i formati non ci sono, la scritta resta «Canale non disponibile» ed esce prima dei 12 secondi: provando subito l'altro
     formato usciva invece «Riprovo da solo tra poco», con altri tre giri a vuoto (trovato con la TV simulata; `Nero.ends`).
     E un canale che parte da solo a 7 secondi non si lascia più a 6 per un altro formato che non ha risposto, né nell'istante in cui compare la prima
     immagine: finiva in «Canale non disponibile» (`Nero.waits`). Se i dati stanno arrivando si aspetta anche lì, ma non oltre gli 8 secondi quando si
     sa che l'altro formato c'è (otto precisi: si guardava una volta al secondo, e diventavano nove). Un'immagine comparsa tardi ha fino a quattro
     secondi per partire, se i dati arrivano. Con la linea occupata, cambiando formato, il canale non si apre più due volte di seguito.
   - La domanda al server si chiude appena non serve più (canale cambiato, uscita, Home, VPN caduta): non tiene occupata la linea (`Domanda.kt`).
   - L'immagine che si vede e poi si ferma resta com'era: domanda a 3 secondi, cambio a 4.

   Misurato al computer con il codice vero, un lettore e un server finti, **non su una TV**. Dall'OK alla prima immagine, con un profilo, prima e
   adesso: TS nero e HLS buono 27-29 secondi, adesso 7,4 (anteprima 57-59, adesso 7,4); HLS nero e TS buono 17-19, adesso 7,4; TS che non c'è
   (404) e HLS buono 6,2 o mai, adesso 2,6; HLS sempre «occupato» e TS buono fino a 22, adesso circa 8; TS nero e HLS buono su una linea da un
   collegamento che il server conta ancora per 8 secondi 35-37, adesso 14,6. Un canale imparato, riaperto con la linea occupata per 6 secondi, 7,6.
   **Dove si perde qualcosa**: un TS che parte da solo dopo 5 secondi senza dare nessun segno prima. Da fuori è uguale a un canale morto. Se
   l'HLS va, il canale che partiva a 6 secondi parte a 7,4. Se l'HLS è muto o vietato adesso parte quando partiva; se risponde sempre
   «occupato» un TS da 9 secondi la prima volta parte a 36. Un HLS che parte piano, a 7 secondi, con il TS muto la prima volta parte a 40, perché
   il TS non si può chiedere prima. Dalla seconda volta l'app se lo ricorda, finché resta aperta. Un canale che il server accende su richiesta,
   pronto dopo 8-10 secondi, circa 2 in più. Senza profilo restano i 12 secondi in tutto.
   **La scritta «non disponibile»**: quasi sempre esce quando usciva prima, o prima. In uno o due casi difficili su cento, quasi tutti con
   nessuno dei due formati buono e una linea da un collegamento solo, esce ancora dopo, di solito di qualche secondo (`Nero.kt`, `Domanda.kt`, `Riapri.kt`, `Players.kt`,
   `PlayerActivity.kt`, `LiveActivity.kt`; prove: `NeroTest`, `HlsNoTest`, `DomandaTest`).
9. **Il «sì, puoi guardare» finisce con la visione.** Per 2 minuti valeva anche per chi era tornato ai menu: se intanto un'altra TV prendeva il
   posto e la prima riapriva lo stesso canale, guardavano in due con un abbonamento da una connessione. Adesso chi lascia la visione richiede il
   permesso; resta buono per le riaperture dell'app, l'anteprima allargata e il passaggio a VLC (`Pulse.kt`, `StreamOnce.kt`,
   `LiveActivity.kt`; prove: `StreamOnceTest`).

Corretti insieme:
- quando il nome del server non si trova, la riga che arriva al pannello non lo porta più scritto (`PlayerActivity.kt`; prova: `FixLadderTest`);
- **VLC, i secondi per partire non contano più le attese che non sono del canale.** Con la VPN obbligatoria giù, o senza internet in casa, dopo 12
  secondi usciva «Canale non disponibile», la riprova si fermava e al pannello arrivava un errore del canale. Lo stesso valeva per l'attesa
  del «posso guardare?». E il canale che aspetta la VPN parte appena torna, senza un altro giro (`VlcActivity.kt`; prova: `AperturaTest`);
- **lettore normale senza profilo, lo stesso:** senza internet in casa, o con la VPN obbligatoria giù, resta la scritta giusta e non diventa
  più «Canale non disponibile» dopo 12 secondi; e quando l'app riapre da sola («Riprovo da solo», o la rete che torna) un canale mai partito
  ha di nuovo i suoi secondi: prima la riprova si chiudeva dopo un secondo (`PlayerActivity.kt`; prova: `StartCapTest`).

Corretti nella revisione, rileggendo tutto da capo (29 dicembre 2026):
- **chi si chiude non cancella più quello che ha detto chi si è aperto.** Android chiude la schermata di prima dopo aver aperto quella nuova: un
  film passato dal lettore normale a VLC per il pannello non risultava in visione fino alla fine, e mancavano le sue statistiche. Adesso ogni
  schermata cancella solo il suo (`Voce` in `Annuncio.kt`, `Pulse.kt`, lettori e riquadro; prove: `AnnuncioTest`);
- **dietro «linea già in uso» i tentativi da soli non sono «sta guardando»**, a schermo intero e nel riquadro: ogni 15 secondi il cliente
  tornava in visione davanti alla scritta e si teneva il posto. Il riquadro che si ferma adesso lascia il posto, e prima di riprovare da solo lo
  richiede; la sua scritta dice anche che cosa fa OK (`PlayerActivity.kt`, `LiveActivity.kt`; prove: `AnnuncioTest`);
- **VLC, con il pannello lento a dire «puoi guardare»** dopo 12 secondi usciva «Canale non disponibile» e il sì arrivato dopo non apriva più
  niente. E quello che VLC dice mentre si sta fermando non si ascolta più: riportava la rotellina sopra la scritta, diceva «sta guardando» a
  chi era già uscito, e un errore del canale di prima faceva riaprire quello nuovo (`VlcActivity.kt`; prove: `AperturaTest`);
- **liste aggiornate mentre l'app era in sfondo.** Al ritorno il numero del canale è cambiato: VLC restava nero senza una parola, il lettore
  normale diceva «Canale non più disponibile» o poteva aprirne un altro. Adesso il canale si ritrova dalla sua chiave; se non c'è più lo si dice
  (`Db.kt`, `VlcActivity.kt`, `PlayerActivity.kt`; prove: `AperturaTest`);
- **canale cambiato dentro VLC che poi non va:** si tornava al canale di partenza con la scritta «non risponde». Adesso il lettore normale apre
  quello scelto dal cliente (`VlcActivity.kt`, `PlayerActivity.kt`; prove: `AperturaTest`);
- **lettore normale, una sola apertura.** Home e rientro dopo un secondo aprivano il film due volte; una riprova in programma per il canale di
  prima (rete tornata, VPN, «Riprovo da solo») poteva aprire quello vecchio, o due volte quello nuovo. Con una sola connessione sulla linea era
  un rifiuto sicuro. E l'attesa del permesso prima di una riprova non conta nei secondi per partire (`PlayerActivity.kt`; prove: `AperturaTest`,
  `StartCapTest`);
- **VPN obbligatoria caduta:** il riquadro dell'anteprima continuava fuori dal tunnel, e con OK davanti alla scritta anche lo schermo intero, per un
  secondo. Adesso no (`LiveActivity.kt`, `PlayerActivity.kt`; prove: `AperturaTest`);
- riquadro fermo: il controllo di ogni secondo si spegne davvero; una radio nel riquadro va anche a schermo spento, come a schermo intero
  (`LiveActivity.kt`; prove: `AperturaTest`, `TvSpentaTest`).

Corretti dopo la prova sulla TV simulata (29 dicembre 2026):
- **VLC, internet che manca mentre si apre il canale.** Se la rete tornava durante la pausa fra una riprova e l'altra usciva lo stesso «Canale non
  disponibile», la riprova si fermava, il canale non ripartiva più e al pannello arrivava un errore del canale. E dopo un paio di minuti senza
  rete VLC smetteva di provare. Adesso fa come il lettore normale: «Connessione assente. La visione riprende da sola appena torna la rete.», non
  consuma i tentativi, e appena la rete torna riapre (`SenzaRete` in `Apertura.kt`, `VlcActivity.kt`; prove: `AperturaTest`);
- **un collegamento alla volta col fornitore.** Quando il server resta collegato ma non manda più niente, l'app riapriva il canale mentre il
  collegamento di prima restava aperto fino a 8 secondi: due insieme, e con una sola connessione sulla linea è un rifiuto. Lo stesso, per un
  attimo, a ogni cambio di canale. Adesso prima si chiude quello vecchio e poi si apre quello nuovo (al massimo un quarto di secondo di attesa),
  e chi esce mentre il server tace libera la linea subito. Era così anche nella 4.1.24. VLC fa per conto suo (`Filo.kt`, `Players.kt`,
  `BaseActivity.kt`; prove: `FiloTest`);
- **un canale lasciato che si ricollegava da solo.** Se si cambiava canale, si usciva o l'app riapriva proprio mentre il canale di prima si stava
  riattaccando a un server caduto, quello non capiva di essere stato lasciato: un secondo dopo riapriva un collegamento per nessuno, che restava
  lì fino a 8 secondi accanto a quello nuovo. Adesso smette subito. Era così anche nella 4.1.24 (`Filo.kt`; prove: `FiloTest`);
- **uscita con la rete spenta più a lungo.** Con la rete giù per 40 secondi i tre tentativi del «vado via» finivano prima, e il cliente risultava
  collegato per altri minuti. Adesso arriva appena la rete torna, fino a 4 minuti dall'uscita (`Saluto` in `Sessione.kt`, `Pulse.kt`; prove:
  `SessioneTest`);
- **«linea già in uso», a schermo intero e con un limite di visioni.** Dietro la scritta l'app richiede il posto ogni 15 secondi, e il pannello vero
  quando dice sì segna subito «sta guardando»; il fornitore rifiutava di nuovo e l'app non diceva più niente. Così il cliente davanti alla
  scritta risultava in visione quasi sempre e si teneva il posto. Adesso dopo ogni tentativo andato male il pannello lo sa subito
  (`StreamOnce.kt`, `Limite.kt`, `Panel.kt`, `PlayerActivity.kt`, `VlcActivity.kt`; prove: `StreamOnceTest`).
   - Senza profilo, se il server vieta l'HLS (due «no» di fila) si torna subito al TS con i suoi secondi interi: prima si richiedeva l'HLS fino a
     «Canale non disponibile», anche se il TS era solo lento a partire (`PlayerActivity.kt`).

## 4.1.27 — prova (26 e 27 dicembre 2026): la 4.1.26 riguardata da capo prima di darla a tutti

**Immagine ferma: via la memoria dei 14 giorni** (il titolare, 26 dicembre 2026: «Togli la memoria»). La 4.1.26 si ricordava, canale per
canale, quale rimedio era servito e la volta dopo partiva da lì. MirkoTeam non lo fa, e le eccezioni che servivano a tenere in piedi quella
memoria creavano guai nuovi a ogni revisione. Tolta tutta: meno codice e meno casi (`Fermo.kt`, `FermoFmt.kt`, `FermoMemo.kt`, `Players.kt`,
`PlayerActivity.kt`; prove: `FermoTest`, `FermoFmtTest`). I ricordi della 4.1.26 si cancellano da soli al primo avvio. Tutto sotto la voce
`x.fermo`: con `off` l'immagine ferma si tratta come nella 4.1.24. Dove c'è scritto «seconda revisione» è una correzione del 27 dicembre
sera, dopo un altro controllo fatto da capo. Dove c'è scritto «28 dicembre» è un ritocco dopo il terzo controllo: due angoli del cambio
canale chiusi nel codice, il resto sono frasi di queste novità dette giuste. Il punto 14 viene dalla prova sulla TV simulata. Dove c'è
scritto «28 dicembre sera» è una correzione fatta dopo il quarto controllo e dopo la prova sulla TV simulata del punto 15. Dove c'è
scritto «quinto controllo» o «sesto controllo» è una correzione del 28 dicembre, fatta dopo altri due controlli: riguarda solo i conti
del punto 15 e il nome degli appunti.

**Area riservata: il PIN una volta sola** (il titolare, 29 dicembre 2026: «il pin sia inserito una sola volta per accedere all'area
dedicata»). Si mette per entrare; dentro canali, film ed episodi si aprono subito. Uscendo dall'area, o quando l'app va in sfondo, l'area si
richiude e la volta dopo il PIN si rimette. «Cambia PIN» chiede sempre quello attuale. Nel resto dell'app i contenuti per adulti continuano a
non comparire (`Area.kt`, `AreaActivity.kt`, `DetailActivity.kt`).

**«Formato HLS» acceso e canale nero** (il titolare, 29 dicembre 2026, con il video di un'anteprima nera: «già attivato hls e non va»). Dove il
server l'HLS non lo dà, l'anteprima e lo schermo intero con un profilo richiedevano sempre lo stesso HLS, e il canale restava nero anche se in
TS andava. Adesso, se quel canale in HLS non è mai andato, l'app passa da sola al TS: subito se il server dice che non c'è (404, 410, lista
rotta), al secondo rifiuto di fila (401, 403) o se il server non risponde, dopo 15 secondi se si apre e resta muto. Se la linea risulta
occupata (429, 458, 503, 509) si aspetta, perché di solito è il canale di prima; ma se dopo 15 secondi dalla prima risposta non è ancora
passata si prova il TS anche lì: c'è chi risponde «occupato» solo all'HLS, e il canale restava nero per sempre. Quelle attese non contano come
errori e l'anteprima non si ferma prima; vale anche se gli «occupato» sono mischiati ad altri errori. Un collegamento alla volta; allargando
l'anteprima si continua dal TS, o dal conto dei secondi già cominciato. Se nemmeno il TS va si torna all'HLS e il TS si riprova dopo 1, 4, 9,
15 minuti. Il canale scelto dopo riparte dall'HLS, com'è scritto nel pannello. Dal TS all'HLS non cambia niente. Con `x.fermo` su `off` è come
nella 4.1.24 (`Riapri.kt`, `Players.kt`, `LiveActivity.kt`, `PlayerActivity.kt`; prove: `HlsNoTest`).

Corretti dopo l'ultimo controllo del codice (29 dicembre 2026):
- secondo OK molto svelto su un canale nuovo: allo schermo intero passava quello che si sapeva dell'HLS del canale di prima;
- HLS muto e anteprima allargata: i 15 secondi continuano da quelli già passati, non ricominciano;
- HLS che non c'è e TS rifiutato (linea in uso altrove): adesso esce «Collegamento rifiutato», prima restava la rotellina. Se l'HLS era
  muto i rifiuti si contano solo dopo 40 secondi, perché può essere lui a tenere ancora la linea;
- HLS che non c'è e TS con il video nero: partono i rimedi del TS. Una radio che va in TS resta in TS;
- passaggio al DNS di riserva: il TS si può provare subito, senza la pausa di un minuto del server vecchio;
- «occupato» già passato: un singhiozzo solo non fa più lasciare un HLS che si vede;
- con «Come MirkoTeam» senza `x.vero` e tutti e due i formati occupati la scritta esce, dopo 40 secondi;
- schermata ricreata da Android: niente seconda riga «altro formato» al pannello;
- anteprima senza profilo e pezzi dell'HLS che non si leggono: si prova il TS invece di fermarsi;
- «Reimposta PIN» con il cliente dentro l'Area riservata: la schermata si chiude e si rientra con il PIN nuovo. Prima il PIN giusto non
  apriva più niente.

1. **Ogni canale si apre sempre dall'indirizzo normale**: quello del profilo, o il «Formato» scelto dal pannello. Lo stesso dall'anteprima: il
   video che va si allarga e basta, senza una seconda apertura.
2. **Il cambio da solo resta, dentro la visione, ma prima si chiede, e solo se un'immagine si vede.** Se il canale appena aperto mostra la
   prima immagine e resta fermo da 3 secondi, l'app chiede al server se l'HLS c'è davvero (la lista e l'inizio di un pezzo di video), mentre
   il TS continua. Se c'è, a 4 secondi si passa all'HLS (il titolare, 27 dicembre: «un cliente 10 secondi non aspetta e cambia canale»). Se
   non c'è (404, 403, muto) il TS ha i suoi 10 secondi di sempre.
   - **Schermo ancora nero, nessuna immagine: il canale si sta aprendo.** Niente domanda e niente cambio a 4 secondi: per i primi 10
     secondi è tutto come nella 4.1.24. Prima anche lì si cambiava a 4 secondi, e un canale che sarebbe partito da solo ricominciava da
     capo. Passati i 10 secondi cominciano i rimedi, e il primo è l'altro formato (la 4.1.24 riapriva lo stesso indirizzo). Costa quando il
     TS è nero solo al primo collegamento e l'HLS risponde ma è guasto: la prima volta l'immagine arriva dopo 25-28 secondi (4.1.24:
     12-14); poi c'è l'appunto e sono 13-14 secondi, come nella 4.1.24.
   - **Un'anteprima che andava già da un paio di secondi** (più di 50 immagini mostrate), allargata a schermo intero, non è un canale
     appena aperto: se si ferma ha i suoi 10 secondi. Se andava da meno vale come appena aperto, e a 4 secondi si cambia.
   - Se per rispondere il server ha chiuso il TS e il TS intanto era partito, si richiede il TS: non si passa all'HLS.
   - Il passaggio all'HLS si fa dopo 0,8 secondi con tutti e due i profili (seconda revisione). Con «Come MaxPlayer» erano 2 secondi:
     l'HLS arrivava 1,2 secondi più tardi.
3. **L'altro formato è una prova.** Ha circa 10 secondi per far vedere qualcosa, anche se resta fermo sulla prima immagine (prima 6: un HLS
   buono ma lento a partire si scartava, e ci si tornava dopo 50 secondi). Se non va si torna all'indirizzo di partenza. Se ha mostrato
   qualcosa si lascia dopo due aperture vuote di fila o tre guai in un quarto d'ora. Niente avanti e indietro: ci si torna solo se quello di
   partenza va peggio, o dopo una pausa che si allunga (1, 4, 9, 15 minuti); appena tornati ci si resta almeno 90 secondi (prima 5 minuti).
   - **L'HLS messo dopo 4 secondi che poi fa la rotellina non tiene più lì per sempre.** Lì il TS non aveva avuto i suoi 10 secondi: fra i
     guai contano anche le fermate corte (4 secondi di rotellina o di immagine ferma), e alla terza in un quarto d'ora si torna al TS. Se
     il TS è fermo davvero, dopo i suoi 10 secondi si torna all'HLS, e da lì le fermate corte non contano più: un solo giro per apertura,
     con un buco di 18-21 secondi.
   - **Contano anche le fermate più corte, se sono tante** (seconda revisione): tre fermate passate da sole in un minuto, e si torna al
     TS. Prima sotto i 4 secondi non contavano mai: con un HLS che va 8 secondi e ne fa 3 di rotellina ci si restava a ogni apertura, con
     432 secondi di immagine su 600. Ora 575-576 la prima volta, poi 594 come la 4.1.24. Dove il TS è fermo davvero costa un giro in più:
     414-427 secondi su 600 al posto di 432.
     - **Quanto deve durare una fermata per contare** (corretto il 28 dicembre: qui c'era scritto «da 2 secondi o più», e per la
       rotellina non era vero). L'app guarda una volta al secondo e conta la fermata che prende due controlli di fila. Una rotellina da
       2 secondi in su conta sempre; fra 1,1 e 1,9 secondi conta solo se cade a cavallo di due controlli; fino a 1 secondo mai.
       Un'immagine ferma con l'audio che va conta sempre da 2,9 secondi, a volte da 2, mai sotto. Esempio: TS fermo davvero, HLS che va
       8,3 secondi e fa 1,2 secondi di rotellina. La regola scatta: 241-243 secondi di immagine su 300 (senza sarebbero 256), e la
       seconda apertura mostra l'immagine a 13,7-14,9 secondi (7,7).
     - **Dopo che l'HLS si è lasciato così, l'apertura seguente costa di più.** Resta un appunto: di un giorno se erano rotelline, di tre
       se era l'immagine ferma. Dove il TS parte da solo va bene (è il «poi 594 come la 4.1.24»). Dove il TS è fermo davvero, alle
       aperture dopo non si cambia più a 4 secondi. Con l'appunto di un giorno l'immagine arriva a 13,7-14,9 secondi (senza appunto 7,7).
       Con quello di tre giorni l'HLS non è più il primo rimedio: 21,7 secondi con «Come MirkoTeam» senza `x.vero` (lì è il secondo),
       29,7-32,9 negli altri casi (lì è l'ultimo), e chi guarda per 12-20 secondi non vede niente. L'appunto si toglie solo quando, dopo i 10 secondi del TS, l'HLS passa dieci
       controlli di fila con l'immagine in movimento (l'app guarda una volta al secondo, e un secondo in cui l'immagine si è mossa
       solo in parte conta): con un HLS che va meno di 8 secondi fra una fermata e l'altra non succede. Con uno che ne va 8,3 sì:
       l'appunto si toglie dentro la stessa visione, l'apertura dopo torna a 7,7 secondi e rifà lo stesso giro (203-215 secondi di
       immagine su 300 a ogni apertura). La 4.1.24 questi canali non li mostra mai; solo con «Come
       MirkoTeam» senza `x.vero` li mostra, dopo 25,7 secondi.
     - **Due correzioni provate il 28 dicembre e tolte, con i numeri della simulazione.** (1) Contare la durata vera della fermata, mai
       sotto i 2 secondi (numeri in media sui quattro profili e su tre ritmi di fermate, una ogni 8, 13 e 20 secondi). Con il TS fermo
       davvero e rotelline da 1,2-1,8 secondi era meglio: 255-266 secondi di immagine su 300 contro 242-264, e le aperture dopo a 7,7
       secondi contro 9,9. Ma dove il TS sarebbe partito da solo quell'HLS non si lasciava più, a ogni apertura: 255-266 secondi su 300
       contro 274-278 la prima volta e 279-294 dopo (4.1.24: 294). (2) Scrivere sempre
       l'appunto di un giorno, così l'HLS resta il primo rimedio. Con il TS fermo davvero le aperture dopo arrivavano a 13,7-14,9 secondi
       al posto di 21,7-32,9. Ma un TS che va solo con l'altra lettura o con la decodifica software, alle aperture dopo, finiva per primo
       sull'HLS che si ferma: su 48.000 canali a caso più di 10 secondi di immagine in meno in 41 e in più in 13 (sugli altri due
       insiemi da 48.000: 47 e 1, 77 e 8), fino a 38 secondi di immagine su 300 al posto di 271.
4. **Sul disco resta solo che cosa NON serve, e adesso si scrive subito**: «qui l'altro formato non va» per tre giorni, «non ha risposto, o
   non è servito» per uno. Con l'appunto quel canale non si cambia più dopo 4 secondi: il TS ha i suoi 10. Prima si scriveva solo dopo dieci
   secondi buoni con il TS, e chi guarda un canale per mezzo minuto e cambia rifaceva la stessa prova fallita a ogni apertura. Si scrive:
   - quando l'HLS si lascia. Un caso solo aspetta ancora (seconda revisione): se il TS non ha mai mostrato niente e l'HLS sì, l'appunto
     si scrive quando poi il canale va senza l'HLS. Scritto subito, la volta dopo faceva aspettare di più prima di arrivare all'unico
     formato che ogni tanto funziona;
   - quando il server alla domanda risponde «no» oppure «occupato». Dal 28 dicembre sera il «no» ha un nome suo sul disco
     (`deny-hls`), che vale un giorno come l'altro e per il lettore è la stessa cosa; serve solo ai conti del punto 15. Dal quinto
     controllo quel nome lo prende solo un «no» sicuro: il server rifiuta con un codice 4xx che non vuol dire «occupato» (404, 410, e
     dal sesto controllo anche 400, 401, 405 e gli altri), oppure al posto della lista manda una pagina. Un «no» che può passare da
     solo (errore del server, nessuna risposta in 8 secondi, collegamento rifiutato o caduto, risposta vuota) lascia l'appunto di
     «occupato»;
   - quattro secondi dopo il cambio, se l'HLS non si muove ancora (seconda revisione). Si toglie se l'HLS si muove entro 7 secondi dal
     cambio; se no resta: anche se poi parte, a un canale che sarebbe partito da solo il cambio non ha fatto guadagnare niente. Prima si
     scriveva solo a 7 secondi, e chi guarda un canale per 9-11 secondi se ne andava prima e rifaceva lo stesso cambio a ogni apertura.
     Con «MirkoTeam Medio» e «Piano» (5 e 8 secondi di scorta prima di partire) i due tempi si allungano di 2,5 e di 5,5 secondi: lì l'HLS
     parte più tardi solo per la scorta;
   - quando per rispondere il server ha chiuso il TS: lì la domanda costa una riapertura. Solo sul canale a cui la domanda è stata fatta
     (seconda revisione: se il cliente cambiava canale subito dopo la domanda, l'appunto finiva sul canale nuovo).

   Dal quinto controllo c'è un terzo nome, `slow-hls`: «oggi qui l'HLS messo dall'app non ce l'ha fatta». Lo scrive il controllo dei
   sette secondi dopo il cambio (dal sesto controllo: a quattro secondi non si sa ancora, e lì il nome è quello di «occupato»), e lo
   scrive l'app quando lascia l'HLS senza una prova contro di lui (non è partito in tempo, linea occupata troppo a lungo, errore che
   può passare). Prima in questi casi il nome era quello di «occupato». Vale un giorno, e per il
   lettore i tre nomi sono la stessa cosa: servono solo ai conti del punto 15. Fra i tre, uno che sa di più non si cambia con uno che
   sa di meno: il «no» sicuro del server resta anche se poi l'HLS provato dall'app non parte. «Qui l'altro formato non va» (tre
   giorni) si scrive e si cambia come prima.

   L'appunto si toglie da solo se poi il TS resta fermo i suoi 10 secondi e l'HLS va.
5. **Linee con un solo collegamento**: una risposta «occupato» dopo un HLS dell'app si aspetta fino a 40 secondi, con pause da 2 a 5, e non conta
   per «Canale non disponibile»: con «Come MirkoTeam» senza `x.vero` il messaggio usciva anche su canali che si riprendevano. Se il server
   chiude il TS per rispondere alla domanda del punto 2, quella caduta non conta.
6. **Un TS lento ha il suo tempo** (25 secondi) anche se prima andava l'HLS.
7. **La radio con la copertina che cambia ogni qualche secondo non è un'immagine ferma**: valgono i 10 secondi della 4.1.24.
8. **La schermata rossa «CANALE NON DISPONIBILE» solo quando l'app si è fermata davvero.** Finché scrive «Riprovo da solo» c'è il riquadro
   di testo della 4.1.24.
9. **«Canale non disponibile» mai prima della 4.1.24, e mai mentre si cambia formato.** Un canale mai visto ha 10 secondi a ogni tentativo
   (prima 10 e poi 6: con un indirizzo solo il messaggio usciva dopo 32 secondi, nella 4.1.24 dopo 44). Con un indirizzo solo restano
   anche le pause del profilo fra un tentativo e l'altro (seconda revisione): con «Come MaxPlayer» il messaggio usciva dopo 53 secondi,
   nella 4.1.24 dopo 55; ora dopo 55. E il messaggio non esce nel momento in cui si passa all'HLS che il server ha appena detto di avere
   (usciva dopo un server irraggiungibile per 12-20 secondi). Guardato sui casi fissi della simulazione (15.792 aperture): nessun
   messaggio in più e nessuno prima della 4.1.24.
10. **Le pause lunghe solo se non si vede niente.** Un TS che cade ogni 5-9 secondi, con un HLS dal formato rotto («Come MirkoTeam» senza
    `x.vero`): le pause crescevano fino a 30 secondi. Ora, se fra un guaio e l'altro il canale si vede, restano quelle del profilo.
11. **«Come MirkoTeam» senza `x.vero`: con l'appunto «l'HLS non va» l'HLS è il secondo rimedio**, dopo un tentativo sul TS (seconda
    revisione). Lì il profilo passava già da solo all'altro formato al secondo guaio. Per ultimo, com'era all'inizio, con un appunto
    sbagliato (l'HLS è tornato buono) e il TS fermo ci si arrivava dopo 30 secondi (4.1.24: 26), e dopo 53 su una linea con un posto
    solo (4.1.24: 21). Per primo, com'era dopo la prima correzione, un HLS che si sa guasto si riprovava a ogni apertura prima del TS:
    con un TS che va al secondo collegamento erano 25,8 secondi ogni volta (4.1.24: 12,8). Ora, per secondo: 12,8 dalla seconda
    apertura; con l'appunto sbagliato e il TS fermo 22 secondi su una linea libera (4.1.24: 26) e 38 su una linea con un posto solo
    (4.1.24: 21), una volta, poi l'appunto si toglie.
12. **La decodifica software non si salta più dopo un HLS guasto** (seconda revisione). Quel rimedio guarda com'è fatto il video del TS.
    Se toccava a lui subito dopo l'altro formato, che non aveva mostrato niente, non lo sapeva e si saltava: un canale che andava solo con
    la decodifica software non ci arrivava mai. Ora vale l'ultimo video visto sul TS.
13. **Cambio canale: i guai del canale di prima non contano più** (seconda revisione). Fra la scelta del canale nuovo e la sua apertura
    passa un attimo. Se in quell'attimo il canale di prima cadeva o si fermava, il canale nuovo si apriva due volte e partiva con un
    tentativo già contato. Succedeva anche nella 4.1.24; con `x.fermo` spenta resta com'era.
    - Due angoli chiusi il 28 dicembre. Se il canale scelto non si può aprire (tolto dall'elenco, o per adulti fuori dall'Area
      riservata) esce la scritta e dietro resta il canale di prima: se si ferma adesso si riapre, come nella 4.1.24 (con la correzione
      qui sopra restava fermo sotto la scritta). Con la VPN obbligatoria spenta no, apposta: lì il canale di prima non si riapre fuori
      dal tunnel, e fra 5 secondi l'app riprova il canale scelto. E mentre il canale nuovo si prepara l'app non chiede più al server
      l'HLS del canale di prima: una risposta lenta poteva passare per quella del canale nuovo, e portarlo su un HLS che non ha.
    - Un terzo angolo, chiuso il 28 dicembre (lo aveva trovato l'ultimo controllo). Se in quell'attimo il canale di prima dava un
      guaio di quelli che arrivano una volta sola (un errore del lettore, il flusso che si chiude) e poi il canale scelto non si poteva
      aprire, quello di prima restava fermo dietro la scritta: il guaio era stato buttato via e nessun controllo lo rivedeva. Ora l'app
      lo tiene da parte e, uscita la scritta, lo rifà: il canale di prima si riapre, come nella 4.1.24. Nei 1.120 casi del revisore
      cambiano 48 righe, tutte di quei due guasti: il canale di prima mostra 57-59 secondi dei 60 dopo la scritta (prima 0; la 4.1.24
      57-60). Nessuna riga peggiora, nessun messaggio in più, e con `x.fermo` spenta le 7.120 righe sono quelle della 4.1.24.
      Nell'app vera quell'attimo è una lettura dell'archivio, qualche decina di millisecondi: è un caso raro.
    - Tolto anche un numero che non serviva: quando gira l'indirizzo di partenza la risposta a una domanda vecchia è già fuori gioco
      perché l'app non sta più aspettando, e una domanda nuova prende comunque un numero nuovo.
14. **Un fotogramma perso mentre l'immagine si ferma non toglie più il cambio a 4 secondi** (28 dicembre, trovato sulla TV simulata).
    Se il decoder butta fotogrammi l'app lo prende per «vivo e in ritardo» e gli lascia i 10 secondi di sempre, senza domanda e senza
    cambio. Ma bastava un fotogramma solo, e uno o due si perdono anche nel momento in cui l'immagine si ferma. In quell'apertura niente
    domanda: il TS aveva i suoi 10 secondi e all'HLS si arrivava dopo, con i rimedi. Sulla TV simulata è successo in 6 aperture su 265
    di un canale con il TS fermo e l'HLS buono: l'immagine arrivava 6-7 secondi più tardi delle altre volte. Nessun messaggio, niente
    di perso.
    - Ora il decoder è «vivo e in ritardo» solo se butta fotogrammi **in almeno due secondi fermi diversi** (l'app guarda una volta al
      secondo). Uno che lo è davvero ne butta a ogni secondo, e lo si sa prima della domanda.
    - Nella simulazione, a cui per questa prova ho aggiunto il contatore dei fotogrammi buttati (TS fermo sulla prima immagine, HLS
      buono che parte in 1,8 secondi, un fotogramma buttato nel primo secondo fermo): prima l'HLS si apriva a 11,8-13 secondi e
      l'immagine arrivava a 13,7-14,9; ora a 5,8 e a 7,7, come senza quel fotogramma. Un decoder che ne butta 10 al secondo ha ancora
      i suoi 10 secondi, senza domanda: uguale a prima.
    - **Che cosa cambia insieme.** In quelle aperture torna il cambio a 4 secondi anche per un TS che sarebbe partito da solo, come in
      tutte le altre aperture: è il prezzo scritto nei limiti qui sotto. Prima, per caso, lì aveva i suoi 10 secondi. Con un fotogramma
      buttato a ogni immagine che si ferma (il caso peggiore), su 48.000 canali a caso con due aperture da cinque minuti: rispetto a
      prima più di 10 secondi di immagine in più in 2.209 canali e in meno in 1.790, e di questi 1.322 sono canali con la prima
      immagine ferma che sarebbero partiti da soli. Le righe sono le stesse, una per una, di quando non si butta nessun fotogramma.
    - Limiti. Due fotogrammi persi a cavallo di due controlli contano come due secondi: lì resta come prima, 10 secondi e poi i rimedi.
      Un decoder che ne butta uno ogni due o tre secondi, e non a ogni secondo, prima non riceveva mai la domanda: ora a volte sì, e
      con uno ogni tre secondi a volte c'è anche il cambio a 4 secondi (dipende da dove cadono i controlli). E non so quanto spesso una
      TV vera perde un fotogramma in quel momento, né se ne perde in più secondi: sulla TV simulata erano uno o due, in 6 aperture su
      265.
    - **Due correzioni per questi limiti provate il 28 dicembre e tolte**, perché spostavano il danno su altri canali. (1) «Vivo e in
      ritardo» solo finché continua: non più se da due controlli non butta altri fotogrammi. Nei 4.316 casi del revisore sistema i due
      fotogrammi a cavallo di un controllo: cambiano 456 righe su 1.056, e in quelle 456 la prima immagine arriva in media a 9,6 secondi
      al posto di 14,6 (facendo la media su tutte le 1.056 righe, 8,7 al posto di 10,9; detto giusto il 28 dicembre sera, prima le due
      medie sembravano delle 456). Nessuna apertura peggiore. Ma con due fotogrammi buttati a ogni immagine che si ferma, a un
      secondo l'uno dall'altro (il caso peggiore),
      su 275.880 canali la prima immagine arriva più di 3 secondi prima in 23.757 aperture e più di 3 secondi dopo in 9.255: sono i TS
      che sarebbero partiti da soli e che lì, per caso, avevano i loro 10 secondi. Con un fotogramma solo non cambia niente. (2) Una
      raffica di 10 o più fotogrammi in un secondo vale «vivo e in ritardo» per tutta la fermata. Rimette a 6,0 secondi il TS che parte
      da solo dopo una raffica (adesso 8,0-10,2), ma con un TS fermo davvero che butta una raffica ogni 4 secondi l'immagine arriva a
      14,6 secondi al posto di 8,0, in 36 aperture su 36. Come butta i fotogrammi un decoder vero (uno, una raffica, a ogni secondo)
      non si sa: si guarda nella prova, nel numero «saltati» delle righe «immagine ferma da 4 s».
15. **«L'app lo dice»: un blocco che l'app cura da sola non conta più come un blocco** (28 dicembre; `Visti.kt`, prove `VistiTest`).
    Fino a qui ogni blocco visto dal cliente (3 secondi senza video) finiva subito nel numero «blocchi visti» dei battiti
    (`stallsVis`), anche quando l'app lo stava già curando passando da sola all'HLS. Il pannello doveva indovinare quali erano già
    risolti, e «Ripara da solo» partiva per blocchi che non erano più un guaio.
    - Ora il blocco si **tiene da parte** finché il passaggio all'HLS fatto dall'app è il primo rimedio in gioco: è già partito,
      oppure è la prossima cosa che l'app farà (canale appena aperto sul TS, immagine ferma ai primi fotogrammi, l'HLS c'è, nessun
      rimedio ancora provato). Quando si sa com'è finita va in uno di tre numeri: **vero** (`stallsVis`, come sempre: l'app non l'ha
      curato), **curato dall'HLS dell'app** (`stallsOwn`, nuovo), **lasciato a metà** (`stallsLeft`, nuovo: il cliente ha cambiato
      canale mentre l'app passava all'HLS; non si sa se bastava, non è né un guaio né una cura).
    - **Nel dubbio il blocco è vero.** Lo è se l'app lascia il suo HLS; se l'immagine riparte da sola o si mette a caricare prima del
      cambio; se il server dice che l'HLS non c'è, adesso o a un'apertura di prima (per un giorno; dal quinto controllo vale per un
      «no» sicuro, e resta anche se intanto l'app ha provato quell'HLS e non è partito); se quel giorno, su quel canale, l'HLS messo
      dall'app non ce l'ha già fatta (sesto controllo: da subito, dopo 3 secondi, finché quell'HLS non va per dieci secondi o passa un
      giorno); se il cliente va via quando l'HLS dell'app ha già avuto 7 secondi senza mostrare niente; alla terza volta di fila che il
      cliente lascia a metà lo stesso canale
      (in FHD, HD o SD è lo stesso canale); se l'app
      cambia versione, scrive «Canale non disponibile» o passa a VLC; se la TV dormiva; e in ogni caso dopo 30 secondi. Un blocco vero
      arriva quindi al pannello al massimo 30 secondi più tardi di prima, con il momento in cui è stato visto. Una rotellina ai primi
      fotogrammi non si tiene mai: lì l'app non cambia formato, e si conta dopo 3 secondi come sempre.
    - Anche le **attese** (`stallsH`) contate mentre l'app prova il suo HLS si tengono da parte: contano solo se il blocco risulta
      vero. Un'immagine ferma al primo fotogramma che l'HLS dell'app rimette in moto non lascia più un'attesa.
    - **Le righe.** Il blocco curato o lasciato a metà lo dice in coda al motivo: «immagine ferma da 4 s · fotogrammi 30 · HLS dell'app:
      ripartita», oppure «… · HLS dell'app: cliente andato via». Quando l'app lascia l'HLS che aveva messo lei per un'immagine ferma
      scrive «… · poi: HLS dell'app lasciato: …», una volta per canale scelto (di nuovo solo se intanto l'HLS era risultato
      «risolto»): è l'unico «no» che l'app dà sul suo HLS. Dopo il cambio a 4 secondi prende il posto della riga «riaperto lo stesso
      canale» di prima; dopo un gradino dei rimedi è una riga in più. Le altre righe sono quelle di prima.
    - **Con `x.fermo` spenta, senza profilo, nei film e con VLC non si tiene mai niente**: i conti sono quelli della 4.1.24, e anche
      il battito, campo per campo: i due numeri nuovi lì non ci sono (28 dicembre sera; prima c'erano, a zero, e la TV simulata l'ha
      segnato). Ci sono, anche a zero, solo dove queste regole sono accese: in diretta, con un profilo e `x.fermo` accesa. VLC e
      l'anteprima non cambiano.
    - **Corretto il 28 dicembre sera**, dopo il quarto controllo e la prova sulla TV simulata. Nessuna di queste correzioni cambia
      quello che il lettore fa a video: cambiano solo conti, righe e battito. Nella simulazione del lettore le 1.379.508 righe sono
      quelle di prima, una per una (in 12.920 cambia solo il nome dell'appunto del «no»); con `x.fermo` spenta 609.876 righe uguali
      a quelle della 4.1.24. (Quinto controllo: qui prima c'era scritto 1.375.192 e 605.560, che erano corti di un file da 4.316
      righe. Le righe erano uguali lo stesso.)
      - *Un blocco già contato fra i veri prendeva la coda «cliente andato via»* se l'app cambiava versione dello stesso canale (per
        esempio scende da sola a quella più leggera al secondo blocco in 5 minuti) e poi il cliente cambiava canale con la versione
        nuova ancora ferma. Il pannello lo avrebbe letto come «il cliente ha cambiato canale mentre l'app passava all'HLS». Le regole
        tenevano una copia loro di «questo blocco è già stato visto», che al cambio di versione si azzerava; ora lo chiedono al
        diario, che lo sa. Nelle 12.000 storie a caso del revisore: prima 21 righe sbagliate e 2 battiti con un'attesa in meno, ora
        nessuna. Sistema anche il caso contrario (dopo il sonno della TV la copia restava vecchia: una riga su 12.000 senza la coda).
      - *Cambio canale su un canale che andava da un pezzo*: un blocco lasciato fra 3 e 4 secondi prendeva la coda anche lì, dove il
        passaggio all'HLS non era la prossima cosa. Nel cambio canale i conti del canale lasciato si azzeravano prima di giudicarlo;
        ora prima lo si giudica. 6 righe su 12.000 storie, nessun numero si muoveva.
      - *HLS che manca*: dove il server alla domanda aveva detto «no», alle aperture dopo (per un giorno la domanda non si rifà) chi
        ripassava per pochi secondi lasciava ogni volta un blocco «a metà mentre l'app passava all'HLS», mai un blocco visto: con la
        4.1.24 era visto ogni volta. Ora il «no» lascia un appunto suo e lì i blocchi si contano dopo 3 secondi, come nella 4.1.24.
        Caso fisso (TS fermo, HLS 404, quattro passaggi da 7 secondi con un altro canale in mezzo): prima 1 visto e 3 a metà, ora 4
        visti, come con `x.fermo` spenta. Il lettore fa le stesse cose di prima, riga per riga. **Il prezzo**: se quel «no» era
        sbagliato (server lento a rispondere, errore passeggero) e più tardi l'HLS cura, quel blocco conta come visto e non come
        curato, finché l'HLS non va per dieci secondi e l'appunto si toglie. Nelle 12.000 storie a caso, dove il «no» è tirato a
        sorte anche su canali con l'HLS buono, 238 blocchi passano da «a metà» a visti e 132 da curati a visti, su 52.147.
        (Quinto controllo: il prezzo è sceso, perché adesso vale solo per un «no» sicuro; vedi sotto.)
      - *Il battito con `x.fermo` spenta*: scritto qui sopra.
      - *Sei regole che nessuna prova prendeva*: ora ognuna ha la sua (attese quando il cliente va via senza blocco o con un blocco
        già vero, tentativo finito bene solo dopo due secondi buoni di fila, l'ora esatta, la rotellina contata subito che non tocca
        la «terza volta di fila», e il blocco ripartito da solo senza tentativo). Tutte le 59 modifiche fatte apposta al codice
        (le 44 del revisore e 15 sulle correzioni di oggi) fanno fallire almeno una prova con il suo nome.
    - **Corretto dopo il quinto controllo** (28 dicembre). Come sopra: il lettore a video fa le stesse cose di prima; cambiano conti,
      righe, battito e il nome di un appunto. Nella simulazione del lettore, con `x.fermo` accesa, le 769.632 righe sono quelle di
      prima una per una (in 42.770 cambia solo il nome dell'appunto); con `x.fermo` spenta 609.876 righe uguali a quelle della 4.1.24.
      Nelle 12.000 storie a caso del revisore: gli stessi 52.147 blocchi visti, gli stessi 255.137 battiti e le stesse 55.361
      righe di blocco (in 271 cambia solo la coda); 273 blocchi cambiano conto, e sono quelli detti qui sotto, regola per regola.
      - *Il «no» del server si perdeva alla prima visita lunga.* Dove il server aveva detto «no» all'HLS, se poi il cliente restava
        abbastanza perché l'app provasse lo stesso quell'HLS con i rimedi, e l'HLS non partiva senza dare una prova (errore del
        server, collegamento caduto, muto per 15 secondi), l'appunto del «no» veniva riscritto con quello di «occupato». Da lì, per
        un giorno, chi ripassava per pochi secondi tornava a lasciare blocchi «a metà». Ora fra gli appunti quello che sa di più
        resta. Caso fisso (TS fermo, «no» alla domanda, HLS muto; una visita da 40 secondi e poi due da 7): prima le due visite corte
        erano «a metà», ora sono blocchi visti. Nelle 12.000 storie: 7 blocchi (3 da «a metà» a visti; 4 da curati a visti, dove
        l'HLS era buono e il «no» sbagliato).
      - *Un «no» valeva anche quando era solo un guaio passeggero.* Per l'app era «no» ogni risposta diversa da «sì» e da
        «occupato»: anche un errore del server o 8 secondi di silenzio, proprio nel momento in cui il TS è fermo e il server può
        essere in difficoltà. Dopo un «no» così, un blocco che l'HLS poi curava era contato visto: il contrario di quello che
        serve. Ora l'appunto del «no» lo lascia solo un «no» sicuro (404, 410, o una pagina al posto della lista). Gli altri,
        compresa una risposta vuota, lasciano l'appunto di «occupato»: con quello il blocco si tiene da parte e, se l'HLS cura,
        è curato. Nell'apertura in cui il «no» arriva non cambia niente: lì l'app prova prima gli altri rimedi, e il blocco è
        visto. Nelle 12.000 storie, dove metà dei «no» è tirata «sicura» e metà «passeggera»: 158 blocchi non sono più contati
        visti (49 tornano curati, 103 tornano «a metà», 6 erano ancora in sospeso a fine storia). (Sesto controllo: «sicuro» adesso
        è ogni rifiuto 4xx che non vuol dire «occupato», e la scelta sta tutta in una funzione provata; vedi sotto.)
      - *La richiesta di chi fa il pannello: lo stesso canale un giorno «visto» e il giorno dopo «a metà».* Dove l'HLS messo
        dall'app non ha mostrato niente in tempo, alle aperture dopo l'app non cambia più a 4 secondi: aspetta i 10 e riprova
        l'HLS con i rimedi. Chi andava via in quel momento, due o tre secondi dopo il cambio, lasciava un blocco «a metà», anche se
        l'app sapeva già che quel giorno lì il suo HLS non ce l'aveva fatta. Ora quel fatto ha un appunto suo (`slow-hls`, punto
        4), e chi va via mentre l'app riprova lascia un blocco visto. Se questa volta l'HLS cura, è curato come sempre; chi va via
        prima che l'app ci riprovi resta «a metà», come prima. Caso fisso (TS fermo, HLS che dice di esserci e non mostra niente,
        quattro visite da 16 secondi): prima 1 visto e 3 «a metà», ora 4 visti. Nelle 12.000 storie: 99 blocchi da «a metà» a
        visti, e 1 al contrario (era «la terza volta di fila»; adesso le due prima sono già viste, e il conto riparte). (Sesto
        controllo: questa regola è stata tolta, perché quella nuova prende gli stessi casi prima e senza eccezioni; vedi sotto.)
      - *La pausa.* Se il cliente metteva in pausa mentre l'app passava all'HLS, il tentativo dell'app finiva lì, e il resto della
        stessa fermata era contato visto anche quando poi l'HLS rimetteva in moto l'immagine. Ora la pausa non chiude più il
        tentativo. Il blocco di prima della pausa resta «a metà», come prima; quello dopo la pausa si tiene da parte, ed è curato
        se l'HLS dell'app lo cura. Non si nasconde niente: è visto se l'app lascia il suo HLS, se il cliente va via quando sono
        passati 7 secondi dal cambio (la pausa conta), e comunque dopo 30 secondi da quando è stato visto. Se alla pausa il blocco
        era già contato visto, o se la schermata l'ha fermata il pannello, tutto come prima. Nelle 12.000 storie (pause molto più
        frequenti che nella realtà): 338 pause con il tentativo in corso; in 249 il tentativo va avanti; dopo, 40 blocchi visti e
        tenuti da parte, di cui 5 curati dall'HLS dell'app (prima contati visti) e 35 visti; altri 3 erano ancora in sospeso a
        fine storia.
      - *Due regole senza la loro prova*: le attese quando è l'app ad arrendersi, o a passare a VLC, con un blocco non ancora
        visto; e il canale aperto da capo, che non deve ricordare l'ultimo secondo dell'apertura di prima. Ora le hanno. La riga
        della storia 4176, che il revisore aveva guardato, era giusta: lì nessun difetto.
      - *Il secondo che il conto del lettore saltava* (era fra i limiti): dopo «il canale continua a fermarsi», a lettore non
        riaperto, per un controllo l'immagine ferma non risultava ferma. Nessun conto cambiava, e nessuno cambia adesso (lì il
        canale riposa): ma ora quel secondo è detto giusto, con un numero a parte che il lettore non legge mai. Il controllo fatto
        a parte sulle 12.000 storie trovava 14 differenze, tutte queste: ora 0.
      - *Prove.* 154 prove su queste regole (erano 145). Sette casi nuovi in un secondo file (`vettori-blocchi-2.json`; il primo
        non si tocca, perché chi fa il pannello ne tiene una copia identica): si rifanno con la TV finta del progetto e, a parte,
        con le funzioni vere del lettore, e passano tutti, insieme ai 24 di prima. Per rifarli la TV finta adesso tiene gli
        appunti da un'apertura all'altra, come il disco, e sa che cos'è una pausa. Le modifiche fatte apposta al codice sono 137
        (le 59 di prima, le 30 del revisore, 48 sulle correzioni di oggi): 133 fanno fallire almeno una prova con il suo nome; le
        altre 4 non cambiano niente, come aveva già detto il revisore. Le due che il revisore aveva trovato «non prese» adesso
        sono prese.
    - **Corretto dopo il sesto controllo** (28 dicembre). Tre regole decise insieme a chi fa il pannello. Anche qui il lettore a video fa
      le stesse cose di prima; cambiano conti, righe, battito e il nome di un appunto. Nella simulazione del lettore, con `x.fermo`
      accesa, le 769.632 righe sono quelle di prima una per una (in 2.715 cambia solo il nome dell'appunto); con `x.fermo` spenta
      609.876 righe uguali a quelle della 4.1.24. Nelle 12.000 storie a caso: gli stessi 52.147 blocchi visti, gli stessi 255.137
      battiti, le stesse 55.361 righe di blocco (in 479 cambia solo la coda) e le stesse aperture. 470 blocchi cambiano conto, e
      ognuno ha la sua regola fra le tre qui sotto; il controllo fatto a parte sulle regole trova 0 differenze.
      - *Un HLS buono preso per uno che non ce la fa.* L'appunto «oggi qui l'HLS dell'app non ce l'ha fatta» si scriveva già a 4
        secondi dal cambio, e si toglieva se l'HLS si muoveva entro 7. Chi andava via in mezzo lo lasciava lì per un giorno, e su
        quel canale chi poi andava via mentre l'app riprovava l'HLS lasciava un blocco visto, anche con un HLS sano. Ora a 4 secondi
        l'appunto è quello di «non si sa», e il nome nuovo arriva solo a 7 secondi, quando si sa, o quando l'app lascia il suo HLS.
        Caso fisso (HLS buono che parte in 3,6 secondi; una visita da 11 secondi, tre da 14 e mezzo, una lunga): prima 3 visti, 1
        «a metà» e 1 curato; ora 4 «a metà» e 1 curato. Nelle 12.000 storie: 20 blocchi da visti a «a metà».
      - *Lo stesso rifiuto era una prova per l'app e non per la domanda.* Se l'app prova l'HLS e il server risponde 401 (o 400, 405 e
        simili), per l'app è una prova contro quell'HLS. Se lo stesso codice arrivava alla domanda «c'è l'HLS?», era un «no» che può
        passare. Ora la regola è una sola: ogni rifiuto 4xx che non vuol dire «occupato» è un «no» sicuro. Errori del server, silenzio,
        collegamento rifiutato o caduto e risposta vuota restano «può passare». Nelle 12.000 storie: 103 blocchi diventano visti (71
        erano «a metà», 28 curati, 4 in sospeso a fine storia).
      - *Dove l'HLS dell'app oggi non ce l'ha fatta, i blocchi si contano subito*, dopo 3 secondi, come dove il server ha detto «no».
        Prima si contavano visti solo se il cliente andava via mentre l'app riprovava; chi andava via prima lasciava ogni volta un
        blocco «a metà». Finisce quando l'HLS riprovato va per dieci secondi, o dopo un giorno. Un blocco visto mentre l'app sta già
        provando il suo HLS si tiene da parte come sempre. Caso fisso (TS fermo, HLS che risponde sempre 502; quattro visite da 7
        secondi, una da 40, tre da 7; 10 blocchi, tutti visti con `x.fermo` spenta): prima 4 visti e 6 «a metà», ora 7 e 3. I 3 sono
        quelli prima che l'app provi quell'HLS per la prima volta. Con un 401 al posto del 502: prima 7 e 3, ora 10 visti. Nelle
        12.000 storie: 347 blocchi diventano visti (192 erano «a metà», 135 curati, 20 in sospeso a fine storia).
      - *La scelta «sicuro o no» era in codice mai eseguito.* Adesso sta in una funzione sola (`Fermo.sureAt`) con una prova per ogni
        riga; nel codice Android resta solo il passaggio dei dati. In più il testo vero della domanda (`Players.askHls`) è stato fatto
        girare a parte, in laboratorio, contro un server finto sullo stesso computer: 39 risposte diverse (rifiuti, errori, pagine,
        liste a metà, collegamento caduto, 8 secondi di silenzio), 39 giuste; il codice di prima ne sbagliava 8, tutti rifiuti 4xx.
        Lì la parte di rete di Android è finta: quella vera la compila solo la compilazione automatica.
      - *Prove.* 159 prove su queste regole (erano 154). Sei casi nuovi in un terzo file (`vettori-blocchi-3.json`). Nel secondo file
        cambiano solo i valori toccati da queste tre regole: due casi hanno i blocchi contati a 3 secondi, e in quattro cambia il nome
        o il momento di un appunto; il primo file non si tocca, e nessuno dei suoi casi contraddice le regole nuove. Tutti e 37 passano
        con la TV finta del progetto e, a parte, con le funzioni vere del lettore. Le modifiche fatte apposta al codice sono 151 (130
        di prima, rimesse sul testo di adesso, e 21 sulle correzioni di oggi; 7 di prima non valgono più, perché quelle righe non ci
        sono più o la modifica è diventata la regola): 146 fanno fallire almeno una prova con il suo nome; le altre 5 non cambiano
        niente (le 4 già dette dal revisore, e una di oggi).
    - **Prove.** I 25 casi scritti insieme a chi fa il pannello stanno nel progetto (`vettori-blocchi.json`): 24 si rifanno uno per
      uno con una TV finta (il diario vero, le regole vere, il mondo e le scelte del lettore presi dal caso) e passano tutti; il
      venticinquesimo riguarda VLC e controlla che non sia stato toccato. Il caso con `x.fermo` spenta vuole i due numeri a zero:
      le regole li danno a zero, e nel battito non partono. Il battito più lungo che l'app può mandare, con tutti i
      campi e ogni valore alla lunghezza massima, misura 2.112 byte (2.077 senza i due numeri nuovi); il pannello ne accetta 4.096.
      Dove il codice non mette un limite ho preso lunghezze larghe: 120 caratteri per il titolo del programma, 80 per il canale.
    - **Limiti.** Mai provato su una TV vera. Qui girano le regole (`Visti.kt`) e una prova che guarda che nel lettore ci siano le righe
      che le chiamano; il lettore intero lo compila solo la compilazione automatica. Un blocco vero deciso mentre il lettore si chiude
      (il cliente torna all'elenco dopo 13-30 secondi su un canale fermo) non arriva a nessun battito: la sua riga parte lo stesso, e
      i conti del titolare lo vedono da lì. Se l'app viene chiusa di forza durante il rimedio quel blocco non si conta. I 7 secondi e
      la «terza volta di fila» sono scelte del protocollo, non misure.
    - **La pausa durante il passaggio all'HLS** (era un limite, scritto il 28 dicembre sera; chiuso al quinto controllo, vedi
      sopra). Resta questo: una fermata con una pausa in mezzo fa due blocchi e due righe, come nella 4.1.24. Il primo è «a metà»;
      il secondo è curato, visto o «a metà» secondo com'è finita. E se alla pausa l'HLS dell'app aveva già avuto i suoi 7 secondi,
      il primo blocco è visto, il tentativo finisce lì e il secondo è contato visto anche se poi l'HLS riparte: è la parte sicura.
    - **Un «no» sicuro può essere sbagliato lo stesso** (scritto al quinto controllo; dal sesto vale anche per 400, 401 e gli altri
      rifiuti). Se il server risponde 404 alla domanda e più tardi quell'HLS va, per un giorno i blocchi di quel canale sono contati
      visti anche quando l'HLS li cura, finché l'HLS non va per dieci secondi e l'appunto si toglie. È il conto della 4.1.24, mai uno
      in meno.
    - **«Oggi non ce l'ha fatta» non è una prova** (scritto al quinto controllo, cambiato al sesto). L'appunto `slow-hls` nasce anche da
      un HLS buono ma lento (più di 7 secondi dal cambio), o da una linea occupata per un po'. Da lì i blocchi di quel canale sono
      contati visti, anche quando poi l'HLS riprovato li cura, finché quell'HLS non va per dieci secondi o passa un giorno. È il
      conto della 4.1.24.
      I dieci secondi contano solo quando l'app mette quell'HLS in una visita dopo: quelli della visita che ha scritto l'appunto non lo
      tolgono. E con un HLS sempre lento l'appunto, una volta tolto, torna alla visita seguente: nello stesso giorno lo stesso canale
      può risultare una volta visto e una volta curato. Il conto sbaglia solo dalla parte sicura.
    - **Un HLS morto che risponde con un errore che può passare** (502, silenzio, collegamento caduto): finché l'app non l'ha provato lei
      una volta, chi passa per pochi secondi lascia blocchi «a metà». Con la 4.1.24 erano visti.

Al pannello arrivano le righe di prima, compresa «risolto» con il rimedio che ha funzionato, più le code e la riga del punto 15. In più,
quando l'HLS messo dopo 4 secondi si lascia perché si ferma troppo, il motivo dice «(la terza volta)» oppure «(3 fermate in un minuto)».

**Quanto ci mette** (simulazione delle riaperture, prima immagine; «TS fermo» vuol dire fermo sulla prima immagine, con l'audio che va):

| Canale | 4.1.24 | adesso |
|---|---|---|
| TS sempre fermo, HLS buono che parte in 1-5 secondi | mai (28 s solo con «Come MirkoTeam» senza `x.vero`) | 7-11 s a ogni apertura, secondo quanto ci mette l'HLS (16 se il server chiude subito il TS per rispondere, 15-16 la volta dopo) |
| lo stesso, ma la linea ha un posto solo e il server rifiuta il secondo collegamento | mai (22-34 s solo con «Come MirkoTeam» senza `x.vero`) | 18-19 s se conta il posto per 4 secondi, 23 per 8, 30-31 per 15, 45 per 30 |
| lo stesso, ma l'HLS è lento a partire (da 5,5 a 9 secondi) | mai (33-35 s solo con «Come MirkoTeam» senza `x.vero`) | 11-16 s una volta, 17-24 la volta dopo, a turno |
| Schermo nero, nessuna immagine, che parte da solo dopo 5-9 secondi | 6-10 s | uguale alla 4.1.24 |
| TS fermo che parte da solo dopo 5 o 8 secondi, HLS che manca (404, 403) o muto | 6 / 9 s | 6 / 9 s (la prima volta 13-18, se l'HLS è muto e il server chiude il TS per rispondere) |
| lo stesso, HLS buono che fa vedere la prima immagine in 1-3 secondi | 6 / 9 s | 7-9 s a ogni apertura: è il prezzo del cambio a 4 secondi. Se il server chiude subito il TS per rispondere: 16 la prima volta, poi 6 / 9 per un giorno |
| lo stesso, HLS buono che ci mette 3,5-5 secondi | 6 / 9 s | 9,5-11 s a ogni apertura: l'HLS si muove entro 7 secondi dal cambio e l'appunto non resta |
| TS e HLS tutti e due buoni, con la stessa prima immagine ferma per 4,2-5,6 secondi | 5-7 s | 10,6-12 s a ogni apertura, se l'HLS si collega in mezzo secondo (se si collega in 1 secondo succede solo fino a 5 secondi di ritardo; in 1,8 solo a 4,2). Negli altri casi 12-14 s la prima volta, poi resta l'appunto e si torna ai tempi della 4.1.24 |
| lo stesso, HLS buono ma lento a partire (7-9 secondi) | 6 / 9 s | 13-16 s la prima volta (21-23 se il server chiude il TS), poi 6 / 9 per un giorno |
| lo stesso, HLS che dice di esserci ma resta fermo o muto | 6 / 9 s | 23-30 s la prima volta (fino a 37 se il server chiude il TS), poi 6 / 9 per uno o tre giorni |
| lo stesso, HLS che va e ogni 8-60 secondi fa 5-12 secondi di rotellina | 591-594 secondi di immagine su 600 | 554-572 la prima volta, poi come la 4.1.24 |
| lo stesso, HLS che va e ogni 5-20 secondi fa 2-4 secondi di rotellina o di immagine ferma | 594 secondi di immagine su 600 | 572-579 la prima volta, poi come la 4.1.24 (prima della seconda revisione 370-517 a ogni apertura). Un'immagine ferma di 2 secondi esatti l'app la vede più corta e non la conta: lì restano 474 secondi a ogni apertura |
| HLS che parte bene e poi si rompe (gira a vuoto, resta fermo, cade); il TS sarebbe partito da solo dopo 7 secondi | tutta la visione con il TS | la prima volta 13-32 secondi di immagine in meno su un quarto d'ora, poi uguale per uno o tre giorni. Se l'HLS cade solo ogni 6-7 minuti non si scrive niente: 4-8 secondi in meno a ogni apertura |

**Che cosa si perde senza memoria**: un canale con il TS sempre fermo rifà il cambio a ogni apertura (7-11 secondi, di più con un posto solo).
La cura è «Formato HLS» dal pannello, che parte subito in HLS: le righe «risolto» dicono per quali canali serve.

**Limiti**: provata con le prove automatiche e con la simulazione, **mai su una TV vera**.
- **Il prezzo del cambio a 4 secondi resta, per scelta.** A 4 secondi l'app non sa distinguere un TS fermo davvero da uno che ha mostrato la
  prima immagine e partirà da solo fra qualche secondo. Sul secondo, la prima volta si perde tempo (tabella qui sopra); poi c'è l'appunto.
  - **Dove l'appunto non resta il prezzo si paga a ogni apertura** (detto giusto il 28 dicembre: prima c'era scritto solo «HLS buono e
    svelto: 8-9 secondi al posto di 6», che vale per un HLS da 2 secondi circa). L'appunto non resta ogni volta che l'HLS, dopo il
    cambio, si muove entro 7 secondi. Con un TS che sarebbe partito da solo e avrebbe mostrato l'immagine fra 5,5 e 7 secondi
    dall'apertura, conta quanto ci mette l'HLS a far vedere la sua prima immagine: in 1-2 secondi, 7-8 secondi dall'apertura; in 2-3
    secondi, 8-9; in 3,5-5 secondi, 9,5-11. Se i due formati hanno lo stesso ritardo (la stessa prima immagine ferma per 4,2-5,6
    secondi, tutti e due buoni, con un HLS che si collega in mezzo secondo) sono 10,6-12 secondi al posto di 5,2-6,6. Solo un HLS che ci
    mette 5,5 secondi o più lascia l'appunto: 11,4 secondi la prima volta, poi come la 4.1.24.
  - Qui il codice non è cambiato: è il prezzo del cambio a 4 secondi, e si decide dopo la prova su una TV vera, dove si vedrà quanto ci
    mette un HLS vero a partire.
- **Visioni più corte di 9 secondi: l'appunto non fa in tempo a nascere.** Si scrive 4 secondi dopo il cambio, cioè circa 9 secondi dopo
  l'apertura. Con un TS che sarebbe partito da solo dopo 5 secondi e un HLS guasto, chi guarda per 6-8 secondi non vede niente a ogni
  apertura (la 4.1.24 mostra l'immagine dal sesto secondo). Scriverlo nel momento stesso del cambio chiudeva anche questo, ma faceva
  danno al caso contrario: chi passa per pochi secondi su un canale con il TS fermo davvero e l'HLS buono, la volta dopo avrebbe aspettato
  14 secondi al posto di 8. Provate tutte e due su 48.000 canali con sei visioni corte, contro la versione di prima della seconda
  revisione: con l'appunto subito più di 10 secondi di immagine in meno in 204 canali e in più in 424; con l'appunto dopo 4 secondi in
  meno in 105 e in più in 382.
- **L'appunto dopo 4 secondi tocca anche il caso per cui il cambio è nato, in una finestra stretta** (scritto il 28 dicembre). TS fermo
  davvero, HLS buono che fa vedere la prima immagine più di 2 secondi circa dopo la sua apertura. Chi lascia il canale proprio a 9
  secondi dall'apertura (fino a 10 se l'HLS ci mette 3,5 secondi, fino a 11 se ce ne mette 4,5) lascia scritto «è partito piano»:
  l'appunto si scrive a 9 secondi e l'HLS non ha ancora fatto in tempo a toglierlo. Le aperture dopo aspettano i 10 secondi del TS:
  14-18 secondi al posto di 8-11, finché una visione dura 24-28 secondi o più (allora l'HLS va per 10 secondi di fila e l'appunto si
  toglie). Nella prova sono 13 caselle su 81 (HLS da 1,2 a 5 secondi, visioni da 7 a 15). La 4.1.24, in visioni così corte, quel canale
  non lo mostra mai.
- Su 48.000 canali inventati a caso, due aperture da cinque minuti, rispetto alla 4.1.24: più di 10 secondi di immagine in più in 10.511
  canali (uno su cinque), più di 10 in meno in 1.911 (4 su cento; prima delle due correzioni 2.975). Di questi 1.383 sono canali con la
  prima immagine ferma che sarebbero partiti da soli: il prezzo qui sopra. Senza il cambio a 4 secondi i peggiori sarebbero 569, ma un TS
  fermo davvero si aprirebbe in 14-15 secondi e non in 8. Gli altri sono canali dove il TS stesso è guasto (si ferma, cade, cambia
  comportamento durante la visione, rete che va e viene): lì i tentativi dell'app cadono in momenti diversi da quelli della 4.1.24, e in
  quei tipi di canale va peggio in 528 casi e meglio in 9.701. «Canale non disponibile» dove la 4.1.24 non lo dà: nessuno (prima 19).
- Visioni corte (sei aperture dello stesso canale da 8-45 secondi, 48.000 canali): l'apertura non fa in tempo a mostrare niente, e nella
  4.1.24 sì, 956 volte su 288.000 (prima delle due correzioni 4.845); il contrario 24.988 volte. Messaggi in più: nessuno (prima 22).
- Restano due casi con un messaggio dove la 4.1.24 non lo dà, uno su 24.000 canali con la lista che parte dall'HLS («Formato HLS» dal
  pannello) e uno su 48.000 con un server che chiude il TS quando arriva la domanda. Nel primo l'app lascia un HLS lento per un TS che sa
  solo rispondere «occupato», lo aspetta 40 secondi, e quando torna l'HLS si è rotto del tutto: il canale non si è mai visto. Nel secondo
  il cambio a 4 secondi porta su un HLS che cade ogni 45 secondi, e quando a metà visione il server comincia a rifiutare tutti, l'app
  deve ricollegarsi e la 4.1.24, rimasta sul suo TS, no. Con un indirizzo solo: nessuno (prima 20).
- **Tre difetti che c'erano già e restano, perché le correzioni provate spostavano il danno su altri canali:**
  - finiti i rimedi, un canale già visto riposa 60 secondi. Con un indirizzo solo e un TS fermo che riparte fra 28 e 35 secondi
    dall'apertura, l'immagine torna dopo 89 secondi (4.1.24: 36). Un primo riposo di 20 secondi migliora 323 canali su 24.000 e ne
    peggiora 115; due riaperture in più prima del riposo ne migliorano 96 e ne peggiorano 265;
  - un HLS che dice di esserci e poi resta muto si riprova per primo a ogni apertura: con un TS che va solo al secondo collegamento,
    29-31 secondi ogni volta (4.1.24: 12-14). Scrivere «non va» per un HLS muto lo corregge, ma segna allo stesso modo un HLS buono che
    ci mette 11 secondi a partire: con il TS fermo davvero, su 19 aperture da un minuto l'immagine non arrivava più;
  - con un TS fermo davvero e un HLS lento a partire (più di 5 secondi) le aperture vanno a turno, una svelta e una lenta (tabella).
- **Altre quattro correzioni provate il 28 dicembre per i limiti qui sopra, e tolte** (regola: resta solo quello che cura senza far
  arrivare l'immagine più di 3 secondi dopo, o far vedere più di 3 secondi in meno, in nessun altro canale). Contro la versione di
  prima, su 275.880 canali a caso e nelle tabelle:
  - **«Una prova sola»** per il prezzo del cambio a 4 secondi: dopo un cambio in cui l'HLS è partito piano, all'apertura dopo il TS
    fermo sulla prima immagine ha 2 secondi in più, una volta; se riparte da solo, per un giorno ha i suoi 10 secondi. Cura dove deve
    (prima immagine più di 3 secondi prima in 775 aperture), ma in 59 aperture arriva più di 3 secondi dopo, in 227 si vedono più di 3
    secondi in meno e 98 visioni corte non fanno in tempo a vedere niente: sono i server che chiudono il TS quando arriva la domanda
    (il TS riparte, e la domanda lo fa cadere) e i canali che cambiano comportamento proprio in quei 2 secondi. Con la domanda fatta
    come sempre erano 60, 147 e 84. Tolta.
  - **L'appunto «è partito piano» deciso quando il cliente va via**, guardando se l'HLS si stava già muovendo (almeno 5 fotogrammi):
    chiude in parte la «finestra stretta» scritta sopra (nelle visioni corte, prima immagine più di 3 secondi prima in 144 aperture),
    ma in 25 arriva più di 3 secondi dopo e 8 non fanno più in tempo a vedere niente: TS che sarebbe partito da solo con un HLS che
    si ferma o cade, dove quell'appunto, rimasto per caso, aiutava. Cambiano 152 canali su 48.000, solo nelle visioni corte. Tolta.
  - **Fermate corte dell'HLS**: contare un'immagine ferma già da un controllo solo (sempre tre in un minuto). Nei 2.368 casi del
    revisore cambiano 500 righe: dove il TS sarebbe partito da solo va meglio (più di 3 secondi di immagine in più in 480 aperture),
    dove il TS è fermo davvero va peggio (in meno in 536), e un HLS buono con tre fermate da un secondo si lascia senza motivo. Tolta.
  - **Linea con un posto solo e appunto «l'HLS non va» non più vero** (punto 11: 38,2 secondi una volta, contro 21,0): non provata.
    L'altro ordine dei rimedi riporta il difetto di prima (25,8 secondi a ogni apertura al posto di 12,8), e l'app non sa quanti
    posti ha la linea. Resta da decidere con il titolare, come già scritto.
- Le prove `leRigheDelLettoreCheChiamanoLeRegoleCiSonoAncora` e `leRigheDelLettoreCheChiamanoVistiCiSonoAncora` guardano solo che nel sorgente del lettore ci siano le righe che chiamano le
  regole. Il lettore intero gira solo sulla TV: che si comporti bene lo dice la simulazione, che non sta nel progetto.
- Non so quanto spesso, su una TV vera, un canale suona senza nessuna immagine: il lettore di solito aspetta la prima immagine per partire.
  Se è raro, la regola dello schermo nero cambia poco e il caso comune resta la prima immagine ferma, che tiene il cambio a 4 secondi.
- Non so nemmeno quanto ci mette un HLS vero a partire, né quanto spesso un canale mostra la prima immagine e poi parte da solo: i secondi
  degli appunti (4 e 7) sono scelti sulla simulazione.
- Decoder veri, linee con un posto solo, server che chiudono il TS quando arriva un'altra richiesta, «MirkoTeam Medio» e «Piano» e radio
  vanno guardati su una TV vera prima di darla a tutti.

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
   Vale anche con le liste enormi sulle chiavette da 1 GB (più di 6.000 canali diversi).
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
