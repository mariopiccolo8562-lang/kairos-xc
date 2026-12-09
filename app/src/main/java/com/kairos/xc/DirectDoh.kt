package com.kairos.xc

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.InetAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

/**
 * 3.6.1 (9 dicembre 2026, il titolare: «la XC con le chiavette da 1 giga: immagine bloccata e poi nera; la STB va»).
 * Con il DNS cifrato acceso il video passava dal ponte locale (DnsInApp): ogni byte del canale veniva ricevuto e ripassato al
 * lettore da un filo dell'app, lavoro in più per il processore delle chiavette da 1 GB. Adesso il DNS cifrato serve solo a
 * trovare l'indirizzo del server ([DohResolver], con il riparo sul DNS normale come prima); poi il lettore si collega
 * DIRETTAMENTE al server (nessun proxy), come le app STB e MaxPlayer. L'operatore continua a non vedere la domanda DNS.
 */
@OptIn(UnstableApi::class)
object DirectDoh {
    /** il DNS dell'app: quello cifrato (con la sua memoria), mai il ponte */
    val dns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> = DohResolver.lookup(hostname)
    }

    @Volatile private var base: OkHttpClient? = null

    /** un solo client (connessioni e fili condivisi): i lettori ne prendono una copia con i loro tempi */
    fun client(): OkHttpClient = base ?: synchronized(this) {
        base ?: OkHttpClient.Builder().dns(dns).proxy(Proxy.NO_PROXY).retryOnConnectionFailure(true).build().also { base = it }
    }

    /** client per un lettore: [crossRedirects] = si seguono i rimandi fra https e http («auto»), come DefaultHttpDataSource */
    fun client(connectMs: Long, readMs: Long, crossRedirects: Boolean): OkHttpClient = client().newBuilder()
        .connectTimeout(connectMs, TimeUnit.MILLISECONDS).readTimeout(readMs, TimeUnit.MILLISECONDS)
        .followRedirects(true).followSslRedirects(crossRedirects).build()

    fun factory(ua: String, connectMs: Long, readMs: Long, crossRedirects: Boolean): OkHttpDataSource.Factory =
        OkHttpDataSource.Factory(client(connectMs, readMs, crossRedirects)).setUserAgent(ua)
}
