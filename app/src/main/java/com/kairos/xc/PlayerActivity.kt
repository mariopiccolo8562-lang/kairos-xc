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
    /*
     * 4.0.2 «TS come Wolf» (17 dicembre 2026; il titolare: «prendi il meglio di tutte le app e procedi con la xc per una prova»).
     * L'app Wolf apre i canali TS con un lettore costruito su FFmpeg (ijkplayer): quando il server manda pezzi rovinati FFmpeg li
     * salta e si riaggancia, mentre ExoPlayer li passa al decoder e si vedono strisce, verde e nero (16 dicembre 2026, Italia 1).
     * La XC ha già un lettore con FFmpeg: VLC. Con il lettore della diretta su «Automatico» e il formato che parte dal TS
     * (Automatico o TS), la diretta si apre subito in VLC. Con il formato HLS resta ExoPlayer (che con l'HLS va bene, e dalla 4.0.2
     * lo legge come la MirkoTeam). Non sulle chiavette da 1 GB (Line.device() == "D"): lì il TS resta come ExoPlayer di serie
     * (3.6.2, «MaxPlayer con lo stesso TS sulla chiavetta da 1 GB va alla grande»). Scelto dal pannello «exo» o «vlc»: vale quello.
     * Se VLC non riesce ad aprire il canale, la XC torna da sola al lettore normale (VlcActivity.fail, extra «byTs»).
     */
    fun liveByTs(): Boolean = liveByTsRule(Remote.engine("live"), Remote.liveFmt(), Line.device())
    /** la regola senza Android (PlayTsTest): lettore «auto», formato che parte dal TS, non chiavetta da 1 GB */
    fun liveByTsRule(engine: String, fmt: String, device: String?): Boolean = engine == "auto" && fmt != "hls" && device != "D"
    fun liveVlc(): Boolean = Remote.engine("live") == "vlc" || (liveByTs() && Modo.now() == Modo.OFF) // 4.1.14: «Come MaxPlayer» = ExoPlayer

    /** 4.1.29: com'è adesso ogni voce del pannello che conta per il lettore della diretta ([Intervento]) */
    fun firma(voci: List<Pair<String, String>> = Intervento.VOCI): String = Intervento.firma(voci) { k ->
        when (k) {
            "o.ua" -> Remote.streamUa().hashCode().toString() // solo «è cambiato»: il nome non serve
            "x.mode" -> Modo.now().toString()
            "x.vero" -> Vero.now().toString()
            "x.fermo" -> (Fermo.now() && Modo.now() != Modo.OFF).toString()
            else -> Remote.player(k, "")
        }
    }

    /** 4.1.38: le voci che contano per un film ([kind] = movie) o una serie */
    fun firmaFilm(kind: String): String = Intervento.firma(Intervento.VOCI_FILM) { k ->
        when (k) {
            "eng" -> Remote.engine(kind)
            "o.ua" -> Remote.streamUa().hashCode().toString()
            "x.film" -> Film.now().toString()
            else -> Remote.player(k, "")
        }
    }

    /** 4.1.38 ([FilmFix]): gli indirizzi delle altre copie dello stesso film o episodio. Legge il database e per le serie chiede la scheda al server:
     *  mai sul thread principale. [k] = il titolo nella lista, [sub] = «S1 E3 · …» */
    fun copies(kind: String, k: String, sub: String): List<String> {
        val out = ArrayList<String>()
        try {
            if (kind != "series") { for (r in Db.copies("vod", k)) movieUrl(r)?.let { out.add(it) }; return out }
            val (s, n) = FilmFix.epOf(sub) ?: return out
            for (r in Db.copies("series", k)) {
                val p = K.pl(r.s("pl")) ?: continue
                if (p.isXtream && r.s("sid").isNotEmpty()) {
                    val api = p.api("get_series_info", "&series_id=" + r.s("sid")) ?: continue
                    val j = try { JSONObject(Http.text(api, connectMs = 6_000, readMs = 12_000).text) } catch (_: Exception) { null }
                    FilmFix.episode(j, s, n)?.let { e -> p.episodeUrl(e.first, e.second)?.let { out.add(it) } }
                } else Db.episodes(r.l("_id")).firstOrNull { it.season == s && it.num == n }?.let { out.add(NetPolicy.fix(p.fix(it.url))) }
            }
        } catch (_: Exception) {}
        return out
    }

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

    fun vod(a: Activity, kind: String, id: String, title: String, sub: String, url: String, pos: Long, recent: JSONObject, queue: JSONArray?, area: Boolean = false) {
        val target = if (Remote.engine(kind) == "vlc") VlcActivity::class.java else PlayerActivity::class.java
        val playlist = K.pl(recent.optString("pl"))
        val resolvedUrl = NetPolicy.fix(playlist?.fix(url) ?: url) // 3.5.0: https con «solo https», in «auto» com'è (sceglie il lettore)
        val i = Intent(a, target)
            .putExtra("kind", kind).putExtra("id", id).putExtra("title", title).putExtra("sub", sub)
            .putExtra("url", resolvedUrl).putExtra("pos", pos).putExtra("recent", recent.toString()).putExtra(Area.EXTRA, area)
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
open class PlayerActivity : BaseActivity(), Stoppable {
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
    private lateinit var unav: UnavailView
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
    // 4.1.10: blocchi visti dal cliente nell'ultima ora (dal 4.1.20 li conta [Diario]; dalla 4.1.27 le tre liste sono in [Visti])
    /** 4.1.20: un blocco = il video non va avanti, dall'inizio alla fine, una riga sola al pannello ([Diario]) */
    private val diario = Diario()
    private var diaN = -1
    private var diaPos = -1L
    /** canale nuovo scelto ma non ancora aperto: il lettore sta ancora mostrando quello di prima */
    private var diaWait = false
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
    /** 4.0.7 (StartCap): quando il cliente ha scelto il canale, se da allora si è visto qualcosa, se l'altra versione è già provata */
    private var pickAt = 0L
    private var pickShown = false
    private var pickOther = false
    /** 4.1.0 (FreezeCap): per questo canale scelto l'immagine ferma ha già fatto passare a un'altra versione */
    private var frzOther = false
    private var frzAt = 0L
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
    /** 4.1.38: con [forceHls] il video è partito davvero: l'indirizzo è HLS sul serio e lo resta ([HlsBroken.wrongGuess]) */
    private var forceHlsOk = false
    /** 4.0.4: su questo canale si è già passati al TS per la lista HLS rotta (HlsBroken), una volta sola */
    private var hlsBrokenDone = false
    /** 4.0.4: il prossimo rimando a VLC apre il TS del canale, non l'HLS (HlsBroken) */
    private var vlcTs = false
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
    /* 4.1.25 «Film stabili» (x.film, vedi [Film]). Misura del blocco in film e serie: byte e video arrivati da quando è cominciato
       ([blkBytes0], [blkBuf0], [blkAt0]) e l'ultimo risultato ([blkBw] Mbps ricevuti, [blkQ] secondi di film al secondo, [blkMeasAt]).
       Con la voce accesa: blocchi degli ultimi minuti, da quando si aspetta la scorta e da quando il lettore non carica più */
    private var filmOn = false
    private var blkBytes0 = 0L
    private var blkBuf0 = 0L
    private var blkAt0 = 0L
    private var blkBw = 0.0
    private var blkQ = 0.0
    private var blkMeasAt = 0L
    private val filmBlocks = ArrayList<Long>()
    private var filmFrom = 0L
    private var filmWait = 0L
    private var filmIdleAt = 0L
    private var filmMsg = false
    /** misura del blocco senza i tempi morti: millisecondi in cui i dati arrivavano davvero ([blkTick], una volta al secondo) */
    private var blkActiveMs = 0L
    private var blkLastBytes = 0L
    private var blkLastAt = 0L
    /** 4.1.25 «Partite fluide»: i 50 Hz non si chiedono, il canale va a 30 o 60 immagini al secondo. 4.1.27: cambiando canale resta com'è
     *  finché non si sa quante immagini ha quello nuovo ([fluidFps]) */
    private var fluidNo = false
    private val fluidFps = FluidFps()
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
    private var playerBuf = ""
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
    /** fotogrammi buttati a quella lettura: se crescono, il secondo non dice quante immagini ha il canale ([FluidFps]) */
    private var fpsDrop = 0
    /** fotogrammi saltati a quella lettura: contano solo con «Partite fluide» ([Fluid.rate]) */
    private var fpsSkip = 0

    private val hideR = Runnable { hideOverlay() }
    private val tuneR = Runnable { if (ids.isNotEmpty()) tune(ids[idx]) }
    private val zapR = Runnable { commitZap() }
    private val retryR = Runnable { startUrl() }
    /** modalità semplice (letta all'apertura del canale) e quante volte si è riaperto lo stesso indirizzo */
    private var simple = false
    private var sameTries = 0
    /** linea ancora occupata dalla connessione di prima: stesso indirizzo dopo una pausa (vedi onPlayerError) */
    private var slotTries = 0
    /** 16 dicembre 2026: accesso al server già controllato dopo un «vietato» su questo canale (vedi DENIED) */
    private var denyChecked = false
    /** 4.1.24: «vietato» di fila su questo canale prima dell'immagine: il controllo parte solo se si ripete ([PortalReach.repeated]) */
    private var denyN = 0
    /** partenza veloce dall'anteprima già usata da questo schermo (vale solo per il primo lettore) */
    private var fastUsed = false
    private val slotR = Runnable { if (!isFinishing && player != null) startUrl() }
    /** discesa a una versione più leggera: quella a cui tornare se non va ([Ritorno]); versioni leggere che non partivano */
    private val ritorno = Ritorno()
    private val badVariants = HashSet<Long>()
    /** con un profilo: versione leggera scartata perché muta o nera, e fino a quando ([Modo.QUIET_MS]) */
    private var quietId = 0L
    private var quietUntil = 0L
    /** versioni di questo canale già aperte, com'erano: i numeri dell'elenco cambiano quando le liste si aggiornano (vedi tune) */
    private val openRows = HashMap<Long, Db.Row>()
    /** rete assente: si aspetta che torni e si riparte da soli */
    private val netWaitR = object : Runnable {
        override fun run() {
            if (isFinishing || blocked || player == null) return
            if (Net.type() == "none") { App.main.postDelayed(this, 3_000); return }
            msg.visibility = View.GONE
            // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
            gaveUp = false
            capAgain(other = false)
            startUrl()
        }
    }
    /** dopo «non risponde»: nuovo tentativo automatico ogni 30 s, al massimo 3 (GiveUp), poi il messaggio chiaro */
    private var giveUps = 0
    private val giveUpR = Runnable {
        if (!isFinishing && !blocked && gaveUp && player != null && GiveUp.more(giveUps, live)) {
            giveUps++
            step = 0; lastKind = ""
            capAgain(other = true)
            msg.visibility = View.GONE
            showSpin()
            // 3.5.2: dopo il ritorno da VLC l'indirizzo può mancare (schermata ricreata): si riparte dal canale o dal film
            // 3.5.2: tune con retry = true non azzera il conteggio (GiveUp.resetsCount): dopo 3 tentativi resta il messaggio chiaro
            // 4.1.29: arrendendosi si è lasciato il posto: con un limite di visioni si richiede prima di riaprire ([mustAsk])
            if (live && (urls.isEmpty() || mustAsk())) tune(curId, retry = true) else if (!live && (vodUrl.isEmpty() || mustAsk())) { vodHere(); startVod() } else startUrl()
        }
    }
    /** 4.1.29: il server dei canali dice che la linea è già in uso, e insiste ([Occupata]) */
    private val occupata = Occupata()
    /** si è passati a VLC mentre la linea risultava occupata: se non ce la fa nemmeno lui la scritta è quella */
    private var lineaVlc = false
    private val lineaR = Runnable {
        if (isFinishing || stopped || blocked || kicked || player == null || !occupata.scritta) return@Runnable
        // un tentativo pulito: le regole di sempre non devono arrendersi per i conti dei tentativi di prima
        modeFails = 0; modeMine = 0; modeDry = 0; refuseN = 0; denyN = 0; slotTries = 0; step = 0; lastKind = ""
        pickAt = mono(); pickShown = false; pickOther = true
        // arrendendosi si è lasciato il posto: con un limite di visioni si richiede prima di toccare il fornitore ([mustAsk])
        if (live && (urls.isEmpty() || mustAsk())) tune(curId, retry = true)
        else if (!live && (vodUrl.isEmpty() || mustAsk())) { vodHere(); startVod() } else startUrl()
    }

    /** 4.1.29: la linea è già in uso su un altro dispositivo: scritta chiara al posto della rotellina, collegamento chiuso, il pannello sa che
     *  qui non si guarda, e si riprova piano ([Occupata.PAUSA_MS]). OK riprova subito, come per le altre scritte */
    private fun lineBusy(why: String) {
        val p = player ?: return
        val now = mono()
        if (occupata.mostra(now)) event("error", "linea già in uso: scritta al cliente, riprovo piano", "non risolto", why)
        problem = ""; fixAt = 0L; lastKind = ""
        bufferingSince = 0L
        gaveUp = true
        hideSpin()
        for (r in arrayOf(retryR, slotR, giveUpR, lineaR)) App.main.removeCallbacks(r)
        askBasta()
        try { p.stop() } catch (_: Exception) {}
        Filo.presto()
        standDown()
        Players.openEnd()
        showMsg(Occupata.TESTO)
        val ms = occupata.pausa(now)
        if (ms != Occupata.MAI) App.main.postDelayed(lineaR, ms)
    }
    /** adesso il guaio è un altro, o si riprova da capo: la scritta della linea occupata non vale più */
    private fun lineOver() {
        App.main.removeCallbacks(lineaR)
        if (occupata.basta()) msg.visibility = View.GONE
    }

    /** rotellina ritardata: i caricamenti brevi (zapping, piccoli vuoti di rete) non la fanno comparire */
    private val spinR = Runnable { if (!isFinishing) spin.visibility = View.VISIBLE }
    private fun showSpin() {
        if (occupata.scritta || spin.visibility == View.VISIBLE) return // 4.1.29: mentre resta «linea già in uso» i tentativi vanno dietro la scritta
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
    /** 4.1.25 «Film stabili»: due volte al secondo si guarda se la scorta c'è; intanto a video c'è la percentuale */
    private val filmR = object : Runnable {
        override fun run() {
            val p = player
            if (!cushioning || !filmMsg || p == null) { filmEnd(false); return }
            val now = mono()
            val st = p.playbackState
            if (p.isLoading) filmIdleAt = 0L else if (filmIdleAt == 0L) filmIdleAt = now
            val idle = if (filmIdleAt > 0L) now - filmIdleAt else 0L
            val mute = if (p.isLoading && FilmMeter.lastAt > 0L) now - FilmMeter.lastAt else 0L
            val have = p.totalBufferedDuration
            // la misura continua mentre si aspetta: se dice che serve più scorta di quella decisa all'inizio (blocco troppo corto per misurare), si allunga
            if (blkAt0 > 0L && p.isLoading) {
                val q = Film.ratio(p.bufferedPosition - blkBuf0, blkActiveMs)
                // con la misura (dati arrivati per almeno 3 secondi) la scorta segue la velocità vera, in su e in giù
                if (q > 0.0) { val t2 = Film.reserveMs(filmBlocks.size, q); if (t2 != cushionTarget) { cushionTarget = t2; filmWait = Film.waitMs(t2) } }
            }
            if (Film.go(have, cushionTarget, now - filmFrom, filmWait, idle, mute) || (st != Player.STATE_READY && st != Player.STATE_BUFFERING)) { filmEnd(true); return }
            msg.text = Film.text(Film.pct(have, cushionTarget))
            msg.visibility = View.VISIBLE
            App.main.postDelayed(this, 500)
        }
    }
    private val tickR = object : Runnable {
        override fun run() {
            updateTime()
            val m = mode
            checkVpn() // 3.5.0: VPN rigida caduta a visione partita → stop e riprova (prima il flusso continuava fuori dal tunnel)
            if (m != Modo.OFF) { checkMode(); neroTick(); checkFill(); checkSolid(); if (Remote.player("o.drainQ", "true") != "false") checkDrain(); checkDrainStart() } // 4.1.14: regole di MirkoTeam o MaxPlayer al posto dei nostri rimedi
            else {
                neroTick()
                checkStall()
                checkStuck()
                checkFreeze()
                checkSlow()
                checkResolved()
                checkReduced()
                checkDrain()
                checkDrainStart()
                checkFill()
                checkSolid()
                checkStartGuard()
                checkCap()
            }
            blkTick(); checkFluid()
            checkDiario()
            checkIntervento()
            checkFmtGood()
            checkWifi()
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
        unav = findViewById(R.id.unav)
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
            if (inArea) { prev.visibility = View.GONE; next.visibility = View.GONE; hint.text = "INDIETRO: area riservata" }
            else hint.text = "▲ ▼ cambia canale   ·   numeri: vai al canale   ·   INDIETRO: lista canali"
            cat = intent.getStringExtra("cat") ?: Db.ALL
            curId = intent.getLongExtra("rowId", 0)
            // solo al primo avvio: se Android ricrea la schermata l'intent è lo stesso, e quello che si sapeva dall'anteprima è vecchio
            if (savedInstanceState == null) { pvId = curId; pvWhy = intent.getStringExtra("hlsWhy") ?: ""; pvN = intent.getIntExtra("hlsN", 0); pvBusyAt = intent.getLongExtra("hlsBusy", 0L) }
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
        if (inArea && !Area.open) return // BaseActivity la sta chiudendo
        if (vlcHandoff || isFinishing) return
        tvTornata()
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
            tsPlain = null // 4.1.26: lettore nuovo di questa schermata: la lettura del TS è quella di serie
            newPlayer()
            Pulse.parla(this) { stats() }
            if (vlcFailed) {
                // tornati da VLC che non ce l'ha fatta: come dopo «provato tutto», messaggio e nuovi tentativi ogni 30 s (GiveUp)
                vlcFailed = false
                vlcRetry = true
                gaveUp = true
                giveUps = 0
                Limite.forget(); annuncio.basta(); Pulse.watch(null) // 4.1.29: davanti alla scritta nessuno sta guardando (lo diceva ancora VLC, che si chiude dopo)
                hideSpin()
                if (lineaVlc) lineBusy("linea occupata, anche con VLC") // 4.1.29
                else {
                    showMsg(if (live) "Il canale non risponde in questo momento.\nRiprovo da solo tra poco, oppure scegli un altro canale." else "Il contenuto non si apre.\nRiprovo da solo tra poco, oppure premi OK.")
                    App.main.removeCallbacks(giveUpR)
                    App.main.postDelayed(giveUpR, GiveUp.delayMs(live))
                }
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
        posto.basta()
        App.main.removeCallbacks(retryR); App.main.removeCallbacks(slotR); App.main.removeCallbacks(giveUpR)
        App.main.removeCallbacks(netWaitR); App.main.removeCallbacks(tuneR); App.main.removeCallbacks(lineaR)
        stopCushion()
        hlsNo.close(); Subito.close(); askBasta()
        try { player?.stop() } catch (_: Exception) {}
    }

    /**
     * 3.5.2: UN solo punto che ferma tutti i timer della schermata (onStop e onDestroy). Prima le due liste erano diverse e
     * ne mancava qualcuno (vpnRetryR, spinR…): un timer rimasto poteva riaprire un flusso con l'app in sottofondo.
     */
    private fun stopTimers() {
        for (r in arrayOf(tickR, slotR, retryR, netWaitR, giveUpR, lineaR, cushionR, filmR, tuneR, vpnRetryR, hideR, zapR, spinR, noticeR, resR, neroR))
            App.main.removeCallbacks(r)
        posto.basta()
        askBasta()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("vlcKey", vlcKey)
    }

    override fun onStop() {
        super.onStop()
        chiudi()
    }

    /** 4.1.29 ([TvGuardia]): TV spenta con la chiavetta accesa: come uscendo dall'app, ma la schermata resta; quando torna si riparte da qui */
    override fun onTv(spenta: Boolean) {
        if (vlcHandoff || isFinishing || stopped) return // in VLC ci pensa la sua schermata
        if (spenta) {
            chiudi()
            tvFerma = true
            findViewById<View>(R.id.root).keepScreenOn = false // a visione ferma la chiavetta può andare in standby
            showMsg(TvSpenta.TESTO)
            return
        }
        if (inArea && !Area.open) { finish(); return }
        tvTornata()
        if (player == null) startPlayback()
    }
    private var tvFerma = false
    /** via la scritta; anche quando nel frattempo la chiavetta è andata davvero in standby, e si torna da [onStart] */
    private fun tvTornata() {
        if (!tvFerma) return
        tvFerma = false
        findViewById<View>(R.id.root).keepScreenOn = true
        lineOver() // se c'era «linea già in uso» si riparte da capo: senza, restava uno schermo nero senza rotellina finché il film non partiva
        msg.visibility = View.GONE
    }
    override fun soloAudio(): Boolean = player?.playbackState == Player.STATE_READY && hasVideoTrack() == false

    /** la visione finisce qui, da qualunque strada: timer fermi, diario e punto del film scritti, collegamento chiuso, il pannello lo sa */
    private fun chiudi() {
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
        Players.openEnd()
        drainSamples.clear()
        if (!live) {
            savePos(true)
            // al ritorno nell'app si riparte da qui, non dal punto di partenza iniziale
            player?.let { p -> if (p.currentPosition > 0) startPos = p.currentPosition }
        }
        // problema in corso e il cliente è uscito
        diaLeave(if (vlcHandoff) "passato a VLC" else "uscito")
        closeProblem()
        sendEvents()
        releasePlayer()
        Line.save(true)
        Pulse.zitta(this) // non se intanto si è aperto VLC: lì la visione continua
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
                // 4.1.29: in VLC il cliente era passato a un altro canale: è quello che non va in VLC, e qui non è mai stato provato. Si apre lui; prima
                // si tornava al canale di partenza, con la scritta «non risponde» per un canale che nessuno aveva chiesto
                val ch = data?.getLongExtra("ch", 0L) ?: 0L
                val altro = live && ch > 0L && ch != curId
                if (altro) vlcKey = "live:${data?.getStringExtra("chPl").orEmpty()}:$ch"
                VlcBack.failed(vlcKey, mono()) // per 3 minuti niente rimando a VLC, poi sì (VlcBack)
                if (!altro) event("error", "VLC non parte: torno a ExoPlayer", "applicato", data?.getStringExtra("err") ?: "vlc") // 4.1.20: si continua, non è «non risolto» (per l'altro canale la riga l'ha già scritta VLC)
                if (altro) {
                    curId = ch; lineaVlc = false
                    if (player != null) tune(ch) else if (!stopped) startPlayback() // a schermata ferma ci pensa onStart
                    return
                }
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
            // 4.1.29 ([Intervento]): in VLC il canale era fermo e il pannello ha scelto questo lettore: si riapre qui, senza scritte
            if (resultCode == VlcActivity.RESULT_RIAPRI) {
                data?.getLongExtra("ch", 0L)?.takeIf { live && it > 0L }?.let { curId = it }
                data?.getLongExtra("pos", 0L)?.takeIf { !live && it > 0L }?.let { startPos = it; lastGoodPos = it } // 4.1.38: il film, dal minuto a cui era in VLC
                if (player == null && !stopped) startPlayback()
                return
            }
            VlcBack.ok(vlcKey)
            setResult(resultCode, data)
            finish()
        }
    }

    /** 4.1.14 (PvLend): lettore dell'anteprima in uso qui; [adopted] = la sua riproduzione è già stata presa in carico */
    private var loan: PvLend.Loan? = null
    private var loanUsed = false
    private var adopted = false

    private fun newPlayer() {
        playerBuf = Players.bufSig()
        playerCls = Line.cls()
        playerNet = Line.net()
        hlsCap = 0
        if (live && !loanUsed && this is PlayerOverActivity) {
            loanUsed = true
            PvLend.take(curId)?.let { l ->
                loan = l
                adopted = false
                fastUsed = true
                player = l.player
                playerPlain = null; playerSoft = false // 4.1.26: il lettore dell'anteprima è sempre fatto com'è di serie
                // il video si vede nella finestra sotto: qui niente superficie e niente fondo
                pv.visibility = View.GONE
                findViewById<View>(R.id.root).setBackgroundColor(0)
                return
            }
        }
        pv.visibility = View.VISIBLE
        findViewById<View>(R.id.root).setBackgroundColor(0xFF000000.toInt())
        // partenza veloce solo per il primo lettore arrivando dall'anteprima (vedi Players.fastStart)
        // 16 dicembre 2026: anche aprendo il canale direttamente, ma solo con internet buono (Players.lineGood); dall'anteprima 1,5 s, diretto 2,5 s
        if (live && !fastUsed) { fastUsed = true; Players.fastStartMs = if (intent.getBooleanExtra("fromPv", false)) Players.FAST_START_MS else Players.FAST_DIRECT_MS }
        WifiWatch.openPlayer() // 4.0.0: Wi-Fi debole adesso → scorta 8 s (Remote.startSec)
        playerPlain = if (live && fermo) tsPlain else null; playerSoft = soft
        val p = Players.build(this, live, soft, cls = playerCls, net = playerNet, plainTs = playerPlain) // 4.1.26: lettura del TS scelta per il canale ([Fermo])
        player = p
        pv.player = p
        p.addListener(listener)
        p.addAnalyticsListener(analytics)
    }

    private fun releasePlayer() {
        val p = player ?: return
        player = null
        pv.player = null
        filmEnd(false) // 4.1.25: la scritta della scorta non resta a video dopo Home o standby
        cushioning = false
        if (loan != null) {
            loan = null
            try { p.removeListener(listener); p.removeAnalyticsListener(analytics) } catch (_: Exception) {}
            PvLend.end(p) // lo libera la lista canali, che lo ha creato
            return
        }
        try { p.removeListener(listener); p.removeAnalyticsListener(analytics); p.release() } catch (_: Exception) {}
    }

    /** la riproduzione dell'anteprima passa a questa schermata così com'è: si riparte solo con i conti, non con il canale */
    private fun adopt(l: PvLend.Loan) {
        val p = l.player
        adopted = true
        fermoBytes0 = l.bytes0 // 4.1.27: i byte di questa apertura si contano da quando è partita l'anteprima ([fermoLean])
        startCushionArmed = false // il canale va già: niente pausa per fare scorta
        p.addListener(listener)
        p.addAnalyticsListener(analytics)
        if (p.playbackState != Player.STATE_READY && p.playbackState != Player.STATE_BUFFERING) { startUrl(); return } // caduto nel frattempo
        p.playWhenReady = true
        if (p.videoSize.height > 0) listener.onVideoSizeChanged(p.videoSize)
        // 4.1.27 ([HlsNo]): HLS aperto e muto già nel riquadro: i secondi continuano da lì, il collegamento è lo stesso
        if (hlsHome() && p.playbackState == Player.STATE_BUFFERING && !l.shown() && l.bufAt in 1 until bufferingSince) bufferingSince = l.bufAt
        listener.onPlaybackStateChanged(p.playbackState)
        if (l.shown()) listener.onRenderedFirstFrame()
        listener.onIsPlayingChanged(p.isPlaying)
        if (!lendNoted) { lendNoted = true; wifiInfo("schermo intero: anteprima allargata", "stesso collegamento") }
    }

    /** le classi si ricalcolano a ogni avvio: se sono cambiate da quando il lettore è stato costruito, lo si ricrea */
    private fun ensureClass() {
        // 4.1.21: anche se il pannello ha cambiato la scorta: vale dal canale dopo, senza uscire dallo schermo intero
        // 4.1.26: e se il canale vuole un'altra lettura del TS o un'altra decodifica di quelle del lettore in uso ([builtRight])
        if (player == null || (Line.cls() == playerCls && Line.net() == playerNet && Players.bufSig() == playerBuf && builtRight())) return
        releasePlayer()
        newPlayer()
    }

    /** 4.1.26: il lettore in uso è costruito come serve adesso al canale (lettura del TS, decodifica)? Senza [fermo] conta solo che non sia
     *  rimasto un lettore con la lettura cambiata da prima che il pannello spegnesse la voce */
    private fun builtRight(): Boolean = !live || (Fermo.same(playerPlain, if (fermo) tsPlain else null, Line.device()) && (!fermo || playerSoft == soft))

    /** 4.1.26: lettore rifatto con la lettura del TS e la decodifica che servono adesso, come fa [setSoft] (audio e sottotitoli scelti restano).
     *  Quello prestato dall'anteprima si lascia: ne nasce uno di questa schermata */
    private fun rebuildPlayer() {
        if (player == null) return
        // decoder nuovo sopra un'immagine tenuta ferma è quello che bloccava le chiavette (vedi [tune]): qui l'ultima immagine non si tiene mai
        pv.setKeepContentOnPlayerReset(false)
        val keep = if (loan != null) null else try { player?.trackSelectionParameters } catch (_: Exception) { null }
        releasePlayer()
        newPlayer()
        if (keep != null) try { player?.trackSelectionParameters = keep } catch (_: Exception) {}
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
        posto.basta()
        App.main.removeCallbacks(giveUpR)
        App.main.removeCallbacks(netWaitR)
        App.main.removeCallbacks(retryR)
        App.main.removeCallbacks(tuneR)
        App.main.removeCallbacks(lineaR)
        stopCushion(); askBasta()
        player?.stop()
        Pulse.watch(null)
        // «Disconnetti» dal pannello: il lettore si chiude senza messaggi (i controlli a distanza sono invisibili al cliente)
        finish()
    }

    /** il pannello ha detto sì al limite di visioni per il canale scelto (o non c'è un limite): da qui si può dire che cosa si guarda */
    private var limitOk = false

    /** 4.1.29: che cosa si è detto al pannello di questa visione ([Annuncio]) */
    private val annuncio = Annuncio<Pulse.Watch>()
    /** da qui si guarda [w]. Se intanto il lettore si è arreso, o c'è la scritta della linea occupata o della VPN, si tiene da parte: lo si
     *  dice quando l'immagine torna ([standUp]) */
    private fun announce(w: Pulse.Watch, arreso: Boolean = gaveUp || occupata.scritta || Vpns.gateClosed()) { annuncio.dice(w, arreso)?.let { Pulse.watch(inArea, it) } }
    /** il lettore si è arreso e resta una scritta: per il pannello nessuno sta guardando, e il posto è libero per un'altra TV */
    private fun standDown() {
        val preso = Limite.forget() // 4.1.29: un sì avuto adesso, per un tentativo dietro la scritta che non è andato
        if (annuncio.basta()) Pulse.watch(null) else if (preso) Pulse.libera()
    }
    /** l'immagine è tornata (da sola o con OK) */
    private fun standUp() { if (live && !limitOk) return; annuncio.riparte()?.let { announce(it, arreso = false) } }
    /** ci si era arresi e il posto è stato lasciato: con un limite sull'abbonamento si richiede il permesso, un'altra TV può averlo preso */
    private fun mustAsk(): Boolean = annuncio.zitto && Panel.streamLimited()
    /** [startVod] riparte da [startPos]: va portato al punto in cui si era. Solo se nel lettore c'è già questo film o episodio: fra un episodio
     *  e l'altro lì c'è ancora la fine di quello di prima */
    private var vodOpen = ""
    private fun vodHere() { if (vodOpen == vodId) maxOf(player?.currentPosition ?: 0L, lastGoodPos).takeIf { it > 0 }?.let { startPos = it } }

    /** 4.1.24: il pannello ha risposto «limite di visioni raggiunto» a canale già partito: ci si ferma con la sua scritta, come
     *  quando la risposta arrivava prima dell'avvio. Scegliendo un altro canale si richiede */
    private fun panelBlock(text: String) {
        if (isFinishing || stopped || kicked || player == null) return
        blocked = true
        limitOk = false
        for (r in arrayOf(retryR, slotR, giveUpR, netWaitR, vpnRetryR)) App.main.removeCallbacks(r)
        stopCushion(); askBasta()
        try { player?.stop() } catch (_: Exception) {}
        hideSpin()
        Players.openEnd()
        // seconda verifica: il pannello ha detto no, questa TV non sta guardando niente. Se era in visione il canale di prima i battiti
        // continuavano a dirlo finché restava la scritta: per il pannello le visioni erano due, e l'altra TV (quella che guardava
        // davvero) veniva rifiutata al primo cambio di canale
        standDown()
        waitSeat(text)
    }

    /** 4.1.29: rifiutati dal pannello: la scritta resta, OK richiede subito e l'app da sola ogni 15 secondi ([Posto]), senza toccare il
     *  fornitore. Appena il posto è libero il canale (o il film, dal punto in cui era) si apre */
    private val posto = Posto({ !isFinishing && !stopped && !kicked && player != null }) { showMsg(it) }
    /** il permesso per questo film è appena arrivato: [startVod] non lo richiede */
    private var vodSure = false
    private fun waitSeat(text: String) {
        lineOver() // la scritta adesso è quella del pannello
        val r = baseRow ?: row
        posto.aspetta(if (inArea) "" else if (live) r?.s("k").orEmpty() else "vod:$vodId", if (live) "live" else kind,
            if (inArea) Area.NAME else if (live) r?.s("name").orEmpty() else vodTitle, text) {
            blocked = false
            msg.visibility = View.GONE
            if (live) tune(curId) else { vodSure = true; startVod() }
        }
    }

    /* ---------------- eventi del lettore ---------------- */
    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            when (state) {
                Player.STATE_BUFFERING -> { showSpin(); if (bufferingSince == 0L) { bufferingSince = mono(); blkMark() } }
                Player.STATE_READY -> {
                    hideSpin()
                    if (occupata.scritta) event("error", "la linea si è liberata", "risolto", "linea già in uso") // 4.1.29
                    lineOver()
                    // partito nell'http del pannello dopo un https rotto (Http.tryClear): ora si ricorda «https no» per questo server
                    if (!firstReady) try { Http.clearWorked(curUrl()) } catch (_: Throwable) {}
                    if (!filmMsg) msg.visibility = View.GONE // 4.1.25: durante la scorta dei film la percentuale resta a video (il video è in pausa tecnica, ma lo stato è READY)
                    val now = mono()
                    // stallo = caricamento di almeno 1 s a video partito da almeno 4 s (non all'avvio, dopo un salto o un cambio traccia)
                    if (firstReady && bufferingSince > 0L && !seeking && now - bufferingSince >= 1_000 && bufferingSince - playStartAt >= 4_000) {
                        stallMs += now - bufferingSince
                        blkMeasure() // 4.1.25: quanto film e quanti Mbps sono arrivati durante il blocco (film e serie)
                        stalled()
                    }
                    if (!firstReady) { playStartAt = now; fillT0 = now; fillP0 = player?.bufferedPosition ?: 0L; slotTries = 0; denyN = 0; Players.openEnd(); if (mode == Modo.OFF) ritorno.clear() } // con un profilo «pronto» non basta: serve visione buona (checkMode)
                    if (startCushionArmed) { startCushionArmed = false; startCushion() }
                    seeking = false
                    if (fmt == "hls") hlsNo.ready() else hlsNo.close() // 4.1.27: da qui la lista HLS ha di nuovo i suoi tentativi di sempre
                    Subito.close()
                    if (!firstReady) Players.onFullReady?.let { cb -> Players.onFullReady = null; try { cb() } catch (_: Throwable) {} } // l'anteprima tenuta accesa si spegne
                    firstReady = true
                    if (forceHls) forceHlsOk = true
                    standUp() // 4.1.29: ci si era arresi e adesso va: il pannello lo sa
                    reconnects = 0
                    giveUps = 0
                    vlcRetry = false
                    bufferingSince = 0L
                    // il formato si salva come buono solo dopo 30 s di visione senza blocchi (checkFmtGood), non a ogni «pronto»
                }
                Player.STATE_ENDED -> {
                    bufferingSince = 0L
                    if (live && mode != Modo.OFF) modeFail("error", "il flusso si è chiuso")
                    else if (live) {
                        // il flusso si è chiuso: si ricollega, ma con pause sempre più lunghe e al massimo 5 volte
                        if (reconnects < 5 && !blocked) { reconnects++; App.main.postDelayed(retryR, 1500L * reconnects) }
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
            if (live) modeShown = true // 4.1.26: da qui il canale «si è visto»
            fermoFirstImage()
            // 4.1.38, lista ridotta: è partita un'altra copia: la prossima volta si comincia da quella
            if (live && mode != Modo.OFF && Unite.now()) { val h = baseRow; val r = row; val me = r?.l("_id") ?: 0L
                if (h != null && r != null && h.l("_id") == curId && (me == curId || me == copyFrom || curId in badVariants)) Unite.works(h.s("k"), r.s("k"), mono()) }
            Players.openEnd() // 4.1.24: canale aperto, la guida TV può chiedere al fornitore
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
            diario.error(name)
            // 4.1.27: film in pausa per volere del cliente e il server chiude: resta in pausa. Il suo OK riapre da questo punto ([togglePlay])
            if (filmPaused()) { hideSpin(); bufferingSince = 0L; return }
            val cur = curUrl()
            // 3.5.0: nome del server non risolto (blocco DNS dell'operatore): lo scudo DNS lo viene a sapere anche dal
            // lettore (prima solo dalle liste, Http.kt) e il pannello riceve l'evento «dns»
            val dnsHost = if (unknownHost(error)) hostOf(cur) else null
            if (dnsHost != null) {
                name = "dns · nome non risolto" // 4.1.29: senza il nome del server: nei registri non va mai
                // con «x.vero» le riaperture non finiscono più al quarto tentativo: allo scudo DNS (un thread a ogni avviso) e al
                // pannello lo si dice per le prime di fila, non a ogni giro per tutto il tempo che il nome non si trova ([Vero.tell])
                if (!vero || Vero.tell(modeFails)) {
                    try { DnsShield.noteFail(dnsHost) } catch (_: Throwable) {}
                    event("dns", "nome non risolto", "applicato", "dns")
                }
            }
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
                standDown()
                showMsg(NetPolicy.CLEAR_MSG)
                return
            }
            if (code == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                // rimasti fuori dalla finestra della diretta: si torna al bordo, al massimo 3 volte, poi l'altro formato
                if (++behindLive <= 3) { seeking = true; p.seekToDefaultPosition(); p.prepare(); return }
                behindLive = 0
                if (live && urls.size > 1 && !vero) { urlIdx = (urlIdx + 1) % urls.size; fermoStartIdx = urlIdx; startUrl(); return } // 4.1.24: con «x.vero» il formato non è un rimedio
            }
            // 4.1.29 ([Occupata]): il server dice «linea già in uso» (429, 458, 509) e insiste da 40 secondi: scritta chiara invece della rotellina
            // senza fine. Si guarda prima di ogni rimedio: finché non è ora, le regole di sempre vanno avanti come se qui non ci fosse niente
            if (!diaWait) {
                // (l'HLS messo in fretta al posto di un TS nero no: lì prima si torna al TS, [neroTries]. Se la linea è occupata davvero lo dice anche lui)
                val full = code in 2000..2999 && occupata.risposta(if (code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) httpCode(error) else 0, mono())
                if (full && !neroTries()) { lineBusy(name); return }
                if (occupata.scritta) lineOver()
            }
            // rete assente (Wi-Fi caduto): non si consumano i rimedi, si aspetta che torni
            if (code in 2000..2999 && Net.type() == "none") {
                hideSpin()
                showMsg(SenzaRete.TESTO)
                App.main.removeCallbacks(netWaitR)
                App.main.postDelayed(netWaitR, 3_000)
                return
            }
            // 6 dicembre 2026 (sera), modalità «auto»: il flusso andava al gemello https (la prova lo aveva trovato valido) e non è
            // partito. Si riprova subito lo stesso indirizzo nell'http del pannello (Http.tryClear, 90 s, senza ricordare niente): se
            // parte, a «pronto» Http.clearWorked ricorda «https no» per 6 ore; se non parte nemmeno in http (canale spento dal
            // fornitore) l'https del server resta. Una volta sola: durante la prova Http.httpsUsed è falso. Solo all'avvio (a visione
            // partita un errore è quasi sempre passeggero) e non con «linea occupata» (403/429/…: la conta il fornitore)
            if (code in 2000..2999 && !firstReady && Http.httpsUsed(cur) && !(code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS && httpCode(error) in SLOT_BUSY)) {
                Http.tryClear(cur)
                event("error", "https del server non va: provo l'http del pannello", "applicato", name)
                startUrl(if (live) null else p.currentPosition)
                return
            }
            // 4.1.24: i rifiuti di fila su questo canale prima dell'immagine si contano qui, anche quelli assorbiti dalla pausa qui sotto:
            // i «vietato» del server e, con un profilo (che non ha il passo «server di riserva»), il collegamento che non si apre proprio
            neroHeard(code, if (code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) httpCode(error) else 0)
            val denied = code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS && httpCode(error) in DENIED
            val shut = mode != Modo.OFF && (dnsHost != null || FixLadder.connectCode(code))
            if (live && !firstReady && (denied || shut)) denyN++
            // subito dopo un avvio (cambio di versione o di canale) il fornitore può contare ancora la connessione di prima
            // (linee con una sola connessione): 403/429/458/503/509 prima dell'immagine ⇒ stesso indirizzo dopo 1 - 2 - 3 s,
            // prima di cambiare formato o versione
            // 4.1.23: con un profilo solo quando si è appena scesi di versione: un rifiuto subito dopo non vuol dire versione morta ([Modo.slotMax])
            // 4.1.29, senza profilo: l'HLS messo in fretta è vietato (due «no» di fila, [Nero.refuse]): si torna subito al TS, che era solo lento, con i suoi
            // secondi interi. Prima si richiedeva l'HLS fino alla scritta «Canale non disponibile»
            if (live && mode == Modo.OFF && !firstReady && !pickShown && code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS && neroHaste() && nero.refuse(mono(), httpCode(error), neroSig)) {
                val home = fermoOther()
                if (home >= 0) {
                    event("error", "riaperto con il formato di partenza", "applicato", name)
                    urlIdx = home; startAltDone = true; slotTries = 0
                    for (r in arrayOf(retryR, slotR)) App.main.removeCallbacks(r)
                    capAgain(other = true)
                    showSpin()
                    App.main.postDelayed(retryR, Fermo.MIN_WAIT_MS)
                    return
                }
            }
            if (live && !modeWait && (mode == Modo.OFF || ritorno.trying) && code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS && !firstReady && (httpCode(error) in SLOT_BUSY || (neroMine() && httpCode(error) in Vero.REFUSED)) && (slotTries < Modo.slotMax(mode, httpCode(error)) || neroMine() || neroHaste())) {
                slotTries++
                nero.again() // 4.1.29: linea occupata: non è il formato
                val pause = 1_000L * (if (neroMine() || neroHaste()) 1 else slotTries.coerceAtMost(3))
                ritorno.opened(mono() + pause) // l'attesa non conta nei secondi per partire
                showSpin()
                App.main.removeCallbacks(slotR)
                App.main.postDelayed(slotR, pause)
                return
            }
            // 16 dicembre 2026 (Betty: il server del DNS in uso rispondeva «vietato» solo a casa sua): 403/401/451 anche dopo i
            // tentativi qui sopra ⇒ una volta per canale si chiede al server se fa ancora ENTRARE (player_api, PortalReach.ensure).
            // Se rifiuta anche l'accesso e un DNS di riserva risponde, si passa a quello e il canale riparte da lì. Se l'accesso
            // va (canale tolto, abbonamento che non lo comprende) niente cambio: si prosegue con i rimedi di sempre
            // (4.1.23: con un profilo non per la versione leggera appena provata: si torna subito a quella che andava)
            // 4.1.24: solo dopo [PortalReach.DENY_REPEAT] rifiuti di fila su questo canale (un 403 solo può voler dire «linea ancora
            // occupata»), e senza tenere fermo il canale: la domanda va per conto suo e intanto si continua a riprovare. Prima con un
            // profilo bastava il primo 403, e il canale aspettava la risposta di player_api (lenta proprio durante le partite).
            // Le prove di nascosto ogni 10 minuti durante la visione non ci sono più (Pulse): per un server spento a metà visione
            // resta questa domanda, che lo lascia solo se dice «no» due volte e una riserva risponde (PortalReach.pick)
            if (live && (mode == Modo.OFF || !ritorno.trying) && !firstReady && !denyChecked && (denied || shut) && PortalReach.repeated(denyN)) {
                denyChecked = true
                val r0 = row; val pl0 = r0?.let { K.pl(it.s("pl")) }
                if (r0 != null && pl0 != null && (pl0.mode == "auto" || pl0.mode == "rot") && Portals.cands(pl0).size > 1) {
                    val my = tuneSeq; val what = name
                    val said = if (denied) "il server rifiuta l'accesso (HTTP ${httpCode(error)})" else "il server non risponde"
                    Thread({
                        val sw = try { PortalReach.ensure(pl0, why = if (denied) "vietato" else "canale") } catch (_: Throwable) { false }
                        if (sw) App.main.post {
                            // canale cambiato o già partito nel frattempo: non si tocca (la riserva vale dal prossimo canale)
                            if (isFinishing || player == null || my != tuneSeq || firstReady || blocked || kicked) return@post
                            val moved = Play.liveUrls(r0)
                            if (moved.isEmpty() || moved == urls) return@post // è già sugli indirizzi della riserva (passo «server» dei rimedi)
                            event("error", "$said: passo al DNS di riserva", "applicato", what)
                            App.main.removeCallbacks(retryR); App.main.removeCallbacks(slotR); App.main.removeCallbacks(giveUpR)
                            msg.visibility = View.GONE
                            showSpin()
                            urls = moved; urlIdx = 0; fermoStartIdx = 0; imparato = -1; mioAt = 0L; mioVia = false; askBasta(); nero.open(); fermoAnswer = Fermo.NONE; neroSig = Ricordo.sig(Remote.liveFmt(), moved[0]); fermoNoHls = false; fermoDead = false; hlsNo.open(); fermoFmt.open(); slotTries = 0; denyN = 0; refuseN = 0; modeFails = 0; modeMine = 0; modeDry = 0 // server nuovo: i tentativi ripartono da capo
                            startUrl()
                        }
                    }, "kx-deny").apply { isDaemon = true }.start()
                }
            }
            // 4.1.14: con «Come MirkoTeam» e «Come MaxPlayer» un errore ha una sola risposta: si riapre. L'audio che la TV non sa
            // leggere resta ai rimedi più sotto (riaprire non servirebbe a niente)
            if (live && mode != Modo.OFF && !(code in 4000..5999 && ((error as? ExoPlaybackException)?.rendererFormat?.sampleMimeType ?: "").startsWith("audio/") && !audioOff)) {
                // con «x.vero»: il TS chiuso dal server prima di mandare video non è «un formato che la TV non sa leggere» ([Vero.early])
                val early = vero && fmt == "ts" && !firstReady && Vero.early(code, Solid.alien)
                modeFail("error", name, net = Vero.network(code) || early, refused = code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS && httpCode(error) in Vero.REFUSED,
                    busy = code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS && httpCode(error) in SLOT_BUSY,
                    http = if (code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) httpCode(error) else 0, code = code)
                return
            }
            // discesa anticipata e la versione leggera dà errore prima di partire: si torna a quella di prima (stava ancora andando)
            if (live && ritorno.trying && !firstReady && drainBack(name.ifEmpty { "errore" })) return
            // 4.1.38: «sarà HLS» era sbagliato ([HlsBroken.wrongGuess]): si torna al formato vero, se no ogni riprova falliva anche con il server a posto
            if (HlsBroken.wrongGuess(code, forceHls, forceHlsOk)) forceHls = false
            // il server non ha questo formato (es. m3u8 non abilitato): subito l'altro, senza attese
            if (live && (code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS || code == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND) && urls.size > 1 && altTried < urls.size - 1) {
                altTried++
                urlIdx = (urlIdx + 1) % urls.size
                startUrl()
                return
            }
            // 4.0.4: lista HLS rotta (parsing_manifest_malformed): subito il TS dello stesso canale, in VLC con il lettore «Automatico»
            val tsI = HlsBroken.tsIdx(code, live, fmt, hlsBrokenDone, urls, urlIdx)
            if (tsI >= 0) {
                hlsBrokenDone = true
                FmtPref.tried(fmtKey(), urlIdx, mono())
                urlIdx = tsI
                if (HlsBroken.viaVlc(Remote.engine("live"), Line.device())) {
                    problem = "error"; problemErr = name
                    vlcTs = true
                    val went = fallbackToVlc()
                    vlcTs = false
                    if (went) return
                }
                event("error", "lista HLS rotta: subito TS", "applicato", name)
                startUrl()
                return
            }
            // indirizzo senza estensione che in realtà è HLS: si riprova una volta come HLS
            // (4.1.38: mai a visione partita: lì è un pezzo rovinato, non un altro formato, e si riapre dallo stesso punto con i rimedi di sempre)
            if (HlsBroken.mayGuess(code, forceHls, firstReady)) {
                forceHls = true
                startUrl(if (live) null else p.currentPosition)
                return
            }
            // 4.1.38 ([FilmFix]): film o episodio, il server ha detto «no» prima della prima immagine: può essere il canale appena lasciato, che il
            // fornitore conta ancora. Stesso indirizzo dopo un secondo (fino a tre volte se sembra «linea già in uso»); poi i rimedi, a partire da un'altra copia dello stesso film
            if (!live) {
                filmHttp = if (code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) httpCode(error) else 0
                val wait = if (firstReady) 0L else FilmFix.waitMs(filmHttp, filmSlots)
                if (wait > 0L) {
                    filmSlots++
                    showSpin()
                    App.main.removeCallbacks(retryR)
                    App.main.postDelayed(retryR, wait)
                    return
                }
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

    /** il titolare ha scelto la scorta in secondi: quella è, il lettore non la allunga da solo */
    private fun fixedStart(): Boolean = live && Remote.startSec() > 0

    /** un blocco breve a metà visione: ai primi due si allarga il cuscinetto, al terzo in 90 s si scende di versione */
    private fun stalled() {
        val now = mono()
        stalls.add(now); visti.waited(now); lastStallAt = now // «l'app lo dice»: come sempre, o da parte se il tentativo dell'app è in corso
        WifiWatch.noteStall() // 4.0.0: per l'avviso alla Home
        stalls.removeAll { now - it > 90_000 }
        Line.stall(stallKey())
        if (live && playStartAt > 0L) StartCushion.mark(now, stallKey(), now - playStartAt)
        if (!live && filmOn) { filmCushion(now); return } // 4.1.25 «Film stabili»: la scorta la decide [Film], niente cuscinetto di prima né rimedi
        if (simple || mode != Modo.OFF) return // modalità semplice: il video riparte appena ha dati, niente pausa e niente cambi per i blocchi brevi
        if (stalls.size >= 3) { stalls.clear(); recover("stall", "3 blocchi in 90 s") }
        else if (!fixedStart()) cushion(stalls.size)
    }

    /** 4.1.25: da qui si misura il blocco di un film o di una serie (quanti byte e quanto video arrivano mentre si aspetta) */
    private fun blkMark() {
        if (live) return
        blkBytes0 = FilmMeter.bytes.get()
        blkBuf0 = player?.bufferedPosition ?: 0L
        blkAt0 = mono()
        blkActiveMs = 0L; blkLastBytes = blkBytes0; blkLastAt = blkAt0
    }

    /** una volta al secondo, durante un blocco o l'attesa della scorta: si conta il tempo solo se in quel secondo sono arrivati dati.
     *  Così un vuoto di qualche secondo (Wi-Fi caduto un attimo, server muto) non sembra «film che arriva piano» (trovato in revisione) */
    private fun blkTick(last: Boolean = false) {
        if (live || blkAt0 == 0L) return
        val p = player ?: return
        if (!last && p.playbackState != Player.STATE_BUFFERING && !cushioning) return // [last] = il blocco è appena finito: si conta anche l'ultimo pezzetto
        val now = mono()
        val b = FilmMeter.bytes.get()
        if (b > blkLastBytes) blkActiveMs += (now - blkLastAt).coerceIn(0L, 2_000L)
        blkLastBytes = b; blkLastAt = now
    }

    /** 4.1.25 «Partite fluide»: i 50 Hz si chiedono solo qui, nel lettore, mentre va un canale in diretta che non sia a 30 o 60 immagini.
     *  Entrando nel lettore si chiedono subito ([fluidNo] nasce falso); poi decide [checkFluid] */
    private fun applyFluid() { FluidScreen.apply(this, Fluid.now() && live && !fluidNo) }

    /** quando si sa quante immagini al secondo ha il canale (dichiarate dal formato, o misurate: [measureFps]) si decide, una volta per
     *  apertura e nei due sensi: 25 o 50 = si chiedono i 50 Hz, 30 o 60 = la richiesta si toglie. Finché non si sa lo schermo resta com'è:
     *  prima (4.1.25) a ogni cambio di canale si tornava ai 50 Hz, e fra due canali a 60 lo schermo cambiava due volte */
    private fun checkFluid() {
        if (!live || !Fluid.now() || !firstReady) return // prima del «pronto» il formato può essere ancora quello del canale di prima
        fluidFps.declared((player?.videoFormat?.frameRate ?: 0f).toDouble())
        val no = when (fluidFps.kind) { Fluid.WRONG -> true; Fluid.RIGHT -> false; else -> return }
        if (no != fluidNo) { fluidNo = no; applyFluid() }
    }

    /** 4.1.25: il risultato della misura, se è durata abbastanza ([Film.MIN_MEASURE_MS]); va al pannello nella riga del blocco ([seen]) */
    private fun blkMeasure() {
        val p = player ?: return
        if (live || blkAt0 == 0L) return
        blkTick(last = true)
        val wall = blkActiveMs // solo il tempo in cui i dati arrivavano
        val q = Film.ratio(p.bufferedPosition - blkBuf0, wall)
        val bw = Film.mbps(FilmMeter.bytes.get() - blkBytes0, wall)
        if (q > 0.0 || bw > 0.0) { blkQ = q; blkBw = bw; blkMeasAt = mono() }
    }

    /**
     * 4.1.25 «Film stabili» (x.film): dopo un blocco di un film o di una serie si riparte solo con la scorta di [Film.reserveMs] (quella che
     * serve per guardare una decina di minuti se il film continua ad arrivare così), al massimo un minuto. A video c'è la percentuale;
     * OK fa ripartire subito ([togglePlay]). Il blocco resta uno solo nel diario, con dentro l'attesa.
     */
    private fun filmCushion(now: Long) {
        val p = player ?: return
        if (cushioning) return
        filmBlocks.add(now)
        filmBlocks.removeAll { now - it > Film.WINDOW_MS }
        val q = Film.ratio(p.bufferedPosition - blkBuf0, blkActiveMs) // 0 se i dati sono arrivati per meno di 3 secondi: allora conta il numero dei blocchi
        val target = Film.reserveMs(filmBlocks.size, q)
        if (!Film.pauseFor(p.playWhenReady, p.totalBufferedDuration, target)) return // 4.1.27: in pausa per volere del cliente non si riparte da soli (il blocco si conta lo stesso)
        cushionTarget = target
        cushioning = true
        filmFrom = now
        filmWait = Film.waitMs(target)
        filmIdleAt = 0L
        filmMsg = true
        p.playWhenReady = false
        msg.text = Film.text(Film.pct(p.totalBufferedDuration, target))
        msg.visibility = View.VISIBLE
        App.main.removeCallbacks(cushionR)
        App.main.removeCallbacks(filmR)
        App.main.postDelayed(filmR, 500)
    }

    /** fine dell'attesa della scorta: via la scritta; con [play] si riparte e si rifà la misura su tutto il tempo aspettato */
    private fun filmEnd(play: Boolean) {
        App.main.removeCallbacks(filmR)
        if (filmMsg) { filmMsg = false; if (msg.text.toString().startsWith(Film.PREFIX)) msg.visibility = View.GONE } // un altro messaggio arrivato intanto resta
        if (play && cushioning) {
            blkMeasure()
            cushioning = false
            player?.playWhenReady = true
            if (player?.playbackState == Player.STATE_READY) hideSpin()
        }
    }

    /**
     * «Cuscinetto crescente»: dopo il 1º e il 2º blocco nessun riavvio; al ritorno in READY si resta fermi finché il
     * buffer non copre rebuffer + 2 s × blocchi (al massimo +6 s, attesa massima 15 s, controllo ogni 250 ms).
     */
    private fun cushion(n: Int) {
        val p = player ?: return
        val target = Players.buf(live, playerCls).rebuffer + (2_000L * (n + cushionExtra)).coerceAtMost(6_000L)
        // 4.1.27: il cliente ha messo in pausa mentre girava la rotellina: niente scorta, perché alla fine ripartirebbe da solo
        if (!Film.pauseFor(p.playWhenReady, p.totalBufferedDuration, target)) return
        cushionTarget = target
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
        if (!live || cushioning || blocked || kicked || simple || mode != Modo.OFF || fixedStart()) return
        if (Remote.player("p.buffer", "mt") == "fast") return
        val want = StartCushion.want(mono())
        if (want <= 0L || !Film.pauseFor(p.playWhenReady, p.totalBufferedDuration, want)) return // 4.1.27: in pausa resta in pausa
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
        if (filmMsg) filmEnd(false) // 4.1.25: via la scritta della scorta dei film; il lettore riparte qui sotto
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
        val limit = StartGuard.stuckSec(Remote.startSec())
        if (++stuckSec < limit) return
        stuckSec = 0
        bufferingSince = 0L
        stallsHour.add(mono()); lastStallAt = mono()
        if (firstReady) Line.stall(stallKey())
        if (problem == "stall" && !longStall) { event(problem, lastAction.ifEmpty { "nessuna" }, "applicato", problemErr); problem = ""; fixAt = 0L }
        if (firstReady) stuckQuietUntil = mono() + 20_000L
        recover("stall", if (firstReady) "rotellina per oltre $limit s" else "avvio lento", long = true)
    }

    /** un blocco di oltre 12 s in diretta (20 nei film) o un avvio di oltre 20 s, solo mentre il lettore sta davvero caricando */
    private fun checkStall() {
        val p = player ?: return
        if (bufferingSince == 0L || blocked) return
        if (p.playbackState != Player.STATE_BUFFERING || filmPaused()) return // 4.1.27: un film in pausa non si ricarica (ripartirebbe da solo)
        val d = mono() - bufferingSince
        val limit = if (!firstReady) 20_000 else if (live) maxOf(12_000, (StartGuard.stuckSec(Remote.startSec()) + 2) * 1_000) else 20_000
        if (d > limit) {
            bufferingSince = 0L
            stallsHour.add(mono()); lastStallAt = mono()
            stallMs += d
            if (firstReady) Line.stall(stallKey())
            // una serie di blocchi brevi era già in cura: il blocco lungo ha la sua scala (ricarica per prima)
            if (problem == "stall" && !longStall) { event(problem, lastAction.ifEmpty { "nessuna" }, "applicato", problemErr); problem = ""; fixAt = 0L }
            recover("stall", if (firstReady) "blocco di oltre ${limit / 1000} s" else "avvio lento", long = true)
        }
    }

    /* ---------------- 4.1.14 «Come MirkoTeam» e «Come MaxPlayer» (Modo) ---------------- */
    private var mode = Modo.OFF
    /** tentativi falliti di fila; il video è andato davvero (Modo.GOOD_SEC); secondi buoni di fila; riapertura già in programma */
    private var modeFails = 0
    /** 4.1.27: quanti di quei tentativi erano dell'indirizzo di partenza: il messaggio finale dipende solo da loro ([Riapri.next], «mine») */
    private var modeMine = 0
    /** 4.1.27: tentativi di fila che non hanno mostrato niente ([Fermo.dry]): le pause lunghe di [Fermo.waitMs] contano questi */
    private var modeDry = 0
    private var modePlayed = false
    private var modeGood = 0
    private var modeWait = false
    private var modeFrozen = 0
    private var modeN = -1
    private var modePos = 0L
    /** 4.1.20: fin dove arriva il video scaricato e da quando non cresce (server muto); discese di versione e blocchi su questo canale */
    private var modeBuf = -1L
    private var modeBufAt = 0L
    private var modeDowns = 0
    private val modeEps = ArrayList<Long>()
    /** 4.1.24 «x.vero» (letta all'apertura del canale, vedi [Vero]); rifiuti chiari di fila (401, 403) e da quando */
    private var vero = false
    private var refuseN = 0
    private var refuseAt = 0L
    private var refuseWhy = "" // l'ultimo rifiuto: è lui il motivo della scritta, non l'errore dell'altro formato arrivato dopo
    private var fermoMuteAt = 0L // quando si è lasciato un HLS di partenza aperto e muto: il server può contarlo ancora in uso ([Fermo.slotHold])
    /* 4.1.26 «Immagine ferma: rimedi veri» (vedi [Fermo]; il titolare: «Trova la causa, sistema tutto una volta per sempre»). [fermo] si legge
       all'apertura del canale: vale con uno dei due profili, finché il pannello non manda «x.fermo» = «off» (allora tutto come nella 4.1.24).
       4.1.27: ogni canale si apre dall'indirizzo normale; niente ricordi di che cosa è servito l'altra volta */
    private var fermo = false
    /** da quando il cliente ha scelto il canale si è vista un'immagine vera (o si è sentita una radio): da lì niente più «Canale non disponibile» */
    private var modeShown = false
    /** lettura del TS per il canale scelto (null = quella di serie, true = semplice, false = speciale) e com'è fatto il lettore in uso */
    private var tsPlain: Boolean? = null
    private var playerPlain: Boolean? = null
    private var playerSoft = false
    /** posizione in [urls] dell'indirizzo di partenza. L'app è sull'altro formato quando [urlIdx] non è questo ([fermoAway]), e lì decide
     *  [FermoFmt] se restare; la scala dei rimedi lavora solo sull'indirizzo di partenza */
    private var fermoStartIdx = 0
    private val fermoAway: Boolean get() = fermo && urlIdx != fermoStartIdx
    private val fermoFmt = FermoFmt()
    /** formati («ts», «hls») con cui il canale scelto è andato davvero per [Modo.GOOD_SEC] secondi; secondi di immagine di questa apertura */
    private val fermoPlayed = HashSet<String>()
    private var fermoMoveSec = 0
    /** «c'è l'altro formato?» ([fermoAsk]): la risposta; il controllo ha deciso di cambiare adesso, senza aspettare i 10 secondi */
    private var fermoAnswer = Fermo.NONE
    private var fermoAskAt = 0L
    private var fermoEarly = false
    /** numero dell'ultima domanda fatta: la risposta a una domanda più vecchia non vale più ([Fermo.answerMine]) */
    private var fermoAskN = 0
    /** il canale scelto non si può aprire (tolto dall'elenco, o per adulti fuori dall'Area riservata) ed è uscita la scritta ([tune]): dietro
     *  c'è ancora il canale di prima, che se si ferma va di nuovo riaperto ([Fermo.changing]) */
    private var fermoGone = false
    /** (passo 2) guaio «di una volta sola» (errore del lettore, flusso chiuso) arrivato mentre il canale nuovo si preparava ([Fermo.lateKeep]):
     *  lì non conta. Ma se poi il canale scelto non si apre ed esce la scritta, quello di prima è rimasto fermo lì dietro e nessun
     *  controllo se ne accorge più: lo si rifà in quel momento ([fermoRedo]), come nella 4.1.24. null = niente in sospeso */
    private var fermoLate: (() -> Unit)? = null
    /**
     * 4.1.27 «L'app lo dice» ([Visti]): i blocchi visti dal cliente, tenuti da parte mentre il passaggio all'HLS fatto dall'app è il primo
     * rimedio in gioco, e poi contati per quello che sono: veri («stallsVis»), curati dall'app («stallsOwn»), lasciati a metà
     * («stallsLeft»). Qui dentro anche le attese di «stallsH» tenute da parte intanto. Con «x.fermo» spenta non si tiene mai niente
     */
    private val visti = Visti(stallsHour)
    /** in questo controllo [checkMode] ha contato un secondo di immagine ferma o nera con il lettore che va */
    private var frzTick = false
    /** (passo 4) finiti i rimedi il canale è rimasto com'era, senza riaprirlo ([Fermo.restAsIs]): fotogrammi a video in quel momento
     *  (-1 = non è successo adesso). Serve solo a [Visti.frozen], per il controllo subito dopo: lì il conto del lettore riparte da capo
     *  e non vede che l'immagine è ancora ferma. Il lettore non lo legge mai: quello che fa a video non cambia */
    private var frzHold = -1
    /** la riga «HLS dell'app lasciato» ([Visti.leftRow]) è già partita per questo canale scelto, e l'HLS non è più risultato «risolto»;
     *  [fermoLeave] ha appena deciso che va scritta adesso */
    private var fermoNoTold = false
    private var fermoGoneRow = false
    /** appunto di [FermoMemo] che vale per questo canale ("" = nessuno): si scrive subito ([fermoWrite]); in un caso solo aspetta ([fermoPending]) */
    private var fermoNoted = ""
    /** in questo canale scelto l'indirizzo di partenza ha mostrato la sua prima immagine ([fermoFirstImage]); appunto tenuto da parte perché lui
     *  non aveva mostrato niente e l'altro formato sì: si scrive solo se poi il canale va davvero senza ([Fermo.noteNow], [fermoGood]) */
    private var fermoHomeSeen = false
    private var fermoPending = ""
    /** risposte «occupato» aspettate di fila */
    private var fermoSlotN = 0
    /**
     * 4.1.27 ([HlsNo]): il canale parte in HLS e l'HLS non si apre. [hlsNo] conta le aperture a vuoto; [fermoNoHls] = lo si è lasciato per
     * questo (dal TS i rifiuti del server continuano lo stesso conto: se rifiuta anche lì è la linea); [fermoDead] = il TS poi ha fatto vedere
     * il canale, ed è diventato lui l'indirizzo di partenza ([fermoStay]). Dall'anteprima: perché lì l'HLS si è lasciato ("" = non è successo),
     * che cosa si sa dell'HLS ([HlsNo.tell], [HlsNo.busyAt]) e su quale canale (0 = già usato)
     */
    private val hlsNo = HlsNo()
    private var fermoNoHls = false
    private var fermoDead = false
    private var pvWhy = ""
    private var pvN = 0
    private var pvBusyAt = 0L
    private var pvId = 0L
    /* 4.1.29 «cinque secondi di nero» ([Nero]; il titolare: «se il cliente apre un canale non aspetta 10 secondi, cambia prima il canale… meglio
       4/5 secondi e poi se il canale va bene tiene il nuovo ts o hls»). Vale con i due profili, con «x.vero» e senza profilo; spento con
       «x.fermo» = «off» ([neroOn]). [neroSure] = il «no» alla domanda è sicuro; [neroSlow] = il canale manda un'immagine ogni tanto (radio con
       la copertina); [neroFast] = il cambio che si sta facendo è questo; [neroIdx] = senza profilo, l'ultimo indirizzo aperto (-1 = nessuno) */
    private val nero = Nero()
    private var neroOn = false
    private var neroSure = false
    private var neroSlow = false
    private var neroFast = false
    private var neroIdx = -1
    private val neroR = Runnable { if (!neroTick() && mode == Modo.OFF) checkCap() }
    /** 4.1.29 ([Ricordo]): la firma di questo canale, e la posizione dell'indirizzo da cui si è partiti perché l'ultima volta andava quello (-1 = si
     *  è partiti dal primo, come sempre) */
    private var neroSig = ""
    private var imparato = -1
    /** (4.1.29) quando il server ha rifiutato per la prima volta l'indirizzo imparato, a questa apertura (0 = mai): si aspetta lì, non è il formato
     *  ([Nero.MINE_MS]). [mioVia] = lo si è lasciato per questo, senza dimenticarlo: se il primo indirizzo poi va, non serve più */
    private var mioAt = 0L
    private var mioVia = false
    /** senza profilo: l'ultimo errore diceva che quell'indirizzo non c'è (404, 410…) */
    private var neroNo = false
    /** la domanda «c'è l'HLS?» in viaggio ([fermoAsk]): si chiude appena non serve più */
    private var fermoDom: Domanda? = null
    /** quella domanda era per lo schermo nero, o per un'immagine ferma? */
    private var fermoDomBlack = false
    /** il video dell'indirizzo di partenza, com'era l'ultima volta che il lettore lo ha letto in questo canale scelto (righe e formato; 0 e null =
     *  mai visto): serve alla scala quando torna dall'altro formato, che può non aver mostrato nessun video ([fermoSoftOk]) */
    private var fermoVidH = 0
    private var fermoVidMime: String? = null
    /** episodio di immagine ferma (finisce quando l'immagine va per [Modo.GOOD_SEC] secondi): quante volte si è fermata di fila, scala dei
     *  rimedi (vuota = da fare) e gradini già provati; fino a quando si riposa (0 = in questo episodio non si è ancora riposato). Per
     *  questo canale scelto il primo giro di scala è già finito: le righe dei gradini al pannello sono già partite, non si ripetono */
    private var fermoHits = 0
    private var fermoSteps: List<String> = emptyList()
    private var fermoDone = 0
    private var fermoRestUntil = 0L
    private var fermoRowsDone = false
    /** rimedio in prova ("" = nessuno, [Fermo.SAME] = la riapertura di controllo); lettura del TS o decodifica che qui è servita, e resta */
    private var fermoTry = ""
    private var fermoCure = ""
    /** secondi di visione (non di orologio: pausa e attese di rete non contano) con la decodifica software in prova, da questa apertura */
    private var fermoSoftSec = 0
    /** il motivo dell'immagine ferma che ha fatto partire i rimedi; la riga «non risolto» di questo canale scelto è già partita */
    private var fermoWhy = ""
    private var fermoTold = false
    /** posizione dell'indirizzo che il lettore sta leggendo davvero (un rimedio tolto sposta subito [urlIdx]) */
    private var fermoOpenIdx = 0
    /** prove per la causa: fotogrammi già mostrati all'apertura (-1 = da leggere), contatori del decoder un secondo fa e quando l'immagine
     *  si è fermata, fotogrammi di questa apertura all'ultimo controllo */
    private var fermoN0 = -1
    private var modeQ = 0
    private var modeD = 0
    private var frzQ0 = 0
    private var frzD0 = 0
    /** in quanti dei secondi fermi in corso il decoder ha buttato fotogrammi ([Fermo.dropSec]) */
    private var frzDrops = 0
    private var fermoFrames = 0
    /** secondi con il video riconosciuto e i dati che arrivano ma senza immagine, con la lettura semplice in prova ([Fermo.blindSec]); byte
     *  arrivati al lettore all'ultimo controllo ([FilmMeter]) */
    private var fermoBlind = 0
    private var fermoBytes = 0L
    /** contatori del decoder all'inizio dei secondi buoni in corso: dicono se l'immagine tornata è fluida ([Fermo.healthy]) */
    private var goodN0 = 0
    private var goodD0 = 0
    private var goodAt = 0L
    /** canale che manda un'immagine ogni tanto ([Fermo.lean], [Fermo.slow]): quante volte si è visto; byte all'apertura; quando il video è
     *  partito, con i byte e il punto di quel momento */
    private var fermoTicks = 0
    private var fermoBytes0 = 0L
    private var fermoPlayAt = 0L
    private var fermoPlayB = 0L
    private var fermoPlayPos = 0L

    /** una volta al secondo: si guarda e basta; si riapre solo dopo un'attesa lunga */
    private fun checkMode() {
        frzTick = false
        val hold = frzHold; frzHold = -1 // vale per un controllo solo, anche se si esce subito
        val p = player ?: return
        // 4.1.27: l'HLS messo dall'app sta ricevendo dati (anche in pausa): per il fornitore la linea è in uso ([Fermo.slotHold])
        if (fermoAway && fmt == "hls" && !modeWait && p.playbackState != Player.STATE_IDLE && FilmMeter.bytes.get() > fermoBytes0) FermoFmt.hlsAt = mono()
        if (blocked || kicked || gaveUp || modeWait || startAt == 0L || !p.playWhenReady) { modeFrozen = 0; modeGood = 0; fermoBlind = 0; fermoFmt.rest(); return }
        if (p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_ENDED) return
        val now = mono()
        val c = p.videoDecoderCounters
        c?.ensureUpdated()
        val n = c?.renderedOutputBufferCount ?: 0
        val pos = p.currentPosition
        val fps = p.videoFormat?.frameRate ?: 0f
        val still = fps > 0f && fps <= 5f // immagini fisse
        val radio = p.playbackState == Player.STATE_READY && hasVideoTrack() == false
        val moving = p.isPlaying && pos != modePos && (n != modeN || still || radio)
        val arrived = FilmMeter.bytes.get()
        if (fermo) {
            if (modeN >= 0 && n > modeN && Fermo.tick(modeFrozen, n - modeN)) fermoTicks++ // 4.1.27: radio con la copertina, che cambia ogni qualche secondo
            if (moving) fermoMoveSec++
            if (fermoPlayAt == 0L && p.isPlaying) { fermoPlayAt = now; fermoPlayB = arrived; fermoPlayPos = pos }
            if (fermoOpenIdx == fermoStartIdx) p.videoFormat?.let { fermoVidH = it.height; fermoVidMime = it.sampleMimeType }
        }
        modeFrozen = if (p.isPlaying && pos != modePos && n == modeN && !still && !radio) modeFrozen + 1 else 0
        // «l'app lo dice»: è il conto che porta al passaggio all'HLS ([Visti.tick]). (passo 4) Più il controllo subito dopo «il canale
        // continua a fermarsi», quando il lettore non è stato riaperto: il conto lì riparte da capo, ma l'immagine è ancora ferma ([Visti.frozen])
        frzTick = Visti.frozen(modeFrozen, hold, p.isPlaying, pos != modePos, n, still || radio)
        // 4.1.26, prove per la causa ([Fermo.proof]): dati dati al decoder e fotogrammi buttati, da quando l'immagine si è fermata
        val q = c?.queuedInputBufferCount ?: 0
        val dr = c?.droppedBufferCount ?: 0
        if (fermoN0 < 0) fermoN0 = if (loan != null) n else 0 // il lettore dell'anteprima ha già mostrato i suoi fotogrammi
        // (28 dicembre) in quanti secondi fermi il decoder ha buttato fotogrammi ([Fermo.dropSec]); si conta prima di segnare [modeD]
        frzDrops = Fermo.dropSec(frzDrops, modeFrozen, dr > modeD)
        if (modeFrozen == 1) { frzQ0 = modeQ; frzD0 = modeD }
        modeQ = q; modeD = dr
        if (radio && p.isPlaying) modeShown = true
        modeN = n; modePos = pos
        if (moving) {
            if (modeGood == 0) { goodN0 = n; goodD0 = dr; goodAt = now }
            if (++modeGood >= Modo.GOOD_SEC) {
                modePlayed = true; modeFails = 0; modeMine = 0; modeDry = 0; refuseN = 0; ritorno.good(row?.l("_id") ?: 0L)
                if (fermo) { fermoPlayed.add(fmt); if (fmt == "hls") { hlsNo.good(); fermoNoHls = false }; fermoFmt.good(fermoMoveSec, fermoAway); fermoSlotN = 0 }
                // 4.1.26: l'immagine va davvero: l'episodio è finito ([fermoGood]); se la decodifica software in prova va a scatti si è già riaperto
                if (fermo && !still && !radio && fermoGood(n - goodN0, dr - goodD0, now - goodAt, fps)) return
                neroGood()
            }
        } else modeGood = 0
        // 4.1.27: l'HLS messo dopo pochi secondi ([fermoAsk]) ha [Fermo.tryMs] per far vedere qualcosa (e i 10 secondi di sempre se resta fermo ai
        // primi fotogrammi: può partire piano anche lui); poi si torna all'indirizzo di partenza. Messo dalla scala ha i tempi di sempre
        val quick = fermoAway && fermoFmt.trial && fermoAnswer == Fermo.YES && fermoSteps.isEmpty()
        // 4.1.29 ([Nero]): messo perché il canale era ancora nero ha gli stessi 10 (più la scorta) se non arriva niente, quelli di sempre se i pezzi arrivano
        val wait = if (fermoAway && nero.quick) nero.waitMs(now, fmt == "hls", neroStart(), Modo.waitMs(fmt)) else if (quick) minOf(Modo.waitMs(fmt), Fermo.tryMs(modeStartMs())) else Modo.waitMs(fmt)
        val got = p.bufferedPosition
        if (got != modeBuf || modeBufAt == 0L) { modeBuf = got; modeBufAt = now }
        val stuck = if (p.playbackState == Player.STATE_BUFFERING && bufferingSince > 0L) now - bufferingSince else 0L
        // 4.1.26: la prima immagine ferma di un episodio aspetta i 10 secondi di sempre; se si ferma di nuovo ci si accorge dopo [Fermo.SEC].
        // La riapertura di controllo si giudica ancora con i 10 finché è ai primi fotogrammi: un canale che parte lontano dal suo primo
        // fotogramma intero resta fermo anche 7-9 secondi a ogni apertura, e non è fermo
        val start = Fermo.atStart((n - fermoN0).coerceAtLeast(0))
        // (28 dicembre) il decoder è vivo e in ritardo solo se butta fotogrammi di continuo ([Fermo.dropping]): uno perso mentre l'immagine si
        // ferma non conta più. Prima bastava quello ([dr] sopra [frzD0]) per dare al canale i 10 secondi, senza domanda e senza cambio
        val dropping = Fermo.dropping(frzDrops)
        // 4.1.27: fotogrammi al secondo non noti e un'immagine ogni tanto = radio con la copertina, non un'immagine ferma: sempre 10 secondi
        val slow = fermo && fps <= 0f && (Fermo.slow(fermoTicks) || fermoLean(p, now, arrived, Fermo.few(q - frzQ0)))
        neroSlow = slow
        // 4.1.27 (il titolare, 22 dicembre: «10 secondi sono tanti, il cliente cambia prima»): canale appena aperto, con la prima immagine che si
        // vede ed è ferma ([Fermo.first]): si chiede se l'altro formato c'è ([fermoAsk]), e se c'è si cambia subito. Se no il canale ha i suoi
        // 10 secondi: può partire da solo. Senza la prima immagine (schermo nero) c'è la sua regola, dal 29 dicembre: [neroTick]. Con il
        // lettore dell'anteprima contano anche i fotogrammi mostrati lì: un'anteprima che andava già non è un canale appena aperto
        val first = fermo && Fermo.first(chanShown, if (loan != null) n else (n - fermoN0).coerceAtLeast(0))
        val fresh = first && !fermoAway && fermoHits == 0 && fermoRestUntil == 0L && !modePlayed && !dropping && !slow
        // (ritocchi) mentre il canale nuovo si prepara ([Fermo.changing]) il lettore mostra ancora quello di prima: niente domanda sul suo HLS e
        // niente cambio di formato. La domanda partiva già con il numero del canale nuovo, e una risposta lenta poteva passare per la sua
        val changing = Fermo.changing(diaWait, fermoGone)
        if (Fermo.askNow(fresh, modeFrozen, changing)) fermoAsk()
        fermoEarly = Fermo.earlyNow(fresh, modeFrozen, fermoAnswer, changing)
        // l'HLS messo dopo pochi secondi non ha ancora mostrato niente e i secondi che al TS restavano sono passati ([FermoFmt.late]): a un canale che
        // sarebbe partito da solo il cambio non ha fatto guadagnare niente. Si scrive subito: per un giorno su questo canale il TS ha i suoi 10 secondi
        // (seconda revisione) non si aspettano più tutti quei secondi per scriverlo: chi guarda il canale per 9-11 secondi se ne andava prima, e
        // rifaceva lo stesso cambio a ogni apertura. Dopo 4 secondi dal cambio, se l'HLS non si muove ancora, l'appunto si scrive già
        // ([FermoFmt.unsure]); se poi si muove in tempo si toglie ([FermoFmt.prompt]); se non si muove resta ([FermoFmt.late]). Tutto in [FermoFmt.note]
        if (fermoAway) when (fermoFmt.note(now, fermoMoveSec, modeStartMs(), fermoNoted.isNotEmpty())) {
            FermoFmt.WRITE -> fermoWrite(Fermo.note(fmt == "hls", proven = false)) // a 4 secondi dal cambio: non si sa ancora
            FermoFmt.STAYS -> fermoWrite(Fermo.late(fmt == "hls")) // (passo 5) a 7 secondi si sa: «oggi qui l'HLS dell'app non ce l'ha fatta»
            FermoFmt.DROP -> { FermoMemo.forget(fermoKey()); fermoNoted = "" }
        }
        // e se, già partito, si ferma per qualche secondo (rotellina o immagine ferma) si segna: alla terza volta si torna al TS ([FermoFmt.spin])
        // (seconda revisione) e contano anche le fermate più corte, quelle che passano da sole: tre da 2 secondi o più in un minuto e si torna
        // al TS ([FermoFmt.hop]). Prima sotto i 4 secondi non contavano mai, e con un HLS che ne fa tante ci si restava a ogni apertura.
        // I secondi li conta [FermoFmt.watch]; mentre il canale nuovo si prepara ([changing]) non si segna niente: il guaio è di quello di prima
        val stop = if (fermoAway) fermoFmt.watch(now, moving, fermoMoveSec, p.isPlaying, slow, off = changing) else { fermoFmt.rest(); FermoFmt.STAY }
        // 4.1.29: l'HLS messo perché il canale era nero ha l'audio e nemmeno lui l'immagine: un HLS comincia da un fotogramma intero, 6 secondi bastano
        val sec = if (!fermo) Modo.FREEZE_SEC else if (fermoEarly) modeFrozen else if (fermoAway && nero.quick && fmt == "hls" && !chanShown) Fermo.SEC
            else Fermo.sec(Fermo.again(fermoHits > 0 || fermoRestUntil != 0L, modeShown, start, fermoTry == Fermo.SAME || fermoAway), dropping, slow)
        // 4.1.26: lettura semplice messa dall'app: il video è stato riconosciuto ma non arriva nessuna immagine. Certi canali hanno bisogno della lettura speciale per partire: tocca alla scala, che la rimette.
        // Si contano solo i secondi in cui i dati arrivano: un server che tace non c'entra con la lettura (il lettore dell'anteprima non li conta: lì vale il tempo)
        val fed = loan != null || arrived > fermoBytes
        fermoBytes = arrived
        val blind = fermo && tsPlain == true && fmt == "ts" && !chanShown && p.playbackState == Player.STATE_BUFFERING && hasVideoTrack() == true
        fermoBlind = if (!blind) 0 else if (fed) fermoBlind + 1 else fermoBlind
        if (fermo && p.isPlaying && fermoTry == Fermo.SOFT) fermoSoftSec++
        when {
            stop != FermoFmt.STAY -> {
                fermoFrames = (n - fermoN0).coerceAtLeast(0)
                modeFail(if (fermoFmt.stopFrozen) "freeze" else "stall", Fermo.stopWhy(fermoFmt.stopFrozen, fermoFmt.stopSec, hops = stop == FermoFmt.HOP) + fermoProof(q, dr))
            }
            // 4.1.27: con [fermo] conta se è andato questo formato: un TS lento non si giudica prima perché l'HLS andava
            Modo.dead(fmt, firstReady || (if (fermo) fmt in fermoPlayed else modePlayed), stuck, now - modeBufAt) -> modeFail("stall", "il server non manda più dati da ${Modo.DEAD_MS / 1000} s")
            // con [fermo]: non mentre la scala riposa ([Fermo.REST_MS]) e non se l'immagine ferma è del canale di prima (quello nuovo si sta aprendo)
            modeFrozen >= sec -> {
                if (!fermo) modeFail("freeze", if (chanShown) "immagine ferma da $sec s" else "video nero da $sec s")
                else if (!Fermo.resting(now, fermoRestUntil) && !changing) {
                    fermoFrames = (n - fermoN0).coerceAtLeast(0)
                    modeFail("freeze", (if (chanShown) "immagine ferma da $sec s" else "video nero da $sec s") + fermoProof(q, dr))
                }
            }
            fermoBlind > 0 && fermoBlind >= Fermo.blindSec(modeStartMs()) && !Fermo.resting(now, fermoRestUntil) -> {
                val t = fermoBlind; fermoBlind = 0; fermoFrames = 0; frzQ0 = q; frzD0 = dr
                modeFail("freeze", "video nero da $t s" + fermoProof(q, dr)) // le prove dicono già «semplice»
            }
            // la decodifica software in prova non è arrivata a un'immagine fluida nel suo tempo di visione (un fotogramma ogni tanto non
            // ferma i conti qui sopra): non è un rimedio, si toglie
            fermo && fermoTry == Fermo.SOFT && fermoSoftSec >= Fermo.SOFT_MS / 1000 && modeGood < Modo.GOOD_SEC -> {
                fermoFrames = (n - fermoN0).coerceAtLeast(0); frzQ0 = q; frzD0 = dr
                modeFail("freeze", "immagine ferma: a scatti da $fermoSoftSec s" + fermoProof(q, dr)) // le prove dicono già «sw»
            }
            p.playbackState == Player.STATE_BUFFERING && bufferingSince > 0L && now - bufferingSince >= wait ->
                modeFail("stall", (if (firstReady) "fermo da " else "non parte in ") + "${wait / 1000} s" + (if (fermoAway && nero.quick && fmt == "hls") " · fotogrammi 0" else "")) // 4.1.29: il pannello l'HLS lo riconosceva dai 15 secondi
        }
    }

    /** 4.1.26: scorta chiesta prima di partire con il profilo in uso (la stessa di [checkDrainStart]) */
    private fun modeStartMs(): Int = (if (Modo.ownBuf(mode, Remote.player("p.buffer", "mt"), Remote.startSec())) Modo.buf(mode, App.tiny) else Players.buf(true, playerCls)).start

    /** 4.1.27: questa apertura riceve troppo poco per essere una TV ([Fermo.lean])? Per il TS conta l'orologio, da quando il video è partito;
     *  l'HLS arriva a pezzi, e conta quanti secondi di video ci sono dentro (con il lettore dell'anteprima i pezzi di prima non si sanno: no) */
    private fun fermoLean(p: ExoPlayer, now: Long, arrived: Long, few: Boolean): Boolean = when {
        fermoPlayAt == 0L -> false
        fmt == "hls" -> loan == null && Fermo.lean(arrived - fermoBytes0, p.bufferedPosition - fermoPlayPos, arrived - fermoBytes0, few)
        else -> Fermo.lean(arrived - fermoPlayB, now - fermoPlayAt, arrived - fermoBytes0, few)
    }

    /** 4.1.26: coda del motivo di un'immagine ferma, con i contatori del decoder ([Fermo.proof]). [q], [dr] = dati al decoder e fotogrammi buttati adesso */
    private fun fermoProof(q: Int, dr: Int): String {
        val j = Solid.joins
        val ago = if (j > 0 && Solid.joinAt > 0L) ((System.nanoTime() / 1_000_000L - Solid.joinAt) / 1000L).toInt() else -1
        return Fermo.proof(fermoFrames, (q - frzQ0).coerceAtLeast(0), (dr - frzD0).coerceAtLeast(0), j, ago,
            if (fmt == "ts") Fermo.plain(playerPlain, Line.device()) else null, if (decoderName.isEmpty()) null else swDecoder())
    }

    /** il canale è fermo o ha dato errore: si riapre, con le attese del profilo. Il messaggio solo se il video non è mai partito.
     *  4.1.24: la regola è in [Riapri] (la stessa del riquadro dell'anteprima). Con «x.vero»: stesso indirizzo, per un guaio di rete
     *  ([net]) non ci si ferma mai, e il messaggio finale c'è solo se il server rifiuta di continuo ([refused]: 401, 403) */
    private fun modeFail(kind: String, why: String, net: Boolean = kind != "freeze", refused: Boolean = false, busy: Boolean = false, http: Int = 0, code: Int = 0, black: Boolean = false) {
        if (blocked || kicked || gaveUp || modeWait || isFinishing) return
        if (kind != "error" && (occupata.scritta || neroTries())) lineOver() // 4.1.29: collegati, ma senza dati: non è più la linea occupata
        // 4.1.27 (seconda revisione): il cliente ha già scelto un altro canale e quello nuovo si sta preparando ([tune]): il guaio è del canale di
        // prima. Non si conta e non fa riaprire niente: la riapertura messa in programma qui arrivava dopo l'apertura del canale nuovo, e lo
        // apriva una seconda volta. Con «x.fermo» spenta resta com'era nella 4.1.24.
        // (ritocchi) non se il canale nuovo non si può aprire ed è uscita la scritta ([fermoGone]): lì non si prepara più niente, e il canale di
        // prima, rimasto dietro la scritta, si riapre come nella 4.1.24. Prima restava fermo
        // (passo 2) un errore del lettore o un flusso chiuso arrivano una volta sola: si tengono da parte, per il caso in cui il canale scelto
        // poi non si apra ([fermoRedo]). Immagine ferma e dati che non arrivano no: li ritrova il controllo dopo
        if (fermo && Fermo.changing(diaWait, fermoGone)) { if (Fermo.lateKeep(kind)) fermoLate = { modeFail(kind, why, net, refused, busy, http, code) }; return }
        if (drainBack(why, quiet = kind != "error")) return // 4.1.23: la versione leggera non va (errore, muta, nera, ferma): si torna a quella che andava
        val now = mono()
        if (busy || refused) nero.again() // 4.1.29: linea occupata o rifiutata: non è il formato, i secondi di nero ripartono
        // 4.1.27 ([HlsNo]): il TS messo al posto di un HLS che non si apre ha fatto vedere il canale: da qui è lui l'indirizzo di partenza
        // (anche una radio, che di immagini non ne ha; e anche un TS che va ma con il video nero: lì servono i rimedi, non un HLS che non c'è)
        if (fermoNoHls && fermoAway && (chanShown || kind == "freeze" || fermoMoveSec >= FermoFmt.SEEN_SEC)) { if (kind == "freeze" || !net) fermoTry = ""; fermoStay() }
        // e se il server rifiuta anche lì (401, 403) non è il formato, è la linea: il conto dei rifiuti va avanti, con il messaggio di sempre
        // Il conto comincia anche dal TS (l'HLS può aver detto 404), ma non finché può essere l'HLS muto appena chiuso a tenere la linea
        val same = fermo && fermoNoHls && refused && (refuseN > 0 || (fermoAway && !Fermo.slotHold(now, fermoMuteAt)))
        // 4.1.27: questo guaio l'ha dato l'altro formato, messo dall'app: non conta per il messaggio finale
        val away = fermoAway
        // 4.1.27: linee con un solo collegamento: sull'indirizzo di partenza «occupato» può essere ancora l'HLS (o l'apertura) appena lasciato
        // dall'app, anche sul canale di prima. Si aspetta e si richiede lo stesso indirizzo, con delle pause, senza contare il tentativo
        // Lo stesso se il collegamento cade subito dopo la domanda sull'HLS ([fermoAsk]): certi server per far posto chiudono quello di prima
        val cut = fermo && !away && kind == "error" && net && !busy && http == 0 && Fermo.cut(now, fermoAskAt)
        // appena aperto e l'HLS c'è: si passa a quello, perché l'immagine è ferma o perché la domanda ha fatto cadere il TS. Non se intanto il
        // TS era partito da solo ([moved]): lì la domanda non serviva e gli ha solo fatto chiudere il collegamento, e si richiede il TS (più
        // sotto, [slot]). Su un server che per rispondere chiude il TS la domanda costa una riapertura: lo si scrive subito, e per un giorno
        // su questo canale non si chiede più (il TS ha i suoi 10 secondi, poi la scala)
        val moved = fermoMoveSec >= FermoFmt.MOVE_SEC
        val early = (fermoEarly && kind == "freeze") || (cut && modeShown && !moved && !modePlayed && fermoFmt.left == 0 && fermoAnswer == Fermo.YES); fermoEarly = false
        // 4.1.29 ([Nero]): il canale non si è ancora visto e si passa all'altro formato adesso: perché è nero da 5 secondi ([black]), perché la
        // domanda ha fatto cadere il TS e l'HLS c'è, o perché il server ha detto che questo formato non c'è (404, 410…): lì aspettare non serve.
        // Prima con «x.vero» e con «Come MaxPlayer» un TS da 404 si richiedeva per sempre. Dall'HLS di partenza ci pensa [HlsNo], più sotto; con «Come
        // MirkoTeam» senza «x.vero» gira già da solo a ogni errore, e contando i suoi tentativi ([Modo.nextIdx])
        val turns = !vero && mode == Modo.MIRKO && imparato != urlIdx
        // si è partiti dal formato imparato ([Ricordo]) e il server rifiuta: è la linea, si aspetta qui senza contare i tentativi ([Nero.MINE_MS])
        val mine = fermo && neroMine() && !away && !modeShown
        val shut = mine && (busy || refused)
        if (shut && mioAt == 0L) mioAt = now
        val waitMine = shut && now - mioAt < Nero.MINE_MS
        val go = neroOn && fermo && !away && !modeShown && fermoOther() >= 0 && fermoFmt.backOk(now) && !(fermoDead && fermoOtherHls()) &&
            (black || (cut && fermoFmt.left == 0 && fermoAnswer == Fermo.YES) ||
                (kind == "error" && !busy && !refused && !turns && !hlsHome() && fermoAnswer != Fermo.NO && Nero.sureNo(code, http)))
        if (Fermo.cutNote(cut, fermoAnswer, fermoNoted)) fermoWrite(Fermo.note(hls = true, proven = false))
        val hold = fermo && !away && !early && !go && !same && (cut || waitMine || (busy && Fermo.slotHold(now, FermoFmt.hlsAt)))
        // 4.1.27 ([HlsNo]): l'HLS di partenza, che su questo canale non è mai andato, non si apre: si passa al TS? Si guarda prima di
        // aspettare la linea ([hold]): un secondo 403 di fila, o 5 secondi di «occupato», bastano anche se l'app ha appena lasciato un altro
        // formato, magari sul canale di prima. Se no si aspettava fino a 40 secondi un canale che in TS va; e se la linea è occupata davvero
        // lo dice anche il TS, e lì si aspetta
        val noHls = kind == "error" && !waitMine && hlsHome() && hlsNo.fail(code, http, now) && neroBack(now)
        val slot = hold && !noHls
        // il formato imparato oggi non va, o il server insiste a rifiutarlo: si riparte dal primo indirizzo, come un canale appena scelto
        if (mine && !waitMine && (shut || go || noHls)) { neroRestart(kind, why, line = shut, refused = refused, no = fmt == "hls" && Nero.sureNo(code, http)); return }
        // 4.1.26 ([Fermo]): il rimedio in prova che non è servito si toglie subito ([fermoFailed]); [broke] = si era a metà della scala, tocca al
        // gradino dopo. [left] = si è lasciato l'altro formato; [turn] = quello di partenza va peggio del formato lasciato, si torna a quello
        val quick = away && nero.quick
        val broke = fermo && fermoFailed(kind, net, busy, http)
        val left = away && !fermoAway
        // 4.1.27 «l'app lo dice»: l'app lascia l'HLS che aveva messo lei per un'immagine ferma ([fermoLeave]): lo dice in una riga, l'unico
        // «no» che dà sul suo HLS. Una volta per canale scelto, finché il verdetto non cambia ([Visti.leftDue]). Dopo il cambio fatto a pochi
        // secondi prende il posto della riga «riaperto lo stesso canale» (più sotto); dopo un gradino della scala è una riga in più, prima di
        // quella del gradino dopo
        val goneRow = fermoGoneRow; fermoGoneRow = false
        if (goneRow) event(kind, "riaperto lo stesso canale (${Modo.label(mode)})", "applicato", Visti.leftRow(fermoWhy, why))
        val turn = fermo && !away && !slot && fermoOther() >= 0 && fermoFmt.goBack(now)
        val ladder = fermo && !fermoAway && !turn && !early && (broke || (kind == "freeze" && !left))
        // nelle righe del pannello resta in testa il motivo dell'immagine ferma che ha fatto partire la scala, poi quello di adesso
        val cause = if (early && kind != "freeze") "immagine ferma da ${Fermo.ASK_SEC} s · poi: $why"
            else if (ladder && kind != "freeze" && fermoWhy.isNotEmpty()) fermoWhy.substringBefore(" · ") + " · poi: $why" else why
        // si aspetta la linea «occupata» (qui, o sull'altro formato): nessun tentativo in più
        val held = slot || (busy && away && !left)
        modeDry = Fermo.dry(modeDry, fermoMoveSec, held)
        // l'indirizzo di partenza ha i tentativi suoi (una volta per canale scelto: se nessuno dei due va, il conto non ricomincia ogni volta)
        if (left && fermoFmt.left <= 1) { modeFails = 0; if (!same) refuseN = 0 }
        if (!held) modeFails++
        // per «Canale non disponibile» contano solo i guai dell'indirizzo di partenza, e «occupato» solo se insiste ([FermoFmt.homeShut])
        // (29 dicembre) il cambio fatto in fretta, se non è servito, conta come un tentativo: la scritta non deve uscire dopo di prima
        if (!fermo || (quick && left && !busy) || !(away || slot || (busy && !fermoFmt.homeShut(now)))) modeMine++
        val onScreen = modeN // (passo 4) fotogrammi a video adesso, prima di azzerare il conto: serve se il canale resta com'è, più sotto
        modeFrozen = 0; modeGood = 0; modeN = -1
        // «l'app lo dice»: l'attesa si conta come sempre; mentre il tentativo dell'app è in corso si tiene da parte ([Visti.trouble])
        visti.trouble(mono(), kind != "error"); if (kind != "error") lastStallAt = mono()
        // un 404 o il silenzio dell'HLS di partenza non dicono niente della linea: i rifiuti presi dal TS restano contati
        val keepRef = fermoNoHls && !busy && hlsHome()
        if (!away || same) { if (refused && (!slot || waitMine)) { if (refuseN++ == 0) refuseAt = now; refuseWhy = why } else if (!keepRef) refuseN = 0 } else if (fermoNoHls) refuseN = 0
        val refN = if ((away && !same) || turn) 0 else refuseN
        // 4.1.26: un canale già visto non si ferma più con il messaggio ([Riapri.next], «shown»)
        val shown = fermo && modeShown
        var wait = Riapri.next(mode, vero, modePlayed, modeFails, net, now - startAt, refN, now - refuseAt, shown, mine = if (away || turn || slot) 0 else modeMine)
        val stopDue = wait == Riapri.STOP || (!early && !go && neroDue(now))
        if (stopDue) {
            if (vero && Vero.refusedForGood(refN, now - refuseAt)) { capStop("il server rifiuta di continuo · $refuseWhy", Vero.MSG_REFUSED); return }
            // 4.1.26: canale mai visto con l'immagine nera: prima del messaggio si finiscono i rimedi veri (compreso VLC), poi come prima.
            // 4.1.27: e mai mentre si passa all'HLS che il server ha appena detto di avere ([Fermo.stopNow])
            if (Fermo.stopNow(early, ladder, fermoMore())) { capStop("non parte dopo ${Modo.TRIES} tentativi · $why"); return }
            wait = Riapri.next(mode, vero, modePlayed, modeFails, net, now - startAt, shown = true)
        }
        // con «x.vero» qui la 4.1.23 si sarebbe fermata con «Canale non disponibile» e la riga «non risolto», da cui parte il controllo
        // dell'operatore (IspProbe: «è la rete del cliente che non arriva al server?», avviso solo al titolare). Ora non ci si ferma, e senza
        // questa riga quel controllo sulla TV in diretta non partiva più: parte lo stesso, in silenzio, senza righe in più al pannello
        if (vero && net && !held && !modePlayed && modeFails == Modo.TRIES) IspProbe.check(curUrl(), "non parte dopo ${Modo.TRIES} tentativi · $why", eventTitle(), eventId(), "live")
        val was = urlIdx
        diario.reopened(why)
        if (kind != "error" && modeLighter(why)) return
        // 4.1.26: il gradino della scala ([fermoStep]): il primo è la riapertura di prima, i successivi cambiano una cosa; null = finiti.
        // 4.1.27: appena aperto, con l'altro formato che c'è ([fermoAsk]), si passa subito a quello
        neroFast = go
        val rung = if (early) { fermoHits++; fermoGo(cause, early = true); Fermo.FMT } else if (ladder) fermoStep(cause) else null
        neroFast = false
        if (rung == Fermo.VLC) return // canale mai visto passato a VLC: da qui tocca a lui ([freezeToVlc])
        var rested = false
        if (ladder && rung == null) {
            // rimedi finiti e l'immagine non è tornata. Canale mai visto, al momento in cui prima usciva il messaggio: adesso esce
            if (stopDue) { capStop("non parte dopo ${Modo.TRIES} tentativi · $why"); return }
            // canale già visto: il giro ricomincia da capo, ma prima si riposa. Per un minuto un'altra immagine ferma non fa riaprire
            // niente, il canale resta com'è, con il suo audio. Mai «Canale non disponibile»
            if (modeShown) {
                rested = true
                fermoLadder(); fermoRowsDone = true
                tsPlain = null; soft = false; fermoCure = "" // tutto com'è di serie
                fermoRestUntil = now + Fermo.REST_MS
                fermoTell(kind, cause, net, rest = true)
                modeFails = 0; modeMine = 0; modeDry = 0 // il conto riparte con il giro nuovo (la riga «non risolto» è già partita, una sola)
                notice(Fermo.REST_NOTE, 6_000)
                // se il lettore è già com'è di serie e sta andando non si tocca; altrimenti (c'era un rimedio da togliere, o è fermo) si riapre
                // una volta qui sotto, in silenzio per il pannello, e poi si riposa sull'indirizzo di partenza, che intanto può mettersi ad andare
                if (Fermo.restAsIs(kind == "freeze", fermoOpenIdx == urlIdx, builtRight(), player?.isPlaying == true)) { frzHold = onScreen; return }
            }
        }
        // con «x.vero» il formato non è un rimedio: stesso indirizzo. Senza, il profilo gira l'indirizzo dopo un errore come sempre: non mentre un
        // rimedio è in prova o la linea si sta liberando, e non dall'altro formato, da cui si esce solo con [FermoFmt]. Da lì si riparte
        // (29 dicembre) e non gira se si sta già cambiando ([go]), né quando quello di partenza non era partito e l'altro sì: niente avanti e indietro
        if (!vero && rung == null && !rested && !away && !turn && !slot && !go && imparato != urlIdx && !fermoTrying()) {
            val since = fermoFmt.busyFrom()
            urlIdx = Modo.nextIdx(mode, kind == "error", urlIdx, urls.size, modeFails)
            // (passo 2) qui il numero della domanda non si tocca più: con [fermoAnswer] tornato a «nessuna» una risposta in viaggio non vale già
            // ([Fermo.answerMine] vuole che si stia ancora aspettando), e una domanda nuova prende comunque un numero nuovo ([fermoAsk])
            if (urlIdx != was) { fermoStartIdx = urlIdx; fermoFmt.open(); fermoAnswer = Fermo.NONE; fermoVidH = 0; fermoVidMime = null; fermoHomeSeen = false; fermoPending = ""; if (!modeShown) nero.turn(now, no = kind == "error" && Nero.sureNo(code, http)) }
            if (busy && urlIdx != was) fermoFmt.busyKeep(since)
        }
        // 4.1.26 (il titolare: «se cerca ts e non va passa a hls, e se poi hls non va passa al ts»): anche con «x.vero» e con «Come MaxPlayer»
        // un canale che non parte prova l'altro formato ([Fermo.flip]). Non per un server che rifiuta o è occupato: lì cambiare non serve.
        // 4.1.27: a un formato già lasciato si torna solo se quello di partenza va peggio, o dopo una pausa ([FermoFmt]): niente avanti e indietro
        if (fermo && rung == null && !rested && !away && !slot && urlIdx == was && fermoOther() >= 0 &&
            (turn || noHls || go || (!refused && !busy && !(fermoDead && fermoOtherHls()) && fermoFmt.backOk(now) && Fermo.flip(fmt in fermoPlayed, kind == "stall", net, modeFails, fermoCalm() && !hlsHome())))) {
            // (29 dicembre) e per l'HLS di partenza che non si apre basta meno ([HlsNo]): un 404 è un errore di rete, e da lì non si usciva mai
            val dark = hlsHome() && !fermoHomeSeen
            // le attese della linea occupata non sono tentativi falliti: il TS comincia con le pause e le righe che ha dopo un 403
            if ((noHls || go) && fermoFmt.left == 0) modeFails = minOf(modeFails, 2)
            fermoLadder()
            fermoGo("", fast = go || noHls, busy = noHls && busy && !refused, no = kind == "error" && Nero.sureNo(code, http))
            if (turn) fermoTry = "" // ci si era già stati: niente riga «risolto» un'altra volta
            if (dark) { fermoNoHls = true; if (kind == "stall") fermoMuteAt = now }
        }
        // 4.1.38, lista ridotta: le altre copie di questo canale il cliente non le vede, quindi non può sceglierle lui. Se quella scelta non è mai
        // partita ci si passa da soli, quando l'altro formato non ha più niente da dire ([Unite.due]). Linea rifiutata o occupata e canale già visto: come prima
        if (rung == null && !rested && !held && !turn && !go && !busy && !refused && urlIdx == was && !modePlayed && !modeShown && kind != "freeze" && Unite.now() &&
            !(hlsHome() && fermoOther() >= 0 && fermoFmt.left == 0) && Unite.due(modeFails, http) && modeCopy(kind, why)) return
        // al pannello le prime riaperture di fila, non una riga ogni due secondi (4.1.26: i gradini della scala solo nel primo giro, con le prove)
        if (rung != null) { if (!fermoRowsDone) event(kind, Fermo.label(fermoTry) + " (${Modo.label(mode)})", "applicato", cause) }
        else if (!(goneRow && !ladder) && !rested && (if (held) fermoSlotN == 0 else modeFails <= 3)) event(kind, (if (urlIdx != was) "riaperto con l'altro formato" else "riaperto lo stesso canale") + " (${Modo.label(mode)})", "applicato", cause)
        if (rung == null) fermoTell(kind, cause, net) // con un gradino appena messo in prova è presto per dire «non risolto»
        bufferingSince = 0L
        modeWait = true
        showSpin()
        // il gradino vuole un lettore fatto in un altro modo (lettura del TS, decodifica): si rifà adesso, così il collegamento di prima si
        // chiude. Altrimenti, 4.1.26, riaprendo da soli lo stesso canale resta a video l'ultima immagine e non il nero (per un canale nuovo
        // ci pensa [tune]). Con il lettore rifatto no: decoder nuovo su un'immagine tenuta ferma è quello che bloccava le chiavette
        val rebuild = !builtRight()
        if (fermo && !rebuild) pv.setKeepContentOnPlayerReset(true)
        if (rebuild) rebuildPlayer() else try { player?.stop() } catch (_: Exception) {}
        Filo.presto()
        if (vero && Vero.note(if (held) fermoSlotN + 1 else modeFails)) notice(Vero.NOTE, 4_500) // riga piccola, senza OK: il cliente sa che l'app sta riprovando
        App.main.removeCallbacks(retryR)
        // dopo un'immagine ferma mai prima di [Fermo.MIN_WAIT_MS]; un gradino della scala riparte presto, il resto con le attese del profilo,
        // più lunghe se il canale già visto continua a dare un guaio per cui prima ci si sarebbe fermati ([Fermo.waitMs])
        // 4.1.27: mentre la linea risulta occupata non si bussa ogni secondo: sempre le stesse pause, con i due profili
        val pause = if (!fermo) wait else if (held) { ++fermoSlotN; nero.slotWait(fermoSlotN, Fermo.slotWait(fermoSlotN), waitMine) }
            else Fermo.waitMs(wait, kind == "freeze", (rung != null || rested || left || turn) && Fermo.stepFast(modeShown, urls.size), shown && (!net || (!vero && !modePlayed)), modeDry, early || ((noHls || go) && urlIdx != was))
        // mentre l'HLS di partenza dice «occupato» la pausa non va oltre i suoi 5 secondi ([HlsNo.pause])
        val waits = kind == "error" && !noHls && !held && urlIdx == was && hlsHome() && fermoFmt.backOk(now) && hlsNo.waits(code, now)
        App.main.postDelayed(retryR, if (waits) hlsNo.pause(pause, now) else pause)
    }

    /* ---------------- 4.1.26 «Immagine ferma: rimedi veri» ([Fermo]) ---------------- */
    /** la decodifica software si può provare adesso? Non se è già accesa, non se il pannello ha scelto il decoder (acceso o spento: non
     *  cambierebbe niente), e solo su un video che il dispositivo regge ([Fermo.softOk]) */
    private fun fermoSoftOk(): Boolean {
        if (soft || Remote.player("o.hw", "auto") != "auto") return false
        // 4.1.27 (seconda revisione): conta il video dell'indirizzo di partenza. Se il lettore sta ancora leggendo l'altro formato (lo si è appena
        // lasciato) o non sa ancora niente, vale l'ultimo visto lì: prima il gradino si saltava, e un canale che andava solo con la decodifica
        // software, con l'altro formato guasto provato subito prima, non ci arrivava mai
        val f = if (fermoOpenIdx == fermoStartIdx) player?.videoFormat else null
        return Fermo.softOk(f?.height ?: fermoVidH, f?.sampleMimeType ?: fermoVidMime, Line.device())
    }

    /** si può passare a VLC adesso? Solo per un canale MAI visto (VLC ha il suo «Canale non disponibile»), con le stesse due domande di
     *  [freezeToVlc] e [fallbackToVlc] fatte prima: un gradino che non si può fare non si spreca */
    private fun fermoVlcOk(): Boolean = !modeShown && FreezeCap.vlc(Remote.engine("live"), Line.ramMb()) &&
        VlcBack.allowed("live:${row?.s("pl").orEmpty()}:$curId", mono(), autoRetry = vlcRetry)

    /** canale per gli appunti ([FermoMemo]): la stessa chiave per tutte le sue versioni. Nell'Area riservata niente: di quei canali sul disco
     *  non resta traccia */
    private fun fermoKey(): String = if (inArea) "" else stallKey()

    /** posizione dell'indirizzo con l'altro formato, -1 se il canale non ce l'ha */
    private fun fermoOther(): Int = urls.getOrNull(urlIdx)?.let { u -> urls.indexOfFirst { Players.isHls(it, forceHls) != Players.isHls(u, forceHls) } } ?: -1
    private fun fermoOtherHls(): Boolean = urls.getOrNull(fermoOther())?.let { Players.isHls(it, forceHls) } == true
    /** su questo canale l'altro formato è già stato provato e non era servito: non si cambia dopo pochi secondi */
    private fun fermoCalm(): Boolean = FermoMemo.calm(fermoNoted, fermoOtherHls())

    /** l'indirizzo in uso è un TS */
    private fun fermoTs(): Boolean = urls.getOrNull(urlIdx)?.let { !Players.isHls(it, forceHls) } == true

    /** c'è un rimedio in prova che cambia qualcosa (non la riapertura di controllo)? */
    private fun fermoTrying(): Boolean = fermoTry.isNotEmpty() && fermoTry != Fermo.SAME

    /**
     * 4.1.27: «c'è l'altro formato?». Il canale appena aperto è fermo ai primi fotogrammi: mentre il TS continua si chiede al server l'HLS (la
     * lista e l'inizio di un pezzo), una volta per canale scelto. Prima si lasciava il TS alla cieca dopo 4 secondi, e dove l'HLS non c'era un canale che
     * sarebbe partito da solo ricominciava da capo. Il contrario (dall'HLS al TS) non si chiede: sarebbe un collegamento vero in più
     */
    private fun fermoAsk(black: Boolean = false) {
        // 4.1.29 ([black]): con lo schermo ancora nero si chiede anche se un appunto dice che qui l'HLS non era servito: non c'è niente da perdere, e
        // se adesso il server lo dà è un'alternativa vera. Se poi si cambia, e quando, lo dice [Nero.tick]
        if (fermoAnswer != Fermo.NONE || fermoFmt.left > 0 || !fermoOtherHls() || (!black && fermoCalm())) return
        fermoAnswer = Fermo.ASKING
        val before = FermoFmt.hlsAt
        fermoAskAt = mono(); FermoFmt.hlsAt = fermoAskAt; fermoDomBlack = black
        // (ritocchi) ogni domanda ha il suo numero: vale solo la risposta all'ultima, fatta per questo canale scelto ([Fermo.answerMine])
        val my = tuneSeq; val asked = ++fermoAskN
        fermoDom = Players.askHls(this, urls[fermoOther()]) { said, sure, http -> App.main.post {
            if (Fermo.answerMine(asked, fermoAskN, my, tuneSeq, fermoAnswer)) {
                fermoDom = null
                // 4.1.29: a schermo nero un 403 o un 503 non è un «forse» ([Nero.read]). E una domanda rifiutata non ha aperto nessun collegamento: da qui
                // in poi un «occupato» del canale non è colpa sua, e la scritta non deve aspettare 40 secondi in più
                val a = if (black) Nero.read(said, http, Ricordo.wasOk(neroSig)) else said
                if (black && http >= 400 && FermoFmt.hlsAt == fermoAskAt) FermoFmt.hlsAt = before
                fermoAnswer = a; neroSure = sure
                // «no», o «non si sa» (linea occupata dal TS): scritto subito, per un giorno non si richiede. Certi server per rispondere
                // chiudono il TS, e chi guarda mezzo minuto e cambia rifaceva la domanda, e perdeva il TS, a ogni apertura
                // (passo 3) il «no» ha il suo appunto ([Fermo.asked]): per il lettore vale come l'altro, ma alle aperture dopo i blocchi si
                // contano subito, come nella 4.1.24. Prima chi ripassava per pochi secondi li lasciava tutti «a metà mentre l'app passava
                // all'HLS», un HLS che il server aveva già detto di non avere
                // (passo 4) solo il «no» sicuro ([sure]: un rifiuto 4xx che non è «occupato», o un'altra cosa al posto della lista). Un «no»
                // che può passare da solo (5xx, tempo scaduto, collegamento caduto) lascia l'appunto di sempre: alle aperture dopo l'HLS può
                // ancora curare
                // 4.1.29: con lo schermo ancora nero ([black]) solo il «no» sicuro: un «non si sa» preso qui, per un giorno avrebbe tolto la
                // domanda anche all'immagine che si vede e poi si ferma, che deve restare com'è
                if (a != Fermo.YES && fermo && (!black || sure)) fermoWrite(Fermo.asked(a, sure))
                neroTick() // 4.1.29: se i 5 secondi sono già passati non si aspetta il prossimo controllo
            }
        } }
    }

    /** 4.1.29: la domanda in viaggio non serve più (canale cambiato, schermata chiusa, formato già cambiato, VPN caduta): si chiude il suo collegamento */
    private fun askBasta() { fermoDom?.close(); fermoDom = null; if (fermoAnswer == Fermo.ASKING) fermoAnswer = Fermo.NONE }

    /** 4.1.29 ([Subito]): quali «no» del server si vogliono sapere subito, per l'indirizzo che si apre adesso. Solo a canale mai visto */
    private fun neroSubito() {
        val dark = live && neroOn && !modeShown
        Subito.open(hls = dark && fmt == "hls" && (nero.quick || neroMine()),
            ts = dark && fmt == "ts" && !nero.used && fermoAnswer != Fermo.NO && fermoOther() >= 0 && !(fermoDead && fermoOtherHls()),
            line = dark && fmt == "ts" && nero.line,
            home = dark && fmt == "hls" && !fermo && !nero.used && fermoOther() >= 0)
    }
    /** 4.1.29: dall'HLS di partenza si può passare al TS adesso? Come sempre ([FermoFmt.backOk]), ma non se un attimo fa era occupata la linea ([Nero.lineWait]) */
    private fun neroBack(now: Long): Boolean = fermoFmt.backOk(now) && !nero.lineWait(now)
    /** 4.1.29 ([Nero.due]): è l'ora a cui la scritta usciva già? Solo dove un profilo si ferma con «Canale non disponibile», e partendo dal TS */
    private fun neroDue(now: Long): Boolean = neroOn && fermo && !vero && !modeShown && !modePlayed && urls.firstOrNull()?.let { Players.isHls(it) } == false && nero.due(now, mode == Modo.MAX)
    /** 4.1.29: il lettore è sull'HLS messo in fretta al posto di un TS nero (non di un TS che non c'è)? */
    private fun neroTries(): Boolean = fermoAway && neroHaste()
    /** lo stesso, anche senza profilo: un «occupato» lì è quasi sempre il nostro TS appena chiuso, e si richiede ogni secondo senza contare */
    private fun neroHaste(): Boolean = nero.quick && !nero.gone && fmt == "hls"
    /** 4.1.29: il lettore è sul formato imparato ([Ricordo]), da cui si è partiti? */
    private fun neroMine(): Boolean = neroOn && imparato >= 0 && urlIdx == imparato
    /** 4.1.29, senza profilo: che cosa dice un errore a chi conta i secondi di nero. Linea occupata o rifiutata: non è il formato */
    private fun neroHeard(code: Int, http: Int) {
        if (!live || mode != Modo.OFF) return
        neroNo = Nero.sureNo(code, http)
        if (http !in SLOT_BUSY && http !in Vero.REFUSED) return
        nero.again()
        if (neroMine() && mioAt == 0L) mioAt = mono()
    }

    /**
     * 4.1.29: si era partiti dal formato imparato e oggi non va: si riparte dal primo indirizzo, quello del pannello, come un canale appena scelto: di
     * nuovo la domanda a 3 secondi e il cambio a 5. [line] = il server lo rifiuta di continuo: può essere la linea, e l'appunto resta finché il primo
     * indirizzo non fa vedere il canale. Se no era il formato: si dimentica, e l'altro si richiede dopo 7 secondi ([Ricordo.tried]), o dopo i soliti 5
     * se era un HLS e il server ha detto che non c'è ([no], [Ricordo.gone])
     */
    private fun neroRestart(kind: String, why: String, line: Boolean, refused: Boolean, no: Boolean) {
        val now = mono()
        event(kind, "riaperto con l'altro formato (${Modo.label(mode)})", "applicato", why)
        if (line) mioVia = true else Ricordo.gone(fermoKey(), neroSig, no)
        askBasta(); fermoUndo(); fermoLadder()
        urlIdx = 0; fermoStartIdx = 0; imparato = -1; mioAt = 0L
        nero.open(); neroSure = false; hlsNo.open(); fermoFmt.open(); fermoAnswer = Fermo.NONE; fermoNoHls = false; fermoDead = false; fermoSlotN = 0
        fermoVidH = 0; fermoVidMime = null; fermoHomeSeen = false; fermoPending = ""; fermoWhy = ""
        // i secondi già aspettati contano per «Canale non disponibile»: la scritta non deve uscire dopo di prima
        modeFails = if (line) Modo.TRIES - 1 else 1; modeMine = maxOf(modeMine, modeFails)
        if (refused && refuseN++ == 0) refuseAt = now
        modeFrozen = 0; modeGood = 0; modeN = -1; bufferingSince = 0L; modeWait = true
        visti.trouble(now, kind != "error"); diario.reopened(why)
        showSpin()
        if (!builtRight()) rebuildPlayer() else try { player?.stop() } catch (_: Exception) {}
        Filo.presto()
        App.main.removeCallbacks(retryR); App.main.postDelayed(retryR, Fermo.MIN_WAIT_MS)
    }

    /** 4.1.29: scorta chiesta prima di partire dal lettore in uso. Quello dell'anteprima parte sempre con quella di serie ([Modo.preview]) */
    private fun neroStart(): Int = if (loan != null) 2_500 else modeStartMs()

    /**
     * 4.1.29 «cinque secondi di nero» ([Nero]): il canale appena aperto non si è ancora visto. Una volta al secondo, e al momento giusto ([neroR]):
     * a 3 secondi si chiede se l'HLS c'è, a 5 si cambia. true = si sta cambiando adesso. Non finché si vede ancora il canale di prima
     * ([diaWait]), con la linea occupata, il posto rifiutato dal pannello, internet o la VPN assenti: lì il formato non c'entra
     */
    private fun neroTick(): Boolean {
        App.main.removeCallbacks(neroR)
        val p = player ?: return false
        if (!live || !neroOn || blocked || kicked || gaveUp || isFinishing || startAt == 0L || diaWait || !p.playWhenReady) return false
        val now = mono()
        val ready = p.playbackState == Player.STATE_READY
        if (chanShown || modeShown || (ready && hasVideoTrack() == false)) {
            nero.shown(now)
            if (chanShown && fmt == "hls") Ricordo.lineOk(neroSig)
            if (mode == Modo.OFF && !firstReady) nero.feed(now, p.totalBufferedDuration, FilmMeter.bytes.get()) // [Nero.waits]: comparsa tardi, i dati arrivano?
            if (mode == Modo.OFF && nero.good(now, p.isPlaying)) neroGood()
            return false
        }
        if (occupata.scritta) { nero.again(); return false }
        if (Net.type() == "none" || Vpns.gateClosed()) { nero.shift(now); return false }
        val load = p.playbackState == Player.STATE_BUFFERING
        if (load || ready) nero.feed(now, p.totalBufferedDuration, FilmMeter.bytes.get())
        if (nero.busyDue(now)) { lineBusy("l'HLS risponde occupato e il TS non parte"); return true }
        // l'ora della scritta arriva durante una pausa, o con un TS che da dieci secondi non dà niente: non si aspetta il prossimo guaio
        if (neroDue(now) && !nero.flowing(now) && (modeWait || (fmt == "ts" && now - startAt >= Nero.SLOW_MS))) { capStop("non parte in ${nero.sec(now)} s"); return true }
        // la scala dei rimedi è già in corso, o l'altro formato è già in prova: decidono loro
        if (fermo && (fermoAway || fermoHits > 0 || fermoSteps.isNotEmpty() || fermoRestUntil != 0L || fermoFmt.left > 0)) return false
        if (!load && !ready && !modeWait) return false
        if (ready && neroSlow) return false
        if (mode == Modo.OFF && pickAt > 0L && now - pickAt >= Nero.LAST_MS) return false
        val hls = fmt == "hls"
        // senza profilo l'audio senza immagine ha già i suoi 4 secondi ([checkFreeze])
        val dark = if (!ready) -1 else if (mode == Modo.OFF) 0 else modeFrozen
        // le stesse condizioni di [modeFail]: un cambio deciso qui e rifiutato lì farebbe riaprire lo stesso formato una volta al secondo
        val other = fermoOther() >= 0 && !(fermo && fermoDead && fermoOtherHls()) && fermoFmt.backOk(now)
        when (nero.tick(now, hls, other, fermoAnswer, neroSure, neroStart(), dark, doubt = FermoMemo.doubt(fermoNoted, true),
            slow = Ricordo.isSlow(fermoKey(), neroSig), tried = Ricordo.wasTried(fermoKey(), neroSig), lineNo = Ricordo.lineNo(neroSig))) {
            Nero.ASK -> { fermoAnswer = Fermo.NONE; fermoAsk(black = true) }
            Nero.GO -> { neroGo(now, hls, dark); return true }
        }
        val last = if (mode == Modo.OFF && pickAt > 0L) nero.last(now - maxOf(pickAt, capFrom)) else 0L
        arrayOf(nero.next(now, hls), last).filter { it > 0L }.minOrNull()?.let { App.main.postDelayed(neroR, it) }
        return false
    }

    /** 4.1.29, senza profilo: le regole di sempre che cambiano formato all'apertura devono aspettare ancora ([Nero.waits])? Solo partendo dal TS */
    private fun neroWaits(now: Long, ms: Long): Boolean = neroOn && mode == Modo.OFF && fmt == "ts" && !firstReady &&
        nero.waits(now, ms, yes = fermoAnswer == Fermo.YES || (fermoAnswer == Fermo.MAYBE && !Ricordo.lineNo(neroSig) && !FermoMemo.doubt(fermoNoted, true)))

    /** si cambia formato adesso. [dark] = secondi di audio senza immagine (-1 = il canale non è partito) */
    private fun neroGo(now: Long, hls: Boolean, dark: Int) {
        val why = Nero.why(nero.ms(now), hls, Fermo.plain(playerPlain, Line.device()))
        if (mode != Modo.OFF) {
            // si era in pausa fra un tentativo e l'altro: non si aspetta che finisca
            if (modeWait) { App.main.removeCallbacks(retryR); modeWait = false }
            if (dark > 0) { fermoFrames = 0; modeFail("freeze", "video nero da $dark s" + fermoProof(modeQ, modeD), black = true) }
            else modeFail("stall", why, black = true)
            return
        }
        event("stall", "formato alternativo (${Nero.GO_MS / 1000} s)", "applicato", why)
        askBasta()
        nero.swap(now, fast = true)
        urlIdx = fermoOther(); neroIdx = urlIdx; startAltDone = true; bufferingSince = 0L
        // il collegamento di prima si chiude prima di aprire l'altro: con un solo collegamento il server deve vederlo chiuso
        for (r in arrayOf(retryR, slotR)) App.main.removeCallbacks(r)
        try { player?.stop() } catch (_: Exception) {}
        Filo.presto()
        showSpin()
        App.main.postDelayed(retryR, Fermo.MIN_WAIT_MS)
    }

    /**
     * L'immagine va da [Modo.GOOD_SEC] secondi. Se è l'altro formato, e quello di partenza non era partito, da qui è lui l'indirizzo del canale finché
     * il cliente lo guarda, e alla prossima apertura si parte da lì ([Ricordo]: solo finché l'app resta aperta), ma non se si era cambiato per la linea
     * occupata o rifiutata ([Nero.fair]): lì il formato non c'entrava, e quello del pannello deve continuare a valere. Se invece l'altro formato
     * non era andato e quello di partenza è partito da solo, qui è solo lento: la prossima volta non lo si interrompe a 5 secondi
     */
    private fun neroGood() {
        if (!neroOn) return
        val hls = fmt == "hls"
        if (nero.swapped) {
            if (nero.fair) Ricordo.learn(fermoKey(), neroSig, hls, home = Players.isHls(urls.firstOrNull() ?: ""), late = nero.late)
            if (fermoAway) { fermoStartIdx = urlIdx; fermoFmt.open(); fermoAnswer = Fermo.NO; fermoHomeSeen = true; fermoPending = ""; fermoSlotN = 0 }
            imparato = urlIdx
            nero.keep()
        } else if (nero.failed && !fermoAway) { Ricordo.slow(fermoKey(), neroSig); nero.keep() }
        // il formato imparato era stato lasciato perché il server lo rifiutava, e il primo va: da qui si parte da questo
        else if (mioVia && !fermoAway) { mioVia = false; if (urlIdx == 0) Ricordo.forget(fermoKey()) }
    }

    /** ci sono ancora gradini da provare in questo giro? Un giro non ancora cominciato ne ha sempre almeno uno */
    private fun fermoMore(): Boolean = fermoSteps.isEmpty() || Fermo.next(fermoDone, fermoSteps) != null

    /**
     * Fa il prossimo gradino della scala e ne torna il nome; null = finiti. La scala si decide alla prima immagine ferma dell'episodio
     * ([Fermo.steps]); un gradino che al suo turno non si può fare si salta. Si lavora sempre sull'indirizzo di partenza.
     */
    private fun fermoStep(why: String): String? {
        if (fermoSteps.isEmpty()) {
            // 4.1.29: schermo ancora nero e il server ha appena detto che l'HLS c'è: è il primo gradino, qualunque cosa dica l'appunto
            val no = fermoAnswer == Fermo.NO; val useless = !neroFast && FermoMemo.useless(fermoNoted, fermoOtherHls()); val turns = !vero && mode == Modo.MIRKO
            fermoSteps = Fermo.steps(Fermo.atStart(fermoFrames) && (!modePlayed || fermoFmt.left > 0), fermoTs(), !soft && Remote.player("o.hw", "auto") == "auto",
                fermoOther() >= 0, fermoVlcOk(), Fermo.base(fermoCure), fmtLast = Fermo.fmtLast(no, useless, turns), fmtSecond = Fermo.fmtSecond(no, useless, turns))
            fermoDone = 0
        }
        fermoHits++
        while (true) {
            val s = Fermo.next(fermoDone, fermoSteps) ?: break
            fermoDone++
            if (fermoApply(s, why)) return s
        }
        // alla prima immagine ferma dell'episodio nessun gradino si poteva fare: resta la riapertura di prima, mai niente
        if (fermoHits == 1) { fermoApply(Fermo.SAME, why); return Fermo.SAME }
        return null
    }

    /** fa un gradino: la riapertura di controllo, oppure UNA cosa cambiata rispetto a com'è il canale adesso; false = adesso non si può fare */
    private fun fermoApply(s: String, why: String): Boolean {
        when (s) {
            Fermo.TS -> {
                if (!fermoTs()) return false
                val to = Fermo.toggle(tsPlain, Line.device())
                tsPlain = to
                fermoTry = Fermo.tsName(to)
            }
            Fermo.SOFT -> {
                if (!fermoSoftOk()) return false
                soft = true // il lettore si rifà alla riapertura ([builtRight])
                fermoTry = s
            }
            Fermo.FMT -> { if (fermoOther() < 0) return false; fermoGo(fermoWhy) }
            Fermo.VLC -> {
                if (!fermoVlcOk()) return false
                if (!freezeToVlc(why)) return false
                fermoTold = true // la sua riga l'ha mandata [fallbackToVlc]; se neanche VLC mostra niente il messaggio lo scrive lui
                return true
            }
            else -> fermoTry = Fermo.SAME // il controllo: si riapre lo stesso canale così com'è, come prima
        }
        if (fermoHits <= 1 || fermoWhy.isEmpty()) fermoWhy = why
        visti.ownWhy(fermoWhy)
        return true
    }

    /** la scala da capo */
    private fun fermoLadder() { fermoSteps = emptyList(); fermoDone = 0; fermoHits = 0 }

    /** toglie la lettura o la decodifica in prova: tutto torna com'era prima (il lettore si rifà alla riapertura, [builtRight]) */
    private fun fermoUndo() {
        when (Fermo.base(fermoTry)) { Fermo.TS -> tsPlain = null; Fermo.SOFT -> soft = false }
        if (fermoTry == fermoCure) fermoCure = ""
        fermoTry = ""
    }

    /** 4.1.27: si passa all'altro formato, da solo (un rimedio in prova si toglie). [why] = immagine ferma che lo ha chiesto, "" = il canale non partiva;
     *  [early] = dopo pochi secondi, senza che l'indirizzo di partenza abbia avuto i suoi 10 ([FermoFmt.early]). 4.1.29 ([Nero]): [fast] = il canale era
     *  ancora nero e si cambia in fretta; [busy] = l'HLS diceva «occupato». Lì [early] resta falso: quello di partenza non ha mai mostrato niente, e
     *  qualche rotellina dell'altro formato non è un motivo per tornarci */
    private fun fermoGo(why: String, early: Boolean = false, fast: Boolean = neroFast, busy: Boolean = false, no: Boolean = false) {
        // «l'app lo dice»: è il primo rimedio di questo canale scelto, dal TS all'HLS ([Visti.own])? Allora da qui il blocco in corso si tiene
        // da parte finché non si sa com'è finita. Si guarda prima di spostare l'indirizzo
        val own = Visti.own(fermo, early, fermoHits, fermoDone, fermoTs(), fermoOtherHls(), fermoFmt.left, fermoRestUntil, modePlayed)
        fermoUndo()
        if (Fermo.mute(fermoAnswer, fermoDomBlack, mono() - fermoAskAt)) fermoWrite(Fermo.asked(Fermo.MAYBE, false)) // la risposta non si aspetta più: è «non si sa»
        askBasta()
        urlIdx = fermoOther().coerceAtLeast(0)
        fermoFmt.arrive(mono(), early); fermoSlotN = 0
        if (!modeShown) nero.swap(mono(), fast, busy, no) // 4.1.29: quello di partenza non era partito
        fermoTry = Fermo.fmtName(Players.isHls(urls[urlIdx], forceHls)); fermoWhy = why
        if (own) visti.ownStart(mono(), why)
    }

    /** 4.1.27 ([HlsNo]): il lettore è sull'HLS di partenza (quello scelto dal pannello o a mano, o quello che andava bene l'ultima volta,
     *  [Ricordo]), che su questo canale scelto non è mai andato, e il canale ha anche il TS? */
    private fun hlsHome(): Boolean = live && fermo && urlIdx == fermoStartIdx && (fermoStartIdx == 0 || fermoStartIdx == imparato) && fermoOther() >= 0 && !fermoOtherHls() && "hls" !in fermoPlayed

    /** 4.1.27 ([HlsNo]): l'HLS di partenza non si è mai visto e il TS invece mostra il canale: finché il canale resta scelto si parte da lì, con
     *  le regole del TS e sapendo che l'HLS non c'è. Se no al primo inciampo del TS si tornava su un HLS che non si apre, e il canale era di
     *  nuovo nero. Il canale scelto dopo riparte dal formato del pannello, come sempre */
    private fun fermoStay() {
        fermoNoHls = false; fermoDead = true
        fermoStartIdx = urlIdx; fermoFmt.open(); fermoAnswer = Fermo.NO; fermoHomeSeen = true; fermoPending = ""; fermoSlotN = 0
    }

    /**
     * 4.1.27 ([HlsNo]): si apre già dal TS, perché nell'anteprima l'HLS di questo canale non si è appena aperto. [why] = il motivo: al pannello
     * si dice qui, il riquadro righe non ne manda. Per il resto è come se il cambio fosse stato fatto a schermo intero: se il TS non va si torna
     * all'HLS, e quando va si scrive «risolto»
     */
    private fun fermoPassed(why: String) {
        val hls = Players.isHls(urls[urlIdx], forceHls) // 4.1.29: nell'anteprima si cambia anche dal TS all'HLS ([Nero])
        fermoGo("")
        if (hls) { fermoNoHls = true; if (HlsNo.kind(why) == "stall") fermoMuteAt = mono() }
        fmt = if (hls) "hls" else "ts" // la riga è del formato lasciato; [startUrl] poi mette quello che si apre
        event(HlsNo.kind(why), "riaperto con l'altro formato (${Modo.label(mode)})", "applicato", why)
    }

    /** 4.1.29: si apre dall'altro formato, che nell'anteprima è già andato per [Modo.GOOD_SEC] secondi ([Nero.kept]). Al pannello le stesse due righe di
     *  prima; qui si comincia come dopo [neroGood] */
    private fun neroKept(why: String) {
        val hls = Players.isHls(urls[urlIdx], forceHls)
        fmt = if (hls) "ts" else "hls" // la riga è del formato lasciato
        event(HlsNo.kind(why), "riaperto con l'altro formato (${Modo.label(mode)})", "applicato", why)
        fmt = if (hls) "hls" else "ts"
        event("stall", Fermo.label(Fermo.fmtName(hls)), "risolto", "il canale non partiva con l'altro formato")
        fermoHomeSeen = true; if (hls) hlsNo.open(-1) else fermoDead = true
    }

    /** (passo 2) il canale scelto non si apre ed è uscita la scritta ([fermoGone]): se intanto quello di prima aveva dato un guaio di una volta
     *  sola ([fermoLate]) lo si conta adesso, e il canale di prima si riapre dietro la scritta */
    private fun fermoRedo() { val f = fermoLate; fermoLate = null; f?.invoke() }

    /** 4.1.27: l'appunto «qui l'altro formato non serve» si scrive subito, non più solo dopo dieci secondi buoni con l'indirizzo di partenza: chi
     *  guarda un canale per mezzo minuto e cambia rifaceva la stessa prova fallita a ogni apertura. Si toglie se l'altro formato un giorno va ([fermoGood]) */
    private fun fermoWrite(note: String) {
        // (passo 4) un appunto che sa di più non si cambia con uno che sa di meno ([Fermo.keep]): il «no» sicuro del server resta anche se
        // poi l'HLS provato dall'app non parte senza una prova. Si riscrive con l'ora di adesso, come prima
        val n = Fermo.keep(fermoNoted, note)
        fermoNoted = n; fermoPending = ""; FermoMemo.note(fermoKey(), n)
    }

    /** il lettore ha mostrato la prima immagine di questa apertura: se sta leggendo l'indirizzo di partenza, da qui si sa che lì qualcosa c'è */
    private fun fermoFirstImage() { if (fermo && fermoOpenIdx == fermoStartIdx) fermoHomeSeen = true }

    /** 4.1.27: l'altro formato si lascia: si torna all'indirizzo di partenza, con i suoi 10 secondi, e che lì non serve lo si scrive subito
     *  ([fermoWrite]). Solo se quello di partenza non ha mai mostrato niente e l'altro sì, l'appunto vale per questo canale scelto e va sul
     *  disco quando il canale va senza ([Fermo.noteNow]). La linea può risultare in uso ancora per un po' ([Fermo.slotHold]) */
    private fun fermoLeave(proven: Boolean, busy: Boolean = false) {
        // «l'app lo dice»: se era l'HLS messo dall'app per un'immagine ferma, la riga «HLS dell'app lasciato» la scrive [modeFail]; e il
        // tentativo dell'app finisce qui: il blocco tenuto da parte è vero ([Visti.ownLeft])
        if (Visti.leftDue(urls.getOrNull(urlIdx)?.let { Players.isHls(it, forceHls) } == true, fermoWhy, fermoNoTold)) { fermoNoTold = true; fermoGoneRow = true }
        visti.ownLeft()
        // (passo 4) senza una prova contro l'HLS l'appunto è «oggi qui non ce l'ha fatta» ([Fermo.gone]), e non prende il posto di un «no»
        // sicuro del server ([Fermo.keep])
        val note = Fermo.keep(fermoNoted, Fermo.gone(fmt == "hls", proven))
        if (Fermo.noteNow(fermoHomeSeen, otherSeen = !fermoFmt.trial)) fermoWrite(note) else { fermoNoted = note; fermoPending = note }
        // 4.1.29: il TS era occupato anche lui ([Nero.line]): non è stato provato, e non conta come un formato lasciato
        if (nero.line && busy) fermoFmt.open() else fermoFmt.leave(mono(), fermoMoveSec)
        FermoFmt.hlsAt = mono(); fermoSlotN = 0
        nero.back(mono(), busy)
        urlIdx = fermoStartIdx
        fermoTry = Fermo.SAME
    }

    /**
     * Il canale ha dato un guaio ([kind], [net] = di rete). Sull'altro formato decide [FermoFmt] se restare. Sull'indirizzo di partenza il
     * rimedio in prova si toglie se il guaio è colpa sua: immagine ancora ferma, o un errore che non è di rete. true = si era a metà della
     * scala: tocca al gradino dopo
     */
    private fun fermoFailed(kind: String, net: Boolean, busy: Boolean, http: Int): Boolean {
        val passing = kind == "error" && net && !busy && (http == 0 || http >= 500) // può passare da solo
        if (fermoAway) {
            // 4.1.29 ([Nero.line]): l'HLS diceva «occupato» e adesso lo dice anche il TS: è la linea, si torna subito ad aspettare sull'HLS. E l'HLS
            // messo perché il canale era nero, al secondo «vietato» si lascia: lì l'HLS per questa linea non c'è ([Nero.refuse])
            val both = busy && ((nero.line && fmt == "ts") || (nero.quick && fmt == "hls" && nero.refuse(mono(), http, neroSig)))
            if (!both && !fermoFmt.fail(mono(), fermoMoveSec, busy, nero.busyMs(fmt == "hls", Ricordo.wasOk(neroSig), Fermo.busyMs(http)), passing)) return false
            // provato e non va: finché l'app resta aperta, su questo canale il primo formato ha qualche secondo in più ([Ricordo.tried])
            if (nero.quick && fmt == "hls" && !busy) Ricordo.tried(fermoKey(), neroSig)
            fermoLeave(Fermo.proven(kind == "freeze", net, busy, http), busy)
            return fermoSteps.isNotEmpty()
        }
        if (busy) fermoFmt.homeBusy(mono()) else fermoFmt.homeFail(fermoMoveSec, passing, frozen = kind == "freeze")
        if (!fermoTrying()) { if (kind == "freeze" || !net) fermoTry = ""; return false }
        if (kind != "freeze" && (net || busy)) return false
        fermoUndo()
        return true
    }

    /**
     * L'immagine va da [Modo.GOOD_SEC] secondi, con fotogrammi veri ([frames] mostrati e [dropped] buttati in [ms]; [fps] del canale):
     * l'episodio è finito e la prossima immagine ferma riparte dal controllo. Se a rimetterla in moto è stato un rimedio che cambiava
     * qualcosa (il controllo non era bastato) lo si dice al pannello con una riga «risolto». La decodifica software vale solo se
     * l'immagine è fluida ([Fermo.healthy]): se va a scatti il gradino è fallito, si riapre, e torna true.
     */
    private fun fermoGood(frames: Int, dropped: Int, ms: Long, fps: Float): Boolean {
        if (fermoTry == Fermo.SOFT) {
            val f = player?.videoFormat
            if (f == null || !Fermo.softOk(f.height, f.sampleMimeType, Line.device()) || !Fermo.healthy(frames, dropped, ms, fps)) {
                fermoFrames = frames
                modeFail("freeze", "immagine ferma: a scatti in software ($frames fotogrammi in ${ms / 1000} s, $dropped saltati)")
                return true
            }
        }
        // 4.1.27: gli appunti ([FermoMemo]): se l'altro formato va, e quello di partenza aveva avuto i suoi 10 secondi, l'appunto non è più vero.
        // Messo dopo pochi secondi no ([FermoFmt.early]): lì l'appunto dice solo che è partito piano anche lui, e resta
        if (fermoAway && !fermoFmt.early && fermoNoted.isNotEmpty()) { FermoMemo.forget(fermoKey()); fermoNoted = ""; fermoPending = "" }
        // l'appunto tenuto da parte ([fermoLeave]): il canale va davvero con l'indirizzo di partenza, adesso si può scrivere
        else if (!fermoAway && fermoPending.isNotEmpty()) fermoWrite(fermoPending)
        if (fermoTrying() && fermoTry != fermoCure) {
            if (fermoWhy.isEmpty()) event("stall", Fermo.label(fermoTry), "risolto", "il canale non partiva con l'altro formato")
            else event("freeze", Fermo.label(fermoTry), "risolto", fermoWhy)
            if (fermoTry == Fermo.FMT_HLS) fermoNoTold = false // l'HLS è «risolto»: se poi lo si lascia, è un verdetto nuovo e si ridice
            if (!fermoAway) fermoCure = fermoTry // da adesso è il modo in cui va questo canale, finché resta scelto
        }
        fermoLadder(); fermoTry = ""; fermoWhy = ""; fermoRestUntil = 0L
        if (fermoNoHls && fermoAway) fermoStay()
        return false
    }

    /** la riga «non risolto», una sola per canale scelto: quando la scala è finita e si riposa ([rest]), oppure là dove prima usciva il
     *  messaggio «Canale non disponibile» e adesso non ci si ferma più (tentativi di fila arrivati a [Modo.TRIES] su un canale mai andato
     *  per dieci secondi, [Fermo.unsolved]). Un canale che andava e ha un singhiozzo non la manda, come prima */
    private fun fermoTell(kind: String, why: String, net: Boolean, rest: Boolean = false) {
        if (!fermo || fermoTold || !(rest || (!modePlayed && Fermo.unsolved(fermoTold, modeFails, vero && net)))) return
        fermoTold = true
        event(kind, Fermo.UNSOLVED, "non risolto", why)
    }

    /**
     * Canale scelto dal cliente (o OK premuto): tutto riparte da capo, dall'indirizzo in [urlIdx] e con la lettura di serie. [variant] =
     * un'altra versione dello stesso canale: indirizzi nuovi, conti nuovi; resta solo la lettura del TS o la decodifica che è servita, e
     * la decodifica software si guarda di nuovo (il video è un altro). Chiamata da [tune] con gli indirizzi già pronti.
     */
    private fun fermoOpen(variant: Boolean = false) {
        fermoUndo()
        fermoNoHls = false; fermoDead = false; hlsNo.open(); nero.open(); neroSure = false; neroSlow = false; neroIdx = -1; neroNo = false; mioAt = 0L; if (!variant) mioVia = false
        if (!variant) { tsPlain = null; fermoCure = ""; fermoRowsDone = false; fermoTold = false; fermoTicks = 0 }
        fermoStartIdx = urlIdx
        fermoFmt.open(); fermoPlayed.clear(); fermoAnswer = Fermo.NONE; fermoAskN++; fermoEarly = false; fermoSlotN = 0
        fermoLadder(); fermoRestUntil = 0L; fermoWhy = ""; fermoVidH = 0; fermoVidMime = null; fermoHomeSeen = false; fermoPending = ""
        fermoNoted = if (fermo) FermoMemo.of(fermoKey()) else ""
        fermoNoTold = false; fermoGoneRow = false
        visti.opened() // «l'app lo dice»: quello che era ancora in sospeso si conta come sempre
        if (fermoCure == Fermo.SOFT) fermoTry = Fermo.SOFT
    }

    /** 4.1.38: fino a quando non si cercano altre copie (erano finite tutte), e la copia ricordata da cui si è partiti */
    private var copyRest = 0L
    private var copyFrom = 0L
    /**
     * 4.1.38, lista ridotta: la copia scelta non parte, si apre un'altra copia dello stesso canale. Finite tutte si torna a quella scelta e si
     * riprova come sempre; un altro giro delle copie dopo [Unite.REST_MS]
     */
    private fun modeCopy(kind: String, why: String): Boolean {
        val now = mono()
        if (!live || blocked || kicked || gaveUp || isFinishing || Net.type() == "none" || now < copyRest) return false
        val r = row ?: return false
        val home = baseRow ?: return false
        if (home.l("_id") != curId) return false
        val cur = r.l("_id")
        badVariants.add(cur)
        val back = copyFrom == cur // la copia che andava prima adesso non va: per prima cosa quella scelta
        if (back) { copyFrom = 0L; Unite.forget(home.s("k")) }
        val next = if (back) curId else VariantPick.firstTry(variants.map { VariantPick.V(it.id, it.q, it.hevc) }, cur, r.l("q").toInt(), r.l("hevc") == 1L, badVariants)
        if (next == null) {
            badVariants.clear(); copyRest = now + Unite.REST_MS
            if (cur == curId) return false
        } else event(kind, "altra versione del canale", "applicato", why)
        stayReduced = true // quella di prima è guasta: non ci si torna da soli
        modeWait = true; bufferingSince = 0L // come in [modeLighter]: fino alla riapertura non si conta altro
        tune(next ?: curId, variant = true)
        return true
    }

    /** 4.1.20: il canale si blocca di continuo: una versione più leggera dello stesso canale, se c'è ([Modo.lighter]) */
    private fun adaptOn(): Boolean = QualityPolicy.lineDowngrades(Remote.player("o.adaptQ", "true") != "false", Remote.player("p.quality", "auto"))
    private fun modeLighter(why: String): Boolean {
        val now = mono()
        modeEps.removeAll { now - it > Modo.LIGHT_WIN_MS }
        if (!live || blocked || kicked || gaveUp || isFinishing || Net.type() == "none" || !Modo.lighter(mode, modePlayed, modeFails, modeEps.size, modeDowns, adaptOn())) return false
        val r = row ?: return false
        if (baseRow?.l("_id") != curId) return false
        val v = lighterThan(r) ?: return false
        modeDowns++; modeFails = 0; modeMine = 0; modeDry = 0; modeEps.clear()
        ritorno.down(r.l("_id"), now)
        reduced = true; reducedAt = now; reducedByLine = true; stayReduced = true
        event("stall", "versione più leggera dello stesso canale (${Modo.label(mode)})", "applicato", why)
        modeWait = true; bufferingSince = 0L // fino alla riapertura non si conta un altro tentativo (startUrl lo toglie)
        tune(v.id, variant = true)
        return true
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
        /* 4.1.0 (17 dicembre 2026; il titolare, dopo un cliente con i canali Sky Cinema neri: «Sì, preparala»): in diretta l'immagine
           ferma o nera segue gli stessi tempi del canale che non parte (StartCap). A 4 secondi un'altra versione dello stesso canale
           (UHD → FHD, poi le altre versioni, poi l'altro formato), una volta per canale scelto; se si ferma di nuovo per 4 secondi,
           «Canale non disponibile in questo momento. Prova un altro canale». Prima: 8 secondi e la scala lunga dei rimedi, e il
           cliente restava davanti al nero finché chiudeva lui */
        if (live && frozen >= FreezeCap.FREEZE_SEC) {
            frozen = 0
            val why = if (n <= 0) "video nero" else "immagine ferma"
            when (FreezeCap.decide(frzOther, mono() - frzAt)) {
                "other" -> {
                    frzOther = true; frzAt = mono()
                    if (uhdToFhd(why)) return
                    if (switchOther(first = true)) { event("freeze", "altra versione del canale ($why, 4 s)", "applicato", why); return }
                    if (applyFix("alt")) { event("freeze", "formato alternativo ($why, 4 s)", "applicato", why); return }
                    // 4.1.2: canale senza altre versioni né altro formato: prima una ricarica (spesso basta), il messaggio solo se si ferma ancora
                    if (applyFix("reload")) { event("freeze", "ricaricato ($why, 4 s)", "applicato", why); return }
                    if (!freezeToVlc(why)) capStop(why)
                }
                else -> if (!freezeToVlc(why)) capStop(why)
            }
            return
        }
        if (frozen >= 8) {
            frozen = 0
            if (uhdToFhd(if (n <= 0) "video nero" else "immagine ferma")) return // 4.0.9: su un canale UHD prima il FHD dello stesso canale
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
        if (slowSec >= 6) { slowSec = 0; slN = -1L; learnHeavy(); recover("freeze", "immagine a scatti") }
    }

    /** immagine a scatti con la decodifica hardware su una versione FHD o 4K: il dispositivo lo impara (Line.heavy, 2 canali in 7 giorni) */
    private fun learnHeavy() {
        if (!live || soft || swDecoder()) return
        val q = row?.l("q")?.toInt() ?: return
        Line.heavy(q, stallKey())
    }

    private var slowAt = 0L
    private var slowB0 = 0L
    private var slowRest = 0L
    private var joinsSeen = 0
    /** «Tolleranza ai cali del server»: riempimento dolce della scorta e riattacchi segnati nel registro, senza messaggi al cliente */
    private fun checkSolid() {
        val p = player ?: return
        if (live && (Remote.solid() || vero) && sewnStill(p)) return
        // 4.1.24 «x.vero» senza la tolleranza: il riattacco c'è lo stesso e il primo si segna nel registro
        if (live && vero && !Remote.solid()) { val j = Solid.joins; if (j > joinsSeen) { if (joinsSeen == 0) event("stall", "flusso riattaccato senza fermarsi", "risolto", "il server ha chiuso il flusso"); joinsSeen = j } }
        if (live && Remote.stabSec() > 0) { checkSteady(p); return }
        if (!live || !Remote.solid()) return
        val now = mono(); val buf = p.totalBufferedDuration; val was = p.playbackParameters.speed != 1f
        val can = fmt == "ts" && firstReady && p.isPlaying && !cushioning && !seeking && now - playStartAt > 3_000L && now >= slowRest
        var want = can && Solid.slow(was, buf, Solid.target(Remote.startSec()), Players.alloc?.totalBytesAllocated?.toLong() ?: 0L, Players.allocCap, p.isLoading)
        if (want && !was) { slowAt = now; slowB0 = buf }
        else if (want && now - slowAt >= Solid.WINDOW_MS) { if (Solid.stuck(buf - slowB0)) { want = false; slowRest = now + Solid.REST_MS } else { slowAt = now; slowB0 = buf } }
        if (want != was) p.setPlaybackSpeed(if (want) Solid.SLOW else 1f)
        val j = Solid.joins; if (j > joinsSeen) { if (joinsSeen == 0) event("stall", "flusso riattaccato senza fermarsi", "risolto", "server caduto o muto"); joinsSeen = j }
    }

    private var stillN = -1
    private var stillPos = -1L
    private var still = 0
    /** 20 dicembre 2026: dopo un riattacco né l'immagine né il tempo vanno avanti per [Solid.STILL_SEC] secondi: il canale si riapre */
    private fun sewnStill(p: ExoPlayer): Boolean {
        val c = p.videoDecoderCounters; c?.ensureUpdated(); val n = c?.renderedOutputBufferCount ?: 0; val pos = p.currentPosition
        still = if (Solid.joins > 0 && p.isPlaying && !modeWait && n == stillN && pos == stillPos) still + 1 else 0
        stillN = n; stillPos = pos
        if (still < Solid.STILL_SEC) return false
        still = 0
        val why = "fermo da ${Solid.STILL_SEC} s dopo il riattacco"
        if (mode != Modo.OFF) modeFail("stall", why) else recover("stall", why)
        return true
    }

    /** 4.1.12 «Visione stabile» (come la Pro, [Steady]): nel TS in diretta un poco più lenti finché la scorta chiesta è piena */
    private fun checkSteady(p: ExoPlayer) {
        val now = mono(); val buf = p.totalBufferedDuration; val was = p.playbackParameters.speed != 1f
        val can = fmt == "ts" && firstReady && p.isPlaying && !cushioning && !seeking && now - playStartAt > 3_000L && now >= slowRest
        val target = Steady.targetMs(Remote.stabSec(), Players.stabMaxMs)
        var want = can && Steady.slow(was, buf, target, Players.alloc?.totalBytesAllocated?.toLong() ?: 0L, Players.allocCap, p.isLoading)
        if (want && !was) { slowAt = now; slowB0 = buf }
        else if (want && now - slowAt >= Steady.WINDOW_MS) { if (Steady.stuck(buf - slowB0)) { want = false; slowRest = now + Steady.REST_MS } else { slowAt = now; slowB0 = buf } }
        val sp = if (want) Steady.speed(Remote.stabPct()) else 1f
        if (p.playbackParameters.speed != sp) p.setPlaybackSpeed(sp)
    }

    /** 4.1.12 «Visione stabile» accesa e linea veloce: i blocchi sono del canale, la qualità non si abbassa per la linea (come la Pro) */
    private fun stabFast(): Boolean = live && Remote.stabOn() && Line.net() == Line.GOOD

    private fun checkDrain() {
        if (stabFast() || Remote.player("o.drainQ", "true") == "false" || !QualityPolicy.lineDowngrades(Remote.player("o.adaptQ", "true") != "false", Remote.player("p.quality", "auto"))) { drainSamples.clear(); return }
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
        ritorno.down(from, now)
        drainSamples.clear()
        drainUntil = now + 60_000L
        event("stall", "qualità ridotta in anticipo", "risolto", "buffer in calo")
    }

    /**
     * la versione leggera non parte (errore, o niente immagine entro 6 s): si torna a quella di prima, che stava ancora andando;
     * su questo canale niente discese anticipate per 10 minuti, e quella versione leggera si salta.
     * 4.1.23: anche con «Come MirkoTeam» e «Come MaxPlayer», e anche se la versione leggera era andata e poi muore ([Ritorno.back]):
     * in quel caso non si scarta, può essere stato il server. [quiet] = non ha dato errore, è rimasta muta o nera: con un profilo si
     * salta per 10 minuti e poi si può riprovare
     */
    private fun drainBack(why: String, quiet: Boolean = false): Boolean {
        val cur = row?.l("_id") ?: 0L
        val from = ritorno.back(cur, modeFails)
        if (from <= 0L) return false
        val tried = ritorno.trying
        ritorno.undo()
        if (baseRow?.l("_id") != curId) return false // nel frattempo il cliente ha cambiato canale
        if (tried) { badVariants.add(cur); drainUntil = mono() + 10 * 60_000L; if (quiet && mode != Modo.OFF) { quietId = cur; quietUntil = mono() + Modo.QUIET_MS } } else modeDowns = (modeDowns - 1).coerceAtLeast(0)
        reduced = false
        event("stall", if (tried) "versione leggera non partita: torno a quella di prima" else "versione leggera ferma: torno a quella di prima", "risolto", why)
        if (mode != Modo.OFF) { modeFails = 0; modeMine = 0; modeDry = 0; modeFrozen = 0; modeGood = 0; modeWait = true; bufferingSince = 0L } // come in modeLighter: fino alla riapertura non si conta altro
        tune(from, variant = true)
        return true
    }

    private fun checkDrainStart() {
        if (!ritorno.trying || firstReady) return
        val now = mono()
        // con un profilo i secondi contano solo mentre si prova davvero: non in attesa di riaprire, in pausa o senza internet
        if (mode != Modo.OFF && (modeWait || player?.playWhenReady != true || Net.type() == "none")) { ritorno.opened(now); return }
        val limit = if (mode == Modo.OFF) 6_000L else Modo.lightMs((if (Modo.ownBuf(mode, Remote.player("p.buffer", "mt"), Remote.startSec())) Modo.buf(mode, App.tiny) else Players.buf(true, playerCls)).start)
        if (ritorno.late(now, limit)) drainBack("avvio oltre ${limit / 1000} s", quiet = true)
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
        if (!live && filmHome.isNotEmpty()) FilmFix.works(vodId, vodUrl) // 4.1.38: la prossima volta il film parte subito dalla copia che va
        // se lo stesso problema torna entro 3 minuti si riparte dal passo successivo, non da capo
        lastKind = problem; lastStep = step; resolvedAt = now
        sameTries = 0
        problem = ""
        fixAt = 0L
    }

    /** chiude il problema in corso (il cliente ha cambiato canale, episodio o è uscito) */
    private fun closeProblem() {
        // 4.1.20: un rimedio a metà quando il cliente cambia canale non è un errore: se ha visto un blocco lo dice il diario
        if (problem.isNotEmpty()) event(problem, lastAction.ifEmpty { "nessuna" }, "applicato", problemErr)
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
        if (occupata.scritta) lineOver() // 4.1.29: come in [modeFail]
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
        val ladder = FixLadder.ladder(live, simple, problem, problemErr, longStall, Line.device(), netErr, connectErr, errStarted, refused = !live && filmHttp > 0, decoder = decoderProblem)
        // stesso problema tornato dopo l'ultima soluzione possibile: si ricomincia (una volta) dal primo passo
        if (fresh && step >= ladder.size) step = 0
        while (step < ladder.size) {
            val a = ladder[step++]
            if (applyFix(a)) { fixAt = mono(); return }
        }
        // blocchi brevi ripetuti: il video va, anche se a scatti: niente stop, alla prossima serie si riparte dal primo passo
        if (problem == "stall" && !longStall) {
            event(problem, lastAction.ifEmpty { "nessuna" }, "applicato", problemErr) // 4.1.20: il canale va ancora: quanto si è fermato lo dice il diario
            problem = ""
            fixAt = 0L
            lastKind = ""
            return
        }
        // 4.1.38: nemmeno le altre copie: VLC, «Riprovo da solo» e OK ripartono dal film scelto
        if (filmHome.isNotEmpty()) { vodUrl = filmHome; filmHome = ""; FilmFix.forget(vodId) }
        // prima di VLC il controllo dell'operatore (IspProbe decide da solo se l'errore può essere un blocco; al massimo uno ogni 5 min).
        // VLC sempre come ultimo rimedio, come nella 3.4.59 (6 dicembre 2026, sera: senza, i FHD restavano neri)
        IspProbe.check(curUrl(), problemErr, eventTitle(), eventId(), if (live) "live" else kind)
        if (FixLadder.vlcAllowed(netErr) && fallbackToVlc()) return
        // 4.1.29: provato tutto, e il server continua a dire «linea già in uso»: lo si dice al cliente ([Occupata])
        if (occupata.colpa(now)) { lineBusy(problemErr); return }
        // 4.1.29: canale mai partito, provati già tutti e due i formati: la scritta di sempre, senza altri giri a vuoto ([Nero.ends])
        if (neroOn && mode == Modo.OFF && pickAt > 0L && nero.ends(pickShown)) { capStop("non parte in ${(mono() - pickAt) / 1000} s"); return }
        val no = !live && filmHttp > 0 // il server ha risposto «no»: al cliente si dice che il film non c'è, non che l'app non lo apre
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
        Filo.presto()
        standDown() // 4.1.29: davanti alla scritta nessuno sta guardando
        App.main.removeCallbacks(giveUpR)
        if (GiveUp.more(giveUps, live)) {
            showMsg(if (live) "Il canale non risponde in questo momento.\nRiprovo da solo tra poco, oppure scegli un altro canale." else if (no) GiveUp.WAIT_NO else "Il contenuto non si apre.\nRiprovo da solo tra poco, oppure premi OK.")
            App.main.postDelayed(giveUpR, GiveUp.delayMs(live))
        } else showMsg(if (live) GiveUp.FINAL_LIVE else if (no) GiveUp.FINAL_NO else GiveUp.FINAL_VOD)
    }

    /**
     * 4.1.13 (18 dicembre 2026; due Fire Stick 4K con l'audio che va e l'immagine ferma su tutti i canali; il titolare: «Sì, aggiungila»):
     * prima di «Canale non disponibile» per immagine ferma o nera si prova VLC, una volta (VlcBack: 3 minuti dopo un ritorno fallito).
     * Vale anche con il lettore su «ExoPlayer», tranne sulle chiavette da 1 GB (FreezeCap.vlc). Se neanche VLC mostra un'immagine
     * entro StartCap.CAP_MS il messaggio lo scrive lui.
     */
    private fun freezeToVlc(why: String): Boolean {
        if (!FreezeCap.vlc(Remote.engine("live"), Line.ramMb())) return false
        val was = problem; val wasErr = problemErr
        problem = "freeze"; problemErr = why
        if (!fallbackToVlc(freeze = true)) { problem = was; problemErr = wasErr; return false }
        bufferingSince = 0L; gaveUp = true // qui non si tenta più niente: ora tocca a VLC
        App.main.removeCallbacks(retryR)
        try { player?.stop() } catch (_: Exception) {} // linee da una connessione: il canale si lascia prima che VLC lo riapra
        return true
    }

    private fun fallbackToVlc(freeze: Boolean = false): Boolean {
        if (!freeze && Remote.engine(if (live) "live" else kind) != "auto") return false
        val itemKey = if (live) "live:${row?.s("pl").orEmpty()}:$curId" else "$kind:${recent?.optString("pl").orEmpty()}:$vodId"
        // 3.5.2: bloccato solo per poco dopo un ritorno da VLC fallito, non per tutta la sessione (VlcBack)
        // e mai durante i tentativi automatici dopo un ritorno da VLC fallito (niente giro senza fine ExoPlayer → VLC → ExoPlayer)
        if (!VlcBack.allowed(itemKey, mono(), autoRetry = vlcRetry)) return false
        vlcKey = itemKey
        lineaVlc = occupata.colpa(mono()) // 4.1.29: VLC non sa che cosa risponde il server: glielo si dice
        val i = Intent(this, VlcActivity::class.java).putExtra("fromExo", true).putExtra(Area.EXTRA, inArea) // dopo 3 fallimenti VLC torna qui (RESULT_FAILED)
        val fallbackUrl = recent?.optString("pl")?.let { K.pl(it)?.fix(vodUrl) } ?: vodUrl
        if (live) i.putExtra("kind", "live").putExtra("cat", cat).putExtra("rowId", curId).putExtra("tsFirst", vlcTs).putExtra("occupata", lineaVlc)
        else i.putExtra("kind", kind).putExtra("id", vodId).putExtra("title", vodTitle)
            .putExtra("sub", vodSub).putExtra("url", fallbackUrl)
            .putExtra("pos", maxOf(player?.currentPosition ?: 0L, lastGoodPos))
            .putExtra("recent", recent?.toString().orEmpty()).putExtra("queue", rebaseQueue(queue).toString())
        event(problem, if (vlcTs) "lista HLS rotta: TS in VLC" else "passato a VLC", if (freeze) "applicato" else "risolto", problemErr)
        problem = ""
        sendEvents()
        // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
        vlcHandoff = true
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

    /* 4.1.38 ([FilmFix]): un'altra copia dello stesso film o episodio */
    private var filmHttp = 0
    private var filmSlots = 0
    /** le copie da provare; null = non ancora cercate */
    private var filmCopies: ArrayList<String>? = null
    /** l'indirizzo del film scelto, finché se ne sta provando una copia */
    private var filmHome = ""
    private var filmHomeId = ""
    private fun filmReset() { filmHttp = 0; filmSlots = 0; filmCopies = null; filmHome = "" }

    private fun filmCopy(): Boolean {
        if (live || inArea || vodId.isEmpty()) return false
        val c = filmCopies
        if (c == null) {
            // si cerca una volta sola per film; intanto il cliente vede la rotellina. Il film che non va si lascia subito
            filmCopies = ArrayList()
            val my = tuneSeq; val id = vodId; val k = recent?.optString("group").orEmpty().ifEmpty { vodId }; val sub = vodSub; val st = kind; val here = vodUrl; val home = filmHome
            showSpin()
            App.main.removeCallbacks(retryR)
            if (!firstReady) try { player?.stop() } catch (_: Exception) {}
            bg {
                val found = (listOf(home) + Play.copies(st, k, sub)).filter { it.isNotEmpty() && it != here }.distinct()
                ui {
                    if (isFinishing || stopped || player == null || my != tuneSeq || id != vodId || problem.isEmpty()) return@ui
                    filmCopies = ArrayList(found)
                    if (!filmNext()) { fixAt = 0L; recover("error", problemErr) }
                }
            }
            return true
        }
        return filmNext()
    }
    /** la prossima copia, dallo stesso minuto; falso = finite. Il passo si ripete finché ce ne sono */
    private fun filmNext(): Boolean {
        val c = filmCopies ?: return false
        if (c.isEmpty()) return false
        if (filmHome.isEmpty()) { filmHome = vodUrl; filmHomeId = vodId }
        vodUrl = c.removeAt(0)
        if (c.isNotEmpty() && step > 0) step--
        lastAction = "altra copia dello stesso film"
        fixAt = mono()
        forceHls = false; forceHlsOk = false
        startUrl((player?.currentPosition ?: 0L).takeIf { it > 0L } ?: lastGoodPos.takeIf { it > 0L } ?: startPos.coerceAtLeast(0L))
        return true
    }

    private fun applyFix(a: String): Boolean = when (a) {
        "other" -> switchOther()
        "copy" -> filmCopy()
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
                for (r in arrayOf(retryR, slotR)) App.main.removeCallbacks(r) // 4.1.29: con la linea occupata una riprova era già in programma: apriva il canale due volte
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
                    if (mark) PortalReach.note(p.id, "canale") // ROTAX visibile: il cambio si vede nel pannello
                    // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
                    startUrl(if (live) null else player?.currentPosition)
                    true
                }
            }
        }
        "lighter" -> if (switchLighter(byLine = problem == "stall")) { lastAction = "versione più leggera"; true } else capHls(byLine = problem == "stall")
        // cuscinetto un gradino più largo per il resto del canale (+2 s per gradino, fino a +6 s)
        "cushion" -> if (cushionExtra >= 3 || fixedStart()) false else { cushionExtra++; lastAction = "cuscinetto più largo"; true }
        else -> false
    }

    /* ---------------- 4.0.0 «Wi-Fi debole» (vedi WifiWatch) ---------------- */
    private var wifiNextAt = 0L
    /** ogni 30 s: segnale; nei canali HLS a più qualità, con il Wi-Fi debole, un gradino più in basso SENZA ricaricare (CapMeter) */
    private fun checkWifi() {
        val now = mono()
        if (now < wifiNextAt) return
        wifiNextAt = now + WifiWatch.CHECK_MS
        val type = try { Net.type() } catch (_: Throwable) { "" }
        val r = try { Net.rssi() } catch (_: Throwable) { 0 }
        if (WifiWatch.sample(type, r)) wifiInfo(if (WifiWatch.weakNow) "Wi-Fi debole" else "Wi-Fi di nuovo buono", "segnale $r dBm")
        val p = player
        // film e serie non si toccano; «Massima» scelta dal titolare: la qualità non scende; una qualità sola (TS): niente da fare
        val can = live && p != null && fmt == "hls" && Remote.player("p.quality", "auto") != "max"
        if (!WifiWatch.weakNow || !can) {
            if (WifiWatch.capBps > 0L) { WifiWatch.setCap(0L); if (live) wifiInfo("qualità di nuovo libera", "segnale $r dBm") }
            return
        }
        if (WifiWatch.capBps > 0L || p == null) return
        val br = p.videoFormat?.bitrate ?: return
        if (br <= 0) return
        val lower = p.currentTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
            .flatMap { g -> (0 until g.length).map { g.getTrackFormat(it).bitrate } }.filter { it in 1 until br }.maxOrNull() ?: return
        val cap = WifiWatch.capFor(br, lower, Players.abrFraction)
        if (cap <= 0L) return
        WifiWatch.setCap(cap)
        wifiInfo("qualità un gradino più bassa, senza ricaricare", "segnale $r dBm")
    }
    /** una decisione dell'app per il pannello («info»: non è un errore e non conta come blocco per Velocizza) */
    private fun wifiInfo(action: String, why: String) {
        try {
            Telemetry.add(JSONObject().put("t", System.currentTimeMillis()).put("problem", "info").put("action", action).put("outcome", "applicato")
                .put("err", why).put("title", eventTitle()).put("id", eventId()).put("k", if (live) "live" else kind).put("engine", "exo").put("fmt", fmt))
        } catch (_: Throwable) {}
    }

    /** HLS a più qualità senza versioni sorelle: tetto ABR al 70 % del bitrate in uso (sotto il tetto l'ABR resta attivo) */
    private fun capHls(byLine: Boolean): Boolean {
        if (byLine && stabFast()) return false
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
    private fun eventTitle(): String = if (inArea) Area.NAME else if (live) (baseRow ?: row)?.s("name") ?: "" else vodTitle
    private fun eventId(): String = if (inArea) "" else if (live) (baseRow ?: row)?.s("k") ?: "" else vodId
    /** chiave del canale per il formato (FmtPref): playlist + canale, uguale per tutte le versioni. Con «Formato TV in diretta»
     *  su HLS gli indirizzi sono al contrario (0 = m3u8): chiave a parte, così i ricordi di «Automatico» non si mescolano */
    private fun fmtKey(): String = (row?.s("pl") ?: "") + "|" + stallKey() + (if (Remote.liveFmt() == "hls") "|hls" else "")
    /** voci del pannello «o.startAlt» / «o.startNa» (secondi; 0 = mai). 3.5.2: assenti = mai e 10, mai sotto i 10 s (come la 3.4.59) */
    private fun startAltSec(): Int = StartGuard.altSec(Remote.rc().optInt("o.startAlt", StartGuard.ALT_DEF)).let { val n = Remote.startSec(); if (it > 0 && n > 0) StartGuard.secNa(it, n) else if (it > 0 && Players.mtMode()) StartGuard.mtNa(it) else it }
    // 3.5.3: con la scorta «Come MirkoTeam» il canale parte dopo ~8 s di video: l'«avvio lento» non deve scattare mentre la
    // scorta si riempie (altrimenti cambierebbe formato o server a un canale che sta per partire)
    private fun startNaSec(): Int = StartGuard.naSec(Remote.rc().optInt("o.startNa", StartGuard.NA_DEF)).let { val n = Remote.startSec(); if (it > 0 && n > 0) StartGuard.secNa(it, n) else if (it > 0 && Players.mtMode()) StartGuard.mtNa(it) else it }

    /**
     * Canale che non parte (StartGuard, portato dal Player il 6 dicembre 2026): finché non c'è né «pronto» né un'immagine,
     * 3.5.2: niente prima di 10 s (come la 3.4.59); a 10 s è «avvio lento» e parte la scala dei rimedi (prima l'altro formato,
     * poi il server di riserva). I secondi si contano da ogni apertura (startUrl): ogni passo della scala ha i suoi 10 s. Mai per
     * le radio (arrivano a «pronto» senza immagine). Se il flusso era stato portato in https, prima di tutto si torna all'http.
     */
    /** 4.0.9 (UhdMemo): versione UHD in difficoltà → FHD dello stesso canale, e il canale resta FHD per 12 ore su questa TV */
    private fun uhdToFhd(why: String): Boolean {
        if (!live) return false
        val r = row ?: return false
        if (r.l("q").toInt() < 4) return false
        val key = (baseRow ?: r).s("k")
        if (!switchOther(first = true)) return false
        UhdMemo.remember(key)
        event("freeze", "UHD → FHD ($why)", "applicato", why)
        return true
    }

    /** 4.0.7 (StartCap): al massimo 15 secondi dalla scelta del canale, prima un'altra versione, poi «Canale non disponibile» */
    /** una volta al secondo: il video è andato avanti? ([Diario]) */
    private fun checkDiario() {
        val p = player ?: return
        val now = mono()
        val c = p.videoDecoderCounters
        c?.ensureUpdated()
        val n = c?.renderedOutputBufferCount ?: 0
        val pos = p.currentPosition
        val fps = p.videoFormat?.frameRate ?: 0f
        // radio e immagini fisse: conta il tempo che va avanti, non i fotogrammi
        val plain = (fps > 0f && fps <= 5f) || (p.playbackState == Player.STATE_READY && hasVideoTrack() == false)
        // 4.1.23: finché il canale nuovo non si apre a video c'è ancora quello di prima: non è lui che va avanti
        val moving = !diaWait && p.isPlaying && pos != diaPos && (n != diaN || plain)
        val how = if (!p.isPlaying) Diario.SPIN else if (n <= 0 || !chanShown) Diario.BLACK else Diario.STILL
        diaN = n; diaPos = pos
        // ultimi secondi di un film: la traccia video finisce spesso prima dell'audio
        val tail = !live && p.duration > 0 && p.duration - pos < 10_000
        // la pausa è del cliente; il cuscinetto ferma il lettore da solo e per chi guarda è una rotellina
        val on = (p.playWhenReady || cushioning) && !(seeking && !live) && !blocked && !kicked && !tail && !(diaWait && msg.visibility == View.VISIBLE)
        // il messaggio è a video. 4.1.23: se il cliente ha già scelto un altro canale era di quello di prima, non del nuovo
        if (gaveUp && !diaWait) { diaLeave("non disponibile", now); return }
        if (occupata.scritta) return // 4.1.29: i tentativi dietro la scritta della linea occupata non sono altri blocchi: uno solo, già chiuso qui sopra
        if (!moving && Net.type() == "none") diario.error("internet di casa assente")
        // 4.1.27 «l'app lo dice» ([Visti.tick]): il diario va avanti come sempre; il blocco appena visto (3 secondi) si conta subito, come
        // nella 4.1.24, oppure si tiene da parte se il passaggio all'HLS fatto dall'app è partito o è la prossima cosa ([vistiState], e questo
        // controllo ha contato un secondo fermo). Con «x.fermo» spenta si conta sempre subito
        if (live) Regole.second(on, false) // 4.1.31: con le regole nuove i blocchi sono di più? ([Regole.Prova]): qui i secondi, sotto i blocchi
        if (fermo && modePlayed) visti.played()
        val s = visti.tick(diario, now, on, moving, how, fermo, fermo && frzTick, vistiState(n), modeFrozen, chanShown,
            (n - fermoN0.coerceAtLeast(0)).coerceAtLeast(0), blocked || kicked, vistiLate())
        s.ep?.let { seen(it, s.row) }
        if (!s.seen) return
        if (live && Net.type() != "none") Regole.second(false, true)
        /* 4.1.23: il blocco si conta mentre il cliente lo sta vedendo (3 secondi), non quando è finito: così se sono troppi la versione più
           leggera si apre a canale fermo, mai sopra un'immagine ripartita né in pausa, e la riapertura resta dentro lo stesso blocco. La
           rotellina di una discesa appena fatta dall'app non conta */
        if (live && !(ritorno.trying && !firstReady)) { modeEps.add(now); modeLighter("${modeEps.size} blocchi in 5 minuti") }
    }

    /** «l'app lo dice»: il primo rimedio adesso sarebbe il passaggio all'HLS fatto dall'app ([Visti.state])? [n] = fotogrammi mostrati dal
     *  lettore: contano come in [checkMode] per [Fermo.first], anche quelli dell'anteprima */
    private fun vistiState(n: Int): Boolean = fermo && Visti.state(urlIdx == fermoStartIdx, fermoTs(), fermoOtherHls(), fermoHits, fermoRestUntil, fermoFmt.left,
        modePlayed, if (loan != null) n else (n - fermoN0.coerceAtLeast(0)).coerceAtLeast(0), fermoAnswer, fermoNoted)
    /** dopo quanto dal cambio l'HLS messo dall'app «è partito piano»: chi va via più tardi di così, senza immagine, lascia un blocco vero */
    private fun vistiLate(): Long = if (fermo) FermoFmt.lateMs(modeStartMs()) else 0L

    /** il cliente lascia il canale ([how]: «cambiato canale», «uscito»), l'app si arrende («non disponibile») o passa a VLC: il diario chiude
     *  il blocco in corso, [Visti.leave] dice com'è finito (vero, o lasciato a metà mentre l'app passava all'HLS) e parte la sua riga */
    private fun diaLeave(how: String, now: Long = mono()) {
        val c = player?.videoDecoderCounters
        c?.ensureUpdated()
        val s = visti.leave(diario, now, how, vistiState(c?.renderedOutputBufferCount ?: 0), blocked || kicked, vistiLate())
        s.ep?.let { seen(it, s.row) }
    }

    /** un blocco visto dal cliente, finito: una riga per il pannello, con quello che serve a capirne la causa. [row] = «l'app lo dice»: il
     *  blocco curato dall'HLS dell'app, o lasciato a metà, lo dice in coda al motivo ([Visti.Row]); null = la riga di sempre */
    private fun seen(e: Diario.Ep, row: Visti.Row? = null) {
        if (live && e.kind == Diario.START && e.end != "ripartito" && Net.type() != "none") Regole.second(false, true) // 4.1.31: canale che non è partito
        try {
            val f = player?.videoFormat
            val o = JSONObject().put("t", System.currentTimeMillis()).put("problem", "block").put("outcome", e.end).put("action", row?.action ?: e.kind).put("err", row?.err ?: e.why)
                .put("dur", Math.round(e.ms / 1000.0)).put("tries", e.tries).put("title", eventTitle()).put("id", eventId()).put("k", if (live) "live" else kind)
                .put("engine", "exo").put("fmt", fmt).put("line", Line.line()).put("dev", Line.device()).put("net", Net.type()).put("rssi", Net.rssi())
            if (f != null && f.height > 0) o.put("res", "${f.width}x${f.height}").put("codec", codecName(f.sampleMimeType ?: ""))
            if (decoderName.isNotEmpty()) o.put("dec", if (swDecoder()) "sw" else "hw")
            if (Line.bw > 0) o.put("bw", Math.round(Line.bw / 100_000.0) / 10.0)
            // 4.1.25, film e serie: Mbps ricevuti durante il blocco e Mbps che servivano per non fermarsi (misurati, vedi [blkMeasure])
            if (!live && blkMeasAt > 0L && mono() - blkMeasAt < e.ms + 15_000L) {
                if (blkBw > 0.0) o.put("bw", Math.round(blkBw * 10.0) / 10.0)
                val need = Film.needMbps(blkBw, blkQ)
                if (need > 0.0) o.put("br", Math.round(need * 10.0) / 10.0)
                if (filmOn) o.put("film", 1)
            }
            if (live) o.put("var", variantLabel())
            if (App.memTight) o.put("mem", 1)
            Telemetry.add(o)
        } catch (_: Throwable) {}
    }

    /* ---------------- 4.1.29 il pannello interviene durante la visione ([Intervento]) ---------------- */
    private val intervento by lazy { Intervento(voci = if (live) Intervento.VOCI_LIVE else Intervento.VOCI_FILM) }
    /** da quando il lettore si è arreso e resta la scritta (0 = no) */
    private var arresoDa = 0L

    /** quello che il cliente vede adesso, in secondi di rotellina, immagine ferma o nero (0 = va tutto bene, o non è colpa del canale: pausa,
     *  limite di visioni, linea in uso altrove, VPN, internet di casa assente) */
    private fun guaioSec(now: Long): Int {
        if (gaveUp) { if (arresoDa == 0L) arresoDa = now } else arresoDa = 0L
        if (player == null || blocked || kicked || stopped || isFinishing || diaWait || vlcHandoff || posto.aspetta || occupata.scritta) return 0
        if (Vpns.gateClosed()) return 0
        if (gaveUp) return if (now - arresoDa < Intervento.ARRESO_MS) ((now - arresoDa) / 1000L).toInt() + 1 else 0
        if (filmPaused()) return 0 // 4.1.38: film in pausa per volere del cliente
        if (annuncio.zitto) return 0 // un'altra scritta (canale tolto, solo https): riaprire non cambia niente
        val ms = maxOf(diario.nowMs(now), diario.avvioMs(now).takeIf { it >= Intervento.AVVIO_MS } ?: 0L)
        return if (ms > 0L && Net.type() != "none") (ms / 1000L).toInt() else 0
    }

    private fun checkIntervento() {
        val now = mono()
        val guaio = guaioSec(now) > 0
        if (intervento.avvisa(guaio)) Pulse.beat(true) // il pannello lo sa subito, nei limiti di sempre (un battito ogni 15 secondi)
        if (intervento.tocca(guaio && !cushioning, now)) riapriNuove() // 4.1.38: mentre un film carica la sua scorta non si ricomincia
    }

    /** 4.1.38: come [riapriNuove], per un film o una serie: dallo stesso minuto, con il lettore scelto adesso dal pannello */
    private fun riapriFilm() {
        vodHere()
        if (Remote.engine(kind) == "vlc") {
            savePos(true)
            try { player?.stop() } catch (_: Exception) {}
            startActivity(Intent(this, VlcActivity::class.java).putExtra("kind", kind).putExtra("id", vodId).putExtra("title", vodTitle).putExtra("sub", vodSub).putExtra("url", vodUrl)
                .putExtra("pos", startPos).putExtra("recent", recent?.toString().orEmpty()).putExtra("queue", queue.toString()).putExtra(Area.EXTRA, inArea))
            finish()
            return
        }
        giveUps = 0; vlcRetry = false; step = 0; lastKind = ""; problem = ""; fixAt = 0L
        msg.visibility = View.GONE
        rebuildPlayer()
        startVod()
    }

    /** le impostazioni sono appena cambiate e il canale è fermo: si riapre una volta con quelle nuove */
    private fun riapriNuove() {
        wifiInfo(Intervento.RIGA, intervento.cambiate())
        for (r in arrayOf(retryR, slotR, giveUpR, netWaitR)) App.main.removeCallbacks(r)
        if (!live) { riapriFilm(); return }
        if (Play.liveVlc()) {
            // il pannello ha scelto VLC: si continua là, sullo stesso canale. Prima si lascia il collegamento con il fornitore
            try { player?.stop() } catch (_: Exception) {}
            if (live) setResult(RESULT_OK, Intent().putExtra("ch", curId).putExtra("chK", baseRow?.s("k") ?: ""))
            startActivity(Intent(this, VlcActivity::class.java).putExtra("kind", "live").putExtra("cat", cat).putExtra("rowId", curId).putExtra("byTs", Play.liveByTs()).putExtra(Area.EXTRA, inArea))
            finish()
            return
        }
        giveUps = 0; vlcRetry = false
        pickAt = mono(); pickShown = false; pickOther = false; frzOther = false // di nuovo i secondi di sempre per partire
        if (intervento.cambiate().contains("nome")) rebuildPlayer() // 4.1.38: il nome verso il server si legge quando nasce il lettore
        tune(curId, retry = true)
    }

    override fun onStateChanged() {
        super.onStateChanged()
        intervento.arriva(if (live) Play.firma(Intervento.VOCI_LIVE) else Play.firmaFilm(kind), mono()); checkIntervento()
    }

    /** 4.1.29: fin qui il canale non aveva colpa (internet di casa o VPN obbligatoria assenti): i secondi si contano da questo momento */
    private var capFrom = 0L
    /** 4.1.29: si riapre dopo un'attesa (la rete è tornata, «Riprovo da solo»): il canale ha di nuovo i suoi secondi per partire. Prima si
     *  contavano dalla scelta del cliente, e la riprova si chiudeva dopo un secondo. [other] = l'altra versione non si prova più */
    private fun capAgain(other: Boolean) { if (pickAt > 0L && !pickShown) { pickAt = mono(); pickOther = other } }

    private fun checkCap() {
        if (!live || player == null || blocked || kicked || gaveUp || pickAt == 0L) return
        val now = mono()
        // 4.1.3: partito solo con un'immagine vera (o una radio), non appena il flusso risponde (StartCap.shown)
        if (StartCap.shown(chanShown, firstReady, hasVideoTrack())) pickShown = true
        val buf = if (bufferingSince > 0L) now - maxOf(bufferingSince, capFrom) else 0L
        // 4.1.29 ([Nero]): l'altro formato appena messo ha qualche secondo prima che si provi un'altra versione. I 12 secondi in tutto restano
        // (e così il formato imparato, se la linea lo ha rifiutato e lo si è appena riaperto)
        val che = StartCap.decide(now - maxOf(pickAt, capFrom), pickShown, pickOther || (neroOn && nero.holds(now)) || (neroMine() && now - startAt < Nero.HOLD_MS), buf)
        // 4.1.29: senza internet, o con la VPN obbligatoria giù, resta la scritta giusta: «Canale non disponibile» era falso, anche nel pannello
        if (che.isNotEmpty() && (Net.type() == "none" || Vpns.gateClosed())) { capFrom = now; return }
        when (che) {
            "other" -> {
                pickOther = true
                val wasUhd = (row?.l("q") ?: 0L) >= 4L; val ukey = (baseRow ?: row)?.s("k").orEmpty()
                if (switchOther(first = true)) { if (wasUhd) UhdMemo.remember(ukey); event("stall", "altra versione del canale (${StartCap.OTHER_MS / 1000} s)", "applicato", "avvio oltre ${StartCap.OTHER_MS / 1000} s") }
                // 4.1.29: finché decidono i 5 secondi, o il canale sta partendo, l'altro formato non si mette alla cieca: si riguarda fra un secondo ([Nero.waits])
                else if (neroWaits(now, now - maxOf(pickAt, capFrom))) pickOther = false
                // 4.1.29: non se il server ha appena detto che l'altro formato non c'è, o se qui lo si è già provato e non andava ([Ricordo.tried]): il
                // primo può ancora partire, e così ricominciava da capo. E nemmeno se a 5 secondi lo si è già cambiato: era un giro in più, e due righe
                // (solo finché non si è visto niente: su un canale che andava e si ferma il cambio di sempre resta)
                else if ((pickShown || !nero.used) && !(fermoAnswer == Fermo.NO && neroSure) && !Ricordo.isSlow(fermoKey(), neroSig) && !Ricordo.wasTried(fermoKey(), neroSig) && applyFix("alt")) event("stall", "formato alternativo (${StartCap.OTHER_MS / 1000} s)", "applicato", "avvio oltre ${StartCap.OTHER_MS / 1000} s")
            }
            // 4.1.1: la scritta dice i secondi veri (dalla 4.0.8 sono 8, la scritta era rimasta «15 s»)
            "stop" -> capStop(if (pickShown) "fermo da ${StartCap.CAP_MS / 1000} s" else "non parte in ${StartCap.CAP_MS / 1000} s")
        }
    }

    /** tracce del flusso: true = c'è il video, false = solo audio (radio), null = non ancora note */
    private fun hasVideoTrack(): Boolean? = try { player?.currentTracks?.groups?.let { g -> if (g.isEmpty()) null else g.any { it.type == C.TRACK_TYPE_VIDEO } } } catch (_: Throwable) { null }

    /** 4.0.7: il canale non va: ci si ferma con il messaggio chiaro, niente altri tentativi da soli (OK riprova, o si cambia canale) */
    private fun capStop(why: String, text: String = Unavail.MSG + "\n(OK per riprovare)") {
        val p = player ?: return
        // 4.1.29: il canale non parte perché la linea è già in uso: lo dice il server, e lo si dice al cliente ([Occupata])
        if (occupata.colpa(mono())) { lineBusy(why); return }
        lineOver()
        if (imparato >= 0 && !modeShown) { if (mioAt == 0L) Ricordo.forget(fermoKey()); imparato = -1 } // 4.1.29: nemmeno il formato che andava bene l'ultima volta (se il server lo rifiutava può essere la linea: resta)
        event(problem.ifEmpty { "stall" }, "canale non disponibile ($why)", "non risolto", problemErr.ifEmpty { why })
        problem = ""; fixAt = 0L; lastKind = ""
        bufferingSince = 0L
        gaveUp = true
        giveUps = GiveUp.MAX
        hideSpin()
        for (r in arrayOf(retryR, slotR, giveUpR)) App.main.removeCallbacks(r) // 4.1.29: anche [slotR]: il canale ripartiva dietro la scritta, e al pannello arrivava due volte
        askBasta()
        try { p.stop() } catch (_: Exception) {}
        Filo.presto()
        standDown() // 4.1.29: davanti alla scritta nessuno sta guardando
        Players.openEnd()
        showMsg(text)
    }

    private fun checkStartGuard() {
        val p = player ?: return
        if (!live || blocked || kicked || gaveUp || cushioning || chanStartAt == 0L || firstReady || chanShown || guardNaDone) return
        val st = p.playbackState
        if (st == Player.STATE_IDLE || st == Player.STATE_ENDED) return
        val now = mono()
        val canAlt = problem.isEmpty() && urls.size > 1 && FmtPref.nextAlt(fmtKey(), urlIdx, now, urls.size) != null
        val what = StartGuard.decide(now - chanStartAt, firstReady, chanShown, startAltSec(), startNaSec(), startAltDone, canAlt)
        if (what.isEmpty() || neroWaits(now, now - chanStartAt)) return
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
                if (problem == "stall" && !longStall) { event(problem, lastAction.ifEmpty { "nessuna" }, "applicato", problemErr); problem = ""; fixAt = 0L }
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
    private fun switchOther(first: Boolean = false): Boolean {
        if (!live) return false
        val r = row ?: return false
        if (baseRow?.l("_id") != curId) return false // nel frattempo il cliente ha cambiato canale
        val cur = r.l("_id")
        badVariants.add(cur)
        val vs = variants.map { VariantPick.V(it.id, it.q, it.hevc) }
        val next = (if (first) VariantPick.firstTry(vs, cur, r.l("q").toInt(), r.l("hevc") == 1L, badVariants) else VariantPick.other(vs, cur, r.l("q").toInt(), r.l("hevc") == 1L, badVariants)) ?: return false
        lastAction = "altra versione del canale"
        stayReduced = true // quella di prima è guasta: non ci si torna da soli
        // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
        tune(next, variant = true)
        return true
    }

    private fun lighterThan(r: Db.Row): Db.Variant? {
        if (quietId > 0L && mono() >= quietUntil) { badVariants.remove(quietId); quietId = 0L }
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
        if (byLine && stabFast()) return false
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
     * 4.1.27: con «Partite fluide» si misura anche se il riquadro è spento dal pannello (il riquadro resta spento: [resRefresh]); per lo
     * schermo contano le letture di un secondo, non la media ([FluidFps]), e con la voce accesa anche i fotogrammi saltati ([Fluid.rate]).
     */
    private fun measureFps() {
        val p = player
        if (p == null || (!resOn() && !(live && Fluid.now())) || (p.videoFormat?.frameRate ?: 0f) > 0f) { fpsN = -1; return }
        val c = p.videoDecoderCounters
        // in pausa, in caricamento o senza decoder video la lettura riparte da capo (la media resta)
        if (c == null || p.playbackState != Player.STATE_READY || !p.isPlaying) { fpsN = -1; return }
        c.ensureUpdated()
        val n = c.renderedOutputBufferCount
        val drop = c.droppedBufferCount
        val skip = c.skippedOutputBufferCount
        val now = mono()
        if (fpsN in 0..n && now > fpsT) {
            val f = Fluid.rate(n - fpsN, if (live && Fluid.now()) maxOf(skip - fpsSkip, 0) else 0, now - fpsT)
            fluidFps.read(f, dropped = drop != fpsDrop)
            if (f in 5.0..130.0) {
                val before = fpsShown()
                fpsMeas = if (fpsMeas > 0.0) fpsMeas * 0.6 + f * 0.4 else f
                // riquadro già a video: «· NN fps» compare (o cambia) appena c'è la misura
                if (fpsShown() != before && res.visibility == View.VISIBLE) resRefresh()
            }
        }
        fpsN = n
        fpsDrop = drop
        fpsSkip = skip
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
        // 4.1.10: blocchi visti dal cliente (il pannello mostra solo questi). 4.1.27 «l'app lo dice»: qui solo quelli che l'app NON ha curato da
        // sola; i curati dal suo HLS e i lasciati a metà vanno in due numeri a parte, in fondo ([Visti.counts])
        val vis = visti.counts(now)
        o.put("stallsVis", vis[0])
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
        guaioSec(now).let { if (it > 0) o.put("stuck", it) } // 4.1.29: fermo proprio adesso, da quanti secondi ([Intervento]); dalla 4.1.38 anche film e serie
        // (passo 3) i due numeri nuovi partono solo dove «l'app lo dice» è acceso ([Visti.wire]): con «x.fermo» spenta, senza profilo e nei
        // film il battito è quello della 4.1.24 campo per campo
        if (Visti.wire(fermo, vis[1], vis[2])) o.put("stallsOwn", vis[1]).put("stallsLeft", vis[2])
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
        if (live && problem != "unreach") Tune.stallNote() // per «✨ Migliora la visione»: solo l'ora, sul dispositivo
        Telemetry.add(o) // coda unica dell'app, ultimi 60, svuotata a ogni battito del pannello (Pulse) o entro un minuto
        // non è partito per un errore di rete: in silenzio si controlla se è la rete del cliente che non arriva al server (IspProbe)
        if (outcome == "non risolto" && problem != "unreach") IspProbe.check(curUrl(), err, title, eventId(), if (live) "live" else kind)
    }

    /* ---------------- diretta ---------------- */
    private fun loadIds() {
        if (inArea) { ids = longArrayOf(curId); idx = 0; return } // un PIN per ogni canale: da qui non si cambia
        val pls = K.activeIds()
        val kids = K.kids
        val favs = Store.favs("live")
        val c = cat
        val cur = curId
        bg {
            val a = Db.liveIds(c, pls, kids, favs, if (c == Db.REC) RecentLive.of(Store.recentLive(), pls) else emptyList(), cur)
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
        applyFluid() // 4.1.25 «Partite fluide». 4.1.27: canale nuovo, lo schermo resta com'è finché non si sa quante immagini ha ([checkFluid])
        if (id <= 0 || kicked) return
        // seconda verifica: canale fermato con una scritta (limite di visioni del pannello, canale che ha piantato l'app): un cambio di
        // versione deciso dall'app non lo riapre. Il cliente sceglie un altro canale, o di nuovo questo
        if (variant && blocked) return
        // cambio canale con l'aggiornamento obbligatorio ormai scaduto: si esce, nel menu c'è il blocco
        if (!variant && Updater.must()) { leave(); return }
        if (!variant) posto.basta()
        if (!variant && !retry) lineOver()
        if (!variant) {
            drainSamples.clear()
            ritorno.clear()
            badVariants.clear()
            copyRest = 0L; copyFrom = 0L
            quietId = 0L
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
        askBasta() // 4.1.29: la domanda era del canale di prima
        val ask = retry && mustAsk() // 4.1.29: tentativo da solo dopo essersi arresi: prima il permesso, poi il fornitore
        if (!variant) curId = id
        if (!variant && id != pvId) pvId = 0L // 4.1.27: quello che si sa dall'anteprima vale solo per il suo canale
        if (!variant) clearUpgraded = false
        startCushionArmed = !variant
        if (live && !variant) intervento.aperto(Play.firma(Intervento.VOCI_LIVE)) // 4.1.29: le voci con cui si apre
        mode = if (live) Modo.now() else Modo.OFF
        vero = live && Vero.now()
        fermo = live && mode != Modo.OFF && Fermo.now() // 4.1.26: i rimedi per l'immagine ferma, solo con un profilo ([Fermo])
        neroOn = live && Fermo.now() // 4.1.29: canale ancora nero dopo 5 secondi, anche senza profilo ([Nero])
        val told = if (variant || !live) null else Nero.take(id, mono()) // quello che si sa dall'anteprima dello stesso canale
        diario.longTries = if (vero) Modo.TRIES else 0 // con «x.vero» l'attesa lunga di un canale che alla fine parte resta nel diario
        // diario dei blocchi: si chiude quello del canale lasciato e se ne apre uno nuovo; un'altra versione dello stesso canale continua
        // «l'app lo dice»: il blocco tenuto da parte si giudica adesso ([diaLeave]); un'altra versione dello stesso canale lo rende vero
        // (passo 3) e si giudica PRIMA di azzerare i conti del canale lasciato: «è già andato bene per 10 secondi» ([modePlayed]) è suo. Azzerato
        // prima, un blocco lasciato sotto i 3 secondi prendeva la coda «cliente andato via» anche su un canale che andava da un pezzo, dove
        // il passaggio all'HLS non era la prossima cosa
        if (variant) { diario.reopened(""); visti.variant() } else if (!retry) { diaLeave("cambiato canale"); diario.open(mono()) }
        if (!variant) { modeFails = 0; modeMine = 0; modeDry = 0; modePlayed = false; modeShown = false; modeGood = 0; modeWait = false; modeDowns = 0; modeEps.clear(); refuseN = 0 }
        simple = live && mode == Modo.OFF && Remote.simple() // 16 dicembre 2026: la modalità semplice vale solo per la TV in diretta (film neri con «Migliora»)
        sameTries = 0
        App.main.removeCallbacks(retryR)
        App.main.removeCallbacks(slotR)
        // 4.1.29: una riprova in programma per il canale di prima (rete tornata, VPN, «riprovo da solo») apriva quello vecchio, o due volte quello nuovo
        if (!variant) for (r in arrayOf(netWaitR, giveUpR, vpnRetryR)) App.main.removeCallbacks(r)
        slotTries = 0
        denyChecked = false
        denyN = 0
        stopCushion()
        if (!occupata.scritta) msg.visibility = View.GONE
        val lent = loan?.takeIf { !adopted && !variant && it.id == id }
        if (lent == null) showSpin()
        // 4.1.24: canale scelto dal cliente che si sta aprendo: fino alla prima immagine la guida TV non chiede niente al fornitore
        if (!variant && !retry && lent == null) Players.openStart()
        if (!variant && !retry) { diaWait = lent == null; fermoGone = false; fermoLate = null } // l'anteprima allargata è già il canale scelto
        val adapt = Remote.player("o.adaptQ", "true") != "false"
        val qSet = Remote.player("p.quality", "auto")
        val lighter = QualityPolicy.lineDowngrades(adapt, qSet) && !variant && mono() < lighterUntil
        val liteMax = !variant && App.max
        // tetti della versione di partenza: dispositivo e schermo (4K, versione «a scatti» imparata) e linea (solo prove recenti)
        val dev = Line.device()
        val screen4k = Line.screen4k(this)
        val heavyCap = Line.heavyCap()
        val lineQ = QualityPolicy.lineQ(Line.net() == Line.WEAK, Line.bw, Line.bwFresh())
        val keepVariants = variants
        // 4.1.23: cambio di versione deciso dall'app dopo un aggiornamento delle liste a visione aperta: lo stesso numero può essere ormai
        // un altro canale, o nessuno. Vale solo se è ancora lo stesso canale; se no la versione che si era già aperta, o quella in onda
        val base0 = if (variant) baseRow else null
        val seenRow = if (variant) openRows[id] else null
        val mem = if (variant) seenRow ?: row else null
        // 3.5.2: versione dello stesso canale dopo il passo «server»: resta sul server scelto, non torna su quello principale lento
        val keepOrigin = if (variant && chanOriginId == curId) chanOrigin else ""
        // 4.1.29: lo stesso canale riaperto dopo un aggiornamento delle liste (tornando da Home, con OK): il numero è cambiato, la chiave no
        val k0 = if (variant) null else baseRow?.takeIf { it.l("_id") == id }?.s("k")
        // 4.1.24: thread dell'avvio dei canali ([chan]), non quello dell'archivio e delle liste
        chan {
            val r0 = Db.liveOf(id, k0).let { x -> if (base0 == null || mem == null || (x != null && VariantPick.still(x.s("k"), x.s("qkey"), x.s("pl"), seenRow?.s("k"), base0.s("qkey"), base0.s("pl")))) x else mem } ?: run {
                // le liste sono state aggiornate e questo numero non esiste più: si rilegge l'elenco dei canali
                // 4.1.27 (ritocchi), qui e nell'uscita qui sotto: il canale scelto non si apre. Dietro la scritta resta quello di prima ([fermoGone])
                ui { if (my == tuneSeq && !isFinishing) { fermoGone = true; hideSpin(); showMsg("Canale non più disponibile: elenco aggiornato, scegline un altro."); loadIds(); fermoRedo() } }
                return@chan
            }
            // un canale per adulti si apre solo dall'Area riservata, da qualunque strada arrivi il numero
            if ((r0.l("adult") > 0) != inArea) { ui { if (my == tuneSeq && !isFinishing) { fermoGone = true; hideSpin(); showMsg("Canale non più disponibile: scegline un altro."); fermoRedo() } }; return@chan }
            val vars = if (variant) keepVariants else try { Db.variants(r0) } catch (_: Exception) { emptyList() }
            var r = r0
            var full = r0
            var startReduced = false
            var fromCopy = 0L
            if (!variant) {
                // versione di partenza (QualityPolicy.start): con la linea buona quella scelta (sulle chiavette e sugli schermi
                // non 4K il FHD invece del 4K); più leggera solo con la linea debole adesso o dopo un calo recente
                val ch = QualityPolicy.V(r0.l("_id"), r0.l("q").toInt(), r0.l("hevc") == 1L)
                val st = QualityPolicy.start(ch, vars.map { QualityPolicy.V(it.id, it.q, it.hevc) }, adapt, qSet, liteMax, dev, screen4k, heavyCap, lineQ, lighter)
                if (st.full.id != ch.id) Db.one("live", st.full.id)?.let { full = it }
                // 4.0.9: questo canale in 4K si è congelato su questa TV nelle ultime 12 ore (UhdMemo): si parte dal FHD
                if (full.l("q").toInt() >= 4 && UhdMemo.isAvoided(r0.s("k"))) {
                    VariantPick.firstTry(vars.map { VariantPick.V(it.id, it.q, it.hevc) }, full.l("_id"), 4, full.l("hevc") == 1L, emptySet())
                        ?.let { id -> vars.firstOrNull { it.id == id && it.q == 3 } }?.let { Db.one("live", it.id)?.let { f -> full = f } }
                }
                r = full
                if (st.byLine) Db.one("live", st.start.id)?.let { r = it; startReduced = true }
                // 4.1.38, lista ridotta: poco fa quella scelta non partiva e un'altra copia sì: si comincia da quella
                else if (mode != Modo.OFF && Unite.now()) Unite.known(r0.s("k"), mono()).takeIf { it.isNotEmpty() }?.let { g ->
                    vars.firstNotNullOfOrNull { v -> Db.one("live", v.id)?.takeIf { it.s("k") == g } }?.let { r = it; fromCopy = it.l("_id") } }
                // 4.1.14: resta la versione che sta già andando nell'anteprima
                if (lent != null) { full = Db.one("live", lent.playId) ?: r0; r = full; startReduced = false; fromCopy = 0L }
            }
            val list = Play.liveUrls(r).let { l -> if (keepOrigin.isEmpty()) l else K.pl(r.s("pl"))?.let { Portals.keepOrigin(it, l, keepOrigin) } ?: l }
            // attesa prima dell'avvio (VPN «sempre attiva», limite di visioni del pannello): misurata e mandata al pannello («wait»)
            val w0 = mono()
            // 3.5.0: VPN «sempre attiva» non su → niente flusso, messaggio e nuovo tentativo tra 5 s (la VPN si riaccende da sola)
            // 4.1.27 (ritocchi): qui [fermoGone] NON si mette. Con la VPN obbligatoria spenta il canale di prima non va riaperto fuori dal tunnel:
            // lo ferma [checkVpn], e fra 5 secondi si riprova il canale scelto
            if (!Vpns.awaitForced()) { ui { if (my == tuneSeq && !isFinishing) { hideSpin(); showMsg(VpnGate.BLOCKED_MSG); standDown(); App.main.removeCallbacks(vpnRetryR); App.main.postDelayed(vpnRetryR, 5_000) } }; return@chan }
            // 4.0.6: canale che ha fatto piantare l'app su questa TV da meno di 30 minuti → «Canale non disponibile» (Unavail), non si carica
            // (4.1.24: solo se è successo due volte sullo stesso canale, vedi Unavail.twice)
            if (!variant) { if (inArea) Unavail.playing("", "") else Unavail.playing(r0.s("k"), r0.s("name")) }
            // 4.1.24: il limite di visioni del pannello non tiene più fermo il canale: si chiede mentre parte (più sotto, [Limite])
            // Seconda verifica: se il pannello ha appena detto «limite raggiunto» a questa TV, finché non dice sì il canale aspetta la
            // risposta come prima della 4.1.24 ([Limite.wary]): una TV oltre il limite non riapre il collegamento con il fornitore a ogni scelta
            val bad = !variant && Unavail.isBad(r0.s("k"))
            val first = !variant && !bad && (Limite.wary() || ask)
            val block = if (variant) null else if (bad) Unavail.MSG else if (first) Limite.first(if (inArea) "" else r0.s("k"), "live", if (inArea) Area.NAME else r0.s("name")) else null
            val waited = mono() - w0
            ui {
                if (isFinishing || my != tuneSeq || player == null) return@ui
                if (variant && blocked) return@ui // cambio di versione preparato prima del «no» del pannello: non riapre il canale
                waitMs = waited
                if (!variant) {
                    if (r0.l("_id") != id) { curId = r0.l("_id"); loadIds() }
                    baseRow = r0
                    // «l'app lo dice»: canale scelto a schermo intero, per la «terza volta di fila» ([Fila]): FHD, HD e SD sono lo stesso canale
                    visti.chosen(if (fermo) Fila.key(r0.s("pl"), r0.s("qkey"), r0.s("k")) else "")
                    variants = vars
                    fullId = full.l("_id")
                    reduced = startReduced
                    reducedByLine = startReduced
                    reducedAt = if (reduced) mono() else 0L
                    stayReduced = fromCopy > 0L
                    copyFrom = fromCopy
                    tryingFull = false
                    stalls.clear()
                    progs = emptyList()
                    // l'avviso si dà una volta sola, non a ogni cambio canale
                    if (startReduced && !reducedNoticed) { reducedNoticed = true } // 3.5.9 (il titolare: «togli solo i messaggi che vede il cliente»): il rimedio resta, in silenzio (registro del pannello)
                }
                row = r
                if (!variant) openRows.clear()
                openRows[r.l("_id")] = r
                urls = list
                // formato buono di recente per QUESTO canale (ts o m3u8), saltando quelli falliti da poco (FmtPref); di serie il primo (TS)
                // 10 dicembre 2026: con «Formato TV in diretta» su TS o HLS si parte sempre dal formato scelto (il primo)
                // 4.1.24: con «x.vero» sempre dal formato scelto (il primo): un formato andato bene un'altra volta non sposta il canale
                // 4.1.27: e così anche con [fermo]: ogni apertura parte dall'indirizzo normale
                urlIdx = if (Remote.liveFmt() != "auto" || vero || fermo) 0 else FmtPref.startIdx(fmtKey(), mono(), list.size).coerceIn(0, (list.size - 1).coerceAtLeast(0))
                // 4.1.29 ([Ricordo]): l'ultima volta, con l'app ancora aperta, questo canale era partito solo con l'altro formato: si comincia da lì
                neroSig = urls.firstOrNull()?.let { Ricordo.sig(Remote.liveFmt(), it) } ?: ""
                val buono = if (neroOn) Ricordo.start(fermoKey(), neroSig, urls.map { Players.isHls(it) }) else 0
                if (buono > 0) urlIdx = buono
                if (lent != null && loan === lent) PvLend.urls(list, lent.url).let { urls = it.first; urlIdx = it.second }
                if (!variant) startAltDone = false
                altTried = 0
                forceHls = false; forceHlsOk = false
                hlsBrokenDone = false
                behindLive = 0
                if (GiveUp.resetsCount(variant, retry)) { giveUps = 0; App.main.removeCallbacks(giveUpR); pickAt = mono(); pickShown = false; pickOther = false; frzOther = false }
                else if (retry) capAgain(other = pickOther) // 4.1.29: l'attesa del permesso e della VPN non è colpa del canale
                if (!inArea) Store.setLastLive(curId, r0.s("k"))
                showLiveInfo(baseRow ?: r)
                blocked = block != null
                if (block != null) { player?.stop(); hideSpin(); Players.openEnd(); limitOk = false; standDown(); if (bad) showMsg(block) else waitSeat(block); return@ui }
                if (urls.isEmpty()) { player?.stop(); hideSpin(); Players.openEnd(); limitOk = false; standDown(); showMsg("Indirizzo del canale non valido."); return@ui }
                // 4.1.26: canale scelto dal cliente: l'immagine vista fin qui era del canale di prima
                if (!variant) modeShown = false
                // 4.1.27 ([HlsNo]): nell'anteprima, o in questa stessa visione, l'HLS del canale non si è aperto: non si ricomincia da lì
                // 4.1.29: e lo stesso per un TS rimasto nero nell'anteprima, dove si è già passati all'HLS ([Nero])
                val alt = if (fermo) urls.indexOfFirst { Players.isHls(it) != Players.isHls(urls[0]) } else -1
                val ts = if (Players.isHls(urls[0])) alt else -1
                val pass = alt > 0 && !variant && pvId > 0L && pvWhy.isNotEmpty()
                val dead = ts > 0 && variant && fermoDead
                // 4.1.29: nell'anteprima l'altro formato è andato davvero ([Nero.kept]): qui è lui quello del canale, non un rimedio «in prova». Prima, dopo
                // tre inciampi, si tornava al formato che nell'anteprima non si era mai visto
                val kept = pass && told?.kept == true
                if (kept) urlIdx = alt else if (pass) urlIdx = 0 else if (dead) urlIdx = ts
                // senza profilo: nell'anteprima si era già sull'altro formato
                else if (!fermo && lent == null && (told?.swapped == true || told?.kept == true)) urls.indexOfFirst { Players.isHls(it) != Players.isHls(urls[0]) }.let { if (it > 0) urlIdx = it }
                imparato = if (kept || (buono > 0 && urlIdx == buono)) urlIdx else -1
                fermoOpen(variant)
                if (kept) neroKept(pvWhy) else if (pass) fermoPassed(pvWhy) else if (dead) { fermoDead = true; fermoAnswer = Fermo.NO } else if (!variant && pvId > 0L) hlsNo.open(pvN, pvBusyAt)
                if (!variant) pvId = 0L
                // 4.1.29: i secondi di nero passati nell'anteprima contano, e una domanda già fatta non si rifà
                if (told != null && neroOn) { nero.open(told); fermoAnswer = if (kept) Fermo.NO else told.answer; neroSure = told.sure }
                // classe effettiva ricalcolata a ogni avvio di canale: se è cambiata il lettore si ricrea. Mai in un cambio di
                // versione dello stesso canale (qualità ridotta o di nuovo piena): rifare il decoder sulla stessa superficie
                // lasciava l'immagine ferma sulle chiavette; la classe nuova vale dal canale successivo
                if (!variant) ensureClass()
                // cambio di versione: resta l'ultima immagine finché arriva la nuova (niente schermo nero); fra i canali no
                pv.setKeepContentOnPlayerReset(variant)
                val held = variant && mode != Modo.OFF && player?.playWhenReady == false // 4.1.23: pausa premuta mentre l'app cambiava versione: resta in pausa
                if (!variant) annuncio.nuovo() // 4.1.29: quello di prima non si ridice più
                startUrl()
                if (held) player?.playWhenReady = false
                if (!variant) {
                    limitOk = false
                    if (!inArea) loadEpg(r0, my)
                    // 4.1.24: limite di visioni del pannello, a canale già partito e una volta per canale (l'anteprima l'ha già chiesto).
                    // Il pannello viene a sapere che cosa si guarda solo dopo il suo sì (subito, se l'abbonamento non ha un limite): una
                    // TV rifiutata non deve risultare in visione, o fa rifiutare quella che guardava davvero ([Limite]).
                    // Le risposte valgono per il canale scelto, anche se nel frattempo l'app ne ha cambiato la versione
                    val asked = curId
                    val yes: () -> Unit = {
                        if (curId == asked && !isFinishing && !stopped && !blocked && !kicked && player != null) {
                            limitOk = true
                            // la guida può essere arrivata prima del sì: il titolo in onda va con lo stesso annuncio
                            announce(Pulse.Watch("live", if (inArea) "" else EpgRows.onAir(System.currentTimeMillis(), progs)?.title ?: "", r0.s("name"), r0.s("k"), "", r0.s("pl")))
                        }
                    }
                    // [first]: il sì è già arrivato qui sopra, prima dell'avvio
                    if (first) yes() else Limite.ask(if (inArea) "" else r0.s("k"), "live", if (inArea) Area.NAME else r0.s("name"), allowed = yes) { no -> if (curId == asked) panelBlock(no) }
                }
            }
        }
    }

    private fun startUrl(pos: Long? = null) {
        // 4.1.14: il lettore dell'anteprima vale solo per il canale già partito: per riaprire qualcosa se ne crea uno di questa schermata
        if (loan != null && adopted) { releasePlayer(); newPlayer() }
        else if (!builtRight()) rebuildPlayer() // 4.1.26: il canale vuole un'altra lettura del TS o un'altra decodifica ([Fermo])
        modeWait = false; modeFrozen = 0; modeN = -1; modeBuf = -1L; modeBufAt = 0L; diaN = -1
        modeGood = 0; diaWait = false
        fermoLate = null // (passo 2) si riapre: un guaio tenuto da parte per il canale di prima non serve più
        fermoN0 = -1; fermoBlind = 0; modeQ = 0; modeD = 0
        fermoSoftSec = 0 // il tempo per vedere se la decodifica software è fluida si conta da ogni apertura
        val p = player ?: return
        if (blocked || kicked) return
        if (Vpns.gateClosed()) { vpnDown(); return } // 4.1.29: nessuna riapertura (OK, rete tornata, tentativi da soli) esce dal tunnel, nemmeno per un secondo
        val u = if (live) urls.getOrNull(urlIdx) else vodUrl
        if (u.isNullOrEmpty()) return
        stopCushion()
        fmt = if (Players.isHls(u, forceHls)) "hls" else if (live) "ts" else "vod"
        fermoMoveSec = 0; fermoBytes0 = FilmMeter.bytes.get(); fermoPlayAt = 0L; fermoOpenIdx = urlIdx; fermoEarly = false
        bwMs = 0L; bwBytes = 0L
        WifiWatch.newChannel(); wifiNextAt = mono() + 10_000L // 4.0.0: il tetto si rifà sul canale nuovo
        startAt = mono(); playStartAt = 0L; ttff = -1L; fill = -1.0; fillT0 = 0L
        stuckSec = 0; playSec = 0
        bufferingSince = startAt // il tempo di avvio si conta da qui (il lettore può restare in caricamento)
        ritorno.opened(startAt)
        firstReady = false
        gaveUp = false
        if (live) {
            // senza profilo il formato lo cambiano anche i rimedi di sempre (404, 8 secondi, scala): si tiene il conto qui, se no i secondi di nero
            // andavano avanti e facevano tornare subito al formato appena lasciato
            if (neroOn && mode == Modo.OFF && !modeShown && neroIdx >= 0 && urlIdx != neroIdx) {
                if (!nero.swapped) nero.swap(startAt, fast = false, no = neroNo)
                else { if (nero.quick) Ricordo.tried(fermoKey(), neroSig); nero.back() }
            }
            neroIdx = urlIdx; neroNo = false
            nero.opened(startAt)
            if (imparato >= 0 && urlIdx != imparato) { if (mioAt == 0L) Ricordo.forget(fermoKey()); imparato = -1 } // il formato imparato non è andato: si dimentica (non se il server lo rifiutava: può essere la linea)
        }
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
        fluidFps.reset()
        resRefresh()
        // film: si riparte dal punto in cui si era (un errore di rete non fa ricominciare da capo)
        // «tolleranza ai cali»: si riattacca solo il TS in onda ([StitchSource]); a ogni apertura si torna a velocità normale
        Solid.liveTs = if (live && fmt == "ts" && (Remote.solid() || vero)) u else ""; Solid.joins = 0; Solid.joinAt = 0L; joinsSeen = 0; Solid.alien = false
        if (p.playbackParameters.speed != 1f) p.setPlaybackSpeed(1f)
        HlsNo.opening = if (hlsHome() && neroBack(startAt)) hlsNo else null
        neroSubito()
        loan?.let { adopt(it); return }
        if (live) p.setMediaItem(Players.item(u, forceHls))
        else { vodOpen = vodId; p.setMediaItem(Players.item(u, forceHls), maxOf(pos ?: (if (p.currentPosition > 0) p.currentPosition else lastGoodPos), 0L)) }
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
        if ((p?.xt == null || sid.isEmpty()) && !Epg.ready()) return
        // 4.1.24: una richiesta alla volta, su un thread suo, e solo dopo che il canale si è aperto ([Epg.ask])
        Epg.ask(p, sid, 3, r.s("epg"), r.s("name")) { list ->
            if (isFinishing || stopped || player == null || r.l("_id") != curId) return@ask // stesso canale anche se è cambiata la versione
            progs = list
            // 4.1.27: con un buco nella guida il primo dell'elenco non è ancora cominciato: va fra i «Dopo», non sotto il nome del canale
            val now = EpgRows.onAir(System.currentTimeMillis(), list)
            subV.text = now?.title ?: ""
            info.text = (if (now == null) list.firstOrNull() else list.getOrNull(1))?.let { "Dopo · " + Ui.hm(it.start) + "  " + it.title } ?: ""
            updateTime()
            if (now != null && limitOk) announce(Pulse.Watch("live", now.title, r.s("name"), r.s("k"), "", r.s("pl")), arreso = annuncio.zitto) // prima del sì del pannello non si annuncia niente ([Limite])
        }
    }

    private fun zapBy(d: Int) {
        if (ids.isEmpty() || inArea) return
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
        if (inArea) return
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
        val c = cat
        bg {
            val ph = pls.joinToString(",") { "?" }
            val args = ArrayList(pls)
            args.add(n.toString())
            val id = try {
                Db.r.rawQuery("SELECT _id FROM live WHERE pl IN ($ph)" + " AND adult = 0 AND num = ? ORDER BY _id LIMIT 1", args.toTypedArray()).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
            } catch (_: Exception) { 0L }
            // 4.1.38: il numero di una copia nascosta ([Unite]): canale su e giù ripartono da lì, non dal canale di prima
            val giro = if (id > 0 && Unite.now() && id !in ids) try { Db.liveIds(c, pls, K.kids, Store.favs("live"), if (c == Db.REC) RecentLive.of(Store.recentLive(), pls) else emptyList(), id) } catch (_: Exception) { null } else null
            ui {
                if (id <= 0) { Ui.toast("Canale $n non trovato"); return@ui }
                var i = ids.indexOf(id)
                if (i < 0 && giro != null) { i = giro.indexOf(id); if (i >= 0) ids = giro }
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
        val sure = vodSure; vodSure = false
        val my = ++tuneSeq // 4.1.29: Home e rientro dopo un secondo: l'apertura di prima non vale più, il film si apriva due volte
        App.main.removeCallbacks(vpnRetryR)
        posto.basta()
        if (vodOpen != vodId) lineOver() // un altro film o episodio
        showSpin()
        bg {
            val w0 = mono()
            if (!Vpns.awaitForced()) { ui { if (!isFinishing && my == tuneSeq && player != null) { hideSpin(); showMsg(VpnGate.BLOCKED_MSG); standDown(); App.main.removeCallbacks(vpnRetryR); App.main.postDelayed(vpnRetryR, 5_000) } }; return@bg }
            val block = if (sure) null else Panel.stream(st, if (inArea) Area.NAME else title)
            val waited = mono() - w0
            ui {
                if (player == null || isFinishing || my != tuneSeq) return@ui
                waitMs = waited
                blocked = block != null
                if (block != null) { player?.stop(); hideSpin(); standDown(); waitSeat(block); return@ui }
                if (vodUrl.isEmpty()) { player?.stop(); hideSpin(); standDown(); showMsg("Indirizzo non valido."); return@ui }
                audioOn()
                reconnects = 0
                cushionExtra = 0
                forceHls = false; forceHlsOk = false
                if (filmHome.isNotEmpty() && filmHomeId == vodId) vodUrl = filmHome // si riapre lo stesso film: dall'indirizzo suo
                filmReset()
                FilmFix.known(vodId).takeIf { it.isNotEmpty() && it != vodUrl && !inArea }?.let { filmHome = vodUrl; filmHomeId = vodId; vodUrl = it }
                intervento.aperto(Play.firmaFilm(kind)) // 4.1.38: le voci con cui si apre
                lastGoodPos = startPos.coerceAtLeast(0)
                stalls.clear()
                filmOn = Film.now(); filmBlocks.clear(); blkAt0 = 0L; blkMeasAt = 0L // 4.1.25 «Film stabili»: la voce si legge a ogni film o episodio
                applyFluid() // film e serie: lo schermo resta com'è (se c'era la richiesta dei 50 Hz si toglie)
                ensureClass()
                diario.open(mono())
                annuncio.nuovo()
                startUrl(startPos.coerceAtLeast(0))
                announce(Pulse.Watch(st, title, "", vodId, "", recent?.optString("pl") ?: ""))
                showOverlay()
            }
        }
    }

    private fun savePos(force: Boolean) {
        if (inArea) return // Area riservata: niente cronologia, niente posizione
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
        diaLeave("finito")
        closeProblem()
        dropped = 0
        if (inArea) { finish(); return }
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
        if (filmMsg) stopCushion() // 4.1.25: il cliente si sposta mentre si carica la scorta: si riparte da dove va lui
        seeking = true // il caricamento dopo uno spostamento non è un blocco della linea
        p.seekTo(t.coerceAtLeast(0))
        updateTime()
    }

    /** 4.1.27: film o episodio già partito e messo in pausa dal cliente (non fermo per la scorta): l'app non lo fa ripartire da sola */
    private fun filmPaused(): Boolean = !live && firstReady && !cushioning && player?.playWhenReady == false

    private fun togglePlay() {
        val p = player ?: return
        if (posto.aspetta) { posto.ok(); return } // 4.1.29: davanti a «una sola connessione» si richiede il posto
        if (cushioning) { stopCushion(); return } // il cliente vuole ripartire subito
        if (!p.isPlaying && p.playbackState == Player.STATE_IDLE) { retryByHand(); return }
        p.playWhenReady = !p.playWhenReady
    }

    /** il cliente preme OK dopo «non risponde»: si riprova subito, con il conteggio dei tentativi da capo (anche VLC di nuovo) */
    private fun retryByHand() {
        msg.visibility = View.GONE
        lineOver()
        for (r in arrayOf(giveUpR, netWaitR, slotR, vpnRetryR)) App.main.removeCallbacks(r) // si riprova adesso: una seconda apertura subito dopo no
        giveUps = 0
        vlcRetry = false
        step = 0; lastKind = ""
        modeFails = 0; modeMine = 0; modeDry = 0; modePlayed = false; modeShown = false; modeGood = 0; refuseN = 0
        // 4.1.26: OK = nuova scelta, anche i rimedi ripartono da capo (4.1.27: e dall'indirizzo di partenza, com'è di serie); e una riapertura già
        // in programma non deve arrivare dopo questa
        if (fermo) { urlIdx = fermoStartIdx; if (fermoCure == Fermo.SOFT) soft = false; fermoOpen() }
        App.main.removeCallbacks(retryR)
        diario.open(mono())
        pickAt = mono(); pickShown = false; pickOther = false; frzOther = false // 4.0.7: OK = nuova scelta, di nuovo al massimo 15 s
        showSpin()
        if (live && (urls.isEmpty() || mustAsk())) tune(curId) else if (!live && (vodUrl.isEmpty() || mustAsk())) { vodHere(); startVod() } else startUrl()
    }

    /* ---------------- comandi a schermo ---------------- */
    private fun updateTime() {
        if (bottom.visibility != View.VISIBLE) return
        if (live) {
            val now = EpgRows.onAir(System.currentTimeMillis(), progs)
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
        if (filmMsg) stopCushion() // 4.1.25: un messaggio vero prende il posto della percentuale della scorta, che si chiude
        msg.text = t
        msg.visibility = View.VISIBLE
        // 4.1.25: il canale non va → schermata «CANALE NON DISPONIBILE» ([UnavailView]). Il riquadro di testo resta acceso ma invisibile (chi
        // guarda «msg» continua a funzionare); la schermata si spegne da sola appena il messaggio sparisce o cambia, e allora il testo torna
        if (Unavail.screen(live, t)) {
            unav.show(Unavail.hint(t), { msg.visibility == View.VISIBLE && msg.text.toString() == t }) { msg.alpha = 1f }
            msg.alpha = 0.01f // quasi zero e non zero: così il testo resta «visibile» per chi lo legge ad alta voce (accessibilità) e non si vede
        } else unav.hide()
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
        vpnDown()
    }
    private fun vpnDown() {
        val p = player ?: return
        // film: vpnRetryR riparte da startVod(), che legge startPos: va aggiornato al punto in cui si era (come fa onStop),
        // altrimenti dopo la VPN caduta il film ricomincerebbe dal punto di partenza della visione
        if (!live) vodHere()
        askBasta() // 4.1.29: nemmeno la domanda sull'HLS esce dal tunnel
        try { p.stop() } catch (_: Exception) {}
        hideSpin()
        standDown()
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
        if (TvGuardia.tasto(event)) return true // 4.1.29: qui certi tasti non arrivano alla schermata di base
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
                if (posto.aspetta) { posto.ok(); return true } // 4.1.29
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
/** 4.1.14: lo stesso schermo intero, trasparente sopra l'anteprima allargata della lista canali (vedi [PvLend]) */
class PlayerOverActivity : PlayerActivity()

/** detto al pannello una volta per apertura dell'app */
@Volatile private var lendNoted = false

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
/** risposte «vietato» che possono voler dire «questo server non fa entrare questa casa»: si controlla l'accesso e c'è il DNS di riserva */
internal val DENIED = setOf(401, 403, 451)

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
