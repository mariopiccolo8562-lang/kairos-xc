package com.kairos.xc

/**
 * 4.1.27 «Immagine ferma» ([Fermo]): l'app è passata da sola all'altro formato (HLS o TS): va bene, o si torna a quello di partenza?
 *  - appena arrivati è una prova ([trial]): finché non mostra niente che si muove si lascia al primo guaio chiaro (ferma, 404, formato rotto,
 *    muta), al secondo errore di collegamento, o se la linea resta occupata;
 *  - se qualcosa ha mostrato, si lascia dopo [BLANK_N] aperture di fila senza immagine, [NET_N] errori di collegamento di fila, oppure
 *    [BAD_N] guai in [WIN_MS] (un HLS che si ferma ogni 90 secondi).
 * Niente avanti e indietro: al formato lasciato si torna solo se aveva mostrato qualcosa e quello di partenza va peggio ([poor]), oppure dopo
 * una pausa che si allunga ([quiet]). Tornati lì, per [HOLD_MS] non lo si lascia più perché dà poca immagine: si è appena visto che
 * l'altro ne dà meno.
 * Un oggetto per schermata, azzerato a ogni canale scelto ([open]). Logica pura, senza Android: il tempo lo dà chi chiama (FermoFmtTest).
 */
class FermoFmt {
    companion object {
        /** meno di così l'apertura non ha mostrato niente che si muove */
        const val SEEN_SEC = 3
        const val BLANK_N = 2
        const val NET_N = 4
        const val TRIAL_NET_N = 2
        const val BAD_N = 3
        const val WIN_MS = 15 * 60_000L
        const val BUSY_N = 3
        /** guai di fila dell'indirizzo di partenza che dicono che lì va peggio; da quanto deve dire «occupato» per contare come un guaio */
        const val HOME_N = 2
        const val HOME_BUSY_MS = 15_000L
        const val HOLD_MS = 90_000L
        /** pausa prima di riprovare un formato lasciato già [n] volte su questo canale scelto: 1, 4, 9, 15 minuti */
        fun quiet(n: Int): Long = minOf(n * n, 15) * 60_000L

        /**
         * Ultimo momento (orologio di elapsedRealtime) in cui l'app ha usato un HLS suo, l'ha chiesto o ha lasciato l'altro formato: il
         * fornitore può contare quel collegamento «in uso» ancora per un po' ([Fermo.SLOT_MS]). Vale per tutta l'app: il canale dopo può
         * essere aperto dall'anteprima o da un'altra schermata
         */
        @Volatile var hlsAt = 0L
    }

    private val bad = ArrayList<Long>()
    private var blank = 0
    private var net = 0
    private var busy = 0
    private var busyAt = 0L
    /** guai di fila dell'indirizzo di partenza: quelli che dicono che lì va peggio, e tutti (anche di rete) */
    private var worse = 0
    private var any = 0
    private var homeBusy = 0
    private var homeBusyAt = 0L
    private var leftAt = 0L
    private var holdUntil = 0L
    /** l'altro formato è in prova: da quando ci si è passati non ha ancora mostrato niente che si muove */
    var trial = false
        private set
    /** quante volte si è lasciato l'altro formato, su questo canale scelto; secondi di immagine della sua ultima apertura */
    var left = 0
        private set
    private var gave = 0

    /** canale scelto dal cliente (o OK premuto): si riparte da capo */
    fun open() { clear(); homeClear(); leftAt = 0L; holdUntil = 0L; trial = false; left = 0; gave = 0 }
    private fun clear() { bad.clear(); blank = 0; net = 0; busy = 0 }
    private fun homeClear() { worse = 0; any = 0; homeBusy = 0 }

    /** si passa adesso all'altro formato */
    fun arrive(now: Long) { clear(); homeClear(); trial = true; if (left > 0) holdUntil = now + HOLD_MS }

    /** l'altro formato si lascia adesso, dopo un'apertura da [sec] secondi di immagine */
    fun leave(now: Long, sec: Int) { clear(); homeClear(); trial = false; left++; leftAt = now; gave = sec }

    /** l'immagine va da [Modo.GOOD_SEC] secondi; [sec] = secondi dati da questa apertura, [away] = con l'altro formato */
    fun good(sec: Int, away: Boolean) { if (away) { trial = false; blank = 0; net = 0; busy = 0 } else if (!poor(sec)) homeClear() }

    /**
     * Guaio con l'altro formato: si lascia? [sec] = secondi di immagine in movimento dati da questa apertura; [busy] = il server dice occupato
     * o vietato, e si aspetta fino a [busyMs]; [passing] = errore di collegamento o del server (5xx), che può passare da solo
     */
    fun fail(now: Long, sec: Int, busy: Boolean, busyMs: Long, passing: Boolean): Boolean {
        if (busy) { if (this.busy++ == 0) busyAt = now; return this.busy >= BUSY_N && now - busyAt >= busyMs }
        this.busy = 0
        if (sec >= SEEN_SEC) {
            trial = false; blank = 0; net = 0
            bad.removeAll { now - it > WIN_MS }; bad.add(now)
            return bad.size >= BAD_N && now >= holdUntil
        }
        if (passing) return ++net >= (if (trial) TRIAL_NET_N else NET_N)
        return trial || ++blank >= BLANK_N
    }

    /** un'apertura dell'indirizzo di partenza con [sec] secondi di immagine è andata peggio del formato lasciato? (niente, o meno di un terzo) */
    private fun poor(sec: Int): Boolean = sec < SEEN_SEC || sec * 3 < gave

    /** guaio con l'indirizzo di partenza (non «occupato»: [homeBusy]). [frozen] = immagine ferma per tutti i suoi secondi: basta una volta */
    fun homeFail(sec: Int, passing: Boolean, frozen: Boolean) {
        if (!poor(sec)) { homeClear(); return }
        any++; homeBusy = 0
        if (!passing || sec >= SEEN_SEC) worse += if (frozen && sec < SEEN_SEC) HOME_N else 1
    }

    /** l'indirizzo di partenza risponde «occupato» o «vietato»: è un guaio suo solo se insiste */
    fun homeBusy(now: Long) {
        if (homeBusy++ == 0) homeBusyAt = now
        if (homeBusy >= BUSY_N && now - homeBusyAt >= HOME_BUSY_MS) { any = HOME_N; worse = HOME_N }
    }
    /** l'indirizzo di partenza dice «occupato» da così tanto che non può più essere un collegamento appena chiuso? Solo da lì quei tentativi
     *  contano per «Canale non disponibile»: con una linea da un collegamento solo il canale di prima può risultare in uso per mezzo minuto */
    fun homeShut(now: Long): Boolean = homeBusy > 0 && now - homeBusyAt >= Fermo.SLOT_MS

    private fun rested(now: Long): Boolean = now - leftAt >= quiet(left)
    /** si può (ri)provare l'altro formato, se il canale non parte? */
    fun backOk(now: Long): Boolean = left == 0 || rested(now)
    /** quello di partenza va peggio del formato lasciato: si torna a quello */
    fun goBack(now: Long): Boolean = left > 0 && ((worse >= HOME_N && gave >= SEEN_SEC) || (any >= HOME_N && rested(now)))
}
