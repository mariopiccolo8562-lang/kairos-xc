package com.kairos.xc

/**
 * Diario dei blocchi (4.1.20, 20 dicembre 2026; il titolare: «devo essere sicuro se il cliente non vede, ha blocco continuo, gira la
 * rotellina: la mia app dovrebbe dirmi tutto», «eliminare i blocchi e soprattutto i falsi errori»).
 *
 * Una regola sola: il video va avanti oppure no. Un blocco comincia quando, a visione partita, l'immagine smette di andare avanti
 * (rotellina, immagine ferma, video nero) e finisce dopo [BACK] secondi di fila di video buono. Le riaperture che l'app fa intanto
 * stanno nello stesso blocco, non sono errori in più. Al pannello va una riga per blocco, quando è finito, con quanto è durato e
 * com'è andata a finire. Sotto [MIN_MS] il cliente non se ne accorge: niente riga.
 *
 * Non sono blocchi: la pausa, un film mandato avanti o indietro, il cambio di traccia, l'app non visibile, la TV che dormiva.
 * Il canale che non parte è un'altra cosa («avvio»): si segna solo se il cliente ha aspettato almeno [START_MS].
 * Logica pura, senza Android (DiarioTest). [tick] si chiama una volta al secondo.
 */
class Diario {
    companion object {
        const val MIN_MS = 3_000L
        const val START_MS = 8_000L
        /** secondi di fila di video buono che chiudono un blocco */
        const val BACK = 2
        /** tra due controlli è passato troppo: la TV dormiva, quel tempo non l'ha visto nessuno */
        const val GAP_MS = 5_000L
        private const val HALF = 500L
        const val SPIN = "rotellina"
        const val STILL = "ferma"
        const val BLACK = "nero"
        const val START = "avvio"
        /** ultimi secondi di un film: la traccia video finisce spesso prima dell'audio */
        fun tail(len: Long, pos: Long): Boolean = len > 0L && len - pos < 10_000L
        /** film arrivato in fondo: prima del 90% è il server che ha chiuso, e il cliente resta davvero fermo (come ExoPlayer) */
        fun finished(len: Long, pos: Long): Boolean = len <= 0L || pos >= len * 9 / 10
    }

    /** un blocco finito: [kind] com'era, [ms] quanto è durato, [end] com'è finito, [tries] riaperture fatte dall'app */
    data class Ep(val kind: String, val ms: Long, val end: String, val tries: Int, val why: String)

    private var started = false
    /** il contenuto è partito davvero */
    val began: Boolean get() = started
    private var from = 0L
    private var good = 0
    private var goodAt = 0L
    private var last = 0L
    private var kind = SPIN
    private var tries = 0
    private var why = ""
    private var told = false
    /**
     * 4.1.24 «x.vero»: con la voce accesa un canale che non parte per la rete non si ferma più dopo [Modo.TRIES] tentativi (prima lì
     * compariva «Canale non disponibile» e partiva la riga «avvio · non disponibile»). Se alla fine parte, e l'app ha dovuto riaprirlo
     * almeno così tante volte, la riga «avvio» si scrive lo stesso, finita con «ripartito»: il cliente quella rotellina l'ha vista.
     * 0 = mai, come prima: un canale partito piano ma partito non è un blocco
     */
    var longTries = 0
    /** un blocco di almeno [MIN_MS] è in corso adesso, da quanti ms (0 = no) */
    fun nowMs(now: Long): Long = if (started && from > 0L && good == 0 && now - from >= MIN_MS) now - from else 0L

    /** 4.1.29: il canale non è ancora partito, da quanti ms (0 = è partito, o non se ne sta aprendo nessuno). Lo legge [Intervento] */
    fun avvioMs(now: Long): Long = if (!started && from > 0L && good == 0) now - from else 0L

    /** 4.1.27: c'è un blocco aperto adesso (anche da meno di [MIN_MS], anche con un primo secondo buono)? Lo legge [Visti], per sapere se
     *  il diario ha perso il blocco che teneva da parte (la TV dormiva: [GAP_MS]) */
    val open: Boolean get() = started && from > 0L

    /** 4.1.27 (passo 3): il blocco in corso è già stato «visto» ([justSeen])? [Visti] lo chiede qui, prima di [tick] e di [leave] che lo
     *  chiudono, invece di tenerne una copia sua: la copia si perdeva quando l'app cambiava versione dello stesso canale (il blocco continua,
     *  ma [Visti.opened] la azzerava) e restava vecchia dopo il sonno della TV (qui il blocco riparte da capo, [GAP_MS]) */
    val seen: Boolean get() = started && from > 0L && told

    /** nuovo canale o contenuto scelto dal cliente. Prima va chiamato [leave] per quello che lascia */
    fun open(now: Long) { started = false; from = now; good = 0; last = now; kind = START; tries = 0; why = ""; told = false }

    /** l'app ha riaperto, cambiato formato o versione da sola */
    fun reopened(reason: String) { if (from > 0L) tries++; if (reason.isNotEmpty()) why = reason.take(80) }
    /** errore del lettore, anche senza riapertura */
    fun error(reason: String) { if (reason.isNotEmpty()) why = reason.take(80) }

    /**
     * [on] = si sta guardando (non in pausa, non dopo uno spostamento, schermata visibile); [moving] = il video è andato avanti.
     * Torna il blocco appena finito, se il cliente l'ha visto.
     */
    fun tick(now: Long, on: Boolean, moving: Boolean, how: String): Ep? {
        val gap = last > 0L && now - last > GAP_MS
        last = now
        // dopo il sonno il canale riparte da capo: è un avvio, non un blocco
        if (gap) { started = false; kind = START; from = now; good = 0; tries = 0; told = false; why = "" }
        if (!on) {
            // pausa o spostamento: il blocco aperto finisce qui; l'avvio lento ricomincia a contare da quando si torna a guardare
            val e = if (started && from > 0L) close(from, if (good > 0) goodAt else now, if (good > 0) "ripartito" else "fermato dal cliente") else null
            if (!started) from = now
            return e
        }
        if (moving) {
            if (good == 0) goodAt = now - HALF // tra un controllo e l'altro: a metà strada
            good++
            if (from > 0L && good >= BACK) {
                if (!started) {
                    val e = if (longTries > 0 && tries >= longTries && goodAt - from >= START_MS) Ep(START, goodAt - from, "ripartito", tries, why) else null
                    started = true; from = 0L; tries = 0; why = ""; kind = SPIN; return e
                }
                return close(from, goodAt, "ripartito")
            }
            if (!started && good >= BACK) started = true
            return null
        }
        good = 0
        if (from == 0L) { from = now - HALF; kind = how; tries = 0; told = false }
        // rotellina che diventa immagine nera o viceversa: vale quello che il cliente vede per ultimo, ma l'avvio resta avvio
        else if (started) kind = how
        return null
    }

    /** il blocco in corso ha appena passato [MIN_MS]: vero una volta sola (conto «blocchi visti» dei battiti) */
    fun justSeen(now: Long): Boolean { if (told || nowMs(now) == 0L) return false; told = true; return true }

    /** il cliente va via ([how]: «cambiato canale», «uscito») o l'app si arrende («non disponibile») mentre il video è fermo */
    fun leave(now: Long, how: String): Ep? {
        if (from == 0L || (last > 0L && now - last > GAP_MS)) { from = 0L; good = 0; return null }
        val end = if (good > 0) goodAt else now
        val e = if (started) close(from, end, if (good > 0) "ripartito" else how)
            else if (end - from >= START_MS || how == "non disponibile") Ep(START, end - from, how, tries, why) else null
        from = 0L; good = 0; tries = 0; why = ""
        return e
    }

    private fun close(a: Long, b: Long, end: String): Ep? {
        val ms = b - a
        val e = if (ms >= MIN_MS) Ep(kind, ms, end, tries, why) else null
        from = 0L; good = 0; tries = 0; why = ""; told = false
        return e
    }
}
