package com.kairos.xc

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.UnknownHostException
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/*
 * DNS cifrato DENTRO l'app (3.5.4, 9 dicembre 2026). Il titolare: «prepara la cosa definitiva per i clienti».
 *
 * Il problema: molti operatori bloccano i server delle linee sul NOME (il loro DNS risponde con un indirizzo finto o non
 * risponde). Fino alla 3.5.2 il DNS cifrato passava da una VPN interna di Android (DnsShieldService), che chiede al cliente il
 * permesso con una finestra. Per non confondere i clienti (1 dicembre) la finestra compariva solo se il nome «non esisteva»:
 * con l'indirizzo finto non compariva mai e la XC restava a girare, mentre MirkoTeam e MaxPlayer andavano.
 *
 * Adesso: un piccolo ponte locale (solo su 127.0.0.1, dentro l'app) a cui passano tutti i collegamenti dell'app
 * (HttpURLConnection: liste, player_api, guida, lettore ExoPlayer, immagini di Glide, aggiornamenti). VLC resta com'era.
 * Il ponte chiede l'indirizzo del server a 1.1.1.1 / 8.8.8.8 / 9.9.9.9 con DNS su HTTPS e si collega lì. L'operatore non vede
 * più il nome e non può cambiarne l'indirizzo. Nessun permesso di Android, nessuna finestra, vale per tutti.
 * - https: il ponte apre solo il tunnel (CONNECT); cifratura e certificati restano tra l'app e il server, come prima.
 * - http: il ponte manda la richiesta al server con «Connection: close» (una richiesta per collegamento: niente risposte
 *   mescolate tra server diversi).
 * - Se i servizi DNS su HTTPS non rispondono, si usa il DNS normale (come prima della 3.5.3): mai peggio di prima.
 * - Il pannello Kairos non passa dal ponte (Http.panelHosts in nonProxyHosts): se qualcosa andasse storto, l'app parla
 *   comunque col pannello e il fornitore può spegnere la voce «DNS cifrato».
 */

/** domanda e risposta DNS in formato binario (RFC 1035), solo record A. Logica pura: DnsInAppTest */
object DnsAnswer {
    private val rnd = SecureRandom()

    /** domanda di tipo A per [host] */
    fun queryA(host: String, id: Int = rnd.nextInt(0x10000)): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(id ushr 8 and 0xFF); o.write(id and 0xFF)
        o.write(0x01); o.write(0x00) // richiesta ricorsiva
        o.write(0); o.write(1); repeat(6) { o.write(0) } // 1 domanda
        for (label in host.trimEnd('.').split('.')) {
            val b = label.toByteArray(Charsets.US_ASCII)
            require(b.size in 1..63) { "nome non valido" }
            o.write(b.size); o.write(b)
        }
        o.write(0)
        o.write(0); o.write(1) // A
        o.write(0); o.write(1) // IN
        return o.toByteArray()
    }

    class Answer(val rcode: Int, val addrs: List<ByteArray>, val ttl: Long)

    /** indirizzi IPv4 della risposta (anche dopo un CNAME), codice della risposta e TTL più basso; null = risposta non leggibile */
    fun parseA(b: ByteArray): Answer? {
        try {
            if (b.size < 12) return null
            val rcode = b[3].toInt() and 0x0F
            val qd = u16(b, 4); val an = u16(b, 6)
            var p = 12
            repeat(qd) { p = skipName(b, p) + 4 }
            val out = ArrayList<ByteArray>()
            var ttl = Long.MAX_VALUE
            repeat(an) {
                p = skipName(b, p)
                if (p + 10 > b.size) return null
                val type = u16(b, p); val t = ((b[p + 4].toLong() and 0xFF) shl 24) or ((b[p + 5].toLong() and 0xFF) shl 16) or
                    ((b[p + 6].toLong() and 0xFF) shl 8) or (b[p + 7].toLong() and 0xFF)
                val len = u16(b, p + 8)
                p += 10
                if (p + len > b.size) return null
                if (type == 1 && len == 4) { out.add(b.copyOfRange(p, p + 4)); ttl = minOf(ttl, t) }
                p += len
            }
            return Answer(rcode, out, if (ttl == Long.MAX_VALUE) 0 else ttl)
        } catch (_: Exception) { return null }
    }

    private fun u16(b: ByteArray, p: Int) = ((b[p].toInt() and 0xFF) shl 8) or (b[p + 1].toInt() and 0xFF)

    private fun skipName(b: ByteArray, start: Int): Int {
        var p = start
        var n = 0
        while (n++ < 128) {
            if (p >= b.size) throw IndexOutOfBoundsException()
            val l = b[p].toInt() and 0xFF
            if (l == 0) return p + 1
            if (l and 0xC0 == 0xC0) return p + 2 // puntatore: il nome finisce qui
            p += l + 1
        }
        throw IllegalStateException("nome troppo lungo")
    }
}

/** indirizzi dei server con DNS su HTTPS, con memoria (TTL della risposta, fra 1 minuto e 1 ora) */
object DohResolver {
    /** chi fa la domanda (sostituibile nei test); di serie [Doh.ask] verso 1.1.1.1 / 8.8.8.8 / 9.9.9.9 */
    @Volatile var ask: (ByteArray) -> ByteArray? = { Doh.ask(it) }
    /** il DNS normale, quando quelli su HTTPS non rispondono */
    @Volatile var system: (String) -> List<InetAddress> = { InetAddress.getAllByName(it).toList() }
    @Volatile var clock: () -> Long = { System.currentTimeMillis() }

    private class Hit(val addrs: List<InetAddress>, val until: Long)
    private val memo = ConcurrentHashMap<String, Hit>()

    /**
     * 3.6.5 (13 dicembre 2026): su alcune reti i tre servizi DNS su HTTPS non rispondono proprio (richieste lasciate cadere):
     * ogni domanda costava 7-15 s prima di passare al DNS normale, e si ripagava a ogni cambio canale e a ogni riapertura
     * (con la scorta di 8 s il canale superava i 20 s dell'«avvio lento»). Ora «non rispondono» si ricorda per [DOWN_MS]: in
     * quei minuti si chiede subito al DNS normale, e la sua risposta si tiene [SYS_MS]. Il riparo resta quello di prima (DNS
     * cifrato → DNS normale) e non si indebolisce: se in quei minuti il DNS normale non trova il nome, si riprova comunque
     * quello cifrato; passati i minuti si riprova da solo; una risposta cifrata buona cancella il ricordo.
     * Due prudenze in più, perché in quei minuti si usa l'indirizzo dato dall'operatore (che può essere quello finto di un
     * blocco): il ricordo parte solo alla seconda domanda di fila senza risposta, fatta almeno [MISS_GAP_MS] dopo la prima
     * (una sola, o più domande nello stesso istante, possono essere il Wi-Fi caduto per un attimo), e se il collegamento a
     * quell'indirizzo non riesce il lettore lo cancella ([forgetDown]): alla riapertura si chiede di nuovo al DNS cifrato.
     */
    const val DOWN_MS = 5 * 60_000L
    const val SYS_MS = 60_000L
    const val MISS_GAP_MS = 5_000L
    @Volatile private var downUntil = 0L
    /** quando è partita la prima domanda, di una serie di fila, a cui nessun servizio cifrato ha risposto (con il DNS normale
     *  che invece rispondeva); 0 = nessuna */
    @Volatile private var missAt = 0L
    private val sysMemo = ConcurrentHashMap<String, Hit>()

    /** il DNS normale, con la sua memoria breve (solo le risposte buone: un nome non trovato non si ricorda) */
    private fun viaSystem(host: String, now: Long): List<InetAddress> {
        sysMemo[host]?.let { if (it.until > now) return it.addrs }
        val list = system(host)
        if (list.isNotEmpty()) {
            sysMemo[host] = Hit(list, now + SYS_MS)
            if (sysMemo.size > 500) sysMemo.keys.firstOrNull()?.let { sysMemo.remove(it) }
        }
        return list
    }

    fun isIp(host: String): Boolean =
        host.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")) || host.contains(':')

    fun lookup(host0: String): List<InetAddress> {
        val host = host0.trim().trimEnd('.').lowercase().removePrefix("[").removeSuffix("]")
        if (host.isEmpty()) throw UnknownHostException("nome vuoto")
        if (isIp(host) || host == "localhost") return InetAddress.getAllByName(host).toList()
        val now = clock()
        memo[host]?.let { if (it.until > now) return it.addrs }
        // 3.6.5: i servizi cifrati non rispondevano poco fa: subito il DNS normale, senza ripagare l'attesa. Se lui non trova il
        // nome, si va avanti e si chiede comunque a quelli cifrati, come prima
        if (now < downUntil) {
            val quick = try { viaSystem(host, now) } catch (_: Exception) { emptyList() }
            if (quick.isNotEmpty()) return quick
        }
        val a = try { ask(DnsAnswer.queryA(host))?.let { DnsAnswer.parseA(it) } } catch (_: Exception) { null }
        if (a == null) {
            // nessuna risposta leggibile da nessuno dei tre. Si ricorda per qualche minuto SOLO se intanto il DNS normale
            // risponde (la rete c'è, sono proprio i servizi cifrati a non arrivare): con la rete caduta del tutto non si
            // ricorda niente, così al ritorno della rete si riparte dal DNS cifrato. E solo alla seconda domanda di fila
            // senza risposta, non nello stesso istante della prima: un attimo di Wi-Fi caduto non deve bastare, perché per
            // 5 minuti si userebbe il DNS dell'operatore
            val list = viaSystem(host, now)
            if (list.isNotEmpty()) {
                val first = missAt
                if (first == 0L) missAt = now
                else if (now - first >= MISS_GAP_MS) downUntil = now + DOWN_MS
            }
            return list
        }
        downUntil = 0L // una risposta cifrata (qualunque) cancella il ricordo
        missAt = 0L
        if (a.rcode == 3) throw UnknownHostException(host) // il nome non esiste davvero (risposta cifrata, non dell'operatore)
        if (a.rcode == 0 && a.addrs.isNotEmpty()) {
            val list = a.addrs.map { InetAddress.getByAddress(host, it) }
            memo[host] = Hit(list, now + a.ttl.coerceIn(60, 3600) * 1000)
            if (memo.size > 500) memo.keys.firstOrNull()?.let { memo.remove(it) }
            return list
        }
        return viaSystem(host, now) // DNS su HTTPS senza IPv4 per questo nome: DNS normale, come prima (risposta tenuta 60 s)
    }

    /**
     * Il collegamento a [host] non è riuscito (lo dice il lettore): se si stava usando il DNS normale perché quelli cifrati non
     * rispondevano, il ricordo si cancella e la risposta tenuta per quel nome si butta: la prossima domanda torna al DNS cifrato.
     * Senza ricordo in corso si butta solo la risposta tenuta 60 s.
     */
    fun forgetDown(host: String) {
        // la serie di domande senza risposta resta segnata: se alla prossima sono ancora muti basta quella per ricordarlo
        // di nuovo (un'attesa sola, non due)
        downUntil = 0L
        sysMemo.remove(host.trim().trimEnd('.').lowercase().removePrefix("[").removeSuffix("]"))
    }

    fun clear() { memo.clear(); sysMemo.clear(); downUntil = 0L; missAt = 0L }
}

/** il ponte locale: richieste http in forma assoluta e tunnel CONNECT per l'https. Solo 127.0.0.1 */
class LocalDnsProxy(
    private val resolve: (String) -> List<InetAddress> = { DohResolver.lookup(it) },
    private val connectMs: Int = 4_000,
    /** il DNS normale del sistema: riparo automatico se gli indirizzi del DNS cifrato non rispondono */
    private val system: (String) -> List<InetAddress> = { InetAddress.getAllByName(it).toList() },
    /** il ponte si è fermato da solo (errore imprevisto): chi lo usa torna al collegamento diretto */
    private val onDead: () -> Unit = {},
) {
    @Volatile private var server: ServerSocket? = null
    private var pool: ExecutorService? = null
    val port: Int get() = server?.localPort ?: 0
    val running: Boolean get() = server?.isClosed == false

    @Synchronized fun start(): Int {
        if (running) return port
        val s = ServerSocket(0, 100, InetAddress.getByName("127.0.0.1"))
        val p = Executors.newCachedThreadPool { r -> Thread(r, "kx-dns").apply { isDaemon = true } }
        server = s; pool = p
        Thread({
            while (!s.isClosed) {
                val c = try { s.accept() } catch (_: Exception) { break }
                try { p.execute { serve(c) } } catch (_: Exception) { close(c) }
            }
            // 9 dicembre 2026, riparo automatico: se il ponte si ferma da solo (non con stop()), l'app torna subito al
            // collegamento diretto invece di restare senza rete
            if (server === s) try { onDead() } catch (_: Throwable) {}
        }, "kx-dns-accept").apply { isDaemon = true }.start()
        return s.localPort
    }

    @Synchronized fun stop() {
        val s = server
        server = null // prima di chiudere: così il filo che accetta sa che è uno stop voluto (nessun onDead)
        try { s?.close() } catch (_: Exception) {}
        pool?.shutdownNow(); pool = null
    }

    private fun serve(client: Socket) {
        var up: Socket? = null
        try {
            client.soTimeout = 30_000
            client.tcpNoDelay = true
            val cin = client.getInputStream()
            val head = readHead(cin) ?: return close(client)
            val text = String(head.first, Charsets.ISO_8859_1)
            val lines = text.split("\r\n")
            val parts = lines[0].split(' ')
            if (parts.size != 3) return close(client)
            val (method, target, version) = parts
            if (method.equals("CONNECT", true)) {
                val hp = HostPort.parse(target, 443) ?: return close(client)
                up = connect(hp) ?: run { reply(client, "502 Bad Gateway"); return close(client) }
                client.getOutputStream().apply { write("HTTP/1.1 200 Connection established\r\n\r\n".toByteArray(Charsets.ISO_8859_1)); flush() }
                if (head.second.isNotEmpty()) up.getOutputStream().write(head.second)
            } else {
                val u = Absolute.parse(target) ?: return close(client)
                up = connect(HostPort(u.host, u.port)) ?: return close(client) // chiusa senza risposta: per chi chiama è «connessione non riuscita»
                val out = StringBuilder("$method ${u.path} $version\r\n")
                var hasHost = false
                for (h in lines.drop(1)) {
                    if (h.isEmpty()) continue
                    val name = h.substringBefore(':').trim().lowercase()
                    if (name in DROP) continue
                    if (name == "host") hasHost = true
                    out.append(h).append("\r\n")
                }
                if (!hasHost) out.append("Host: ").append(u.hostHeader).append("\r\n")
                out.append("Connection: close\r\n\r\n")
                val uo = up.getOutputStream()
                uo.write(out.toString().toByteArray(Charsets.ISO_8859_1))
                if (head.second.isNotEmpty()) uo.write(head.second)
                uo.flush()
            }
            val u2 = up ?: return
            client.soTimeout = 0
            u2.soTimeout = 0
            // verso il server in un'altra attività, verso l'app qui: quando il server chiude si chiude tutto
            val p = pool
            if (p != null) p.execute { pipe(client.getInputStream(), u2.getOutputStream()); close(u2); close(client) } else return
            pipe(u2.getInputStream(), client.getOutputStream())
        } catch (_: Exception) {
        } finally {
            close(up); close(client)
        }
    }

    /**
     * Collegamento al server. 9 dicembre 2026 (il titolare: «fai una cosa risolutiva, non un interruttore da usare a mano»):
     * RIPARO AUTOMATICO. Prima gli indirizzi del DNS cifrato; se nessuno risponde (o il DNS cifrato non sa il nome), si provano
     * da soli quelli del DNS normale, come faceva l'app prima. Così il DNS cifrato non può mai rendere irraggiungibile un server
     * che senza si raggiungerebbe: nel caso peggiore si torna al comportamento di prima, per quel collegamento, senza toccare
     * niente nel pannello.
     */
    private fun connect(hp: HostPort): Socket? {
        val tried = HashSet<String>()
        fun attempt(list: List<InetAddress>): Socket? {
            for (a in list.take(4)) {
                if (!tried.add(a.hostAddress ?: continue)) continue
                val s = Socket()
                try { s.tcpNoDelay = true; s.connect(InetSocketAddress(a, hp.port), connectMs); return s } catch (_: Exception) { close(s) }
            }
            return null
        }
        val cifrato = try { resolve(hp.host) } catch (_: Exception) { emptyList() }
        attempt(cifrato)?.let { return it }
        val normale = try { system(hp.host) } catch (_: Exception) { emptyList() }
        return attempt(normale)
    }

    data class HostPort(val host: String, val port: Int) {
        companion object {
            fun parse(t: String, def: Int): HostPort? {
                val s = t.trim()
                val host: String; val port: Int
                if (s.startsWith("[")) {
                    host = s.substringAfter('[').substringBefore(']')
                    port = s.substringAfter("]:", "").toIntOrNull() ?: def
                } else {
                    host = s.substringBeforeLast(':', s)
                    port = if (s.contains(':')) s.substringAfterLast(':').toIntOrNull() ?: return null else def
                }
                return if (host.isEmpty() || port !in 1..65535) null else HostPort(host, port)
            }
        }
    }

    /** indirizzo http in forma assoluta (come lo manda HttpURLConnection a un proxy) */
    class Absolute(val host: String, val port: Int, val path: String, val hostHeader: String) {
        companion object {
            fun parse(t: String): Absolute? {
                if (!t.startsWith("http://", true)) return null
                val rest = t.substring(7)
                val auth = rest.substringBefore('/').substringBefore('?')
                val path = rest.substring(auth.length).let { if (it.isEmpty()) "/" else if (it.startsWith("?")) "/$it" else it }
                val hp = HostPort.parse(auth.substringAfter('@'), 80) ?: return null
                return Absolute(hp.host, hp.port, path, auth.substringAfter('@'))
            }
        }
    }

    companion object {
        private val DROP = setOf("proxy-connection", "proxy-authorization", "connection", "keep-alive")
        private const val MAX_HEAD = 32 * 1024

        /** testa della richiesta (fino alla riga vuota) e i byte già letti dopo; null = non è una richiesta */
        fun readHead(i: InputStream): Pair<ByteArray, ByteArray>? {
            val buf = ByteArray(MAX_HEAD)
            var n = 0
            while (n < MAX_HEAD) {
                val r = i.read(buf, n, MAX_HEAD - n)
                if (r <= 0) return null
                n += r
                val end = find(buf, n)
                if (end >= 0) return buf.copyOfRange(0, end) to buf.copyOfRange(end + 4, n)
            }
            return null
        }

        private fun find(b: ByteArray, n: Int): Int {
            for (k in 0..n - 4) if (b[k] == 13.toByte() && b[k + 1] == 10.toByte() && b[k + 2] == 13.toByte() && b[k + 3] == 10.toByte()) return k
            return -1
        }

        fun pipe(i: InputStream, o: OutputStream) {
            val b = ByteArray(32 * 1024)
            try { while (true) { val r = i.read(b); if (r < 0) break; if (r > 0) { o.write(b, 0, r); o.flush() } } } catch (_: Exception) {}
        }

        private fun reply(s: Socket, status: String) {
            try { s.getOutputStream().apply { write("HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1)); flush() } } catch (_: Exception) {}
        }

        private fun close(s: Socket?) { try { s?.close() } catch (_: Exception) {} }
    }
}

/** acceso e spento dal DNS cifrato (DnsShield.sync): imposta il proxy di sistema dell'app verso il ponte locale */
object DnsInApp {
    private var proxy: LocalDnsProxy? = null
    val port: Int get() = proxy?.takeIf { it.running }?.port ?: 0
    val on: Boolean get() = port > 0

    /** proxy per HttpURLConnection (lettore ExoPlayer, liste, guida, immagini); [skip] = nomi che non passano dal ponte (il
     *  pannello). VLC NON passa dal ponte (3.5.4): resta com'era, finché non è provato su una TV */
    @Synchronized fun start(skip: List<String>): Boolean {
        return try {
            val p = proxy ?: LocalDnsProxy(onDead = { stop() }).also { proxy = it }
            val port = p.start()
            System.setProperty("http.proxyHost", "127.0.0.1"); System.setProperty("http.proxyPort", port.toString())
            System.setProperty("https.proxyHost", "127.0.0.1"); System.setProperty("https.proxyPort", port.toString())
            // Android legge «http.nonProxyHosts» per l'http e «https.nonProxyHosts» per l'https: servono tutti e due
            val np = nonProxy(skip)
            System.setProperty("http.nonProxyHosts", np); System.setProperty("https.nonProxyHosts", np)
            true
        } catch (_: Throwable) { stop(); false }
    }

    @Synchronized fun stop() {
        for (k in listOf("http.proxyHost", "http.proxyPort", "https.proxyHost", "https.proxyPort", "http.nonProxyHosts", "https.nonProxyHosts")) System.clearProperty(k)
        proxy?.stop(); proxy = null
        DohResolver.clear()
    }

    /** «localhost|127.*|pannello|*.pannello» (formato di http.nonProxyHosts) */
    fun nonProxy(skip: List<String>): String =
        (listOf("localhost", "127.*", "[::1]") + skip.filter { it.isNotBlank() }.flatMap { listOf(it, "*.$it") }).distinct().joinToString("|")
}
