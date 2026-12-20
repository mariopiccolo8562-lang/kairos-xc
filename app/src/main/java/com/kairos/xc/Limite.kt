package com.kairos.xc

import java.util.concurrent.Executors

/**
 * 4.1.24: il limite di visioni contemporanee (POST /api/player/stream del pannello) si chiede MENTRE il canale parte, non prima.
 * Prima il canale aspettava la risposta (fino a 2,5 + 2,5 secondi per ogni indirizzo del pannello) due volte: al primo OK per
 * l'anteprima e al secondo per lo schermo intero. Ora il canale parte subito; la domanda va su un thread suo, una volta per canale
 * ([StreamOnce]); se il pannello dice di no, chi ha chiesto lo viene a sapere sul thread principale e ferma il canale con la scritta del
 * pannello. Nel dubbio (pannello lento, errore) si guarda, come prima. Film e serie restano come prima (Panel.stream).
 */
object Limite {
    private class Req(val key: String, val state: String, val title: String) { val told = ArrayList<(String) -> Unit>() }

    private val once = StreamOnce()
    private var wait: Req? = null
    private var fly: Req? = null
    private val pool = Executors.newSingleThreadExecutor { r -> Thread(r, "kx-limite").apply { isDaemon = true } }

    /**
     * [key] = canale (vuota per l'Area riservata: si chiede sempre); [refused] = il pannello ha detto no, con la sua scritta.
     * Senza limite sull'abbonamento non parte nessuna richiesta.
     */
    fun ask(key: String, state: String, title: String, refused: (String) -> Unit) {
        if (!Panel.streamLimited()) return
        val now = android.os.SystemClock.elapsedRealtime()
        synchronized(this) {
            // stesso canale già chiesto (anteprima che diventa schermo intero): si aspetta quella risposta
            val same = listOfNotNull(fly, wait).firstOrNull { key.isNotEmpty() && it.key == key }
            if (same != null) { same.told.add(refused); return }
            if (!once.need(key, now)) return
            // una richiesta ancora in attesa era per un canale già lasciato: resta solo l'ultima
            wait = Req(key, state, title).also { it.told.add(refused) }
        }
        try { pool.execute { run() } } catch (_: Throwable) {}
    }

    private fun run() {
        val r = synchronized(this) { val x = wait; wait = null; fly = x; x } ?: return
        val no = try { Panel.stream(r.state, r.title) } catch (_: Throwable) { null }
        val told = synchronized(this) {
            fly = null
            if (no == null) once.ok(r.key, android.os.SystemClock.elapsedRealtime()) else once.no(r.key)
            ArrayList(r.told)
        }
        if (no != null) ui { told.forEach { try { it(no) } catch (_: Throwable) {} } }
    }
}
