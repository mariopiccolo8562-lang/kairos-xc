package com.kairos.xc

/**
 * 4.0.5 «l'app appesa riparte da sola» (17 dicembre 2026). Il titolare, sulla sua TV con la XC 4.0.4: «dopo 10 minuti di visione
 * schermo nero, non va né audio né video», «il cliente per uscire deve riavviare la chiavetta e staccare la corrente», «non
 * risponde nessun tasto se non la Home». Con Home che risponde la chiavetta è viva: è l'app che resta appesa, e riaprendola si
 * ritrova bloccata. Il [Watchdog] già se ne accorgeva (thread principale fermo da 8 secondi) e lo mandava al pannello; adesso,
 * se succede mentre si guarda, l'app si chiude e riparte da sola dalla schermata iniziale. Logica pura, provata in RescueTest.
 */
object Rescue {
    /** ripartenze permesse in [WINDOW_MS]: oltre si manda solo il rapporto (niente giro senza fine) */
    const val MAX = 2
    const val WINDOW_MS = 10 * 60_000L
    /** fermo da almeno tanto: sotto è un rallentamento, non un blocco */
    const val MIN_STUCK_MS = 8_000L

    /** [player] = lettore in primo piano, [foreground] = app a video, [stuckMs] = thread principale fermo da, [times] = ripartenze già fatte */
    fun wanted(player: Boolean, foreground: Boolean, stuckMs: Long, times: List<Long>, now: Long): Boolean =
        player && foreground && stuckMs >= MIN_STUCK_MS && times.count { it in (now - WINDOW_MS)..now } < MAX
}
