package com.kairos.xc

/**
 * 4.1.27 «Immagine ferma» ([Fermo]): l'app è passata da sola all'altro formato (HLS o TS): va bene, o si torna a quello di partenza?
 *  - appena arrivati è una prova ([trial]): finché non mostra niente che si muove si lascia al primo guaio chiaro (ferma, 404, formato rotto,
 *    muta), al secondo errore di collegamento, o se la linea resta occupata;
 *  - se qualcosa ha mostrato, si lascia dopo [BLANK_N] aperture di fila senza immagine, [NET_N] errori di collegamento di fila, oppure
 *    [BAD_N] guai in [WIN_MS] (un HLS che si ferma ogni 90 secondi);
 *  - se ci si è passati dopo pochi secondi ([early]: quello di partenza non ha avuto i suoi 10 secondi) fra i guai contano anche le fermate
 *    corte, quelle che non fanno riaprire ([spin]): una rotellina di 5-12 secondi ogni tanto, che prima teneva lì per sempre. E quelle più
 *    corte ancora, che passano da sole, se sono tante ([hop]). Lì si guarda anche se parte in tempo: se dopo [UNSURE_MS] non si muove ancora
 *    un appunto si scrive già ([unsure]: non si sa), si toglie se poi si muove ([prompt]) e resta, come «è partito piano», se non si muove ([late]).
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
        /** secondi senza immagine in movimento (rotellina, o immagine ferma) che fanno una fermata, per l'altro formato messo dopo pochi secondi */
        const val SPIN_SEC = 4
        /**
         * Per l'altro formato messo dopo pochi secondi contano anche le fermate più corte, che passano da sole: [HOP_N] in [HOP_WIN_MS] e lo
         * si lascia ([hop]). Conta una fermata che prende [HOP_SEC] controlli di fila, e si guarda una volta al secondo ([watch]): una
         * rotellina da 2 secondi in su li prende sempre; fra 1,1 e 1,9 secondi li prende solo se cade a cavallo di due controlli, e allora
         * conta anche lei; fino a 1 secondo mai. Un'immagine ferma con l'audio che va conta sempre da 2,9 secondi, a volte da 2, mai sotto.
         * (Ritocchi: provato a contare la durata vera, mai sotto i 2 secondi, e tolto. Con il TS fermo davvero era meglio: 255-266 secondi
         * su 300 contro 242-264. Ma dove il TS sarebbe partito da solo un HLS con rotelline da 1,2-1,8 secondi non si lasciava più, a ogni
         * apertura: 255-266 secondi su 300 contro 274-278 la prima volta e 279-294 dopo; la 4.1.24 ne dà 294)
         */
        const val HOP_SEC = 2
        const val HOP_N = 3
        const val HOP_WIN_MS = 60_000L
        /** quanto restava all'indirizzo di partenza prima dei suoi 10 secondi, quando lo si è lasciato dopo [Fermo.FIRST_SEC] */
        val LATE_MS: Long get() = (Modo.FREEZE_SEC - Fermo.FIRST_SEC) * 1000L
        /**
         * Quanto ha l'altro formato, messo dopo pochi secondi, per muoversi prima che si dica «è partito piano» ([late]): i secondi che a quello
         * di partenza restavano, più uno (si guarda una volta al secondo). [startMs] = scorta chiesta prima di partire: con «MirkoTeam Medio»
         * (5 secondi) e «Piano» (8) il lettore aspetta di più prima di mostrare la prima immagine, e quei secondi in più non sono un HLS lento:
         * si aggiungono, come in [Modo.lightMs]. Con la scorta di serie (2,5 secondi, o meno) non cambia niente
         */
        fun lateMs(startMs: Int): Long = LATE_MS + 1_000L + (startMs - 2_500).coerceAtLeast(0)
        /** dopo così tanto dal cambio un HLS svelto si muove già da due secondi; se no non si sa ancora com'è ([unsure]). Con più scorta, di più */
        const val UNSURE_MS = 4_000L
        fun unsureMs(startMs: Int): Long = UNSURE_MS + (startMs - 2_500).coerceAtLeast(0)
        /** che cosa fare dell'appunto dell'altro formato messo dopo pochi secondi ([note]): niente; scriverlo, ma non si sa ancora ([unsure]);
         *  toglierlo; (passo 5) scriverlo perché adesso lo si sa: a [lateMs] dal cambio non si muoveva, e l'appunto resta ([late]) */
        const val KEEP = 0
        const val WRITE = 1
        const val DROP = 2
        const val STAYS = 3
        /** l'altro formato messo dopo pochi secondi va lasciato ([watch])? No; sì, terza fermata lunga ([spin]); sì, troppe fermate corte ([hop]) */
        const val STAY = 0
        const val SPIN = 1
        const val HOP = 2
        /** secondi di immagine in movimento per dire che un'apertura si muove davvero: il primo fotogramma, da solo, ne conta già uno */
        const val MOVE_SEC = 2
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
    /** ci si è passati dopo pochi secondi ([Fermo.FIRST_SEC]): l'indirizzo di partenza non ha avuto i suoi 10 secondi, e non si sa se va peggio.
     *  Vale finché non lo si lascia: se poi si torna qui è perché quello di partenza è andato peggio davvero ([goBack]) */
    var early = false
        private set
    private var at = 0L
    private var lateTold = false
    /** quante volte si è lasciato l'altro formato, su questo canale scelto; secondi di immagine della sua ultima apertura */
    var left = 0
        private set
    private var gave = 0

    /** canale scelto dal cliente (o OK premuto): si riparte da capo */
    fun open() { clear(); homeClear(); earlyClear(); leftAt = 0L; holdUntil = 0L; trial = false; early = false; left = 0; gave = 0 }
    private fun clear() { bad.clear(); blank = 0; net = 0; busy = 0 }
    private fun homeClear() { worse = 0; any = 0; homeBusy = 0 }
    /** tutto quello che riguarda solo l'altro formato messo dopo pochi secondi */
    private fun earlyClear() { lateTold = false; promptTold = false; unsureTold = false; mine = false; hops.clear(); tired = false; still = 0; stillPlay = false; stopSec = 0; stopFrozen = false }

    /** si passa adesso all'altro formato; [early] = dopo pochi secondi, senza aver dato a quello di partenza i suoi 10 */
    fun arrive(now: Long, early: Boolean = false) { clear(); homeClear(); earlyClear(); trial = true; this.early = early; at = now; if (left > 0) holdUntil = now + HOLD_MS }

    /** l'altro formato si lascia adesso, dopo un'apertura da [sec] secondi di immagine */
    fun leave(now: Long, sec: Int) { clear(); homeClear(); earlyClear(); trial = false; early = false; left++; leftAt = now; gave = sec }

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
            return tired || (bad.size >= BAD_N && now >= holdUntil)
        }
        if (passing) return ++net >= (if (trial) TRIAL_NET_N else NET_N)
        return trial || ++blank >= BLANK_N
    }

    /**
     * L'altro formato, messo dopo pochi secondi ([early]), era partito e si è fermato per [SPIN_SEC] secondi (rotellina o immagine ferma): è un
     * guaio che non fa riaprire, perché può ripartire da solo, ma si segna. true = con questo sono [BAD_N] in [WIN_MS]: va peggio di quanto
     * si sa dell'indirizzo di partenza, lo si lascia adesso. Messo dalla scala, dopo i 10 secondi, non vale: lì quello di partenza era fermo
     */
    fun spin(now: Long): Boolean {
        if (!early) return false
        bad.removeAll { now - it > WIN_MS }; bad.add(now)
        return bad.size >= BAD_N
    }

    /**
     * L'altro formato, messo dopo pochi secondi ([early]), era partito, si è fermato per [HOP_SEC] secondi o più e adesso è ripartito da
     * solo. Le fermate più corte di [SPIN_SEC] non fanno una fermata di [spin], ma se sono tante si vede male lo stesso (8 secondi sì e 3
     * di rotellina, di continuo: un quarto della visione persa, a ogni apertura). true = con questa sono [HOP_N] in [HOP_WIN_MS]: lo si
     * lascia adesso, e il guaio che ne segue ([fail]) lo conferma. Una fermata che non passa da sola qui non conta: ci pensano [spin] e
     * le riaperture di sempre
     */
    fun hop(now: Long): Boolean {
        if (!early) return false
        hops.removeAll { now - it > HOP_WIN_MS }; hops.add(now)
        if (hops.size >= HOP_N) tired = true
        return tired
    }
    private val hops = ArrayList<Long>()
    private var tired = false

    /**
     * Una volta al secondo, finché il lettore legge l'altro formato: conta i secondi di fila senza immagine in movimento, quando era già
     * partito, e dice se lo si deve lasciare. [moving] = in questo secondo l'immagine si è mossa; [sec] = secondi di immagine in movimento
     * di questa apertura; [playing] = il lettore va (ferma è l'immagine, non il flusso); [slow] = canale che manda un'immagine ogni tanto
     * (radio con la copertina): non si conta; [off] = il cliente ha già scelto un altro canale: non si segna niente.
     * [SPIN] al secondo [SPIN_SEC] di una fermata, se è la terza ([spin]). [HOP] quando una fermata che ha preso almeno [HOP_SEC] controlli di
     * fila è passata da sola, se è la terza in un minuto ([hop]); «da sola» = l'immagine si muove di nuovo nella stessa apertura (più di [SEEN_SEC] secondi in
     * movimento): dopo una riapertura fatta dall'app il conto dei secondi riparte da zero, e quella fermata non conta. Poi [stopSec] e
     * [stopFrozen] dicono com'era l'ultima fermata. Solo per l'altro formato messo dopo pochi secondi ([early])
     */
    fun watch(now: Long, moving: Boolean, sec: Int, playing: Boolean, slow: Boolean, off: Boolean): Int {
        val stopped = still
        still = if (early && sec >= SEEN_SEC && !moving && !slow) still + 1 else 0
        if (still > 0) stillPlay = playing
        if (off) return STAY
        if (moving && stopped >= HOP_SEC && sec > SEEN_SEC && hop(now)) { stopSec = stopped; stopFrozen = stillPlay; return HOP }
        if (still == SPIN_SEC && spin(now)) { stopSec = still; stopFrozen = playing; return SPIN }
        return STAY
    }
    /** il lettore non sta leggendo l'altro formato, o sta riaprendo: il conto dei secondi fermi riparte */
    fun rest() { still = 0 }
    private var still = 0
    private var stillPlay = false
    /** l'ultima fermata che ha fatto dire [SPIN] o [HOP]: quanti secondi, e se era un'immagine ferma con l'audio (se no una rotellina) */
    var stopSec = 0
        private set
    var stopFrozen = false
        private set

    /**
     * L'altro formato, messo dopo pochi secondi ([early]), non si muove ancora ([sec] = secondi di immagine in movimento di questa apertura) e
     * sono passati i secondi che a quello di partenza restavano ([LATE_MS], più uno: si guarda una volta al secondo): anche se adesso parte, a
     * un canale che sarebbe partito da solo il cambio non ha fatto guadagnare niente. true una volta sola: chi chiama lo scrive, e per un
     * giorno su quel canale quello di partenza ha i suoi 10 secondi. Se era fermo davvero l'appunto si toglie da solo, la volta dopo, quando
     * l'altro formato va. Chiamata a ogni controllo: se si muove in tempo la domanda è chiusa. [startMs] = scorta chiesta prima di partire:
     * chi ne vuole di più ha più tempo ([lateMs])
     */
    fun late(now: Long, sec: Int, startMs: Int = 0): Boolean {
        if (!early || lateTold) return false
        if (sec < MOVE_SEC && now - at < lateMs(startMs)) return false
        lateTold = true; return sec < MOVE_SEC
    }

    /**
     * L'altro formato, messo dopo pochi secondi ([early]), dopo [unsureMs] non si muove ancora ([sec] = secondi di immagine in movimento di
     * questa apertura): un HLS svelto a quest'ora andrebbe già. Non si sa ancora se è lento o se non va, ma chi guarda un canale per 9-11
     * secondi se ne va prima di saperlo, e senza appunto rifaceva lo stesso cambio a ogni apertura. true una volta sola: chi chiama scrive
     * già adesso un appunto («non si sa»), e lo toglie se poi l'HLS si muove in tempo ([prompt]). Non lo si scrive nel momento stesso del
     * cambio: chi passa su un canale con il TS fermo davvero e l'HLS buono, e se ne va prima di vedere l'HLS, la volta dopo avrebbe aspettato
     * i 10 secondi per niente. Va chiamata a ogni controllo, prima di [prompt] e di [late]
     */
    fun unsure(now: Long, sec: Int, startMs: Int = 0): Boolean {
        if (!early || lateTold || promptTold || unsureTold || sec >= MOVE_SEC || now - at < unsureMs(startMs)) return false
        unsureTold = true; return true
    }
    private var unsureTold = false

    /**
     * L'altro formato, messo dopo pochi secondi ([early]), si muove ([sec] almeno [MOVE_SEC]) prima che siano passati i secondi di [late]: il
     * cambio è servito. true una volta sola: chi chiama toglie l'appunto che aveva scritto dopo [unsure]. Va chiamata prima di [late], e
     * chiude anche quella domanda: se poi l'HLS cade e si riapre, i secondi tornano a zero ma non è «partito piano»
     */
    fun prompt(sec: Int): Boolean {
        if (!early || lateTold || promptTold || sec < MOVE_SEC) return false
        promptTold = true; lateTold = true; return true
    }
    private var promptTold = false

    /**
     * Le tre domande qui sopra in una, a ogni controllo, finché il lettore legge l'altro formato: che cosa fare dell'appunto «è partito
     * piano». [noted] = un appunto per questo canale c'è già (per esempio perché la domanda ha fatto chiudere il TS): non lo si riscrive
     * dopo [unsure], e non lo si toglie mai se non lo si è scritto qui. [WRITE] dopo [unsure] (se non c'è già); [STAYS] dopo [late] (resta);
     * [DROP] dopo [prompt], solo se l'appunto l'aveva scritto [unsure]; [KEEP] negli altri casi.
     * (passo 5) [WRITE] e [STAYS] sono due cose diverse: la prima è «non si sa ancora» (chi va via adesso lascia un HLS che può essere
     * buono), la seconda è «oggi qui non ce l'ha fatta» ([Fermo.SLOW]). Prima avevano lo stesso nome, e un HLS buono ma non velocissimo,
     * lasciato dal cliente fra i 4 e i 7 secondi, per un giorno contava come uno che non mostra niente
     */
    fun note(now: Long, sec: Int, startMs: Int, noted: Boolean): Int {
        if (unsure(now, sec, startMs)) { if (noted) return KEEP; mine = true; return WRITE }
        if (prompt(sec)) { val drop = mine; mine = false; return if (drop) DROP else KEEP }
        if (late(now, sec, startMs)) { mine = false; return STAYS }
        return KEEP
    }
    private var mine = false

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

    /** da quando l'indirizzo di partenza dice «occupato» (0 = non lo dice): il conto continua se è per questo che il profilo gira l'indirizzo.
     *  Se no, dove tutti e due i formati dicono di no, i secondi di [homeShut] ricominciavano a ogni giro e la scritta non usciva mai */
    fun busyFrom(): Long = if (homeBusy > 0) homeBusyAt else 0L
    fun busyKeep(from: Long) { if (from > 0L) { homeBusy = 1; homeBusyAt = from } }

    private fun rested(now: Long): Boolean = now - leftAt >= quiet(left)
    /** si può (ri)provare l'altro formato, se il canale non parte? */
    fun backOk(now: Long): Boolean = left == 0 || rested(now)
    /** quello di partenza va peggio del formato lasciato: si torna a quello */
    fun goBack(now: Long): Boolean = left > 0 && ((worse >= HOME_N && gave >= SEEN_SEC) || (any >= HOME_N && rested(now)))
}
