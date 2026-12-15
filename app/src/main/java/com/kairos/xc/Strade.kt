package com.kairos.xc

import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.net.URLEncoder
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.concurrent.thread

/**
 * «🧭 Prova le strade» (15 dicembre 2026, prova solo sulla TV scelta dal titolare). Il titolare: «perché con la mia applicazione
 * serve il ponte acceso e con MT non serve e si collega senza problemi… dimmi se lo sai realmente oppure no».
 *
 * Dal pannello (comando «strade», una TV alla volta, solo il titolare) arriva l'indirizzo VERO del server della linea, quello che
 * il Ponte sostituisce. L'app prova a raggiungerlo SENZA Ponte, in modi diversi, uno per volta, con piccole richieste:
 *  1. DNS: il nome del server con il DNS dell'operatore e con quello cifrato (si contano gli indirizzi e se coincidono);
 *  2. ingresso (player_api) con il DNS normale e con quello cifrato, presentandosi come sempre;
 *  3. un canale in TS (3 secondi al massimo) con quattro nomi: quello dell'app, VLC, okhttp e un browser;
 *  4. lo stesso canale in HLS; se il server rimanda il video a un altro server, si prova anche quello;
 *  5. la porta sicura 443 (solo l'apertura TLS).
 * Il Ponte resta acceso per la visione: niente cambia per il cliente. Nella risposta solo codici brevi, mai indirizzi, nomi o
 * password: il pannello li traduce in parole (worker.js, stradeText). Logica pura provata in StradeTest.
 */
object Strade {
    const val VLC = "VLC/3.0.20 LibVLC/3.0.20"
    const val OKHTTP = "okhttp/4.12.0"
    const val CHROME = "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    const val CONNECT_MS = 6_000
    const val READ_MS = 5_000
    /** codici di chi non risponde: N nome non risolto, R rifiutato, T nessuna risposta all'apertura, X dati tagliati, - non provato */
    const val NO_DNS = "N"; const val REFUSED = "R"; const val TIMEOUT = "T"; const val CUT = "X"; const val SKIP = "-"

    /** risultato di una richiesta: [code] codice HTTP o una lettera qui sopra, [kb] dati ricevuti, [loc] host del rimando (se diverso) */
    class Hit(val code: String, val kb: Int = 0, val loc: String = "")

    @Volatile private var busy = false

    /** [a] = argomenti del comando: { h: [[id lista, indirizzo vero], …] }. [reply] fuori dal thread principale */
    fun start(a: JSONObject?, reply: (Boolean, String) -> Unit) {
        if (busy) { reply(false, "prova già in corso"); return }
        busy = true
        thread(name = "kx-strade", isDaemon = true) {
            try { reply(true, run(hostsOf(a))) }
            catch (t: Throwable) { reply(false, "prova non riuscita: " + (t.javaClass.simpleName)) }
            finally { busy = false }
        }
    }

    /** id lista → indirizzo vero (solo http/https) */
    fun hostsOf(a: JSONObject?): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        val arr = a?.optJSONArray("h") ?: return out
        for (i in 0 until arr.length()) {
            val x = arr.optJSONArray(i) ?: continue
            val id = x.optString(0); val h = x.optString(1)
            if (id.isNotEmpty() && (h.startsWith("http://") || h.startsWith("https://"))) out[id] = h.trimEnd('/')
        }
        return out
    }

    private fun run(hosts: Map<String, String>): String {
        val pls = K.active().filter { it.isXtream }
        val pl = pls.firstOrNull { hosts.containsKey(it.id) } ?: pls.firstOrNull() ?: return encode(Res(noLine = true))
        val base = hosts[pl.id] ?: pl.host
        val u = URI(base)
        val host = u.host ?: return encode(Res(noLine = true))
        val tls = u.scheme == "https"
        val port = if (u.port > 0) u.port else if (tls) 443 else 80
        val r = Res(orig = hosts.containsKey(pl.id))

        // 1. DNS
        val sys = try { InetAddress.getAllByName(host).toList() } catch (_: Exception) { emptyList() }
        val doh = try { DohResolver.ask(DnsAnswer.queryA(host))?.let { DnsAnswer.parseA(it) }?.takeIf { it.rcode == 0 }?.addrs?.map { InetAddress.getByAddress(host, it) } ?: emptyList() } catch (_: Exception) { emptyList() }
        r.sysN = sys.size; r.dohN = doh.size
        r.same = sys.isNotEmpty() && doh.isNotEmpty() && sys.any { s -> doh.any { it.hostAddress == s.hostAddress } }

        // 2. ingresso
        val api = "/player_api.php?username=${enc(pl.user)}&password=${enc(pl.pass)}"
        val appUa = Remote.streamUa()
        r.apiSys = sys.firstOrNull()?.let { get(it, host, port, tls, api, appUa, 64) } ?: Hit(NO_DNS)
        r.apiDoh = doh.firstOrNull()?.let { get(it, host, port, tls, api, appUa, 64) } ?: Hit(NO_DNS)
        val useDoh = !ok(r.apiSys.code) && ok(r.apiDoh.code)
        r.mode = if (useDoh) "C" else "S"
        val ip = (if (useDoh) doh else sys).firstOrNull() ?: doh.firstOrNull()

        // 3-4. un canale
        val sid = channel(pl.id)
        if (ip != null && sid != null) {
            val ts = "/live/${enc(pl.user)}/${enc(pl.pass)}/$sid.ts"
            r.ts = listOf(appUa, VLC, OKHTTP, CHROME).map { ua -> follow(get(ip, host, port, tls, ts, ua, 512), host, useDoh, ua, r) }
            r.hls = follow(get(ip, host, port, tls, "/live/${enc(pl.user)}/${enc(pl.pass)}/$sid.m3u8", appUa, 64), host, useDoh, appUa, r)
        }
        // 5. porta 443
        r.tls443 = (sys.firstOrNull() ?: doh.firstOrNull())?.let { handshake(it, host) } ?: NO_DNS
        return encode(r)
    }

    /** rimando del server verso un altro host: si prova anche quello (con lo stesso DNS e lo stesso nome) */
    private fun follow(h: Hit, host: String, useDoh: Boolean, ua: String, r: Res): Hit {
        if (h.loc.isEmpty()) return h
        r.redir = true
        return try {
            val u = URI(h.loc); val h2 = u.host ?: return h
            val tls = u.scheme == "https"; val port = if (u.port > 0) u.port else if (tls) 443 else 80
            val ip = (if (useDoh) DohResolver.lookup(h2) else InetAddress.getAllByName(h2).toList()).firstOrNull() ?: return Hit(NO_DNS)
            val path = (u.rawPath ?: "/") + (u.rawQuery?.let { "?$it" } ?: "")
            val h3 = get(ip, h2, port, tls, path, ua, 512)
            if (r.redirHit == null) r.redirHit = h3
            h3
        } catch (_: Exception) { Hit(NO_DNS).also { if (r.redirHit == null) r.redirHit = it } }
    }

    private fun channel(plId: String): String? = try {
        val ids = Db.liveIds(Db.REC, listOf(plId), K.kids, Store.favs("live"), RecentLive.of(Store.recentLive(), listOf(plId)))
            .firstOrNull() ?: Db.liveIds(Db.ALL, listOf(plId), K.kids, Store.favs("live")).firstOrNull()
        ids?.let { Db.one("live", it)?.s("sid")?.takeIf { s -> s.isNotEmpty() } }
    } catch (_: Exception) { null }

    /** una GET a [ip] presentandosi come [host]: codice, KB ricevuti in 3 s (al massimo [maxKb]), host del rimando se diverso */
    fun get(ip: InetAddress, host: String, port: Int, tls: Boolean, path: String, ua: String, maxKb: Int): Hit {
        var s: Socket? = null
        var connected = false
        try {
            s = Socket()
            s.connect(InetSocketAddress(ip, port), CONNECT_MS)
            connected = true
            s.soTimeout = READ_MS
            if (tls) s = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(s, host, port, true).also { (it as SSLSocket).startHandshake() }
            val hostHdr = if ((tls && port == 443) || (!tls && port == 80)) host else "$host:$port"
            s!!.getOutputStream().apply {
                write("GET $path HTTP/1.1\r\nHost: $hostHdr\r\nUser-Agent: $ua\r\nAccept: */*\r\nConnection: close\r\n\r\n".toByteArray())
                flush()
            }
            val inp = s.getInputStream()
            val head = readHead(inp) ?: return Hit(CUT)
            val code = statusOf(head) ?: return Hit(CUT)
            val loc = locationHost(head, host)
            var bytes = 0L
            val t0 = System.currentTimeMillis()
            val buf = ByteArray(16 * 1024)
            while (bytes < maxKb * 1024L && System.currentTimeMillis() - t0 < 3_000) {
                val n = try { inp.read(buf) } catch (_: Exception) { -1 }
                if (n < 0) break
                bytes += n
            }
            return Hit(code, (bytes / 1024).toInt(), loc)
        } catch (t: Throwable) {
            return Hit(classify(t, connected))
        } finally { try { s?.close() } catch (_: Exception) {} }
    }

    /** solo l'apertura TLS sulla 443 con il nome del server: K = riuscita */
    private fun handshake(ip: InetAddress, host: String): String {
        var s: Socket? = null; var connected = false
        return try {
            s = Socket(); s.connect(InetSocketAddress(ip, 443), CONNECT_MS); connected = true; s.soTimeout = READ_MS
            val t = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(s, host, 443, true) as SSLSocket
            s = t; t.startHandshake(); "K"
        } catch (t: Throwable) {
            // certificato non valido per quel nome: la porta risponde lo stesso (per la prova conta che non sia bloccata)
            if (t is javax.net.ssl.SSLPeerUnverifiedException || (t.message ?: "").contains("Trust anchor", true) || (t.message ?: "").contains("certificate", true)) "K" else classify(t, connected)
        } finally { try { s?.close() } catch (_: Exception) {} }
    }

    fun classify(t: Throwable, connected: Boolean): String = when {
        connected -> CUT
        t is ConnectException || (t.message ?: "").contains("refused", true) -> REFUSED
        else -> TIMEOUT
    }

    private fun readHead(inp: InputStream): String? {
        val sb = StringBuilder()
        while (sb.length < 16_384) {
            val c = try { inp.read() } catch (_: Exception) { return null }
            if (c < 0) return if (sb.isEmpty()) null else sb.toString()
            sb.append(c.toChar())
            if (sb.endsWith("\r\n\r\n")) return sb.toString()
        }
        return sb.toString()
    }

    fun statusOf(head: String): String? = Regex("^HTTP/\\d(?:\\.\\d)?\\s+(\\d{3})").find(head)?.groupValues?.get(1)

    /** host del rimando (Location) se il server manda altrove; "" se stesso host o niente rimando */
    fun locationHost(head: String, host: String): String {
        val code = statusOf(head) ?: return ""
        if (!code.startsWith("3")) return ""
        val loc = Regex("(?im)^location:\\s*(\\S+)").find(head)?.groupValues?.get(1) ?: return ""
        if (!loc.startsWith("http://") && !loc.startsWith("https://")) return ""
        return try { if (URI(loc).host.equals(host, true)) "" else loc } catch (_: Exception) { "" }
    }

    fun ok(code: String): Boolean = code.length == 3 && (code[0] == '2' || code[0] == '3')

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    class Res(val noLine: Boolean = false, val orig: Boolean = false) {
        var sysN = 0; var dohN = 0; var same = false
        var apiSys = Hit(SKIP); var apiDoh = Hit(SKIP); var mode = "S"
        var ts: List<Hit> = emptyList(); var hls = Hit(SKIP)
        var redir = false; var redirHit: Hit? = null
        var tls443 = SKIP
    }

    /** risposta per il pannello: solo codici, mai indirizzi (al massimo ~150 caratteri) */
    fun encode(r: Res): String {
        if (r.noLine) return JSONObject().put("v", 1).put("e", "nolinea").toString()
        val hit = { h: Hit -> JSONArray().put(h.code).put(h.kb) }
        return JSONObject()
            .put("v", 1).put("o", if (r.orig) 1 else 0)
            .put("d", JSONArray().put(r.sysN).put(r.dohN).put(if (r.same) 1 else 0))
            .put("a", JSONArray().put(r.apiSys.code).put(r.apiDoh.code))
            .put("m", r.mode)
            .put("t", JSONArray().apply { r.ts.forEach { put(hit(it)) } })
            .put("h", hit(r.hls))
            .put("r", if (r.redir) (r.redirHit?.let { hit(it) } ?: JSONArray().put(SKIP).put(0)) else 0)
            .put("s", r.tls443)
            .toString()
    }
}
