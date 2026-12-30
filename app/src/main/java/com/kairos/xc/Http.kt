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

    /** connessione corta per la prima prova https di un server: chi non ha la 443 non fa aspettare (la lettura corta solo nelle
     *  prove della radice, [probe]: in [open] la connessione restituita serve a leggere il corpo, guida e liste comprese) */
    private const val PROBE_CONNECT_MS = 4_000

    /** esiti delle prove https dei server delle linee (24 h valido, 6 h no), salvati in Store */
    private val book by lazy { HttpsMemo.Book(Store::httpsMemo, Store::setHttpsMemo) }
    /**
     * 3.5.2: le prove della radice hanno un esecutore LORO (2 thread, in sottofondo): prima andavano sul pool App.io da 3 thread,
     * che serve anche liste e guida, e con tanti server lenti a rispondere sulla 443 lo tenevano occupato fino a 8 s per prova.
     * Due thread fissi che si chiudono da soli dopo 30 s senza lavoro: con «core 0» e coda senza limite il secondo non nasceva mai.
     */
    private val probePool: java.util.concurrent.ExecutorService by lazy {
        java.util.concurrent.ThreadPoolExecutor(2, 2, 30L, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.LinkedBlockingQueue()) { r ->
            Thread(r, "kx-https").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
        }.apply { allowCoreThreadTimeOut(true) }
    }
    /** server con una prova in sottofondo già partita (una sola alla volta per server) */
    private val probing: MutableSet<String> = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>()) // newKeySet solo da Android 7

    class Resp(val code: Int, val text: String)

    /**
     * Indirizzo da dare a lettori (ExoPlayer, VLC) e immagini per un server delle linee: in «auto» il gemello https se la prova
     * lo ha trovato valido (anche se l'esito è scaduto: si resta in https finché una prova nuova non dice «no»), altrimenti com'è.
     * Solo memoria (va bene anche sul thread principale): se non si sa ancora, la prova parte in sottofondo e intanto l'indirizzo
     * resta quello del pannello.
     */
    /** «Collegamento ai server delle linee» (voce «net.scheme» del pannello, 14 dicembre 2026): di serie «http», l'indirizzo
     *  del pannello com'è. Solo con «auto» l'app prova da sola l'https dei server (il comportamento della 3.5-3.6.6) */
    fun autoHttps(): Boolean = try { Remote.rc().optString("net.scheme", "http") == "auto" } catch (_: Throwable) { false }

    fun lineUrl(url: String): String {
        if (NetPolicy.httpsOnly || !NetPolicy.isClear(url) || !autoHttps()) return url
        if (book.get(url) == null) probeLater(url)
        return NetPolicy.pick(url, book.line(url))
    }

    /** [url] (http, nella forma del pannello) in questo momento va in https per la memoria della prova (vedi [lineUrl]) */
    fun httpsUsed(url: String): Boolean = autoHttps() && !NetPolicy.httpsOnly && NetPolicy.isClear(url) && book.line(url) == true

    /**
     * Il flusso https di [url] non è partito (lettori): per 90 s il server va nell'http del pannello SENZA ricordare niente. Se lo
     * stesso flusso parte in http, il lettore chiama [clearWorked] e solo allora l'https si ricorda «no» per 6 ore: un canale spento
     * dal fornitore (404 anche in http) non spegne l'https di tutto il server.
     */
    fun tryClear(url: String) = book.tryClear(url)

    /** [url] è partito (lettori, a ogni avvio riuscito): vedi [tryClear]. true = l'https del server si ricorda «no» */
    fun clearWorked(url: String): Boolean = NetPolicy.isClear(url) && book.clearWorked(url)

    private fun probeLater(url: String) {
        // VPN rigida non su: nessuna prova fuori dal tunnel (come IspProbe e le immagini, vedi Vpns.gateClosed)
        if (try { Vpns.gateClosed() } catch (_: Throwable) { true }) return
        // una prova della radice senza esito non si ripete prima di 30 minuti (nomi morti, porte chiuse: tanti loghi, una prova)
        if (!book.rootDue(url)) return
        val k = NetPolicy.httpsKey(url)
        if (k.isEmpty() || !probing.add(k)) return
        book.rootTried(url)
        try {
            probePool.execute { try { probe(url)?.let { book.putIfUnknown(url, it) } } catch (_: Throwable) {} finally { probing.remove(k) } }
        } catch (_: Throwable) { probing.remove(k) }
    }

    /**
     * Prova https della radice del server di [url] (per lettori e immagini, che non passano da [open]): certificato verificato dal
     * sistema (nessuna eccezione al controllo), connessione corta, nessun redirect seguito. Più stretta della prova vera di [open]
     * (vedi [NetPolicy.rootAnswer] / [NetPolicy.rootError]); null = non si sa. L'esito si scrive solo se non c'è già quello vero.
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
            NetPolicy.rootAnswer(code, c.contentType, body)
        } catch (e: Exception) {
            NetPolicy.rootError(e)
        } finally {
            try { c?.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * [ua] = nome con cui presentarsi: di serie quello scelto dal pannello per le linee («o.ua») o quello anonimo; il pannello passa
     * [UA_PANEL]. [strict] = pannello, aggiornamenti, rekey: solo https, MAI http (vale anche con [UA_PANEL]).
     * 4.1.24, [seen]: riceve ogni collegamento appena creato, prima che parta: chi vuole poterlo lasciare a metà da un altro thread
     * (disconnect) lo tiene da lì, anche mentre si sta ancora collegando o aspetta la risposta; se lancia, la richiesta non parte.
     */
    fun open(url: String, method: String = "GET", body: String? = null, connectMs: Int = 15_000, readMs: Int = 30_000, ua: String? = null, strict: Boolean = false,
             seen: ((HttpURLConnection) -> Unit)? = null): HttpURLConnection {
        val panel = strict || ua == UA_PANEL
        val clearOk = NetPolicy.clearOk(panel)
        if (NetPolicy.isClear(url) && !clearOk && !url.startsWith("http://10.0.2.2:")) throw java.net.UnknownServiceException(if (panel) "Pannello e aggiornamenti solo in https: indirizzo in chiaro rifiutato." else NetPolicy.CLEAR_MSG)
        // «auto»: server delle linee in http → il gemello https se lo ha valido. Alla prima volta (esito non ricordato) la richiesta
        // vera fa da prova, con la connessione corta; se l'https non va si va in http, come le altre app
        if (clearOk && NetPolicy.isClear(url) && body == null && method == "GET" && autoHttps()) {
            val known = book.get(url)
            // 3.5.2: esito non ancora noto e prima prova già caduta per lettura scaduta da poco: subito l'http (Book.firstDue)
            if (known == true || (known == null && book.firstDue(url))) {
                val first = known == null
                val probeRead = NetPolicy.firstReadMs(first, readMs)
                var c: HttpURLConnection? = null
                var tls = false // l'https non ha risposto per niente (TLS, certificato, porta chiusa, connessione scaduta)
                var t0 = 0L
                var reopen = false // prima prova https buona da rifare col tempo di lettura pieno (vedi sotto)
                try {
                    // 3.5.2 (terza rifinitura): alla prima prova la lettura è corta (NetPolicy.firstReadMs): una 443 muta non tiene
                    // più ferme le liste 90-120 s
                    t0 = android.os.SystemClock.elapsedRealtime()
                    c = connect(NetPolicy.upgrade(url), method, null, if (first) minOf(connectMs, PROBE_CONNECT_MS) else connectMs, probeRead, ua, clearOk, seen, prova = first)
                    if (NetPolicy.lineAnswer(url, c.responseCode, c.contentType)) {
                        if (!first) return c
                        book.put(url, true)
                        if (!NetPolicy.reopenFull(first, probeRead, readMs)) return c
                        reopen = true
                    }
                    // 3.5.2 (quarta rifinitura): prima prova https buona. Il tempo di lettura corto resta su tutta questa connessione
                    // (su Android HttpURLConnection è OkHttp: cambiare readTimeout dopo il codice di risposta non vale sul socket
                    // già aperto) e il corpo di get.php o xmltv.php che arriva a pezzi lenti cadrebbe a metà. L'esito «sì» è già
                    // ricordato: si chiude e si rifà la stessa richiesta (solo GET senza corpo, ripetibile) in https col tempo
                    // pieno di chi chiama, solo questa volta per il server. Se la seconda apertura non va è un errore normale:
                    // l'https appena provato buono non si segna «no» e non si passa all'http
                    if (reopen) { try { c.disconnect() } catch (_: Exception) {}; c = null }
                } catch (e: Exception) {
                    try { c?.disconnect() } catch (_: Exception) {}
                    c = null
                    // nome non trovato o server solo lento a rispondere (lettura scaduta): niente da ricordare (NetPolicy.probeNo)
                    val el = android.os.SystemClock.elapsedRealtime() - t0
                    tls = NetPolicy.probeNo(e, el, probeRead)
                    // 3.5.2: 443 muta nella stretta di mano TLS (lettura scaduta): niente nuova attesa lunga a ogni richiesta;
                    // la prova della radice (lettura corta, esecutore suo) scrive «no» se l'https davvero non risponde
                    if (first && NetPolicy.probeSlow(e, el, probeRead)) { book.firstSlow(url); probeLater(url) }
                }
                if (reopen) return connect(NetPolicy.upgrade(url), method, null, connectMs, readMs, ua, clearOk, seen)
                // Dopo le revisioni (6 dicembre 2026, sera): l'https non va o risponde male (400 del certificato cliente, 404, 5xx,
                // pagina web, anche se era ricordato valido). Stessa richiesta nell'http del pannello; il «no» si ricorda solo se
                // l'http risponde davvero (server spento = niente da ricordare). Se anche l'http risponde male vale la risposta https.
                val h = try { connect(url, method, null, connectMs, readMs, ua, clearOk, seen) } catch (e: Exception) { if (c != null) return c; throw e }
                if (c == null) { if (tls) book.put(url, false); return h }
                if (NetPolicy.lineAnswer(url, h.responseCode, h.contentType)) { try { c.disconnect() } catch (_: Exception) {}; book.put(url, false); return h }
                try { h.disconnect() } catch (_: Exception) {}
                return c
            }
        }
        return connect(url, method, body, connectMs, readMs, ua, clearOk, seen)
    }

    private fun connect(url: String, method: String, body: String?, connectMs: Int, readMs: Int, ua: String?, clearOk: Boolean, seen: ((HttpURLConnection) -> Unit)? = null, prova: Boolean = false): HttpURLConnection {
        var direct = false // 9 dicembre 2026: secondo tentativo senza il ponte del DNS cifrato (DnsInApp)
        val agent = ua ?: Remote.streamUa()
        // 4.1.31: indirizzo finto dell'operatore (vedi [SmartDns.suspect]). Solo liste, guida e film: mai il pannello e gli aggiornamenti
        // [prova] = si sta solo guardando se il server ha anche l'https, e molti non ce l'hanno: che non risponda lì non dice niente dell'operatore,
        // e chi vede bene non deve fare domande in più (TV simulata, 30 dicembre 2026). La richiesta vera, in http, viene subito dopo.
        // Anche le guide pubbliche di riserva restano fuori: non sono il server della linea, e quella che risponde «404» con una pagina faceva partire la domanda
        val line = body == null && clearOk && agent != UA_PANEL && !prova && !Riserva.e(url)
        val way = TrueWay(URL(url)) { h -> IspProbe.lineHost(h) }
        while (true) {
            // 4.0.3 «DNS cifrato solo se serve» (SmartDns): senza il DNS cifrato del pannello, solo il server che l'operatore blocca passa
            // dal ponte locale acceso per l'occasione; tutto il resto come sempre. Solo richieste senza corpo (liste, guida, film)
            val viaDoh = !direct && body == null && !DnsInApp.on && SmartDns.needsDoh(way.target.host)
            val px = if (viaDoh) SmartDns.proxy() else null
            val c = (if (direct) way.target.openConnection(java.net.Proxy.NO_PROXY) else if (px != null) way.target.openConnection(px) else way.target.openConnection()) as HttpURLConnection
            seen?.invoke(c)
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
            // 9 dicembre 2026 (il titolare: «non voglio app che non caricano la lista o con zero canali»): se la richiesta non
            // arriva attraverso il ponte del DNS cifrato, la STESSA richiesta si rifà subito diretta, una volta. Così il DNS cifrato
            // non può mai essere la causa di una lista che non arriva. Solo senza corpo (liste, guida, film): mai una richiesta doppia
            val code = try { c.responseCode } catch (e: java.io.IOException) {
                if (!direct && body == null && DnsInApp.on && e !is java.net.UnknownServiceException) { try { c.disconnect() } catch (_: Exception) {}; direct = true; continue }
                if (line && !direct && !DnsInApp.on && !Filo.interrotto(e) && !Thread.currentThread().isInterrupted && way.failed(e, px != null)) { try { c.disconnect() } catch (_: Exception) {}; continue }
                throw e
            }
            if (line && !direct && !DnsInApp.on && method == "GET" && way.answered(code, c.contentType, px != null) { webPage(c) }) { try { c.disconnect() } catch (_: Exception) {}; continue }
            if (body == null && code in 300..399 && way.hops < 6) {
                val loc = c.getHeaderField("Location")
                if (loc != null) {
                    val next = URL(way.target, loc)
                    // da https a http si scende solo verso i server delle linee in «auto»; pannello, aggiornamenti e «solo https» mai
                    if (!NetPolicy.redirectOk(way.target.toString(), next.toString(), clearOk)) { c.disconnect(); throw java.net.UnknownServiceException("Il server rimanda a un indirizzo in chiaro (http): rifiutato. " + NetPolicy.CLEAR_MSG) }
                    c.disconnect()
                    way.target = next
                    way.hops++
                    continue
                }
            }
            return c
        }
    }

    /** la risposta comincia come una pagina web? Ne legge l'inizio: dopo, quella risposta non si usa più */
    private fun webPage(c: HttpURLConnection): Boolean = try {
        val b = ByteArray(512); var n = 0
        stream(c).use { i -> while (n < b.size) { val r = i.read(b, n, b.size - n); if (r <= 0) break; n += r } }
        looksWeb(String(b, 0, n, Charsets.ISO_8859_1))
    } catch (_: Exception) { false }
    /** inizio di una pagina web (e non di una lista M3U, di un JSON o di una guida XML) */
    fun looksWeb(t: String): Boolean = t.trimStart('\uFEFF', '\u00EF', '\u00BB', '\u00BF', ' ', '\n', '\r', '\t').take(200).lowercase().let { it.startsWith("<!doctype html") || it.startsWith("<html") || it.startsWith("<head") || (it.startsWith("<") && !it.startsWith("<?xml") && !it.startsWith("<tv") && it.contains("<html")) }

    fun stream(c: HttpURLConnection): InputStream {
        // il nome del server non si trova: può essere il DNS dell'operatore (vedi DnsAsk). Lo si annota e l'errore resta quello di prima
        val code = try { c.responseCode } catch (e: java.net.UnknownHostException) { DnsShield.noteFail(c.url?.host ?: ""); throw e }
        val raw: InputStream = if (code >= 400) (c.errorStream ?: ByteArrayInputStream(ByteArray(0))) else c.inputStream
        return if ("gzip".equals(c.contentEncoding, ignoreCase = true)) GZIPInputStream(raw, 32 * 1024) else raw
    }

    /** risposte lette tutte in memoria (pannello, schede dei film, controllo della linea): oltre questo limite si rinuncia invece
        di chiudere l'app per memoria esaurita (7 dicembre 2026). Le liste grandi (canali, film, guida) si leggono a flusso, non da qui */
    const val MAX_TEXT_BYTES = 24L * 1024 * 1024

    fun text(url: String, method: String = "GET", body: String? = null, connectMs: Int = 15_000, readMs: Int = 30_000, ua: String? = null, strict: Boolean = false, maxBytes: Long = MAX_TEXT_BYTES): Resp {
        val c = open(url, method, body, connectMs, readMs, ua, strict)
        try {
            val t = Capped(stream(c), maxBytes).bufferedReader(Charsets.UTF_8).use { it.readText() }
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

/** flusso che si ferma con un errore oltre [max] byte (dopo la decompressione gzip): una risposta enorme o infinita non esaurisce la memoria */
class Capped(private val inner: InputStream, private val max: Long) : InputStream() {
    private var n = 0L
    private fun count(k: Int): Int { if (k > 0) { n += k; if (n > max) throw java.io.IOException("Risposta troppo grande (oltre ${max / (1024 * 1024)} MB)") }; return k }
    override fun read(): Int { val b = inner.read(); if (b >= 0) count(1); return b }
    override fun read(b: ByteArray, off: Int, len: Int): Int = count(inner.read(b, off, len))
    override fun available(): Int = inner.available()
    override fun close() = inner.close()
}
