package com.kairos.xc

/**
 * Dopo «non risponde» (provato tutto, anche VLC): nuovi tentativi automatici (3.5.2, 8 dicembre 2026). Regole pure, GiveUpTest.
 *
 * Al massimo [MAX] nuovi tentativi, uno ogni [DELAY_MS]; poi resta il messaggio chiaro ([FINAL_LIVE] / [FINAL_VOD]) e si riprova
 * solo se il cliente preme OK o cambia canale. Nella 3.5.0/3.5.1 erano 10 (cinque minuti di aperture a vuoto verso un server che
 * non risponde, con il messaggio «Riprovo da solo tra poco» che non finiva mai).
 */
object GiveUp {
    const val MAX = 3
    const val DELAY_MS = 30_000L
    const val FINAL_LIVE = "Il canale non risponde in questo momento.\nScegli un altro canale, oppure premi OK per riprovare."
    const val FINAL_VOD = "Il contenuto non si apre in questo momento.\nPremi OK per riprovare."

    /** dopo [done] tentativi automatici già fatti, se ne fa un altro? */
    fun more(done: Int): Boolean = done < MAX
}
