package com.kairos.xc

/**
 * 4.1.25 (prova) «Film stabili», voce «x.film» del pannello (21 dicembre 2026). Il titolare, su due clienti con un blocco al minuto su un film e
 * su una serie, Wi-Fi ottimo: «cercare di avere una stabilità maggiore anche se il server possa emettere un flusso non efficace al massimo».
 *
 * Film e serie non hanno un profilo: dopo un blocco ripartivano con 6-12 secondi di video da parte. Se il film arriva appena più piano di
 * quanto si guarda (9 secondi di film ogni 10) quei secondi durano un minuto, e il blocco torna. Nessuna app può far arrivare il film più
 * in fretta; si può scegliere fra tante pause corte e poche pause più lunghe. Con la voce accesa:
 *  1. durante il blocco si misura quanto film arriva ([ratio]: secondi di film per secondo d'orologio) e quanti Mbps ([mbps]);
 *  2. si riparte con la scorta che serve per guardare circa [GOAL_MS] senza fermarsi ([reserveMs]), al massimo [MAX_RESERVE_MS];
 *     mentre si aspetta a video c'è la percentuale ([text]); OK fa ripartire subito;
 *  3. il lettore può tenere da parte più film ([buf], [capMb]), con il freno sulla memoria della diretta ([SafeLoad]).
 * La misura (1) va al pannello nella riga del blocco anche con la voce spenta. Con la voce spenta il resto è come nella 4.1.24.
 * Qui solo le regole, senza Android (FilmTest).
 */
object Film {
    /** accesa solo se lo dice il pannello */
    fun on(told: String?): Boolean = told == "on"
    fun now(): Boolean = on(Remote.value("x.film"))

    /** quanto si vuole guardare di fila dopo una pausa */
    val GOAL_MS: Long get() = Regole.l(Reg.FILM_GOAL) // 10 minuti
    val MAX_RESERVE_MS: Long get() = Regole.l(Reg.FILM_CAP) // 60 secondi
    /** i blocchi si contano insieme se sono a meno di così l'uno dall'altro */
    const val WINDOW_MS = 10 * 60_000L
    /** sotto questa durata la misura non dice niente */
    const val MIN_MEASURE_MS = 3_000L
    /** il lettore non carica più da così tanto: la memoria della scorta è piena, di più non entra */
    const val FULL_MS = 2_000L
    /** il server non manda niente da così tanto: aspettare la scorta non serve */
    const val MUTE_MS = 8_000L

    /** secondi di film arrivati per ogni secondo d'orologio (1 = alla pari, meno di 1 = il blocco torna); 0 = non misurato */
    fun ratio(mediaMs: Long, wallMs: Long): Double = if (wallMs < MIN_MEASURE_MS || mediaMs <= 0L) 0.0 else mediaMs.toDouble() / wallMs

    /** Mbps ricevuti; 0 = non misurato */
    fun mbps(bytes: Long, wallMs: Long): Double = if (wallMs < MIN_MEASURE_MS || bytes <= 0L) 0.0 else bytes * 8.0 / wallMs / 1000.0

    /** Mbps che servono per guardare senza fermarsi: quelli ricevuti divisi per [q]; 0 = non si sa */
    fun needMbps(mbps: Double, q: Double): Double = if (mbps > 0.0 && q > 0.0) mbps / q else 0.0

    /** scorta dopo l'n-esimo blocco in [WINDOW_MS], quando la misura non c'è o dice che il film arriva in fretta */
    fun byCount(n: Int): Long = when { n <= 1 -> Regole.l(Reg.FILM_FIRST); n == 2 -> 20_000L; n == 3 -> 30_000L; else -> 45_000L }

    /** scorta che fa durare la visione [GOAL_MS] se il film continua ad arrivare a [q]; 0 se arriva alla pari o più in fretta */
    fun byRatio(q: Double): Long = if (q > 0.0 && q < 1.0) Math.round(GOAL_MS * (1.0 - q)) else 0L

    fun reserveMs(n: Int, q: Double): Long = maxOf(byCount(n), byRatio(q)).coerceAtMost(MAX_RESERVE_MS)

    /** quanto si aspetta al massimo quella scorta: il doppio, mai meno di 20 secondi né più di due minuti */
    fun waitMs(reserveMs: Long): Long = (reserveMs * 2).coerceIn(20_000L, 120_000L)

    /** si riparte? Scorta pronta, tempo scaduto, memoria piena ([idleLoadMs]) o server muto ([muteMs]) */
    fun go(bufferedMs: Long, targetMs: Long, waitedMs: Long, maxWaitMs: Long, idleLoadMs: Long, muteMs: Long): Boolean =
        bufferedMs >= targetMs || waitedMs >= maxWaitMs || idleLoadMs >= FULL_MS || muteMs >= MUTE_MS

    /** 4.1.27: si ferma il video per fare scorta? Solo se stava andando: se il cliente l'ha messo in pausa mentre girava la rotellina la pausa è
     *  sua, e finita la scorta il video ripartirebbe da solo (succedeva anche nella 4.1.24, con attese più corte). Intanto si carica lo stesso */
    fun pauseFor(playing: Boolean, bufferedMs: Long, targetMs: Long): Boolean = playing && bufferedMs < targetMs

    fun pct(bufferedMs: Long, targetMs: Long): Int = if (targetMs <= 0L) 99 else (bufferedMs.coerceAtLeast(0L) * 100 / targetMs).toInt().coerceIn(0, 99)

    /** come comincia la scritta della scorta: chi la spegne controlla che a video ci sia ancora lei */
    const val PREFIX = "Carico una scorta"
    fun text(pct: Int): String = "$PREFIX per non fermarmi più: $pct%\n(OK per ripartire subito)"

    /** più film da parte: almeno 30 secondi prima di fermare il caricamento, fino a due minuti e mezzo (un minuto e mezzo sulle chiavette da 1 GB) */
    fun buf(b: Players.Buf, light: Boolean): Players.Buf =
        Players.Buf(maxOf(b.min, 30_000), maxOf(b.max, if (light) 90_000 else 150_000), b.start, b.rebuffer, b.mb, b.back)

    /** tetto di memoria per quella scorta, in MB: mai meno di [base] (la misura di prima), mai più di 128, di un quarto della memoria
     *  dell'app ([heapMb]) e di un quinto di quella libera ([freeMb]); con la memoria già poca resta [base] */
    fun capMb(base: Int, heapMb: Int, freeMb: Int, tight: Boolean, light: Boolean = false): Int = if (tight || light) base else maxOf(base, minOf(128, heapMb / 4, freeMb / 5))
}
