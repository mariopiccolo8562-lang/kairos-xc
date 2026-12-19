package com.kairos.xc

/**
 * Blocchi «visti» dal cliente (4.1.10, 17 dicembre 2026, notte; il titolare: «possiamo mettere l'occhio anche alla XC? mi interessano
 * gli errori che il cliente vede, solo quelli che vede», «voglio vedere solo errori reali e non risolvibili»).
 * La XC conta come blocco anche le attese di un secondo. Qui si decide quali il cliente ha visto davvero: a visione partita, il video
 * fermo ad aspettare dati per almeno [MS] (la rotellina della XC compare già dopo 0,7 s, quindi da sola non basta). Una volta per
 * attesa. Il pannello mostra solo questi (stallsVis, come la Kairos Pro). Logica pura (StallSeenTest)
 */
object StallSeen {
    const val MS = 3_000L

    /**
     * @param started la visione era già partita (primo fotogramma visto): l'avvio lento non è un blocco
     * @param already questa attesa è già stata contata come vista
     * @param moving il cliente ha mandato avanti o indietro, o ha cambiato traccia: quell'attesa l'ha chiesta lui (4.1.20)
     * @param sinceMs inizio dell'attesa (0 = nessuna attesa)
     */
    fun seen(started: Boolean, already: Boolean, sinceMs: Long, nowMs: Long, moving: Boolean = false): Boolean =
        started && !already && !moving && sinceMs > 0 && nowMs - sinceMs >= MS
}
