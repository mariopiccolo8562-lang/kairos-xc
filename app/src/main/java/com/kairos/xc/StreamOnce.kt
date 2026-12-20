package com.kairos.xc

/**
 * 4.1.24: il controllo del pannello sul limite di visioni contemporanee si fa una volta per canale. Prima partiva al primo OK
 * (anteprima) e di nuovo al secondo (schermo intero), e tutte e due le volte il canale aspettava la risposta.
 * Un «sì» vale per lo stesso canale per [keepMs]; un «no» non si ricorda: alla prossima scelta si richiede. Logica pura (StreamOnceTest).
 */
class StreamOnce(private val keepMs: Long = KEEP_MS) {
    private var key = ""
    private var at = 0L

    /** per il canale [k] serve chiedere? Senza chiave (Area riservata) sempre */
    fun need(k: String, now: Long): Boolean = k.isEmpty() || k != key || now - at !in 0 until keepMs

    /** il pannello ha detto sì */
    fun ok(k: String, now: Long) { key = k; at = now }

    /** il pannello ha detto no */
    fun no(k: String) { if (k == key) { key = ""; at = 0L } }

    companion object { const val KEEP_MS = 2 * 60_000L }
}
