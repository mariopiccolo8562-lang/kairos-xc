package com.kairos.xc

/**
 * Canale in diretta che non parte — portato da Kairos Pro 2.8.19 (StartGuard del Player) il 6 dicembre 2026.
 *
 * Finché il canale non ha mai mostrato l'immagine né è arrivato a «pronto»:
 *  1. dopo [altSec] secondi (di serie MAI, 3.5.2) dall'apertura si prova lo STESSO canale nell'altro formato (TS ↔ HLS), una volta;
 *  2. dopo [naSec] secondi (di serie 10) dall'apertura il canale è «avvio lento»: in XC parte la scala dei rimedi (FixLadder),
 *     che per l'avvio lento prova prima l'altro formato e poi il server di riserva.
 * 3.5.2 (8 dicembre 2026): tempi della 3.4.59, nessun intervento prima di 10 s. Nella 3.5.0/3.5.1 l'altro formato partiva a 6 s
 * e il cambio server a 12 s: un canale solo lento (tipico dei FHD e delle TV lente) veniva interrotto e spostato di server.
 * Mai a metà visione (solo prima della prima immagine) e mai per le radio (arrivano a «pronto» senza immagine). Voci del
 * pannello «o.startAlt» e «o.startNa» (0 = mai). Qui solo le regole, senza Android (provate in StartGuardTest).
 */
object StartGuard {
    const val ALT_DEF = 0
    const val NA_DEF = 10
    /** 3.5.2: prima di 10 s dall'apertura non si interviene mai, qualunque cosa dica il pannello (come nella 3.4.59) */
    const val MIN_SEC = 10

    /** 3.5.3: «avvio lento» con la scorta «Come MirkoTeam» (Players.mtBuf, 8 s prima di partire): almeno 20 s */
    fun mtNa(sec: Int): Int = maxOf(sec, 20)

    /** «Scorta prima di partire» di [n] secondi: il riempimento non è un avvio lento (da 10 s di serie a 10 + n) */
    fun secNa(sec: Int, n: Int): Int = maxOf(sec, MIN_SEC + n)

    /** rotellina a metà visione: dopo quanti secondi è un blocco lungo, contando la scorta da rifare */
    fun stuckSec(n: Int): Int = maxOf(10, n + 6)

    /** secondi per l'altro formato dal valore del pannello: 0 o meno = mai, altrimenti fra 10 e 30 */
    fun altSec(v: Int): Int = if (v <= 0) 0 else v.coerceIn(MIN_SEC, 30)

    /** secondi per «avvio lento»: 0 o meno = mai, altrimenti fra 10 e 60 */
    fun naSec(v: Int): Int = if (v <= 0) 0 else v.coerceIn(MIN_SEC, 60)

    /**
     * Cosa fare adesso: "" niente, "alt" altro formato, "na" canale che non parte.
     * [elapsedMs] dall'apertura del canale; [ready] = il lettore è arrivato almeno una volta a «pronto»; [shown] = si è vista
     * almeno un'immagine dall'apertura; [altDone] = l'altro formato è già stato provato; [canAlt] = c'è un altro formato.
     */
    fun decide(elapsedMs: Long, ready: Boolean, shown: Boolean, altSec: Int, naSec: Int, altDone: Boolean, canAlt: Boolean): String {
        if (ready || shown || elapsedMs < 0) return ""
        if (naSec > 0 && elapsedMs >= naSec * 1000L) return "na"
        if (altSec > 0 && !altDone && canAlt && elapsedMs >= altSec * 1000L) return "alt"
        return ""
    }

    /**
     * 3.5.2: il passo «alt» segna il formato «già provato» (FmtPref, 10 minuti) solo per un guasto vero. Per un canale solo
     * lento a partire ([problem] vuoto = l'altro formato chiesto da StartGuard, oppure l'errore «avvio lento») no: la volta dopo
     * il canale può ripartire dal suo formato di sempre.
     */
    fun altMarksTried(problem: String, err: String): Boolean = problem.isNotEmpty() && err != FixLadder.SLOW_START

    /**
     * 3.5.2: il passo «alt» della scala si fa? Per un avvio lento ([err] = «avvio lento») no, se l'altro formato è già stato
     * chiesto in questa apertura ([altDone], da StartGuard o dalla scala): il formato di prima non è segnato «già provato»
     * (vedi [altMarksTried]) e la scala ci tornerebbe (ping-pong del formato). Si passa al server.
     */
    fun altInLadder(err: String, altDone: Boolean): Boolean = !(err == FixLadder.SLOW_START && altDone)
}
