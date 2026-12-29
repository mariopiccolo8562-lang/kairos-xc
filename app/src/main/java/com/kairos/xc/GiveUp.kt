package com.kairos.xc

/**
 * Dopo «non risponde» (provato tutto, anche VLC): nuovi tentativi automatici (3.5.2, 8 dicembre 2026). Regole pure, GiveUpTest.
 *
 * Al massimo [MAX] nuovi tentativi, uno ogni [DELAY_MS]; poi resta il messaggio chiaro ([FINAL_LIVE] / [FINAL_VOD]) e si riprova
 * solo se il cliente preme OK o cambia canale. Nella 3.5.0/3.5.1 erano 10 (cinque minuti di aperture a vuoto verso un server che
 * non risponde, con il messaggio «Riprovo da solo tra poco» che non finiva mai).
 */
object GiveUp {
    val MAX: Int get() = Regole.i(Reg.GIVE_MAX) // 3
    val DELAY_MS: Long get() = Regole.l(Reg.GIVE_DELAY) // 30 s
    const val FINAL_LIVE = "Il canale non risponde in questo momento.\nScegli un altro canale, oppure premi OK per riprovare."
    const val FINAL_VOD = "Il contenuto non si apre in questo momento.\nPremi OK per riprovare."

    /** dopo [done] tentativi automatici già fatti, se ne fa un altro? */
    fun more(done: Int): Boolean = done < MAX

    /**
     * Aprire un canale azzera il conteggio dei tentativi? Solo un canale scelto dal cliente. Mai un'altra versione dello stesso
     * canale ([variant]: scala dei rimedi, qualità ridotta) né il nuovo tentativo automatico stesso ([retry]): altrimenti la scala
     * che passa a una versione più leggera rimetteva il conteggio a zero e «Riprovo da solo» non finiva mai.
     */
    fun resetsCount(variant: Boolean, retry: Boolean): Boolean = !variant && !retry
}
