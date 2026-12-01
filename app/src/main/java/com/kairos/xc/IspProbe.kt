package com.kairos.xc

import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Controllo dell'operatore, cliente per cliente e in silenzio (1 dicembre 2026). Il titolare: «questo voglio che lo facciano tutte
 * in modo preciso ed impeccabile» e «l'avviso solo a me, non al cliente».
 *
 * Quando un canale o un film non parte per un errore di rete, l'app controlla da sola, senza mostrare niente:
 * 1. il dispositivo raggiunge il server della linea? Se sì, non è un blocco: fine;
 * 2. se no, lo chiede al pannello: «tu lo raggiungi?». Se il pannello non risponde (forse manca internet) non si sa: fine;
 * 3. se il pannello lo raggiunge e il dispositivo no, è la rete del cliente che non ci arriva: l'app manda al pannello la
 *    segnalazione «unreach». La prova la tiene il pannello (ricorda di aver appena risposto «lo raggiungo») e avvisa il titolare.
 * Al massimo una volta ogni 5 minuti; non cambia niente di come l'app apre i canali.
 */
object IspProbe {
    const val EVERY_MS = 5 * 60_000L
    const val RECHECK_DELAY_MS = 120_000L
    @Volatile private var lastAt = 0L
    private val rechecks = ConcurrentHashMap.newKeySet<String>()
    private val recheckExecutor = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "kx-isp-recheck").apply { isDaemon = true } }
    private val HTTP = Regex("http \\d{3}")
    private val NET = listOf("connection", "timeout", "timed_out", "timed out", "refused", "reset", "unreachable", "unknownhost", "resolve", "dns", "tls", "ssl", "socket", "network")

    /** un errore di rete, non una risposta del server (404, 403…): solo quelli possono essere un blocco dell'operatore */
    fun looksNetwork(err: String): Boolean {
        val e = err.lowercase()
        return !HTTP.containsMatchIn(e) && NET.any(e::contains)
    }

    fun due(now: Long, last: Long): Boolean = now - last > EVERY_MS

    /** blocco provato: il dispositivo non ci arriva e il pannello sì. panelReach null = non si sa, quindi niente */
    fun blocked(deviceReach: Boolean, panelReach: Boolean?): Boolean = !deviceReach && panelReach == true
    fun recheckBlocked(deviceReach: Boolean, panelReach: Boolean?): Boolean = blocked(deviceReach, panelReach)

    /** http://server.esempio:8080/live/u/p/1.ts → http://server.esempio:8080 */
    fun originOf(url: String): String = try {
        val u = java.net.URI(url.trim())
        val scheme = (u.scheme ?: "").lowercase()
        if ((scheme != "http" && scheme != "https") || u.host.isNullOrEmpty()) "" else scheme + "://" + u.host + (if (u.port > 0) ":" + u.port else "")
    } catch (_: Exception) { "" }

    fun check(url: String, err: String, title: String, id: String, kind: String) {
        val origin = originOf(url)
        val now = System.currentTimeMillis()
        if (origin.isEmpty() || !looksNetwork(err) || !due(now, lastAt)) return
        lastAt = now
        Thread({
            try {
                if (deviceReach(origin)) return@Thread
                if (!blocked(false, Panel.reach(origin))) return@Thread
                report(err, title, id, kind)
                scheduleRecheck(origin, err, title, id, kind)
            } catch (_: Throwable) {}
        }, "kx-isp").start()
    }

    private fun scheduleRecheck(origin: String, err: String, title: String, id: String, kind: String) {
        if (!rechecks.add(origin)) return
        recheckExecutor.schedule({
            try {
                if (deviceReach(origin)) return@schedule
                if (!recheckBlocked(false, Panel.reach(origin))) return@schedule
                report(err, title, id, kind)
            } catch (_: Throwable) {
            } finally {
                rechecks.remove(origin)
            }
        }, RECHECK_DELAY_MS, TimeUnit.MILLISECONDS)
    }

    private fun report(err: String, title: String, id: String, kind: String) {
        Panel.errors(JSONArray().put(JSONObject().put("t", System.currentTimeMillis()).put("problem", "unreach").put("action", "diagnosi")
            .put("outcome", "non risolto").put("err", err.take(80)).put("title", title).put("id", id).put("k", kind).put("engine", "exo")))
    }

    /** Ci si arriva se il collegamento col server si apre (anche se poi il server risponde con un errore o non dice niente).
     *  Non ci si arriva se il nome non si trova, se il collegamento viene rifiutato o se non parte entro 6 secondi: è più tempo
     *  di quello che si dà il pannello, così una linea lenta non passa per un blocco. */
    private fun deviceReach(origin: String): Boolean = try {
        val u = java.net.URI(origin)
        val port = if (u.port > 0) u.port else if (u.scheme == "https") 443 else 80
        val s = java.net.Socket()
        try { s.connect(java.net.InetSocketAddress(u.host, port), 6000); true } finally { try { s.close() } catch (_: Exception) {} }
    } catch (_: Exception) { false }
}
