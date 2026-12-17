package com.kairos.xc

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import android.net.Uri
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

/*
 * 4.0.3 «DNS cifrato solo se serve» (17 dicembre 2026; il titolare: «fai la 4.0.3 con la modifica del dns cifrato»).
 * Prima, con il DNS cifrato acceso, TUTTO il video passava da una strada sua (DirectDoh, OkHttp) e le liste dal ponte locale:
 * un difetto di quella strada colpiva tutti, sempre. Adesso la XC fa come le altre app: nome del server chiesto al DNS normale e
 * collegamento normale. SOLO se il DNS dell'operatore non trova il nome o risponde con un indirizzo finto (sé stesso, la rete di
 * casa, «0.0.0.0»: così bloccano alcuni operatori) per QUEL server si chiede l'indirizzo al DNS cifrato ([DohResolver]):
 * - video ExoPlayer: [SmartSource] apre quel server con DirectDoh, tutti gli altri con il collegamento di sempre;
 * - liste, guida, film (Http): la richiesta passa dal ponte locale acceso solo per quel momento ([proxy]), senza toccare il resto;
 * - VLC: lo stesso ponte, solo per quel canale.
 * Vale per tutti, senza accendere niente dal pannello. Con il DNS cifrato acceso dal pannello (DnsInApp.on) resta tutto come prima.
 * Il nome del server non esce mai dall'app (niente registri, niente pannello): si conta solo quante volte è servito.
 */
object SmartDns {
    /** il DNS normale (sostituibile nei test) */
    @Volatile var system: (String) -> List<InetAddress> = { InetAddress.getAllByName(it).toList() }
    @Volatile var clock: () -> Long = { System.currentTimeMillis() }
    /** quanto vale una risposta del DNS normale (sì o no) prima di richiederla */
    const val KEEP_MS = 5 * 60_000L

    private class Seen(val doh: Boolean, val until: Long)
    private val memo = ConcurrentHashMap<String, Seen>()
    /** quante volte è servito il DNS cifrato da quando l'app è aperta (per la diagnosi: solo il numero) */
    @Volatile var used = 0
        private set

    /** risposta del DNS dell'operatore che vuol dire «bloccato»: nessun indirizzo, o solo indirizzi che non possono essere il server */
    fun blocked(a: List<InetAddress>): Boolean =
        a.isEmpty() || a.all { it.isLoopbackAddress || it.isAnyLocalAddress || it.isLinkLocalAddress || it.isSiteLocalAddress }

    private fun clean(h: String): String = h.trim().trimEnd('.').lowercase().removePrefix("[").removeSuffix("]")

    /** il nome [host0] va chiesto al DNS cifrato? Solo se il DNS normale non lo trova o lo blocca. Fa una domanda DNS: non dal filo
     *  della schermata */
    fun needsDoh(host0: String?): Boolean {
        val host = clean(host0.orEmpty())
        if (host.isEmpty() || host == "localhost" || DohResolver.isIp(host)) return false
        val now = clock()
        memo[host]?.let { if (it.until > now) return it.doh }
        val doh = try { blocked(system(host)) } catch (_: UnknownHostException) { true } catch (_: Exception) { false }
        memo[host] = Seen(doh, now + KEEP_MS)
        if (memo.size > 300) memo.keys.firstOrNull()?.let { memo.remove(it) }
        if (doh) used++
        return doh
    }

    fun clear() = memo.clear()

    @Volatile private var px: LocalDnsProxy? = null
    /** ponte locale per una richiesta che deve passare dal DNS cifrato (liste, VLC). NON diventa il proxy di tutta l'app */
    @Synchronized fun proxy(): Proxy? = try {
        val p = px?.takeIf { it.running } ?: LocalDnsProxy().also { px = it }
        val port = p.start()
        if (port > 0) Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port)) else null
    } catch (_: Throwable) { null }

    /** porta del ponte per VLC (0 = non disponibile) */
    fun proxyPort(): Int = (proxy()?.address() as? InetSocketAddress)?.port ?: 0
}

/** video di ExoPlayer: il server bloccato dall'operatore si apre con [doh] (DirectDoh), tutti gli altri con [normal], come sempre */
@OptIn(UnstableApi::class)
class SmartSource(private val normal: DataSource, private val doh: () -> DataSource) : DataSource {
    private val listeners = ArrayList<TransferListener>()
    private var cur: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners.add(transferListener); normal.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val src = if (SmartDns.needsDoh(dataSpec.uri.host)) doh().also { d -> listeners.forEach { d.addTransferListener(it) } } else normal
        cur = src
        return src.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = (cur ?: throw java.io.IOException("non aperto")).read(buffer, offset, length)
    override fun getUri(): Uri? = cur?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = cur?.responseHeaders ?: emptyMap()
    override fun close() { val c = cur; cur = null; c?.close() }

    class Factory(private val normal: DataSource.Factory, private val doh: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = SmartSource(normal.createDataSource()) { doh.createDataSource() }
    }
}
