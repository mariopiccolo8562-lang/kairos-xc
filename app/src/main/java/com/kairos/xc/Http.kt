package com.kairos.xc

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * HTTP minimale con HttpURLConnection: nessuna libreria, gzip. Il nome dell'app ([UA_PANEL]) va solo al pannello: verso liste,
 * guide e speed test l'app si presenta come un browser qualunque ([UA], o il nome «o.ua» scelto dal pannello: Remote.streamUa).
 *
 * Rete (3.5.0, 6 dicembre 2026 sera, vedi [NetPolicy]):
 * - pannello, aggiornamenti, rekey ([open] con `strict = true`, o con il nome [UA_PANEL]): solo https, redirect verso http rifiutati;
 * - server delle linee, modalità «auto» (di serie): un `http://` va al gemello https se la prova lo ha trovato valido ([HttpsMemo]),
 *   altrimenti resta http; i redirect da https a http si seguono (bilanciatori dei fornitori in http, come nelle altre app);
 * - server delle linee, «solo https» (campo `httpsOnly` del pannello): un http si rifiuta con [NetPolicy.CLEAR_MSG], redirect
 *   verso http rifiutati.
 */
object Http {
    /** nome anonimo, per tutto ciò che non è il pannello */
    val UA: String by lazy { Ua.generic(Build.VERSION.RELEASE ?: "", Build.MODEL ?: "") }
    /** nome con l'identità dell'app: SOLO per il pannello (in https), che riconosce l'app da «KairosXC/» */
    val UA_PANEL: String by lazy { Ua.panel(Build.VERSION.RELEASE ?: "", Build.MODEL ?: "", BuildConfig.VERSION_NAME) }

    /** connessione corta per la prima prova https di un server: chi non ha la 443 non fa aspettare */
    private const val PROBE_CONNECT_MS = 4_000

    /** esiti delle prove https dei server delle linee (24 h valido, 6 h no), salvati in Store */
    private val book by lazy { HttpsMemo.Book(Store::httpsMemo, Store::setHttpsMemo) }
    /** server con una prova in sottofondo già partita (una sola alla volta per server) */
    private val probing: MutableSet<String> = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>()) // newKeySet solo da Android 7

    class Resp(val code: Int, val text: String)

    /**
     * Indirizzo da dare a lettori (ExoPlayer, VLC) e immagini per un server delle linee: in «auto» il gemello https se la prova
     * lo ha trovato valido, altrimenti com'è. Solo memoria (va bene anche sul thread principale): se non si sa ancora, la prova
     * parte in sottofondo e intanto l'indirizzo resta quello del pannello.
     */
    fun lineUrl(url: String): String {
        if (NetPolicy.httpsOnly || !NetPolicy.isClear(url)) return url
        val v = book.get(url)
        if (v == null) probeLater(url)
        return NetPolicy.pick(url, v)
    }

    /** [url] (http, nella forma del pannello) in questo momento va in https per la memoria della prova */
    fun httpsUsed(url: String): Boolean = !NetPolicy.httpsOnly && NetPolicy.isClear(url) && book.get(url) == true

    /** l'https del server di [url] si è rotto (es. nel lettore): per 6 ore si usa l'http del pannello */
    fun httpsKo(url: String) = book.put(url, false)

    private fun probeLater(url: String) {
        val k = NetPolicy.httpsKey(url)
        if (k.isEmpty() || !probing.add(k)) return
        bg { try { probe(url)?.let { book.put(url, it) } } finally { probing.remove(k) } }
    }

    /**
     * Prova https della radice del server di [url] (per lettori e immagini, che non passano da [open]): certificato verificato dal
     * sistema (nessuna eccezione al controllo), connessione corta, nessun redirect seguito. null = non si sa (nome non trovato).
     */
    private fun probe(url: String): Boolean? {
        var c: HttpURLConnection? = null
        return try {
            c = URL(NetPolicy.httpsKey(url) + "/").openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = PROBE_CONNECT_MS
            c.readTimeout = PROBE_CONNECT_MS
            c.useCaches = false
            c.setRequestProperty("User-Agent", Remote.streamUa())
            val code = c.responseCode
            val body = if (code == 400) try { (c.errorStream ?: ByteArrayInputStream(ByteArray(0))).bufferedReader().use { it.readText().take(2_000) } } catch (_: Exception) { "" } else ""
            NetPolicy.httpsAnswer(code, first = true, body = body)
        } catch (e: Exception) {
            NetPolicy.httpsError(e)
        } finally {
            try { c?.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * [ua] = nome con cui presentarsi: di serie quello scelto dal pannello per le linee («o.ua») o quello anonimo; il pannello passa
     * [UA_PANEL]. [strict] = pannello, aggiornamenti, rekey: solo https, MAI http (vale anche con [UA_PANEL]).
     */
    fun open(url: String, method: String = "GET", body: String? = null, connectMs: Int = 15_000, readMs: Int = 30_000, ua: String? = null, strict: Boolean = false): HttpURLConnection {
        val panel = strict || ua == UA_PANEL
        val clearOk = NetPolicy.clearOk(panel)
        if (NetPolicy.isClear(url) && !clearOk) throw java.net.UnknownServiceException(if (panel) "Pannello e aggiornamenti solo in https: indirizzo in chiaro rifiutato." else NetPolicy.CLEAR_MSG)
        // «auto»: server delle linee in http → il gemello https se lo ha valido. Alla prima volta (esito non ricordato) la richiesta
        // vera fa da prova, con la connessione corta; se l'https non va si ricorda «no» per 6 ore e si va in http, come le altre app
        if (clearOk && NetPolicy.isClear(url) && body == null && method == "GET") {
            val known = book.get(url)
            if (known != false) {
                val first = known == null
                try {
                    val c = connect(NetPolicy.upgrade(url), method, null, if (first) minOf(connectMs, PROBE_CONNECT_MS) else connectMs, readMs, ua, clearOk)
                    if (!first || (NetPolicy.httpsAnswer(c.responseCode, first = true) && !NetPolicy.wrongPage(url, c.contentType))) { if (first) book.put(url, true); return c }
                    c.disconnect()
                    book.put(url, false)
                } catch (e: Exception) {
                    NetPolicy.httpsError(e)?.let { book.put(url, it) } // nome non trovato: niente da ricordare, l'http dirà lo stesso
                }
            }
        }
        return connect(url, method, body, connectMs, readMs, ua, clearOk)
    }

    private fun connect(url: String, method: String, body: String?, connectMs: Int, readMs: Int, ua: String?, clearOk: Boolean): HttpURLConnection {
        var target = URL(url)
        var hops = 0
        val agent = ua ?: Remote.streamUa()
        while (true) {
            val c = target.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = connectMs
            c.readTimeout = readMs
            c.useCaches = false
            c.setRequestProperty("User-Agent", agent)
            c.setRequestProperty("Accept-Encoding", "gzip")
            c.requestMethod = method
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            if (body == null && code in 300..399 && hops < 6) {
                val loc = c.getHeaderField("Location")
                if (loc != null) {
                    val next = URL(target, loc)
                    // da https a http si scende solo verso i server delle linee in «auto»; pannello, aggiornamenti e «solo https» mai
                    if (!NetPolicy.redirectOk(target.toString(), next.toString(), clearOk)) { c.disconnect(); throw java.net.UnknownServiceException("Il server rimanda a un indirizzo in chiaro (http): rifiutato. " + NetPolicy.CLEAR_MSG) }
                    c.disconnect()
                    target = next
                    hops++
                    continue
                }
            }
            return c
        }
    }

    fun stream(c: HttpURLConnection): InputStream {
        // il nome del server non si trova: può essere il DNS dell'operatore (vedi DnsAsk). Lo si annota e l'errore resta quello di prima
        val code = try { c.responseCode } catch (e: java.net.UnknownHostException) { DnsShield.noteFail(c.url?.host ?: ""); throw e }
        val raw: InputStream = if (code >= 400) (c.errorStream ?: ByteArrayInputStream(ByteArray(0))) else c.inputStream
        return if ("gzip".equals(c.contentEncoding, ignoreCase = true)) GZIPInputStream(raw, 32 * 1024) else raw
    }

    fun text(url: String, method: String = "GET", body: String? = null, connectMs: Int = 15_000, readMs: Int = 30_000, ua: String? = null, strict: Boolean = false): Resp {
        val c = open(url, method, body, connectMs, readMs, ua, strict)
        try {
            val t = stream(c).bufferedReader(Charsets.UTF_8).use { it.readText() }
            return Resp(c.responseCode, t)
        } finally {
            c.disconnect()
        }
    }
}

/** rete del dispositivo; la qualità della linea imparata dalla visione è in [Line] (Adaptive.kt) */
object Net {
    /* 2 dicembre 2026: dalla schermata (thread principale) si risponde con l'ultimo valore letto e si rilegge in sottofondo:
       su alcune TV Android ci mette secondi a rispondere e la schermata restava ferma («Bloccata 8s … IConnectivityManager») */
    @Volatile private var lastType = ""
    @Volatile private var lastRssi = 0
    private val reading = java.util.concurrent.atomic.AtomicBoolean(false)
    private fun main() = android.os.Looper.myLooper() == android.os.Looper.getMainLooper()
    private fun refresh() { if (reading.compareAndSet(false, true)) bg { try { lastType = readType(); lastRssi = readRssi() } finally { reading.set(false) } } }
    fun type(): String = if (main()) { refresh(); lastType } else readType().also { lastType = it }
    fun rssi(): Int = if (main()) { refresh(); lastRssi } else readRssi().also { lastRssi = it }

    /** potenza del Wi-Fi (dBm) per la diagnostica del pannello; 0 se non si sa */
    @Suppress("DEPRECATION")
    private fun readRssi(): Int = try {
        val wm = App.I.applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager
        val r = wm.connectionInfo?.rssi ?: 0
        if (r in -120..-1) r else 0
    } catch (_: Exception) { 0 }

    @Suppress("DEPRECATION")
    private fun readType(): String = try {
        val cm = App.I.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val n = cm.activeNetworkInfo
        when {
            n == null || !n.isConnected -> "none"
            n.type == ConnectivityManager.TYPE_WIFI -> "wifi"
            n.type == ConnectivityManager.TYPE_ETHERNET -> "eth"
            n.type == ConnectivityManager.TYPE_MOBILE -> "mobile"
            else -> ""
        }
    } catch (_: Exception) { "" }
}
