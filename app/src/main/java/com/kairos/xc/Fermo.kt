package com.kairos.xc

/**
 * 4.1.26 (prova) «Immagine ferma: rimedi veri» (22 dicembre 2026; il titolare: «Trova la causa, sistema tutto una volta per sempre»).
 * Con «Come MirkoTeam» e «Come MaxPlayer» un'immagine ferma con l'audio che va aveva una risposta sola: riaprire lo STESSO indirizzo con lo
 * STESSO lettore, e dopo quattro volte «Canale non disponibile». Ora, con un profilo:
 *  1. ogni canale si apre sempre dall'indirizzo normale (quello del profilo o del «Formato» del pannello) e con la lettura di serie: di
 *     quello che è servito l'altra volta non si ricorda niente (4.1.27; il titolare: «Togli la memoria»);
 *  2. appena aperto, con la prima immagine che si vede ed è ferma ([first]): dopo [ASK_SEC] secondi si chiede al server se l'HLS c'è (la lista e
 *     un pezzo di video), mentre il TS continua. Se c'è, dai [FIRST_SEC] secondi si passa all'HLS; se non c'è, o non risponde, il TS ha i suoi
 *     10 secondi di sempre. Un canale che non ha ancora mostrato niente (schermo NERO) dal 29 dicembre 2026 ha la sua regola, [Nero]: domanda a 3
 *     secondi, cambio a 5, dal TS all'HLS e dall'HLS al TS. Prima aspettava 10 secondi di TS nero, o 15 di HLS muto: il titolare li ha
 *     rifiutati tre volte («il cliente non aspetta 10 secondi, cambia prima il canale»). Vale anche senza profilo;
 *  3. dopo i 10 secondi (6 se si ferma di nuovo) la scala ([steps]): una riapertura di controllo, l'altro formato, la lettura del TS semplice
 *     al posto di quella speciale (o il contrario), la decodifica software ([softOk], [healthy]). Una cosa alla volta, e quella che non serve
 *     si toglie. L'altro formato è un posto dove si va e da cui si torna: quando, lo dice [FermoFmt];
 *  4. finiti i rimedi si torna com'era e non si martella il server: per [REST_MS] il canale va avanti con il suo audio, poi si ricomincia;
 *  5. un canale già visto non finisce più in «Canale non disponibile» ([Riapri.next], «shown») e non passa a VLC;
 *  6. il rimedio che ha rimesso in moto l'immagine si dice al pannello, che può proporre «Formato HLS» per tutti.
 * Il formato che andava bene si ricorda solo finché l'app resta aperta, e solo se quello di partenza era rimasto nero ([Ricordo]).
 * Sul disco resta solo che cosa NON serve: «qui l'altro formato non va», per qualche giorno ([note], [FermoMemo]), scritto appena lo si sa
 * ([noteNow]).
 * Tutto spento con la voce del pannello «x.fermo» = «off»: allora è la 4.1.24, pari pari. Qui solo le regole, senza Android (FermoTest).
 */
object Fermo {
    /** accesa di serie, e solo con uno dei due profili; il pannello la spegne con «off» */
    fun on(told: String?): Boolean = told != "off"
    fun now(): Boolean = on(Remote.value("x.fermo"))

    /* ---- 1: quando ci si accorge ---- */
    val SEC: Int get() = Regole.i(Reg.FERMO_SEC) // 6
    /**
     * Secondi di immagine ferma con l'audio che va prima di fare qualcosa. La prima volta i 10 di sempre: un canale che parte lontano dal suo
     * primo fotogramma intero, o che manda un'immagine ogni 6-10 secondi, non è fermo. [again] = in questo episodio si è già fermata:
     * si fa prima. Restano 10 se il decoder butta fotogrammi di continuo ([dropping]: è vivo, in ritardo) o se il canale manda un'immagine
     * ogni tanto ([slow]: radio con la copertina, [lean])
     */
    fun sec(again: Boolean, dropping: Boolean, slow: Boolean = false): Int = if (again && !dropping && !slow) SEC else Modo.FREEZE_SEC
    /**
     * Il decoder «butta fotogrammi» solo se continua a farlo (28 dicembre, trovato sulla TV simulata). Prima bastava un fotogramma buttato dal
     * primo secondo fermo in poi: l'app lo prendeva per un decoder vivo e in ritardo, e per tutta l'apertura niente domanda sull'HLS e niente
     * cambio dopo [FIRST_SEC] secondi. Ma uno o due fotogrammi si perdono anche nel momento in cui l'immagine si ferma, e non dicono niente.
     * Un decoder vivo e in ritardo ne butta a ogni secondo: qui si contano i secondi fermi in cui il contatore è cresciuto, e ne servono
     * [DROP_SEC] diversi.
     * [n] = i secondi contati fin qui; [frozen] = da quanti secondi l'immagine è ferma (0 = non lo è; 1 = si è appena fermata: si riparte da
     * zero); [grew] = dall'ultimo controllo il contatore dei fotogrammi buttati è cresciuto
     */
    const val DROP_SEC = 2
    fun dropSec(n: Int, frozen: Int, grew: Boolean): Int = if (frozen <= 0) 0 else (if (frozen == 1) 0 else n) + (if (grew) 1 else 0)
    /** [sec] = secondi fermi in cui il decoder ha buttato fotogrammi ([dropSec]): è vivo e in ritardo? */
    fun dropping(sec: Int): Boolean = sec >= DROP_SEC
    /**
     * Si fa prima ([SEC] secondi al posto di 10)? [hit] = in questo episodio l'immagine si è già fermata; [seen] = da quando il cliente ha scelto
     * il canale si è vista un'immagine: un canale mai visto può finire nel messaggio, e non deve arrivarci prima che nella 4.1.24, quindi ha
     * sempre i suoi 10 secondi. [start] = questa apertura è ai primi fotogrammi; [unsure] = è la riapertura di controllo, o l'altro formato
     * messo dall'app: lì ai primi fotogrammi restano i 10 secondi, perché un canale che parte lontano dal suo primo fotogramma intero resta
     * fermo anche 7-9 secondi e non è fermo
     */
    fun again(hit: Boolean, seen: Boolean, start: Boolean, unsure: Boolean): Boolean = hit && seen && !(start && unsure)
    /** canale appena aperto che resta fermo ai primi fotogrammi: dopo [ASK_SEC] secondi si chiede se l'altro formato c'è, e se c'è da
     *  [FIRST_SEC] in poi si cambia (il titolare: «10 secondi sono tanti, il cliente cambia prima») */
    val ASK_SEC: Int get() = Regole.i(Reg.FERMO_ASK) // 3
    val FIRST_SEC: Int get() = Regole.i(Reg.FERMO_FIRST) // 4
    /**
     * Il cambio dopo pochi secondi vale solo per un'immagine che si vede ed è ferma: [shown] = il lettore ha mostrato la prima immagine di
     * questa apertura; [frames] = fotogrammi mostrati da quando il lettore ha aperto questo indirizzo (anche nell'anteprima: un'anteprima
     * che andava già non è un canale appena aperto). Senza la prima immagine (schermo nero) non vale questa regola ma [Nero]: 5 secondi, e di
     * più se i dati stanno arrivando
     */
    fun first(shown: Boolean, frames: Int): Boolean = shown && atStart(frames)
    /** tempo che ha l'altro formato, provato dopo così pochi secondi, per far vedere qualcosa. [startMs] = scorta chiesta prima di partire: chi ne vuole di
     *  più aspetta di più */
    fun tryMs(startMs: Int): Long = Modo.lightMs(startMs) + 4_000L

    /* ---- 4.1.27: «c'è l'altro formato?», chiesto prima di lasciare quello in onda ---- */
    const val NONE = 0
    const val ASKING = 1
    const val YES = 2
    const val NO = 3
    const val MAYBE = 4
    /** la domanda finisce qui: [http] = codice dell'ultima risposta (0 = nessuna). «Occupato» (linea con un solo collegamento, e il TS è ancora
     *  aperto) non dice niente */
    fun answer(http: Int): Int = if (http in SLOT_BUSY) MAYBE else if (http in 200..299) YES else NO
    fun listed(text: String): Boolean = text.trimStart('\uFEFF', ' ', '\r', '\n').startsWith("#EXTM3U")
    /** l'ultimo indirizzo scritto in una lista HLS (un'altra lista, o un pezzo di video), "" = ancora nessuno */
    fun lastIn(list: String): String = list.lines().map { it.trim() }.lastOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: ""

    /* ---- 4.1.27: un'immagine ogni tanto non è un'immagine ferma ---- */
    const val LEAN_KBPS = 600L
    const val LEAN_BYTES = 1_000_000L
    /**
     * Il canale manda troppo poco per essere una TV: è una radio con una copertina. [bytes] arrivati in [ms] (di orologio per il TS, di
     * video per l'HLS), [total] da quando si è aperto. Si guarda solo se non si sa quanti fotogrammi al secondo ha. Meno di 3 secondi = non si sa
     */
    fun lean(bytes: Long, ms: Long, total: Long, few: Boolean = false): Boolean {
        val k = if (few) FEW_X else 1L
        return ms >= 3_000L && total < LEAN_BYTES * k && bytes * 8 / ms < LEAN_KBPS * k
    }
    /** [few]: nei secondi fermi il decoder non ha ricevuto quasi niente ([queued] dati): può essere una copertina che cambia ogni 5-9 secondi, e
     *  una radio così può mandare anche 2 Mbit/s. Il limite per dirla radio diventa [FEW_X] volte più alto. Una TV ferma con pochi dati non
     *  perde il rimedio: ha i 10 secondi di sempre al posto di [FIRST_SEC] */
    const val FEW_X = 4L
    fun few(queued: Int): Boolean = queued <= 1
    /** dopo [gapSec] secondi fermi sono arrivati [frames] fotogrammi: così fa una copertina che si rinnova. Un canale che riparte ne manda tanti */
    fun tick(gapSec: Int, frames: Int): Boolean = gapSec >= 3 && frames in 1..3
    /** [ticks] = quante volte è successo su questo canale scelto: una può essere un caso, due no */
    fun slow(ticks: Int): Boolean = ticks >= 2
    /** il motivo più lungo che il pannello tiene per intero */
    const val WHY_MAX = 120

    /* ---- 2: la scala dei rimedi ---- */
    const val SAME = "same"
    const val TS = "ts"
    const val SOFT = "soft"
    const val FMT = "fmt"
    const val VLC = "vlc"
    /** i rimedi con il loro nome, non «l'altro» */
    const val TS_PLAIN = "ts-plain"
    const val TS_SPECIAL = "ts-special"
    const val FMT_HLS = "fmt-hls"
    const val FMT_TS = "fmt-ts"

    /**
     * Gradini di un episodio, in ordine (il titolare, 22 dicembre 2026: «se cerca ts e non va passa a hls, e se poi hls non va passa al ts»).
     * Se l'immagine si è fermata dopo un po' di visione il primo è la riapertura di prima ([SAME], il controllo: può essere un singhiozzo);
     * se si è fermata ai primi fotogrammi ([atStart]) il canale così non parte, e non c'è niente da ricontrollare. Poi l'altro formato, la
     * lettura del TS cambiata, la decodifica software, VLC. [ts] = il canale è un TS; [soft] = la decodifica software si può accendere;
     * [altFmt] = c'è l'altro formato; [vlc] = si può passare a VLC; [skip] = gradino già in uso; [fmtLast] = l'altro formato lì non serve (o
     * il server ha detto che non c'è): si prova per ultimo ([fmtLast]); [fmtSecond] = lì non serve, ma il profilo ci passava già da solo al
     * secondo guaio: è il secondo gradino, dopo uno sull'indirizzo di partenza ([fmtSecond]). Mai vuota.
     */
    fun steps(atStart: Boolean, ts: Boolean, soft: Boolean, altFmt: Boolean, vlc: Boolean, skip: String = "", fmtLast: Boolean = false, fmtSecond: Boolean = false): List<String> {
        val l = ArrayList<String>(5)
        if (!atStart) l.add(SAME)
        if (altFmt && !fmtLast && !fmtSecond) l.add(FMT)
        if (ts && skip != TS) l.add(TS)
        if (soft && skip != SOFT) l.add(SOFT)
        if (altFmt && fmtLast && !fmtSecond) l.add(FMT)
        if (altFmt && fmtSecond) l.add(minOf(1, l.size), FMT)
        if (vlc) l.add(VLC)
        if (l.isEmpty()) l.add(SAME)
        return l
    }

    /**
     * Nella scala l'altro formato va per ultimo? Sì se il server ha appena detto che non c'è ([no]) o l'appunto dice che lì non serve
     * ([useless]). Non con «Come MirkoTeam» senza «x.vero» ([turns]): lì il profilo passava già da solo all'altro formato al secondo guaio,
     * e mettendolo per ultimo ci si arriverebbe più tardi che nella 4.1.24 ([fmtSecond])
     */
    fun fmtLast(no: Boolean, useless: Boolean, turns: Boolean): Boolean = (no || useless) && !turns
    /**
     * E con «Come MirkoTeam» senza «x.vero» ([turns]) va per secondo, come il secondo guaio della 4.1.24: prima un gradino sull'indirizzo di
     * partenza. Per primo no: un HLS che si sa guasto si riprovava a ogni apertura prima del TS, che magari al secondo collegamento andava
     * (25,8 secondi a ogni apertura al posto di 12,8)
     */
    fun fmtSecond(no: Boolean, useless: Boolean, turns: Boolean): Boolean = (no || useless) && turns

    /**
     * Il canale non parte per un guaio che non è l'immagine ferma (per quella c'è la scala): si prova l'altro formato? Solo se con quello in
     * uso non è mai andato davvero ([played]). Subito se si apre ma non arriva niente ([stall]: ha già aspettato 15-25 secondi); ogni due
     * tentativi falliti di fila ([fails]) per un errore che non è di rete (formato, decoder). Mai se il server rifiuta o è occupato: cambiare
     * formato non libera la linea (lo controlla chi chiama). [calm] = lì l'altro formato non era servito: prima si riprova quello in uso.
     */
    fun flip(played: Boolean, stall: Boolean, net: Boolean, fails: Int, calm: Boolean = false): Boolean =
        !played && fails > 0 && ((stall && (!calm || fails >= 2)) || (!net && fails % 2 == 0))

    /**
     * È il momento in cui la 4.1.24 scriveva «Canale non disponibile» ([Riapri.STOP]): ci si ferma davvero? Non finché la scala ha ancora
     * rimedi ([ladder], [more]), e mai mentre si sta passando all'altro formato che il server ha appena detto di avere ([early])
     */
    fun stopNow(early: Boolean, ladder: Boolean, more: Boolean): Boolean = !early && !(ladder && more)

    /** il gradino dopo i [done] già fatti; null = finiti */
    fun next(done: Int, steps: List<String>): String? = steps.getOrNull(done)
    /**
     * Il guaio dato dall'altro formato è una prova contro di lui? Sì un'immagine ferma, un formato rotto, un 404. No la linea occupata, il
     * collegamento caduto, il server in difficoltà (5xx) o un HLS che non fa in tempo a partire: lì non si sa
     */
    fun proven(freeze: Boolean, net: Boolean, busy: Boolean, http: Int): Boolean = freeze || (!busy && (!net || http in 400..499))
    /** quanto si aspetta la linea «occupata» sull'altro formato, da quando lo dice: 429, 458 e 509 vogliono dire proprio quello (è l'apertura
     *  appena chiusa, e c'è chi la conta per mezzo minuto), 403 e 503 possono voler dire altro */
    fun busyMs(http: Int): Long = if (http == 429 || http == 458 || http == 509) SLOT_MS else 15_000L

    /** finita la scala: per così tanto non si riapre più niente (il canale va avanti con l'audio e l'ultima immagine), poi si ricomincia */
    val REST_MS: Long get() = Regole.l(Reg.FERMO_REST) // 60 s
    fun resting(now: Long, until: Long): Boolean = now < until
    /** 4.1.27: rimedi finiti, prima del riposo: il canale in onda può restare com'è? Solo se è già l'indirizzo giusto ([same]: non l'ultimo provato),
     *  con il lettore di serie ([built]) e sta andando ([playing]); altrimenti si riapre una volta */
    fun restAsIs(freeze: Boolean, same: Boolean, built: Boolean, playing: Boolean): Boolean = freeze && same && built && playing
    const val REST_NOTE = "L'immagine non arriva: riprovo tra poco"

    /** lettura in uso davvero. [told] = null quella di serie (speciale; semplice solo sulle chiavette da 1 GB, [device] «D»), true semplice, false speciale */
    fun plain(told: Boolean?, device: String?): Boolean = told ?: (device == "D")
    /** il gradino «ts»: dalla speciale alla semplice (true), dalla semplice alla speciale (false) */
    fun toggle(told: Boolean?, device: String?): Boolean = !plain(told, device)
    /** due lettori costruiti così leggono il TS allo stesso modo? */
    fun same(a: Boolean?, b: Boolean?, device: String?): Boolean = plain(a, device) == plain(b, device)
    fun tsName(plain: Boolean): String = if (plain) TS_PLAIN else TS_SPECIAL
    fun fmtName(hls: Boolean): String = if (hls) FMT_HLS else FMT_TS
    /** l'altro formato (HLS se [hls]) è stato provato e non è servito: come si scrive ([FermoMemo]). Senza una prova ([proven]) vale un giorno */
    fun note(hls: Boolean, proven: Boolean): String = (if (proven) "no-" else "busy-") + (if (hls) "hls" else "ts")
    /**
     * (passo 3 e 4) L'appunto che lascia la domanda «c'è l'HLS?» quando la risposta non è un sì. «Non si sa» (linea occupata dal TS) è
     * l'appunto di sempre, senza prova. Il «no» ha un nome suo, [DENIED], ma solo quando è un no sicuro ([sure]): il server ha detto che
     * l'HLS non esiste. Un «no» che può passare da solo (server in difficoltà, tempo scaduto, collegamento rifiutato o caduto) lascia
     * l'appunto di sempre: lì l'HLS può ancora curare, e un blocco che poi cura si conta curato. Tutti valgono un giorno e per il lettore
     * sono lo stesso appunto ([FermoMemo.calm]: niente domanda e niente cambio dopo pochi secondi, e nei rimedi l'HLS resta al suo posto).
     * [DENIED] lo legge solo [Visti.state]: dove il server ha già detto che l'HLS non c'è, il passaggio all'HLS non è una cura in arrivo e
     * i blocchi si contano subito
     */
    const val DENIED = "deny-hls"
    fun asked(answer: Int, sure: Boolean): String = if (answer == NO && sure) DENIED else note(hls = true, proven = false)
    /** da quanto il server tace alla domanda per dire che è un «non si sa» anche senza aspettare fino in fondo (sono 8 secondi) */
    const val MUTE_MS = 5_000L
    /**
     * 4.1.29: la scala passa all'HLS mentre la domanda è ancora in viaggio, e la domanda si chiude ([Domanda]). Se era per un'immagine ferma e il
     * server taceva da [ms] vale lo stesso «non si sa» di quando si aspettava la fine: senza quell'appunto la visita dopo rifaceva la domanda e
     * cambiava a 4 secondi, e l'immagine vista e poi ferma deve restare com'era. Con lo schermo nero ([black]) si scrive solo il «no» sicuro
     */
    fun mute(state: Int, black: Boolean, ms: Long): Boolean = state == ASKING && !black && ms >= MUTE_MS
    /**
     * (passo 4) Il «no» alla domanda è sicuro? Sì se il server risponde bene ma al posto della lista manda un'altra cosa ([page]: una pagina),
     * o se rifiuta con un codice 4xx che non vuol dire «occupato». (passo 5) Prima solo 404 e 410: ma un 401 o un 400 dato dall'HLS alla
     * scala era già una prova contro di lui ([proven]), e alla domanda no. Adesso la regola è una sola, la stessa. No per tutto il resto:
     * errori del server (5xx), tempo scaduto, collegamento rifiutato o caduto ([http] 0), una risposta vuota. Lì non si sa se l'HLS c'è
     */
    fun sure(http: Int, page: Boolean): Boolean = page || proven(freeze = false, net = true, busy = http in SLOT_BUSY, http = http)
    /**
     * (passo 5) La stessa cosa, dai fatti che [Players.askHls] ha in mano a ogni passo della domanda: [hop] = quale indirizzo si sta leggendo
     * (1 = la lista chiesta, 2 e 3 = quello che c'è scritto dentro); [bytes] = quanti dati ha mandato; [listed] = era una lista; [http] = il
     * codice della risposta (200 = buona, 0 = nessuna risposta). Una pagina vale solo al posto della lista chiesta, e solo se il server ha
     * mandato qualcosa: l'ultimo pezzo ancora vuoto, o una risposta vuota, possono passare. Se la risposta alla domanda è un sì o «non si
     * sa», questo non lo guarda nessuno ([asked])
     */
    fun sureAt(hop: Int, bytes: Int, listed: Boolean, http: Int): Boolean = sure(http, page = hop == 1 && bytes > 0 && !listed && http in 200..299)
    /**
     * (passo 4) «Oggi qui l'HLS dell'app non ce l'ha fatta»: a 7 secondi dal cambio fatto a pochi secondi non si muoveva ancora ([late]),
     * oppure l'app lo ha lasciato senza una prova contro di lui ([gone]: non è partito in tempo, linea occupata, errore che può passare). Un
     * nome suo, diverso da «non si sa» ([note] senza prova). Vale un giorno e per il lettore è lo stesso appunto ([FermoMemo.calm]).
     * (passo 5) Si scrive solo quando lo si sa davvero: a 4 secondi dal cambio non si sa ancora, e lì l'appunto è quello di «non si sa»
     * ([FermoFmt.WRITE]). E lo legge [Visti.state], come il «no» sicuro ([DENIED]): su quel canale il passaggio all'HLS non è una cura in
     * arrivo, e i blocchi si contano subito, finché l'HLS messo dalla scala non va per 10 secondi o l'appunto scade
     */
    const val SLOW = "slow-hls"
    /** l'altro formato messo dopo pochi secondi (HLS se [hls]) è partito piano ([FermoFmt.STAYS]): che cosa si scrive */
    fun late(hls: Boolean): String = if (hls) SLOW else note(hls, proven = false)
    /** l'altro formato (HLS se [hls]) si lascia: che cosa si scrive. Con una prova ([proven]) «qui non serve», come sempre; senza, per l'HLS, [SLOW] */
    fun gone(hls: Boolean, proven: Boolean): String = if (hls && !proven) SLOW else note(hls, proven)
    /**
     * (passo 4) Fra gli appunti dell'HLS che valgono un giorno, uno che sa di più non si cambia con uno che sa di meno: il «no» sicuro
     * del server ([DENIED]) resta anche se poi l'HLS provato dall'app non parte senza una prova, e «oggi non ce l'ha fatta» ([SLOW]) resta
     * anche dopo un «non si sa». [old] = l'appunto che c'è, [new] = quello che si sta per scrivere: torna quello da scrivere (con l'ora di
     * adesso, come prima: per il lettore non cambia niente). «Qui non serve» ([note] con la prova) si scrive e si toglie come sempre
     */
    fun keep(old: String, new: String): String = if (rank(new) > 0 && rank(old) > rank(new)) old else new
    private fun rank(note: String): Int = when (note) { DENIED -> 3; SLOW -> 2; "busy-hls" -> 1; else -> 0 }
    /**
     * L'altro formato si lascia: l'appunto «qui non serve» si scrive subito? Sì se in questo canale scelto l'indirizzo di partenza ha mostrato
     * la sua prima immagine ([homeSeen]): c'è qualcosa a cui tornare. Sì anche se l'altro formato non ha mostrato niente ([otherSeen] falso):
     * che non è servito è vero comunque. No se quello di partenza non ha mai mostrato niente e l'altro sì: è l'unico che ogni tanto funziona, e
     * lasciarlo non dice niente a favore di quello di partenza. Lì l'appunto si tiene da parte e si scrive solo se poi il canale va davvero
     * senza, com'era prima: scritto subito, alla prossima apertura faceva aspettare di più prima di arrivarci
     */
    fun noteNow(homeSeen: Boolean, otherSeen: Boolean): Boolean = homeSeen || !otherSeen
    /** il gradino di un rimedio con il suo nome */
    fun base(name: String): String = when (name) { TS_PLAIN, TS_SPECIAL -> TS; FMT_HLS, FMT_TS -> FMT; else -> name }

    /** scritta per le righe del pannello */
    fun label(step: String): String = when (step) {
        TS_PLAIN -> "lettura semplice del video"
        TS_SPECIAL -> "lettura speciale del video"
        SOFT -> "decodifica software"
        FMT_HLS -> "altro formato (HLS)"
        FMT_TS -> "altro formato (TS)"
        VLC -> "passato a VLC"
        else -> "riaperto lo stesso canale"
    }

    /* ---- la decodifica software: solo dove serve davvero ---- */
    /** si può provare su questo video? Solo H.264 fino a 1080 righe (sopra, o in HEVC, le chiavette danno pochi fotogrammi al secondo);
     *  sulle chiavette da 1 GB ([device] «D») solo fino alla SD, come sempre. Misura o formato non ancora noti = no */
    fun softOk(height: Int, mime: String?, device: String?): Boolean =
        mime == "video/avc" && height in 1..(if (device == "D") 576 else 1080)
    /** tempo massimo per vedere se la decodifica software dà un'immagine fluida; poi il gradino è fallito */
    const val SOFT_MS = 30_000L
    /**
     * L'immagine tornata con la decodifica software è fluida? [frames] mostrati e [dropped] buttati in [ms]; [fps] = quelli del canale
     * (0 = non si sa). Servono almeno 12 fotogrammi al secondo (o il 60% di quelli del canale, se sono di più) e pochi buttati: un
     * fotogramma ogni tanto non è un rimedio, è un'altra immagine a scatti.
     */
    fun healthy(frames: Int, dropped: Int, ms: Long, fps: Float): Boolean {
        if (ms < 1000L) return false
        val per = frames * 1000f / ms
        // (un centesimo di margine: 30 fotogrammi al secondo su un canale da 50 sono proprio il 60%, e i conti con la virgola non sono esatti)
        return per + 0.01f >= maxOf(12f, if (fps > 0f) fps * 0.6f else 0f) && dropped * 3 <= frames
    }

    /* ---- attese ---- */
    /** dopo un'immagine ferma si riapre mai prima di così («Mai zero», vedi [Modo.delayMs]): anche con MirkoTeam e «x.vero» */
    const val MIN_WAIT_MS = 800L
    /** un gradino della scala non aspetta mai più di così, con tutti e due i profili: il giro ha già il suo riposo ([REST_MS]) */
    const val STEP_MAX_MS = 2_000L

    /**
     * Pausa prima di riaprire. [wait] = quella del profilo ([Riapri.next]); [freeze] = il guaio è un'immagine ferma o nera; [stepped] = si
     * sta provando un gradino della scala; [slow] = canale già visto che continua a dare un guaio per cui prima ci si sarebbe fermati con il
     * messaggio (non di rete, oppure di rete senza «x.vero» su un canale mai andato per 10 secondi); [fails] = tentativi di fila che non
     * hanno mostrato niente ([dry]): se fra un guaio e l'altro il canale si vede, le pause restano quelle del profilo, come nella 4.1.24.
     * Senza più il messaggio un guaio così sarebbe una riapertura al secondo per sempre: dal quinto tentativo di fila si aspetta 2, 4, 8,
     * 16, 30 secondi, con tutti e due i profili (mai meno di quanto aspettava già il profilo).
     * [early] = si sta passando all'HLS dopo pochi secondi ([FIRST_SEC]): si riapre dopo [MIN_WAIT_MS] con tutti e due i profili. Con «Come
     * MaxPlayer» erano 2 secondi: l'HLS arrivava 1,2 secondi più tardi, e più spesso risultava «partito piano» ([FermoFmt.late])
     */
    fun waitMs(wait: Long, freeze: Boolean, stepped: Boolean, slow: Boolean, fails: Int, early: Boolean = false): Long {
        if (early) return MIN_WAIT_MS
        if (stepped) return wait.coerceIn(MIN_WAIT_MS, STEP_MAX_MS)
        val w = if (freeze) maxOf(wait, MIN_WAIT_MS) else wait
        return if (slow && fails > Modo.TRIES) maxOf(w, backoff(fails)) else w
    }
    /**
     * Un gradino della scala riparte presto ([STEP_MAX_MS] al massimo)? Non su un canale mai visto ([seen]) con un indirizzo solo
     * ([addresses]): lì la scala è fatta solo di riaperture dello stesso indirizzo e alla fine può uscire il messaggio. Con le pause corte, con
     * «Come MaxPlayer» usciva due secondi prima che nella 4.1.24 (53 contro 55), e un canale che si riprendeva in quei due secondi lo trovava
     * già fermo. Lì restano le pause del profilo (2, 4, 8 secondi)
     */
    fun stepFast(seen: Boolean, addresses: Int): Boolean = seen || addresses > 1
    /** 2, 4, 8, 16, 30 secondi dal quinto tentativo di fila; prima niente */
    fun backoff(fails: Int): Long = if (fails > Modo.TRIES) Modo.delayMs(Modo.MAX, fails - Modo.TRIES) else 0L
    /** tentativi di fila senza immagine, dopo un altro: [n] quelli di prima; [sec] = secondi di immagine in movimento dati da questa apertura.
     *  Un'apertura che ha fatto vedere il canale azzera il conto; [held] = si sta solo aspettando la linea occupata, non è un tentativo */
    fun dry(n: Int, sec: Int, held: Boolean): Int = if (sec >= FermoFmt.SEEN_SEC) 0 else if (held) n else n + 1

    /* ---- 4.1.27: linee con un solo collegamento ---- */
    /** quanto certi fornitori contano ancora «in uso» un collegamento già chiuso (un HLS non ne ha nemmeno uno da chiudere) */
    val SLOT_MS: Long get() = Regole.l(Reg.FERMO_SLOT) // 40 s
    /** una risposta «occupato» (403, 458, 509…) adesso può essere ancora l'HLS chiesto o lasciato dall'app? [hlsAt] = quando, 0 = mai */
    fun slotHold(now: Long, hlsAt: Long): Boolean = hlsAt > 0L && now - hlsAt in 0 until SLOT_MS
    /** il collegamento caduto adesso può averlo chiuso il server per far posto alla domanda sull'HLS, fatta a [askAt] (0 = mai)? Quello che c'era
     *  già in memoria si vede ancora per qualche secondo: per questo 10 */
    const val CUT_MS = 10_000L
    fun cut(now: Long, askAt: Long): Boolean = askAt > 0L && now - askAt in 0 until CUT_MS
    /**
     * Il collegamento è caduto subito dopo la domanda ([cut]): si scrive l'appunto «qui la domanda costa una riapertura»? Solo se la domanda
     * è stata fatta in questo canale scelto ([answer] non è [NONE]) e un appunto non c'è già ([noted]). Se il cliente ha cambiato canale subito
     * dopo la domanda, il guaio è del canale nuovo, che nessuno ha interrogato: prima l'appunto finiva su quello, e per un giorno lì non si
     * cambiava più dopo 4 secondi. Il tentativo resta «non contato» lo stesso: può essere ancora la domanda di prima a occupare la linea
     */
    fun cutNote(cut: Boolean, answer: Int, noted: String): Boolean = cut && answer != NONE && noted.isEmpty()
    /** pausa prima di richiedere il canale per la [n]ª volta (da 1) mentre si aspetta che la linea si liberi */
    fun slotWait(n: Int): Long = (1_000L + 1_000L * n.coerceAtLeast(1)).coerceAtMost(5_000L)

    /* ---- 4.1.27: il cliente ha scelto un altro canale, e quello nuovo si sta preparando ---- */
    /**
     * Il lettore sta ancora mostrando il canale di prima perché quello nuovo si sta preparando? [wait] = canale scelto e non ancora aperto;
     * [lost] = il canale scelto non si può aprire (tolto dall'elenco, o per adulti fuori dall'Area riservata) ed è già uscita la scritta: non
     * si sta più preparando niente. Dietro la scritta c'è ancora il canale di prima, e se si ferma va riaperto, come nella 4.1.24: prima
     * restava fermo lì sotto. Con la VPN obbligatoria spenta no: lì il canale di prima non si deve riaprire, e [lost] resta falso.
     * Finché è true i guai del canale di prima non contano e non fanno riaprire niente
     */
    fun changing(wait: Boolean, lost: Boolean): Boolean = wait && !lost
    /**
     * (passo 2) Un guaio arrivato mentre il canale nuovo si prepara ([changing]) va tenuto da parte? Solo quelli che arrivano una volta sola
     * ([kind] «error»: errore del lettore, flusso chiuso): se il canale scelto poi non si apre, quello di prima è fermo dietro la scritta e
     * nessun controllo lo rivede. Un'immagine ferma o i dati che non arrivano si ritrovano da soli al controllo dopo
     */
    fun lateKeep(kind: String): Boolean = kind == "error"
    /**
     * La domanda «c'è l'altro formato?» si fa adesso? [fresh] = canale appena aperto, fermo sulla prima immagine; [frozen] = da quanti
     * secondi. Mai mentre il canale nuovo si prepara ([changing]): sarebbe una domanda sul canale di prima, che il cliente ha già lasciato
     */
    fun askNow(fresh: Boolean, frozen: Int, changing: Boolean): Boolean = fresh && !changing && frozen >= ASK_SEC
    /** e si passa adesso all'HLS, senza aspettare i 10 secondi? Solo con il sì del server ([answer]), e mai mentre il canale nuovo si prepara */
    fun earlyNow(fresh: Boolean, frozen: Int, answer: Int, changing: Boolean): Boolean = fresh && !changing && answer == YES && frozen >= FIRST_SEC
    /**
     * La risposta arrivata adesso è quella che si aspetta? Ogni domanda ha il suo numero ([asked]) e quello del canale scelto in quel momento
     * ([chosen]); [last] e [now] sono gli stessi due numeri adesso, [state] dice se si sta ancora aspettando. Una risposta lenta, partita per
     * il canale di prima, non deve passare per quella del canale nuovo: lì l'HLS può non esserci
     */
    fun answerMine(asked: Int, last: Int, chosen: Int, now: Int, state: Int): Boolean = asked == last && chosen == now && state == ASKING

    /* ---- 4: il pannello lo deve sapere ---- */
    const val UNSOLVED = "il canale continua a fermarsi: l'app riprova da sola"
    /** la riga «non risolto», una per canale scelto ([told] = già mandata), quando i tentativi di fila arrivano a [Modo.TRIES] e non ci si
     *  ferma. [quietNet] = guaio di rete con «x.vero»: lì resta il silenzio della 4.1.24 (un server occupato per venti secondi a inizio
     *  partita non è un errore vero; c'è già il controllo dell'operatore) */
    fun unsolved(told: Boolean, fails: Int, quietNet: Boolean): Boolean = !told && fails >= Modo.TRIES && !quietNet

    /* ---- la lettura semplice scelta dall'app non mostra niente ---- */
    /** secondi con il video riconosciuto ma senza nessuna immagine prima di lasciare la lettura semplice (certi canali hanno bisogno di
     *  quella speciale per partire). [startMs] = scorta chiesta prima di partire: chi ne vuole di più aspetta di più, come in [Modo.lightMs] */
    fun blindSec(startMs: Int): Int = (Modo.lightMs(startMs) / 1000L).toInt()

    /** l'immagine si è fermata ai primi fotogrammi dell'apertura ([frames] mostrati fin lì): il canale così non parte */
    const val START_FRAMES = 50
    fun atStart(frames: Int): Boolean = frames in 0..START_FRAMES

    /* ---- le prove per la causa ---- */
    /**
     * Coda del motivo di ogni riga «immagine ferma» (l'inizio resta «immagine ferma…» o «video nero…»: il pannello le riconosce da lì).
     * [frames] = fotogrammi mostrati da questa apertura; [queued] = dati dati al decoder nei secondi fermi; [dropped] = fotogrammi buttati
     * in quei secondi; [joins] = riattacchi sotto il lettore, l'ultimo [joinAgoSec] secondi fa (meno di 0 = non si sa); [plain] = lettura
     * del TS (null = non è un TS); [sw] = decoder software (null = non si sa). Corta: il pannello tiene 120 caratteri del motivo.
     * In coda tanti e mostrati zero = decoder muto; buttati che crescono = video in ritardo; in coda zero = fotogrammi tenuti da parte.
     */
    /**
     * Testa del motivo quando si lascia l'HLS messo dopo pochi secondi perché si ferma troppo spesso ([FermoFmt.spin], [FermoFmt.hop]).
     * [frozen] = immagine ferma con l'audio (se no rotellina); [sec] = secondi dell'ultima fermata; [hops] = erano fermate corte, passate da
     * sole. Comincia come gli altri motivi («immagine ferma da», «fermo da»): il pannello li riconosce da lì
     */
    fun stopWhy(frozen: Boolean, sec: Int, hops: Boolean): String =
        (if (frozen) "immagine ferma da " else "fermo da ") + "$sec s (" + (if (hops) "${FermoFmt.HOP_N} fermate in un minuto" else "la terza volta") + ")"
    fun proof(frames: Int, queued: Int, dropped: Int, joins: Int, joinAgoSec: Int, plain: Boolean?, sw: Boolean?): String =
        " · fotogrammi $frames, coda $queued, saltati $dropped, riattacchi $joins" + (if (joins > 0 && joinAgoSec >= 0) " ($joinAgoSec s fa)" else "") +
            (if (plain == null) "" else if (plain) " · semplice" else " · speciale") + (if (sw == null) "" else if (sw) " · sw" else " · hw")
}
