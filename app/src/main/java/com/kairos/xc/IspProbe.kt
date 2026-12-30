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
 *
 * 4.1.31 (30 dicembre 2026), due cose:
 * - si bussa alla stessa porta da cui passa il canale: se per quel server l'app usa già il DNS cifrato ([SmartDns]) si prova quell'indirizzo, non
 *   quello dell'operatore (prima il blocco già aggirato poteva sembrare ancora lì). E se all'indirizzo dell'operatore non risponde nessuno si prova
 *   quello del DNS cifrato: se va, non è un blocco totale, e il canale si riapre da lì;
 * - [bypassed]: l'app ha aggirato un indirizzo finto. Il cliente guarda e non è un errore, ma il titolare vuole saperlo subito («segnalarmeli»): va al
 *   pannello come notizia, due volte a due minuti l'una dall'altra perché una sola può essere un caso.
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
                val why = road(origin) ?: return@Thread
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
                val why = road(origin) ?: return@schedule
                if (!recheckBlocked(false, Panel.reach(origin))) return@schedule
                report(err, title, id, kind, why, twinToProbe(origin)?.let { probe(it) })
            } catch (_: Throwable) {
            } finally {
                rechecks.remove(origin)
            }
        }, RECHECK_DELAY_MS, TimeUnit.MILLISECONDS)
    }

    /** il motivo per cui da qui non si arriva al server per nessuna strada dell'app; null = si arriva (o ci si arriverà dal DNS cifrato) */
    internal fun road(origin: String, ask: (String, java.net.InetAddress?) -> String = { o, a -> probe(o, a) }): String? {
        val host = hostOf(origin)
        if (SmartDns.needsDoh(host)) {
            val a = SmartDns.sure(host)?.firstOrNull() ?: return ask(origin, null).takeIf { !IspWhy.reach(it) }
            val why = ask(origin, a)
            if (IspWhy.reach(why)) return null
            if (SmartDns.faked(host) && IspWhy.reach(ask(origin, null))) return null // l'altro invece risponde: non è un blocco
            return why
        }
        val why = ask(origin, null)
        // risponde, ma è la pagina dell'operatore: e all'indirizzo vero da qui non si arriva
        if (IspWhy.reach(why)) return if (!SmartDns.walled(host)) null else SmartDns.other(host)?.firstOrNull()?.let { ask(origin, it) }?.takeIf { !IspWhy.reach(it) }
        if (Regole.l(Reg.DNS_FAKE) == 0L) return why
        val other = SmartDns.other(host)?.firstOrNull() ?: return why
        if (!IspWhy.reach(ask(origin, other))) return why
        SmartDns.mark(host) // dal DNS cifrato si arriva: la prossima apertura passa di lì, da sola
        return null
    }
    private fun hostOf(origin: String): String = try { java.net.URI(origin).host.orEmpty() } catch (_: Exception) { "" }

    /** ogni quanto, al massimo, si guarda lo stesso server ([look]) */
    const val LOOK_EVERY_MS = 2 * 60_000L
    private const val LOOK_NET_MS = 3_000
    private val looked = ConcurrentHashMap<String, Long>()
    /**
     * VLC fa la rete da sé e non dice perché un canale non parte. Quando non va, una domanda piccola allo stesso server dalla strada delle liste
     * ([Http] e [TrueWay]) dice se l'operatore lo blocca: lì si riconosce, si prova l'indirizzo vero e lo si dice al pannello. Non è un canale: il posto
     * sulla linea non si occupa. Vero = la strada per quel server è cambiata, e vale la pena riaprire. Non dal filo della schermata
     */
    fun look(url: String, now: Long = System.currentTimeMillis(), ask: (String) -> Unit = { Http.text(it, connectMs = LOOK_NET_MS, readMs = LOOK_NET_MS) }): Boolean {
        val origin = originOf(url); val host = hostOf(origin)
        if (host.isEmpty() || Regole.l(Reg.DNS_FAKE) == 0L || Vpns.gateClosed() || now - (looked[host] ?: 0L) in 0 until LOOK_EVERY_MS) return false
        looked[host] = now; if (looked.size > 100) looked.clear()
        val era = SmartDns.faked(host)
        try { ask(apiOf(origin)) } catch (_: Throwable) {}
        return SmartDns.faked(host) != era
    }
    /** la richiesta più piccola che quel server conosce: la linea, se è di una lista con utente e password; se no la pagina iniziale */
    private fun apiOf(origin: String): String {
        val x = try { K.active().firstOrNull { p -> Portals.cands(p).any { originOf(it) == origin } }?.xt } catch (_: Throwable) { null } ?: return "$origin/"
        return "$origin/player_api.php?username=${Playlist.enc(x.second)}&password=${Playlist.enc(x.third)}"
    }

    /** l'azione scritta al pannello quando l'app ha aggirato un indirizzo finto */
    const val BYPASS = "indirizzo finto aggirato"
    private val told = ConcurrentHashMap<String, Long>()
    /** [host] si è aperto all'indirizzo vero dopo che a quello dell'operatore non andava ([how]). Il nome del server non parte: solo che è successo */
    fun bypassed(host: String, how: String) {
        val now = System.currentTimeMillis()
        if (host.isEmpty() || now - (told[host] ?: 0L) < SmartDns.FAKE_MS) return
        told[host] = now
        net { tellBypass(how) }
        recheckExecutor.schedule({
            try { if (!Vpns.gateClosed() && stillFake(host, how)) tellBypass(how) } catch (_: Throwable) {}
        }, RECHECK_DELAY_MS, TimeUnit.MILLISECONDS)
    }
    /** due minuti dopo l'operatore risponde ancora con l'indirizzo finto? Allora non era un caso. Se non c'era una pagina ma solo silenzio può essere
     *  anche un server con più indirizzi e uno spento per un momento: è una prova solo se a quell'indirizzo non risponde ancora nessuno */
    internal fun stillFake(host: String, how: String, origins: () -> List<String> = { lineOrigins(host) }, ask: (String) -> String = { probe(it) }): Boolean = when {
        how == IspWhy.DNS -> true
        !SmartDns.faked(host) || SmartDns.other(host) == null -> false
        how == SmartDns.PAGE -> true
        else -> origins().firstOrNull()?.let { !IspWhy.reach(ask(it)) } ?: false
    }
    private fun lineOrigins(host: String): List<String> = try { K.active().flatMap { Portals.cands(it) }.filter { hostOf(it).equals(host, true) }.map { originOf(it) }.filter { it.isNotEmpty() } } catch (_: Throwable) { emptyList() }
    /** [host] è il server di una delle liste di questa TV? */
    fun lineHost(host: String): Boolean = try { K.active().any { p -> Portals.cands(p).any { hostOf(it).equals(host, true) } } } catch (_: Throwable) { false }
    private fun tellBypass(how: String) = Panel.errors(JSONArray().put(JSONObject().put("t", System.currentTimeMillis()).put("problem", "info")
        .put("action", BYPASS).put("outcome", "risolto").put("err", how).put("title", "").put("id", "").put("k", "").put("engine", "exo")))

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
    internal fun probe(origin: String, at: java.net.InetAddress? = null): String {
        var connected = false
        var s: java.net.Socket? = null
        try {
            val u = java.net.URI(origin)
            val https = u.scheme.equals("https", true)
            val host = u.host ?: return IspWhy.DNS
            val port = if (u.port > 0) u.port else if (https) 443 else 80
            val raw = java.net.Socket()
            s = raw
            raw.connect(if (at != null) java.net.InetSocketAddress(at, port) else java.net.InetSocketAddress(host, port), CONNECT_MS)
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
