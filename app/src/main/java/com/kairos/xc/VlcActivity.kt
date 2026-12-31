package com.kairos.xc

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import org.json.JSONObject
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

/**
 * Lettore VLC: scelto dal pannello (motore «vlc») oppure ultimo rimedio di PlayerActivity (motore «auto», extra «fromExo»).
 *
 * 6 dicembre 2026 — recupero in diretta e nei film, anche fuori dalla modalità semplice (prima: un solo errore e «Il contenuto
 * non si apre», nessun timer, nessuna riprova nei film, niente keepScreenOn):
 *  - errore del lettore, caricamento di oltre 12 s a visione partita o apertura di oltre 20 s ⇒ si riapre lo stesso indirizzo
 *    dopo 2 - 3 - 4 s (3 volte);
 *  - dopo 3 fallimenti: se si è arrivati da ExoPlayer si torna lì (RESULT_FAILED, PlayerActivity riprova ogni 30 s), altrimenti
 *    «Riprovo tra poco» con un nuovo tentativo ogni 30 s (al massimo 3, GiveUp; 3.5.2), poi il messaggio chiaro;
 *  - schermo acceso (keepScreenOn), motore fermato con l'app in sfondo (EngineReg), eventi al pannello (Telemetry) come da ExoPlayer.
 * 4.1.29 — Home o standby ([Apertura]): durante l'apertura o la riprova non parte più niente di nascosto (la linea si libera), e al ritorno il
 * canale o il film si riapre (prima: schermo nero).
 */
class VlcActivity : BaseActivity(), Stoppable {
    companion object {
        /** VLC ha fallito 3 volte: PlayerActivity (motore «auto») riprende da sé */
        const val RESULT_FAILED = android.app.Activity.RESULT_FIRST_USER + 7
        /** 4.1.29: il pannello ha scelto il lettore normale mentre qui il canale era fermo: si riapre là ([Intervento]) */
        const val RESULT_RIAPRI = android.app.Activity.RESULT_FIRST_USER + 8
        const val BUFFERING_MAX_MS = 12_000L
        const val OPENING_MAX_MS = 20_000L
        /** VLC non ha ancora aperto niente: si guarda se è l'operatore che blocca il server (4.1.31) */
        const val LOOK_MS = 3_000L
        const val RETRY_MS = 30_000L
    }

    private lateinit var lib: LibVLC
    private lateinit var mp: MediaPlayer
    private lateinit var video: VLCVideoLayout
    private lateinit var spin: ProgressBar
    private lateinit var info: TextView
    private var root: FrameLayout? = null
    private var live = false
    /** modalità semplice (come MirkoTeam), letta all'apertura; tentativi di riaprire lo stesso canale dopo un errore */
    /* 16 dicembre 2026 (il titolare: con «Migliora» i film restavano neri e muti): solo per la TV in diretta; film e serie come sempre */
    private var simple = false
    private var errTries = 0
    /** arrivati qui da ExoPlayer come ultimo rimedio: dopo 3 fallimenti si torna là */
    private var fromExo = false
    /** 4.0.2: aperto da «TS come Wolf» (Play.liveByTs): se non riesce si torna al lettore normale, una volta */
    private var byTs = false
    /** 4.0.4: canale arrivato dal lettore normale per la lista HLS rotta: qui si apre il suo TS (solo per questo canale) */
    private var tsFirstId = 0L
    /** 4.1.29: arrivato qui mentre il server diceva «linea già in uso»: se non parte nemmeno con VLC la scritta giusta la mette il lettore normale */
    private var lineaId = 0L
    private var exoTried = false
    /** riprove da 30 s dopo i 3 fallimenti (solo con motore «vlc» scelto dal pannello) */
    private var giveUps = 0
    private var cat = Db.ALL
    private var curId = 0L
    private var row: Db.Row? = null
    private var ids = LongArray(0)
    private var idx = 0
    private var kind = "movie"
    private var vodId = ""
    private var title = ""
    private var url = ""
    private var startPos = 0L
    /** ultima posizione vista (ms): i film riprendono da qui dopo un errore */
    private var lastTime = 0L
    // stato per i timer: apertura in corso da quando, caricamento in corso da quando (orologio monotono), video partito almeno una volta
    private var openingAt = 0L
    private var bufferingSince = 0L
    private var playedOnce = false
    /** 4.1.3: regola degli 8 secondi anche in VLC (StartCap): quando il cliente ha scelto il canale, se si è vista un'immagine, se è già scattata */
    private var vPickAt = 0L
    private var vShown = false
    private var vCapDone = false
    private var buffers = 0
    /** 4.1.20: diario dei blocchi anche in VLC ([Diario]); qui si vede solo se il tempo va avanti */
    private val diario = Diario()
    private var diaT = -1L
    /** 4.1.23: film o episodio finito: niente diario finché non si apre altro (prima contava un blocco fino a «Indietro») */
    private var ended = false
    private var vodLen = 0L
    private val stallsSeen = ArrayList<Long>()
    private var errors = 0
    @Volatile private var released = false
    /** 4.1.29: schermata ferma = nessuna apertura; quelle cominciate prima non valgono più */
    private val apertura = Apertura()
    /**
     * L'apertura a cui appartiene quello che il lettore sta dicendo. Fermarlo richiede tempo (lo fa [io]) e intanto continuava a parlare: davanti a
     * una scritta tornava la rotellina, e un «sono partito» in ritardo diceva al pannello «sta guardando» a chi era fermo, o già uscito. Un
     * errore del canale di prima, poi, faceva riaprire quello nuovo. Adesso chi non è più l'apertura in corso non viene ascoltato ([dal])
     */
    @Volatile private var suona = 0
    private fun dal(che: () -> Unit) { val t = suona; ui { if (!isFinishing && !released && apertura.vale(t)) che() } }
    /** l'elenco dei canali è pronto (al ritorno da Home si riapre da qui, altrimenti ci pensa onCreate) */
    private var idsReady = false
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "kx-vlc").apply { isDaemon = true } }
    private val hideInfo = Runnable { info.visibility = View.GONE }
    private val senzaRete = SenzaRete()
    private val retryR: Runnable = Runnable {
        if (!isFinishing && !released && !apertura.fermo && url.isNotEmpty()) {
            if (senzaRete.ancora(Net.type())) { ancoraSenzaRete(); return@Runnable }
            showInfo()
            // 4.1.29: ci si era arresi e il posto è stato lasciato: con un limite sull'abbonamento si richiede il permesso prima di riaprire
            if (annuncio.zitto && Panel.streamLimited()) askThen(first = true) { play(url, resumePos()) } else play(url, resumePos())
        }
    }
    private val tick = object : Runnable {
        override fun run() {
            checkVpn() // 3.5.0: VPN rigida caduta a visione partita → stop e riprova (prima il flusso continuava fuori dal tunnel)
            checkTimers()
            checkDiario()
            checkIntervento()
            App.main.postDelayed(this, 1_000)
        }
    }

    private fun mono(): Long = android.os.SystemClock.elapsedRealtime()

    /** 4.1.29: che cosa si è detto al pannello di questa visione ([Annuncio]), come in PlayerActivity */
    private val annuncio = Annuncio<Pulse.Watch>()
    private fun announce(w: Pulse.Watch, arreso: Boolean = annuncio.zitto) { annuncio.dice(w, arreso)?.let { Pulse.watch(inArea, it) } }
    /** ci si è arresi e resta una scritta: per il pannello nessuno sta guardando, e il posto è libero per un'altra TV */
    private fun standDown() {
        val preso = Limite.forget() // 4.1.29: un sì avuto adesso, per un tentativo dietro la scritta che non è andato
        if (annuncio.basta()) Pulse.watch(null) else if (preso) Pulse.libera()
    }
    /** 4.1.29: rifiutati dal pannello: la scritta resta, OK richiede subito e l'app da sola ogni 15 secondi ([Posto]) */
    private val posto = Posto({ !isFinishing && !released && !apertura.fermo }) { showInfo(it, 60 * 60_000L) }

    /**
     * 4.1.29: anche VLC chiede al pannello «posso guardare?» (prima non lo chiedeva mai: con una sola connessione ammessa, da VLC si guardava in
     * due). Come il lettore normale: il canale parte ([go]) e la domanda va intanto, e solo dopo un «no», o con [first], prima si
     * aspetta la risposta. Il pannello che non risponde non ferma nessuno. Che cosa si guarda si dice solo dopo il sì
     */
    private fun askThen(first: Boolean = false, go: () -> Unit) {
        val id = curId; val name = title
        val key = if (inArea) "" else if (live) row?.s("k").orEmpty() else "vod:$vodId"
        val what = if (live) "live" else kind; val shown = if (inArea) Area.NAME else name
        val t = apertura.apre()
        openingAt = 0L; bufferingSince = 0L // erano del canale di prima
        fun mine() = !isFinishing && !released && !apertura.fermo && id == curId && name == title
        fun yes() { if (mine()) announceNow() }
        fun no(text: String) {
            if (!mine()) return
            halt()
            vPickAt = 0L
            posto.aspetta(key, what, shown, text) { if (live) tune(curId) else { showInfo(); askThen { play(url, resumePos()) } } }
        }
        if (first || Limite.wary()) { askWait = t; if (!posto.aspetta) spin.visibility = View.VISIBLE; chan {
            val text = Limite.first(key, what, shown)
            ui {
                if (askWait == t) askWait = 0
                if (!apertura.vale(t) || !mine()) return@ui
                if (text != null) { no(text); return@ui }
                if (vPickAt > 0L) vPickAt = mono() // i secondi per partire si contano dal sì: l'attesa del pannello non è colpa del canale
                go(); yes()
            }
        } } else { go(); Limite.ask(key, what, shown, allowed = { yes() }) { no(it) } }
    }

    /** l'apertura che sta aspettando il permesso del pannello ([askThen]); 0 = nessuna. L'attesa non è colpa del canale: i secondi per partire non
     *  corrono, se no con il pannello lento usciva «Canale non disponibile» e il sì che arrivava dopo non apriva più niente */
    private var askWait = 0
    private fun askWaiting() = askWait != 0 && apertura.vale(askWait)

    /** si dice al pannello che cosa si guarda; se ci si è arresi intanto, quando l'immagine torna */
    private fun announceNow() {
        if (live) row?.let { announce(Pulse.Watch("live", "", title, it.s("k"), "", it.s("pl"))) }
        else announce(Pulse.Watch(kind, title, "", vodId, "", intent.getStringExtra("recent")?.let { try { JSONObject(it).optString("pl") } catch (_: Exception) { "" } }.orEmpty()))
    }

    /** fermo davvero (collegamento col fornitore chiuso), poi [standDown]. [tieni] = l'apertura che aspetta la VPN resta buona ([checkVpn]) */
    private fun halt(tieni: Boolean = false) {
        if (!tieni) apertura.apre() // un'apertura ancora in viaggio non vale più
        App.main.removeCallbacks(retryR)
        openingAt = 0L; bufferingSince = 0L
        io.execute { try { if (!released) mp.stop() } catch (_: Exception) {} }
        spin.visibility = View.GONE
        standDown()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (inArea && !Area.open) { finish(); return }
        live = intent.getStringExtra("kind") == "live"
        cat = intent.getStringExtra("cat") ?: Db.ALL
        curId = intent.getLongExtra("rowId", 0)
        kind = intent.getStringExtra("kind") ?: "movie"
        vodId = intent.getStringExtra("id") ?: ""
        title = intent.getStringExtra("title") ?: ""
        url = intent.getStringExtra("url") ?: ""
        startPos = intent.getLongExtra("pos", 0)
        fromExo = intent.getBooleanExtra("fromExo", false)
        byTs = live && intent.getBooleanExtra("byTs", false)
        tsFirstId = if (live && intent.getBooleanExtra("tsFirst", false)) curId else 0L
        lineaId = if (live && fromExo && intent.getBooleanExtra("occupata", false)) curId else 0L
        simple = live && Remote.simple()
        lastTime = startPos

        video = VLCVideoLayout(this)
        val root = FrameLayout(this).apply { setBackgroundColor(android.graphics.Color.BLACK) }
        this.root = root
        root.keepScreenOn = true // come activity_player.xml: niente salvaschermo o standby durante la visione (Fire TV / Android TV)
        root.addView(video, FrameLayout.LayoutParams(-1, -1))
        spin = ProgressBar(this).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(this@VlcActivity, R.color.accent))
        }
        root.addView(spin, FrameLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56), Gravity.CENTER))
        info = TextView(this).apply {
            setTextColor(androidx.core.content.ContextCompat.getColor(this@VlcActivity, R.color.text))
            textSize = 20f
            setPadding(Ui.dp(this@VlcActivity, 20), Ui.dp(this@VlcActivity, 12), Ui.dp(this@VlcActivity, 20), Ui.dp(this@VlcActivity, 12))
            setBackgroundResource(R.drawable.bg_overlay)
            visibility = View.GONE
        }
        root.addView(info, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            leftMargin = Ui.dp(this@VlcActivity, 24)
            topMargin = Ui.dp(this@VlcActivity, 24)
        })
        setContentView(root)
        root.isFocusableInTouchMode = true
        root.requestFocus()
        Pulse.parla(this) { stats() } // prima di dire che cosa si guarda: da qui parla questa schermata
        EngineReg.add(this) // app in sfondo: si ferma con tutti gli altri motori (vedi EngineReg)

        val opts = arrayListOf("--http-reconnect", "--no-stats", "--no-video-title-show")
        // modalità semplice: le opzioni di MirkoTeam (flusso che ricomincia da solo, niente controlli che scartano pezzi di TS, decodifica hardware ovunque si può)
        if (simple) opts.addAll(listOf("--repeat", "--no-ts-trust-pcr", "--no-ts-cc-check", "--avcodec-hw=any"))
        lib = LibVLC(applicationContext, opts)
        mp = MediaPlayer(lib)
        mp.attachViews(video, null, true, false)
        mp.setEventListener { e ->
            when (e.type) {
                MediaPlayer.Event.Opening -> dal { spin.visibility = View.VISIBLE }
                MediaPlayer.Event.Buffering -> {
                    val pct = e.buffering
                    dal {
                        spin.visibility = if (pct >= 100f) View.GONE else View.VISIBLE
                        if (pct >= 100f) bufferingSince = 0L
                        else if (bufferingSince == 0L && playedOnce) { bufferingSince = mono(); buffers++ }
                    }
                }
                MediaPlayer.Event.Playing -> dal { if (!playedOnce) try { Http.clearWorked(url) } catch (_: Throwable) {}; spin.visibility = View.GONE; errTries = 0; giveUps = 0; playedOnce = true; openingAt = 0L; bufferingSince = 0L; annuncio.riparte()?.let { announce(it, arreso = false) } }
                MediaPlayer.Event.TimeChanged -> {
                    val t = e.timeChanged
                    dal { if (t > 0) lastTime = t; if (mp.isPlaying) { spin.visibility = View.GONE; openingAt = 0L; bufferingSince = 0L } }
                }
                MediaPlayer.Event.Vout -> if (e.voutCount > 0) dal { vShown = true } // 4.1.3: un'immagine vera sullo schermo
                MediaPlayer.Event.EncounteredError -> dal { fail("errore del lettore") }
                MediaPlayer.Event.EndReached -> dal { if (live) fail("il flusso si è chiuso") else if (Diario.finished(vodLen, lastTime) && (vodLen > 0L || diario.began)) { ended = true; diario.leave(mono(), "finito")?.let { seen(it) } } }
            }
        }
        if (live) {
            val requested = curId
            bg {
                val channels = canali(requested)
                ui {
                    if (isFinishing) return@ui
                    ids = channels
                    idsReady = true
                    val startId = ids.firstOrNull { it == requested } ?: ids.firstOrNull() ?: 0L
                    if (startId > 0) {
                        idx = ids.indexOf(startId)
                        curId = startId
                        if (!apertura.fermo) tune(startId) // 4.1.29: Home già premuto: lo apre il ritorno (onStart)
                    } else {
                        spin.visibility = View.GONE
                        showInfo("Canale non più disponibile: elenco aggiornato, scegline un altro.", 60 * 60_000L)
                    }
                }
            }
        } else {
            showInfo()
            diario.open(mono())
            intervento.aperto(firma())
            // dal lettore normale ([fromExo]) il permesso c'è già: è la stessa visione
            if (fromExo) { announceNow(); play(url, startPos) } else askThen { play(url, startPos) }
        }
    }

    private fun stats(): JSONObject {
        val now = mono(); stallsSeen.removeAll { now - it > 3_600_000L }
        return JSONObject().put("engine", "vlc").put("buffers", buffers).put("errors", errors).put("stallsVis", stallsSeen.size)
            .put("fmt", if (live) (if (Players.isHls(url)) "hls" else "ts") else "vod")
            .also { o -> guaioSec(now).let { if (it > 0) o.put("stuck", it) } } // 4.1.29: fermo proprio adesso ([Intervento])
    }

    private fun checkDiario() {
        if (isFinishing || released || url.isEmpty() || ended) return
        val now = mono()
        if (vCapDone || (errTries >= 3 && giveUps > 0)) { diario.leave(now, "non disponibile")?.let { seen(it) }; return }
        val plays = try { mp.isPlaying } catch (_: Throwable) { false }
        val moving = plays && playedOnce && lastTime != diaT
        diaT = lastTime
        if (!live) try { mp.length.takeIf { it > 0L }?.let { vodLen = it } } catch (_: Throwable) {}
        diario.tick(now, !vpnHalted && !posto.aspetta && !askWaiting() && !(playedOnce && Diario.tail(vodLen, lastTime)), moving, Diario.SPIN)?.let { seen(it) }
        val stall = diario.justSeen(now)
        if (stall) stallsSeen.add(now)
        if (live) Regole.second(plays, stall && Net.type() != "none")
    }

    private fun seen(e: Diario.Ep) {
        try {
            Telemetry.add(JSONObject().put("t", System.currentTimeMillis()).put("problem", "block").put("outcome", e.end).put("action", e.kind).put("err", e.why)
                .put("dur", Math.round(e.ms / 1000.0)).put("tries", e.tries).put("title", if (inArea) Area.NAME else title).put("id", if (inArea) "" else if (live) row?.s("k") ?: "" else vodId)
                .put("k", if (live) "live" else kind).put("engine", "vlc").put("fmt", if (live) (if (Players.isHls(url)) "hls" else "ts") else "vod").put("line", Line.line()).put("dev", Line.device()).put("net", Net.type()).put("rssi", Net.rssi()))
        } catch (_: Throwable) {}
    }

    override fun onResume() {
        super.onResume()
        Pulse.parla(this) { stats() } // 4.1.29: che cosa si guarda lo dice [announceNow] quando si apre, non più ogni volta che la schermata torna davanti
    }

    override fun onStart() {
        super.onStart()
        avvia()
    }

    /** 4.1.29 ([TvGuardia]): TV spenta con la chiavetta accesa: come uscendo dall'app, ma la schermata resta; quando torna si riparte da qui */
    override fun onTv(spenta: Boolean) {
        if (isFinishing || released || stopped) return
        if (spenta) {
            chiudi()
            tvFerma = true
            root?.keepScreenOn = false // a visione ferma la chiavetta può andare in standby
            spin.visibility = View.GONE
            showInfo(TvSpenta.TESTO, 24 * 3_600_000L)
            return
        }
        if (inArea && !Area.open) { finish(); return }
        Pulse.parla(this) { stats() }
        avvia()
    }
    override fun soloAudio(): Boolean = live && try { mp.isPlaying && playedOnce && mp.videoTracksCount == 0 } catch (_: Throwable) { false }

    private var tvFerma = false
    private fun avvia() {
        // via la scritta della TV spenta, anche quando nel frattempo la chiavetta è andata davvero in standby
        if (tvFerma) { tvFerma = false; root?.keepScreenOn = true; showInfo() }
        Img.playerOn()
        for (a in App.alive.toList()) if (a !== this && a is BaseActivity && a.stopped) a.releaseForPlayer()
        App.main.removeCallbacks(tick)
        App.main.postDelayed(tick, 1_000)
        if (apertura.riparte()) reopen()
    }

    /** 4.1.29: tornati dopo Home o standby. Il motore è fermo e la finestra del video è stata tolta da Android: si riattacca e si riapre */
    private fun reopen() {
        if (isFinishing || released || !::mp.isInitialized) return
        try { mp.detachViews() } catch (_: Exception) {}
        try { mp.attachViews(video, null, true, false) } catch (_: Exception) {}
        if (live) { if (idsReady && curId > 0L) tune(curId) }
        else if (!ended && url.isNotEmpty()) { errTries = 0; giveUps = 0; annuncio.nuovo(); diario.open(mono()); showInfo(); askThen { play(url, resumePos()) } }
    }

    override fun onKicked() {
        apertura.ferma()
        posto.basta()
        App.main.removeCallbacks(retryR)
        if (::mp.isInitialized) io.execute { try { mp.stop() } catch (_: Exception) {} }
        Pulse.watch(null)
        finish()
    }

    /** EngineReg: nessuna schermata dell'app visibile, il motore si ferma */
    override fun stop() {
        apertura.ferma()
        posto.basta()
        App.main.removeCallbacks(retryR)
        App.main.removeCallbacks(tick)
        openingAt = 0L; bufferingSince = 0L
        if (::mp.isInitialized) io.execute { try { if (!released) mp.stop() } catch (_: Exception) {} }
    }

    override fun onStop() {
        super.onStop()
        chiudi()
    }

    /** la visione finisce qui, da qualunque strada */
    private fun chiudi() {
        apertura.ferma()
        posto.basta()
        App.main.removeCallbacks(tick)
        App.main.removeCallbacks(retryR)
        diario.leave(mono(), "uscito")?.let { seen(it) }
        if (!live && !inArea && vodId.isNotEmpty()) {
            // 4.1.29: uscendo mentre il film si sta ancora aprendo il lettore dice 0 e il punto salvato si perdeva: vale l'ultimo visto
            val at = mp.time; if (at > 0L) lastTime = at
            if (ended) Store.setPosition(vodId, 0L) // finito: come prima, niente punto da cui riprendere
            else if (lastTime > 0L) Store.setPosition(vodId, lastTime, mp.length.coerceAtLeast(vodLen).coerceAtLeast(0L))
        }
        VlcPonte.togli(this)
        Pulse.zitta(this)
        Img.playerOff()
        io.execute { try { if (!released) mp.stop() } catch (_: Exception) {} }
        if (Telemetry.pending() > 0) net { Telemetry.flush() }
    }

    override fun onDestroy() {
        super.onDestroy()
        posto.basta()
        App.main.removeCallbacks(hideInfo)
        App.main.removeCallbacks(retryR)
        App.main.removeCallbacks(tick)
        EngineReg.remove(this)
        VlcPonte.togli(this)
        released = true
        try { mp.setEventListener(null) } catch (_: Exception) {}
        try { mp.detachViews() } catch (_: Exception) {}
        io.execute {
            try { mp.stop() } catch (_: Exception) {}
            try { mp.release() } catch (_: Exception) {}
            try { lib.release() } catch (_: Exception) {}
            io.shutdown()
        }
    }

    /* 4.1.29: il pannello interviene durante la visione ([Intervento]), come nel lettore normale */
    private val intervento by lazy { Intervento(voci = if (live) Intervento.VOCI_LIVE else Intervento.VOCI_FILM) }
    /** 4.1.38: anche per film e serie */
    private fun firma(): String = if (live) Play.firma(Intervento.VOCI_LIVE) else Play.firmaFilm(kind)
    /** film fermo perché il cliente l'ha messo in pausa: non è un guaio */
    private fun inPausa(): Boolean = !live && playedOnce && try { !mp.isPlaying && mp.playerState == org.videolan.libvlc.interfaces.IMedia.State.Paused } catch (_: Throwable) { false }
    private var arresoDa = 0L
    private fun guaioSec(now: Long): Int {
        val arreso = vCapDone || (annuncio.zitto && giveUps > 0)
        if (arreso) { if (arresoDa == 0L) arresoDa = now } else arresoDa = 0L
        if (isFinishing || released || ended || inPausa() || apertura.fermo || url.isEmpty() || posto.aspetta || askWaiting() || vpnHalted || Vpns.gateClosed()) return 0
        if (arreso) return if (now - arresoDa < Intervento.ARRESO_MS) ((now - arresoDa) / 1000L).toInt() + 1 else 0
        if (annuncio.zitto) return 0
        val ms = maxOf(diario.nowMs(now), diario.avvioMs(now).takeIf { it >= Intervento.AVVIO_MS } ?: 0L)
        return if (ms > 0L && Net.type() != "none") (ms / 1000L).toInt() else 0
    }

    private fun checkIntervento() {
        if (isFinishing || released) return
        val now = mono()
        val guaio = guaioSec(now) > 0
        if (intervento.avvisa(guaio)) Pulse.beat(true)
        if (intervento.tocca(guaio, now)) riapriNuove()
    }

    private fun riapriNuove() {
        try {
            Telemetry.add(JSONObject().put("t", System.currentTimeMillis()).put("problem", "info").put("action", Intervento.RIGA).put("outcome", "applicato")
                .put("err", intervento.cambiate()).put("title", if (inArea) Area.NAME else title).put("id", if (inArea) "" else if (live) row?.s("k") ?: "" else vodId).put("k", if (live) "live" else kind).put("engine", "vlc")
                .put("fmt", if (!live) "vod" else if (Players.isHls(url)) "hls" else "ts"))
        } catch (_: Throwable) {}
        App.main.removeCallbacks(retryR)
        // arrivati qui dal lettore normale come ultimo rimedio: ci si resta, a meno che il pannello non abbia cambiato motore o profilo
        val cambia = intervento.cambiate().let { it.contains("motore") || it.contains("profilo") }
        if (!live) {
            // 4.1.38: film o serie, dallo stesso minuto; con il lettore normale se il pannello ha scelto quello
            intervento.aperto(firma())
            if (Remote.engine(kind) == "vlc" || (fromExo && !cambia)) { errTries = 0; giveUps = 0; showInfo(); if (annuncio.zitto && Panel.streamLimited()) askThen(first = true) { play(url, resumePos()) } else play(url, resumePos()); return }
            val pos = resumePos()
            apertura.ferma()
            halt()
            if (fromExo) setResult(RESULT_RIAPRI, Intent().putExtra("pos", pos))
            else startActivity(Intent(this, PlayerActivity::class.java).putExtras(intent).putExtra("pos", pos).putExtra("fromVlc", true))
            finish()
            return
        }
        if (Play.liveVlc() || (fromExo && !cambia)) { tune(curId, ancora = true); return }
        apertura.ferma()
        halt()
        val dove = Intent().putExtra("ch", curId).putExtra("chK", row?.s("k") ?: "")
        if (fromExo) setResult(RESULT_RIAPRI, dove)
        else {
            setResult(RESULT_OK, dove)
            startActivity(Intent(this, PlayerActivity::class.java).putExtra("kind", "live").putExtra("cat", cat).putExtra("rowId", curId).putExtra(Area.EXTRA, inArea))
        }
        finish()
    }

    override fun onStateChanged() {
        super.onStateChanged()
        intervento.arriva(firma(), mono()); checkIntervento()
    }

    /** 4.1.3: il canale non mostra un'immagine entro 8 secondi: ci si ferma con il messaggio, niente altri tentativi da soli */
    private fun vCapStop() {
        if (lineaId != 0L && lineaId == curId) { setResult(RESULT_FAILED, fallito("linea già in uso")); finish(); return } // 4.1.29 ([Occupata])
        vev("stall", "canale non disponibile (non parte in ${StartCap.CAP_MS / 1000} s)", "non risolto", "VLC")
        errTries = 3
        halt() // 4.1.29: davanti alla scritta nessuno sta guardando
        showInfo(Unavail.MSG, 60 * 60_000L)
    }

    private fun guardaIntanto() {
        val u = url; guardato = u
        val t = suona
        bg {
            val nuova = try { IspProbe.look(u) } catch (_: Throwable) { false }
            if (nuova) ui {
                if (isFinishing || released || !apertura.vale(t) || url != u || vShown || vCapDone) return@ui
                vev("error", "riaperto lo stesso indirizzo", "applicato", "apertura oltre ${LOOK_MS / 1000} s")
                apertura.apre()
                io.execute { try { if (!released) mp.stop() } catch (_: Exception) {} }
                play(u, resumePos())
            }
        }
    }

    /** caricamento di oltre 12 s a visione partita, o apertura di oltre 20 s: come un errore, si riapre lo stesso indirizzo */
    private fun checkTimers() {
        if (isFinishing || released || url.isEmpty()) return
        val now = mono()
        /* 4.1.3 (il titolare, sui Primafila: «ci mette una vita ad aprirlo», «sistemalo tu»): in diretta VLC aspettava 20 secondi per
           aprire e poi riprovava 3 volte (oltre un minuto di schermo fermo). Ora come il lettore normale: senza un'immagine vera entro
           8 secondi dalla scelta del canale, «Canale non disponibile in questo momento. Prova un altro canale». Una radio (in onda e
           senza video) va bene così */
        if (live && !vShown && !vCapDone && vPickAt > 0L && !vpnWaiting() && now - vPickAt > StartCap.CAP_MS && !askWaiting()) {
            val radio = try { mp.isPlaying && mp.videoTracksCount == 0 } catch (_: Throwable) { false }
            if (radio) vShown = true
            else if (Net.type() == "none") vPickAt = 0L // 4.1.29: manca internet in casa, il canale non ha colpa: si riconta quando si riapre ([open])
            else { vCapDone = true; vCapStop(); return }
        }
        if (bufferingSince > 0L && playedOnce && now - bufferingSince > BUFFERING_MAX_MS) { bufferingSince = 0L; fail("caricamento di oltre ${BUFFERING_MAX_MS / 1000} s"); return }
        // 4.1.31: tre secondi senza niente: può essere un indirizzo dell'operatore che non risponde. Si guarda intanto che VLC aspetta: se non è quello, VLC
        // continua come prima ([StartCap] vale sempre)
        if (openingAt > 0L && !playedOnce && !vShown && guardato != url && now - openingAt > LOOK_MS) guardaIntanto()
        if (openingAt > 0L && !playedOnce && now - openingAt > OPENING_MAX_MS) { openingAt = 0L; fail("apertura oltre ${OPENING_MAX_MS / 1000} s") }
    }

    /**
     * Un fallimento (errore, flusso chiuso, timer): si riapre lo stesso indirizzo dopo 2 - 3 - 4 s, al massimo 3 volte; poi si torna
     * a ExoPlayer (se si è arrivati da lì) oppure «Riprovo tra poco» ogni 30 s (al massimo 3, GiveUp), poi il messaggio chiaro.
     */
    /** 9 dicembre 2026: VLC ha aperto attraverso il ponte del DNS cifrato / il ponte è stato tolto dopo un errore */
    @Volatile private var vlcProxied = false
    @Volatile private var vlcNoProxy = false

    private fun fail(why: String) {
        if (isFinishing || released || apertura.fermo || posto.aspetta) return // 4.1.29: a schermata ferma, o mentre si aspetta il posto, un errore non riapre niente
        if (vCapDone) return // 4.1.3: «Canale non disponibile» già a video: un errore che arriva dopo lo stop non riapre niente
        errors++
        diario.reopened(why)
        apertura.apre() // quello che il lettore dice mentre si ferma non è un secondo guasto
        openingAt = 0L; bufferingSince = 0L
        App.main.removeCallbacks(retryR)
        io.execute { try { if (!released) mp.stop() } catch (_: Exception) {} }
        // 4.1.29 ([SenzaRete]): manca internet in casa: non si consumano i tentativi e i secondi per partire non corrono, si aspetta la rete.
        // Si guarda prima di ogni rimedio, come fa il lettore normale
        if (url.isNotEmpty() && senzaRete.guasto(Net.type())) { diario.error("internet di casa assente"); errTries = 0; vPickAt = 0L; spin.visibility = View.GONE; ancoraSenzaRete(); return }
        // 6 dicembre 2026 (sera), modalità «auto», come PlayerActivity: VLC era sul gemello https (Http.lineUrl) e non è partito.
        // Subito lo stesso indirizzo nell'http del pannello (Http.tryClear, senza ricordare); se parte, a «Playing» Http.clearWorked
        // ricorda «https no» per 6 ore. Una volta sola (durante la prova Http.httpsUsed è falso), solo prima della prima immagine
        if (!playedOnce && url.isNotEmpty() && Http.httpsUsed(url)) {
            Http.tryClear(url)
            vev("error", "https del server non va: provo l'http del pannello", "applicato", why)
            spin.visibility = View.VISIBLE
            App.main.postDelayed(retryR, 300)
            return
        }
        // 4.1.31: nessuna immagine: è l'operatore che blocca quel server? Lo si guarda una volta per canale, poi si riapre ([strada])
        if (!vShown && url.isNotEmpty() && guardato != url) { strada(why) { rimedi(why) }; return }
        rimedi(why)
    }

    /** 4.1.31: l'indirizzo per cui si è già guardato se l'operatore blocca il server ([IspProbe.look]) */
    private var guardato = ""
    /** la strada verso il server è cambiata (operatore aggirato, o indirizzo «vero» che non risponde più) → si riapre subito; se no [altrimenti] */
    private fun strada(why: String, altrimenti: () -> Unit) {
        val u = url; guardato = u
        val t = apertura.apre()
        spin.visibility = View.VISIBLE
        bg {
            val nuova = try { IspProbe.look(u) } catch (_: Throwable) { false }
            ui {
                if (isFinishing || released || !apertura.vale(t) || url != u) return@ui
                if (!nuova) { altrimenti(); return@ui }
                vlcNoProxy = false
                vev("error", "riaperto lo stesso indirizzo", "applicato", why)
                play(u, resumePos())
            }
        }
    }

    /** il canale non è partito, e la strada è quella giusta: i rimedi di sempre, uno alla volta */
    private fun rimedi(why: String) {
        // server bloccato dall'operatore: senza il ponte si tornerebbe alla sua pagina
        if (!playedOnce && vlcProxied && !vlcNoProxy && url.isNotEmpty() && !SmartDns.faked(hostOf(url))) {
            vlcNoProxy = true
            vev("error", "VLC senza il ponte del DNS cifrato", "applicato", why)
            spin.visibility = View.VISIBLE
            App.main.postDelayed(retryR, 300)
            return
        }
        if (errTries < 3 && url.isNotEmpty()) {
            errTries++
            vev("error", "riaperto lo stesso indirizzo", "applicato", why)
            spin.visibility = View.VISIBLE
            App.main.postDelayed(retryR, 1_000L + 1_000L * errTries)
            return
        }
        if (byTs && !fromExo && !exoTried) {
            exoTried = true
            vev("error", "VLC non apre il TS: apro il lettore normale", "applicato", why)
            try {
                startActivity(Intent(this, PlayerActivity::class.java).putExtra("kind", "live").putExtra("cat", cat).putExtra("rowId", curId).putExtra("fromVlc", true).putExtra(Area.EXTRA, inArea))
                finish(); return
            } catch (_: Throwable) {}
        }
        // 3.6.21 (16 dicembre 2026, sera; il titolare: «Film: VLC che non parte → lettore normale»): film e serie aperti DIRETTAMENTE
        // in VLC (lettore scelto «VLC») che dopo i tentativi non partono si riaprono nel lettore normale, dal punto dov'erano. Il lettore
        // normale ripassa a VLC solo con il lettore su «Automatico» (fallbackToVlc): niente giro senza fine
        if (!live && !fromExo && !exoTried) {
            exoTried = true
            vev("error", "VLC non parte: apro il lettore normale", "applicato", why)
            try {
                startActivity(Intent(this, PlayerActivity::class.java).putExtras(intent).putExtra("pos", resumePos()).putExtra("fromVlc", true))
                finish()
                return
            } catch (_: Throwable) { /* lettore normale non apribile: si continua con i messaggi di sempre */ }
        }
        if (fromExo) {
            vev("error", "VLC non parte: torno a ExoPlayer", "applicato", why) // 4.1.20: si continua nel lettore normale
            try { IspProbe.check(url, why, title, if (inArea) "" else if (live) row?.s("k") ?: "" else vodId, if (live) "live" else kind) } catch (_: Throwable) {}
            setResult(RESULT_FAILED, fallito(why))
            finish()
            return
        }
        halt() // 4.1.29: davanti alla scritta nessuno sta guardando
        vev("error", if (GiveUp.more(giveUps)) "riprovo tra 30 s" else "nessuna", "non risolto", why)
        // 3.5.2: il messaggio chiaro resta (in VLC «OK» non riprova: si cambia canale o si torna indietro)
        if (!GiveUp.more(giveUps)) { showInfo(if (live) "Il canale non risponde in questo momento.\nCambia canale oppure torna indietro." else "Il contenuto non si apre in questo momento.\nTorna indietro e riprova più tardi.", 60 * 60_000L); return }
        giveUps++
        showInfo(if (live) "Il canale non risponde in questo momento.\nRiprovo da solo tra poco, oppure cambia canale." else "Il contenuto non si apre.\nRiprovo da solo tra poco.", RETRY_MS)
        App.main.postDelayed(retryR, RETRY_MS)
    }

    /** la scritta resta e si riguarda fra poco se la rete è tornata */
    private fun ancoraSenzaRete() {
        showInfo(SenzaRete.TESTO, 60 * 60_000L)
        App.main.removeCallbacks(retryR)
        App.main.postDelayed(retryR, SenzaRete.OGNI_MS)
    }

    /** evento per il pannello, con gli stessi campi di PlayerActivity.event (motore «vlc») */
    private fun vev(problem: String, action: String, outcome: String, err: String) {
        val title = if (inArea) Area.NAME else title
        val id = if (inArea) "" else if (live) row?.s("k") ?: "" else vodId
        try {
            Telemetry.add(JSONObject().put("t", System.currentTimeMillis()).put("problem", problem).put("action", action).put("outcome", outcome)
                .put("err", err).put("title", title).put("id", id).put("k", if (live) "live" else kind).put("engine", "vlc")
                .put("line", Line.line()).put("dev", Line.device()).put("fmt", if (live) (if (Players.isHls(url)) "hls" else "ts") else "vod"))
            // non è partito: in silenzio si controlla se è la rete del cliente che non arriva al server (IspProbe decide da solo)
            if (outcome == "non risolto") IspProbe.check(url, err, title, id, if (live) "live" else kind)
        } catch (_: Throwable) {}
    }

    /** l'elenco per cambiare canale (mai sul thread principale) */
    private fun canali(id: Long): LongArray {
        if (inArea) return longArrayOf(id)
        val pls = K.activeIds()
        return Db.liveIds(cat, pls, K.kids, Store.favs("live"), if (cat == Db.REC) RecentLive.of(Store.recentLive(), pls) else emptyList(), id)
    }

    private fun resumePos(): Long = if (live) 0L else lastTime.coerceAtLeast(0L)

    /** [ancora] = lo riapre l'app da sola, sullo stesso canale ([riapriNuove]): per il cliente il blocco è sempre quello */
    private fun tune(id: Long, ancora: Boolean = false) {
        if (ancora) diario.reopened("impostazioni nuove del pannello") else { diario.leave(mono(), "cambiato canale")?.let { seen(it) }; diario.open(mono()) }
        if (live) intervento.aperto(firma())
        val prima = ancora && annuncio.zitto && Panel.streamLimited() // ci si era arresi, il posto è stato lasciato: si richiede prima di aprire
        curId = id
        posto.basta()
        App.main.removeCallbacks(retryR)
        errTries = 0; giveUps = 0
        guardato = ""; vPickAt = mono(); vShown = false; vCapDone = false // 4.1.3: nuovo canale scelto, di nuovo al massimo 8 secondi
        val k = row?.takeIf { it.l("_id") == id }?.s("k")
        bg {
            // le liste sono state aggiornate e questo numero non esiste più (tornando da Home): il canale si ritrova dalla sua chiave; se non c'è più
            // lo si dice. Prima restava lo schermo nero, senza una parola
            val r = Db.liveOf(id, k)
            val nuovi = if (r?.l("_id") == id) null else canali(id)
            if (r == null) { ui { if (!isFinishing && !apertura.fermo && id == curId) { nuovi?.let { ids = it; idx = 0 }; sparito("Canale non più disponibile: elenco aggiornato, scegline un altro.") } }; return@bg }
            // un canale per adulti si apre solo dall'Area riservata
            if ((r.l("adult") > 0) != inArea) { ui { if (!isFinishing && !apertura.fermo && id == curId) sparito("Canale non più disponibile: scegline un altro.") }; return@bg }
            // 4.0.6: canale che ha fatto piantare l'app su questa TV da meno di 30 minuti → «Canale non disponibile» (Unavail)
            if (Unavail.isBad(r.s("k"))) { ui { if (isFinishing || apertura.fermo || id != curId) return@ui; row = r; title = r.s("name"); info.text = title; sparito(Unavail.MSG) }; return@bg }
            if (inArea) Unavail.playing("", "") else Unavail.playing(r.s("k"), r.s("name"))
            val all = Play.liveUrls(r)
            val u = (if (tsFirstId != 0L && id == tsFirstId) all.firstOrNull { !Players.isHls(it) } else null) ?: all.firstOrNull().orEmpty()
            ui {
                if (isFinishing || apertura.fermo || id != curId) return@ui
                nuovi?.let { ids = it; curId = r.l("_id") }
                row = r
                title = r.s("name")
                info.text = title
                idx = ids.indexOf(curId).coerceAtLeast(0)
                if (u.isEmpty()) { sparito("Indirizzo del canale non valido."); return@ui }
                annuncio.nuovo()
                showInfo()
                url = u
                askThen(first = prima) { play(u, 0) }
            }
        }
    }

    /** il canale scelto non si può aprire: resta la scritta. L'indirizzo di prima si dimentica, se no una riprova (la VPN che torna) riapriva quello */
    private fun sparito(text: String) {
        halt()
        url = ""; vPickAt = 0L; vpnHalted = false
        showInfo(text, 60 * 60_000L)
    }

    private fun play(value: String, position: Long) {
        if (isFinishing || apertura.fermo) return
        val t = apertura.apre()
        if (value.isEmpty()) { halt(); showInfo("Indirizzo non valido"); return }
        // 3.5.0: VLC fa la rete da sé (il sistema non lo ferma): la politica la applica il codice, deciso qui per questo indirizzo.
        // «Solo https» (dal pannello): niente http, con la stessa frase chiara del lettore normale (l'indirizzo di solito è già
        // passato a https da NetPolicy.fix). «auto»: si apre il gemello https se il server lo ha valido (Http.lineUrl, in [open])
        if (NetPolicy.isClear(value) && NetPolicy.httpsOnly) { halt(); showInfo(NetPolicy.CLEAR_MSG); return }
        if (value != url) { errTries = 0; giveUps = 0; vlcNoProxy = false } // 4.1.31: «senza il ponte» vale per quel canale, non per tutti quelli dopo
        url = value
        spin.visibility = View.VISIBLE
        vpnHalted = false
        // VPN «sempre attiva» a prova di caduta (3.5.0), come PlayerActivity.tune()/startVod(): senza VPN niente flusso NEMMENO da VLC
        // (che fa la rete da sé), messaggio e nuovo tentativo tra 5 s; la VPN intanto si riaccende da sola (Vpns.restart). L'attesa
        // (fino a 8 s) sta su un thread di lavoro, poi si torna qui sul principale
        val w0 = mono()
        vpnWait = t
        bg {
            // 4.1.29: senza VPN i secondi per partire ([vCapStop]) non si contano: a 12 secondi usciva «Canale non disponibile», la riprova si
            // fermava e al pannello arrivava un errore del canale. Si ricomincia a contare quando si apre davvero ([open])
            if (!Vpns.awaitForced()) { ui { if (vpnWait == t) vpnWait = 0; if (!isFinishing && !released && apertura.vale(t) && url == value) { halt(); vPickAt = 0L; showInfo(VpnGate.BLOCKED_MSG, 6_000); App.main.postDelayed(retryR, 5_000) } }; return@bg }
            val waited = mono() - w0
            ui { if (vpnWait == t) vpnWait = 0; if (!isFinishing && !released && apertura.vale(t) && url == value) { if (vPickAt > 0L) vPickAt += waited; open(Http.lineUrl(value), position, t) } }
        }
    }

    /** la VPN «sempre attiva» rigida è caduta durante la visione: il flusso non deve continuare fuori dal tunnel (fail-closed, 3.5.0) */
    private var vpnHalted = false
    /** l'apertura che sta aspettando la VPN ([play]); 0 = nessuna */
    private var vpnWait = 0
    private fun vpnWaiting() = vpnWait != 0 && apertura.vale(vpnWait)
    private fun checkVpn() {
        if (vpnHalted || posto.aspetta || url.isEmpty() || KxVpn.state == "on" || !Vpns.strict()) return
        vpnHalted = true
        // se un'apertura sta già aspettando la VPN parte lei appena torna: annullarla costava fino a 5 secondi di schermo nero in più
        halt(tieni = vpnWaiting()); vPickAt = 0L
        showInfo(VpnGate.BLOCKED_MSG, 6_000)
        App.main.postDelayed(retryR, 5_000)
    }

    /** apre davvero [value] in libVLC, dopo i controlli di [play] (chiaro, VPN) */
    private fun open(value: String, position: Long, t: Int) {
        WifiWatch.openPlayer() // 4.0.0: Wi-Fi debole → scorta 8 s (Remote.startSec)
        // se checkVpn era scattato durante l'attesa della VPN (e la VPN è poi tornata), il suo nuovo tentativo non serve più:
        // si apre adesso e il controllo riparte da zero
        vpnHalted = false
        App.main.removeCallbacks(retryR)
        openingAt = mono()
        if (live && !vShown && !vCapDone && vPickAt == 0L) vPickAt = openingAt // tornati dalla VPN caduta
        bufferingSince = 0L
        playedOnce = false
        ended = false; vodLen = 0L
        io.execute {
            if (released || !apertura.vale(t)) return@execute // 4.1.29: Home premuto intanto: niente collegamento di nascosto
            try {
                val media = Media(lib, Uri.parse(value))
                media.setHWDecoderEnabled(Remote.player("o.hw", "auto") != "off", false)
                val buffer = Remote.player("p.buffer", "mt")
                val cache = if (live && Remote.startSec() > 0) Remote.startSec() * 1_000 else if (live) when (buffer) { "fast" -> 1000; "stable" -> 3000; else -> 1500 } else when (buffer) { "fast" -> 1000; "stable" -> 5000; else -> 2500 }
                media.addOption(":network-caching=$cache")
                media.addOption(if (live) ":live-caching=$cache" else ":file-caching=$cache")
                Remote.player("p.quality", "auto").toIntOrNull()?.takeIf { it in listOf(480, 720, 1080) }?.let { media.addOption(":adaptive-maxheight=$it") }
                if (position > 0) media.addOption(":start-time=${position / 1000.0}")
                // il nome con cui l'app si presenta al server (voce del pannello), come nel lettore normale
                if (simple || Remote.streamUa() != Http.UA) media.addOption(":http-user-agent=${Remote.streamUa()}")
                // 9 dicembre 2026: anche VLC chiede gli indirizzi dei server al DNS cifrato (ponte DnsInApp). Se il canale non parte così,
                // fail() lo riapre subito SENZA ponte (vlcNoProxy): mai peggio di prima
                vlcProxied = false
                if (!vlcNoProxy) DnsInApp.port.takeIf { it > 0 }?.let { media.addOption(":http-proxy=http://127.0.0.1:$it"); vlcProxied = true }
                // 4.0.3 «DNS cifrato solo se serve» (SmartDns): server bloccato dall'operatore → solo questo canale passa dal ponte locale.
                // 4.1.31: l'opzione da sola VLC non la legge: la strada gliela dà [VlcPonte]
                val ponte = if (!vlcProxied && !vlcNoProxy && !DnsInApp.on && SmartDns.needsDoh(hostOf(value))) SmartDns.proxyPort() else 0
                if (ponte > 0) { media.addOption(":http-proxy=http://127.0.0.1:$ponte"); VlcPonte.metti(this, ponte, DnsShield.skipHosts()); vlcProxied = true } else VlcPonte.togli(this)
                mp.media = media
                media.release()
                suona = t
                mp.play()
            } catch (_: Exception) {
                ui { if (apertura.vale(t)) fail("il lettore non si apre") }
            }
        }
    }

    private fun hostOf(u: String): String? = try { Uri.parse(u).host } catch (_: Throwable) { null }

    private fun zap(delta: Int) {
        if (!live || inArea || ids.isEmpty()) return
        idx = (idx + delta).mod(ids.size)
        tune(ids[idx])
    }

    private fun showInfo(message: String? = null, ms: Long = 5_000) {
        info.text = message ?: title
        info.visibility = View.VISIBLE
        App.main.removeCallbacks(hideInfo)
        App.main.postDelayed(hideInfo, ms)
    }

    /** al lettore normale: perché VLC non ce l'ha fatta, e su quale canale (il cliente può averlo cambiato qui) */
    private fun fallito(why: String) = Intent().putExtra("err", why).putExtra("ch", if (live) curId else 0L).putExtra("chPl", row?.s("pl") ?: "")

    private fun leave() {
        if (live) setResult(RESULT_OK, Intent().putExtra("ch", curId).putExtra("chK", row?.s("k") ?: ""))
        finish()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() = leave()

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_BACK -> { leave(); return true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_INFO -> {
                if (posto.aspetta) { posto.ok(); return true } // 4.1.29: davanti a «una sola connessione» OK richiede il posto
                if (info.visibility == View.VISIBLE) { App.main.removeCallbacks(hideInfo); info.visibility = View.GONE } else showInfo()
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> { zap(1); return true }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> { zap(-1); return true }
        }
        return super.onKeyDown(keyCode, event)
    }
}
