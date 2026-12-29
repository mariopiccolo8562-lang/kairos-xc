package com.kairos.xc

/**
 * 4.1.24: il controllo del pannello sul limite di visioni contemporanee si fa una volta per canale. Prima partiva al primo OK
 * (anteprima) e di nuovo al secondo (schermo intero), e tutte e due le volte il canale aspettava la risposta.
 * Un «sì» vale per lo stesso canale per [keepMs]; un «no» non si ricorda: alla prossima scelta si richiede.
 * 29 dicembre 2026: e il «sì» vale solo mentre la visione continua (riaperture dell'app, anteprima che si allarga, passaggio a VLC). Chi ha lasciato la
 * visione, anche solo tornando ai menu, lo richiede ([forget], chiamata da [Pulse.zitta]): intanto un'altra TV può aver preso il posto.
 *
 * Seconda verifica, [wary]: dopo un «no» l'abbonamento è al limite. Finché il pannello non dice di nuovo «sì», e per [waryMs], il canale
 * scelto aspetta la risposta prima di partire, come prima della 4.1.24. Altrimenti una TV oltre il limite aprirebbe il collegamento con
 * il fornitore a ogni OK, per il secondo che serve al «no» ad arrivare: sulle linee con un solo collegamento certi fornitori chiudono
 * quello più vecchio, cioè il canale della TV che stava guardando davvero. Logica pura (StreamOnceTest).
 */
class StreamOnce(private val keepMs: Long = KEEP_MS, private val waryMs: Long = WARY_MS) {
    private var key = ""
    private var at = 0L
    private var refused = false
    private var refusedAt = 0L

    /** per il canale [k] serve chiedere? Senza chiave (Area riservata) sempre */
    fun need(k: String, now: Long): Boolean = k.isEmpty() || k != key || now - at !in 0 until keepMs

    /** il pannello ha detto sì */
    fun ok(k: String, now: Long) { key = k; at = now; refused = false }

    /** il pannello ha detto no */
    fun no(k: String, now: Long) { if (k == key) { key = ""; at = 0L }; refused = true; refusedAt = now }

    /** 4.1.29: il pannello, quando dice sì, segna subito questa TV «in visione»: finché non gli si dice altro il posto è suo */
    private var seat = false
    fun segna() { seat = true }

    /** 4.1.29: il posto è stato lasciato (app in sfondo, lettore che si è arreso, ritorno ai menu): il «sì» di prima non vale più, alla
     *  prossima si richiede. Vero = c'è un sì di cui il pannello non sa ancora che non se n'è fatto niente */
    fun forget(): Boolean { key = ""; at = 0L; val s = seat; seat = false; return s }

    /** l'ultima risposta del pannello è stata un «no», da meno di [waryMs]: il prossimo canale aspetta la risposta prima di partire */
    fun wary(now: Long): Boolean = refused && now - refusedAt in 0 until waryMs

    companion object {
        const val KEEP_MS = 2 * 60_000L
        const val WARY_MS = 10 * 60_000L
    }
}
