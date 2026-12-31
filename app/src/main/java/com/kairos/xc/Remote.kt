package com.kairos.xc

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import org.json.JSONObject
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Controllo remoto dal pannello Kairos Control.
 * - Impostazioni imposte (rc): arrivano con l'apertura (register) e con ogni battito; vincono su quelle scelte
 *   nell'app, che le mostra come «scelte dal fornitore». Oggi: modalità leggera, anteprima canali, aggiornamento in background,
 *   riquadro della qualità nel lettore (vedi [QBox]).
 * - Comandi (cmds): riavvia, svuota cache e riavvia, aggiorna liste, apri impostazioni, aggiorna l'app, speed test, permesso
 *   per gli aggiornamenti, reimposta PIN, chiudi. L'app li esegue e li conferma al pannello (POST /api/player/cmd); il pannello
 *   li rimanda a ogni battito finché non arriva la conferma: doppioni, attese e comandi già eseguiti li tiene [CmdBook].
 *   Durante la visione liste, permesso e speed test aspettano la chiusura del lettore (lo speed test anche la fine
 *   dell'anteprima nella lista canali) senza conferma; poi partono e si confermano.
 *   I comandi sono invisibili al cliente: nessun avviso, nessun messaggio che citi il fornitore o il pannello. Si vede solo
 *   ciò che per natura si vede: riavvio, chiusura, impostazioni aperte, schermata del permesso di Android (con una riga
 *   neutra), proposta di aggiornamento e, dopo «Reimposta PIN», la scelta del PIN nuovo (il blocco non resta a 0000 in silenzio).
 *   Dal 10 dicembre 2026 anche «ask» (domanda del fornitore con 2-3 risposte, a video per natura) e «diag» (riga di
 *   diagnostica, invisibile): vedi [Assist]. Gli argomenti dei comandi arrivano nel campo «a».
 * - L'app riporta le sue impostazioni attuali (cfg) e la versione della configurazione applicata (rcv).
 */
object Remote {
    private val playerValues = mapOf(
        // locandine dei titoli di tendenza dentro i cerchi della Home (13 novembre 2026)
        "o.homeArt" to listOf("on", "off"),
        "o.simple" to listOf("off", "on"), // «Modalità semplice (come MirkoTeam)», 1 dicembre 2026: spenta di serie
        "epg2" to listOf("on", "off"), // «Guida TV di riserva» (21 novembre 2026), accesa di serie
        "o.engLive" to listOf("auto", "exo", "vlc"),
        "o.engMovie" to listOf("auto", "exo", "vlc"),
        "o.engSeries" to listOf("auto", "exo", "vlc"),
        "o.hw" to listOf("auto", "on", "off"),
        "o.adaptQ" to listOf("true", "false"),
        "o.drainQ" to listOf("true", "false"),
        "p.quality" to listOf("auto", "max", "1080", "720", "480"),
        "p.buffer" to listOf("fast", "balanced", "stable", "mt"), // 3.5.3: «mt» = Come MirkoTeam (Players.mtBuf)
        // «Scorta prima di partire» (14 dicembre 2026): secondi di video da parte, decisi dal titolare; auto = come sempre (p.buffer)
        "p.start" to listOf("auto", "3", "5", "6", "7", "8"),
        // «Tolleranza ai cali del server» (14 dicembre 2026), spenta di serie: vedi [Solid]
        "p.solid" to listOf("off", "on"),
        // «Visione stabile» (4.1.12, 18 dicembre 2026; il titolare: «la scorta della Pro posso scegliere io»): voce «x.stab», le scelte della «stab»
        // della Kairos Pro, spenta di serie. q = senza scorta; 10/20/30 = secondi di scorta, riempimento veloce (3%) o dolce (l, 1%)
        // 4.1.21: il profilo lo dice il pannello (mt = come MirkoTeam, mxp = come MaxPlayer); assente = si riconosce dalle voci ([Modo.of])
        "x.mode" to listOf("mt", "mxp"),
        // 4.1.24 «come le app vere»: con uno dei due profili, stesso indirizzo dopo un errore, riattacco subito se il server chiude, mai
        // fermi per la rete, anteprima sul canale scelto (vedi [Vero]). Spenta finché il pannello non manda «on»
        "x.vero" to listOf("off", "on"),
        // 4.1.25 (prova) «Film stabili»: film e serie ripartono dopo un blocco con la scorta che serve per non fermarsi subito di nuovo, e
        // tengono da parte più video (vedi [Film]). Spenta finché il pannello non manda «on»
        "x.film" to listOf("off", "on"),
        // 4.1.25 (prova) «Partite fluide»: schermo a 50 Hz se la TV li ha, e diretta HLS a velocità fissa (vedi [Fluid]). Spenta finché il
        // pannello non manda «on»
        "x.fluid" to listOf("off", "on"),
        // 4.1.26 (prova) «Immagine ferma: rimedi veri»: con uno dei due profili l'immagine ferma ha rimedi diversi a ogni riapertura e un
        // canale già visto non finisce più in «Canale non disponibile» (vedi [Fermo]). Accesa di serie: il pannello la spegne con «off»
        "x.fermo" to listOf("on", "off"),
        // 4.1.38 «Lista ridotta»: cartelle doppie unite e ogni canale una volta (vedi [Unite]). Accesa di serie: con «off» il pannello dà la lista completa
        "x.unisci" to listOf("on", "off"),
        "x.unico" to listOf("on", "off"), // 4.1.14: l'anteprima si allarga a schermo intero senza riaprire il canale (PvLend)
        "x.stab" to listOf("off", "q", "10", "10l", "20", "20l", "30", "30l"),
        // «Formato TV in diretta» (10 dicembre 2026, come nella Ultimate): auto = come sempre (prima TS, HLS di scorta, poi
        // il formato che ha funzionato sul canale, FmtPref); ts / hls = si parte sempre da quel formato, l'altro resta la scorta
        "o.liveFmt" to listOf("ts", "hls", "auto"),
    )
    @Volatile private var cache: JSONObject? = null
    @Volatile private var cacheRaw: String? = null

    fun rc(): JSONObject {
        val raw = Store.rcJson
        if (raw != cacheRaw || cache == null) { cacheRaw = raw; cache = try { if (raw.isEmpty()) JSONObject() else JSONObject(raw) } catch (_: Exception) { JSONObject() } }
        return cache!!
    }
    private fun str(k: String): String? = rc().optString(k, "").ifEmpty { null }
    /** titoli separatore del fornitore («----NOME----») nascosti in diretta, film e serie (voce «o.sep»: off = si vedono) */
    val hideSep: Boolean get() = str("o.sep") != "off"
    /** modalità leggera imposta dal pannello (auto | on | max | off), null = decide il cliente */
    val lite: String? get() = str("lite")?.takeIf { it == "auto" || it == "on" || it == "max" || it == "off" }
    /** anteprima canali imposta dal pannello (click | off) */
    val preview: String? get() = str("preview")?.takeIf { it == "click" || it == "off" }
    /** DNS cifrato deciso dal pannello (voce «sdns»: on | off). Vuoto = spento: non è una scelta del cliente (vedi [DnsShield]) */
    val sdns: Boolean get() = str("sdns") == "on"
    /** aggiornamento in background imposto dal pannello (on | off) */
    val bgUpdate: Boolean? get() = str("bgupd")?.let { if (it == "on") true else if (it == "off") false else null }
    /** aggiornamento obbligatorio deciso dal pannello: giorni di grazia dal primo avviso, null = il cliente può rimandare */
    val forceDays: Int? get() = when (str("force")) { "now" -> 0; "3d" -> 3; "7d" -> 7; else -> null }
    /** finestra «Privacy e condizioni»: skip = il fornitore ha deciso di non mostrarla */
    val privacy: String? get() = str("privacy")?.takeIf { it == "show" || it == "skip" }
    /** riquadro della qualità nel lettore (voce «qbox»): off = mai, noq = senza la sigla, full = come sempre (vedi [QBox]) */
    val qbox: String get() = QBox.mode(str("qbox"))
    /** «Area riservata» (4.1.13): accesa di serie, «off» dal pannello = niente voce e niente contenuti per adulti (vedi [Area]) */
    val areaOn: Boolean get() = str("x.area") != "off"
    /** parti di nome delle categorie per adulti che l'app non riconosce da sola (voce «x.areaCat») */
    val areaCats: String get() = if (rc().isNull("x.areaCat")) "" else rc().optString("x.areaCat", "")
    /** 4.1.17: temi, «Chiedi al fornitore» e chiusura da sola. Nelle versioni ufficiali li accende il pannello, TV per TV */
    val temi: Boolean get() = Temi.on(str("x.temi"), BuildConfig.PROVA)
    /** 4.1.18: tema deciso dal titolare («id|stile|versione|impronta|bloccato», vedi [Temi.parse]); null = nessuno */
    val tema: String? get() = str("tema")
    val chiedi: Boolean get() = str("x.chiedi") == "on"
    val idleMin: Int get() = Idle.minutes(str("x.idle"), BuildConfig.PROVA)
    fun imposed(k: String): Boolean = str(k) != null
    /** voce accesa dal pannello (on) */
    fun flag(k: String): Boolean = str(k) == "on"
    fun value(k: String): String? {
        val values = playerValues[k] ?: return null
        return rc().opt(k)?.toString()?.takeIf { it in values }
    }
    fun allow(k: String): List<String>? {
        val values = playerValues[k] ?: return null
        val a = rc().optJSONArray("$k:allow") ?: return null
        return (0 until a.length()).mapNotNull { a.opt(it)?.toString()?.takeIf { v -> v in values } }.distinct().takeIf { it.isNotEmpty() }
    }
    fun eff(k: String, stored: String?, default: String): String {
        value(k)?.let { return it }
        val allowed = allow(k) ?: return stored?.takeIf { it in (playerValues[k] ?: emptyList()) } ?: default
        return stored?.takeIf { it in allowed } ?: default.takeIf { it in allowed } ?: allowed.first()
    }
    fun player(k: String, default: String): String = eff(k, Store.playerOption(k, default), default)
    fun engineKey(kind: String): String = when (kind) { "live" -> "o.engLive"; "series" -> "o.engSeries"; else -> "o.engMovie" }
    fun engine(kind: String): String = player(engineKey(kind), "auto")
    /** «Modalità semplice (come MirkoTeam)», decisa dal titolare nel pannello (1 dicembre 2026): il canale si apre e si lascia
     *  andare; sui blocchi si riprova lo stesso indirizzo prima di cambiare versione, formato o DNS (linee con 1 connessione) */
    fun simple(): Boolean = player("o.simple", "off") == "on"
    /** «Scorta prima di partire», solo TV in diretta: secondi (3, 5, 6, 7, 8), 0 = automatica (vedi [Players.secBuf]) */
    fun startSec(): Int = (player("p.start", "auto").toIntOrNull() ?: 0).let { if (it in 1..7 && WifiWatch.boost) 8 else it } // 4.0.0: Wi-Fi debole → 8 s
    fun solid(): Boolean = player("p.solid", "off") == "on"
    /** «Visione stabile» (voce «stab», come la Pro): accesa? Vedi [Steady] */
    fun stabOn(): Boolean = player("x.stab", "off") != "off"
    /** secondi di scorta (10, 20, 30); 0 = spenta o «senza scorta» */
    fun stabSec(): Int = Steady.sec(player("x.stab", "off"))
    /** riempimento: 1 = dolce (1%), 3 = veloce (3%) */
    fun stabPct(): Int = if (player("x.stab", "off").endsWith("l")) 1 else 3
    /** «Formato TV in diretta»: ts | hls | auto (di serie, il comportamento di sempre) */
    fun liveFmt(): String = player("o.liveFmt", "auto")
    /** nome con cui l'app si presenta al server delle linee, alle guide e allo speed test (voce «o.ua» del pannello; vuoto = quello
     *  anonimo [Http.UA], dalla 3.5.0 anche per le liste scaricate con Http.open); solo caratteri ASCII stampabili */
    fun streamUa(): String {
        val r = rc()
        val v = if (r.isNull("o.ua")) "" else r.optJSONArray("o.ua")?.let { a -> (0 until a.length()).joinToString(", ") { a.optString(it) } } ?: r.optString("o.ua", "")
        return v.filter { it.code in 32..126 }.trim().take(80).ifEmpty { Http.UA }
    }

    /** permesso di Android «Installa app sconosciute» (serve per installare gli aggiornamenti): nessuna app può darselo da sola */
    fun canInstall(): Boolean = Build.VERSION.SDK_INT < 26 || App.I.packageManager.canRequestPackageInstalls()
    /**
     * Schermata del permesso (o, se manca, quelle di sicurezza o generali di Android) con il suggerimento [hint] a video:
     * false = non se n'è aperta nessuna.
     */
    /** solo la schermata giusta del permesso; false = questo dispositivo non ce l'ha */
    fun openInstallExact(): Boolean = try {
        App.I.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + App.I.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Ui.toast("Attiva «Consenti da questa fonte», poi premi INDIETRO"); true
    } catch (_: Exception) { false }

    fun openInstallPerm(hint: String = "Attiva «Consenti da questa fonte», poi premi INDIETRO"): Boolean {
        Ui.toast(hint)
        val tries = listOf(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + App.I.packageName)), Intent(Settings.ACTION_SECURITY_SETTINGS), Intent(Settings.ACTION_SETTINGS))
        for (i in tries) { try { App.I.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true } catch (_: Exception) {} }
        return false
    }

    /** nuova configurazione dal pannello: si salva; se cambia la modalità leggera l'app si riavvia (mai durante la visione) */
    fun apply(rc: JSONObject?, rcv: String) {
        val raw = rc?.toString() ?: ""
        if (raw == Store.rcJson && rcv == Store.rcv) return
        val liteBefore = Store.liteMode
        Store.rcJson = raw
        Store.rcv = rcv
        cacheRaw = null
        ui {
            val wasLite = App.lite
            val wasMax = App.max
            App.lite = App.I.detectLite()
            App.max = Store.liteMode == "max"
            if (Store.liteMode != liteBefore && (App.lite != wasLite || App.max != wasMax) && !App.isPlayer(App.top)) restart()
            else (App.top as? BaseActivity)?.stateChanged()
        }
    }
    fun applyRaw(rcStr: String?, rcv: String) {
        if (rcStr == null) return
        apply(try { JSONObject(rcStr) } catch (_: Exception) { JSONObject() }, rcv)
        if (Area.sig() != Store.areaSig) bg { try { Area.recheck() } catch (t: Throwable) { Log.w("KairosXC", "area", t) } }
    }

    /** impostazioni attuali dell'app, con le stesse chiavi del pannello */
    fun snapshot(): JSONObject = snapshot0().also { o ->
        // ROTAX visibile (16 dicembre 2026): quale DNS usa ogni lista e l'ultimo cambio (vedi PortalReach.report)
        try { PortalReach.report().takeIf { it.isNotEmpty() }?.let { o.put("_rx", it) }; Store.rotaxLast.takeIf { it.isNotEmpty() }?.let { o.put("_rxl", it.take(60)) } } catch (_: Throwable) {}
        // 3.6.21: «Velocizza la tua app» per il pannello: on = in uso, undo = il cliente ha scelto «Come prima», wait = non ancora partito
        try { o.put("_tu", if (Tune.applied) "on" else if (Tune.undone) "undo" else "wait") } catch (_: Throwable) {}
        // 3.6.21: «avvio sicuro» scattato (quando): il pannello lo mostra
        try { Store.safeBootAt.takeIf { it > 0 }?.let { o.put("_sb", it) } } catch (_: Throwable) {}
        try { o.put("_rg", Regole.tell()) } catch (_: Throwable) {} // 4.1.31: versione delle regole dal pannello, e quelle che qui sono andate male
    }

    private fun snapshot0(): JSONObject = JSONObject()
        .put("lite", Store.liteMode)
        .put("liteOn", if (App.max) "max" else if (App.lite) "on" else "off")
        .put("preview", Store.preview)
        .put("bgupd", if (Store.bgUpdate) "on" else "off")
        .put("o.engLive", player("o.engLive", "auto"))
        .put("o.engMovie", player("o.engMovie", "auto"))
        .put("o.engSeries", player("o.engSeries", "auto"))
        .put("o.hw", player("o.hw", "auto"))
        .put("o.adaptQ", player("o.adaptQ", "true"))
        .put("o.drainQ", player("o.drainQ", "true"))
        .put("p.quality", player("p.quality", "auto"))
        .put("p.buffer", player("p.buffer", "mt"))
        .put("x.stab", player("x.stab", "off"))
        .put("x.area", if (areaOn) "on" else "off")
        .put("_pin", if (Area.pinIsDefault()) "0" else "1") // Area riservata: 0 = ancora 0000. Mai il PIN
        .put("p.start", player("p.start", "auto"))
        .put("x.mode", when (Modo.now()) { Modo.MIRKO -> "mt"; Modo.MAX -> "mxp"; else -> "off" })
        .put("x.vero", if (Vero.now()) "on" else "off") // 4.1.24: «on» solo se la voce è arrivata dal pannello e c'è uno dei due profili
        .put("x.film", if (Film.now()) "on" else "off") // 4.1.25: «on» solo se la voce è arrivata dal pannello
        .put("x.fluid", if (Fluid.now()) "on" else "off")
        .put("x.fermo", if (Fermo.now() && Modo.now() != Modo.OFF) "on" else "off") // 4.1.26: accesa di serie con uno dei due profili; «off» se lo dice il pannello
        .put("_hz", FluidScreen.tag) // schermo: «60/50» = a 60 Hz con i 50 disponibili, «60» = solo 60, «50» = già a 50 (un dato della TV, non un errore)
        .put("p.solid", player("p.solid", "off"))
        .put("o.liveFmt", liveFmt())
        .put("theme", Temi.now.id)
        .put("x.unisci", if (Unite.now()) "on" else "off")
        .put("x.temi", if (temi) "on" else "off").put("x.chiedi", if (chiedi) "on" else "off").put("x.idle", if (idleMin > 0) "$idleMin" else "off")
        .put("inst", if (canInstall()) "on" else "off")

    /* ---------------- comandi ---------------- */

    /** riavvio e chiusura aspettano la conferma al pannello al massimo così */
    private const val ACK_WAIT_MS = 3_000L

    /** registro dei comandi (solo sul thread principale): gli esiti degli ultimi 30 tornano dal disco */
    private val book by lazy { CmdBook(Store.cmdDone) }
    /** conferme al pannello in fila su un thread loro: non aspettano dietro ad archivio, immagini o scaricamenti */
    private val ackPool = Executors.newSingleThreadExecutor { r -> Thread(r, "kx-cmd").apply { isDaemon = true } }
    /** riavvio o chiusura in corso: i comandi che arrivano ora li rimanda il pannello dopo la riapertura */
    private var closing = false
    /** argomenti dei comandi non ancora conclusi (solo thread principale): id → «a» del pannello, al massimo 20 */
    private val args = object : LinkedHashMap<Long, JSONObject>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, JSONObject>?): Boolean = size > 20
    }
    /** comandi «speed» che aspettano la misura in corso (una sola alla volta) */
    private val speedIds = ArrayList<Long>()

    private fun now(): Long = SystemClock.elapsedRealtime()

    /** risposta del battito (thread di rete): configurazione e comandi */
    fun onBeat(j: JSONObject) {
        if (j.has("rc")) applyRaw(j.optString("rc"), j.optString("rcv"))
        // 4.1.31: regole nuove dal pannello, solo quando questa TV non le ha già
        try { if (j.has("reg")) Regole.arrive(j.optJSONObject("reg"), App.viewing(), System.currentTimeMillis()); Regole.beat(App.viewing(), System.currentTimeMillis()) } catch (t: Throwable) { Log.w("KairosXC", "reg", t) }
        // «Pulizia automatica» del pannello (voce «clean», ogni tot giorni): mai mentre si guarda (vedi AutoClean)
        try { AutoClean.tick(App.I, str("clean"), Pulse.watching != null || App.isPlayer(App.top)) } catch (_: Throwable) {}
        // «Invia aggiornamento» dal pannello (o aggiornamento automatico scelto dal fornitore)
        if (j.has("chat")) Chat.beat(j.optLong("chat", 0))
        val upd = j.optLong("upd", 0)
        if (upd > 0 && upd != Store.updSeen) { Store.updSeen = upd; Updater.fromPanel() }
        val cmds = j.optJSONArray("cmds") ?: return
        val list = ArrayList<Triple<Long, String, JSONObject?>>()
        for (i in 0 until cmds.length()) { val c = cmds.optJSONObject(i) ?: continue; list.add(Triple(c.optLong("id"), c.optString("c"), cmdArgs(c))) }
        if (list.isNotEmpty()) ui {
            for ((id, c, a) in list) {
                // argomenti del comando («a», es. la domanda di «ask»): tenuti per id finché il comando non è concluso
                if (a != null && book.doneOf(id) == null) args[id] = a
                arrive(id, c)
            }
        }
    }

    /** argomenti «a» di un comando: oggetto JSON (o testo JSON), altrimenti null */
    private fun cmdArgs(c: JSONObject): JSONObject? = try {
        c.optJSONObject("a") ?: c.optString("a", "").trim().takeIf { it.startsWith("{") }?.let { JSONObject(it) }
    } catch (_: Exception) { null }

    private fun arrive(id: Long, c: String) {
        if (closing) return
        when (book.arrive(id, c, blocked(c), now())) {
            CmdBook.Act.RUN -> start(id, c)
            // già eseguito (conferma persa o riavvio prima della conferma): si conferma soltanto, con lo stesso esito
            CmdBook.Act.ACK -> book.doneOf(id)?.let { send(it) }
            CmdBook.Act.WAIT, CmdBook.Act.SKIP -> {}
        }
    }

    /** una schermata dei menu è in primo piano (non il lettore) */
    private fun menuOn(): Boolean {
        val a = App.top
        return a != null && !App.isPlayer(a) && !a.isFinishing
    }

    /** un lettore è attivo: schermo intero o anteprima nella lista canali (la banda serve al video) */
    private fun playing(): Boolean = App.isPlayer(App.top) || Players.previewing

    /**
     * Il comando [c] deve aspettare: liste e permesso finché c'è il lettore, lo speed test anche durante l'anteprima nella
     * lista canali. Nel passaggio tra due schermate (nessuna in primo piano) si aspetta l'aggancio successivo.
     */
    private fun blocked(c: String): Boolean = when (c) {
        "sync" -> !menuOn()
        "perm" -> !canInstall() && !menuOn()
        "speed" -> !menuOn() || Players.previewing
        // la domanda va su una schermata qualsiasi, anche il lettore: solo nel passaggio tra due schermate si aspetta
        "ask" -> App.top.let { it == null || it.isFinishing }
        else -> false
    }

    /**
     * Visione finita (Pulse.watch(null)) o schermata dei menu di nuovo in primo piano (BaseActivity.onResume): poco dopo, se
     * si è ancora nei menu, partono i comandi rimasti in attesa e la scelta del PIN reimpostato durante la visione.
     */
    fun idle() {
        App.main.removeCallbacks(idleR)
        App.main.postDelayed(idleR, 800)
    }

    private val idleR = Runnable {
        if (!closing && menuOn()) {
            for ((id, c) in book.release(now()) { blocked(it) }) start(id, c)
        }
    }

    private fun start(id: Long, c: String) {
        try {
            when (c) {
                "reload" -> close(id, "riavvio") { restart() }
                "cache" -> close(id, "cache svuotata", { clearAll() }) { restart() }
                // «Ripristina impostazioni default» dal pannello: le scelte del cliente tornano quelle di serie, poi l'app si riapre
                "defaults" -> close(id, "impostazioni di base ripristinate", { Store.resetSettings() }) { restart() }
                // prima il battito «vado in sfondo» (al massimo 1,5 s di attesa), poi si chiude
                "exit" -> close(id, "chiusa") { Pulse.leave(1_500) { quit() } }
                // in silenzio: niente avanzamento né errori a video (vedi Sync.quiet)
                "sync" -> { Sync.force(quiet = true); done(id, true, "liste in aggiornamento") }
                "settings" -> settings(id)
                "update" -> Updater.fromPanel { ok, info -> ui { done(id, ok, info) } }
                // la schermata di Android con una riga neutra, senza citare il pannello
                "perm" -> when {
                    canInstall() -> done(id, true, "permesso già concesso")
                    openInstallPerm("Attiva «Consenti da questa fonte» per gli aggiornamenti dell'app, poi premi INDIETRO") ->
                        done(id, true, "schermata del permesso aperta sulla TV")
                    else -> done(id, false, "schermata del permesso non disponibile su questo dispositivo")
                }
                "pin" -> pin(id)
                // «Cancella cronologia adulti» (4.1.13): su tutti i profili della TV, in silenzio; il resto della cronologia non si tocca
                "adultclr" -> thread(name = "kx-adultclr", isDaemon = true) {
                    val ok = try { Area.recheck(force = true); true } catch (t: Throwable) { Log.w("KairosXC", "adultclr", t); false }
                    ui { done(id, ok, if (ok) "cronologia adulti cancellata" else "non riuscita: riprova") }
                }
                "speed" -> speed(id)
                // domanda del fornitore con 2-3 risposte, anche sopra il lettore; mai mostrata due volte (vedi Assist)
                "ask" -> Assist.ask(id, args[id]) { ok, info -> done(id, ok, info) }
                // diagnostica: una riga con memoria, video in corso e rete (vedi Assist e DiagLine)
                "diag" -> Assist.diag { ok, info -> done(id, ok, info) }
                // «Prova le strade» (15 dicembre 2026): il server della linea senza Ponte, in modi diversi (vedi Strade)
                "strade" -> Strade.start(args[id]) { ok, info -> ui { done(id, ok, info) } }
                else -> done(id, false, "comando non supportato")
            }
        } catch (t: Throwable) {
            Log.w("KairosXC", "cmd $c", t)
            closing = false
            done(id, false, "errore: " + (t.message ?: t.javaClass.simpleName))
        }
    }

    /** esito di [id]: registrato (sul disco gli ultimi 30) e confermato al pannello */
    private fun done(id: Long, ok: Boolean, info: String) {
        args.remove(id)
        val d = book.finish(id, ok, info)
        Store.saveCmdDone(book.save())
        send(d)
    }

    /** conferma al pannello sul thread dei comandi; se non arriva il pannello rimanda il comando e si conferma di nuovo */
    private fun send(d: CmdBook.Done) {
        if (!book.sending(d.id)) return // conferma uguale già in viaggio
        ackPool.execute {
            try { Panel.cmdAck(d.id, d.ok, d.info) } catch (_: Throwable) {}
            ui { book.sent(d.id) }
        }
    }

    /**
     * Riavvio e chiusura: l'esito va sul disco subito (non in sospeso) e si aspetta la conferma al pannello, al massimo
     * [ACK_WAIT_MS]; poi [then] sul thread principale. Prima la conferma partiva in sottofondo e il processo si chiudeva dopo
     * 0,7-0,9 s: con la rete lenta non arrivava, il pannello rimandava il comando e l'app si riavviava di nuovo. Ora, se non
     * fa in tempo, il comando che torna dopo la riapertura si conferma soltanto. [work] (svuotare la cache) gira intanto.
     */
    private fun close(id: Long, info: String, work: (() -> Unit)? = null, then: () -> Unit) {
        closing = true
        App.main.removeCallbacks(idleR)
        val d = book.finish(id, true, info)
        val saved = book.save()
        thread(name = "kx-cmd-close", isDaemon = true) {
            val t0 = now()
            val acked = CountDownLatch(1)
            thread(name = "kx-cmd-ack", isDaemon = true) {
                try { Panel.cmdAck(d.id, d.ok, d.info) } catch (_: Throwable) {} finally { acked.countDown() }
            }
            try { work?.invoke() } catch (t: Throwable) { Log.w("KairosXC", "cmd", t) }
            // dopo [work]: la scrittura immediata porta sul disco anche quelle rimaste in sospeso (es. liste da riscaricare)
            try { Store.saveCmdDone(saved, now = true) } catch (_: Throwable) {}
            try { acked.await((ACK_WAIT_MS - (now() - t0)).coerceAtLeast(0L), TimeUnit.MILLISECONDS) } catch (_: InterruptedException) {}
            ui { then() }
        }
    }

    /** chiude e riapre l'app (stessa schermata iniziale di un avvio normale) */
    fun restart() {
        Store.bootFails = 0 // 4.1.31: chiusura voluta, non un avvio andato male
        val i = App.I.packageManager.getLaunchIntentForPackage(App.I.packageName) ?: Intent(App.I, ActivationActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        try { App.I.startActivity(i) } catch (t: Throwable) { Log.w("KairosXC", "restart", t); closing = false; return }
        App.main.postDelayed({ Chiusura.voluta(); exitProcess(0) }, 200)
    }

    /** chiusura decisa dall'app ([Idle]): come il comando «exit» del pannello, prima il «vado via» */
    fun exitNow() { if (closing) return; Pulse.leave(1_500) { quit() } }

    /** chiusura: tutte le schermate, poi il processo (con una schermata rimasta aperta Android riaprirebbe l'app) */
    private fun quit() {
        Store.bootFails = 0 // 4.1.31: chiusura voluta, non un avvio andato male
        val all = App.alive.toList()
        try { (App.top ?: all.lastOrNull())?.finishAffinity() } catch (_: Exception) {}
        for (a in all) try { if (!a.isFinishing) a.finish() } catch (_: Exception) {}
        App.main.postDelayed({ Chiusura.voluta(); exitProcess(0) }, 300)
    }

    /** liste, immagini e file temporanei: tutto da riscaricare */
    private fun clearAll() {
        try { Db.clear(Db.w) } catch (_: Exception) {}
        try { Store.clearSync() } catch (_: Exception) {}
        try { Img.glide().clearDiskCache() } catch (_: Throwable) {}
        try { App.I.cacheDir.deleteRecursively() } catch (_: Exception) {}
    }

    private fun settings(id: Long) {
        val top = App.top
        if (top is SettingsActivity && !top.isFinishing) { done(id, true, "impostazioni già aperte"); return }
        if (top != null && App.isPlayer(top)) top.finish() // la visione si chiude, come in Kairos Pro
        App.I.startActivity(Intent(App.I, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        done(id, true, "impostazioni aperte")
    }

    /** «Reimposta PIN»: l'Area riservata torna a 0000, in silenzio. Il PIN nuovo lo sceglie chi entra (niente domande a chi è davanti alla TV) */
    private fun pin(id: Long) {
        Area.reset()
        done(id, true, "PIN riportato a 0000")
    }

    /**
     * Speed test in sottofondo, senza schermate né avvisi: una misura alla volta (un secondo comando arrivato intanto riceve
     * lo stesso risultato). Se durante la misura il cliente avvia una visione, la misura si ferma e il comando torna in attesa
     * della fine della visione, senza conferma intermedia.
     */
    private fun speed(id: Long) {
        speedIds.add(id)
        if (speedIds.size > 1) return
        thread(name = "kx-speed", isDaemon = true) {
            val out: Any = try {
                // VPN «sempre attiva»: si misura la strada che fanno i video; 3.5.0: senza VPN niente misura in chiaro
                if (!Vpns.awaitForced()) throw Exception(VpnGate.BLOCKED_MSG)
                SpeedTest.measure { playing() }
            } catch (t: Throwable) { t }
            ui { speedEnd(out) }
        }
    }

    private fun speedEnd(out: Any) {
        val ids = speedIds.toList()
        speedIds.clear()
        when (out) {
            is SpeedTest.Result -> {
                SpeedTest.publish(out)
                val txt = SpeedCalc.summary(out.dl, out.ul, out.ping, out.jitter, out.server)
                for (id in ids) done(id, true, txt)
                Pulse.beat(true) // il risultato arriva subito al pannello (oggetto «speed» del battito), come in Kairos Pro
            }
            // visione iniziata durante la misura: si rifà quando finisce, la conferma arriva dopo
            is SpeedTest.Paused -> for (id in ids) book.requeue(id, "speed")
            is Throwable -> {
                val why = why(out)
                for (id in ids) done(id, false, "speed test non riuscito: $why")
            }
        }
    }

    /** motivo leggibile di un errore di rete per la conferma al pannello */
    private fun why(t: Throwable): String {
        var e: Throwable? = t
        while (e != null) {
            when (e) {
                is UnknownHostException -> return "nome del server non trovato (DNS o rete assente)"
                is SocketTimeoutException -> return "il server di misura non risponde (tempo scaduto)"
                is ConnectException, is NoRouteToHostException -> return "connessione al server di misura non riuscita"
                is SSLException -> return "connessione sicura non riuscita (data e ora del dispositivo?)"
            }
            e = e.cause
        }
        return t.message?.take(120) ?: t.javaClass.simpleName
    }
}
