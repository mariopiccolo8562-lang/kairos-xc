package com.kairos.xc

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URL
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.HttpsURLConnection
import kotlin.concurrent.thread

/**
 * DNS cifrato (DNS su HTTPS), deciso dal pannello con la voce «sdns» (on | off; vuoto = spento).
 *
 * Normalmente l'app chiede al DNS dell'operatore a quale indirizzo corrisponde il nome di un server, in chiaro. Con il DNS
 * cifrato la stessa domanda viaggia dentro una connessione https verso un servizio DNS pubblico (1.1.1.1, poi 8.8.8.8, poi
 * 9.9.9.9): l'operatore non la legge e non può cambiare la risposta.
 *
 * Come: un'interfaccia locale di Android (VpnService) che vale SOLO per questa app e instrada SOLO l'indirizzo finto del
 * DNS ([DnsShieldService.DNS]). Ci passano le domande DNS e nient'altro: video, liste e immagini vanno diretti come prima,
 * quindi non rallenta e non pesa. Vale per tutto quello che l'app apre (ExoPlayer, VLC, liste, immagini).
 *
 * A prova di guasto: se i servizi non rispondono per [DnsShieldService.GIVE_UP] domande di fila l'interfaccia si chiude e
 * torna il DNS normale; si riprova dopo 10 minuti. Con la VPN del fornitore accesa non serve (il DNS passa già nel tunnel)
 * e resta spento; se sul dispositivo c'è un'altra VPN non la si tocca.
 * Android chiede il permesso una volta, con la stessa finestra della VPN.
 */
object DnsShield {
    const val REQ = 4712
    /** off | asking | on | denied | error | other */
    @Volatile var state = "off"; private set
    private var asked = false
    @Volatile private var refused = false
    @Volatile private var retryAt = 0L
    /** l'ha chiesto il cliente (voce nelle Impostazioni o tasto in Home): la richiesta di Android si può mostrare */
    @Volatile private var byUser = false

    fun wanted(): Boolean = Remote.sdns && Panel.state?.active == true

    val message: String get() = when (state) {
        "on" -> "Attivo"
        "asking" -> "Conferma la richiesta di Android"
        "denied" -> "Permesso negato: resta il DNS normale"
        "error" -> "Non riuscito: resta il DNS normale"
        "other" -> "C'è già una VPN attiva sul dispositivo"
        else -> "Spento"
    }

    /** il cliente ha toccato la riga nelle Impostazioni: si può richiedere di nuovo */
    fun retry() { refused = false; retryAt = 0L; byUser = true }

    /** Un nome di server non si trova. Se il nome del pannello invece si trova, internet c'è ed è il DNS dell'operatore che non
     *  lo dà: da adesso il DNS cifrato serve davvero e la richiesta di Android si può mostrare (una volta). Non blocca chi chiama. */
    fun noteFail(host: String) {
        if (host.isEmpty() || !wanted() || state == "on" || Store.dnsNeed) return
        thread(name = "kx-dnsneed") {
            try {
                val panelHost = try { java.net.URI(Panel.base).host ?: "" } catch (_: Exception) { "" }
                if (panelHost.isEmpty() || host.equals(panelHost, ignoreCase = true)) return@thread
                val panelOk = try { java.net.InetAddress.getByName(panelHost); true } catch (_: Exception) { false }
                val lineOk = try { java.net.InetAddress.getByName(host); true } catch (_: Exception) { false }
                if (DnsAsk.blockedName(lineOk, panelOk)) Store.dnsNeed = true
            } catch (_: Throwable) {}
        }
    }

    /** nuova schermata: una richiesta rimasta senza risposta si può rifare */
    fun forgetAsk() { if (asked) { asked = false; if (state == "asking") state = "off" } }

    internal fun report(s: String) {
        val was = state
        state = s
        // 3.5.0: lo scudo è appena passato a «on»: le liste ferme per un errore DNS si riprovano subito (prima si aspettavano 30 min)
        if (s == "on" && was != "on") ui { if (!App.isPlayer(App.top) && Panel.state?.active == true) Sync.force(quiet = true) }
    }

    internal fun giveUp() { retryAt = System.currentTimeMillis() + 10 * 60_000L; state = "error" }

    /** da [Vpns.apply]. vpn = la VPN del fornitore è richiesta: il DNS passa già nel tunnel */
    fun sync(a: Activity?, vpn: Boolean) {
        if (!wanted() || vpn) { stop(); return }
        // 3.5.3: DNS cifrato DENTRO l'app (DnsInApp): nessun permesso di Android, nessuna finestra, per tutti. La VPN interna
        // di prima (sotto) resta solo come riserva se il ponte locale non parte
        if (state == "on" && (DnsInApp.on || legacyOn)) return
        if (DnsInApp.start(skipHosts())) { legacyStop(); report("on"); return }
        if (refused || System.currentTimeMillis() < retryAt) return
        // 2 dicembre 2026: «c'è un'altra VPN?» e il permesso della VPN si chiedono ad Android in sottofondo (dalla schermata una
        // TV lenta a rispondere la fermava 8 s: «Bloccata 8s … IConnectivityManager»), poi si continua sulla schermata
        if (checking) return
        checking = true
        bg {
          try {
            val other = otherVpn()
            var failed = false
            val i = if (other) null else try { VpnService.prepare(App.I) } catch (_: Exception) { failed = true; null }
            ui {
                checking = false
                when {
                    other -> state = "other"
                    failed -> state = "error"
                    state == "on" || !wanted() -> {}
                    i == null -> start()
                    // 3.5.4 (il titolare: «l'app non deve chiedere l'accesso o il consenso»): la finestra di Android non compare MAI
                    // da sola; solo se il cliente tocca lui la voce nelle Impostazioni (e solo se il ponte interno non è partito)
                    !byUser -> { if (state != "asking") state = "off" }
                    a != null && !asked && !a.isFinishing -> {
                        asked = true; byUser = false; state = "asking"
                        ConsentIntro.show(a, { a.startActivityForResult(i, REQ) }) { asked = false; state = "error" }
                    }
                }
            }
          } catch (t: Throwable) { ui { checking = false } } // mai bloccato su «sto controllando»
        }
    }
    @Volatile private var checking = false

    fun onConsent(ok: Boolean) {
        asked = false
        if (!ok) { refused = true; state = "denied"; return }
        if (wanted()) start() else state = "off"
    }

    /** la VPN interna (fino alla 3.5.2) è accesa: solo come riserva del ponte locale */
    @Volatile private var legacyOn = false

    private fun start() {
        legacyOn = true
        try { App.I.startService(Intent(App.I, DnsShieldService::class.java)) } catch (_: Exception) { legacyOn = false; state = "error" }
    }

    private fun legacyStop() {
        if (legacyOn) try { App.I.startService(Intent(App.I, DnsShieldService::class.java).setAction(DnsShieldService.STOP)) } catch (_: Exception) {}
        legacyOn = false
    }

    fun stop() {
        legacyStop()
        if (DnsInApp.on) DnsInApp.stop()
        state = "off"
    }

    /** nomi che non passano dal ponte locale: il pannello (quello in uso e quelli compilati nell'app) */
    internal fun skipHosts(): List<String> {
        val cur = try { java.net.URI(Panel.base).host ?: "" } catch (_: Exception) { "" }
        return (PanelHosts.parse(BuildConfig.PANEL_HOSTS) + cur.lowercase()).filter { it.isNotEmpty() }.distinct()
    }

    /** un'altra VPN già attiva sul dispositivo: accendere la nostra la spegnerebbe */
    private fun otherVpn(): Boolean = try {
        if (Build.VERSION.SDK_INT < 23) false else {
            val cm = App.I.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val n = cm.activeNetwork
            n != null && cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }
    } catch (_: Exception) { false }
}

/** la domanda DNS, così com'è, a un servizio DNS su HTTPS (RFC 8484); gli indirizzi sono numerici: non serve un DNS per trovarli */
object Doh {
    private val UP = arrayOf("https://1.1.1.1/dns-query", "https://8.8.8.8/dns-query", "https://9.9.9.9/dns-query")
    @Volatile private var first = 0
    /** chi manda la domanda a un servizio (sostituibile nei test) */
    @Volatile internal var send: (String, ByteArray) -> ByteArray? = { u, q -> post(u, q) }
    private val pool = java.util.concurrent.Executors.newCachedThreadPool { r -> Thread(r, "kx-doh").apply { isDaemon = true } }
    /** il servizio preferito non ha ancora risposto dopo questo tempo: si chiede anche al successivo, e vale la prima risposta */
    const val HEDGE_MS = 400L
    /** oltre questo tempo si rinuncia (ogni domanda ha già i suoi 2,5 + 2,5 secondi) */
    const val TOTAL_MS = 6_000L
    internal fun reset() { first = 0; send = { u, q -> post(u, q) } }

    /**
     * 4.1.25 (22 dicembre 2026; il titolare: «fai in modo che il dns cifrato funziona senza blocchi»). Prima i tre servizi si provavano uno
     * dopo l'altro: se quello preferito non rispondeva più si aspettavano fino a 5 secondi prima di provare il secondo, e fino a 15 se
     * erano bloccati tutti: tutta rotellina all'apertura del canale. Ora si chiede a quello che ha risposto l'ultima volta; se dopo
     * [HEDGE_MS] non ha risposto (o ha risposto male) si chiede anche al successivo, senza smettere di aspettare il primo, e vale la prima
     * risposta buona. Quando tutto va bene non cambia niente: una domanda sola, allo stesso servizio di prima.
     */
    fun ask(q: ByteArray): ByteArray? {
        val done = java.util.concurrent.LinkedBlockingQueue<Pair<Int, ByteArray?>>()
        val start = first; val ask = send; var launched = 0; var finished = 0
        val t0 = System.nanoTime()
        fun launch() {
            val i = (start + launched) % UP.size; launched++
            try { pool.execute { done.offer(i to (try { ask(UP[i], q) } catch (_: Throwable) { null })) } } catch (_: Throwable) { done.offer(i to null) }
        }
        launch()
        while (true) {
            val left = TOTAL_MS - (System.nanoTime() - t0) / 1_000_000
            if (left <= 0) return null
            val r = try { done.poll(if (launched < UP.size) minOf(HEDGE_MS, left) else left, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); return null }
            if (r == null) { if (launched < UP.size) launch(); continue } // lento: si chiede anche al successivo
            finished++
            if (r.second != null) { first = r.first; return r.second }
            if (launched < UP.size) launch() else if (finished >= launched) return null // hanno risposto male tutti
        }
    }

    private fun post(u: String, q: ByteArray): ByteArray? {
        var c: HttpsURLConnection? = null
        return try {
            c = URL(u).openConnection(java.net.Proxy.NO_PROXY) as HttpsURLConnection // 3.5.3: mai dal ponte locale (DnsInApp)
            c.connectTimeout = 2500; c.readTimeout = 2500
            c.requestMethod = "POST"; c.doOutput = true
            c.setRequestProperty("Content-Type", "application/dns-message")
            c.setRequestProperty("Accept", "application/dns-message")
            c.setFixedLengthStreamingMode(q.size)
            c.outputStream.use { it.write(q) }
            if (c.responseCode != 200) { c.disconnect(); null }
            else c.inputStream.use { s -> val b = s.readBytes(); if (b.size in 12..4000) b else null } // connessione lasciata aperta: la prossima domanda la riusa
        } catch (_: Exception) { try { c?.disconnect() } catch (_: Exception) {}; null }
    }
}

class DnsShieldService : VpnService() {
    private var tun: ParcelFileDescriptor? = null
    private var pool: ExecutorService? = null
    private val fails = AtomicInteger(0)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { close(); stopSelf(); return START_NOT_STICKY }
        if (tun == null) open()
        return START_NOT_STICKY
    }

    private fun open() {
        try {
            val b = Builder().setSession("DNS cifrato").setMtu(4096)
                .addAddress(LOCAL, 32).addDnsServer(DNS).addRoute(DNS, 32)
            b.addAllowedApplication(packageName) // solo questa app
            b.setBlocking(true)
            val pfd = b.establish() ?: throw IllegalStateException("permesso mancante")
            tun = pfd; fails.set(0)
            pool = Executors.newFixedThreadPool(3)
            thread(name = "kx-dns", isDaemon = true) { pump(pfd) }
            DnsShield.report("on")
        } catch (_: Throwable) { DnsShield.report("error"); close(); stopSelf() }
    }

    private fun pump(pfd: ParcelFileDescriptor) {
        val inp = FileInputStream(pfd.fileDescriptor)
        val out = FileOutputStream(pfd.fileDescriptor)
        val buf = ByteArray(4096)
        try {
            while (tun === pfd) {
                val n = inp.read(buf)
                if (n < 0) break
                if (n == 0) continue
                val q = DnsWire.parse(buf, n) ?: continue
                val ex = pool ?: break
                ex.execute {
                    val ans = Doh.ask(q.payload)
                    if (ans != null) {
                        fails.set(0)
                        val pkt = DnsWire.reply(q, ans)
                        synchronized(out) { try { out.write(pkt) } catch (_: Exception) {} }
                    } else if (fails.incrementAndGet() >= GIVE_UP && tun === pfd) {
                        // i servizi non rispondono: si chiude e torna il DNS normale
                        DnsShield.giveUp(); close(); stopSelf()
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun close() {
        val p = tun; tun = null
        try { p?.close() } catch (_: Exception) {}
        try { pool?.shutdownNow() } catch (_: Exception) {}
        pool = null
    }

    override fun onRevoke() { close(); if (!DnsInApp.on) DnsShield.report("off"); super.onRevoke() } // 3.5.3: spenta perché è partito il ponte locale (DnsInApp): resta «on»

    override fun onDestroy() { close(); if (DnsShield.state == "on" && !DnsInApp.on) DnsShield.report("off"); super.onDestroy() }

    companion object {
        const val STOP = "kx.dns.stop"
        /** indirizzo finto del DNS: l'unico instradato nell'interfaccia */
        const val DNS = "10.111.222.2"
        const val LOCAL = "10.111.222.1"
        const val GIVE_UP = 6
    }
}
