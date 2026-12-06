package com.kairos.xc

/**
 * Canale in diretta che non parte — portato da Kairos Pro 2.8.19 (StartGuard del Player) il 6 dicembre 2026.
 *
 * Finché il canale non ha mai mostrato l'immagine né è arrivato a «pronto»:
 *  1. dopo [altSec] secondi (di serie 6) dall'apertura si prova lo STESSO canale nell'altro formato (TS ↔ HLS), una volta;
 *  2. dopo [naSec] secondi (di serie 12) dall'apertura il canale è «avvio lento»: in XC parte la scala dei rimedi (FixLadder),
 *     che per l'avvio lento mette il server di riserva al primo posto (sotto blocco, cambio server entro 12 s).
 * Mai a metà visione (solo prima della prima immagine) e mai per le radio (arrivano a «pronto» senza immagine). Voci del
 * pannello «o.startAlt» e «o.startNa» (0 = mai). Qui solo le regole, senza Android (provate in StartGuardTest).
 */
object StartGuard {
    const val ALT_DEF = 6
    const val NA_DEF = 12

    /** secondi per l'altro formato dal valore del pannello: 0 o meno = mai, altrimenti fra 3 e 30 */
    fun altSec(v: Int): Int = if (v <= 0) 0 else v.coerceIn(3, 30)

    /** secondi per «avvio lento»: 0 o meno = mai, altrimenti fra 6 e 60 */
    fun naSec(v: Int): Int = if (v <= 0) 0 else v.coerceIn(6, 60)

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
}
