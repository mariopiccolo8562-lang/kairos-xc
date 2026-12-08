package com.kairos.xc

/**
 * Passaggio a VLC come ultimo rimedio, per contenuto (3.5.2, 8 dicembre 2026). Regole pure, provate in VlcBackTest.
 *
 * Nella 3.5.0/3.5.1 un contenuto passato una volta a VLC non ci poteva più tornare per TUTTA la sessione (anche dopo un'uscita
 * normale da VLC o dopo che VLC era tornato indietro per 3 errori): un canale che va SOLO in VLC restava nero per sempre.
 * Ora si ricorda solo l'ultimo ritorno da VLC fallito, per [FAIL_MS]: in quel tempo ExoPlayer non rimanda a VLC (niente
 * ping-pong fra i due lettori), dopo sì. Un'uscita normale da VLC non blocca niente.
 * Durante i nuovi tentativi AUTOMATICI dopo un ritorno da VLC fallito (GiveUp) VLC non si riapre mai, neanche dopo [FAIL_MS]:
 * altrimenti ExoPlayer → VLC → ExoPlayer girava per sempre e il messaggio chiaro non arrivava. Si torna a VLC solo dopo una
 * scelta del cliente (OK, cambio canale) o se il canale è partito.
 * Gli istanti sono di un orologio monotono (SystemClock.elapsedRealtime): un valore nel futuro vuol dire orologio ripartito.
 */
object VlcBack {
    const val FAIL_MS = 3 * 60_000L
    private const val MAX = 200
    private val failedAt = LinkedHashMap<String, Long>()

    /** si può passare a VLC per [key] adesso? [autoRetry] = siamo in un tentativo automatico dopo un ritorno da VLC fallito */
    @Synchronized fun allowed(key: String, now: Long, autoRetry: Boolean = false): Boolean {
        val t = failedAt[key] ?: return true
        if (autoRetry) return false
        if (t > now || now - t >= FAIL_MS) { failedAt.remove(key); return true }
        return false
    }

    /** VLC è tornato indietro senza riuscire ad aprire [key] */
    @Synchronized fun failed(key: String, now: Long) {
        if (key.isEmpty()) return
        failedAt.remove(key)
        failedAt[key] = now
        while (failedAt.size > MAX) failedAt.remove(failedAt.keys.first())
    }

    /** VLC ha aperto [key] o il cliente ne è uscito normalmente: nessun blocco */
    @Synchronized fun ok(key: String) { failedAt.remove(key) }

    @Synchronized fun clear() = failedAt.clear()
}
