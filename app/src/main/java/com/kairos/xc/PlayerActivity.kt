package com.kairos.xc

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.VideoSize
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.ui.PlayerView
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Indirizzi dei contenuti, sempre con il server attuale della playlist (cambio DNS dal pannello) */
object Play {
    fun liveUrls(r: Db.Row): List<String> {
        val p = K.pl(r.s("pl")) ?: return emptyList()
        val sid = r.s("sid")
        // 1 dicembre 2026: prima TS (il canale arriva in un flusso solo, come nella Pro e nelle altre app Xtream), HLS di riserva.
        // Dalla 1.0 era il contrario: con HLS il server rifà il canale a pezzi e sulle partite si bloccava di più.
        // 10 dicembre 2026: con «Formato TV in diretta» su HLS prima l'HLS e il TS di scorta (Remote.liveFmt)
        if (p.isXtream && sid.isNotEmpty()) {
            val ts = p.liveUrl(sid, "ts"); val hls = p.liveUrl(sid, "m3u8")
            return if (Remote.liveFmt() == "hls") listOfNotNull(hls, ts) else listOfNotNull(ts, hls)
        }
        val u = r.s("url")
        return if (u.isEmpty()) emptyList() else listOf(NetPolicy.fix(p.fix(u))) // 3.5.0: https con «solo https»; in «auto» la scelta la fa il lettore (Http.lineUrl)
    }

    fun movieUrl(r: Db.Row): String? {
        val p = K.pl(r.s("pl")) ?: return null
        if (p.isXtream && r.s("sid").isNotEmpty()) return p.movieUrl(r.s("sid"), r.s("ext"))
        return r.s("url").ifEmpty { null }?.let { NetPolicy.fix(p.fix(it)) } // 3.5.0: https con «solo https»; in «auto» la scelta la fa il lettore (Http.lineUrl)
    }

    fun vod(a: Activity, kind: String, id: String, title: String, sub: String, url: String, pos: Long, recent: JSONObject, queue: JSONArray?) {
        val target = if (Remote.engine(kind) == "vlc") VlcActivity::class.java else PlayerActivity::class.java
        val playlist = K.pl(recent.optString("pl"))
        val resolvedUrl = NetPolicy.fix(playlist?.fix(url) ?: url) // 3.5.0: https con «solo https», in «auto» com'è (sceglie il lettore)
        val i = Intent(a, target)
            .putExtra("kind", kind).putExtra("id", id).putExtra("title", title).putExtra("sub", sub)
            .putExtra("url", resolvedUrl).putExtra("pos", pos).putExtra("recent", recent.toString())
        if (queue != null && queue.length() > 0) i.putExtra("queue", queue.toString())
        a.startActivity(i)
    }

    /** da «Continua a guardare» */
    fun resume(a: Activity, o: JSONObject) {
        val p = K.pl(o.optString("pl"))
        if (p == null) { Ui.toast("Questo contenuto non è più nella tua playlist"); return }
        val kind = o.optString("kind", "movie")
        // serie: si passa dalla scheda, così riparte l'episodio giusto e i successivi vanno in coda da soli
        val group = o.optString("group")
        if (kind == "series" && group.isNotEmpty()) {
            a.startActivity(Intent(a, DetailActivity::class.java).putExtra("table", "series").putExtra("k", group).putExtra("autoplay", true))
            return
        }
        val sid = o.optString("sid")
        val stored = o.optString("url")
        val url = when {
            stored.isNotEmpty() && !p.isXtream -> NetPolicy.fix(p.fix(stored))
            kind == "series" -> p.episodeUrl(sid, o.optString("ext"))
            else -> p.movieUrl(sid, o.optString("ext"))
        } ?: run { Ui.toast("Indirizzo non valido"); return }
        val id = o.optString("id")
        vod(a, kind, id, o.optString("title"), "", url, Store.position(id), o, null)
    }
}

/**
 * Riproduzione a schermo intero.
 * Diretta: ▲▼ (o CH+/CH−) cambia canale, i numeri vanno al canale, OK mostra i comandi.
 * Film/serie: ◀▶ 10 secondi, OK pausa, la posizione resta salvata, l'episodio dopo parte da solo.
 */
@OptIn(UnstableApi::class)
class PlayerActivity : BaseActivity(), Stoppable {
    companion object {
        /** dopo un calo della linea, per 10 minuti i canali partono già nella versione più leggera */
        @Volatile var lighterUntil = 0L
        @Volatile var reducedNoticed = false
        // 6 dicembre 2026: il formato che ha funzionato (0 = ts, 1 = m3u8) è per CANALE e con scadenza, vedi FmtPref (prima per portale, per sempre)
        private const val VLC_REQ = 781
        /** fotogrammi al secondo «standard»: una misura che dista meno di 1,5 si arrotonda a questi */
        private val FPS_STD = intArrayOf(24, 25, 30, 48, 50, 60, 100, 120)
    }

    private lateinit var pv: PlayerView
    private lateinit var spin: ProgressBar
    private lateinit var msg: TextView
    private lateinit var zap: TextView
    private lateinit var top: View
    private lateinit var bottom: View
    private lateinit var nameV: TextView
    private lateinit var subV: TextView
    private lateinit var logo: ImageView
    private lateinit var badge: TextView
    private lateinit var tStart: TextView
    private lateinit var tEnd: TextView
    private lateinit var time: ProgressBar
    private lateinit var info: TextView
    private lateinit var playPause: ImageButton

    private var player: ExoPlayer? = null
    private var live = false

    // diretta
    private var cat = Db.ALL
    private var ids = LongArray(0)
    private var idx = 0
    private var curId = 0L
    private var row: Db.Row? = null
    private var urls: List<String> = emptyList()
    private var urlIdx = 0
    private var tuneSeq = 0
    private var progs: List<Prog> = emptyList()
    private var zapBuf = ""

    // film / episodi
    private var kind = "movie"
    private var vodId = ""
    private var vodTitle = ""
    private var vodSub = ""
    private var vodUrl = ""
    /** 3.5.0: indirizzo in chiaro già riprovato in https in questa visione */
    private var clearUpgraded = false
    /** 3.5.0: VPN «sempre attiva» non disponibile: nuovo tentativo tra 5 s (canale o contenuto) */
    private val vpnRetryR = Runnable { if (!isFinishing && player != null && !kicked) { msg.visibility = View.GONE; if (live) tune(curId) else startVod() } }
    private var startPos = 0L
    private var recent: JSONObject? = null
    private var queue = JSONArray()
    private var lastSave = 0L
    /** posizione buona dei film (aggiornata ogni secondo): dopo un errore si riparte da qui */
    private var lastGoodPos = 0L

    private var blocked = false
    private var reconnects = 0
    private var bufferingSince = 0L
    /** secondi senza video che va avanti (rotellina, attese brevi a ripetizione): si azzera dopo 5 s di visione buona */
    private var stuckSec = 0
    /** rotellina a singhiozzo: niente conteggio fino a quest'ora (orologio monotono), dopo un cambio di fonte (21 novembre 2026) */
    private var stuckQuietUntil = 0L
    private var playSec = 0
    // gli eventi per il pannello stanno in Telemetry (coda unica dell'app, svuotata a ogni battito), non più qui con il tetto a 20

    // recupero automatico (Kairos Adaptive §6): blocchi, immagine ferma, errore del lettore
    private var soft = false
    private var problem = ""
    private var problemErr = ""
    private var step = 0
    private var lastAction = ""
    private var lastSrv = ""
    /** 3.5.2: server scelto dal passo «server» per il canale [chanOriginId] (non salvato): le sue versioni restano lì */
    private var chanOrigin = ""
    private var chanOriginId = 0L
    private var fixAt = 0L
    private var firstReady = false
    private val stalls = ArrayList<Long>()
    private val stallsHour = ArrayList<Long>()
    private var lastRendered = -1
    private var lastPos = -1L
    private var frozen = 0
    /** immagine «a scatti» con l'audio che va: fotogrammi mostrati e buttati nell'ultimo secondo (decoder che non ce la fa) */
    private var slowSec = 0
    private var slN = -1L
    private var slD = -1L
    private var slT = 0L
    private var lastStallAt = 0L
    private var lastFrameAt = 0L
    private var lastKind = ""
    private var lastStep = 0
    private var resolvedAt = 0L
    private var decoderProblem = false
    private var gaveUp = false
    private var vlcHandoff = false
    /** contenuto passato a VLC (VlcBack) */
    private var vlcKey = ""
    private var seeking = false
    /** il problema in cura è un blocco lungo (scala con la ricarica per prima) e non una serie di blocchi brevi */
    private var longStall = false
    /** rimasti fuori dalla finestra della diretta: dopo 3 volte si passa all'altro formato */
    private var behindLive = 0
    /** traccia audio tolta perché il decoder non parte (AC-3, MP2…): il video continua */
    private var audioOff = false
    /** tentativi con l'altro formato dopo un «non trovato» del server, per questo canale */
    private var altTried = 0
    /** HLS senza estensione nell'indirizzo: si riprova dicendo a ExoPlayer che è HLS */
    private var forceHls = false
    /** il pannello ha chiuso la visione: niente più riproduzione in questa schermata */
    private var kicked = false

    // 6 dicembre 2026: errore di rete pura (la connessione non si apre, cade o resta muta) e non una risposta del server o del
    // decoder: cambia l'ordine della scala dei rimedi (FixLadder) e VLC non si usa
    private var netErr = false
    /** la connessione non si è proprio aperta (rifiutata, timeout, nome non risolto, chiaro vietato) */
    private var connectErr = false
    /** il video era andato almeno 10 s prima del guaio (connessione caduta a metà, non un blocco all'apertura) */
    private var errStarted = false
    /** canale che non parte (StartGuard, dal Player): apertura dell'indirizzo in corso, immagine vista, altro formato già provato */
    private var chanStartAt = 0L
    private var chanShown = false
    private var startAltDone = false
    private var guardNaDone = false
    /** il formato in uso è già stato salvato come buono per questo canale (FmtPref) */
    private var fmtSaved = false
    /** attesa prima dell'avvio (VPN «sempre attiva», limite di visioni del pannello), ms; -1 = non misurata */
    private var waitMs = -1L
    /** VLC non ce l'ha fatta: al ritorno qui si aspetta e si riprova ogni 30 s, al massimo 3 volte (GiveUp; non si chiude) */
    private var vlcFailed = false
    /** 3.5.2: tentativi automatici dopo un ritorno da VLC fallito: niente nuovo rimando a VLC (VlcBack.allowed autoRetry) finché
     *  il cliente non preme OK o il canale non parte */
    private var vlcRetry = false

    // «cuscinetto crescente»: dopo un blocco breve si riparte solo con un po' più di buffer (nessun riavvio)
    private var cushioning = false
    /** cuscinetto d'avvio (3.4.49): lo arma tune() per un canale nuovo, lo consuma il primo READY. Mai per i cambi di versione
     *  dello stesso canale né per le ricariche dei rimedi: quelli devono restare rapidi */
    private var startCushionArmed = false
    private var cushionTarget = 0L
    private var cushionUntil = 0L
    /** gradini in più decisi dalla scala dei rimedi (+2 s ciascuno, fino a +6 s) */
    private var cushionExtra = 0
    private val drainSamples = ArrayList<Pair<Long, Long>>()
    private var drainUntil = 0L

    // qualità adattiva: versioni dello stesso canale (4K / FHD / HD / SD)
    private var baseRow: Db.Row? = null
    private var variants: List<Db.Variant> = emptyList()
    private var reduced = false
    private var reducedAt = 0L
    private var stayReduced = false
    private var tryingFull = false
    private var tryFullAt = 0L
    /** ridotto per la connessione (non per guasto della versione piena o scelta dell'utente) */
    private var reducedByLine = false
    /** ritorni alla qualità piena falliti su questo canale: al secondo si resta giù */
    private var fullFails = 0
    /** tetto ABR messo a mano su un HLS a più qualità senza versioni sorelle */
    private var hlsCap = 0

    // Kairos Adaptive: classe effettiva con cui è stato costruito il lettore (se cambia al prossimo avvio si ricrea)
    private var playerCls = Line.NORMAL
    /** classe della linea con cui è stato costruito il lettore (qualità e ABR, Line.net) */
    private var playerNet = Line.NORMAL
    /** versione «piena» per questo dispositivo del canale scelto (tetti di schermo, dispositivo e Qualità video): la risalita torna qui */
    private var fullId = 0L
    /** formato in uso: hls / ts / vod */
    private var fmt = ""
    /** trasferito dal misuratore con l'indirizzo in corso: i campioni valgono dopo 512 KB e 2 s */
    private var bwMs = 0L
    private var bwBytes = 0L

    // diagnostica per il pannello
    private var decoderName = ""
    private var dropped = 0L
    private var startAt = 0L
    private var playStartAt = 0L
    private var ttff = -1L
    private var fillT0 = 0L
    private var fillP0 = 0L
    private var fill = -1.0
    private var stallMs = 0L
    private lateinit var notice: TextView
    private val noticeR = Runnable { notice.visibility = View.GONE }

    // risoluzione e FPS in alto a destra (permesso «resInd» del cliente e voce «qbox» del pannello, vedi QBox): solo per i canali in diretta
    private lateinit var res: TextView
    /** altezza del video del flusso in corso (0 = non ancora nota): se cambia, è cambiata la risoluzione (qualità adattiva) */
    private var resH = 0
    /** il riquadro resta visibile da solo fino a questo istante (dopo il primo fotogramma e a ogni cambio di risoluzione) */
    private var resUntil = 0L
    private val resR = Runnable { resRefresh() }
    /** fps misurati dal decoder quando il formato non li dice (canali TS): media smorzata, 0 = non ancora */
    private var fpsMeas = 0.0
    /** ultima lettura del contatore dei fotogrammi mostrati (-1 = da rifare) e suo istante */
    private var fpsN = -1
    private var fpsT = 0L

    private val hideR = Runnable { hideOverlay() }
    private val tuneR = Runnable { if (ids.isNotEmpty()) tune(ids[idx]) }
    private val zapR = Runnable { commitZap() }
    private val retryR = Runnable { startUrl() }
    /** modalità semplice (letta all'apertura del canale) e quante volte si è riaperto lo stesso indirizzo */
    private var simple = false
    private var sameTries = 0
    /**
     * 3.6.5 (13 dicembre 2026) «modalità pulita» (voce o.plain del pannello, letta all'apertura del canale; assente = spenta =
     * tutto come nella 3.6.4). Regole in [Plain]: a visione partita, in diretta, si aspetta sulla stessa connessione.
     */
    private var plain = false
    /** il canale scelto ha già mostrato il video almeno una volta (riaprire lo stesso indirizzo non lo azzera; un altro canale sì) */
    private var plainStarted = false
    /** su questo canale troppi errori di fila: si è tornati alla scala dei rimedi di sempre, finché non va bene per 45 s */
    private var plainYield = false
    /** ultima riapertura dello stesso indirizzo per una rotellina (orologio monotono, 0 = mai) */
    private var plainSameAt = 0L
    /** rotellina: tutti i secondi fermi (anche quelli con la scorta in crescita) e la scorta letta un secondo fa (-1 = non c'è) */
    private var plainWaitSec = 0
    private var plainBuf = -1L
    /** rotellina: attese piene di fila (30 s l'una) senza che il video sia ripartito; alla quarta torna la scala di sempre (Plain.STALL_ROUNDS_MAX) */
    private var plainRounds = 0
    /** ricariche per immagine ferma su questo canale (istanti) */
    private val plainFreezes = ArrayList<Long>()
    /** riaperture dello stesso indirizzo dopo una connessione caduta: si azzera dopo 45 s di visione buona */
    private var plainDead = 0
    /** secondi di visione buona di fila */
    private var plainGoodSec = 0
    /** ultima riga «in attesa» mandata al pannello, per tipo di problema */
    private val plainNoteAt = HashMap<String, Long>()
    /** la modalità pulita comanda adesso (vedi [Plain.active]) */
    private fun plainLive(): Boolean = Plain.active(plain, live, plainStarted, plainYield)
    /** linea ancora occupata dalla connessione di prima: stesso indirizzo dopo una pausa (vedi onPlayerError) */
    private var slotTries = 0
    private val slotR = Runnable { if (!isFinishing && player != null) startUrl() }
    /** discesa anticipata in corso: versione da cui si è scesi (0 = nessuna) e quando; versioni leggere che non partivano */
    private var drainFrom = 0L
    private var drainAt = 0L
    private val badVariants = HashSet<Long>()
    /** rete assente: si aspetta che torni e si riparte da soli */
    private val netWaitR = object : Runnable {
        override fun run() {
            if (isFinishing || blocked || player == null) return
            if (Net.type() == "none") { App.main.postDelayed(this, 3_000); return }
            msg.visibility = View.GONE
            // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
            gaveUp = false
            startUrl()
        }
    }
    /** dopo «non risponde»: nuovo tentativo automatico ogni 30 s, al massimo 3 (GiveUp), poi il messaggio chiaro */
    private var giveUps = 0
    private val giveUpR = Runnable {
        if (!isFinishing && !blocked && gaveUp && player != null && GiveUp.more(giveUps)) {
            giveUps++
            step = 0; lastKind = ""
            msg.visibility = View.GONE
            showSpin()
            // 3.5.2: dopo il ritorno da VLC l'indirizzo può mancare (schermata ricreata): si riparte dal canale o dal film
            // 3.5.2: tune con retry = true non azzera il conteggio (GiveUp.resetsCount): dopo 3 tentativi resta il messaggio chiaro
            if (live && urls.isEmpty()) tune(curId, retry = true) else if (!live && vodUrl.isEmpty()) startVod() else startUrl()
        }
    }
    /** rotellina ritardata: i caricamenti brevi (zapping, piccoli vuoti di rete) non la fanno comparire */
    private val spinR = Runnable { if (!isFinishing) spin.visibility = View.VISIBLE }
    private fun showSpin() {
        if (spin.visibility == View.VISIBLE) return
        App.main.removeCallbacks(spinR)
        App.main.postDelayed(spinR, 700)
    }
    private fun hideSpin() {
        App.main.removeCallbacks(spinR)
        spin.visibility = View.GONE
    }
    private val cushionR = object : Runnable {
        override fun run() {
            val p = player
            if (!cushioning || p == null) { cushioning = false; return }
            val st = p.playbackState
            if (p.totalBufferedDuration >= cushionTarget || mono() >= cushionUntil || (st != Player.STATE_READY && st != Player.STATE_BUFFERING)) {
                cushioning = false
                p.playWhenReady = true
                if (st == Player.STATE_READY) hideSpin()
                return
            }
            App.main.postDelayed(this, 250)
        }
    }
    private val tickR = object : Runnable {
        override fun run() {
            updateTime()
            checkVpn() // 3.5.0: VPN rigida caduta a visione partita → stop e riprova (prima il flusso continuava fuori dal tunnel)
            checkStall()
            checkStuck()
            checkFreeze()
            checkSlow()
            checkResolved()
            checkReduced()
            checkDrain()
            checkDrainStart()
            checkFill()
            checkStartGuard()
            checkFmtGood()
            checkPlainGood()
            if (live) measureFps()
            if (!live) { savePos(false); goodPos() }
            Telemetry.flushIfStale() // eventi in coda da oltre un minuto: partono anche senza battito
            App.main.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 3.5.2: schermata ricreata mentre VLC era aperto: la chiave del contenuto serve al ritorno (VlcBack, blocco di 3 minuti)
        vlcKey = savedInstanceState?.getString("vlcKey").orEmpty()
        // aggiornamento obbligatorio scaduto: nessuna visione, si torna al menu dove compare il blocco
        if (Updater.must()) { finish(); return }
        setContentView(R.layout.activity_player)
        EngineReg.add(this) // app in sfondo: il motore si ferma con tutti gli altri (vedi EngineReg)
        pv = findViewById(R.id.pv)
        spin = findViewById(R.id.spin)
        msg = findViewById(R.id.msg)
        zap = findViewById(R.id.zap)
        top = findViewById(R.id.top)
        bottom = findViewById(R.id.bottom)
        nameV = findViewById(R.id.name)
        subV = findViewById(R.id.sub)
        logo = findViewById(R.id.logo)
        badge = findViewById(R.id.badge)
        tStart = findViewById(R.id.tStart)
        tEnd = findViewById(R.id.tEnd)
        time = findViewById(R.id.time)
        info = findViewById(R.id.info)
        playPause = findViewById(R.id.playPause)
        notice = findViewById(R.id.notice)
        res = findViewById(R.id.res)
        // la barra in alto cambia misura (o compare per la prima volta): il riquadro si rimette sotto l'orologio
        top.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> resPlace() }
        findViewById<View>(R.id.logoBox).clipToOutline = true
        clock(findViewById(R.id.clock))

        live = intent.getStringExtra("kind") == "live"
        val prev = findViewById<ImageButton>(R.id.prev)
        val next = findViewById<ImageButton>(R.id.next)
        findViewById<View>(R.id.back).setOnClickListener { leave() }
        playPause.setOnClickListener { togglePlay(); bump() }
        findViewById<View>(R.id.subs).setOnClickListener { tracks(C.TRACK_TYPE_TEXT) }
        findViewById<View>(R.id.audio).setOnClickListener { tracks(C.TRACK_TYPE_AUDIO) }
        val list = findViewById<View>(R.id.list)
        list.setOnClickListener { leave() }
        val hint = findViewById<TextView>(R.id.hint)
        if (live) {
            prev.setOnClickListener { zapBy(-1); bump() }
            next.setOnClickListener { zapBy(1); bump() }
            hint.text = "▲ ▼ cambia canale   ·   numeri: vai al canale   ·   INDIETRO: lista canali"
            cat = intent.getStringExtra("cat") ?: Db.ALL
            curId = intent.getLongExtra("rowId", 0)
            badge.text = "LIVE"
        } else {
            prev.setImageResource(R.drawable.ic_rew)
            next.setImageResource(R.drawable.ic_fwd)
            prev.setOnClickListener { seekBy(-10_000); bump() }
            next.setOnClickListener { seekBy(10_000); bump() }
            list.visibility = View.GONE
            hint.text = "◀ ▶ 10 secondi   ·   OK pausa   ·   ▼ audio e sottotitoli   ·   INDIETRO: esci"
            playPause.nextFocusDownId = R.id.subs
            playPause.nextFocusUpId = R.id.subs
            kind = intent.getStringExtra("kind") ?: "movie"
            vodId = intent.getStringExtra("id") ?: ""
            vodTitle = intent.getStringExtra("title") ?: ""
            vodSub = intent.getStringExtra("sub") ?: ""
            vodUrl = intent.getStringExtra("url") ?: ""
            startPos = intent.getLongExtra("pos", 0)
            recent = try { JSONObject(intent.getStringExtra("recent") ?: "") } catch (_: Exception) { null }
            queue = try { JSONArray(intent.getStringExtra("queue") ?: "[]") } catch (_: Exception) { JSONArray() }
            findViewById<View>(R.id.logoBox).visibility = View.GONE
        }
    }

    override fun onStart() {
        super.onStart()
        if (vlcHandoff) return
        startPlayback()
    }

    /**
     * Lettore e visione all'apertura e al ritorno nell'app. 3.5.2: chiamato anche da [onActivityResult] quando VLC torna indietro
     * fallito: su Android 12 e successivi il risultato arriva DOPO onStart, che con vlcHandoff ancora acceso non faceva niente
     * (schermo nero muto, nessun messaggio, nessun nuovo tentativo).
     */
    private fun startPlayback() {
        // memoria delle immagini liberata prima del lettore: il buffer video ha spazio. Le schermate già ferme sotto lasciano
        // andare sfondi e locandine (quella da cui si è partiti lo fa nel suo onStop); al ritorno si ricaricano dal disco
        Img.playerOn()
        for (a in App.alive.toList()) if (a !== this && a is BaseActivity && a.stopped) a.releaseForPlayer()
        if (player == null) {
            newPlayer()
            Pulse.stats = { stats() }
            if (vlcFailed) {
                // tornati da VLC che non ce l'ha fatta: come dopo «provato tutto», messaggio e nuovi tentativi ogni 30 s (GiveUp)
                vlcFailed = false
                vlcRetry = true
                gaveUp = true
                giveUps = 0
                hideSpin()
                showMsg(if (live) "Il canale non risponde in questo momento.\nRiprovo da solo tra poco, oppure scegli un altro canale." else "Il contenuto non si apre.\nRiprovo da solo tra poco, oppure premi OK.")
                App.main.removeCallbacks(giveUpR)
                App.main.postDelayed(giveUpR, GiveUp.DELAY_MS)
                if (live) loadIds()
            } else if (live) {
                tune(curId)
                loadIds()
            } else startVod()
        }
        App.main.removeCallbacks(tickR)
        App.main.post(tickR)
    }

    /** EngineReg: nessuna schermata dell'app visibile, il motore si ferma anche se qualche strada l'ha lasciato acceso */
    override fun stop() {
        App.main.removeCallbacks(retryR); App.main.removeCallbacks(slotR); App.main.removeCallbacks(giveUpR)
        App.main.removeCallbacks(netWaitR); App.main.removeCallbacks(tuneR)
        stopCushion()
        try { player?.stop() } catch (_: Exception) {}
    }

    /**
     * 3.5.2: UN solo punto che ferma tutti i timer della schermata (onStop e onDestroy). Prima le due liste erano diverse e
     * ne mancava qualcuno (vpnRetryR, spinR…): un timer rimasto poteva riaprire un flusso con l'app in sottofondo.
     */
    private fun stopTimers() {
        for (r in arrayOf(tickR, slotR, retryR, netWaitR, giveUpR, cushionR, tuneR, vpnRetryR, hideR, zapR, spinR, noticeR, resR))
            App.main.removeCallbacks(r)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("vlcKey", vlcKey)
    }

    override fun onStop() {
        super.onStop()
        stopTimers()
        // 3.5.2: i timer che avrebbero nascosto avviso, barra, rotellina e numero digitato sono appena stati tolti: si nasconde
        // tutto adesso, altrimenti al ritorno restavano a schermo sopra il video
        if (::res.isInitialized) { // «res» è l'ultima vista letta in onCreate
            notice.visibility = View.GONE
            zapBuf = ""; zap.visibility = View.GONE
            hideOverlay()
            hideSpin()
        }
        tuneSeq++ // 3.5.2: un canale ancora in preparazione in sottofondo non parte più a schermata ferma
        drainSamples.clear()
        if (!live) {
            savePos(true)
            // al ritorno nell'app si riparte da qui, non dal punto di partenza iniziale
            player?.let { p -> if (p.currentPosition > 0) startPos = p.currentPosition }
        }
        // problema in corso e il cliente è uscito
        closeProblem()
        sendEvents()
        releasePlayer()
        Line.save(true)
        Pulse.stats = null
        Pulse.watch(null)
        Img.playerOff() // cache delle immagini di nuovo alla misura normale
    }

    override fun onDestroy() {
        super.onDestroy()
        stopTimers()
        EngineReg.remove(this)
        sendEvents()
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == VLC_REQ) {
            vlcHandoff = false
            // 6 dicembre 2026: VLC ha fallito 3 volte e torna qui: si resta su ExoPlayer con «Riprovo tra poco» (vedi onStart)
            if (resultCode == VlcActivity.RESULT_FAILED) {
                VlcBack.failed(vlcKey, mono()) // per 3 minuti niente rimando a VLC, poi sì (VlcBack)
                event("error", "VLC non parte: torno a ExoPlayer", "non risolto", data?.getStringExtra("err") ?: "vlc")
                if (player != null) {
                    // 3.5.2: schermata ricreata mentre VLC era aperto (poca memoria): onStart ha già riaperto il contenuto. Nessun
                    // segno «VLC fallito» da usare dopo (un ritorno successivo mostrava «non risponde» senza aprire niente):
                    // solo niente nuovo rimando a VLC durante questo tentativo
                    vlcRetry = true
                    return
                }
                vlcFailed = true
                // 3.5.2: schermata già visibile (Android 12+: onStart è già passato) → messaggio e nuovi tentativi adesso
                if (!stopped) startPlayback()
                return
            }
            VlcBack.ok(vlcKey)
            setResult(resultCode, data)
            finish()
        }
    }

    private fun newPlayer() {
        playerCls = Line.cls()
        playerNet = Line.net()
        hlsCap = 0
        val p = Players.build(this, live, soft, cls = playerCls, net = playerNet)
        player = p
        pv.player = p
        p.addListener(listener)
        p.addAnalyticsListener(analytics)
    }

    private fun releasePlayer() {
        val p = player ?: return
        player = null
        pv.player = null
        cushioning = false
        try { p.removeListener(listener); p.removeAnalyticsListener(analytics); p.release() } catch (_: Exception) {}
    }

    /** le classi si ricalcolano a ogni avvio: se sono cambiate da quando il lettore è stato costruito, lo si ricrea */
    private fun ensureClass() {
        if (player == null || (Line.cls() == playerCls && Line.net() == playerNet)) return
        releasePlayer()
        newPlayer()
    }

    private val analytics = object : AnalyticsListener {
        override fun onVideoDecoderInitialized(eventTime: AnalyticsListener.EventTime, decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
            this@PlayerActivity.decoderName = decoderName
        }
        override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
            dropped += droppedFrames
        }
        /** campioni del misuratore condiviso: contano solo con i segmenti HLS, dopo 512 KB e 2 s, e se non sono la stima iniziale */
        override fun onBandwidthEstimate(eventTime: AnalyticsListener.EventTime, totalLoadTimeMs: Int, totalBytesLoaded: Long, bitrateEstimate: Long) {
            if (fmt != "hls") return
            bwMs += totalLoadTimeMs
            bwBytes += totalBytesLoaded
            if (bwMs < 2_000 || bwBytes < 512 * 1024 || bitrateEstimate <= 0 || bitrateEstimate == Players.meterInitial) return
            Line.sample(bitrateEstimate)
        }
    }

    override fun onKicked() {
        kicked = true
        blocked = true
        App.main.removeCallbacks(giveUpR)
        App.main.removeCallbacks(netWaitR)
        App.main.removeCallbacks(retryR)
        App.main.removeCallbacks(tuneR)
        stopCushion()
        player?.stop()
        Pulse.watch(null)
        // «Disconnetti» dal pannello: il lettore si chiude senza messaggi (i controlli a distanza sono invisibili al cliente)
        finish()
    }

    /* ---------------- eventi del lettore ---------------- */
    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            when (state) {
                Player.STATE_BUFFERING -> { showSpin(); if (bufferingSince == 0L) bufferingSince = mono() }
                Player.STATE_READY -> {
                    hideSpin()
                    // partito nell'http del pannello dopo un https rotto (Http.tryClear): ora si ricorda «https no» per questo server
                    if (!firstReady) try { Http.clearWorked(curUrl()) } catch (_: Throwable) {}
                    msg.visibility = View.GONE
                    val now = mono()
                    // stallo = caricamento di almeno 1 s a video partito da almeno 4 s (non all'avvio, dopo un salto o un cambio traccia)
                    if (firstReady && bufferingSince > 0L && !seeking && now - bufferingSince >= 1_000 && bufferingSince - playStartAt >= 4_000) {
                        stallMs += now - bufferingSince
                        stalled()
                    }
                    if (!firstReady) { playStartAt = now; fillT0 = now; fillP0 = player?.bufferedPosition ?: 0L; slotTries = 0; drainFrom = 0L }
                    if (startCushionArmed) { startCushionArmed = false; startCushion() }
                    seeking = false
                    firstReady = true
                    reconnects = 0
                    // 3.6.5: con la modalità pulita i tentativi dopo «non risponde» si azzerano solo dopo 45 s di visione buona
                    // (checkPlainGood), non a ogni «pronto»: un canale che parte e si ferma subito non ricomincia il giro da capo
                    if (Plain.readyResetsGiveUp(plain, live)) giveUps = 0
                    if (plain && live && !plainStarted) {
                        plainStarted = true
                        // da qui, riaprendo lo stesso indirizzo resta l'ultima immagine invece dello schermo nero (come già nei
                        // cambi di versione, vedi tune); al prossimo canale tune() lo rimette com'era
                        pv.setKeepContentOnPlayerReset(true)
                    }
                    vlcRetry = false
                    bufferingSince = 0L
                    // il formato si salva come buono solo dopo 30 s di visione senza blocchi (checkFmtGood), non a ogni «pronto»
                }
                Player.STATE_ENDED -> {
                    bufferingSince = 0L
                    if (live) {
                        // il flusso si è chiuso: si ricollega, ma con pause sempre più lunghe e al massimo 5 volte
                        // 3.6.5, modalità pulita: il primo ricollegamento subito (0 ms), poi le pause di sempre (Plain.endedDelayMs)
                        if (reconnects < 5 && !blocked) { reconnects++; App.main.postDelayed(retryR, if (plainLive()) Plain.endedDelayMs(reconnects) else 1500L * reconnects) }
                        else if (!blocked) { reconnects = 0; recover("error", "il flusso si chiude di continuo") }
                    } else {
                        val p = player
                        val d = p?.duration ?: 0L
                        // fine vera solo oltre il 90 %: prima è il server che ha chiuso la transcodifica, si riprende da dove si era
                        if (p == null || (d > 0 && d != C.TIME_UNSET && p.currentPosition >= d * 9 / 10)) onEnded()
                        else recover("error", "flusso chiuso dal server")
                    }
                }
                else -> {}
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            playPause.setImageResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
            if (isPlaying) bufferingSince = 0L
        }

        override fun onRenderedFirstFrame() {
            chanShown = true
            if (ttff < 0 && startAt > 0) ttff = mono() - startAt
            if (live) resFlash(6_000) // canale aperto: risoluzione e FPS per qualche secondo
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            val h = videoSize.height
            val q = when { h >= 2000 -> "4K"; h >= 1000 -> "FHD"; h >= 700 -> "HD"; h > 0 -> "SD"; else -> "" }
            badge.text = QBox.badge(q, live, Remote.qbox) // voce «qbox» del pannello: con «Senza sigla» o «Nascosto» niente FHD/HD
            badge.visibility = if (badge.text.isEmpty()) View.GONE else View.VISIBLE
            if (live && h > 0) {
                // risoluzione cambiata a visione partita (qualità adattiva): di nuovo per qualche secondo
                val changed = resH > 0 && h != resH
                resH = h
                if (changed) resFlash(4_000) else resRefresh()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val p = player ?: return
            val code = error.errorCode
            var name = error.errorCodeName.removePrefix("ERROR_CODE_").lowercase(Locale.ROOT) + httpSuffix(error)
            val cur = curUrl()
            // 3.5.0: nome del server non risolto (blocco DNS dell'operatore): lo scudo DNS lo viene a sapere anche dal
            // lettore (prima solo dalle liste, Http.kt) e il pannello riceve l'evento «dns»
            val dnsHost = if (unknownHost(error)) hostOf(cur) else null
            if (dnsHost != null) {
                name = "dns · nome non risolto · $dnsHost"
                try { DnsShield.noteFail(dnsHost) } catch (_: Throwable) {}
                event("dns", "nome non risolto", "applicato", dnsHost)
            }
            // 3.6.5 (13 dicembre 2026): il collegamento al server non si apre e forse si stava usando il DNS normale perché quelli
            // cifrati non rispondevano (DohResolver, ricordo di 5 minuti): può essere l'indirizzo finto dell'operatore. Il ricordo
            // si cancella, così la riapertura chiede di nuovo al DNS cifrato
            if (dnsHost != null || FixLadder.connectCode(code)) try { DohResolver.forgetDown(hostOf(cur)) } catch (_: Throwable) {}
            // 3.5.0: flusso in chiaro (http) rifiutato con «solo https» (Players.build): niente rimedi a vuoto, al cliente la frase chiara
            if (NetPolicy.cleartextError(error)) {
                if (NetPolicy.isClear(cur) && !clearUpgraded) {
                    // si prova una volta lo stesso indirizzo in https (443): lo stesso motore dietro Caddy
                    clearUpgraded = true
                    if (live) urls = urls.map { NetPolicy.upgrade(it) } else vodUrl = NetPolicy.upgrade(vodUrl)
                    startUrl(if (live) null else p.currentPosition)
                    return
                }
                event("error", "flusso in chiaro rifiutato", "non risolto", name)
                try { p.stop() } catch (_: Exception) {}
                hideSpin()
                showMsg(NetPolicy.CLEAR_MSG)
                return
            }
            if (code == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                // rimasti fuori dalla finestra della diretta: si torna al bordo, al massimo 3 volte, poi l'altro formato
                if (++behindLive <= 3) { seeking = true; p.seekToDefaultPosition(); p.prepare(); return }
                behindLive = 0
                // 3.6.5, modalità pulita: a visione partita niente cambio di formato da soli (più sotto: stesso indirizzo)
                if (live && urls.size > 1 && !plainLive()) { urlIdx = (urlIdx + 1) % urls.size; startUrl(); return }
            }
            // rete assente (Wi-Fi caduto): non si consumano i rimedi, si aspetta che torni
            if (code in 2000..2999 && Net.type() == "none") {
                hideSpin()
                showMsg("Connessione assente.\nLa visione riprende da sola appena torna la rete.")
                App.main.removeCallbacks(netWaitR)
                App.main.postDelayed(netWaitR, 3_000)
                return
            }
            // 6 dicembre 2026 (sera), modalità «auto»: il flusso andava al gemello https (la prova lo aveva trovato valido) e non è
            // partito. Si riprova subito lo stesso indirizzo nell'http del pannello (Http.tryClear, 90 s, senza ricordare niente): se
            // parte, a «pronto» Http.clearWorked ricorda «https no» per 6 ore; se non parte nemmeno in http (canale spento dal
            // fornitore) l'https del server resta. Una volta sola: durante la prova Http.httpsUsed è falso. Solo all'avvio (a visione
            // partita un errore è quasi sempre passeggero) e non con «linea occupata» (403/429/…: la conta il fornitore)
            // 3.6.5, modalità pulita: riaprendo lo stesso indirizzo a visione partita «firstReady» torna falso, ma non è un avvio
            if (code in 2000..2999 && !firstReady && !plainLive() && Http.httpsUsed(cur) && !(code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS && httpCode(error) in SLOT_BUSY)) {
                Http.tryClear(cur)
                event("error", "https del server non va: provo l'http del pannello", "applicato", name)
                startUrl(if (live) null else p.currentPosition)
                return
            }
            // subito dopo un avvio (cambio di versione o di canale) il fornitore può contare ancora la connessione di prima
            // (linee con una sola connessione): 403/429/458/503/509 prima dell'immagine ⇒ stesso indirizzo dopo 1 - 2 - 3 s,
            // prima di cambiare formato o versione
            // 3.6.5, modalità pulita: vale anche a visione partita (stesso indirizzo dopo 1 - 2 - 3 s, al massimo 3 volte; il
            // conteggio si azzera al primo «pronto» e dopo 45 s di visione buona)
            if (live && code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS && (!firstReady || plainLive()) && slotTries < 3 && httpCode(error) in SLOT_BUSY) {
                slotTries++
                showSpin()
                App.main.removeCallbacks(slotR)
                App.main.postDelayed(slotR, 1_000L * slotTries)
                return
            }
            // discesa anticipata e la versione leggera dà errore prima di partire: si torna a quella di prima (stava ancora andando)
            if (live && drainFrom > 0L && !firstReady && drainBack(name.ifEmpty { "errore" })) return
            // il server non ha questo formato (es. m3u8 non abilitato): subito l'altro, senza attese
            // 3.6.5, modalità pulita: a visione partita il formato non si cambia da soli nemmeno qui (il canale andava in questo
            // formato fino a un attimo fa): si riapre lo stesso indirizzo (recover → plainRecover) e solo dopo Plain.DEAD_MAX
            // riaperture di fila si torna alla scala di sempre
            if (live && !plainLive() && (code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS || code == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND) && urls.size > 1 && altTried < urls.size - 1) {
                altTried++
                urlIdx = (urlIdx + 1) % urls.size
                startUrl()
                return
            }
            // indirizzo senza estensione che in realtà è HLS: si riprova una volta come HLS
            if (!forceHls && (code == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED || code == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED)) {
                forceHls = true
                startUrl(if (live) null else p.currentPosition)
                return
            }
            // decoder audio che non parte (AC-3, MP2…): via la traccia audio, il video continua; niente decodifica software
            val mime = (error as? ExoPlaybackException)?.rendererFormat?.sampleMimeType ?: ""
            // modalità semplice: l'audio che il dispositivo non sa leggere (AC-3, MP2) lo legge VLC, già dentro l'app; si toglie solo se VLC non si può usare
            if (code in 4000..4999 && mime.startsWith("audio/") && simple && fallbackToVlc()) return
            if (code in 4000..4999 && mime.startsWith("audio/") && !audioOff) {
                audioOff = true
                p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
                Ui.toast("Audio non supportato dal dispositivo: video senza audio")
                event("error", "audio disattivato", "applicato", name)
                startUrl(if (live) null else p.currentPosition)
                return
            }
            // 4000-4999 = errori del decoder (lì serve la decodifica software), il resto è rete o formato. Rete pura (connessione non
            // aperta, caduta o muta, nome non risolto): la scala mette il server di riserva al primo o al secondo posto (FixLadder)
            recover("error", name, decoderError = code in 4000..4999,
                net = dnsHost != null || FixLadder.netCode(code), connect = dnsHost != null || FixLadder.connectCode(code))
        }
    }

    /* ---------------- recupero automatico ---------------- */
    /** orologio che non salta (le chiavette senza batteria tampone correggono l'ora all'avvio) */
    private fun mono(): Long = android.os.SystemClock.elapsedRealtime()

    /** canale (o titolo) per il conteggio degli stalli della linea: uguale per tutte le versioni del canale */
    private fun stallKey(): String = if (live) (baseRow ?: row)?.s("k") ?: "" else vodId

    /** un blocco breve a metà visione: ai primi due si allarga il cuscinetto, al terzo in 90 s si scende di versione */
    private fun stalled() {
        val now = mono()
        stalls.add(now); stallsHour.add(now); lastStallAt = now
        stalls.removeAll { now - it > 90_000 }
        Line.stall(stallKey())
        if (live && playStartAt > 0L) StartCushion.mark(now, stallKey(), now - playStartAt)
        if (simple) return // modalità semplice: il video riparte appena ha dati, niente pausa e niente cambi per i blocchi brevi
        if (plainLive()) return // 3.6.5, modalità pulita: lo stesso, anche senza la modalità semplice (niente cuscinetto, niente discese)
        if (stalls.size >= 3) { stalls.clear(); recover("stall", "3 blocchi in 90 s") }
        else cushion(stalls.size)
    }

    /**
     * «Cuscinetto crescente»: dopo il 1º e il 2º blocco nessun riavvio; al ritorno in READY si resta fermi finché il
     * buffer non copre rebuffer + 2 s × blocchi (al massimo +6 s, attesa massima 15 s, controllo ogni 250 ms).
     */
    private fun cushion(n: Int) {
        val p = player ?: return
        cushionTarget = Players.buf(live, playerCls).rebuffer + (2_000L * (n + cushionExtra)).coerceAtMost(6_000L)
        if (p.totalBufferedDuration >= cushionTarget) return
        cushioning = true
        cushionUntil = mono() + 15_000
        p.playWhenReady = false
        App.main.removeCallbacks(cushionR)
        App.main.postDelayed(cushionR, 250)
    }

    /**
     * «Cuscinetto d'avvio» (3.4.49, vedi [StartCushion]): se nell'ultima mezz'ora più canali si sono bloccati poco dopo la
     * partenza, questo canale parte solo quando ha qualche secondo di video da parte (al massimo 4 s di attesa). Il cliente
     * vede il caricamento un attimo più lungo, non la rotellina a metà visione. Con il buffer «Veloce» scelto dal pannello
     * non si fa: lì il titolare ha chiesto la partenza più rapida possibile.
     */
    private fun startCushion() {
        val p = player ?: return
        if (!live || cushioning || blocked || kicked || simple || plain) return // 3.6.5: mai con la modalità pulita
        if (Remote.player("p.buffer", "mt") == "fast") return
        val want = StartCushion.want(mono())
        if (want <= 0L || p.totalBufferedDuration >= want) return
        cushionTarget = want
        cushioning = true
        cushionUntil = mono() + StartCushion.MAX_WAIT_MS
        p.playWhenReady = false
        showSpin()
        App.main.removeCallbacks(cushionR)
        App.main.postDelayed(cushionR, 250)
    }

    private fun stopCushion() {
        App.main.removeCallbacks(cushionR)
        if (cushioning) { cushioning = false; player?.playWhenReady = true; if (player?.playbackState == Player.STATE_READY) hideSpin() }
    }

    /**
     * rotellina che gira «a singhiozzo»: il caricamento si ferma e riparte per un attimo di continuo, così [checkStall]
     * (12 s di caricamento di fila) non scatta mai. Qui si contano i secondi in cui il video non va avanti; bastano 5 s di
     * visione buona per azzerarli. Oltre 10 s è un blocco lungo (dopo un cambio di fonte 20 s di pausa): altro formato, versione più leggera, poi ricarica
     */
    private fun checkStuck() {
        val p = player ?: return
        if (!live || blocked || kicked || gaveUp || cushioning || seeking || !p.playWhenReady || p.playbackState == Player.STATE_ENDED || p.playbackState == Player.STATE_IDLE) { stuckSec = 0; playSec = 0; return }
        // 3.6.5, modalità pulita a visione partita: 30 s invece di 10, e i secondi in cui la scorta cresce non contano (plainStuck)
        if (plainLive()) { plainStuck(p); return }
        if (p.isPlaying) {
            if (++playSec >= 5) stuckSec = 0
            return
        }
        playSec = 0
        // 6 dicembre 2026: prima del primo «pronto» ci pensa StartGuard (3.5.2: «avvio lento» a 10 s, mai prima; vedi
        // checkStartGuard); qui si contano solo le rotelline a visione partita
        if (!firstReady) { stuckSec = 0; return }
        // 21 novembre 2026: 10 s, e per 20 s dopo un cambio di fonte non si conta (come Kairos Pro 2.8.18 e KAIROS HEAVY 1.0.13).
        // Con 4 s fissi (19 novembre) i cambi si rincorrevano: ogni cambio apre una connessione nuova, il server tiene occupata
        // per qualche secondo quella vecchia e la visione si bloccava di continuo
        if (firstReady && mono() < stuckQuietUntil) { stuckSec = 0; return }
        val limit = 10
        if (++stuckSec < limit) return
        stuckSec = 0
        bufferingSince = 0L
        stallsHour.add(mono()); lastStallAt = mono()
        if (firstReady) Line.stall(stallKey())
        if (problem == "stall" && !longStall) { event(problem, lastAction.ifEmpty { "nessuna" }, "chiuso", problemErr); problem = ""; fixAt = 0L }
        if (firstReady) stuckQuietUntil = mono() + 20_000L
        recover("stall", if (firstReady) "rotellina per oltre $limit s" else "avvio lento", long = true)
    }

    /**
     * 3.6.5, modalità pulita, canale in diretta che ha già mostrato il video: la rotellina (anche quella dopo aver riaperto lo
     * stesso indirizzo) si conta qui e solo qui; [checkStall] e [checkStartGuard] non intervengono. Si interviene dopo
     * Plain.WAIT_SEC secondi fermi; un secondo in cui la scorta è cresciuta (stanno arrivando dati) non conta, ma in ogni
     * caso non oltre Plain.HARD_SEC. Poi decide [plainRecover]: stesso indirizzo al massimo una volta al minuto, altrimenti si aspetta.
     */
    private fun plainStuck(p: ExoPlayer) {
        if (p.isPlaying) {
            plainBuf = -1L
            if (++playSec >= 5) { stuckSec = 0; plainWaitSec = 0; plainRounds = 0 }
            return
        }
        playSec = 0
        val buf = p.totalBufferedDuration
        val grow = Plain.growing(plainBuf, buf)
        plainBuf = buf
        plainWaitSec++
        stuckSec = Plain.waitTick(stuckSec, grow)
        if (!Plain.waitOver(stuckSec, plainWaitSec)) return
        stuckSec = 0
        plainWaitSec = 0
        plainBuf = -1L
        // un'altra attesa piena senza video: alla quarta di fila (circa 2 minuti) plainRecover lascia fare alla scala di sempre
        plainRounds++
        recover("stall", "rotellina per oltre ${Plain.WAIT_SEC} s", long = true)
    }

    /** 3.6.5, modalità pulita: 45 s di visione buona di fila azzerano i conteggi dei tentativi (non più ogni «pronto») */
    private fun checkPlainGood() {
        val p = player
        if (!plain || !live || p == null) { plainGoodSec = 0; return }
        plainGoodSec = Plain.goodTick(plainGoodSec, p.isPlaying)
        if (plainGoodSec != Plain.GOOD_SEC) return
        giveUps = 0
        plainDead = 0
        slotTries = 0
        plainRounds = 0
        plainYield = false
    }

    /**
     * 3.6.5, modalità pulita a visione partita (chiamato da [recover]): true = ci ha pensato lei, false = la scala di sempre.
     * Mai altro formato, altro server, altra versione, VLC o lo stop con il messaggio: solo lo stesso indirizzo, oppure niente.
     * Al pannello va una riga vera («applicato», mai «risolto»); quando non si fa niente apposta, al massimo una al minuto per tipo.
     */
    private fun plainRecover(kind: String, err: String, decoderError: Boolean): Boolean {
        val now = mono()
        when (Plain.decide(kind, err, decoderError, now, plainSameAt, plainFreezes, plainDead, plainRounds)) {
            "same" -> {
                plainSameAt = now
                if (bufferingSince > 0L) stallMs += now - bufferingSince
                stallsHour.add(now); lastStallAt = now
                Line.stall(stallKey())
                event(kind, Plain.SAME_ACTION, "applicato", err)
                applyFix("same") // il flusso di prima si chiude, poi lo stesso indirizzo dopo 2 - 3 - 4 s
            }
            "reload" -> {
                plainFreezes.add(now)
                plainFreezes.removeAll { now - it > Plain.FREEZE_WINDOW_MS }
                event(kind, Plain.RELOAD_ACTION, "applicato", err)
                App.main.removeCallbacks(retryR)
                App.main.postDelayed(retryR, 1_200)
            }
            "reconnect" -> {
                val wait = Plain.deadDelayMs(plainDead)
                plainDead++
                // «nuovo tentativo…»: il pannello li conta come passi dello stesso problema, non come un errore ciascuno
                event(kind, "nuovo tentativo $plainDead: stesso indirizzo", "applicato", err)
                showSpin()
                App.main.removeCallbacks(retryR)
                App.main.postDelayed(retryR, wait)
            }
            "wait", "report" -> {
                val key = kind + "|" + err
                if (Plain.noteAllowed(now, plainNoteAt[key] ?: 0L)) {
                    plainNoteAt[key] = now
                    event(kind, if (kind == "stall") Plain.WAIT_ACTION else Plain.REPORT_ACTION, "applicato", err)
                }
            }
            else -> {
                // errore del decoder, video nero, troppe riaperture di fila o rotellina da circa 2 minuti: torna la scala di sempre (con i suoi
                // controlli), finché la visione non va bene per 45 s (checkPlainGood) o il cliente non cambia canale
                plainYield = true
                return false
            }
        }
        return true
    }

    /** un blocco di oltre 12 s in diretta (20 nei film) o un avvio di oltre 20 s, solo mentre il lettore sta davvero caricando */
    private fun checkStall() {
        val p = player ?: return
        if (bufferingSince == 0L || blocked) return
        if (plainLive()) {
            // 3.6.5, modalità pulita a visione partita: la rotellina la conta plainStuck (30 s, scorta in crescita). Ma checkStuck
            // non guarda mentre «seeking» è vero (ritorno al bordo della diretta, cambio traccia, qualità più bassa), e «seeking»
            // si spegne solo a «pronto»: se dopo 12 s il video non è tornato non è più un caricamento voluto, e da qui conta plainStuck
            if (seeking && p.playbackState == Player.STATE_BUFFERING && mono() - bufferingSince > 12_000L) seeking = false
            return
        }
        if (p.playbackState != Player.STATE_BUFFERING) return
        val d = mono() - bufferingSince
        val limit = if (!firstReady) 20_000 else if (live) 12_000 else 20_000
        if (d > limit) {
            bufferingSince = 0L
            stallsHour.add(mono()); lastStallAt = mono()
            stallMs += d
            if (firstReady) Line.stall(stallKey())
            // una serie di blocchi brevi era già in cura: il blocco lungo ha la sua scala (ricarica per prima)
            if (problem == "stall" && !longStall) { event(problem, lastAction.ifEmpty { "nessuna" }, "chiuso", problemErr); problem = ""; fixAt = 0L }
            recover("stall", if (firstReady) "blocco di oltre ${limit / 1000} s" else "avvio lento", long = true)
        }
    }

    /** immagine ferma con l'audio che va avanti: nessun fotogramma nuovo per 8 secondi mentre il tempo avanza (non sotto i 5 fps: radio, immagini fisse) */
    private fun checkFreeze() {
        val p = player ?: return
        val f = p.videoFormat
        if (p.playbackState != Player.STATE_READY || !p.playWhenReady || f == null) { frozen = 0; lastRendered = -1; return }
        if (f.frameRate > 0f && f.frameRate <= 5f) { frozen = 0; return }
        // fine di un film: la traccia video spesso finisce qualche secondo prima dell'audio
        if (!live && p.duration > 0 && p.duration - p.currentPosition < 10_000) { frozen = 0; return }
        val c = p.videoDecoderCounters ?: return
        c.ensureUpdated()
        val n = c.renderedOutputBufferCount
        val pos = p.currentPosition
        frozen = if (n == lastRendered && pos != lastPos) frozen + 1 else 0
        if (n != lastRendered) lastFrameAt = mono()
        lastRendered = n
        lastPos = pos
        if (frozen >= 8) {
            frozen = 0
            recover("freeze", if (n <= 0) "video nero" else "immagine ferma") // 23 novembre 2026: nessun fotogramma = video nero con l'audio
        }
    }

    /**
     * immagine «a scatti» con l'audio che va (checkFreeze vede solo lo zero assoluto): per 6 s di fila meno del 35% dei
     * fotogrammi del canale, oppure più fotogrammi buttati che mostrati → stessa scala dell'immagine ferma
     */
    private fun checkSlow() {
        val p = player ?: return
        val f = p.videoFormat
        val now = mono()
        if (p.playbackState != Player.STATE_READY || !p.playWhenReady || f == null || !firstReady || cushioning || seeking ||
            playStartAt == 0L || now - playStartAt < 10_000L || (f.frameRate > 0f && f.frameRate <= 5f)) { slowSec = 0; slN = -1L; return }
        val c = p.videoDecoderCounters ?: return
        c.ensureUpdated()
        val fr = c.renderedOutputBufferCount.toLong(); val dr = c.droppedBufferCount.toLong()
        if (slN >= 0 && fr >= slN && dr >= slD && now - slT >= 500L) {
            val secs = (now - slT) / 1000f
            val shown = (fr - slN) / secs; val lost = (dr - slD) / secs; val want = f.frameRate
            val slow = shown > 0f && ((want >= 10f && shown < want * 0.35f) || (lost >= 5f && lost > shown))
            if (slow) slowSec++ else slowSec = 0
        }
        slN = fr; slD = dr; slT = now
        // 3.6.5, modalità pulita: l'immagine a scatti si segnala soltanto (plainRecover), niente rimedi e niente «versione pesante» imparata
        if (slowSec >= 6) { slowSec = 0; slN = -1L; if (!plainLive()) learnHeavy(); recover("freeze", "immagine a scatti") }
    }

    /** immagine a scatti con la decodifica hardware su una versione FHD o 4K: il dispositivo lo impara (Line.heavy, 2 canali in 7 giorni) */
    private fun learnHeavy() {
        if (!live || soft || swDecoder()) return
        val q = row?.l("q")?.toInt() ?: return
        Line.heavy(q, stallKey())
    }

    private fun checkDrain() {
        if (plain && live) { drainSamples.clear(); return } // 3.6.5, modalità pulita: mai la discesa anticipata
        if (Remote.player("o.drainQ", "true") == "false" || !QualityPolicy.lineDowngrades(Remote.player("o.adaptQ", "true") != "false", Remote.player("p.quality", "auto"))) { drainSamples.clear(); return }
        val p = player ?: return
        val now = mono()
        if (!live || !firstReady || p.playbackState != Player.STATE_READY || !p.isPlaying || problem.isNotEmpty() ||
            seeking || cushioning || blocked || (tryingFull && now - tryFullAt < 30_000L)) {
            drainSamples.clear()
            return
        }
        if (now < drainUntil) { drainSamples.clear(); return }
        val cur = p.totalBufferedDuration
        drainSamples.add(now to cur)
        drainSamples.removeAll { now - it.first > 25_000L }
        // calo vero e costante verso lo stallo (non un vuoto del Wi-Fi): solo il canale in onda, i successivi partono pieni
        if (!QualityPolicy.draining(drainSamples, now, cur, QualityPolicy.drainThreshold(Players.buf(true, playerCls).rebuffer))) return
        val r = row ?: return
        val from = r.l("_id")
        if (lighterThan(r) == null || !switchLighter(byLine = true, carry = false)) return
        drainFrom = from
        drainAt = now
        drainSamples.clear()
        drainUntil = now + 60_000L
        event("stall", "qualità ridotta in anticipo", "risolto", "buffer in calo")
    }

    /**
     * la versione leggera della discesa anticipata non parte (errore, o niente immagine entro 6 s): si torna a quella di prima,
     * che stava ancora andando; su questo canale niente discese anticipate per 10 minuti, e quella versione leggera si salta
     */
    private fun drainBack(why: String): Boolean {
        val from = drainFrom
        if (from <= 0L) return false
        drainFrom = 0L
        if (baseRow?.l("_id") != curId) return false // nel frattempo il cliente ha cambiato canale
        row?.l("_id")?.let { badVariants.add(it) }
        drainUntil = mono() + 10 * 60_000L
        reduced = false
        event("stall", "versione leggera non partita: torno a quella di prima", "risolto", why)
        tune(from, variant = true)
        return true
    }

    private fun checkDrainStart() {
        if (drainFrom > 0L && !firstReady && mono() - drainAt >= 6_000L) drainBack("avvio oltre 6 s")
    }

    /** fill-ratio dei primi 10 s: secondi di video che arrivano per ogni secondo reale (sul TS: > 1 la linea regge il canale) */
    private fun checkFill() {
        val p = player ?: return
        if (fillT0 == 0L || fill >= 0) return
        val dt = mono() - fillT0
        if (dt < 10_000) return
        fill = ((p.bufferedPosition - fillP0).toDouble() / dt).coerceAtLeast(0.0)
        fillT0 = 0L
    }

    private fun goodPos() {
        val p = player ?: return
        if (p.isPlaying && p.currentPosition > 0) lastGoodPos = p.currentPosition
    }

    private fun swDecoder(): Boolean = decoderName.startsWith("OMX.google") || decoderName.startsWith("c2.android")

    /**
     * Problema risolto quando la visione è regolare abbastanza a lungo:
     * blocchi = 90 s senza blocchi; immagine ferma = fotogrammi che avanzano; errore = 10 s di visione.
     */
    private fun checkResolved() {
        if (problem.isEmpty() || fixAt == 0L) return
        val p = player ?: return
        val now = mono()
        if (!p.isPlaying || bufferingSince != 0L) return
        val ok = when (problem) {
            "stall" -> now - fixAt > 90_000 && now - lastStallAt > 90_000
            "freeze" -> now - fixAt > 10_000 && frozen == 0 && now - lastFrameAt < 2_000
            else -> now - fixAt > 10_000
        }
        if (!ok) return
        // il rimedio permanente del dispositivo (SurfaceFix) si impara solo se la ricarica ha sbloccato il decoder hardware
        if (problem == "freeze" && lastAction == "ricaricato" && decoderName.isNotEmpty() && !swDecoder()) SurfaceFix.learn(this)
        event(problem, lastAction, "risolto", problemErr)
        // se lo stesso problema torna entro 3 minuti si riparte dal passo successivo, non da capo
        lastKind = problem; lastStep = step; resolvedAt = now
        sameTries = 0
        problem = ""
        fixAt = 0L
    }

    /** chiude il problema in corso (il cliente ha cambiato canale, episodio o è uscito) */
    private fun closeProblem() {
        if (problem.isNotEmpty()) event(problem, lastAction.ifEmpty { "nessuna" }, "chiuso", problemErr)
        problem = ""
        fixAt = 0L
        lastKind = ""
    }

    /**
     * Prova le soluzioni in ordine senza far uscire il cliente. L'ordine dipende dal problema:
     * blocchi brevi ripetuti = linea (prima la versione più leggera, mai la ricarica per prima); blocco lungo = ricarica;
     * immagine ferma o errore del decoder = dispositivo (decodifica software).
     */
    private fun recover(kind: String, err: String, decoderError: Boolean = false, long: Boolean = false, net: Boolean = false, connect: Boolean = false) {
        val p = player ?: return
        if (blocked) return
        // 3.6.5 (13 dicembre 2026), modalità pulita: a visione partita, in diretta, si aspetta o si riapre lo stesso indirizzo
        // (plainRecover); la scala qui sotto resta per l'avvio, per i film, per il decoder e dopo troppe riaperture di fila
        if (plainLive() && plainRecover(kind, err, decoderError)) return
        drainSamples.clear()
        val now = mono()
        val fresh = problem.isEmpty()
        if (fresh) {
            problem = kind; problemErr = err; lastAction = ""; lastSrv = ""
            longStall = long
            step = if (kind == lastKind && now - resolvedAt < 180_000) lastStep else 0
            decoderProblem = decoderError
            netErr = net; connectErr = connect
            errStarted = firstReady && playStartAt > 0L && now - playStartAt >= 10_000L
        } else {
            // una soluzione è appena partita: i blocchi e l'immagine ferma si ricontrollano dopo; gli errori no
            if (kind != "error" && now - fixAt < 4_000) return
            if (decoderError) decoderProblem = true
            if (net) { netErr = true; if (connect) connectErr = true }
        }
        // tornati alla qualità piena e la linea non regge ancora: giù di nuovo (al secondo ritorno fallito si resta giù)
        if (tryingFull && kind == "stall") {
            tryingFull = false
            if (++fullFails >= 2) stayReduced = true
            if (switchLighter(byLine = true)) { lastAction = "versione più leggera"; fixAt = now; return }
        }
        // canale partito già ridotto per la connessione e che si blocca ancora: dritto alla versione ancora più leggera
        if (fresh && kind == "stall" && reduced && reducedByLine && switchLighter(byLine = true)) { lastAction = "versione più leggera"; fixAt = now; return }
        // 6 dicembre 2026: l'ordine dei passi è in FixLadder (regole pure, provate a tavolino): con un errore di rete o un avvio
        // lento il server di riserva è al primo o al secondo posto, anche in modalità semplice; in diretta, quando il canale è
        // proprio fermo, l'ultimo passo è provare le altre versioni dello stesso canale (VariantPick)
        val ladder = FixLadder.ladder(live, simple, problem, problemErr, longStall, Line.device(), netErr, connectErr, errStarted)
        // stesso problema tornato dopo l'ultima soluzione possibile: si ricomincia (una volta) dal primo passo
        if (fresh && step >= ladder.size) step = 0
        while (step < ladder.size) {
            val a = ladder[step++]
            if (applyFix(a)) { fixAt = mono(); return }
        }
        // blocchi brevi ripetuti: il video va, anche se a scatti: niente stop, alla prossima serie si riparte dal primo passo
        if (problem == "stall" && !longStall) {
            event(problem, lastAction.ifEmpty { "nessuna" }, "non risolto", problemErr)
            problem = ""
            fixAt = 0L
            lastKind = ""
            return
        }
        // prima di VLC il controllo dell'operatore (IspProbe decide da solo se l'errore può essere un blocco; al massimo uno ogni 5 min).
        // VLC sempre come ultimo rimedio, come nella 3.4.59 (6 dicembre 2026, sera: senza, i FHD restavano neri)
        IspProbe.check(curUrl(), problemErr, eventTitle(), eventId(), if (live) "live" else kind)
        if (FixLadder.vlcAllowed(netErr) && fallbackToVlc()) return
        // provato tutto: ci si ferma, con nuovi tentativi automatici ogni 30 s (al massimo 3, GiveUp), poi il messaggio chiaro
        event(problem, lastAction.ifEmpty { "nessuna" }, "non risolto", problemErr)
        problem = ""
        fixAt = 0L
        lastKind = ""
        bufferingSince = 0L
        gaveUp = true
        hideSpin()
        App.main.removeCallbacks(retryR)
        try { p.stop() } catch (_: Exception) {}
        App.main.removeCallbacks(giveUpR)
        if (GiveUp.more(giveUps)) {
            showMsg(if (live) "Il canale non risponde in questo momento.\nRiprovo da solo tra poco, oppure scegli un altro canale." else "Il contenuto non si apre ($err).\nRiprovo da solo tra poco, oppure premi OK.")
            App.main.postDelayed(giveUpR, GiveUp.DELAY_MS)
        } else showMsg(if (live) GiveUp.FINAL_LIVE else GiveUp.FINAL_VOD)
    }

    private fun fallbackToVlc(): Boolean {
        if (Remote.engine(if (live) "live" else kind) != "auto") return false
        val itemKey = if (live) "live:${row?.s("pl").orEmpty()}:$curId" else "$kind:${recent?.optString("pl").orEmpty()}:$vodId"
        // 3.5.2: bloccato solo per poco dopo un ritorno da VLC fallito, non per tutta la sessione (VlcBack)
        // e mai durante i tentativi automatici dopo un ritorno da VLC fallito (niente giro senza fine ExoPlayer → VLC → ExoPlayer)
        if (!VlcBack.allowed(itemKey, mono(), autoRetry = vlcRetry)) return false
        vlcKey = itemKey
        val i = Intent(this, VlcActivity::class.java).putExtra("fromExo", true) // dopo 3 fallimenti VLC torna qui (RESULT_FAILED)
        val fallbackUrl = recent?.optString("pl")?.let { K.pl(it)?.fix(vodUrl) } ?: vodUrl
        if (live) i.putExtra("kind", "live").putExtra("cat", cat).putExtra("rowId", curId)
        else i.putExtra("kind", kind).putExtra("id", vodId).putExtra("title", vodTitle)
            .putExtra("sub", vodSub).putExtra("url", fallbackUrl)
            .putExtra("pos", maxOf(player?.currentPosition ?: 0L, lastGoodPos))
            .putExtra("recent", recent?.toString().orEmpty()).putExtra("queue", rebaseQueue(queue).toString())
        event(problem, "passato a VLC", "risolto", problemErr)
        problem = ""
        sendEvents()
        // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
        vlcHandoff = true
        // 3.6.5 (13 dicembre 2026): prima di aprire VLC il flusso di ExoPlayer si chiude, così verso la linea non ci sono mai due
        // connessioni insieme (linee con 1 sola connessione: la seconda veniva rifiutata). Prima restava aperto fino a onStop
        App.main.removeCallbacks(retryR); App.main.removeCallbacks(slotR)
        stopCushion()
        try { player?.stop() } catch (_: Exception) {}
        @Suppress("DEPRECATION")
        startActivityForResult(i, VLC_REQ)
        return true
    }

    private fun vodPlaylist(url: String, metadata: JSONObject?): Playlist? {
        K.pl(metadata?.optString("pl").orEmpty())?.let { return it }
        return K.playlists().firstOrNull { Portals.playingOrigin(it, url).isNotEmpty() }
    }

    private fun rebaseVodUrl(url: String, metadata: JSONObject?): String =
        vodPlaylist(url, metadata)?.let { p -> Portals.rebase(p, p.fix(url)) } ?: url

    private fun rebaseQueue(source: JSONArray): JSONArray = JSONArray().apply {
        for (i in 0 until source.length()) {
            val entry = source.optJSONObject(i)
            if (entry == null) put(source.opt(i))
            else {
                val url = entry.optString("url")
                val rebased = rebaseVodUrl(url, entry.optJSONObject("recent"))
                put(if (rebased == url) entry else JSONObject(entry.toString()).put("url", rebased))
            }
        }
    }

    private fun applyFix(a: String): Boolean = when (a) {
        "other" -> switchOther()
        "vlc" -> fallbackToVlc() // 3.5.4: immagine ferma/nera/a scatti → VLC subito dopo la ricarica (FixLadder)
        // stesso indirizzo: il flusso di prima si chiude subito (il fornitore la libera), poi si riapre dopo 2 - 3 - 4 s
        "same" -> {
            sameTries++
            lastAction = "riaperto lo stesso canale"
            try { player?.stop() } catch (_: Exception) {}
            showSpin()
            App.main.removeCallbacks(retryR)
            App.main.postDelayed(retryR, 1_000L + 1_000L * sameTries.coerceAtMost(3))
            true
        }
        "reload" -> {
            lastAction = "ricaricato"
            // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
            App.main.removeCallbacks(retryR)
            App.main.postDelayed(retryR, 1_200)
            true
        }
        // decodifica software solo per immagine ferma o errori del decoder, mai per problemi di rete
        // sulle chiavette da 1 GB la CPU non decodifica in software oltre la SD: l'immagine resterebbe quasi ferma con l'audio
        "soft" -> if (soft || Remote.player("o.hw", "auto") == "on" || (problem == "error" && !decoderProblem) ||
            (Line.device() == "D" && (player?.videoFormat?.height ?: 0).let { it == 0 || it > 576 })) false else {
            lastAction = "decodifica software"
            // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
            setSoft(true, if (live) null else player?.currentPosition, restart = true)
            true
        }
        // 3.5.2: nella scala (problem non vuoto), avvio lento con l'altro formato già chiesto in questa apertura: niente ritorno
        // al formato di partenza dopo 2 s (ping-pong), si passa al server (StartGuard.altInLadder). La richiesta di StartGuard
        // stesso (problem vuoto) passa sempre
        "alt" -> if (!live || urls.size < 2 || (problem.isNotEmpty() && !StartGuard.altInLadder(problemErr, startAltDone))) false else {
            // il formato in uso non è andato: per questo canale non ci si torna per 10 minuti (niente ping-pong TS ↔ HLS, FmtPref).
            // 3.5.2: non per un canale solo lento a partire (StartGuard.altMarksTried)
            val now = mono()
            val key = fmtKey()
            if (StartGuard.altMarksTried(problem, problemErr)) FmtPref.tried(key, urlIdx, now)
            val nx = FmtPref.nextAlt(key, urlIdx, now, urls.size)
            if (nx == null) false else {
                lastAction = "formato alternativo"
                // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
                urlIdx = nx
                startAltDone = true
                startUrl()
                true
            }
        }
        "server" -> {
            val r = if (live) row else null
            val p = if (live) r?.let { K.pl(it.s("pl")) } else vodPlaylist(vodUrl, recent)
            val net = Net.type()
            // Wi-Fi debole: ferma il cambio server per i problemi di banda e (3.5.2, come nella 3.4.59) per un canale che non parte;
            // non per un errore di rete pura
            if (p == null || (live && r == null) || !FixLadder.serverAllowed(p.mode, Portals.cands(p).size, decoderProblem, net, Net.rssi(), netErr)) false
            else {
                val playingUrl = if (live) urls.getOrNull(urlIdx).orEmpty() else vodUrl
                val oldOrigin = Portals.playingOrigin(p, playingUrl)
                val mark = FixLadder.serverMarksBad(problemErr)
                val switched = if (oldOrigin.isNotEmpty()) Portals.next(p, oldOrigin, mark) else null
                if (switched == null) false
                else {
                    if (live) {
                        // 3.5.2: per un avvio lento la scelta non si salva (Portals.next): si spostano solo gli indirizzi di QUESTO canale
                        urls = if (mark) Play.liveUrls(r!!) else urls.map { Portals.rebaseUrl(it, switched.first, switched.second) }
                        urlIdx = urlIdx.coerceIn(0, (urls.size - 1).coerceAtLeast(0))
                    } else {
                        vodUrl = switched.second + vodUrl.substring(switched.first.length)
                    }
                    if (live) { chanOrigin = switched.second; chanOriginId = curId }
                    lastSrv = switched.first
                    lastAction = "server di riserva"
                    // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
                    startUrl(if (live) null else player?.currentPosition)
                    true
                }
            }
        }
        "lighter" -> if (switchLighter(byLine = problem == "stall")) { lastAction = "versione più leggera"; true } else capHls(byLine = problem == "stall")
        // cuscinetto un gradino più largo per il resto del canale (+2 s per gradino, fino a +6 s)
        "cushion" -> if (cushionExtra >= 3) false else { cushionExtra++; lastAction = "cuscinetto più largo"; true }
        else -> false
    }

    /** HLS a più qualità senza versioni sorelle: tetto ABR al 70 % del bitrate in uso (sotto il tetto l'ABR resta attivo) */
    private fun capHls(byLine: Boolean): Boolean {
        if (Remote.player("o.adaptQ", "true") == "false") return false
        if (byLine && Remote.player("p.quality", "auto") == "max") return false // «Massima»: la linea non abbassa la qualità
        val p = player ?: return false
        if (fmt != "hls") return false
        val br = p.videoFormat?.bitrate ?: return false
        if (br <= 0) return false
        // serve almeno una variante più leggera
        val lower = p.currentTracks.groups.any { g -> g.type == C.TRACK_TYPE_VIDEO && (0 until g.length).any { g.getTrackFormat(it).bitrate in 1 until br } }
        if (!lower) return false
        hlsCap = (br * 0.7).toInt()
        lastAction = "qualità più bassa"
        // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
        seeking = true
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setMaxVideoBitrate(hlsCap).build()
        return true
    }

    /** decodifica software accesa/spenta: il lettore va ricreato (audio e sottotitoli scelti restano). [restart] = riparte subito lo stesso contenuto */
    private fun setSoft(on: Boolean, pos: Long?, restart: Boolean = false) {
        if (soft == on) return
        soft = on
        if (player == null) return
        val keep = try { player?.trackSelectionParameters } catch (_: Exception) { null }
        releasePlayer()
        newPlayer()
        if (keep != null) try { player?.trackSelectionParameters = keep } catch (_: Exception) {}
        if (restart) startUrl(pos)
    }

    /** riaccende la traccia audio tolta per un decoder mancante (valeva per il contenuto di prima) */
    private fun audioOn() {
        if (!audioOff) return
        audioOff = false
        val p = player ?: return
        try { p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false).build() } catch (_: Exception) {}
    }

    /** toglie il tetto ABR messo a mano sul canale di prima */
    private fun uncapHls() {
        if (hlsCap <= 0) return
        hlsCap = 0
        val p = player ?: return
        try { p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setMaxVideoBitrate(Players.maxQualityBitrate(Remote.player("p.quality", "auto"), playerNet)).build() } catch (_: Exception) {}
    }

    /** gli eventi in coda partono subito (chiusura del lettore, passaggio a VLC); di norma li manda il battito (Pulse) */
    private fun sendEvents() {
        if (Telemetry.pending() == 0) return
        net { Telemetry.flush() }
    }

    /** indirizzo in corso (diretta: formato in uso; film: il file) */
    private fun curUrl(): String = if (live) urls.getOrNull(urlIdx).orEmpty() else vodUrl
    private fun eventTitle(): String = if (live) (baseRow ?: row)?.s("name") ?: "" else vodTitle
    private fun eventId(): String = if (live) (baseRow ?: row)?.s("k") ?: "" else vodId
    /** chiave del canale per il formato (FmtPref): playlist + canale, uguale per tutte le versioni. Con «Formato TV in diretta»
     *  su HLS gli indirizzi sono al contrario (0 = m3u8): chiave a parte, così i ricordi di «Automatico» non si mescolano */
    private fun fmtKey(): String = (row?.s("pl") ?: "") + "|" + stallKey() + (if (Remote.liveFmt() == "hls") "|hls" else "")
    /** voci del pannello «o.startAlt» / «o.startNa» (secondi; 0 = mai). 3.5.2: assenti = mai e 10, mai sotto i 10 s (come la 3.4.59) */
    private fun startAltSec(): Int = StartGuard.altSec(Remote.rc().optInt("o.startAlt", StartGuard.ALT_DEF)).let { if (it > 0 && Players.mtMode()) StartGuard.mtNa(it) else it }
    // 3.5.3: con la scorta «Come MirkoTeam» il canale parte dopo ~8 s di video: l'«avvio lento» non deve scattare mentre la
    // scorta si riempie (altrimenti cambierebbe formato o server a un canale che sta per partire)
    private fun startNaSec(): Int = StartGuard.naSec(Remote.rc().optInt("o.startNa", StartGuard.NA_DEF)).let { if (it > 0 && Players.mtMode()) StartGuard.mtNa(it) else it }

    /**
     * Canale che non parte (StartGuard, portato dal Player il 6 dicembre 2026): finché non c'è né «pronto» né un'immagine,
     * 3.5.2: niente prima di 10 s (come la 3.4.59); a 10 s è «avvio lento» e parte la scala dei rimedi (prima l'altro formato,
     * poi il server di riserva). I secondi si contano da ogni apertura (startUrl): ogni passo della scala ha i suoi 10 s. Mai per
     * le radio (arrivano a «pronto» senza immagine). Se il flusso era stato portato in https, prima di tutto si torna all'http.
     */
    private fun checkStartGuard() {
        val p = player ?: return
        if (!live || blocked || kicked || gaveUp || cushioning || chanStartAt == 0L || firstReady || chanShown || guardNaDone) return
        // 3.6.5, modalità pulita: il canale aveva già mostrato il video e si sta riaprendo lo stesso indirizzo: non è un «canale
        // che non parte» (niente altro formato né server), la rotellina la conta plainStuck
        if (plainLive()) return
        val st = p.playbackState
        if (st == Player.STATE_IDLE || st == Player.STATE_ENDED) return
        val now = mono()
        val canAlt = problem.isEmpty() && urls.size > 1 && FmtPref.nextAlt(fmtKey(), urlIdx, now, urls.size) != null
        val what = StartGuard.decide(now - chanStartAt, firstReady, chanShown, startAltSec(), startNaSec(), startAltDone, canAlt)
        if (what.isEmpty()) return
        // 3.5.2: il flusso andava al gemello https e non parte: subito l'http del pannello (Http.tryClear, come su onPlayerError),
        // con i suoi 10 s, prima di cambiare formato o server. Una volta sola: durante la prova Http.httpsUsed è falso
        val cur = curUrl()
        if (Http.httpsUsed(cur)) {
            Http.tryClear(cur)
            event("stall", "https del server non va: provo l'http del pannello", "applicato", "avvio oltre ${(now - chanStartAt) / 1000} s")
            startUrl()
            return
        }
        when (what) {
            "alt" -> {
                // 3.5.2: il conteggio riparte con il formato nuovo (startUrl), che ha anche lui i suoi secondi prima del server
                startAltDone = true
                if (applyFix("alt")) event("stall", "formato alternativo", "applicato", "avvio oltre ${startAltSec()} s")
            }
            "na" -> {
                guardNaDone = true
                bufferingSince = 0L
                stallsHour.add(now); lastStallAt = now
                if (problem == "stall" && !longStall) { event(problem, lastAction.ifEmpty { "nessuna" }, "chiuso", problemErr); problem = ""; fixAt = 0L }
                recover("stall", FixLadder.SLOW_START, long = true)
            }
        }
    }

    /** dopo 30 s di visione senza blocchi il formato in uso è «buono» per questo canale (FmtPref): ci riparte per 30 minuti */
    private fun checkFmtGood() {
        val p = player ?: return
        if (!live || fmtSaved || !firstReady || playStartAt == 0L || !p.isPlaying) return
        val now = mono()
        if (now - playStartAt < FmtPref.SETTLE_MS || lastStallAt >= playStartAt) return
        fmtSaved = true
        FmtPref.good(fmtKey(), urlIdx, now)
    }

    /** versione più leggera dello stesso canale (mai una HEVC come ripiego di un canale che non lo è) */
    /**
     * Ultimo passo quando un canale in diretta resta fermo: un'altra versione dello stesso canale non ancora scartata, anche di
     * qualità uguale (copia di riserva) o più alta. Quella che non andava si segna e non si riprova finché non si cambia canale.
     */
    private fun switchOther(): Boolean {
        if (!live) return false
        val r = row ?: return false
        if (baseRow?.l("_id") != curId) return false // nel frattempo il cliente ha cambiato canale
        val cur = r.l("_id")
        badVariants.add(cur)
        val next = VariantPick.other(variants.map { VariantPick.V(it.id, it.q, it.hevc) }, cur, r.l("q").toInt(), r.l("hevc") == 1L, badVariants) ?: return false
        lastAction = "altra versione del canale"
        stayReduced = true // quella di prima è guasta: non ci si torna da soli
        // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
        tune(next, variant = true)
        return true
    }

    private fun lighterThan(r: Db.Row): Db.Variant? {
        val q = r.l("q").toInt()
        val hv = r.l("hevc") == 1L
        return variants.filter { it.q < q && (!it.hevc || hv) && it.id !in badVariants }.maxByOrNull { it.q }
    }

    /**
     * [byLine]: la causa è la connessione (con «Massima» non si scende); [carry]: anche i canali dei 10 minuti successivi
     * partono un gradino sotto (solo dopo blocchi veri, non per la discesa anticipata)
     */
    private fun switchLighter(byLine: Boolean, carry: Boolean = byLine): Boolean {
        if (Remote.player("o.adaptQ", "true") == "false") return false
        if (byLine && Remote.player("p.quality", "auto") == "max") return false
        val r = row ?: return false
        if (baseRow?.l("_id") != curId) return false // nel frattempo il cliente ha cambiato canale
        val v = lighterThan(r) ?: return false
        val now = mono()
        reduced = true
        reducedAt = now
        reducedByLine = byLine
        if (!byLine) stayReduced = true // versione piena guasta o pesante per il decoder: non si riprova
        else if (carry) lighterUntil = now + QualityPolicy.CARRY_MS
        // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
        tune(v.id, variant = true)
        return true
    }

    /** dopo 6 minuti senza blocchi si riprova la qualità piena (prova di 5 minuti); se torna a bloccarsi si scende di nuovo */
    private fun checkReduced() {
        val now = mono()
        if (tryingFull && now - tryFullAt > 5 * 60_000L) tryingFull = false
        if (plain && live) return // 3.6.5, modalità pulita: nessun cambio di versione da soli a metà visione
        if (Remote.player("o.adaptQ", "true") == "false" || !live || !reduced || stayReduced || blocked || tryingFull || problem.isNotEmpty()) return
        if (now - reducedAt < 6 * 60_000L || now - lastStallAt < 6 * 60_000L) return
        val b = baseRow ?: return
        if (b.l("_id") != curId) return
        // si torna alla versione piena per questo dispositivo (mai il 4K su una chiavetta o uno schermo che non lo mostrano)
        val target = if (fullId > 0) fullId else b.l("_id")
        if (row?.l("_id") == target) { reduced = false; return }
        tryingFull = true
        tryFullAt = now
        reduced = false
        // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
        tune(target, variant = true)
    }

    private fun notice(t: String, ms: Long = 3_500) {
        notice.text = t
        notice.visibility = View.VISIBLE
        App.main.removeCallbacks(noticeR)
        App.main.postDelayed(noticeR, ms)
    }

    /* ---------------- risoluzione e FPS (permesso «resInd» e voce «qbox» del pannello) ---------------- */
    /** solo i canali in diretta; permesso spento dal pannello (chiave assente = consentito) o voce «qbox» "off" = mai (vedi [QBox]) */
    private fun resOn(): Boolean = live && QBox.shown(Panel.state?.perm("resInd") != false, Remote.qbox)

    /** es. «FHD · 1080p · 50 fps» (con la voce «qbox» "noq" «1080p · 50 fps»); gli fps si omettono finché non si conoscono (né dal formato né dalla misura) */
    private fun resText(): String {
        val h = resH
        if (h <= 0) return ""
        val fps = fpsShown()
        return QBox.text(QBox.tag(h), h, if (fps > 0) "$fps" else "", Remote.qbox)
    }

    /** fps da mostrare: quelli del formato video, altrimenti quelli misurati dal decoder (0 = non ancora noti) */
    private fun fpsShown(): Int {
        val f = player?.videoFormat?.frameRate ?: 0f
        val v = if (f > 0f) f.toDouble() else fpsMeas
        return if (v > 0.0) fpsStd(v) else 0
    }

    /** al valore standard più vicino (24, 25, 30, 48, 50, 60, 100, 120) se dista meno di 1,5, altrimenti all'intero */
    private fun fpsStd(v: Double): Int {
        val best = FPS_STD.minByOrNull { Math.abs(it - v) } ?: return Math.round(v).toInt()
        return if (Math.abs(best - v) < 1.5) best else Math.round(v).toInt()
    }

    /**
     * Fps misurati dal decoder per i flussi il cui formato non li dice (canali TS): fotogrammi mostrati / tempo, circa ogni
     * secondo (dal giro del lettore); fuori da 5..130 si scartano, poi media smorzata (0,6 la vecchia + 0,4 la nuova).
     */
    private fun measureFps() {
        val p = player
        if (p == null || !resOn() || (p.videoFormat?.frameRate ?: 0f) > 0f) { fpsN = -1; return }
        val c = p.videoDecoderCounters
        // in pausa, in caricamento o senza decoder video la lettura riparte da capo (la media resta)
        if (c == null || p.playbackState != Player.STATE_READY || !p.isPlaying) { fpsN = -1; return }
        c.ensureUpdated()
        val n = c.renderedOutputBufferCount
        val now = mono()
        if (fpsN in 0..n && now > fpsT) {
            val f = (n - fpsN) * 1000.0 / (now - fpsT)
            if (f in 5.0..130.0) {
                val before = fpsShown()
                fpsMeas = if (fpsMeas > 0.0) fpsMeas * 0.6 + f * 0.4 else f
                // riquadro già a video: «· NN fps» compare (o cambia) appena c'è la misura
                if (fpsShown() != before && res.visibility == View.VISIBLE) resRefresh()
            }
        }
        fpsN = n
        fpsT = now
    }

    /** riquadro visibile da solo per [ms]; dopo resta solo insieme alla barra informazioni */
    private fun resFlash(ms: Long) {
        resUntil = mono() + ms
        App.main.removeCallbacks(resR)
        App.main.postDelayed(resR, ms + 50)
        resRefresh()
    }

    /** visibile dopo il primo fotogramma, a ogni cambio di risoluzione e sempre con la barra informazioni */
    private fun resRefresh() {
        val p = player
        val text = if (resOn() && p != null && p.playbackState != Player.STATE_IDLE && zap.visibility != View.VISIBLE) resText() else ""
        if (text.isEmpty() || (mono() >= resUntil && top.visibility != View.VISIBLE)) { res.visibility = View.GONE; return }
        res.text = text
        resPlace()
        res.visibility = View.VISIBLE
    }

    /** con la barra in alto visibile il riquadro scende sotto orologio e qualità, così non li copre */
    private fun resPlace() {
        if (top.visibility != View.VISIBLE) { res.translationY = 0f; return }
        val clockBottom = findViewById<View>(R.id.clock).bottom
        val m = (res.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin ?: 0
        val y = if (clockBottom > 0) top.top + clockBottom + Ui.dp(this, 8) - m else Ui.dp(this, 50)
        res.translationY = y.coerceAtLeast(0).toFloat()
    }

    /* ---------------- diagnostica in «Online ora» ---------------- */
    /** versione in onda rispetto a quella scelta dal cliente: «full» oppure FHD / HD / SD */
    private fun variantLabel(): String {
        val q = row?.l("q")?.toInt() ?: return "full"
        val q0 = baseRow?.l("q")?.toInt() ?: q
        return if (q < q0) Quality.label(q) else "full"
    }

    private fun stats(): JSONObject? {
        val p = player ?: return null
        val o = JSONObject().put("engine", "exo")
        val f = p.videoFormat
        if (f != null) {
            if (f.width > 0) o.put("res", "${f.width}x${f.height}")
            if (f.frameRate > 0) o.put("fps", f.frameRate.toDouble())
            if (f.bitrate > 0) o.put("bitrate", f.bitrate)
            o.put("codec", codecName(f.sampleMimeType ?: ""))
        }
        if (decoderName.isNotEmpty()) o.put("dec", if (swDecoder()) "sw" else "hw")
        val now = mono()
        stallsHour.removeAll { now - it > 3_600_000L }
        o.put("stallsH", stallsHour.size).put("stalls10", stallsHour.count { now - it < 600_000L }).put("buffers", stallsHour.size).put("dropped", dropped)
        o.put("reduced", if (live) variantLabel().takeIf { it != "full" } ?: "" else "")
        // Kairos Adaptive: banda (Mbps, solo campioni validi), classi, riempimento all'avvio, primo fotogramma, stalli, versione e formato
        if (Line.bw > 0) o.put("bw", Math.round(Line.bw / 100_000.0) / 10.0)
        o.put("line", Line.line()).put("dev", Line.device()).put("cls", Line.name(playerCls))
        if (fill >= 0) o.put("fill", Math.round(fill * 100) / 100.0)
        if (ttff >= 0) o.put("ttff", ttff)
        o.put("stallMs", stallMs)
        if (fmt.isNotEmpty()) o.put("fmt", fmt)
        if (live) o.put("var", variantLabel())
        if (waitMs >= 0) o.put("wait", waitMs) // attesa prima dell'avvio (VPN, limite visioni), prima invisibile al pannello
        return o
    }

    private fun codecName(mime: String): String = when (mime) {
        "video/avc" -> "H.264"
        "video/hevc" -> "HEVC"
        "video/mpeg2" -> "MPEG-2"
        "video/x-vnd.on2.vp9" -> "VP9"
        "video/av01" -> "AV1"
        else -> mime.substringAfter('/').take(16)
    }

    private fun event(problem: String, action: String, outcome: String, err: String) {
        val title = eventTitle()
        val o = JSONObject().put("t", System.currentTimeMillis()).put("problem", problem).put("action", action).put("outcome", outcome)
            .put("err", err).put("title", title).put("id", eventId()).put("k", if (live) "live" else kind).put("engine", "exo")
            .put("line", Line.line()).put("dev", Line.device()).put("fmt", fmt).put("stallMs", stallMs)
        if (action == "server di riserva" && lastSrv.isNotEmpty()) o.put("srv", lastSrv)
        if (Line.bw > 0) o.put("bw", Math.round(Line.bw / 100_000.0) / 10.0)
        if (live) o.put("var", variantLabel())
        if (waitMs >= 0) o.put("wait", waitMs)
        Telemetry.add(o) // coda unica dell'app, ultimi 60, svuotata a ogni battito del pannello (Pulse) o entro un minuto
        // non è partito per un errore di rete: in silenzio si controlla se è la rete del cliente che non arriva al server (IspProbe)
        if (outcome == "non risolto" && problem != "unreach") IspProbe.check(curUrl(), err, title, eventId(), if (live) "live" else kind)
    }

    /* ---------------- diretta ---------------- */
    private fun loadIds() {
        val pls = K.activeIds()
        val kids = K.kids
        val favs = Store.favs("live")
        val c = cat
        bg {
            val a = Db.liveIds(c, pls, kids, favs, if (c == Db.REC) RecentLive.of(Store.recentLive(), pls) else emptyList())
            ui {
                ids = a
                val i = a.indexOf(curId)
                idx = if (i >= 0) i else 0
            }
        }
    }

    /**
     * [variant]: un'altra versione dello stesso canale (scala dei rimedi, qualità); [retry]: nuovo tentativo automatico dopo
     * «non risponde» (giveUpR). In tutti e due i casi il conteggio dei tentativi non si azzera (GiveUp.resetsCount, 3.5.2).
     */
    private fun tune(id: Long, variant: Boolean = false, retry: Boolean = false) {
        if (id <= 0 || kicked) return
        // cambio canale con l'aggiornamento obbligatorio ormai scaduto: si esce, nel menu c'è il blocco
        if (!variant && Updater.must()) { leave(); return }
        if (!variant) {
            drainSamples.clear()
            drainFrom = 0L
            badVariants.clear()
            closeProblem() // problema del canale di prima: il cliente è passato oltre
            setSoft(false, null)
            audioOn()
            uncapHls()
            dropped = 0
            reconnects = 0
            cushionExtra = 0
            fullFails = 0
            chanOrigin = ""
            chanOriginId = 0L
        }
        // 3.5.2: canale scelto di nuovo dal cliente (anche lo stesso): VLC torna possibile come ripiego (VlcBack, 3 minuti dopo
        // un fallimento). Subito e non nel blocco ui: un ritorno da VLC fallito dopo onStart (onActivityResult) lo rimette a true
        if (GiveUp.resetsCount(variant, retry)) vlcRetry = false
        val my = ++tuneSeq
        if (!variant) curId = id
        if (!variant) clearUpgraded = false
        startCushionArmed = !variant
        simple = Remote.simple()
        // 3.6.5: modalità pulita letta a ogni apertura (il pannello la accende e la spegne senza aggiornare l'app). Qui si legge
        // soltanto: il canale di prima resta a video finché quello nuovo è pronto (archivio, VPN, pannello: fino a qualche
        // secondo), e fino ad allora i suoi conti restano i suoi. Si azzerano più sotto, un attimo prima di startUrl()
        val plainNew = Remote.plain()
        sameTries = 0
        App.main.removeCallbacks(retryR)
        App.main.removeCallbacks(slotR)
        slotTries = 0
        stopCushion()
        msg.visibility = View.GONE
        showSpin()
        val adapt = Remote.player("o.adaptQ", "true") != "false"
        val qSet = Remote.player("p.quality", "auto")
        // 3.6.5, modalità pulita: la linea non abbassa la versione di partenza (poi non si risalirebbe da soli, vedi checkReduced);
        // restano i tetti del dispositivo, dello schermo e di «Qualità video»
        val lighter = QualityPolicy.lineDowngrades(adapt, qSet) && !variant && !plainNew && mono() < lighterUntil
        val liteMax = !variant && App.max
        // tetti della versione di partenza: dispositivo e schermo (4K, versione «a scatti» imparata) e linea (solo prove recenti)
        val dev = Line.device()
        val screen4k = Line.screen4k(this)
        val heavyCap = Line.heavyCap()
        val lineQ = if (plainNew) 4 else QualityPolicy.lineQ(Line.net() == Line.WEAK, Line.bw, Line.bwFresh())
        val keepVariants = variants
        // 3.5.2: versione dello stesso canale dopo il passo «server»: resta sul server scelto, non torna su quello principale lento
        val keepOrigin = if (variant && chanOriginId == curId) chanOrigin else ""
        bg {
            val r0 = Db.one("live", id) ?: run {
                // le liste sono state aggiornate e questo numero non esiste più: si rilegge l'elenco dei canali
                ui { if (my == tuneSeq && !isFinishing) { hideSpin(); showMsg("Canale non più disponibile: elenco aggiornato, scegline un altro."); loadIds() } }
                return@bg
            }
            val vars = if (variant) keepVariants else try { Db.variants(r0) } catch (_: Exception) { emptyList() }
            var r = r0
            var full = r0
            var startReduced = false
            if (!variant) {
                // versione di partenza (QualityPolicy.start): con la linea buona quella scelta (sulle chiavette e sugli schermi
                // non 4K il FHD invece del 4K); più leggera solo con la linea debole adesso o dopo un calo recente
                val ch = QualityPolicy.V(r0.l("_id"), r0.l("q").toInt(), r0.l("hevc") == 1L)
                val st = QualityPolicy.start(ch, vars.map { QualityPolicy.V(it.id, it.q, it.hevc) }, adapt, qSet, liteMax, dev, screen4k, heavyCap, lineQ, lighter)
                if (st.full.id != ch.id) Db.one("live", st.full.id)?.let { full = it }
                r = full
                if (st.byLine) Db.one("live", st.start.id)?.let { r = it; startReduced = true }
            }
            val list = Play.liveUrls(r).let { l -> if (keepOrigin.isEmpty()) l else K.pl(r.s("pl"))?.let { Portals.keepOrigin(it, l, keepOrigin) } ?: l }
            // attesa prima dell'avvio (VPN «sempre attiva», limite di visioni del pannello): misurata e mandata al pannello («wait»)
            val w0 = mono()
            // 3.5.0: VPN «sempre attiva» non su → niente flusso, messaggio e nuovo tentativo tra 5 s (la VPN si riaccende da sola)
            if (!Vpns.awaitForced()) { ui { if (my == tuneSeq && !isFinishing) { hideSpin(); showMsg(VpnGate.BLOCKED_MSG); App.main.removeCallbacks(vpnRetryR); App.main.postDelayed(vpnRetryR, 5_000) } }; return@bg }
            val block = if (variant) null else Panel.stream("live", r0.s("name"))
            val waited = mono() - w0
            ui {
                if (isFinishing || my != tuneSeq || player == null) return@ui
                waitMs = waited
                if (!variant) {
                    baseRow = r0
                    variants = vars
                    fullId = full.l("_id")
                    reduced = startReduced
                    reducedByLine = startReduced
                    reducedAt = if (reduced) mono() else 0L
                    stayReduced = false
                    tryingFull = false
                    stalls.clear()
                    progs = emptyList()
                    // l'avviso si dà una volta sola, non a ogni cambio canale
                    if (startReduced && !reducedNoticed) { reducedNoticed = true } // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
                }
                row = r
                urls = list
                // formato buono di recente per QUESTO canale (ts o m3u8), saltando quelli falliti da poco (FmtPref); di serie il primo (TS)
                // 10 dicembre 2026: con «Formato TV in diretta» su TS o HLS si parte sempre dal formato scelto (il primo)
                urlIdx = if (Remote.liveFmt() != "auto") 0 else FmtPref.startIdx(fmtKey(), mono(), list.size).coerceIn(0, (list.size - 1).coerceAtLeast(0))
                if (!variant) startAltDone = false
                altTried = 0
                forceHls = false
                behindLive = 0
                if (GiveUp.resetsCount(variant, retry)) { giveUps = 0; App.main.removeCallbacks(giveUpR) }
                Store.setLastLive(curId, r0.s("k"))
                showLiveInfo(baseRow ?: r)
                blocked = block != null
                if (block != null) { player?.stop(); hideSpin(); showMsg(block); return@ui }
                if (list.isEmpty()) { hideSpin(); showMsg("Indirizzo del canale non valido."); return@ui }
                // classe effettiva ricalcolata a ogni avvio di canale: se è cambiata il lettore si ricrea. Mai in un cambio di
                // versione dello stesso canale (qualità ridotta o di nuovo piena): rifare il decoder sulla stessa superficie
                // lasciava l'immagine ferma sulle chiavette; la classe nuova vale dal canale successivo
                if (!variant) ensureClass()
                // 3.6.5, modalità pulita: i conti si azzerano QUI, quando il flusso cambia davvero, non all'inizio di tune(): nel
                // frattempo il canale di prima era ancora a video e poteva rimetterli (un «pronto» dava per partito il canale nuovo,
                // una rotellina già contata faceva scattare subito i rimedi di sempre). Ogni canale, e ogni versione, riparte da
                // «non ha ancora mostrato il video»: fino alla prima immagine vale tutto come sempre. Via anche le riaperture
                // messe in coda dal canale di prima in quei secondi: farebbero ripartire quello nuovo a metà avvio
                plain = plainNew
                plainStarted = false
                plainYield = false
                plainSameAt = 0L
                plainWaitSec = 0
                plainBuf = -1L
                plainRounds = 0
                plainGoodSec = 0
                if (!variant) { plainFreezes.clear(); plainDead = 0; plainNoteAt.clear() }
                App.main.removeCallbacks(retryR)
                App.main.removeCallbacks(slotR)
                // cambio di versione: resta l'ultima immagine finché arriva la nuova (niente schermo nero); fra i canali no
                pv.setKeepContentOnPlayerReset(variant)
                startUrl()
                if (!variant) {
                    Pulse.watch(Pulse.Watch("live", "", r0.s("name"), r0.s("k"), "", r0.s("pl")))
                    loadEpg(r0, my)
                }
            }
        }
    }

    private fun startUrl(pos: Long? = null) {
        val p = player ?: return
        if (blocked || kicked) return
        val u = if (live) urls.getOrNull(urlIdx) else vodUrl
        if (u.isNullOrEmpty()) return
        stopCushion()
        fmt = if (Players.isHls(u, forceHls)) "hls" else if (live) "ts" else "vod"
        bwMs = 0L; bwBytes = 0L
        startAt = mono(); playStartAt = 0L; ttff = -1L; fill = -1.0; fillT0 = 0L
        stuckSec = 0; playSec = 0
        bufferingSince = startAt // il tempo di avvio si conta da qui (il lettore può restare in caricamento)
        firstReady = false
        gaveUp = false
        // StartGuard: ogni apertura ha i suoi 10 s (3.5.2), anche l'altro formato chiesto da StartGuard stesso
        chanStartAt = startAt
        chanShown = false
        guardNaDone = false
        fmtSaved = false
        // flusso nuovo: la risoluzione si rilegge dal primo formato video, gli fps si misurano da capo
        resH = 0
        resUntil = 0L
        fpsMeas = 0.0
        fpsN = -1
        resRefresh()
        // film: si riparte dal punto in cui si era (un errore di rete non fa ricominciare da capo)
        if (live) p.setMediaItem(Players.item(u, forceHls))
        else p.setMediaItem(Players.item(u, forceHls), maxOf(pos ?: (if (p.currentPosition > 0) p.currentPosition else lastGoodPos), 0L))
        p.prepare()
        p.playWhenReady = true
    }

    private fun showLiveInfo(r: Db.Row) {
        val num = r.l("num")
        nameV.text = (if (num > 0) "$num · " else "") + r.s("name")
        subV.text = ""
        info.text = ""
        Ui.img(logo, r.s("logo"), Ui.dp(this, 38), Ui.dp(this, 38))
        showTopOnly()
    }

    private fun loadEpg(r: Db.Row, my: Int) {
        val p = K.pl(r.s("pl"))
        val sid = r.s("sid")
        if ((p?.xt == null || sid.isEmpty()) && Store.epgBuiltAt <= 0L) return
        net {
            val list = Epg.get(p, sid, 3, r.s("epg"), r.s("name"))
            ui {
                if (r.l("_id") != curId) return@ui // stesso canale anche se è cambiata la versione
                progs = list
                val now = list.firstOrNull()
                subV.text = now?.title ?: ""
                info.text = list.getOrNull(1)?.let { "Dopo · " + Ui.hm(it.start) + "  " + it.title } ?: ""
                updateTime()
                if (now != null) Pulse.watch(Pulse.Watch("live", now.title, r.s("name"), r.s("k"), "", r.s("pl")))
            }
        }
    }

    private fun zapBy(d: Int) {
        if (ids.isEmpty()) return
        idx = (idx + d).mod(ids.size)
        val id = ids[idx]
        bg {
            val r = Db.one("live", id) ?: return@bg
            ui { if (!isFinishing) { val num = r.l("num"); nameV.text = (if (num > 0) "$num · " else "") + r.s("name"); subV.text = ""; Ui.img(logo, r.s("logo"), Ui.dp(this, 38), Ui.dp(this, 38)); showTopOnly() } }
        }
        App.main.removeCallbacks(tuneR)
        App.main.postDelayed(tuneR, 350)
    }

    private fun digit(d: Int) {
        if (zapBuf.length >= 5) zapBuf = ""
        zapBuf += d.toString()
        zap.text = zapBuf
        zap.visibility = View.VISIBLE
        resRefresh() // il numero digitato sta nello stesso angolo: il riquadro si toglie finché c'è
        App.main.removeCallbacks(zapR)
        App.main.postDelayed(zapR, 1500)
    }

    private fun commitZap() {
        val n = zapBuf.toLongOrNull()
        zapBuf = ""
        zap.visibility = View.GONE
        resRefresh()
        if (n == null) return
        val pls = K.activeIds()
        val kids = K.kids
        bg {
            val ph = pls.joinToString(",") { "?" }
            val args = ArrayList(pls)
            args.add(n.toString())
            val id = try {
                Db.r.rawQuery("SELECT _id FROM live WHERE pl IN ($ph)" + (if (kids) " AND adult = 0" else "") + " AND num = ? ORDER BY _id LIMIT 1", args.toTypedArray()).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
            } catch (_: Exception) { 0L }
            ui {
                if (id <= 0) { Ui.toast("Canale $n non trovato"); return@ui }
                val i = ids.indexOf(id)
                if (i >= 0) idx = i
                tune(id)
            }
        }
    }

    /* ---------------- film ed episodi ---------------- */
    private fun startVod() {
        if (kicked) return
        // anche l'episodio successivo che parte da solo: con l'aggiornamento obbligatorio scaduto si torna al menu
        if (Updater.must()) { finish(); return }
        nameV.text = vodTitle
        subV.text = vodSub
        val st = kind
        val title = vodTitle
        showSpin()
        bg {
            val w0 = mono()
            if (!Vpns.awaitForced()) { ui { if (!isFinishing) { hideSpin(); showMsg(VpnGate.BLOCKED_MSG); App.main.removeCallbacks(vpnRetryR); App.main.postDelayed(vpnRetryR, 5_000) } }; return@bg }
            val block = Panel.stream(st, title)
            val waited = mono() - w0
            ui {
                if (player == null || isFinishing) return@ui
                waitMs = waited
                blocked = block != null
                if (block != null) { hideSpin(); showMsg(block); return@ui }
                if (vodUrl.isEmpty()) { hideSpin(); showMsg("Indirizzo non valido."); return@ui }
                audioOn()
                reconnects = 0
                cushionExtra = 0
                forceHls = false
                lastGoodPos = startPos.coerceAtLeast(0)
                stalls.clear()
                ensureClass()
                startUrl(startPos.coerceAtLeast(0))
                Pulse.watch(Pulse.Watch(st, title, "", vodId, "", recent?.optString("pl") ?: ""))
                showOverlay()
            }
        }
    }

    private fun savePos(force: Boolean) {
        val p = player ?: return
        val t = System.currentTimeMillis()
        if (!force && t - lastSave < 10_000) return
        lastSave = t
        val dur = p.duration
        val pos = p.currentPosition
        if (dur <= 0 || dur == C.TIME_UNSET || vodId.isEmpty()) return
        // visto fino alla fine (92%, o a meno di 90 secondi dai titoli di coda): «già visto», niente barra a metà
        if (pos > dur * 92 / 100 || (pos > dur / 2 && dur - pos < 90_000)) {
            Store.setPosition(vodId, 0)
            Store.setWatched(vodId, true)
            finishedRecent()
            return
        }
        if (pos < 15_000) return
        Store.setPosition(vodId, pos, dur)
        recent?.let { Store.saveRecent(JSONObject(it.toString()).put("pos", pos).put("dur", dur)) }
    }

    /**
     * Film o episodio finito (o ai titoli di coda): il film esce da «Continua a guardare»,
     * la serie invece resta con l'episodio successivo, pronto da far partire.
     */
    private fun finishedRecent() {
        val next = queue.optJSONObject(0)?.optJSONObject("recent")
        if (kind == "series" && next != null) Store.saveRecent(JSONObject(next.toString()).put("pos", 0L).put("dur", 0L))
        else Store.removeRecent(vodId)
    }

    private fun onEnded() {
        closeProblem()
        dropped = 0
        Store.setPosition(vodId, 0)
        Store.setWatched(vodId, true)
        finishedRecent()
        if (queue.length() == 0) { finish(); return }
        val n = queue.optJSONObject(0) ?: run { finish(); return }
        val rest = JSONArray()
        for (i in 1 until queue.length()) rest.put(queue.opt(i))
        queue = rest
        vodId = n.optString("id")
        vodTitle = n.optString("title")
        vodSub = n.optString("sub")
        recent = n.optJSONObject("recent")
        vodUrl = rebaseVodUrl(n.optString("url"), recent)
        startPos = Store.position(vodId)
        setSoft(false, null)
        startVod()
    }

    private fun seekBy(ms: Long) {
        val p = player ?: return
        val d = p.duration
        var t = p.currentPosition + ms
        if (d > 0 && d != C.TIME_UNSET) t = t.coerceAtMost(d - 1000)
        drainSamples.clear()
        seeking = true // il caricamento dopo uno spostamento non è un blocco della linea
        p.seekTo(t.coerceAtLeast(0))
        updateTime()
    }

    private fun togglePlay() {
        val p = player ?: return
        if (cushioning) { stopCushion(); return } // il cliente vuole ripartire subito
        if (!p.isPlaying && p.playbackState == Player.STATE_IDLE) { retryByHand(); return }
        p.playWhenReady = !p.playWhenReady
    }

    /** il cliente preme OK dopo «non risponde»: si riprova subito, con il conteggio dei tentativi da capo (anche VLC di nuovo) */
    private fun retryByHand() {
        msg.visibility = View.GONE
        App.main.removeCallbacks(giveUpR)
        giveUps = 0
        vlcRetry = false
        step = 0; lastKind = ""
        showSpin()
        if (live && urls.isEmpty()) tune(curId) else if (!live && vodUrl.isEmpty()) startVod() else startUrl()
    }

    /* ---------------- comandi a schermo ---------------- */
    private fun updateTime() {
        if (bottom.visibility != View.VISIBLE) return
        if (live) {
            val now = progs.firstOrNull { it.end > System.currentTimeMillis() }
            if (now != null) {
                tStart.text = Ui.hm(now.start)
                tEnd.text = Ui.hm(now.end)
                time.progress = now.progress() * 10
            } else { tStart.text = ""; tEnd.text = ""; time.progress = 0 }
            return
        }
        val p = player ?: return
        val d = p.duration
        val pos = p.currentPosition
        if (d > 0 && d != C.TIME_UNSET) {
            tStart.text = Ui.clock(pos)
            tEnd.text = "-" + Ui.clock(d - pos)
            time.progress = (pos * 1000 / d).toInt()
            info.text = vodSub.ifEmpty { "Durata " + Ui.minutes(d) }
        }
    }

    private fun showTopOnly() {
        if (bottom.visibility == View.VISIBLE) { bump(); return }
        (top as android.view.ViewGroup).descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
        top.visibility = View.VISIBLE
        resRefresh() // con la barra informazioni si vede sempre anche risoluzione e FPS
        App.main.removeCallbacks(hideR)
        App.main.postDelayed(hideR, 3500)
    }

    private fun showOverlay() {
        (top as android.view.ViewGroup).descendantFocusability = android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS
        top.visibility = View.VISIBLE
        val wasHidden = bottom.visibility != View.VISIBLE
        bottom.visibility = View.VISIBLE
        resRefresh()
        updateTime()
        if (wasHidden) playPause.requestFocus()
        bump()
    }

    private fun bump() {
        App.main.removeCallbacks(hideR)
        App.main.postDelayed(hideR, if (live) 5000 else 4000)
    }

    private fun hideOverlay() {
        App.main.removeCallbacks(hideR)
        top.visibility = View.GONE
        bottom.visibility = View.GONE
        resRefresh()
    }

    private fun showMsg(t: String) {
        msg.text = t
        msg.visibility = View.VISIBLE
    }

    /**
     * VPN «sempre attiva» rigida (VpnGate) caduta DURANTE la visione: il flusso non deve continuare fuori dal tunnel (fail-closed, 3.5.0).
     * Si ferma il lettore, compare la stessa frase di tune()/startVod() e si riprova tra 5 s (vpnRetryR → tune/startVod → Vpns.awaitForced).
     * Con la VPN su, o senza «force» rigida, non fa niente.
     */
    private fun checkVpn() {
        if (KxVpn.state == "on" || !Vpns.strict() || kicked) return
        val p = player ?: return
        if (p.playbackState == Player.STATE_IDLE) return // già fermo (anche da un giro precedente): si aspetta vpnRetryR
        // film: vpnRetryR riparte da startVod(), che legge startPos: va aggiornato al punto in cui si era (come fa onStop),
        // altrimenti dopo la VPN caduta il film ricomincerebbe dal punto di partenza della visione
        if (!live) maxOf(p.currentPosition, lastGoodPos).takeIf { it > 0 }?.let { startPos = it }
        try { p.stop() } catch (_: Exception) {}
        hideSpin()
        showMsg(VpnGate.BLOCKED_MSG)
        App.main.removeCallbacks(vpnRetryR); App.main.postDelayed(vpnRetryR, 5_000)
    }

    private fun tracks(type: Int) {
        val p = player ?: return
        val names = ArrayList<String>()
        val picks = ArrayList<Pair<androidx.media3.common.TrackGroup, Int>?>()
        var checked = -1
        if (type == C.TRACK_TYPE_TEXT) {
            names.add("Nessuno")
            picks.add(null)
            if (p.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)) checked = 0
        }
        for (g in p.currentTracks.groups) {
            if (g.type != type) continue
            for (i in 0 until g.length) {
                if (!g.isTrackSupported(i)) continue
                names.add(label(g.getTrackFormat(i), names.size))
                picks.add(g.mediaTrackGroup to i)
                if (g.isTrackSelected(i)) checked = names.size - 1
            }
        }
        if (type == C.TRACK_TYPE_TEXT && checked < 0) checked = 0
        if (names.isEmpty() || (type == C.TRACK_TYPE_TEXT && names.size == 1)) { Ui.toast(if (type == C.TRACK_TYPE_TEXT) "Nessun sottotitolo disponibile" else "Nessuna traccia audio alternativa"); return }
        App.main.removeCallbacks(hideR)
        Ui.choose(this, if (type == C.TRACK_TYPE_AUDIO) "Audio" else "Sottotitoli", names.toTypedArray(), checked) { i ->
            val pick = picks[i]
            val b = p.trackSelectionParameters.buildUpon()
            if (pick == null) b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            else { b.setTrackTypeDisabled(type, false); b.setOverrideForType(TrackSelectionOverride(pick.first, pick.second)) }
            seeking = true // il caricamento dopo un cambio traccia non è un blocco della linea
            p.trackSelectionParameters = b.build()
            bump()
        }
    }

    private fun label(f: Format, n: Int): String {
        val lang = f.language?.let { l -> try { Locale(l).getDisplayLanguage(Locale.ITALY).replaceFirstChar { it.titlecase(Locale.ITALY) } } catch (_: Exception) { l } }
        val base = f.label ?: lang ?: "Traccia $n"
        val ch = if (f.channelCount >= 6) " · 5.1" else if (f.channelCount == 2) " · stereo" else ""
        return base + ch
    }

    /* ---------------- telecomando ---------------- */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        Img.key(this, event) // zapping col tasto tenuto premuto: i loghi aspettano il rilascio
        val shown = bottom.visibility == View.VISIBLE
        if (event.action == KeyEvent.ACTION_DOWN && shown) bump()
        // comandi nascosti: frecce e OK li gestisce il lettore, mai un pulsante rimasto selezionato
        if (!shown && isNavKey(event.keyCode)) {
            if (event.action == KeyEvent.ACTION_DOWN) onKeyDown(event.keyCode, event)
            return true
        }
        // film: con il cursore su Play/Pausa ◀ ▶ spostano di 10 secondi
        if (shown && !live && currentFocus === playPause && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> { seekBy(-10_000); return true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { seekBy(10_000); return true }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isNavKey(k: Int) = k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN || k == KeyEvent.KEYCODE_DPAD_LEFT ||
        k == KeyEvent.KEYCODE_DPAD_RIGHT || k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val shown = bottom.visibility == View.VISIBLE
        when (keyCode) {
            KeyEvent.KEYCODE_CHANNEL_UP -> { if (live) { zapBy(1); return true } }
            KeyEvent.KEYCODE_CHANNEL_DOWN -> { if (live) { zapBy(-1); return true } }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> { togglePlay(); showOverlay(); return true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (!live) { seekBy(30_000); showOverlay(); return true } }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { if (!live) { seekBy(-30_000); showOverlay(); return true } }
            KeyEvent.KEYCODE_MENU -> { showOverlay(); return true }
        }
        if (live && keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) { digit(keyCode - KeyEvent.KEYCODE_0); return true }
        if (shown) return super.onKeyDown(keyCode, event) // i tasti muovono il cursore tra i comandi
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> { if (live) zapBy(1) else showOverlay(); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { if (live) zapBy(-1) else showOverlay(); return true }
            KeyEvent.KEYCODE_DPAD_LEFT -> { if (live) showOverlay() else { seekBy(-10_000); showOverlay() }; return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { if (live) showOverlay() else { seekBy(10_000); showOverlay() }; return true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                // 3.5.2: in diretta OK riprova se c'è il messaggio «non risponde» (GiveUp.FINAL_LIVE dice «premi OK per riprovare»)
                if (live && gaveUp && !blocked && player != null && msg.visibility == View.VISIBLE) { retryByHand(); return true }
                if (!live) togglePlay()
                showOverlay()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            zap.visibility == View.VISIBLE -> { App.main.removeCallbacks(zapR); zapBuf = ""; zap.visibility = View.GONE; resRefresh() }
            bottom.visibility == View.VISIBLE -> hideOverlay()
            else -> leave()
        }
    }

    /** si torna alla lista canali posizionati sul canale guardato */
    private fun leave() {
        if (live) setResult(RESULT_OK, Intent().putExtra("ch", curId).putExtra("chK", baseRow?.s("k") ?: ""))
        finish()
    }

    // tocco sullo schermo (telefoni): mostra/nasconde i comandi
    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_UP) {
            if (bottom.visibility == View.VISIBLE) hideOverlay() else showOverlay()
            return true
        }
        return super.onTouchEvent(event)
    }
}

/** codice HTTP del server dietro l'errore del lettore, 0 se non c'è */
internal fun httpCode(e: Throwable?): Int {
    var c = e; var n = 0
    while (c != null && n++ < 8) {
        if (c is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) return c.responseCode
        c = c.cause
    }
    return 0
}

/** risposte del fornitore con la linea ancora occupata dalla connessione di prima (o il server pieno per un attimo) */
internal val SLOT_BUSY = setOf(403, 429, 458, 503, 509)

/** dietro l'errore del lettore c'è un nome di server non risolto (DNS): tipico del blocco dell'operatore sul nome */
internal fun unknownHost(e: Throwable?): Boolean {
    var c = e; var n = 0
    while (c != null && n++ < 8) {
        if (c is java.net.UnknownHostException) return true
        c = c.cause
    }
    return false
}

/** host di un indirizzo http/https, "?" se non si legge */
internal fun hostOf(url: String): String = try { java.net.URI(url.trim()).host ?: "?" } catch (_: Exception) { "?" }

/** codice HTTP del server dietro l'errore del lettore (« · HTTP 404»), vuoto se non c'è: nelle segnalazioni
    si vede subito se è la linea (401/403), il contenuto che non esiste (404) o il server (5xx) */
internal fun httpSuffix(e: Throwable?): String {
    var c = e; var n = 0
    while (c != null && n++ < 8) {
        if (c is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) return " · HTTP ${c.responseCode}"
        c = c.cause
    }
    return ""
}
