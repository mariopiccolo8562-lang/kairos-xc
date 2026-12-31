package com.kairos.xc

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Impostazioni essenziali: account, collegare un'altra TV, profili, playlist, VPN, liste, aggiornamenti */
class SettingsActivity : BaseActivity() {
    private lateinit var rows: LinearLayout
    private var syncSub: TextView? = null
    private var wasRunning = false
    // durante l'aggiornamento cambia solo la riga «Aggiorna liste» (niente sfarfallio del cursore)
    // aggiornamento chiesto dal pannello (Sync.quiet): mentre è in corso la schermata non cambia
    private val syncL: () -> Unit = {
        if (!isFinishing && !(Sync.running && Sync.quiet)) {
            if (Sync.running == wasRunning) syncSub?.text = syncText() else build()
        }
    }

    private fun syncText(): String = when {
        Sync.running && !Sync.quiet -> "In corso… ${Sync.pct}%" // quello chiesto dal pannello non si mostra
        Sync.error.isNotEmpty() -> "Ultimo tentativo non riuscito: " + Sync.error
        Store.syncAt > 0 -> "Ultimo aggiornamento alle " + Ui.hm(Store.syncAt)
        else -> "Scarica di nuovo canali, film e serie"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        rows = findViewById(R.id.rows)
        findViewById<View>(R.id.back).setOnClickListener { finish() }
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing) return
        Sync.listen(syncL)
        build()
        rows.getChildAt(0)?.requestFocus()
    }

    override fun onPause() {
        super.onPause()
        Sync.unlisten(syncL)
    }

    override fun onStateChanged() { build() }

    private fun build() {
        val s = Panel.state ?: return
        val a = s.account
        val focusedIdx = (0 until rows.childCount).firstOrNull { rows.getChildAt(it).hasFocus() } ?: -1
        rows.removeAllViews()

        val pr = K.profile()
        val name = pr?.name ?: s.name.ifEmpty { "Il mio account" }
        Ui.avatar(findViewById(R.id.avatar), name, pr?.avatar ?: "a1", 26)
        findViewById<TextView>(R.id.accName).text = name
        val lines = ArrayList<String>()
        lines.add(if (s.expires.isEmpty()) "Abbonamento attivo" else "Scadenza: " + Ui.date(s.expires))
        if (a != null) lines.add(if (a.maxConn >= 999) "Dispositivi: ${a.conns.size} (illimitati)" else "Dispositivi: ${a.conns.size} di ${a.maxConn}")
        if (a != null && !a.primary && a.owner.isNotEmpty()) lines.add("Collegato a: " + a.owner)
        lines.add("Codice TV: " + Store.code)
        lines.add(getString(R.string.app_name) + " " + BuildConfig.VERSION_NAME + (if (App.lite) " · modalità leggera" else ""))
        findViewById<TextView>(R.id.accInfo).text = lines.joinToString("\n")

        if (a != null && a.primary && s.perm("link")) {
            row(R.drawable.ic_link, "Collega un'altra TV", "Genera un codice a 6 cifre da scrivere sulla nuova TV", if (a.maxConn >= 999) "${a.conns.size}/∞" else "${a.conns.size}/${a.maxConn}") { linkCode() }
        }
        if (K.profilesOn()) {
            row(R.drawable.ic_user, "Profili", "Chi guarda, profili bambini", pr?.name ?: "") {
                open(ProfilesActivity::class.java) { putExtra("fromSettings", true) }
            }
        }
        if (K.canSwitchPl()) {
            val cur = K.active().firstOrNull()
            val serverName = cur?.takeIf { it.alts.isNotEmpty() }?.let { Portals.name(it, Portals.host(it)) }.orEmpty()
            val modeName = when (cur?.mode) { "main" -> "sempre il principale"; "alt" -> "sempre la riserva"; "rot" -> "rotazione per dispositivo"; else -> "automatico" }
            val subtitle = if (serverName.isNotEmpty()) "${cur?.name} · $serverName ($modeName)" else cur?.name.orEmpty()
            row(R.drawable.ic_layers, "Portale", "Scegli il server da usare", subtitle) { choosePl() }
        }
        // DNS cifrato: lo decide il fornitore dal pannello; qui si vede lo stato e, se non è partito, si riprova
        if (Remote.sdns) row(R.drawable.ic_shield, "DNS cifrato", "Scelto dal tuo fornitore", if (KxVpn.state == "on") "Protetto dalla VPN" else DnsShield.message) {
            if (DnsShield.state != "on" && KxVpn.state != "on") { DnsShield.retry(); Vpns.apply(this); App.main.postDelayed({ if (!isFinishing) build() }, 1500) }
        }
        if (s.vpnMode != "off" && s.vpnConf.isNotEmpty()) {
            if (s.vpnMode == "force") row(R.drawable.ic_shield, "VPN", KxVpn.message.ifEmpty { "Attivata dal tuo fornitore" }, "Sempre attiva") {
                // spenta per un permesso negato o un errore: si riprova
                if (KxVpn.state != "on") { Vpns.retry(); Vpns.apply(this); App.main.postDelayed({ if (!isFinishing) build() }, 1500) }
            }
            else if (s.perm("vpn")) row(R.drawable.ic_shield, "VPN", KxVpn.message.ifEmpty { "Protegge la connessione dell'app" }, if (Store.vpnUser) "Attiva" else "Spenta") {
                Store.vpnUser = !Store.vpnUser
                if (Store.vpnUser) Vpns.retry()
                Vpns.apply(this)
                App.main.postDelayed({ if (!isFinishing) build() }, 1500)
                build()
            }
        }
        if (s.messages.isNotEmpty()) {
            row(R.drawable.ic_mail, "Messaggi", "Avvisi del tuo fornitore", s.messages.size.toString()) {
                Ui.dialog(this, "Messaggi", s.messages.joinToString("\n\n") { (if (it.title.isNotEmpty()) it.title + "\n" else "") + it.body })
            }
        }
        wasRunning = Sync.running
        syncSub = row(R.drawable.ic_refresh, "Aggiorna liste", syncText(), "") { Sync.force(); build() }
        // guida XMLTV in più, messa dal cliente (se il fornitore lo permette): riempie i canali che la guida del server non copre
        if ((Panel.state ?: Panel.loadCached())?.perm("epgUrl") != false) {
            row(R.drawable.ic_tv, "Guida XMLTV esterna", "Un indirizzo XMLTV in più per i canali senza guida", if (Store.externalEpgUrl.isBlank()) "Non impostata" else "Configurata") {
                Ui.input(this, "Guida XMLTV esterna", "Indirizzo http:// o https:// (vuoto = nessuna)", false, Store.externalEpgUrl) { value ->
                    val url = value.trim()
                    if (url.isNotEmpty() && !url.startsWith("http://", true) && !url.startsWith("https://", true)) {
                        Ui.toast("Inserisci un indirizzo http:// o https://")
                    } else {
                        Store.externalEpgUrl = url
                        Store.clearEpgBuild()
                        Epg.syncCompleted(K.active())
                        Ui.toast(if (url.isEmpty()) "Guida esterna tolta" else "Guida esterna salvata: si carica in sottofondo")
                        build()
                    }
                }
            }
        }
        val section = TextView(this).apply {
            text = "Lettore"
            textSize = 18f
            setTextColor(androidx.core.content.ContextCompat.getColor(this@SettingsActivity, R.color.text2))
            setPadding(Ui.dp(this@SettingsActivity, 8), Ui.dp(this@SettingsActivity, 16), 0, Ui.dp(this@SettingsActivity, 4))
        }
        rows.addView(section)
        playerSetting("o.engLive", "Lettore TV in diretta", "auto", listOf("auto", "exo", "vlc"))
        playerSetting("o.liveFmt", "Formato TV in diretta", "auto", listOf("ts", "hls", "auto"))
        playerSetting("o.engMovie", "Lettore film", "auto", listOf("auto", "exo", "vlc"))
        playerSetting("o.engSeries", "Lettore serie", "auto", listOf("auto", "exo", "vlc"))
        playerSetting("o.hw", "Decodifica", "auto", listOf("auto", "on", "off"))
        playerSetting("o.adaptQ", "Qualità adattiva", "true", listOf("true", "false"))
        playerSetting("o.drainQ", "Discesa anticipata", "true", listOf("true", "false"))
        playerSetting("p.quality", "Qualità video", "auto", listOf("auto", "max", "1080", "720", "480"))
        playerSetting("p.start", "Scorta prima di partire (TV in diretta)", "auto", listOf("auto", "3", "5", "6", "7", "8"))
        playerSetting("p.solid", "Tolleranza ai cali del server (TV in diretta)", "off", listOf("off", "on"))
        playerSetting("p.buffer", "Buffer", "mt", listOf("fast", "balanced", "stable", "mt"))
        // bloccata anche senza il permesso «lite» del cliente: la decide il fornitore (quella imposta, altrimenti automatica)
        val liteFixed = Remote.imposed("lite") || !K.liteAllowed()
        val liteVal = when (Store.liteMode) { "on" -> "Sempre"; "max" -> "Leggerissima"; "off" -> "Mai"; else -> "Automatica" } + (if (liteFixed) " · fornitore" else "")
        row(R.drawable.ic_bolt, "Modalità leggera", "Per chiavette e TV vecchie: niente animazioni, immagini e memoria ridotte", liteVal) { if (liteFixed) Ui.toast("Impostazione scelta dal tuo fornitore") else chooseLite() }
        // 4.1.38 «Lista ridotta» ([Unite]): la decide il fornitore dal pannello. Solo nelle prove si cambia anche da qui, e si legge che cosa è stato unito
        if (BuildConfig.PROVA) {
            val fixed = Remote.imposed("x.unisci")
            row(R.drawable.ic_layers, "Lista dei canali (prova)", "Ridotta: cartelle doppie unite e ogni canale una volta", (if (Unite.now()) "Ridotta" else "Completa") + if (fixed) " · fornitore" else "") {
                Ui.choose(this, "Lista dei canali", arrayOf("Ridotta", "Completa", "Quali cartelle ha unito"), if (Unite.now()) 0 else 1) { i ->
                    if (i == 2) showUnited()
                    else if (fixed) Ui.toast("Impostazione scelta dal tuo fornitore")
                    else { Store.setPlayerOption("x.unisci", if (i == 0) "on" else "off"); build() }
                }
            }
        }
        if (Area.on()) row(R.drawable.ic_shield, Area.NAME, "Si apre con il PIN", "") { Area.enter(this) }
        val upd = Updater.pending
        // «Aggiornamenti app» decisi dal pannello (UpdGate, 6 dicembre 2026): con «Bloccati» o «Solo con il mio via» niente controllo
        // manuale, si legge «Aggiornamenti gestiti dal fornitore»; una versione già arrivata col via del fornitore si installa come sempre
        val updMode = Store.updMode
        row(R.drawable.ic_refresh, "Aggiornamenti dell'app", if (upd != null) "Versione installata " + BuildConfig.VERSION_NAME + (if (Updater.ready != null) " · scaricata la " else " · pronta la ") + upd.ver else UpdGate.settingsHint(updMode, BuildConfig.VERSION_NAME), if (upd != null) (if (Updater.ready != null) "Installa" else "Aggiorna") else "") {
            if (upd != null) Updater.download(this, upd.url)
            else if (!UpdGate.manualCheck(updMode)) Ui.toast(UpdGate.MANAGED)
            else { Ui.toast("Controllo…"); bg { Updater.check(this) } }
        }
        val bgVal = (if (Store.bgUpdate) "Sì" else "No") + (if (Remote.imposed("bgupd")) " · fornitore" else "")
        row(R.drawable.ic_refresh, "Aggiornamenti in background", "La versione nuova si scarica da sola su Wi-Fi o cavo: a te resta solo «Installa»", bgVal) {
            if (Remote.imposed("bgupd")) Ui.toast("Impostazione scelta dal tuo fornitore")
            else { Store.bgUpdate = !Store.bgUpdate; Ui.toast(if (Store.bgUpdate) "La versione nuova si scaricherà da sola" else "Scaricheremo la versione nuova solo quando accetti"); build() }
        }
        row(R.drawable.ic_info, "Privacy e condizioni", "Informativa del tuo fornitore", "") {
            bg { val t = Panel.privacyText(); ui { Ui.dialog(this, "Privacy e condizioni", t.ifEmpty { "Nessuna informativa disponibile." }) } }
        }
        if (focusedIdx >= 0) rows.getChildAt(focusedIdx.coerceAtMost(rows.childCount - 1))?.requestFocus()
    }

    private fun showUnited() {
        val pls = K.activeIds()
        bg {
            val l = try { Db.united(pls) } catch (_: Exception) { emptyList() }
            ui {
                if (!isFinishing) Ui.dialog(this, if (l.isEmpty()) "Cartelle unite" else "Cartelle unite: ${l.size}",
                    if (l.isEmpty()) "In questa lista non ci sono cartelle doppie." else l.joinToString("\n") { it.first + "  ←  " + it.second.joinToString(" + ") })
            }
        }
    }

    private fun row(icon: Int, title: String, sub: String, value: String, click: (() -> Unit)?): TextView {
        val v = LayoutInflater.from(this).inflate(R.layout.item_setting, rows, false)
        v.findViewById<ImageView>(R.id.icon).setImageResource(icon)
        v.findViewById<TextView>(R.id.title).text = title
        v.findViewById<TextView>(R.id.sub).text = sub
        v.findViewById<TextView>(R.id.value).text = value
        if (click != null) v.setOnClickListener { click() }
        rows.addView(v)
        return v.findViewById(R.id.sub)
    }

    private fun playerSetting(key: String, title: String, default: String, options: List<String>) {
        val value = Remote.player(key, default)
        val imposed = Remote.value(key) != null
        val labels = when (key) {
            "o.engLive", "o.engMovie", "o.engSeries" -> mapOf("auto" to "Automatico (ExoPlayer, poi VLC)", "exo" to "ExoPlayer", "vlc" to "VLC")
            "o.hw" -> mapOf("auto" to "Automatica", "on" to "Hardware", "off" to "Software")
            "p.solid" -> mapOf("off" to "Spenta", "on" to "Accesa")
            "p.start" -> mapOf("auto" to "Automatica", "3" to "3 secondi", "5" to "5 secondi", "6" to "6 secondi", "7" to "7 secondi", "8" to "8 secondi")
            "o.liveFmt" -> mapOf("ts" to "TS", "hls" to "HLS", "auto" to "Automatico")
            "o.adaptQ", "o.drainQ" -> mapOf("true" to "Sì", "false" to "No")
            "p.quality" -> mapOf("auto" to "Automatica", "max" to "Massima", "1080" to "1080p", "720" to "720p", "480" to "480p")
            else -> mapOf("fast" to "Piccolo (veloce)", "balanced" to "Normale", "stable" to "Grande (stabile)", "mt" to "Come MirkoTeam")
        }
        val allowed = Remote.allow(key)?.filter { it in options } ?: options
        val shown = labels[value] ?: value
        row(R.drawable.ic_tv, title, "", shown + if (imposed) " · fornitore" else "") {
            if (imposed) Ui.toast("Impostazione scelta dal tuo fornitore")
            else {
                val choices = allowed.ifEmpty { options }
                Ui.choose(this, title, choices.map { labels[it] ?: it }.toTypedArray(), choices.indexOf(value).coerceAtLeast(0)) { i ->
                    Store.setPlayerOption(key, choices[i])
                    build()
                }
            }
        }
    }

    private fun linkCode() {
        bg {
            val r = try { Panel.linkCode() } catch (e: Exception) { ui { Ui.dialog(this, "Collega un'altra TV", e.message ?: "Errore") }; return@bg }
            ui {
                Ui.bigCode(this, "Collega un'altra TV", r.optString("pin").chunked(3).joinToString(" "),
                    "Sulla nuova TV apri l'app, scegli «Collega con codice a 6 cifre» e scrivi questo codice.\nVale 10 minuti e si usa una volta sola.")
            }
        }
    }

    private fun choosePl() {
        val all = K.playlists()
        val cur = K.active().firstOrNull()?.id
        Ui.choose(this, "Portale", all.map { it.name }.toTypedArray(), all.indexOfFirst { it.id == cur }) { i ->
            if (all[i].id == cur) return@choose
            if (cur != null) Store.plPrev = cur
            Store.plChoice = all[i].id
            Sync.start() // si scarica solo se le liste di quel portale non ci sono già
            build()
        }
    }

    private fun choosePreview() {
        val opts = arrayOf("Al primo OK (consigliata): il secondo OK apre lo schermo intero", "Spenta: OK apre subito lo schermo intero")
        val keys = arrayOf("click", "off")
        Ui.choose(this, "Anteprima nella lista canali", opts, if (Store.preview == "off") 1 else 0) { i ->
            Store.preview = keys[i]
            build()
        }
    }

    private fun chooseLite() {
        val opts = arrayOf("Automatica (consigliata)", "Sempre attiva", "Leggerissima: liste senza loghi, canali in HD", "Mai")
        val keys = arrayOf("auto", "on", "max", "off")
        Ui.choose(this, "Modalità leggera", opts, keys.indexOf(Store.liteMode).coerceAtLeast(0)) { i ->
            val wasMax = App.max
            Store.liteMode = keys[i]
            App.lite = App.I.detectLite()
            App.max = Store.liteMode == "max"
            Ui.toast(when {
                App.max -> "Leggerissima attiva"
                App.lite -> "Modalità leggera attiva"
                else -> "Modalità leggera spenta"
            })
            // la memoria per le immagini si sceglie all'avvio: con «Leggerissima» si avvisa di riaprire l'app
            if (App.max != wasMax) Ui.dialog(this, "Modalità leggera", "Per liberare tutta la memoria chiudi e riapri Kairos XC.")
            build()
        }
    }
}
