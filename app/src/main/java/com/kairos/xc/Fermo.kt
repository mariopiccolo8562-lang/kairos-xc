package com.kairos.xc

/**
 * 4.1.26 (prova) «Immagine ferma: rimedi veri» (22 dicembre 2026; il titolare: «Trova la causa, sistema tutto una volta per sempre»).
 * Con «Come MirkoTeam» e «Come MaxPlayer» un'immagine ferma con l'audio che va (spesso il PRIMO fotogramma di un canale appena aperto, e poi
 * più niente) aveva una risposta sola: aspettare 10 secondi e riaprire lo STESSO indirizzo con lo STESSO lettore. Si fermava di nuovo allo
 * stesso modo, e dopo quattro volte usciva «Canale non disponibile». I rimedi veri c'erano solo senza profilo. Ora, con un profilo:
 *  1. ci si accorge dopo [SEC] secondi (10 come prima solo se il decoder sta buttando fotogrammi: è vivo, è in ritardo);
 *  2. ogni riapertura è DIVERSA da quella di prima ([steps]): lettura del TS semplice al posto di quella speciale (o il contrario),
 *     decodifica software, l'altro formato, VLC. Un rimedio che non serve si toglie prima di provare il successivo;
 *  3. finiti i rimedi non si martella il server: il canale resta com'è, con il suo audio, per [REST_MS], poi si ricomincia;
 *  4. un canale di cui si è già vista un'immagine non finisce più in «Canale non disponibile» ([Riapri.next], «shown»);
 *  5. il rimedio che ha rimesso in moto l'immagine si dice al pannello e si ricorda per quel canale ([FermoMemo]); se la lettura semplice
 *     guarisce tre canali diversi in una settimana, quella TV la usa per tutti i canali ([note], [enough]).
 * «Lettura semplice» = il TS letto come fa ExoPlayer di serie (e MaxPlayer): senza le due opzioni speciali e senza riattacco sotto il
 * lettore ([StitchSource]). Che siano loro a fermare l'immagine sui decoder MediaTek è un sospetto forte, non una prova: per questo ogni
 * riga porta al pannello i contatori del decoder ([proof]).
 * Tutto spento con la voce del pannello «x.fermo» = «off»: allora è la 4.1.25, pari pari. Qui solo le regole, senza Android (FermoTest).
 */
object Fermo {
    /** accesa di serie, e solo con uno dei due profili; il pannello la spegne con «off» */
    fun on(told: String?): Boolean = told != "off"
    fun now(): Boolean = on(Remote.value("x.fermo"))
    /** questa TV ha imparato la lettura semplice ([FermoMemo.devPlain]) e la voce è accesa con un profilo: vale per ogni lettore della diretta */
    fun devPlain(): Boolean = FermoMemo.devPlain() && now() && Modo.now() != Modo.OFF

    /* ---- 1: quando ci si accorge ---- */
    const val SEC = 6
    /** secondi di immagine ferma con l'audio che va prima di fare qualcosa. [dropping] = in quei secondi il decoder ha buttato fotogrammi:
     *  lavora ma è in ritardo, può riprendersi da solo, e restano i 10 secondi di prima */
    fun sec(dropping: Boolean): Int = if (dropping) Modo.FREEZE_SEC else SEC

    /* ---- 2: la scala dei rimedi ---- */
    const val TS = "ts"
    const val SOFT = "soft"
    const val FMT = "fmt"
    const val VLC = "vlc"
    const val SAME = "same"
    /** i rimedi come si ricordano ([FermoMemo]) */
    const val TS_PLAIN = "ts-plain"
    const val TS_SPECIAL = "ts-special"

    /**
     * Gradini che si possono fare adesso, in ordine. [ts] = il canale è un TS (si cambia la lettura); [softOk] = la decodifica software si
     * può accendere; [altFmt] = il canale ha anche l'altro formato; [vlcOk] = si può passare a VLC. Mai vuota: se non c'è niente da cambiare
     * resta la riapertura di prima.
     */
    fun steps(ts: Boolean, softOk: Boolean, altFmt: Boolean, vlcOk: Boolean): List<String> {
        val l = ArrayList<String>(4)
        if (ts) l.add(TS)
        if (softOk) l.add(SOFT)
        if (altFmt) l.add(FMT)
        if (vlcOk) l.add(VLC)
        if (l.isEmpty()) l.add(SAME)
        return l
    }

    /** il gradino dopo i [done] già fatti; null = finiti */
    fun next(done: Int, steps: List<String>): String? = steps.getOrNull(done)

    /** finita la scala: per così tanto non si riapre più niente (il canale va avanti con l'audio e l'ultima immagine), poi si ricomincia */
    const val REST_MS = 60_000L
    fun resting(now: Long, until: Long): Boolean = now < until
    const val REST_NOTE = "L'immagine non arriva: riprovo tra poco"

    /** lettura in uso davvero. [told] = null quella di serie (speciale; semplice solo sulle chiavette da 1 GB, [device] «D»), true semplice, false speciale */
    fun plain(told: Boolean?, device: String?): Boolean = told ?: (device == "D")
    /** il gradino «ts»: dalla speciale alla semplice (true), dalla semplice alla speciale (false) */
    fun toggle(told: Boolean?, device: String?): Boolean = !plain(told, device)
    /** due lettori costruiti così leggono il TS allo stesso modo (stesse opzioni e stesso riattacco)? */
    fun same(a: Boolean?, b: Boolean?, device: String?): Boolean = plain(a, device) == plain(b, device) && (a == true) == (b == true)
    /** nome con cui si ricorda il gradino [step]; [plain] = lettura a cui è passato il gradino «ts» */
    fun memo(step: String, plain: Boolean): String = when (step) { TS -> if (plain) TS_PLAIN else TS_SPECIAL; SOFT, FMT, SAME -> step; else -> "" }
    /** il gradino da cui viene un rimedio ricordato */
    fun base(memo: String): String = if (memo == TS_PLAIN || memo == TS_SPECIAL) TS else memo

    /** scritta per le righe del pannello; [plain] conta solo per «ts» */
    fun label(step: String, plain: Boolean = true): String = when (step) {
        TS -> if (plain) "lettura semplice del video" else "lettura speciale del video"
        TS_PLAIN -> "lettura semplice del video"
        TS_SPECIAL -> "lettura speciale del video"
        SOFT -> "decodifica software"
        FMT -> "altro formato"
        VLC -> "passato a VLC"
        else -> "riaperto lo stesso canale"
    }

    /* ---- attese ---- */
    /** dopo un'immagine ferma si riapre mai prima di così («Mai zero», vedi [Modo.delayMs]): anche con MirkoTeam e «x.vero» */
    const val MIN_WAIT_MS = 800L

    /**
     * Pausa prima di riaprire. [wait] = quella del profilo ([Riapri.next]); [freeze] = il guaio è un'immagine ferma o nera; [stepped] = si
     * sta provando un gradino della scala (che ha già il suo riposo); [shown] = il canale si è già visto, quindi non ci si ferma più con il
     * messaggio; [net] = guaio di rete; [fails] = tentativi di fila.
     * Canale già visto che dà di continuo un guaio che non è di rete (decoder, formato, immagine che non arriva con i rimedi finiti): senza
     * più il messaggio sarebbe una riapertura al secondo per sempre. Dal quinto tentativo di fila si aspetta 2, 4, 8, 16, 30 secondi, con
     * tutti e due i profili (mai meno di quanto aspettava già il profilo).
     */
    fun waitMs(wait: Long, freeze: Boolean, stepped: Boolean, shown: Boolean, net: Boolean, fails: Int): Long {
        val w = if (freeze || stepped) maxOf(wait, MIN_WAIT_MS) else wait
        return if (!stepped && shown && !net && fails > Modo.TRIES) maxOf(w, backoff(fails)) else w
    }
    /** 2, 4, 8, 16, 30 secondi dal quinto tentativo di fila; prima niente */
    fun backoff(fails: Int): Long = if (fails > Modo.TRIES) Modo.delayMs(Modo.MAX, fails - Modo.TRIES) else 0L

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

    /* ---- 5: la TV che impara ---- */
    const val DEV_N = 3
    const val DEV_MS = 7 * 24 * 3_600_000L
    /** l'immagine si era fermata nei primi fotogrammi dell'apertura ([frames] mostrati fin lì): è il segno del decoder che non regge la
     *  lettura speciale. Un'immagine che si ferma dopo minuti può essere un singhiozzo del server, e non insegna niente alla TV */
    const val START_FRAMES = 50
    fun atStart(frames: Int): Boolean = frames in 0..START_FRAMES
    /** canali guariti da una lettura negli ultimi sette giorni, con [key] segnato adesso */
    fun note(saved: Map<String, Long>, key: String, now: Long): Map<String, Long> {
        val live = saved.filter { now - it.value in 0 until DEV_MS }
        return if (key.isEmpty()) live else live + (key to now)
    }
    /** tre canali DIVERSI in sette giorni: la TV cambia lettura per tutti i canali */
    fun enough(saved: Map<String, Long>, now: Long): Boolean = saved.count { it.key.isNotEmpty() && now - it.value in 0 until DEV_MS } >= DEV_N
    const val DEV_ON = "questa TV legge meglio con la lettura semplice: d'ora in poi la usa per tutti i canali"
    const val DEV_OFF = "questa TV torna alla lettura speciale: con la semplice tre canali non andavano"

    /* ---- le prove per la causa ---- */
    /**
     * Coda del motivo di ogni riga «immagine ferma» (l'inizio resta «immagine ferma…» o «video nero…»: il pannello le riconosce da lì).
     * [frames] = fotogrammi mostrati da questa apertura; [queued] = dati dati al decoder nei secondi fermi; [dropped] = fotogrammi buttati
     * in quei secondi; [joins] = riattacchi sotto il lettore, l'ultimo [joinAgoSec] secondi fa (meno di 0 = non si sa); [plain] = lettura
     * del TS (null = non è un TS); [sw] = decoder software (null = non si sa).
     * In coda tanti e mostrati zero = decoder muto; buttati che crescono = video in ritardo; in coda zero = fotogrammi tenuti da parte.
     */
    fun proof(frames: Int, queued: Int, dropped: Int, joins: Int, joinAgoSec: Int, plain: Boolean?, sw: Boolean?): String =
        " · fotogrammi $frames, in coda $queued, saltati $dropped, riattacchi $joins" + (if (joins > 0 && joinAgoSec >= 0) " (ultimo $joinAgoSec s fa)" else "") +
            (if (plain == null) "" else " · lettura " + (if (plain) "semplice" else "speciale")) + (if (sw == null) "" else " · decoder " + (if (sw) "sw" else "hw"))
}
