package com.kairos.xc

import java.util.concurrent.Executors

/**
 * 4.1.24: il limite di visioni contemporanee (POST /api/player/stream del pannello) si chiede MENTRE il canale parte, non prima.
 * Prima il canale aspettava la risposta (fino a 2,5 + 2,5 secondi per ogni indirizzo del pannello) due volte: al primo OK per
 * l'anteprima e al secondo per lo schermo intero. Ora il canale parte subito; la domanda va su un thread suo, una volta per canale
 * ([StreamOnce]); se il pannello dice di no, chi ha chiesto lo viene a sapere sul thread principale e ferma il canale con la scritta del
 * pannello. Nel dubbio (pannello lento, errore) si guarda, come prima. Film e serie restano come prima (Panel.stream).
 *
 * Seconda verifica, due cose:
 *  - con un limite sull'abbonamento la TV dice al pannello «sto guardando» (Pulse.watch) solo DOPO il sì ([ask], allowed). Il pannello
 *    conta le altre TV dell'abbonamento che risultano in visione: se una TV rifiutata lo avesse già detto, per una quindicina di secondi
 *    (il battito di «ho smesso» può partire solo 15 secondi dopo quello di prima) la TV che guardava davvero si sarebbe vista rispondere
 *    «limite raggiunto» al primo cambio di canale. Prima della 4.1.24 il canale rifiutato non veniva mai annunciato;
 *  - dopo un «no» il canale scelto torna ad aspettare la risposta prima di partire ([wary], [first]), finché il pannello non dice sì:
 *    una TV oltre il limite non riapre il collegamento con il fornitore a ogni OK (vedi [StreamOnce]).
 */
object Limite {
    private class Req(val key: String, val state: String, val title: String) { val yes = ArrayList<() -> Unit>(); val told = ArrayList<(String) -> Unit>() }

    private val once = StreamOnce()
    private var wait: Req? = null
    private var fly: Req? = null
    /** quante volte si è lasciato il posto: un «sì» chiesto prima non si ricorda ([forget]) */
    private var left = 0
    private val pool = Executors.newSingleThreadExecutor { r -> Thread(r, "kx-limite").apply { isDaemon = true } }
    private fun mono(): Long = android.os.SystemClock.elapsedRealtime()

    /**
     * [key] = canale (vuota per l'Area riservata: si chiede sempre); [refused] = il pannello ha detto no, con la sua scritta;
     * [allowed] = si può guardare (sì del pannello, nel dubbio, già chiesto da poco, oppure nessun limite): è il momento di dire al
     * pannello che cosa si guarda. Tutti e due arrivano sul thread principale. Senza limite sull'abbonamento non parte nessuna richiesta.
     */
    fun ask(key: String, state: String, title: String, allowed: () -> Unit = {}, refused: (String) -> Unit) {
        if (!Panel.streamLimited()) { allowed(); return }
        val now = mono()
        var joined = false
        val known = synchronized(this) {
            // stesso canale già chiesto (anteprima che diventa schermo intero): si aspetta quella risposta
            val same = listOfNotNull(fly, wait).firstOrNull { key.isNotEmpty() && it.key == key }
            if (same != null) { same.yes.add(allowed); same.told.add(refused); joined = true; false }
            else if (!once.need(key, now)) true
            else {
                // una richiesta ancora in attesa era per un canale già lasciato: resta solo l'ultima
                wait = Req(key, state, title).also { it.yes.add(allowed); it.told.add(refused) }
                false
            }
        }
        if (joined) return
        if (known) { allowed(); return } // il pannello ha già detto sì a questo canale da meno di due minuti
        try { pool.execute { run() } } catch (_: Throwable) { allowed() }
    }

    /** 4.1.29: questa TV ha lasciato il posto: il «sì» avuto prima non vale più. Vero = il pannello la crede ancora in visione ([StreamOnce.forget]) */
    fun forget(): Boolean = synchronized(this) { left++; once.forget() }

    /** 4.1.29: il pannello non ha detto no a un «posso guardare?»: per lui da adesso si sta guardando ([Panel.permesso]) */
    fun segna() { synchronized(this) { once.segna() } }

    /** il pannello ha appena detto no a questa TV: il prossimo canale aspetta la risposta prima di partire ([first]) */
    fun wary(): Boolean = Panel.streamLimited() && synchronized(this) { once.wary(mono()) }

    /**
     * Da chiamare solo se [wary], e mai dal thread principale: chiede adesso e aspetta la risposta, come prima della 4.1.24.
     * null = si può guardare (e per questo canale [ask] non richiede più), altrimenti la scritta del pannello.
     */
    fun first(key: String, state: String, title: String): String? {
        val gen = synchronized(this) { left }
        val no = try { Panel.stream(state, title) } catch (_: Throwable) { null }
        synchronized(this) { if (no != null) once.no(key, mono()) else if (gen == left) once.ok(key, mono()) }
        return no
    }

    /**
     * 4.1.29: la TV rifiutata richiede se il posto si è liberato ([Posto]), senza aprire niente dal fornitore. [then] sul thread principale:
     * il pannello ha risposto davvero? e la scritta del rifiuto (null = si può). Dopo un sì [ask] per questo canale non richiede.
     */
    fun ancora(key: String, state: String, title: String, then: (Boolean, String?) -> Unit) {
        try {
            pool.execute {
                val p = try { Panel.permesso(state, title) } catch (_: Throwable) { Panel.Permesso(null, false) }
                synchronized(this) { if (p.no != null) once.no(key, mono()) else if (p.risposto) once.ok(key, mono()) }
                ui { then(p.risposto, p.no) }
            }
        } catch (_: Throwable) { then(false, null) }
    }

    private fun run() {
        var gen = 0
        val r = synchronized(this) { val x = wait; wait = null; fly = x; gen = left; x } ?: return
        val no = try { Panel.stream(r.state, r.title) } catch (_: Throwable) { null }
        val (yes, told) = synchronized(this) {
            fly = null
            if (no != null) once.no(r.key, mono()) else if (gen == left) once.ok(r.key, mono())
            ArrayList(r.yes) to ArrayList(r.told)
        }
        ui { if (no == null) yes.forEach { try { it() } catch (_: Throwable) {} } else told.forEach { try { it(no) } catch (_: Throwable) {} } }
    }
}
