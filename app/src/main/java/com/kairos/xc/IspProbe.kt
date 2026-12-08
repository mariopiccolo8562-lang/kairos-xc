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
 *
 * 6 dicembre 2026: «raggiungere» non è più solo aprire la connessione (un DPI la lascia aprire e taglia i dati): dopo il TCP connect
 * si manda una GET breve e si aspetta il primo byte. Il motivo ([IspWhy]: nome non risolto, rifiutato, timeout, dati tagliati) va
 * nella segnalazione (campo «why», e dentro «err»); se il server è http:8080 si prova anche la 443 dello stesso host («p443»):
 * così si distingue la porta chiusa dall'IP bloccato. Campi nuovi, facoltativi: i pannelli vecchi li ignorano.
 */
object IspProbe {
    const val EVERY_MS = 5 * 60_000L
    const val RECHECK_DELAY_MS = 120_000L
    const val CONNECT_MS = 6_000
    const val READ_MS = 5_000
    @Volatile private var lastAt = 0L
    private val rechecks = ConcurrentHashMap.newKeySet<String>()
    private val recheckExecutor = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "kx-isp-recheck").apply { isDaemon = true } }
    private val HTTP = Regex("http \\d{3}")
    private val NET = listOf("connection", "timeout", "timed_out", "timed out", "refused", "reset", "unreachable", "unknownhost", "resolve", "dns", "tls", "ssl", "socket", "network", FixLadder.SLOW_START)

    /** un errore di rete, non una risposta del server (404, 403…): solo quelli possono essere un blocco dell'operatore.
     *  Anche «avvio lento» (canale che non parte): il controllo poi decide da solo se il server si raggiunge */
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

    /** la 443 dello stesso host, da provare quando il server è http:8080 (porta chiusa o IP bloccato?); null negli altri casi */
    fun twinToProbe(origin: String): String? = try {
        val u = java.net.URI(origin)
        if (u.scheme.equals("http", true) && u.port == 8080) PortalCands.httpsTwin(origin) else null
    } catch (_: Exception) { null }

    fun check(url: String, err: String, title: String, id: String, kind: String) {
        if (Vpns.gateClosed()) return // VPN rigida non su: la sonda verso il server della linea uscirebbe fuori dal tunnel
        val origin = originOf(url)
        val now = System.currentTimeMillis()
        if (origin.isEmpty() || !looksNetwork(err) || !due(now, lastAt)) return
        lastAt = now
        Thread({
            try {
                val why = probe(origin)
                if (IspWhy.reach(why)) return@Thread
                if (!blocked(false, Panel.reach(origin))) return@Thread
                val p443 = twinToProbe(origin)?.let { probe(it) }
                report(err, title, id, kind, why, p443)
                scheduleRecheck(origin, err, title, id, kind)
            } catch (_: Throwable) {}
        }, "kx-isp").start()
    }

    private fun scheduleRecheck(origin: String, err: String, title: String, id: String, kind: String) {
        if (!rechecks.add(origin)) return
        recheckExecutor.schedule({
            try {
                val why = probe(origin)
                if (IspWhy.reach(why)) return@schedule
                if (!recheckBlocked(false, Panel.reach(origin))) return@schedule
                report(err, title, id, kind, why, twinToProbe(origin)?.let { probe(it) })
            } catch (_: Throwable) {
            } finally {
                rechecks.remove(origin)
            }
        }, RECHECK_DELAY_MS, TimeUnit.MILLISECONDS)
    }

    private fun report(err: String, title: String, id: String, kind: String, why: String, p443: String?) {
        val o = JSONObject().put("t", System.currentTimeMillis()).put("problem", "unreach").put("action", "diagnosi")
            .put("outcome", "non risolto").put("err", (err.take(60) + " · " + why).take(80)).put("title", title).put("id", id).put("k", kind).put("engine", "exo")
            .put("why", why)
        if (p443 != null) o.put("p443", p443)
        Panel.errors(JSONArray().put(o))
    }

    /**
     * Ci si arriva ([IspWhy.OK]) se il collegamento col server si apre E il server risponde qualcosa a una GET breve (anche un
     * errore HTTP va bene: è lui che parla). Altrimenti il motivo: nome non risolto, rifiutato, nessuna risposta entro 6 s
     * all'apertura (più tempo di quello che si dà il pannello, così una linea lenta non passa per un blocco), oppure connessione
     * aperta ma dati tagliati (TLS interrotto, chiusura o silenzio di 5 s dopo la richiesta).
     */
    internal fun probe(origin: String): String {
        var connected = false
        var s: java.net.Socket? = null
        try {
            val u = java.net.URI(origin)
            val https = u.scheme.equals("https", true)
            val host = u.host ?: return IspWhy.DNS
            val port = if (u.port > 0) u.port else if (https) 443 else 80
            val raw = java.net.Socket()
            s = raw
            raw.connect(java.net.InetSocketAddress(host, port), CONNECT_MS)
            connected = true
            raw.soTimeout = READ_MS
            val io: java.net.Socket = if (https) {
                val f = javax.net.ssl.SSLSocketFactory.getDefault() as javax.net.ssl.SSLSocketFactory
                val ssl = f.createSocket(raw, host, port, true) as javax.net.ssl.SSLSocket
                s = ssl
                ssl.soTimeout = READ_MS
                ssl.startHandshake()
                // 3.5.2: il certificato deve essere intestato a QUESTO server (prima si controllava solo la catena): un certificato
                // di un altro nome è un errore TLS, come per Http
                if (!javax.net.ssl.HttpsURLConnection.getDefaultHostnameVerifier().verify(host, ssl.session))
                    throw javax.net.ssl.SSLPeerUnverifiedException("certificato di un altro nome")
                ssl
            } else raw
            val req = "GET / HTTP/1.0\r\nHost: $host\r\nUser-Agent: ${Remote.streamUa()}\r\nConnection: close\r\n\r\n"
            io.getOutputStream().write(req.toByteArray(Charsets.ISO_8859_1))
            io.getOutputStream().flush()
            return if (io.getInputStream().read() >= 0) IspWhy.OK else IspWhy.CUT
        } catch (t: Throwable) {
            return IspWhy.classify(t, connected)
        } finally {
            try { s?.close() } catch (_: Exception) {}
        }
    }
}
