package com.kairos.xc

/**
 * 4.1.29 «cinque secondi di nero» (29 dicembre 2026; il titolare, per la terza volta: «se il cliente apre un canale non aspetta 10 secondi,
 * cambia prima il canale… meglio 4/5 secondi e poi se il canale va bene tiene il nuovo ts o hls»).
 * Un canale in diretta appena aperto, con lo schermo ancora nero (nessuna immagine, e non è una radio):
 *  - a [ASK_MS] l'app chiede al server se l'altro formato c'è, mentre il primo continua a provare. Si chiede solo l'HLS: è una lista, e pesa
 *    niente. Chiedere il TS vorrebbe dire aprire un collegamento vero in più, che su una linea con un solo collegamento può far chiudere
 *    quello del canale: dall'HLS al TS si passa senza chiedere;
 *  - a [GO_MS], se è ancora nero, si cambia. Da TS a HLS solo se il server ha detto «c'è», o «occupato» (429, 458, 509: con un solo collegamento
 *    lo tiene il nostro TS, che non mostra niente, e chiudendolo non si perde niente). Finché la risposta non arriva si aspetta: cambiare
 *    alla cieca interrompeva un TS che stava per partire, per un HLS che non c'era. Con un «no» sicuro non si cambia, e il TS ha i suoi tempi
 *    di sempre; con un «no» che può passare (vietato, server in difficoltà, tempo scaduto) si richiede una volta ([read]);
 *  - se i dati del video stanno arrivando ([coming]) si aspettano ancora [MORE_MS]: cambiare farebbe ricominciare da capo un canale che sta
 *    per partire. È l'errore della 3.5.0 e 3.5.1, dove l'altro formato partiva a 6 secondi senza guardare i dati e i canali solo lenti
 *    venivano interrotti di continuo (vedi [StartGuard]). Chi vuole più scorta prima di partire («MirkoTeam Medio» 5 secondi, «Piano» 8)
 *    ha quei secondi in più, ma solo finché la scorta cresce davvero;
 *  - il cambio si fa una volta per canale scelto ([used]). Se l'altro formato non va si torna a quello di partenza, con i tempi di sempre, e
 *    si continua a riprovare come prima: niente rimbalzi ogni 5 secondi.
 * I secondi di nero si contano dalla prima apertura vera del canale ([opened]), compresi quelli passati nell'anteprima ([tell]), e vanno avanti
 * anche mentre l'app riapre dopo un errore. Ripartono da zero quando il guaio non è del formato: linea occupata o rifiutata ([again]),
 * internet assente o VPN obbligatoria caduta ([shift]).
 * Tutto spento con «x.fermo» = «off». Un oggetto per schermata, azzerato a ogni canale scelto. Logica pura, il tempo lo dà chi chiama (NeroTest).
 */
class Nero {
    companion object {
        /** che cosa fare adesso ([tick]) */
        const val STAY = 0
        const val ASK = 1
        const val GO = 2

        val ASK_MS: Long get() = Regole.l(Reg.NERO_ASK) // 3 s
        val GO_MS: Long get() = Regole.l(Reg.NERO_GO) // 5 s
        /** il «paio di secondi» in più quando i dati arrivano */
        val MORE_MS: Long get() = Regole.l(Reg.NERO_MORE) // 2 s
        /** un «no» che può passare da solo si richiede dopo così tanto, una volta */
        const val AGAIN_MS = 3_000L
        /** l'audio va e l'immagine non c'è: secondi così prima di dire che è nero. Un canale appena partito può avere l'audio un attimo prima */
        const val DARK_SEC = 3
        /** un appunto dice che qui l'HLS è stato provato e non andava ([FermoMemo]): si cambia più tardi, e solo se il server dice «c'è». Non 10
         *  secondi: se il server l'HLS adesso lo dà, l'alternativa è vera */
        val DOUBT_MS: Long get() = Regole.l(Reg.NERO_DOUBT) // 7 s
        /** in questa stessa apertura dell'app, su questo canale, l'altro formato non era andato e quello di partenza sì, da solo e piano
         *  ([Ricordo.slow]): lì il cambio l'aveva fatto aspettare di più, e non si rifà prima di così. Se l'altro è stato provato e non andava ma del primo
         *  non si sa niente ([Ricordo.tried]) si aspettano solo [DOUBT_MS]: un guasto passa, e 10 secondi di nero non si fanno per un «forse» */
        val SLOW_MS: Long get() = Regole.l(Reg.NERO_SLOW) // 10 s
        /** l'altro formato, quando si è imparato, ci aveva messo almeno così tanto a partire: è buono ma lento, e la prossima volta che si parte da lui ha
         *  [SLOW_MS]. Con i 5 secondi lo si lasciava un attimo prima che partisse, per tornare su quello che resta nero: la seconda apertura era più
         *  lenta della prima ([late]) */
        const val LATE_MS = 4_000L
        /**
         * L'HLS messo in fretta dice «occupato» da così tanto, con il nostro TS già chiuso: su questa linea un «occupato» preso alla domanda non vuol
         * dire «lo tiene il TS», e da solo non basta più per cambiare ([Ricordo.refused]), finché un HLS non va. Qui però si aspetta ancora
         * ([NEW_MS], o i secondi di sempre): c'è chi conta il collegamento appena chiuso per molti secondi. Misurato: tornando al TS dopo 5
         * secondi, dove il server lo conta per 8, il canale partiva a 55-99 secondi al posto di 37
         */
        const val BUSY_MS = 5_000L
        /**
         * Quanto si aspetta quell'HLS «occupato» prima di tornare al TS, se da quando l'app è aperta su questa linea un HLS non è mai andato: può
         * essere un server che all'HLS risponde sempre così, e il TS era solo lento. Dove un HLS è già andato ([Ricordo.wasOk]) l'attesa resta quella
         * di sempre, 40 secondi ([Fermo.busyMs]): lì l'«occupato» è davvero il collegamento appena chiuso
         */
        const val NEW_MS = 20_000L
        /** ogni quanto si richiede il TS mentre l'HLS di partenza dice «occupato», e il TS lo diceva anche lui ([lineWait]) */
        const val LINE_MS = 10_000L
        /**
         * Si parte dal formato imparato ([Ricordo]) e il server dice «occupato» o «vietato»: di solito è il collegamento del canale di prima, e il formato
         * non c'entra. Si aspetta lì per così tanto, senza contare i tentativi. Poi si riparte dal formato del pannello, come un canale mai visto:
         * prima bastavano due rifiuti per dimenticare quello buono e finire sull'altro, che si sa già che resta nero
         */
        const val MINE_MS = 10_000L
        /** un «vietato» (403) invece vuol dire spesso «l'HLS per questa linea non c'è»: al secondo di fila si torna al TS, come in [HlsNo] */
        const val REFUSED_N = 2
        /** la scorta «cresce» se è cresciuta da meno di così */
        const val FLOW_MS = 2_000L
        /** byte in un controllo che valgono «i dati arrivano» finché il lettore non ha ancora scorta: una TV leggera ne manda 100.000 al secondo, una
         *  pagina d'errore o un server che manda due byte per tenere aperto non ci arrivano */
        const val FLOW_BYTES = 24_000L
        /** senza profilo il canale ha 12 secondi in tutto ([StartCap.CAP_MS]): con meno di così davanti un cambio non serve */
        val LAST_MS: Long get() = StartCap.CAP_MS - 4_000L
        /** senza profilo: secondi dell'altro formato, da quando si apre, prima di provare un'altra versione del canale */
        const val HOLD_MS = 4_000L

        /** i momenti in cui c'è qualcosa da decidere ([next]), in ordine */
        private val STEPS: LongArray get() = longArrayOf(ASK_MS, GO_MS, DOUBT_MS, SLOW_MS)

        /** la scorta in più chiesta da «Medio» e «Piano» prima di partire */
        fun extra(startMs: Int): Long = (startMs - 2_500).coerceAtLeast(0).toLong()

        /** il server ha detto chiaramente che quel formato non c'è (404, 410, un altro 4xx che non vuol dire «occupato», lista rotta)? Si cambia subito */
        fun sureNo(code: Int, http: Int): Boolean = code < 4_000 && HlsNo.sure(code, http)

        /**
         * Come si legge qui la risposta alla domanda «c'è l'HLS?». [answer] = quella di sempre ([Fermo.answer]), [http] = il codice del server (0 = nessuno).
         * Di serie anche 403 e 503 valgono «forse», come 458: per un'immagine già vista va bene, ma con lo schermo nero si lasciava un TS che stava
         * per partire per un HLS vietato. Qui «forse» è solo «troppi collegamenti» (429, 458, 509), o una lista che il server sta ancora
         * preparando. Un 403 no, a meno che su questa linea un HLS sia già andato ([ok]): lì vuol dire che la linea è piena, e la tiene il nostro TS
         */
        fun read(answer: Int, http: Int, ok: Boolean): Int =
            if (answer != Fermo.MAYBE || http < 400 || http in Occupata.DICE || (ok && http in Vero.REFUSED)) answer else Fermo.NO

        /**
         * Il motivo scritto al pannello. Comincia come sempre («non parte in N s»), e in coda dice in che formato si leggeva con le parole che il
         * pannello conosce già: «speciale» o «semplice» per il TS, «fotogrammi» per l'HLS. Prima lo capiva dai secondi, 25 o 15
         */
        fun why(ms: Long, hls: Boolean, plain: Boolean): String = "non parte in ${ms / 1000} s · " + (if (hls) "fotogrammi 0" else if (plain) "semplice" else "speciale")

        /* ---- dall'anteprima allo schermo intero ---- */
        /** [id] = canale; [t] = quando si è lasciata l'anteprima. Resta solo in memoria, e per pochi secondi */
        class Told(val id: Long, val t: Long, val at: Long, val used: Boolean, val quick: Boolean, val swapped: Boolean, val line: Boolean, val asks: Int, val answer: Int, val sure: Boolean, val fair: Boolean = true, val kept: Boolean = false, val gone: Boolean = false, val late: Boolean = false)
        const val TOLD_MS = 5_000L
        private var told: Told? = null
        fun pass(x: Told) { told = x }
        /** quello che l'anteprima sa del canale [id]: una volta sola, e solo se è di adesso */
        fun take(id: Long, now: Long): Told? { val x = told; told = null; return x?.takeIf { it.id == id && now - it.t in 0..TOLD_MS } }
    }

    /** da quando è nero (0 = non si conta) */
    var at = 0L
        private set
    /** il cambio dopo pochi secondi è già stato fatto, su questo canale scelto */
    var used = false
        private set
    /** l'altro formato in uso è stato messo dopo pochi secondi ([GO_MS]), o subito dopo un «no» sicuro: ha i tempi di [waitMs] e di [refuse] */
    var quick = false
        private set
    /** si sta usando l'altro formato perché quello di partenza non era partito: se va, lo si ricorda ([Ricordo]) */
    var swapped = false
        private set
    /** ci si è passati perché l'HLS diceva «occupato»: se lo dice anche il TS è la linea, non il formato, e si torna subito indietro ad aspettare lì */
    var line = false
        private set
    /** l'altro formato è stato provato e lasciato: se adesso parte quello di partenza, qui è solo lento */
    var failed = false
        private set
    /**
     * Quello di partenza ha avuto la sua occasione: aperto davvero e rimasto senza immagine per [GO_MS], o il server ha detto che non c'è. Se invece lo si
     * è lasciato per la linea (occupata, rifiutata, server in difficoltà per un attimo) che l'altro vada non dice niente del formato: si tiene
     * per questa visione, ma non si impara. Prima bastava una linea occupata per pochi secondi, e il «Formato» del pannello non valeva più
     */
    var fair = false
        private set
    /** l'altro formato è andato davvero, e da allora è lui quello del canale ([keep]): lo schermo intero non deve più tenerlo «in prova» */
    var kept = false
        private set
    /** il server ha detto che quello di partenza non c'è (404, 410…): l'altro ha i tempi di sempre, perché non c'è niente a cui tornare */
    var gone = false
        private set
    /** l'altro formato è partito, ma piano ([LATE_MS]) */
    var late = false
        private set
    /** quando questa schermata ha aperto il canale la prima volta, e se l'HLS messo in fretta è stato lasciato perché «occupato»: servono a [due] e a [busyDue] */
    private var first = 0L
    /** allargando l'anteprima il canale è stato riaperto da capo (lettore non prestato, «x.unico» = «off»), e quando: i secondi di nero continuano, ma quel
     *  formato ricomincia adesso, e lasciarlo dopo un attimo non dice che non va ([fair]) */
    private var told = false
    private var restAt = 0L
    private var shut = false
    /** quando il TS, provato perché l'HLS di partenza diceva «occupato», ha detto «occupato» anche lui ([lineWait]) */
    private var lineAt = 0L
    private var asks = 0
    private var askAt = 0L
    private var seen = false
    /** quando si è vista la prima immagine */
    private var seenAt = 0L
    private var swapAt = 0L
    private var openAt = 0L
    private var refs = 0
    private var hurry = false

    /** canale scelto. [t] = quello che si sa dall'anteprima dello stesso canale */
    fun open(t: Told? = null) {
        at = t?.at ?: 0L; used = t?.used ?: false; quick = t?.quick ?: false; swapped = t?.swapped ?: false; line = t?.line ?: false
        fair = t?.fair ?: false; kept = t?.kept ?: false; gone = t?.gone ?: false; late = t?.late ?: false; told = t != null; restAt = 0L; first = 0L; shut = false; lineAt = 0L
        failed = false; asks = t?.asks ?: 0; askAt = 0L; seen = false; seenAt = 0L; swapAt = t?.t ?: 0L; openAt = 0L; refs = 0; hurry = t?.quick ?: false; goodAt = 0L; flowClear()
    }
    /** quello che lo schermo intero deve sapere. Una domanda ancora senza risposta si rifà lì: la risposta arriverebbe qui. Se nell'anteprima
     *  un'immagine si era vista il nero non c'è: se lo schermo intero riapre il canale i secondi cominciano da lì */
    fun tell(id: Long, now: Long, answer: Int, sure: Boolean): Told {
        val open = answer == Fermo.ASKING
        return Told(id, now, if (seen) 0L else at, used, quick, swapped, line, if (open) 0 else asks, if (open) Fermo.NONE else answer, sure, fair, kept, gone, late)
    }

    /** si apre adesso un indirizzo di questo canale */
    fun opened(now: Long) { if (at == 0L) at = now; if (first == 0L) { first = now; if (told) restAt = now }; openAt = now; flowClear() }
    /** linea occupata o rifiutata: i secondi ripartono dalla prossima apertura */
    fun again() { at = 0L }
    /** il canale non si è ancora visto e il profilo ha girato l'indirizzo da solo, dopo un errore («Come MirkoTeam» senza «x.vero»): i 5 secondi
     *  ripartono sull'indirizzo nuovo, e se va è lui quello da ricordare ([fair]). [no] = il server ha detto che quello di prima non c'è */
    fun turn(now: Long, no: Boolean = false) { val f = no || tried(now); gone = no; swapped = !swapped; if (swapped) fair = f; kept = false; late = false; quick = false; line = false; again() }
    /** aperto e nero da almeno [GO_MS]? Con la linea occupata o rifiutata i secondi sono ripartiti da zero ([again]) */
    private fun tried(now: Long): Boolean = at > 0L && now - maxOf(at, restAt) >= GO_MS
    /** internet assente, VPN caduta: finché dura non si conta */
    fun shift(now: Long) { if (at > 0L) at = now }
    /** si è vista un'immagine (o è una radio): da qui valgono le regole di sempre */
    fun shown(now: Long = 0L) { if (!seen && swapped && openAt > 0L && now - openAt >= LATE_MS) late = true; if (!seen) seenAt = now; seen = true }
    /** secondi di nero fin qui, in millesimi */
    fun ms(now: Long): Long = if (at == 0L || seen) 0L else now - at

    /** si passa all'altro formato perché quello di partenza non era partito. [fast] = dopo pochi secondi ([tick]) o per un «no» sicuro; [busy] = diceva
     *  «occupato»; [no] = il server ha detto che non c'è (404, 410…) */
    fun swap(now: Long, fast: Boolean, busy: Boolean = false, no: Boolean = false) { gone = no; fair = no || (!busy && tried(now)); kept = false; late = false; used = true; swapped = true; quick = fast; line = busy; swapAt = now; at = now; refs = 0; hurry = fast; flowClear() }
    /** l'altro formato si lascia, si torna a quello di partenza. [busy] = diceva «occupato». Se era il TS chiesto perché l'HLS diceva «occupato» ([line]) non è
     *  stato provato davvero: il cambio dopo pochi secondi resta possibile */
    fun back(now: Long = 0L, busy: Boolean = false) { if (busy) { if (line) { lineAt = now; used = false } else if (quick) shut = true }; if (swapped) failed = true; hurry = line; swapped = false; quick = false; line = false }
    /** la linea era occupata anche per il TS, poco fa: si aspetta sull'HLS, e il TS si richiede ogni [LINE_MS]. Chi all'HLS risponde sempre «occupato» il TS
     *  lo dà appena si libera il collegamento di prima: restando solo sull'HLS il canale non partiva più */
    fun lineWait(now: Long): Boolean = lineAt > 0L && now - lineAt < LINE_MS

    /**
     * Senza profilo, finiti i rimedi di sempre: ci si ferma con «Canale non disponibile»? Sì se l'altro formato è già stato provato e su questo canale non
     * si è visto niente. Provandolo subito i rimedi finiscono prima dei 12 secondi ([StartCap.CAP_MS]), e al posto di quella scritta usciva «Riprovo da
     * solo tra poco»: altri tre giri a vuoto, e quella vera anche due minuti dopo di prima
     */
    fun ends(shown: Boolean): Boolean = used && !shown && !seen

    /** l'altro formato va: da qui è lui quello del canale */
    fun keep() { if (swapped) kept = true; swapped = false; quick = false; line = false; failed = false; hurry = false }

    /** l'HLS messo in fretta risponde «occupato» o «vietato» ([http]), con il TS già chiuso; [sig] = la linea. true = si torna subito al TS */
    fun refuse(now: Long, http: Int, sig: String): Boolean {
        refs = if (http in Vero.REFUSED) refs + 1 else 0
        if (refs >= REFUSED_N || now - swapAt >= BUSY_MS) Ricordo.refused(sig)
        return refs >= REFUSED_N
    }
    /** pausa prima di richiedere una linea «occupata», la [n]ª volta (da 1). Dopo un cambio fatto in fretta quello che la occupa è quasi sempre il
     *  collegamento appena chiuso, che si libera in pochi secondi: una richiesta al secondo per le prime otto, come fa già «x.vero», poi ogni 2, al
     *  posto di 2, 3, 4, 5 ([normal]). [mine] = si aspetta sul formato imparato ([MINE_MS]): anche lì è il canale di prima, e con le pause lunghe
     *  quei secondi passavano in tre richieste */
    fun slotWait(n: Int, normal: Long, mine: Boolean = false): Long = if (hurry || mine) minOf(normal, (if (n <= 8) 1_000L else 2_000L)) else normal

    /* ---- i dati arrivano? ---- */
    private var buf = 0L
    private var bytes = -1L
    private var flowAt = 0L
    private var buf0 = 0L
    private var buf0At = 0L
    private fun flowClear() { buf = 0L; bytes = -1L; flowAt = 0L; buf0 = 0L; buf0At = 0L }

    /** a ogni controllo: [buf] = scorta di video nel lettore, in millesimi; [bytes] = byte arrivati dalla rete da quando l'app è aperta */
    fun feed(now: Long, buf: Long, bytes: Long) {
        // finché il lettore non ha scorta contano i byte: il video sta arrivando ma manca ancora il primo fotogramma intero
        if (buf > this.buf || (buf <= 0L && this.bytes >= 0L && bytes - this.bytes >= FLOW_BYTES)) flowAt = now
        if (buf > 0L && buf0At == 0L) { buf0 = buf; buf0At = now }
        this.buf = buf; this.bytes = bytes
    }
    /** i dati stanno arrivando adesso? */
    fun flowing(now: Long): Boolean = flowAt > 0L && now - flowAt <= FLOW_MS

    /**
     * Il canale sta per partire: si aspetta ancora? Finché i dati arrivano sì, fino a [MORE_MS] dopo l'ora del cambio [min], più la scorta di
     * «Medio» e «Piano». Oltre, altri [MORE_MS] al massimo e solo se, al passo visto fin lì, la scorta si riempie in quel tempo: un canale che
     * manda un secondo di video ogni tre non partirebbe bene comunque
     */
    private fun coming(now: Long, min: Long, startMs: Int): Boolean {
        if (!flowing(now)) return false
        val left = min + MORE_MS + extra(startMs) - (now - at)
        if (left > 0L) return true
        val more = left + MORE_MS
        if (more <= 0L || buf <= 0L) return false
        val ms = now - buf0At
        if (ms < 1_000L) return true // la scorta ha appena cominciato a crescere: il passo non si sa ancora
        val grown = buf - buf0
        return grown > 0L && (startMs - buf) * ms <= more * grown
    }

    /**
     * Che cosa fare adesso: niente, chiedere al server ([ASK]), cambiare formato ([GO]). Dopo [feed].
     * [hls] = si sta aprendo un HLS (l'altro è il TS); [other] = l'altro formato c'è nell'elenco del canale; [answer] e [sure] = la risposta alla
     * domanda sull'HLS; [startMs] = scorta chiesta prima di partire; [dark] = da quanti secondi l'audio va senza immagine (-1 = il canale non è
     * ancora partito); [doubt] = un appunto dice che qui l'HLS non andava; [slow] = qui il canale parte da solo, piano; [tried] = qui l'altro formato è stato appena provato e non andava; [lineNo] = su questa
     * linea l'HLS ha già detto di no anche a TS chiuso ([Ricordo.refused]): un «occupato» da solo non basta più
     */
    fun tick(now: Long, hls: Boolean, other: Boolean, answer: Int, sure: Boolean, startMs: Int, dark: Int = -1, doubt: Boolean = false, slow: Boolean = false, tried: Boolean = false, lineNo: Boolean = false): Int {
        if (at == 0L || seen || used || !other) return STAY
        val t = now - at
        if (!hls) {
            if (t >= ASK_MS && (answer == Fermo.NONE || (answer == Fermo.NO && !sure && asks == 1 && now - askAt >= AGAIN_MS))) { asks++; askAt = now; return ASK }
            val yes = when (answer) {
                Fermo.YES -> true
                Fermo.MAYBE -> !doubt && !lineNo
                else -> false // «no», o non ha ancora risposto: finché non si sa se c'è, il TS continua a provare
            }
            if (!yes) return STAY
        }
        val min = if (slow) SLOW_MS else if (tried || (doubt && !hls)) DOUBT_MS else GO_MS
        if (t < min) return STAY
        // l'audio va: i dati ci sono tutti e l'immagine non arriva. Aspettare che ne arrivino altri non serve
        if (dark >= 0) return if (dark >= DARK_SEC) GO else STAY
        return if (coming(now, min, startMs)) STAY else GO
    }
    /** fra quanto c'è qualcosa da decidere (0 = al prossimo controllo di sempre): il controllo passa una volta al secondo, e senza questo i 5 secondi
     *  diventavano 5-6 */
    fun next(now: Long, hls: Boolean): Long {
        if (at == 0L || seen || used) return 0L
        val t = now - at
        val to = STEPS.firstOrNull { t < it && (!hls || it != ASK_MS) } ?: return 0L
        return (to - t).takeIf { it < 1_000L } ?: 0L
    }

    /** quanto ha l'altro formato per partire: [normal] = i secondi di sempre ([Modo.waitMs]). Solo l'HLS messo in fretta ne ha di meno: [Fermo.tryMs], una
     *  decina, se non arriva niente; quelli di sempre se i pezzi arrivano. Erano 5: un HLS buono ma lento veniva lasciato per tornare su un TS morto, e il
     *  canale partiva dopo un minuto e mezzo. Il TS no: si viene da un HLS che non parte, e tornarci prima non serve a niente */
    fun waitMs(now: Long, hls: Boolean, startMs: Int, normal: Long): Long =
        if (!quick || !hls || gone || flowing(now)) normal else minOf(normal, Fermo.tryMs(startMs))
    /** quanto si aspetta l'altro formato «occupato» prima di lasciarlo: [normal] = come sempre ([Fermo.busyMs]); [ok] = su questa linea un HLS è già andato */
    fun busyMs(hls: Boolean, ok: Boolean, normal: Long): Long = if (!quick || !hls || gone || ok) normal else minOf(normal, NEW_MS)
    /**
     * La scritta non deve uscire dopo di prima. I tentativi si contano sull'indirizzo di partenza, e i giri in più di questa regola li fanno slittare: qui
     * c'è l'ora a cui, con un TS di partenza che non va e l'altro formato nemmeno, la scritta usciva già (misurata con il simulatore sul codice di
     * prima di questa regola; [max] = «Come MaxPlayer»). Vale solo per un canale mai visto, e la guarda il prossimo guaio: un tentativo che sta andando non si interrompe
     */
    fun due(now: Long, max: Boolean): Boolean = first > 0L && !seen && now - first >= (if (gone) (if (max) 29_000L else 18_000L) else if (max) 154_000L else 88_000L)
    /** secondi da quando questa schermata ha aperto il canale: per la riga al pannello, quando a decidere è [due] */
    fun sec(now: Long): Long = if (first == 0L) 0L else (now - first) / 1000
    /** lo stesso per «linea già in uso»: l'HLS messo in fretta diceva «occupato», lo si è lasciato per il TS e il canale è ancora nero. Prima si arrivava
     *  all'HLS dopo i 25 secondi del TS, e la scritta usciva dopo altri 40 ([Occupata.DOPO_MS]) */
    fun busyDue(now: Long): Boolean = shut && first > 0L && !seen && !flowing(now) && now - first >= Modo.waitMs("ts") + Occupata.DOPO_MS

    /** senza profilo: l'altro formato è appena stato messo e può ancora partire. Non gli si passa sopra con un'altra versione del canale */
    fun holds(now: Long): Boolean = swapped && !seen && (now - maxOf(swapAt, openAt) < HOLD_MS || flowing(now))

    /**
     * Senza profilo ci sono due regole più vecchie, che cambiano formato senza guardare se c'è e se i dati arrivano: a 6 secondi ([StartCap.OTHER_MS]) e a
     * 10 ([StartGuard]). Partendo dal TS devono aspettare? [ms] = da quando si conta; [yes] = si sa che l'altro formato c'è.
     *  - ancora nero: sì finché decide questa ([LAST_MS]), e poi finché i dati arrivano, se non si sa di un altro formato buono. Prima un TS che partiva
     *    da solo a 7 secondi si lasciava a 6 per un HLS che non aveva risposto, e usciva «Canale non disponibile»;
     *  - l'immagine è appena comparsa: [MORE_MS] per mettersi in moto. I secondi di quelle regole si contano dall'apertura, e il canale si lasciava
     *    nell'istante in cui si vedeva. Se è comparsa tardi e i dati arrivano altri [MORE_MS]: quel lettore vuole otto secondi di scorta prima di
     *    partire, e due non gli bastano sempre. Un'immagine arrivata presto e rimasta ferma no: lì si cambia quando si cambiava prima
     */
    fun waits(now: Long, ms: Long, yes: Boolean): Boolean = at > 0L && !used && (if (seen) now - seenAt < (if (seenAt - at >= GO_MS && flowing(now)) 2 * MORE_MS else MORE_MS)
        else ms < LAST_MS || (!yes && flowing(now)))
    /** senza profilo: fra quanto finisce il tempo di questa regola ([LAST_MS]) e tocca a quelle vecchie, se manca meno di un secondo (0 = no). [ms] = come
     *  in [waits]. Guardavano una volta al secondo, e gli 8 secondi diventavano 9 */
    fun last(ms: Long): Long = if (at == 0L || seen || used) 0L else (LAST_MS - ms).takeIf { it in 1L until 1_000L } ?: 0L

    private var goodAt = 0L
    /** senza profilo non c'è un conto della visione buona: [ok] = il canale va e si vede. true quando va da [Modo.GOOD_SEC] secondi di fila */
    fun good(now: Long, ok: Boolean): Boolean {
        if (!ok) { goodAt = 0L; return false }
        if (goodAt == 0L) goodAt = now
        return now - goodAt >= Modo.GOOD_SEC * 1000L
    }
}

/**
 * 4.1.29: «quando il cliente torna su quel canale si riparte dal formato che andava bene», ma solo finché l'app resta aperta: qui, nella memoria
 * del processo, e mai sul disco. Il titolare ha fatto togliere la memoria di 14 giorni (4.1.27, «non è fedele a Mirko Team»).
 *  - si impara solo da un'immagine andata per [Modo.GOOD_SEC] secondi con l'altro formato, quando quello di partenza non era partito ([learn]);
 *  - si dimentica se quel formato poi non va ([forget]), e non vale più se il pannello cambia formato o linea: l'appunto porta la firma
 *    dell'indirizzo ([sig]), senza l'indirizzo;
 *  - si tiene anche il contrario: l'altro formato provato e non andato ([tried], e [slow] quando poi il primo è partito da solo), per non
 *    interrompere ogni volta un canale che parte piano;
 *  - per i canali dell'Area riservata la chiave è vuota: non si scrive niente, e uscendo non resta niente.
 * Thread principale. Prove in NeroTest.
 */
object Ricordo {
    private const val HLS = 1
    private const val TS = 2
    private const val SLOW = 3
    private const val TRIED = 4
    const val MAX = 400
    private class V(val sig: String, val how: Int, val late: Boolean = false)
    private val m = LinkedHashMap<String, V>()
    private val no = HashSet<String>()
    private val ok = HashSet<String>()

    /** la firma: [fmt] = «Formato» del pannello, che decide da quale indirizzo si parte; [url] = quell'indirizzo, senza il canale (vale per tutte le
     *  sue versioni). Dell'indirizzo resta solo un numero */
    fun sig(fmt: String, url: String): String = fmt + "|" + url.substringBeforeLast('/').hashCode()

    /** il canale [key] è andato con l'altro formato ([hls]); [home] = quello di partenza è HLS; [late] = è partito, ma piano ([Nero.late]) */
    fun learn(key: String, sig: String, hls: Boolean, home: Boolean, late: Boolean = false) {
        if (key.isEmpty()) return
        m.remove(key)
        if (hls != home) put(key, V(sig, if (hls) HLS else TS, late))
    }
    /** l'altro formato non era andato e quello di partenza poi è partito da solo: qui è lento, e il primo ha di nuovo 10 secondi */
    fun slow(key: String, sig: String) { if (key.isNotEmpty()) { m.remove(key); put(key, V(sig, SLOW)) } }
    /** l'altro formato, messo in fretta, è stato provato e lasciato; del primo ancora non si sa. Un [slow] di prima resta: ne sa di più */
    fun tried(key: String, sig: String) { if (key.isNotEmpty() && m[key]?.let { it.sig == sig && it.how == SLOW } != true) { m.remove(key); put(key, V(sig, TRIED)) } }
    private fun put(key: String, v: V) { m[key] = v; while (m.size > MAX) m.remove(m.keys.first()) }
    fun forget(key: String) { m.remove(key) }
    /** si era partiti dal formato imparato e oggi non va: si dimentica. [no] = era un HLS e il server ha detto chiaramente che non c'è: è di nuovo un canale mai
     *  visto, con i suoi 5 secondi, perché prima di passare all'HLS glielo si chiede comunque. Negli altri casi l'altro formato si riprova dopo
     *  [Nero.DOUBT_MS]. Prima erano 7 secondi sempre (visto con la TV simulata: 11 secondi di nero al posto di 7) */
    fun gone(key: String, sig: String, no: Boolean) { forget(key); if (!no) tried(key, sig) }
    fun clear() { m.clear(); no.clear(); ok.clear() }

    /** da quale indirizzo si parte: 0 = il primo, come sempre. [hls] = i formati degli indirizzi del canale, in ordine */
    fun start(key: String, sig: String, hls: List<Boolean>): Int {
        val v = m[key]?.takeIf { it.sig == sig && (it.how == HLS || it.how == TS) } ?: return 0
        return hls.indexOf(v.how == HLS).coerceAtLeast(0)
    }
    /** il formato da cui si parte qui va, ma piano: quello del pannello ([slow]) o quello imparato ([learn]) */
    fun isSlow(key: String, sig: String): Boolean = m[key]?.let { it.sig == sig && (it.how == SLOW || it.late) } == true
    fun wasTried(key: String, sig: String): Boolean = m[key]?.let { it.sig == sig && it.how == TRIED } == true

    /** su questa linea ([sig]) l'HLS ha risposto «occupato» o «vietato» anche con il TS chiuso: non era il nostro collegamento. Dove un HLS si è già visto
     *  ([wasOk]) il «no» riguarda quel canale, o quel momento, e per gli altri non vuol dire niente: prima un canale solo vietato bastava perché su tutta la
     *  linea un «occupato» non facesse più cambiare, e un canale nero restava nero (visto con la TV simulata) */
    fun refused(sig: String) { if (sig !in ok) no.add(sig) }
    fun lineNo(sig: String): Boolean = sig in no
    /** l'HLS su questa linea va */
    fun lineOk(sig: String) { no.remove(sig); if (sig.isNotEmpty()) ok.add(sig) }
    /** da quando l'app è aperta, su questa linea un HLS si è visto almeno una volta? */
    fun wasOk(sig: String): Boolean = sig in ok
}
