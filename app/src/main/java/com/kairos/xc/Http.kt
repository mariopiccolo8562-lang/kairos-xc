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
 * HTTP minimale con HttpURLConnection: nessuna libreria, gzip. Dalla 3.5.0 (dicembre 2026): niente chiaro (un indirizzo http
 * si rifiuta subito con il messaggio [NetPolicy.CLEAR_MSG], salvo dove il pannello lo concede e il sistema lo permette), i
 * redirect da https a http non si seguono, e il nome dell'app ([UA_PANEL]) va solo al pannello: verso liste, guide e speed test
 * l'app si presenta come un browser qualunque ([UA], o il nome «o.ua» scelto dal pannello: Remote.streamUa).
 */
object Http {
    /** nome anonimo, per tutto ciò che non è il pannello */
    val UA: String by lazy { Ua.generic(Build.VERSION.RELEASE ?: "", Build.MODEL ?: "") }
    /** nome con l'identità dell'app: SOLO per il pannello (in https), che riconosce l'app da «KairosXC/» */
    val UA_PANEL: String by lazy { Ua.panel(Build.VERSION.RELEASE ?: "", Build.MODEL ?: "", BuildConfig.VERSION_NAME) }

    class Resp(val code: Int, val text: String)

    /** [ua] = nome con cui presentarsi: di serie quello scelto dal pannello per le linee («o.ua») o quello anonimo; il pannello passa [UA_PANEL] */
    fun open(url: String, method: String = "GET", body: String? = null, connectMs: Int = 15_000, readMs: Int = 30_000, ua: String? = null): HttpURLConnection {
        if (NetPolicy.isClear(url) && !NetPolicy.clearPossible(NetPolicy.allowHttp, Build.VERSION.SDK_INT)) throw java.net.UnknownServiceException(NetPolicy.CLEAR_MSG)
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
                    // da https a http non si scende: meglio un errore chiaro che le credenziali in chiaro
                    if (!NetPolicy.redirectOk(target.toString(), next.toString())) { c.disconnect(); throw java.net.UnknownServiceException("Il server rimanda a un indirizzo in chiaro (http): rifiutato. " + NetPolicy.CLEAR_MSG) }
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

    fun text(url: String, method: String = "GET", body: String? = null, connectMs: Int = 15_000, readMs: Int = 30_000, ua: String? = null): Resp {
        val c = open(url, method, body, connectMs, readMs, ua)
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
