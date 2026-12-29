package com.kairos.xc

/**
 * 4.1.29 «cinque secondi di nero» (29 dicembre 2026; il titolare, per la terza volta: «se il cliente apre un canale non aspetta 10 secondi,
 * cambia prima il canale… meglio 4/5 secondi e poi se il canale va bene tiene il nuovo ts o hls»).
 * Un canale in diretta appena aperto, con lo schermo ancora nero (nessuna immagine, e non è una radio):
 *  - a [ASK_MS] l'app chiede al server se l'altro formato c'è, mentre il primo continua a provare. Si chiede solo l'HLS: è una lista, e pesa
 *    niente. Chiedere il TS vorrebbe dire aprire un collegamento vero in più, che su una linea con un solo collegamento può far chiudere
 *    quello del canale: dall'HLS al TS si passa senza chiedere;
 *  - a [GO_MS], se è ancora nero, si cambia. Da TS a HLS se il server ha detto «c'è», o «occupato»: con un solo collegamento lo tiene il
 *    nostro TS, che non mostra niente, e chiudendolo non si perde niente. Se la risposta non arriva si cambia a [SILENT_MS]. Con un «no»
 *    sicuro non si cambia, e il TS ha i suoi tempi di sempre; con un «no» che può passare (server in difficoltà, tempo scaduto) si
 *    richiede una volta;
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

        const val ASK_MS = 3_000L
        const val GO_MS = 5_000L
        /** domanda fatta a [ASK_MS] e nessuna risposta: non si aspetta oltre. Un server che non risponde a una lista in tre secondi e mezzo non dice
         *  niente, e chi guarda ha già aspettato abbastanza */
        const val SILENT_MS = 6_500L
        /** il «paio di secondi» in più quando i dati arrivano */
        const val MORE_MS = 2_000L
        /** un «no» che può passare da solo si richiede dopo così tanto, una volta */
        const val AGAIN_MS = 3_000L
        /** l'audio va e l'immagine non c'è: secondi così prima di dire che è nero. Un canale appena partito può avere l'audio un attimo prima */
        const val DARK_SEC = 3
        /** un appunto dice che qui l'HLS è stato provato e non andava ([FermoMemo]): si cambia più tardi, e solo se il server dice «c'è». Non 10
         *  secondi: se il server l'HLS adesso lo dà, l'alternativa è vera */
        const val DOUBT_MS = 7_000L
        /** in questa stessa apertura dell'app, su questo canale, l'altro formato non era andato e quello di partenza sì, da solo e piano
         *  ([Ricordo.slow]): lì il cambio l'aveva fatto aspettare di più, e non si rifà prima di così. Se l'altro è stato provato e non andava ma del primo
         *  non si sa niente ([Ricordo.tried]) si aspettano solo [DOUBT_MS]: un guasto passa, e 10 secondi di nero non si fanno per un «forse» */
        const val SLOW_MS = 10_000L
        /**
         * L'HLS messo in fretta dice «occupato» da così tanto, con il nostro TS già chiuso: su questa linea un «occupato» preso alla domanda non vuol
         * dire «lo tiene il TS», e da solo non basta più per cambiare ([Ricordo.refused]), finché un HLS non va. Qui però si aspetta ancora, quanto si
         * è sempre aspettato ([Fermo.busyMs]): c'è chi conta il collegamento appena chiuso per molti secondi. Misurato: tornando al TS dopo 5
         * secondi, dove il server lo conta per 8, il canale partiva a 55-99 secondi al posto di 37
         */
        const val BUSY_MS = 5_000L
        /** un «vietato» (403) invece vuol dire spesso «l'HLS per questa linea non c'è»: al secondo di fila si torna al TS, come in [HlsNo] */
        const val REFUSED_N = 2
        /** tempo dell'HLS messo in fretta se non arriva nemmeno un pezzo di video: gli stessi 5 secondi. Se i pezzi arrivano ne ha di più ([waitMs]) */
        const val TRY_MS = GO_MS
        /** la scorta «cresce» se è cresciuta da meno di così */
        const val FLOW_MS = 2_000L
        /** byte in un controllo che valgono «i dati arrivano» finché il lettore non ha ancora scorta: una TV leggera ne manda 100.000 al secondo, una
         *  pagina d'errore o un server che manda due byte per tenere aperto non ci arrivano */
        const val FLOW_BYTES = 24_000L
        /** senza profilo il canale ha 12 secondi in tutto ([StartCap.CAP_MS]): con meno di così davanti un cambio non serve */
        const val LAST_MS = StartCap.CAP_MS - 4_000L
        /** senza profilo: secondi dell'altro formato, da quando si apre, prima di provare un'altra versione del canale */
        const val HOLD_MS = 4_000L

        /** i momenti in cui c'è qualcosa da decidere ([next]), in ordine */
        private val STEPS = longArrayOf(ASK_MS, GO_MS, SILENT_MS, DOUBT_MS, SLOW_MS)

        /** la scorta in più chiesta da «Medio» e «Piano» prima di partire */
        fun extra(startMs: Int): Long = (startMs - 2_500).coerceAtLeast(0).toLong()

        /** il server ha detto chiaramente che quel formato non c'è (404, 410, un altro 4xx che non vuol dire «occupato», lista rotta)? Si cambia subito */
        fun sureNo(code: Int, http: Int): Boolean = code < 4_000 && HlsNo.sure(code, http)

        /**
         * Il motivo scritto al pannello. Comincia come sempre («non parte in N s»), e in coda dice in che formato si leggeva con le parole che il
         * pannello conosce già: «speciale» o «semplice» per il TS, «fotogrammi» per l'HLS. Prima lo capiva dai secondi, 25 o 15
         */
        fun why(ms: Long, hls: Boolean, plain: Boolean): String = "non parte in ${ms / 1000} s · " + (if (hls) "fotogrammi 0" else if (plain) "semplice" else "speciale")

        /* ---- dall'anteprima allo schermo intero ---- */
        /** [id] = canale; [t] = quando si è lasciata l'anteprima. Resta solo in memoria, e per pochi secondi */
        class Told(val id: Long, val t: Long, val at: Long, val used: Boolean, val quick: Boolean, val swapped: Boolean, val line: Boolean, val asks: Int, val answer: Int, val sure: Boolean)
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
    private var asks = 0
    private var askAt = 0L
    private var seen = false
    private var swapAt = 0L
    private var openAt = 0L
    private var refs = 0
    private var hurry = false

    /** canale scelto. [t] = quello che si sa dall'anteprima dello stesso canale */
    fun open(t: Told? = null) {
        at = t?.at ?: 0L; used = t?.used ?: false; quick = t?.quick ?: false; swapped = t?.swapped ?: false; line = t?.line ?: false
        failed = false; asks = t?.asks ?: 0; askAt = 0L; seen = false; swapAt = t?.t ?: 0L; openAt = 0L; refs = 0; hurry = false; goodAt = 0L; flowClear()
    }
    /** quello che lo schermo intero deve sapere. Una domanda ancora senza risposta si rifà lì: la risposta arriverebbe qui. Se nell'anteprima
     *  un'immagine si era vista il nero non c'è: se lo schermo intero riapre il canale i secondi cominciano da lì */
    fun tell(id: Long, now: Long, answer: Int, sure: Boolean): Told {
        val open = answer == Fermo.ASKING
        return Told(id, now, if (seen) 0L else at, used, quick, swapped, line, if (open) 0 else asks, if (open) Fermo.NONE else answer, sure)
    }

    /** si apre adesso un indirizzo di questo canale */
    fun opened(now: Long) { if (at == 0L) at = now; openAt = now; flowClear() }
    /** linea occupata o rifiutata: i secondi ripartono dalla prossima apertura */
    fun again() { at = 0L }
    /** il canale non si è ancora visto e il profilo ha girato l'indirizzo da solo, dopo un errore («Come MirkoTeam» senza «x.vero»): i 5 secondi
     *  ripartono sull'indirizzo nuovo, e se va è lui quello da ricordare */
    fun turn() { swapped = !swapped; quick = false; line = false; again() }
    /** internet assente, VPN caduta: finché dura non si conta */
    fun shift(now: Long) { if (at > 0L) at = now }
    /** si è vista un'immagine (o è una radio): da qui valgono le regole di sempre */
    fun shown() { seen = true }
    /** secondi di nero fin qui, in millesimi */
    fun ms(now: Long): Long = if (at == 0L || seen) 0L else now - at

    /** si passa all'altro formato perché quello di partenza non era partito. [fast] = dopo pochi secondi ([tick]) o per un «no» sicuro; [busy] = diceva «occupato» */
    fun swap(now: Long, fast: Boolean, busy: Boolean = false) { used = true; swapped = true; quick = fast; line = busy; swapAt = now; at = now; refs = 0; hurry = fast; flowClear() }
    /** l'altro formato si lascia, si torna a quello di partenza */
    fun back() { if (swapped) failed = true; hurry = line; swapped = false; quick = false; line = false }
    /** l'altro formato va: da qui è lui quello del canale */
    fun keep() { swapped = false; quick = false; line = false; failed = false; hurry = false }

    /** l'HLS messo in fretta risponde «occupato» o «vietato» ([http]), con il TS già chiuso; [sig] = la linea. true = si torna subito al TS */
    fun refuse(now: Long, http: Int, sig: String): Boolean {
        refs = if (http in Vero.REFUSED) refs + 1 else 0
        if (refs >= REFUSED_N || now - swapAt >= BUSY_MS) Ricordo.refused(sig)
        return refs >= REFUSED_N
    }
    /** pausa prima di richiedere una linea «occupata», la [n]ª volta (da 1). Dopo un cambio fatto in fretta quello che la occupa è quasi sempre il
     *  collegamento appena chiuso, che si libera in pochi secondi: una richiesta al secondo per le prime otto, come fa già «x.vero», poi ogni 2, al posto di 2, 3, 4, 5 ([normal]) */
    fun slotWait(n: Int, normal: Long): Long = if (hurry) minOf(normal, (if (n <= 8) 1_000L else 2_000L)) else normal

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
                Fermo.ASKING -> !doubt && !lineNo && asks <= 1 && t >= SILENT_MS
                else -> false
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
        val to = STEPS.firstOrNull { t < it && (!hls || (it != ASK_MS && it != SILENT_MS)) } ?: return 0L
        return (to - t).takeIf { it < 1_000L } ?: 0L
    }

    /** quanto ha l'altro formato per partire: [normal] = i secondi di sempre ([Modo.waitMs]). Solo l'HLS messo in fretta ne ha di meno: se non arriva
     *  niente [TRY_MS], se i pezzi arrivano [Fermo.tryMs]. Il TS no: si viene da un HLS che non parte, e tornarci prima non serve a niente */
    fun waitMs(now: Long, hls: Boolean, startMs: Int, normal: Long): Long =
        if (!quick || !hls) normal else minOf(normal, if (flowing(now)) Fermo.tryMs(startMs) else TRY_MS)
    /** senza profilo: l'altro formato è appena stato messo e può ancora partire. Non gli si passa sopra con un'altra versione del canale */
    fun holds(now: Long): Boolean = swapped && !seen && (now - maxOf(swapAt, openAt) < HOLD_MS || flowing(now))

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
    private class V(val sig: String, val how: Int)
    private val m = LinkedHashMap<String, V>()
    private val no = HashSet<String>()

    /** la firma: [fmt] = «Formato» del pannello, che decide da quale indirizzo si parte; [url] = quell'indirizzo, senza il canale (vale per tutte le
     *  sue versioni). Dell'indirizzo resta solo un numero */
    fun sig(fmt: String, url: String): String = fmt + "|" + url.substringBeforeLast('/').hashCode()

    /** il canale [key] è andato con l'altro formato ([hls]); [home] = quello di partenza è HLS */
    fun learn(key: String, sig: String, hls: Boolean, home: Boolean) {
        if (key.isEmpty()) return
        m.remove(key)
        if (hls != home) put(key, V(sig, if (hls) HLS else TS))
    }
    /** l'altro formato non era andato e quello di partenza poi è partito da solo: qui è lento, e il primo ha di nuovo 10 secondi */
    fun slow(key: String, sig: String) { if (key.isNotEmpty()) { m.remove(key); put(key, V(sig, SLOW)) } }
    /** l'altro formato, messo in fretta, è stato provato e lasciato; del primo ancora non si sa. Un [slow] di prima resta: ne sa di più */
    fun tried(key: String, sig: String) { if (key.isNotEmpty() && !isSlow(key, sig)) { m.remove(key); put(key, V(sig, TRIED)) } }
    private fun put(key: String, v: V) { m[key] = v; while (m.size > MAX) m.remove(m.keys.first()) }
    fun forget(key: String) { m.remove(key) }
    fun clear() { m.clear(); no.clear() }

    /** da quale indirizzo si parte: 0 = il primo, come sempre. [hls] = i formati degli indirizzi del canale, in ordine */
    fun start(key: String, sig: String, hls: List<Boolean>): Int {
        val v = m[key]?.takeIf { it.sig == sig && (it.how == HLS || it.how == TS) } ?: return 0
        return hls.indexOf(v.how == HLS).coerceAtLeast(0)
    }
    fun isSlow(key: String, sig: String): Boolean = m[key]?.let { it.sig == sig && it.how == SLOW } == true
    fun wasTried(key: String, sig: String): Boolean = m[key]?.let { it.sig == sig && it.how == TRIED } == true

    /** su questa linea ([sig]) l'HLS ha risposto «occupato» o «vietato» anche con il TS chiuso: non era il nostro collegamento */
    fun refused(sig: String) { no.add(sig) }
    fun lineNo(sig: String): Boolean = sig in no
    /** l'HLS su questa linea va */
    fun lineOk(sig: String) { no.remove(sig) }
}
