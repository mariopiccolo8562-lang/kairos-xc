package com.kairos.xc

/**
 * 4.1.27 «Immagine ferma» ([Fermo]): il formato (HLS o TS) a cui l'app è passata da sola va ancora bene, oppure si torna a quello del
 * pannello? Prima un formato ricordato che peggiorava non si lasciava quasi mai: 24 riaperture in dieci minuti, e davanti a un 403 il
 * messaggio «Collegamento rifiutato» senza aver riprovato l'indirizzo di partenza. Ora si conta che cosa ha dato ogni apertura:
 *  - [BLANK_N] aperture di fila senza un'immagine che si muove (ferma ai primi fotogrammi, 404, formato rotto, muta): si lascia;
 *  - [SHORT_N] aperture con meno di [SHORT_SEC] secondi di immagine in [WIN_MS]: si lascia;
 *  - «occupato» o «vietato» (403, 458, 509…) [BUSY_N] volte per almeno [BUSY_MS]: si lascia (appena scelto il canale si aspetta un po' di
 *    più, [BUSY_FRESH_MS]: può essere ancora la linea del canale di prima);
 *  - solo errori di collegamento (internet di casa, server giù): non è colpa del formato, si lascia dopo [NET_N].
 * Niente avanti e indietro: al formato lasciato si torna solo se anche quello di partenza non mostra niente per [ORIG_N] aperture di fila,
 * oppure dopo una pausa che si allunga ogni volta ([quiet]). E quando ci si torna, per [HOLD_MS] non lo si lascia più perché dà poca
 * immagine (si è appena visto che l'altro ne dà meno); lo si lascia ancora se non ne dà proprio.
 * Un oggetto per schermata, azzerato a ogni canale scelto ([open]). Logica pura, senza Android: il tempo lo dà chi chiama (FermoFmtTest).
 */
class FermoFmt {
    companion object {
        /** meno di così l'apertura non ha mostrato niente che si muove */
        const val SEEN_SEC = 3
        /** così tanta immagine di fila = il formato andava: il guaio dopo è un'altra storia */
        const val SHORT_SEC = 60
        const val SHORT_N = 3
        const val WIN_MS = 5 * 60_000L
        const val BLANK_N = 2
        const val NET_N = 4
        const val BUSY_N = 3
        const val BUSY_MS = 8_000L
        const val BUSY_FRESH_MS = 14_000L
        const val ORIG_N = 2
        const val HOLD_MS = 5 * 60_000L
        private val QUIET = longArrayOf(60_000L, 5 * 60_000L, 15 * 60_000L)
        /** pausa prima di riprovare il formato lasciato già [n] volte su questo canale scelto */
        fun quiet(n: Int): Long = QUIET[(n - 1).coerceIn(0, QUIET.size - 1)]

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
    private var blank = 0
    private var sure = 0
    private var net = 0
    private var busy = 0
    private var busyAt = 0L
    private var orig = 0
    private var leftAt = 0L
    private var holdUntil = 0L
    /** quante volte si è lasciato il formato scelto dall'app, su questo canale scelto */
    var left = 0
        private set

    /** canale scelto dal cliente (o OK premuto): si riparte da capo */
    fun open() { short.clear(); clear(); orig = 0; leftAt = 0L; holdUntil = 0L; left = 0 }
    private fun clear() { blank = 0; sure = 0; net = 0; busy = 0; busyAt = 0L }

    /** l'immagine va da [sec] secondi di fila (almeno [Modo.GOOD_SEC]); [moved] = con il formato scelto dall'app */
    fun good(sec: Int, moved: Boolean) {
        if (!moved) { orig = 0; return }
        clear()
        if (sec >= SHORT_SEC) short.clear()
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
        if (sec >= SHORT_SEC) { short.clear(); clear(); return STAY }
        val none = sec < SEEN_SEC
        if (none && netOnly) return if (++net >= NET_N) LEAVE else STAY
        if (none) { blank++; if (sure) this.sure++ } else { blank = 0; this.sure = 0; net = 0 }
        short.removeAll { now - it > WIN_MS }
        short.add(now)
        if (blank >= BLANK_N) return if (this.sure >= BLANK_N) DROP else LEAVE
        return if (short.size >= SHORT_N && now >= holdUntil) LEAVE else STAY
    }

    /** guaio con il formato di partenza (non «occupato»): [sec] secondi di immagine in questa apertura */
    fun origFail(sec: Int) { orig = if (sec < SEEN_SEC) orig + 1 else 0 }

    /** il formato scelto dall'app si lascia adesso */
    fun leave(now: Long) { left++; leftAt = now; orig = 0; short.clear(); clear() }

    /** si può (ri)provare l'altro formato? Sempre, se non è mai stato lasciato */
    fun backOk(now: Long): Boolean = left == 0 || goBack() || now - leftAt >= quiet(left)

    /** il formato lasciato dava poco, quello di partenza non dà niente: si torna indietro */
    fun goBack(): Boolean = left > 0 && orig >= ORIG_N

    /** ci si è tornati */
    fun back(now: Long) { if (left > 0) holdUntil = now + HOLD_MS; orig = 0; short.clear(); clear() }

    /** si torna al formato imparato perché di là è fermo ([home]): anche se dà poca immagine, per [HOLD_MS] non lo si lascia per questo */
    fun homeBack(now: Long) { back(now); holdUntil = now + HOLD_MS }
}
