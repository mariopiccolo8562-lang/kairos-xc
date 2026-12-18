package com.kairos.xc

/**
 * «Visione stabile» — voce «x.stab» del pannello (le scelte della «stab» della Pro), SPENTA di serie (Kairos XC 4.1.12, 18 dicembre 2026; il titolare: «la scorta della
 * Pro posso scegliere io»). Le stesse regole della Kairos Pro (Steady della Pro, 2.8.11-2.8.12), scritte per la XC:
 *  1. linea veloce ⇒ la qualità non si abbassa per i blocchi (sono del canale, non della linea);
 *  2. scorta di video (10, 20 o 30 s): nel TS in diretta il canale va un poco più lento (1% dolce o 3% veloce) finché la scorta è
 *     piena; da lì i singhiozzi più corti della scorta non si vedono. L'HLS parte già indietro della scorta (al più 20 s).
 *     Il prezzo: l'immagine resta indietro di altrettanto rispetto alla diretta.
 * Con la voce spenta nessuna di queste funzioni viene usata. Qui solo le regole, senza Android (SteadyTest).
 */
object Steady {
    const val SLOW = 0.97f
    const val SLOW_SOFT = 0.99f
    fun speed(pct: Int): Float = if (pct == 1) SLOW_SOFT else SLOW

    /** dopo [WINDOW_MS] di rallentamento la scorta deve essere cresciuta di mezzo secondo, se no si va normali per [REST_MS] */
    const val WINDOW_MS = 180_000L
    const val REST_MS = 600_000L
    fun stuck(gainMs: Long): Boolean = gainMs < 500L

    /** secondi di scorta dalla voce del pannello: 10, 20, 30 (anche con «l»); tutto il resto (off, q, valori strani) = 0 */
    fun sec(v: String): Int = when (v.removeSuffix("l")) { "10" -> 10; "20" -> 20; "30" -> 30; else -> 0 }

    /** tetto di tempo del lettore in diretta con la scorta: quello di sempre, ma almeno la scorta più 15 secondi */
    fun maxBufferMs(classMaxMs: Int, sec: Int): Int = maxOf(classMaxMs, sec * 1000 + 15_000)

    /** scorta da raggiungere: quella chiesta, sempre almeno 8 s sotto il tetto di tempo (al tetto il lettore smette di scaricare) */
    fun targetMs(sec: Int, maxBufferMs: Int): Long = minOf(sec * 1000L, maxBufferMs - 8_000L).coerceAtLeast(0L)

    /**
     * Rallentare in questo secondo? Mai se il lettore ha smesso di scaricare, né con la memoria della scorta oltre il 70% del tetto
     * (si riprende sotto il 60%). Si rallenta sotto «scorta − 2,5 s», si torna normali a scorta piena; in mezzo si resta come si è.
     */
    fun slow(slowNow: Boolean, bufferedMs: Long, targetMs: Long, allocBytes: Long, capBytes: Long, loading: Boolean): Boolean {
        if (targetMs <= 0L || !loading) return false
        if (capBytes > 0L) {
            if (allocBytes >= capBytes * 7 / 10) return false
            if (!slowNow && allocBytes >= capBytes * 6 / 10) return false
        }
        if (bufferedMs >= targetMs) return false
        if (bufferedMs < targetMs - 2_500L) return true
        return slowNow
    }
}
