package com.kairos.xc

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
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
 *
 * 4.1.31 «indirizzo finto» (30 dicembre 2026; il titolare: «la sicurezza contro gli isp deve essere ferrea, sfuggire ai blocchi e segnalarmeli
 * subito»). Fin qui si riconosceva solo l'indirizzo che non può essere un server (rete di casa, «0.0.0.0»). Certi operatori rispondono invece con un
 * indirizzo vero, il loro: lì c'è una pagina di avviso, o nessuno. Per l'app il server «rispondeva», il DNS cifrato non partiva mai e il cliente
 * restava al buio. Adesso, solo DOPO un'apertura andata male ([suspect]) si chiede l'indirizzo anche al DNS cifrato: se i due non hanno niente in
 * comune quello dell'operatore si mette da parte ([fakes]) e il server si riapre subito all'indirizzo vero. Se nemmeno così va, si torna come prima
 * ([wrong]). Finché tutto va bene non parte nessuna domanda in più. Se all'indirizzo vero il canale si apre, è una prova ([proved]): [IspProbe] la
 * manda al pannello.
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
        val doh = try { system(host).let { blocked(it) || fake(host, it, now) } } catch (_: UnknownHostException) { true } catch (_: Exception) { false }
        memo[host] = Seen(doh, now + KEEP_MS)
        if (memo.size > 300) memo.keys.firstOrNull()?.let { memo.remove(it) }
        if (doh) used++
        return doh
    }

    fun clear() { memo.clear(); fakes.clear(); asked.clear(); walls.clear() }

    /* ---------------- 4.1.31: l'indirizzo finto che sembra vero ---------------- */
    /** per quanto un indirizzo resta «finto» prima di dargli un'altra occasione */
    const val FAKE_MS = 6 * 3600_000L
    /** lo stesso server si controlla al massimo ogni tanto così: un canale che non va per altri motivi non deve far partire domande a raffica */
    const val ASK_EVERY_MS = 30 * 60_000L
    /** se il DNS cifrato non ha risposto si può richiedere prima */
    const val AGAIN_MS = 2 * 60_000L
    /** quanto si aspetta il DNS cifrato: chi chiede ha un canale fermo davanti */
    val WAIT_MS: Long get() = Regole.l(Reg.DNS_WAIT) // 2,5 s

    /** che cosa dice il DNS cifrato (null = non si sa); sostituibile nei test */
    @Volatile var sure: (String) -> List<InetAddress>? = { h -> within(WAIT_MS) { DohResolver.sure(h) } }
    /** con la VPN «sempre attiva» non ancora su, niente domande fuori dal tunnel */
    @Volatile var shut: () -> Boolean = { try { Vpns.gateClosed() } catch (_: Throwable) { false } }
    /** la prova che l'operatore dava un indirizzo finto: (nome del server, che cosa si era visto lì). Il nome resta nell'app */
    @Volatile var onProof: (String, String) -> Unit = { h, how -> IspProbe.bypassed(h, how) }

    private class Fake(val addrs: Set<String>, val until: Long)
    private val fakes = ConcurrentHashMap<String, Fake>()
    private val asked = ConcurrentHashMap<String, Long>()
    private val pool = java.util.concurrent.Executors.newCachedThreadPool { r -> Thread(r, "kx-dns-sure").apply { isDaemon = true } }

    private fun <T> within(ms: Long, f: () -> T?): T? = try { pool.submit(java.util.concurrent.Callable { f() }).get(ms, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (e: InterruptedException) { Thread.currentThread().interrupt(); null } catch (_: Exception) { null }
    private fun set(a: List<InetAddress>): Set<String> = a.filterIsInstance<java.net.Inet4Address>().mapNotNull { it.hostAddress }.toSet()
    /** tutti gli indirizzi (IPv4) che dà adesso il DNS normale sono fra quelli già trovati finti? */
    private fun fake(host: String, a: List<InetAddress>, now: Long): Boolean {
        val f = fakes[host] ?: return false
        if (Regole.l(Reg.DNS_FAKE) == 0L) return false
        if (f.until <= now) { fakes.remove(host); return false }
        return set(a).let { it.isNotEmpty() && f.addrs.containsAll(it) }
    }
    /** questo server ora passa dal DNS cifrato perché il suo indirizzo «normale» era finto */
    fun faked(host0: String?): Boolean = Regole.l(Reg.DNS_FAKE) != 0L && fakes[clean(host0.orEmpty())]?.let { it.until > clock() } == true

    /** gli indirizzi del DNS cifrato, se con quelli del DNS normale non hanno niente in comune; null = uguali, o non si sa */
    fun other(host0: String?): List<InetAddress>? {
        val host = clean(host0.orEmpty())
        if (host.isEmpty() || host == "localhost" || DohResolver.isIp(host) || shut()) return null
        val mine = try { set(system(host)) } catch (_: Exception) { return null }
        if (mine.isEmpty()) return null
        val real = sure(host)?.filterIsInstance<java.net.Inet4Address>() ?: return null
        return real.takeIf { it.isNotEmpty() && !blocked(it) && set(it).none { a -> a in mine } }
    }

    /**
     * L'apertura di [host0] è andata male: il DNS dell'operatore ci ha mandati da un'altra parte? Fa due domande DNS, non dal filo della schermata.
     * Vero = da adesso [needsDoh] dice di sì, e si può riaprire subito. Due indirizzi diversi da soli non sono un blocco (certi server ne hanno tanti):
     * per questo si guarda solo dopo un'apertura fallita, e a dire che era finto è la riapertura che va ([proved])
     */
    fun suspect(host0: String?): Boolean {
        val host = clean(host0.orEmpty()); val now = clock()
        if (host.isEmpty() || Regole.l(Reg.DNS_FAKE) == 0L || faked(host)) return false // spento dal pannello, o già all'indirizzo vero: il guasto è un altro
        if (now < (asked[host] ?: 0L)) return false
        asked[host] = now + AGAIN_MS
        if (asked.size > 300) asked.keys.firstOrNull { it != host }?.let { asked.remove(it) }
        val real = other(host) ?: return false
        if (real.isEmpty()) return false
        mark(host)
        return true
    }
    /** mette da parte gli indirizzi che dà adesso il DNS normale */
    fun mark(host0: String?) {
        val host = clean(host0.orEmpty()); val now = clock()
        val mine = try { set(system(host)) } catch (_: Exception) { return }
        if (mine.isEmpty()) return
        asked[host] = now + ASK_EVERY_MS
        fakes[host] = Fake(mine, now + FAKE_MS); memo.remove(host)
    }
    /** nemmeno all'indirizzo del DNS cifrato si apre: non era quello. Si torna alla strada di sempre, e per un po' non si richiede */
    fun wrong(host0: String?) { val host = clean(host0.orEmpty()); if (fakes.remove(host) != null) { memo.remove(host); asked[host] = clock() + ASK_EVERY_MS } }
    /** da poco: a quello dell'operatore c'era una pagina, e all'indirizzo vero da qui non si arriva: blocca il nome e anche l'indirizzo ([IspProbe]) */
    private val walls = ConcurrentHashMap<String, Long>()
    fun wall(host0: String?) { walls[clean(host0.orEmpty())] = clock() + ASK_EVERY_MS; if (walls.size > 100) walls.clear() }
    fun walled(host0: String?): Boolean = clock() < (walls[clean(host0.orEmpty())] ?: 0L)
    /** all'indirizzo vero si apre, e a quello dell'operatore no ([how] = che cosa c'era lì) */
    fun proved(host0: String?, how: String) { try { onProof(clean(host0.orEmpty()), how) } catch (_: Throwable) {} }

    /* che cosa, in una risposta, può venire da una pagina dell'operatore */
    const val PAGE = "pagina al posto del canale"
    /** risposte che dà il server vero (linea sbagliata, occupata, scaduta, server in affanno): non sono un indirizzo finto */
    private val SERVER = setOf(401, 402, 407, 423, 429, 456, 458, 461)
    fun page(type: String?): Boolean = (type ?: "").trim().startsWith("text/html", true)
    /** una risposta con codice [code] e tipo [type] può essere della pagina dell'operatore? (403 e 404 sì, ma solo se è una pagina) */
    fun odd(code: Int, type: String?): Boolean = page(type) && code !in SERVER && code !in 300..399 && code < 500
    /** la causa di un errore di rete: rifiutato, tempo scaduto, collegamento chiuso, certificato di un altro. Null = non è un errore di rete */
    fun netWhy(e: Throwable?): String? {
        var c = e; var n = 0
        while (c != null && n++ < 8) {
            when (c) {
                is java.net.ConnectException, is java.net.NoRouteToHostException -> return if ((c.message ?: "").contains("timed out", true)) IspWhy.TIMEOUT else IspWhy.REFUSED
                is java.net.SocketTimeoutException -> return IspWhy.TIMEOUT
                is javax.net.ssl.SSLException -> return "certificato di un altro"
                is java.net.SocketException, is java.io.EOFException, is java.net.ProtocolException -> return IspWhy.CUT
            }
            c = c.cause
        }
        return null
    }
    /** l'errore parla di un altro server, quello a cui [host0] ha rimandato, che il DNS dell'operatore non trova o manda alla rete di casa? */
    fun redirectLost(host0: String?, e: Throwable?): Boolean {
        if (Regole.l(Reg.DNS_FAKE) == 0L) return false
        val host = clean(host0.orEmpty()); var c = e; var n = 0
        while (c != null && n++ < 8) {
            val m = (c.message ?: "").lowercase()
            if (c is UnknownHostException) return m.isNotEmpty() && host.isNotEmpty() && !m.contains(host)
            if (c is java.net.ConnectException && !DohResolver.isIp(host) && NOWHERE.containsMatchIn(m)) return true
            c = c.cause
        }
        return false
    }
    private val NOWHERE = Regex("/(127\\.|0\\.0\\.0\\.0|192\\.168\\.|10\\.)")

    @Volatile private var px: LocalDnsProxy? = null
    /** ponte locale per una richiesta che deve passare dal DNS cifrato (liste, VLC). NON diventa il proxy di tutta l'app */
    @Synchronized fun proxy(): Proxy? = try {
        val p = px?.takeIf { it.running } ?: LocalDnsProxy(noSystem = { faked(it) }).also { px = it }
        val port = p.start()
        if (port > 0) Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port)) else null
    } catch (_: Throwable) { null }

    /** porta del ponte per VLC (0 = non disponibile) */
    fun proxyPort(): Int = (proxy()?.address() as? InetSocketAddress)?.port ?: 0
}

/**
 * 4.1.31: la stessa cosa per liste, guida e schede ([Http.connect], che fa le richieste; qui si decide soltanto. TrueWayTest). [target] = l'indirizzo
 * da chiedere adesso, [hops] = quanti rimandi si sono seguiti. [mine] = è il server di una linea (solo allora la prova va al pannello)
 */
class TrueWay(private val start: java.net.URL, private val mine: (String) -> Boolean) {
    var target = start
    var hops = 0
    /** si sta riprovando all'indirizzo vero di [fakeHost]: che cosa c'era a quello dell'operatore */
    private var how = ""
    private var fakeHost = ""

    private fun from(u: java.net.URL): Boolean { if (!SmartDns.suspect(u.host)) return false; fakeHost = u.host; if (u === start) hops = 0; target = u; return true }
    private fun look(): Boolean = from(target) || (hops > 0 && target.host != start.host && from(start))
    private fun proved(w: String) { if (mine(fakeHost)) SmartDns.proved(fakeHost, w) }

    /** la richiesta non è andata per la rete. [enc] = passava dal DNS cifrato. Vero = si rifà, a [target] */
    fun failed(e: Throwable, enc: Boolean): Boolean {
        if (how.isNotEmpty()) { if (how == SmartDns.PAGE && SmartDns.netWhy(e) != null) SmartDns.wall(fakeHost); SmartDns.wrong(fakeHost); how = ""; return false }
        val w = SmartDns.netWhy(e) ?: return false
        if (enc) { if (!SmartDns.faked(target.host)) return false; SmartDns.wrong(target.host); return true } // all'indirizzo «vero» non c'è più nessuno: si torna a quello di sempre
        if (!look()) return false
        how = w
        return true
    }

    /**
     * Risposta arrivata. Vero = si rifà, a [target] (e questa non si usa). Molti server mandano anche le liste come «text/html»: il tipo da solo non
     * dice niente. Si guarda dentro ([web], che la consuma) soltanto se il DNS cifrato dà un indirizzo tutto diverso: al massimo una volta ogni
     * mezz'ora per server
     */
    fun answered(code: Int, type: String?, enc: Boolean, web: () -> Boolean): Boolean {
        if (code in 300..399) return false
        val odd = SmartDns.odd(code, type)
        if (how.isEmpty()) {
            if (!odd || enc || !look()) return false
            if (web()) how = SmartDns.PAGE else SmartDns.wrong(fakeHost)
            return true
        }
        val w = how; how = ""
        if (!odd || (w != SmartDns.PAGE && code in 200..299)) { proved(w); return false }
        if (web()) SmartDns.wrong(fakeHost) else proved(w) // anche lì una pagina: è il server che risponde così
        return true
    }
}

/**
 * 4.1.31: la stessa cosa per il video ([SmartSource]), senza le classi del lettore così si prova da sola (TwoWaysTest). Una strada = [open] (lancia
 * come il lettore), [type] = tipo della risposta aperta, [close]. [no] = il codice e il tipo del «no» del server dentro un errore, null = non ha risposto
 */
class TwoWays(private val host: String?, private val no: (Throwable) -> Pair<Int, String?>?) {
    interface Way { fun open(): Long; fun type(): String?; fun close() }

    /** apre da [normal]; se non va (o arriva una pagina) e il DNS dell'operatore dava un indirizzo finto, da [other] */
    fun open(normal: Way, other: () -> Way): Long {
        if (SmartDns.needsDoh(host)) {
            try { return other().open() } catch (e: java.io.IOException) {
                // all'indirizzo «vero» non risponde più nessuno: la prossima volta si torna alla strada di sempre
                if (SmartDns.faked(host) && !left(e) && no(e) == null && SmartDns.netWhy(e) != null) SmartDns.wrong(host)
                throw e
            }
        }
        val n = try { normal.open() } catch (e: java.io.IOException) {
            if (left(e)) throw e
            val a = no(e)
            val how = if (a != null) (if (SmartDns.odd(a.first, a.second)) SmartDns.PAGE else null) else SmartDns.netWhy(e)
            val lost = a == null && SmartDns.redirectLost(host, e)
            if (!lost && (how == null || !SmartDns.suspect(host))) throw e
            return again(normal, other, how ?: IspWhy.DNS, lost, e)
        }
        // «200» con una pagina web: il lettore non saprebbe che farsene, e di solito è l'avviso dell'operatore
        if (SmartDns.page(normal.type()) && SmartDns.suspect(host)) return again(normal, other, SmartDns.PAGE, false, null)
        return n
    }

    private fun left(e: Throwable): Boolean = Filo.interrotto(e) || Thread.currentThread().isInterrupted

    /** la stessa apertura all'indirizzo del DNS cifrato. [lost] = il server ha rimandato a un nome che l'operatore non trova: non c'è niente da
     *  mettere da parte. Se non va resta l'errore di prima [first]; se il server vero risponde (anche «no») vale la sua risposta */
    private fun again(normal: Way, other: () -> Way, how: String, lost: Boolean, first: java.io.IOException?): Long {
        try { normal.close() } catch (_: Exception) {}
        if (Thread.currentThread().isInterrupted) throw java.io.InterruptedIOException("interrupted")
        val d = other()
        val n = try { d.open() } catch (e: java.io.IOException) {
            if (left(e)) throw e
            val a = no(e)
            if (a != null && !SmartDns.odd(a.first, a.second)) throw e // il server vero ha risposto: era lui
            if (how == SmartDns.PAGE && a == null && SmartDns.netWhy(e) != null) SmartDns.wall(host)
            if (!lost) SmartDns.wrong(host)
            throw first ?: e
        }
        if (!SmartDns.page(d.type())) { SmartDns.proved(host, if (lost) IspWhy.DNS else how); return n }
        try { d.close() } catch (_: Exception) {} // anche lì una pagina: allora è il server che risponde così
        if (!lost) SmartDns.wrong(host)
        if (first != null) throw first
        return normal.open()
    }
}

/**
 * video di ExoPlayer: il server bloccato dall'operatore si apre con [doh] (DirectDoh), tutti gli altri con [normal], come sempre.
 * 4.1.31: se l'apertura normale non va per la rete, o al posto del video arriva una pagina, e il DNS dell'operatore dava un indirizzo finto, si riapre
 * subito all'indirizzo vero ([TwoWays]): il lettore non se ne accorge
 */
@OptIn(UnstableApi::class)
class SmartSource(private val normal: DataSource, private val doh: () -> DataSource) : DataSource {
    private val listeners = ArrayList<TransferListener>()
    @Volatile private var cur: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners.add(transferListener); normal.addTransferListener(transferListener)
    }
    private fun type(h: Map<String, List<String>>): String? = h.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value?.firstOrNull()
    private fun way(d: DataSource, spec: DataSpec) = object : TwoWays.Way {
        override fun open(): Long { cur = d; return d.open(spec) }
        override fun type(): String? = type(d.responseHeaders)
        override fun close() = d.close()
    }

    override fun open(dataSpec: DataSpec): Long = TwoWays(dataSpec.uri.host) { e -> no(e) }
        .open(way(normal, dataSpec)) { way(doh().also { d -> listeners.forEach { d.addTransferListener(it) } }, dataSpec) }

    private fun no(e: Throwable): Pair<Int, String?>? {
        var c: Throwable? = e; var n = 0
        while (c != null && n++ < 6) { if (c is HttpDataSource.InvalidResponseCodeException) return c.responseCode to type(c.headerFields); c = c.cause }
        return null
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = (cur ?: throw java.io.IOException("non aperto")).read(buffer, offset, length)
    override fun getUri(): Uri? = cur?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = cur?.responseHeaders ?: emptyMap()
    override fun close() { val c = cur; cur = null; c?.close() }

    class Factory(private val normal: DataSource.Factory, private val doh: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = SmartSource(normal.createDataSource()) { doh.createDataSource() }
    }
}
