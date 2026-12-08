package com.kairos.xc

import android.app.Activity
import android.content.Context
import android.net.VpnService
import com.wireguard.android.backend.BackendException
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.BadConfigException
import com.wireguard.config.Config
import java.util.concurrent.Executors

/**
 * VPN WireGuard (libreria ufficiale, come in KAIROS TV). La configurazione arriva dal pannello
 * ed è tenuta solo in memoria. Senza regole sulle app nella VPN passa solo il traffico di questa app.
 * Stati: off | connecting | on | error | denied
 */
object KxVpn {
    @Volatile var state: String = "off"
        private set
    @Volatile var message: String = ""
        private set

    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "kx-vpn").apply { isDaemon = true } }
    private val lock = Any()
    private var backend: GoBackend? = null
    @Volatile private var supportedCache: Boolean? = null
    @Volatile private var userStop = false

    private val tunnel = object : Tunnel {
        override fun getName(): String = "kairoslite"
        override fun onStateChange(newState: Tunnel.State) {
            if (newState == Tunnel.State.DOWN && !userStop && state == "on") {
                set("off", "La VPN è stata disattivata dal sistema")
                Vpns.fallen() // 3.5.0: si riaccende da sola (5 s, poi 15, poi 30)
            }
        }
    }

    private fun backend(ctx: Context): GoBackend = synchronized(lock) {
        backend ?: GoBackend(ctx.applicationContext).also { backend = it }
    }

    fun supported(ctx: Context): Boolean {
        supportedCache?.let { return it }
        val ok = try { backend(ctx); true } catch (t: Throwable) { false }
        supportedCache = ok
        return ok
    }

    fun start(ctx: Context, conf: String) {
        val app = ctx.applicationContext
        userStop = false
        set("connecting", "Connessione alla VPN…")
        exec.execute {
            try {
                val cfg = parse(conf, app.packageName)
                backend(app).setState(tunnel, Tunnel.State.UP, cfg)
                if (!userStop) set("on", "VPN attiva")
            } catch (e: BackendException) {
                if (e.reason == BackendException.Reason.VPN_NOT_AUTHORIZED) set("denied", "Permesso VPN non concesso")
                else set("error", "VPN non avviata")
            } catch (e: BadConfigException) {
                set("error", "Configurazione VPN non valida")
            } catch (t: Throwable) {
                set("error", "VPN non avviata (" + t.javaClass.simpleName + ")")
            }
        }
    }

    fun stop() {
        userStop = true
        exec.execute {
            val b = synchronized(lock) { backend }
            if (b != null) try { b.setState(tunnel, Tunnel.State.DOWN, null) } catch (_: Throwable) {}
            set("off", if (b != null) "VPN disattivata" else "")
        }
    }

    fun active(): Boolean = state == "on" || state == "connecting"
    /** la VPN accesa serve solo a questa app (di serie: IncludedApplications = il pacchetto dell'app); vedi [Quiet.vpnOk] */
    @Volatile var appOnly = true
        private set
    fun waitingConsent() = set("connecting", "Conferma la richiesta di Android per attivare la VPN")
    fun denied() = set("denied", "Permesso VPN negato: la VPN non è stata attivata")
    fun fail(msg: String) = set("error", msg)

    private fun set(st: String, msg: String) { state = st; message = msg }

    private fun parse(conf: String, pkg: String): Config {
        val text = conf.removePrefix("﻿")
        val c = Config.parse(text.byteInputStream())
        val itf = c.getInterface()
        val inc = itf.getIncludedApplications()
        appOnly = (inc.isEmpty() && itf.getExcludedApplications().isEmpty()) || (inc.size == 1 && inc.contains(pkg))
        if (itf.getIncludedApplications().isEmpty() && itf.getExcludedApplications().isEmpty()) {
            val lines = text.replace("\r\n", "\n").split("\n").toMutableList()
            val i = lines.indexOfFirst { it.substringBefore('#').trim().equals("[Interface]", ignoreCase = true) }
            if (i >= 0) {
                lines.add(i + 1, "IncludedApplications = $pkg")
                return Config.parse(lines.joinToString("\n").byteInputStream())
            }
        }
        return c
    }
}

/** Decide se la VPN va accesa: «Sempre attiva» dal pannello, oppure «Consentita» e accesa dal cliente */
object Vpns {
    const val REQ = 4711
    private var current: String? = null
    private var pending: String? = null
    private var asked = false
    /** permesso negato: non si richiede più finché il cliente non lo chiede dalle Impostazioni */
    @Volatile private var refused = false

    fun retry() { refused = false }

    /** nuova schermata: una richiesta di permesso rimasta senza risposta (schermata chiusa nel frattempo) si può rifare */
    fun forgetAsk() {
        if (asked) { asked = false; pending = null; if (KxVpn.state == "connecting") KxVpn.fail("VPN non attivata: riprova") }
        DnsShield.forgetAsk()
    }

    /**
     * VPN da accendere: la libreria WireGuard (qualche MB di codice nativo) si carica qui, da un thread di lavoro,
     * così apply() sul thread principale la trova già pronta. Nessun effetto se la VPN non serve.
     */
    fun warm() {
        if (wanted() == null) return
        try { KxVpn.supported(App.I) } catch (_: Throwable) {}
    }

    fun wanted(): String? {
        val s = Panel.state ?: return null
        if (!s.active || s.vpnConf.isEmpty()) return null
        return when (s.vpnMode) {
            "force" -> s.vpnConf
            "allow" -> if (s.perm("vpn") && Store.vpnUser) s.vpnConf else null
            else -> null
        }
    }

    /** fail-closed in vigore: «force» e il pannello ha messo vpn.strict=true esplicito (vedi [VpnGate]) */
    fun strict(): Boolean { val s = Panel.state ?: return false; return VpnGate.strict(s.vpnMode, s.vpnStrict) }
    /** fail-closed in vigore E VPN non su: niente verso i server delle linee, nemmeno guida, loghi e sonde (revisione sicurezza 2) */
    fun gateClosed(): Boolean = strict() && KxVpn.state != "on"

    /**
     * «Sempre attiva»: liste e visione aspettano la VPN (al massimo [VpnGate.waitMs]: 8 s rigida, 6 s no). Da chiamare fuori dal thread principale.
     * true = si può andare avanti; false (3.5.0, solo con fail-closed) = VPN non attiva: NIENTE liste né flussi, chi chiama mostra
     * [VpnGate.BLOCKED_MSG] e riprova; la VPN intanto si riaccende da sola ([restart]). Senza fail-closed come prima: sempre true.
     */
    fun awaitForced(): Boolean {
        if (Panel.state?.vpnMode != "force") return true
        // configurazione non disponibile (app aperta senza pannello, la copia salvata non ha mai la configurazione): si blocca SOLO
        // con strict=true esplicito; altrimenti (3.5.2) liste e canali partono subito, senza aspettare a vuoto
        if (wanted() == null) return !strict()
        val strict = strict()
        if (strict && VpnGate.needsRestart(true, KxVpn.state)) restart(0L) // caduta o mai partita: si riaccende subito
        val end = System.currentTimeMillis() + VpnGate.waitMs(strict)
        while (System.currentTimeMillis() < end) {
            if (VpnGate.waitOver(strict, KxVpn.state, refused)) break
            try { Thread.sleep(200) } catch (_: InterruptedException) { break }
        }
        return VpnGate.mayProceed(strict, KxVpn.state)
    }

    /* ---------------- riaccensione automatica (3.5.0) ---------------- */
    @Volatile private var retries = 0
    private val retryR: Runnable = object : Runnable {
        override fun run() {
            val conf = wanted()
            if (conf != null && VpnGate.needsRestart(true, KxVpn.state) && !refused) {
                current = null // la stessa configurazione va riavviata
                apply(null)
                retries++
                App.main.postDelayed(this, VpnGate.retryDelay(retries)) // finché non torna su: 15 s, poi ogni 30
            } else retries = 0
        }
    }

    /** la VPN è caduta (dalla libreria): nuovo tentativo tra 5 s, poi 15, poi 30 */
    fun fallen() { retries = 0; restart(VpnGate.retryDelay(0)) }

    /** riaccensione pianificata tra [delayMs] (una sola in coda) */
    fun restart(delayMs: Long) {
        App.main.removeCallbacks(retryR)
        App.main.postDelayed(retryR, delayMs)
    }

    fun apply(a: Activity?) {
        val conf = wanted()
        if (conf == null) {
            DnsShield.sync(a, false) // DNS cifrato: senza la VPN del fornitore fa lui
            if (KxVpn.active() || KxVpn.state == "on") KxVpn.stop()
            current = null
            App.main.removeCallbacks(retryR)
            return
        }
        // DNS cifrato: solo senza la VPN del fornitore (con la VPN il DNS passa già nel tunnel). 3.5.0: conta lo stato REALE della
        // VPN (su, in accensione, o che parte adesso), non il fatto che sia richiesta: con la VPN caduta o negata almeno il DNS cifrato resta
        val up = KxVpn.state == "on" || KxVpn.state == "connecting"
        if (KxVpn.active() && current == conf) { DnsShield.sync(a, true); return }
        if (!KxVpn.supported(App.I)) { KxVpn.fail("VPN non supportata su questo dispositivo"); DnsShield.sync(a, false); return }
        val i = try { VpnService.prepare(App.I) } catch (_: Exception) { null }
        if (i == null) {
            DnsShield.stop() // un solo servizio VPN alla volta: prima della WireGuard si chiude lo scudo DNS
            current = conf
            KxVpn.start(App.I, conf)
        } else {
            DnsShield.sync(a, up)
            if (a != null && !asked && !refused) {
                asked = true
                pending = conf
                KxVpn.waitingConsent()
                ConsentIntro.show(a, { a.startActivityForResult(i, REQ) }) { asked = false; KxVpn.fail("VPN non disponibile su questo dispositivo") }
            }
        }
    }

    fun onConsent(ok: Boolean) {
        asked = false
        val c = pending ?: return
        pending = null
        if (ok) { DnsShield.stop(); current = c; KxVpn.start(App.I, c) } else {
            refused = true
            if (Panel.state?.vpnMode == "allow") Store.vpnUser = false
            KxVpn.denied()
        }
    }
}
