package com.kairos.xc

/**
 * 4.1.27 «Immagine ferma» ([Fermo]): il formato (HLS o TS) a cui l'app è passata da sola va ancora bene, oppure si torna a quello del
 * pannello? Prima un formato ricordato che peggiorava non si lasciava quasi mai: 24 riaperture in dieci minuti, e davanti a un 403 il
 * messaggio «Collegamento rifiutato» senza aver riprovato l'indirizzo di partenza. Ora si conta che cosa ha dato ogni apertura:
 *  - [BLANK_N] aperture di fila senza un'immagine che si muove (ferma ai primi fotogrammi, 404, formato rotto, muta): si lascia;
 *  - [SHORT_N] aperture con meno di [SHORT_SEC] secondi di immagine in [WIN_MS]: si lascia;
 *  - [LONG_N] aperture finite male in [LONG_MS], anche se ognuna era andata per qualche minuto: si lascia (un HLS che si ferma ogni 90 secondi);
 *  - «occupato» o «vietato» (403, 458, 509…) [BUSY_N] volte per almeno [BUSY_MS]: si lascia (appena scelto il canale si aspetta un po' di
 *    più, [BUSY_FRESH_MS]: può essere ancora la linea del canale di prima);
 *  - solo errori di collegamento (internet di casa, server giù): non è colpa del formato, si lascia dopo [NET_N].
 * Niente avanti e indietro: al formato lasciato si torna solo se nell'ultima apertura aveva mostrato davvero qualcosa e quello di partenza
 * va peggio ([poor]) per [ORIG_N] aperture di fila; se non aveva mostrato niente ha un tentativo solo: la prima volta se quello di partenza
 * dà guai chiari (404, formato rotto, muto: non la rete o un 5xx, che passano da soli), poi dopo una pausa che si allunga ([quiet]). E quando ci si torna, per un po' ([hold]) non lo si lascia più perché dà poca immagine (si è appena visto che l'altro
 * ne dà meno); lo si lascia ancora se non ne dà proprio.
 * Un oggetto per schermata, azzerato a ogni canale scelto ([open]). Logica pura, senza Android: il tempo lo dà chi chiama (FermoFmtTest).
 */
class FermoFmt {
    companion object {
        /** meno di così l'apertura non ha mostrato niente che si muove */
        const val SEEN_SEC = 3
        /** così tanta immagine di fila = il formato andava: un guaio solo dopo è un'altra storia */
        const val SHORT_SEC = 60
        const val SHORT_N = 3
        const val WIN_MS = 5 * 60_000L
        /** e però tre guai in un quarto d'ora sono troppi, anche con qualche minuto buono fra l'uno e l'altro */
        const val LONG_N = 3
        const val LONG_MS = 15 * 60_000L
        const val BLANK_N = 2
        const val NET_N = 4
        const val BUSY_N = 3
        const val BUSY_MS = 8_000L
        const val BUSY_FRESH_MS = 14_000L
        const val ORIG_N = 2
        private val QUIET = longArrayOf(60_000L, 60_000L, 5 * 60_000L, 15 * 60_000L)
        private val HOLD = longArrayOf(5 * 60_000L, 15 * 60_000L, 30 * 60_000L)
        private fun nth(a: LongArray, n: Int): Long = a[(n - 1).coerceIn(0, a.size - 1)]
        /** pausa prima di riprovare il formato lasciato già [n] volte su questo canale scelto */
        fun quiet(n: Int): Long = nth(QUIET, n)
        /** tornati al formato lasciato [n] volte: per così tanto poca immagine non basta per lasciarlo di nuovo */
        fun hold(n: Int): Long = nth(HOLD, n)

        /**
         * «Come MirkoTeam» dopo un errore gira da solo l'indirizzo ([Modo.nextIdx]) ed esce così dal formato imparato. Se quello di partenza
         * resta fermo ([sec] secondi di immagine) si torna subito al formato imparato, ma solo se la sua ultima apertura aveva mostrato
         * davvero qualcosa ([baseSec]): un formato morto non si rincorre
         */
        fun home(baseSec: Int, sec: Int): Boolean = baseSec >= SEEN_SEC && sec < SEEN_SEC

        /** risposte di [fail]: si resta; si lascia e si dimentica quando il formato di partenza va; si lascia e si dimentica subito */
        const val STAY = 0
        const val LEAVE = 1
        const val DROP = 2

        /** «Come MirkoTeam» è uscito da solo dal formato ricordato ([out]): non dice niente; è un dubbio; è una prova che non va più */
        const val OUT_NO = 0
        const val OUT_DOUBT = 1
        const val OUT_SURE = 2
        /** che cosa dice l'apertura del formato ricordato da cui si è usciti: [sec] secondi di immagine, [proven] = [Fermo.proven] */
        fun out(sec: Int, proven: Boolean): Int = if (sec >= SHORT_SEC) OUT_NO else if (sec < SEEN_SEC && proven) OUT_SURE else OUT_DOUBT

        /** secondi buoni di fila che servono all'indirizzo di partenza per dire che il formato lasciato lì non serve: se quello dava un po' di
         *  immagine ([gave]) deve durare almeno quanto un'apertura buona, se no bastano i soliti 10 secondi */
        fun need(gave: Int): Int = if (gave >= SEEN_SEC) SHORT_SEC else Modo.GOOD_SEC

        /**
         * Ultimo momento (orologio di elapsedRealtime) in cui un HLS scelto dall'app, non dal pannello, stava ricevendo dati. Un HLS non ha
         * un collegamento da chiudere: il fornitore lo conta «in uso» ancora per un po' ([Fermo.SLOT_MS]). Vale per tutta l'app: il canale dopo
         * può essere aperto dall'anteprima o da un'altra schermata. [hlsId] = il canale. Si segna anche quando l'altro formato, provato
         * dopo 4 secondi, trova la linea occupata: l'ha occupata l'apertura appena chiusa
         */
        @Volatile var hlsAt = 0L
        @Volatile var hlsId = 0L
    }

    private val short = ArrayList<Long>()
    private val long = ArrayList<Long>()
    private var blank = 0
    private var sure = 0
    private var net = 0
    private var busy = 0
    private var busyAt = 0L
    /** guai di fila dell'indirizzo di partenza che dicono che lì va peggio, e guai di fila qualunque (anche di rete) con poca o nessuna immagine */
    private var orig = 0
    private var any = 0
    private var origBusy = 0
    private var origBusyAt = 0L
    private var leftAt = 0L
    private var holdUntil = 0L
    /** tornati a un formato che l'ultima volta non aveva mostrato niente: ha un tentativo solo */
    private var probe = false
    /** quante volte si è lasciato il formato scelto dall'app, su questo canale scelto; secondi di immagine della sua ultima apertura */
    var left = 0
        private set
    var gave = 0
        private set

    /** canale scelto dal cliente (o OK premuto): si riparte da capo */
    fun open() { short.clear(); long.clear(); clear(); origClear(); leftAt = 0L; holdUntil = 0L; left = 0; gave = 0; probe = false }
    private fun clear() { blank = 0; sure = 0; net = 0; busy = 0; busyAt = 0L }
    private fun origClear() { orig = 0; any = 0; origBusy = 0; origBusyAt = 0L }
    /** un'apertura dell'indirizzo di partenza con [sec] secondi di immagine è andata peggio del formato lasciato? (niente, o meno di un terzo) */
    private fun poor(sec: Int): Boolean = sec < SEEN_SEC || sec * 3 < gave

    /** l'immagine va da [sec] secondi di fila (almeno [Modo.GOOD_SEC]); [moved] = con il formato scelto dall'app */
    fun good(sec: Int, moved: Boolean) {
        if (!moved) { if (!poor(sec)) origClear(); return }
        clear(); probe = false
        if (sec >= SHORT_SEC) short.clear() // non [long]: quelli contano proprio i guai dopo un'apertura buona
    }

    /**
     * Guaio con il formato scelto dall'app. [sec] = secondi di immagine in movimento dati da questa apertura; [busy] = il server dice
     * occupato o vietato; [sure] = prova chiara contro il formato (immagine ferma, 404, formato rotto); [netOnly] = solo un errore di
     * collegamento, senza una risposta del server; [fresh] = da quando il cliente ha scelto il canale non è ancora mai andato bene.
     */
    fun fail(now: Long, sec: Int, busy: Boolean, sure: Boolean, netOnly: Boolean, fresh: Boolean): Int {
        if (busy) {
            if (this.busy++ == 0) busyAt = now
            return if (this.busy >= BUSY_N && now - busyAt >= (if (fresh) BUSY_FRESH_MS else BUSY_MS)) LEAVE else STAY
        }
        this.busy = 0
        if (sec < SEEN_SEC) {
            if (probe) return LEAVE
            if (netOnly) return if (++net >= NET_N) LEAVE else STAY
            blank++; if (sure) this.sure++
        } else { blank = 0; this.sure = 0; net = 0; long.removeAll { now - it > LONG_MS }; long.add(now) }
        if (sec >= SHORT_SEC) short.clear() else { short.removeAll { now - it > WIN_MS }; short.add(now) }
        if (blank >= BLANK_N) return if (this.sure >= BLANK_N) DROP else LEAVE
        return if ((short.size >= SHORT_N || long.size >= LONG_N) && now >= holdUntil) LEAVE else STAY
    }

    /**
     * Guaio con il formato di partenza (non «occupato»: [origBusy]): [sec] secondi di immagine in questa apertura. [clear] = no per un errore di collegamento o del server (5xx): passa da solo, e dice poco del formato; [frozen] = immagine
     * ferma per tutti i suoi secondi: basta una volta
     */
    fun origFail(sec: Int, clear: Boolean = true, frozen: Boolean = false) {
        if (!poor(sec)) { origClear(); return }
        any++; origBusy = 0
        if (clear || sec >= SEEN_SEC) orig += if (frozen && sec < SEEN_SEC) ORIG_N else 1
    }

    /**
     * L'indirizzo di partenza risponde «occupato» o «vietato». Può essere l'HLS di prima (finché è così chi chiama aspetta: [Fermo.slotHold]) o la
     * sua stessa apertura appena caduta: vale come un formato che non va solo se lo dice [BUSY_N] volte di fila per almeno [BUSY_FRESH_MS],
     * o per [Fermo.SLOT_MS] se il formato lasciato non mostrava niente (riaprirlo occuperebbe la linea un'altra volta per niente)
     */
    fun origBusy(now: Long) {
        if (origBusy++ == 0) origBusyAt = now
        if (origBusy >= BUSY_N && now - origBusyAt >= (if (gave >= SEEN_SEC) BUSY_FRESH_MS else Fermo.SLOT_MS)) { any = ORIG_N; orig = ORIG_N }
    }

    /** il formato scelto dall'app si lascia adesso, dopo un'apertura da [sec] secondi di immagine */
    fun leave(now: Long, sec: Int = 0) { left++; leftAt = now; gave = sec; origClear(); probe = false; short.clear(); long.clear(); clear() }

    private fun rested(now: Long): Boolean = now - leftAt >= quiet(left)

    /** si può (ri)provare l'altro formato? Sempre, se non è mai stato lasciato */
    fun backOk(now: Long): Boolean = left == 0 || goBack(now) || rested(now)

    /** lo stesso, ma da ultimo gradino della scala: gli altri rimedi sono finiti e quello di partenza è sempre fermo */
    fun lastOk(now: Long): Boolean = backOk(now) || orig >= ORIG_N

    /** quello di partenza va peggio del formato lasciato: si torna indietro. Se il formato lasciato non mostrava niente vale una volta sola, poi
     *  si aspetta la pausa */
    fun goBack(now: Long): Boolean = left > 0 && ((orig >= ORIG_N && (gave >= SEEN_SEC || left == 1)) || (any >= ORIG_N && rested(now)))

    /** ci si è tornati */
    fun back(now: Long) {
        if (left > 0) { holdUntil = now + hold(left); probe = gave < SEEN_SEC }
        origClear(); short.clear(); long.clear(); clear()
    }

    /** si torna al formato imparato perché di là è fermo ([home]): anche se dà poca immagine, per un po' non lo si lascia per questo */
    fun homeBack(now: Long) { back(now); holdUntil = now + hold(left); probe = false }
}
