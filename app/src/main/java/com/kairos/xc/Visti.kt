package com.kairos.xc

/**
 * 4.1.27 «L'app lo dice»: i blocchi visti dal cliente, contati per quello che sono.
 *
 * Prima ogni blocco visto ([Diario.justSeen], 3 secondi senza video) finiva subito in «stallsVis», anche quello che l'app stava già
 * curando da sola passando all'HLS ([Fermo]): il pannello doveva indovinare, mettendo insieme battiti e righe, quali blocchi erano già
 * risolti. Adesso lo dice l'app, nello stesso battito:
 *  - mentre il suo passaggio all'HLS è il primo rimedio in gioco (è partito, o è la prossima cosa che farà) il blocco si TIENE da parte;
 *  - quando si sa com'è finita va in una delle tre liste: VERO («stallsVis»: l'app non l'ha curato), CURATO dall'HLS dell'app
 *    («stallsOwn»), LASCIATO a metà dal cliente («stallsLeft»: non si sa se l'HLS bastava, non è né un guaio né una cura);
 *  - le attese contate intanto («stallsH») si tengono da parte anche loro: contano solo se il blocco risulta vero.
 * Un blocco che il cliente ha visto davvero non si nasconde mai: nel dubbio è vero, e al massimo dopo [HOLD_MAX_MS] lo diventa da solo.
 * La riga del diario di un blocco curato o lasciato lo dice in coda al motivo ([TAIL_OK], [TAIL_GONE]): il pannello legge quella.
 *
 * (passo 4) Tre regole in più, sempre dalla stessa parte: un blocco visto non si nasconde, uno curato non si conta visto.
 *  - Dove il server ha detto un «no» sicuro all'HLS ([Fermo.sure], [FermoMemo.denied]) i blocchi si contano subito per tutto il giorno,
 *    anche se intanto l'HLS provato dall'app non è partito senza una prova ([Fermo.keep]); dopo un «no» che può passare da solo si
 *    tengono, e se l'HLS cura sono curati.
 *  - Dove oggi l'HLS dell'app non ce l'ha già fatta ([Fermo.SLOW]) chi va via mentre la scala lo riprova lascia un blocco vero ([known]).
 *  - La pausa del cliente non chiude il tentativo dell'app ([ended]): il blocco visto dopo la pausa si tiene finché l'HLS è in gioco.
 * Con «x.fermo» spenta, o senza profilo, non si tiene mai niente: tutto come nella 4.1.24, e i due numeri nuovi nel battito non ci sono ([wire]).
 * Un oggetto per schermata (una schermata nuova riparte da zero, come sempre); la «terza volta di fila» ([Fila]) vale per tutta l'app.
 * Logica pura, senza Android: il tempo lo dà chi chiama, sempre l'orologio che non torna indietro (VistiTest, dai vettori del protocollo).
 */
class Visti(private val hour: MutableList<Long>, private val fila: Fila = Fila.app) {
    companion object {
        /** un blocco non si tiene da parte più di così: poi è vero, comunque vada dopo */
        const val HOLD_MAX_MS = 30_000L
        /** i tre numeri dei battiti contano l'ultima ora, dal momento in cui il blocco è stato visto */
        const val WINDOW_MS = 3_600_000L
        /** code del motivo nella riga del blocco: il pannello le riconosce da qui, non si cambia una lettera */
        const val TAIL_OK = "HLS dell'app: ripartita"
        const val TAIL_GONE = "HLS dell'app: cliente andato via"
        /** l'app lascia l'HLS che aveva messo lei: l'unico «no» che dice sul suo HLS ([leftRow]) */
        const val LEFT = " · poi: HLS dell'app lasciato: "
        private val HEAD = Regex("^(immagine ferma|video nero) da \\d{1,2} s$")

        /**
         * Il primo rimedio che l'app farebbe adesso è il suo passaggio all'HLS? [home] = il lettore è sull'indirizzo di partenza, che è un TS
         * ([ts]) e ha anche l'HLS ([otherHls]); su questo canale scelto non si è ancora provato niente ([hits], [restUntil], [left] a zero) e
         * l'immagine non è mai andata bene per 10 secondi ([played]); l'apertura è ai primi fotogrammi ([frames], contati come [Fermo.first]:
         * anche quelli dell'anteprima); il server non ha detto che l'HLS non c'è, né adesso ([answer]) né a un'apertura di prima (passo 3:
         * [FermoMemo.denied]), e l'appunto non dice che lì non serve ([note])
         */
        fun state(home: Boolean, ts: Boolean, otherHls: Boolean, hits: Int, restUntil: Long, left: Int, played: Boolean, frames: Int, answer: Int, note: String): Boolean =
            home && ts && otherHls && hits == 0 && restUntil == 0L && left == 0 && !played && Fermo.atStart(frames) && answer != Fermo.NO &&
                !FermoMemo.useless(note, true) && !FermoMemo.denied(note, true)

        /**
         * (passo 3) I due numeri nuovi vanno nel battito? Solo dove queste regole sono accese per il canale scelto ([on]: «x.fermo» con un
         * profilo, in diretta), o finché non sono a zero. Con «x.fermo» spenta, senza profilo e nei film restano fuori: lì il battito è
         * quello della 4.1.24, campo per campo
         */
        fun wire(on: Boolean, own: Int, left: Int): Boolean = on || own > 0 || left > 0

        /**
         * Il passaggio all'altro formato che si sta per fare è «il tentativo dell'app»? Sì se è il PRIMO rimedio del canale scelto: dopo pochi
         * secondi ([early]), oppure come primo gradino della scala ([hits] e [done] a 1); da un TS ([fromTs]) a un HLS ([toHls]), senza averlo
         * già lasciato ([left]), senza riposi ([restUntil]) e su un canale che non è mai andato bene per 10 secondi ([played]). [on] = «x.fermo»
         * accesa con un profilo. Un HLS messo più avanti nella scala, o perché il canale non partiva, non lo è: lì i blocchi si contano come sempre
         */
        fun own(on: Boolean, early: Boolean, hits: Int, done: Int, fromTs: Boolean, toHls: Boolean, left: Int, restUntil: Long, played: Boolean): Boolean =
            on && fromTs && toHls && left == 0 && restUntil == 0L && !played && (early || (hits == 1 && done == 1))

        /**
         * (passo 4) Il tentativo che parte adesso è su un canale dove l'app sa già che oggi il suo HLS non ce l'ha fatta? Sì se lo mette la
         * scala (non [early]: dopo pochi secondi si cambia solo dove non c'è nessun appunto) e l'appunto del canale ([note]) è
         * [Fermo.SLOW]. Lì chi va via mentre il tentativo è in corso lascia un blocco VERO, anche subito dopo il cambio: l'app non lo stava
         * curando, e lo sapeva. Se invece questa volta l'HLS cura, il blocco è curato come sempre
         */
        fun known(early: Boolean, note: String): Boolean = !early && FermoMemo.slow(note, true)

        /**
         * (passo 4) Questo controllo è un «secondo fermo»? Sì se il lettore lo ha contato ([counted] = secondi fermi di fila). E in un caso
         * che il suo conto salta: finiti i rimedi il canale è rimasto com'era, senza riaprirlo ([Fermo.restAsIs]), e il conto è ripartito da
         * capo. Se al controllo dopo il lettore va ([playing]), il tempo avanza ([advanced]) e i fotogrammi a video sono ancora quelli di
         * allora ([frames] uguale a [held]; [held] -1 = non è quel caso) l'immagine è ancora ferma. [plain] = radio o immagini fisse: lì un
         * secondo fermo non c'è mai. In quel controllo il canale sta riposando e [state] è falso: nessun conto cambia, ma il fatto è detto giusto
         */
        fun frozen(counted: Int, held: Int, playing: Boolean, advanced: Boolean, frames: Int, plain: Boolean): Boolean =
            counted > 0 || (held >= 0 && playing && advanced && frames == held && !plain)

        /** il cliente è andato via ([end] del diario): cambio canale, uscita, pausa (o schermata fermata dal pannello) */
        fun away(end: String): Boolean = end == "cambiato canale" || end == "uscito" || end == "fermato dal cliente"

        /**
         * La riga «HLS dell'app lasciato»: [why] = il motivo dell'immagine ferma che aveva fatto passare all'HLS, [reason] = il guaio che lo fa
         * lasciare. In testa resta «immagine ferma da N s» (o «video nero…»), come nelle righe dei gradini; al massimo [Fermo.WHY_MAX] caratteri
         */
        fun leftRow(why: String, reason: String): String = (why.substringBefore(" · ") + LEFT + reason).take(Fermo.WHY_MAX)

        /** la riga va scritta? Solo lasciando un HLS ([hls]) messo per un'immagine ferma o nera ([why] non vuoto), e una volta sola finché il
         *  verdetto non cambia ([told]: si azzera a ogni canale scelto e quando l'HLS risulta «risolto») */
        fun leftDue(hls: Boolean, why: String, told: Boolean): Boolean = hls && why.isNotEmpty() && !told
    }

    /** che cosa scrivere nella riga del blocco al posto di «com'era» e del motivo di sempre */
    class Row(val action: String, val err: String)
    /** un controllo, o un'uscita: il blocco che il diario ha chiuso ([ep], null = nessuno), la sua riga se va scritta con la coda ([row], null =
     *  la riga di sempre), e se in questo controllo il blocco in corso è stato visto ([seen]) */
    class Step(val ep: Diario.Ep?, val row: Row?, val seen: Boolean)

    private val real = ArrayList<Long>()
    private val cured = ArrayList<Long>()
    private val gone = ArrayList<Long>()
    /** blocco tenuto da parte: quando è stato visto (0 = nessuno). Non è in nessuna lista e non va nei battiti */
    private var heldAt = 0L
    val held: Boolean get() = heldAt != 0L
    /** attese tenute da parte mentre il tentativo dell'app è in corso */
    private val aside = ArrayList<Long>()
    /** tentativo dell'app in corso: da quando (0 = no); testa del motivo e fotogrammi per la riga; secondi di fila in movimento */
    private var ownAt = 0L
    val trying: Boolean get() = ownAt != 0L
    /** (passo 4) il tentativo in corso è su un canale dove oggi l'HLS dell'app non ce l'ha già fatta ([known]) */
    private var ownKnown = false
    private var ownHead = ""
    private var ownF = 0
    private var good = 0
    /** com'era l'ultimo controllo: secondo fermo con lo stato giusto, secondi fermi, prima immagine vista, fotogrammi dell'apertura */
    private var lastFrozen = false
    private var lastSec = 0
    private var lastShown = false
    private var lastFrames = 0
    /** attesa appena contata dal guaio in corso (0 = nessuna): se da quel guaio parte il tentativo dell'app, si mette da parte anche lei */
    private var lastWait = 0L
    /** canale scelto, per la «terza volta di fila» ([Fila]) */
    private var key = ""

    /** il cliente ha scelto un canale a schermo intero, e adesso si sa qual è. Va chiamata dopo aver giudicato quello che lascia ([leave]) */
    fun chosen(k: String) { key = k; fila.chosen(k) }

    /** l'immagine del canale scelto è andata bene per 10 secondi: la fila dei tentativi lasciati a metà è finita */
    fun played() { fila.clear(key) }

    /** un guaio del lettore ([PlayerActivity.modeFail]); [counts] = è di quelli che fanno un'attesa in «stallsH» (tutti, tranne gli errori) */
    fun trouble(now: Long, counts: Boolean) {
        lastWait = 0L
        if (!counts) return
        if (ownAt != 0L) aside.add(now) else { hour.add(now); lastWait = now }
    }
    /** un'altra attesa da contare (un caricamento a metà visione) */
    fun waited(now: Long) { if (ownAt != 0L) aside.add(now) else hour.add(now) }

    /** parte il tentativo dell'app ([own]): l'attesa del guaio che lo ha fatto partire era già stata contata, e passa da parte.
     *  [known] = su questo canale oggi il suo HLS non ce l'ha già fatta ([Visti.known]) */
    fun ownStart(now: Long, why: String, known: Boolean = false) {
        ownAt = now; good = 0; ownHead = why.substringBefore(" · "); ownF = lastFrames; ownKnown = known
        if (lastWait != 0L && hour.isNotEmpty() && hour[hour.size - 1] == lastWait) { hour.removeAt(hour.size - 1); aside.add(lastWait) }
        lastWait = 0L
    }
    /** il motivo dell'immagine ferma, quando lo si sa dopo ([PlayerActivity.fermoApply]) */
    fun ownWhy(why: String) { if (ownAt != 0L && ownHead.isEmpty()) ownHead = why.substringBefore(" · ") }

    /** l'app lascia il suo HLS: non ha curato niente. Il blocco tenuto è vero, e le attese contano */
    fun ownLeft() {
        if (ownAt == 0L) return
        if (heldAt != 0L) release() else flush()
        ownAt = 0L
    }

    /** un'altra versione dello stesso canale mentre un blocco è tenuto: non è più il passaggio all'HLS a curarlo */
    fun variant() { if (heldAt != 0L) release() }

    /** il canale si apre da capo (canale scelto, OK dopo «non risponde», altra versione): quello che è ancora in sospeso si conta come sempre */
    fun opened() {
        if (heldAt != 0L) release() else flush()
        ownAt = 0L; good = 0; lastFrozen = false; lastSec = 0; lastShown = false; lastFrames = 0; lastWait = 0L
    }

    /**
     * Una volta al secondo, dopo i controlli del lettore: fa andare avanti il diario [d] ([on], [moving], [how] come per [Diario.tick]) e
     * decide del blocco. [hold] = «x.fermo» accesa con un profilo; [frozen] = in questo controllo il lettore ha contato un secondo di
     * immagine ferma o nera con il lettore che va; [state] = [Visti.state] adesso; [sec], [shown], [frames] = secondi fermi contati, prima
     * immagine vista e fotogrammi dell'apertura (servono alla riga di chi va via prima del cambio); [panel] = schermata fermata dal
     * pannello; [lateMs] = dopo quanto dal cambio l'HLS dell'app «è partito piano» ([FermoFmt.lateMs]).
     * Nell'ordine: il blocco che il diario chiude; il blocco appena visto (tenuto o vero); poi il blocco tenuto diventa vero se il diario
     * l'ha perso (la TV dormiva), se il passaggio all'HLS non è più la prossima cosa, o se sono passati [HOLD_MAX_MS]
     */
    fun tick(d: Diario, now: Long, on: Boolean, moving: Boolean, how: String, hold: Boolean, frozen: Boolean, state: Boolean, sec: Int, shown: Boolean, frames: Int, panel: Boolean, lateMs: Long): Step {
        // (passo 3) «il blocco in corso era già stato visto?» lo sa il diario ([Diario.seen]), e si chiede prima che lo chiuda
        val was = d.seen
        val ep = d.tick(now, on, moving, how)
        val row = if (ep != null) ended(now, ep.kind, ep.end, state, panel, lateMs, was) else null
        val seen = d.justSeen(now)
        if (seen) { if (hold && (ownAt != 0L || (frozen && state))) heldAt = now else real.add(now) }
        if (heldAt != 0L && (!d.open || (ownAt == 0L && !(frozen && state)) || now - heldAt >= HOLD_MAX_MS)) release()
        // il tentativo dell'app ha rimesso in moto l'immagine senza che ci fosse un blocco: finisce qui, e le sue attese non contano
        if (ownAt != 0L) { good = if (moving) good + 1 else 0; if (good >= Diario.BACK && heldAt == 0L) { aside.clear(); ownAt = 0L } }
        lastFrozen = hold && frozen; lastSec = sec; lastShown = shown; lastFrames = frames
        return Step(ep, row, seen)
    }

    /** il cliente va via ([how]: «cambiato canale», «uscito»), l'app si arrende («non disponibile») o passa a VLC: come [Diario.leave] */
    fun leave(d: Diario, now: Long, how: String, state: Boolean, panel: Boolean, lateMs: Long): Step {
        val was = d.seen
        val ep = d.leave(now, how)
        if (ep != null) return Step(ep, ended(now, ep.kind, ep.end, state, panel, lateMs, was), false)
        // nessun blocco dal diario: se ne teneva uno l'ha perso, ed è vero. Senza blocco le attese da parte non contano se è il cliente che va via
        if (heldAt != 0L) release() else if (away(how)) aside.clear() else flush()
        ownAt = 0L
        return Step(null, null, false)
    }

    /** il diario ha chiuso un blocco: com'è finito per i conti, e la riga con la coda se serve. [was] = quel blocco era già stato visto (tenuto
     *  o contato): un blocco già contato fra i veri non prende mai la coda, e le attese messe da parte dopo contano, anche se nel frattempo
     *  l'app ha cambiato versione del canale */
    private fun ended(now: Long, kind: String, end: String, state: Boolean, panel: Boolean, lateMs: Long, was: Boolean): Row? {
        val running = ownAt != 0L
        // (passo 4) la pausa del cliente (non la schermata fermata dal pannello) con il tentativo dell'app in corso: il blocco si giudica
        // come per chi va via, ma il tentativo va avanti. Tolta la pausa, se l'immagine è ancora ferma è un blocco nuovo, tenuto da parte
        // perché l'HLS dell'app è ancora in gioco: curato se l'HLS lo cura, vero se l'app lo lascia, se passano [HOLD_MAX_MS] da quando è
        // stato visto, o se il cliente va via dopo che l'HLS ha avuto il suo tempo ([lateMs] si conta sempre dal cambio, pausa compresa).
        // Prima la pausa chiudeva il tentativo, e quel blocco era vero subito anche quando poi l'HLS dell'app lo curava
        val stay = running && end == "fermato dal cliente" && !panel
        // un canale che non era ancora partito non è un blocco: la riga è quella di sempre
        if (kind == Diario.START) { if (running) { if (end == "ripartito" || away(end)) aside.clear() else flush(); ownAt = 0L }; return null }
        if (heldAt == 0L) {
            // lasciato dal cliente prima dei 3 secondi che lo fanno contare, mentre l'app stava passando (o stava per passare) all'HLS: nessun
            // numero si muove, ma la riga dice che cos'era
            // (passo 4) non su un canale dove l'app sapeva già che oggi il suo HLS non ce l'ha fatta ([ownKnown]): lì la riga è quella di sempre
            val row = if (!was && away(end) && (if (running) !ownKnown else (lastFrozen && state))) tail(running, TAIL_GONE) else null
            // con un blocco già contato fra i veri la pausa chiude il tentativo, come prima: lì le attese contano
            if (running && !(stay && !was)) { if (end == "ripartito" || (away(end) && !was)) aside.clear() else flush(); ownAt = 0L }
            return row
        }
        if (end == "ripartito") {
            if (!running) { release(); return null }
            val row = tail(true, TAIL_OK)
            cured.add(heldAt); heldAt = 0L; aside.clear(); ownAt = 0L; fila.clear(key)
            return row
        }
        if (!away(end)) { release(); return null } // «non disponibile», «passato a VLC»
        // il cliente va via con l'immagine non ancora tornata
        if (!running && !state) { release(); return null }
        // l'HLS dell'app ha avuto il suo tempo e non ha mostrato niente; oppure (passo 4) l'app sapeva già che oggi su questo canale il suo
        // HLS non ce l'ha fatta ([ownKnown]): chi va via mentre lo riprova non lascia «a metà», lascia un blocco che l'app non stava curando
        if (running && (ownKnown || now - ownAt >= lateMs)) { release(); return null }
        if (!panel && fila.leave(key, now)) { release(third = true); return null } // la terza volta di fila sullo stesso canale
        val row = tail(running, TAIL_GONE)
        gone.add(heldAt); heldAt = 0L
        // (passo 4) in pausa il tentativo resta in corso, con le sue attese da parte: si decideranno quando finisce
        if (!stay) { aside.clear(); ownAt = 0L }
        return row
    }

    /** il blocco tenuto è vero: entra nella lista con il momento in cui è stato visto, e le attese da parte contano. Da qui è un blocco come
     *  tutti gli altri: quello che succede dopo non lo sposta più */
    private fun release(third: Boolean = false) {
        real.add(heldAt); heldAt = 0L
        flush(); ownAt = 0L
        if (!third) fila.clear(key)
    }
    private fun flush() { hour.addAll(aside); aside.clear() }

    /** la riga con la coda: testa «immagine ferma da N s» (quella del cambio, o i secondi fermi contati se il cliente è andato via prima),
     *  fotogrammi dell'apertura di partenza, e com'è finita */
    private fun tail(running: Boolean, t: String): Row {
        val h = (if (running) ownHead else "").takeIf { HEAD.matches(it) }
            ?: ((if (lastShown) "immagine ferma da " else "video nero da ") + lastSec.coerceIn(1, 99) + " s")
        val f = (if (running) ownF else lastFrames).coerceIn(0, 999)
        return Row(if (h.startsWith("video nero")) Diario.BLACK else Diario.STILL, "$h · fotogrammi $f · $t")
    }

    /** i tre numeri per il battito: veri, curati dall'HLS dell'app, lasciati a metà. Escono dal conto dopo [WINDOW_MS] da quando sono stati visti */
    fun counts(now: Long): IntArray {
        real.removeAll { now - it > WINDOW_MS }; cured.removeAll { now - it > WINDOW_MS }; gone.removeAll { now - it > WINDOW_MS }
        return intArrayOf(real.size, cured.size, gone.size)
    }
}

/**
 * La terza volta di fila sullo stesso canale. Chi passa su un canale fermo e cambia subito sta girando i canali, e il suo blocco lasciato a
 * metà non è un guaio. Chi prova tre volte di fila lo STESSO canale e ogni volta se ne va prima che l'HLS dell'app mostri qualcosa quel
 * canale lo voleva vedere: la terza volta (e le successive) il blocco è vero. Vale per tutta l'app, non per una schermata: tra un tentativo
 * e l'altro il cliente può tornare all'elenco. La chiave è la «famiglia» del canale (FHD, HD e SD sono lo stesso canale); "" = non si conta.
 */
class Fila {
    companion object {
        const val N = 3
        const val GAP_MS = 600_000L
        /** quella dell'app */
        val app = Fila()
        /** la chiave: lista e canale senza la qualità ([qkey]); se manca, la chiave del canale ([k]) */
        fun key(pl: String, qkey: String, k: String): String = if (qkey.isNotEmpty()) "$pl|$qkey" else k
    }
    var key = ""
        private set
    var n = 0
        private set
    private var at = 0L

    /** il cliente ha lasciato a metà un blocco su [k]: true = è la terza volta di fila (o più) entro [GAP_MS] dall'ultima */
    @Synchronized fun leave(k: String, now: Long): Boolean {
        if (k.isEmpty()) return false
        n = if (key == k && now - at <= GAP_MS) n + 1 else 1
        key = k; at = now
        return n >= N
    }
    /** su [k] il blocco è stato curato, o è risultato vero per un'altra strada, o l'immagine è andata bene per 10 secondi: si riparte da zero */
    @Synchronized fun clear(k: String) { if (k.isNotEmpty() && key == k) n = 0 }
    /** il cliente ha scelto a schermo intero un canale: se è un altro la fila è finita. L'anteprima non conta */
    @Synchronized fun chosen(k: String) { if (key != k) n = 0 }
}
