package com.kairos.xc

import android.content.Context
import android.net.Uri
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.UriUtil
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory

/** ExoPlayer configurato per IPTV su dispositivi anche vecchi (Kairos Adaptive v1: tutto dipende dalla classe effettiva) */
@OptIn(UnstableApi::class)
object Players {
    /** 4.1.9 (prova): false = HLS letto come nella Kairos Pro (PlayersHlsTest) */
    const val HLS_FLAGGED = false
    /** buffer per classe (KAIROS_ADAPTIVE §2): min / max / avvio / ripresa in ms, tetto in MB, back buffer in ms */
    class Buf(val min: Int, val max: Int, val start: Int, val rebuffer: Int, val mb: Int, val back: Int)

    /**
     * Partenza veloce dall'anteprima (16 dicembre 2026, il titolare: «quando clicco il canale va in anteprima in 2 secondi, poi a schermo
     * intero ci mette 5/6 secondi… anche IBO One si apre molto veloce»). Il canale ha appena dimostrato di andare nel riquadro: il
     * lettore a schermo intero parte con [FAST_START_MS] di video invece della scorta piena; la scorta la riempie poi la tolleranza ai
     * cali mentre si guarda. Dopo un blocco vale la scorta piena (rebuffer), come sempre. Vale solo per il prossimo lettore creato.
     */
    const val FAST_START_MS = 1_500
    /** aprendo un canale direttamente (senza anteprima): un po' di più, il canale non ha ancora dimostrato di andare */
    const val FAST_DIRECT_MS = 2_500
    /** millisecondi di partenza veloce per il prossimo lettore (0 = scorta piena) */
    @Volatile var fastStartMs = 0
    /**
     * Internet buono per la partenza veloce (16 dicembre 2026, il titolare: «ma se la connessione è lenta la scorta non si riempie e
     * arrivano i blocchi»): nessun blocco su due canali nell'ultima mezz'ora e uno speed test delle ultime 24 ore sopra i 15 Mbps con
     * jitter sotto i 40 ms (o linea giudicata «buona» dal lettore). Con internet lento o ignoto la scorta piena all'apertura resta.
     */
    fun lineGood(now: Long = System.currentTimeMillis(), dl: Float = Store.speedDl, jit: Float = Store.speedJit, at: Long = Store.speedAt, line: String = Line.line()): Boolean =
        line != "weak" && (line == "good" || (dl >= 15f && jit < 40f && now - at in 0..24 * 3600_000L))
    /** schermo intero pronto (primo fotogramma): chi aspetta (l'anteprima tenuta accesa, LiveActivity) lo sa e si spegne */
    @Volatile var onFullReady: (() -> Unit)? = null

    /**
     * 3.5.3 (8 dicembre 2026, il titolare: «mi dicono tutti che MirkoTeam va meglio»): «Come MirkoTeam» = scorta grande prima
     * di partire e dopo un blocco (8 s), invece di 0,8-1,5 s e 3-6 s. MirkoTeam (app OTTRun) è impostato con 10 s di scorta di
     * ExoPlayer: parte qualche secondo dopo ma non si ferma a ogni calo del Wi-Fi. Con la scorta corta un canale su una rete al
     * limite si bloccava «ogni 5 secondi» (riparte con 3 s, finisce, si ferma). Vale anche con la modalità semplice ([simple]).
     */
    const val MT_START_MS = 8_000

    fun mtBuf(live: Boolean, cls: Int): Buf = if (live) when (cls) {
        Line.WEAK -> Buf(20_000, 40_000, MT_START_MS, MT_START_MS, 16, 0)
        else -> Buf(20_000, 60_000, MT_START_MS, MT_START_MS, 32, 0)
    } else when (cls) {
        Line.WEAK -> Buf(25_000, 50_000, 6_000, 6_000, 32, 6_000)
        else -> Buf(25_000, 90_000, 6_000, 6_000, 64, 12_000)
    }

    /** la scorta «Come MirkoTeam» è in uso (voce p.buffer = «mt», oppure la modalità semplice) */
    fun mtMode(mode: String = Remote.player("p.buffer", "mt"), simple: Boolean = Remote.simple()): Boolean = mode == "mt" || simple

    /**
     * «Scorta prima di partire» (14 dicembre 2026). Il titolare: «Nella XC metti anche la possibilità di scegliere la scorta di
     * 3,5,6,7,8 secondi». Il canale parte, e dopo un blocco riparte, con [sec] secondi di video da parte. Vince su «Buffer» e sulla
     * modalità semplice, che così resta solo il modo di reagire ai blocchi. Il cuscinetto che cresce non si aggiunge più: prima un
     * vuoto di un secondo diventava una pausa di 5-8 (ripresa 3-4 s + 2 s a ogni blocco). Vale solo per la TV in diretta.
     */
    fun secBuf(cls: Int, sec: Int, tiny: Boolean = App.tiny): Buf {
        val ms = sec * 1_000
        return if (cls == Line.WEAK) Buf(20_000, 40_000, ms, ms, if (tiny) 12 else 16, 0) else Buf(20_000, 60_000, ms, ms, if (tiny) 24 else 32, 0)
    }

    fun buf(live: Boolean, cls: Int, mode: String = Remote.player("p.buffer", "mt"), simple: Boolean = Remote.simple(), sec: Int = Remote.startSec()): Buf {
        if (live && sec > 0) return secBuf(cls, sec)
        if (mtMode(mode, live && simple)) { // 16 dicembre 2026: la modalità semplice non cambia film e serie
            val b = mtBuf(live, cls)
            val mb = (b.mb * (if (App.tiny) 0.75 else 1.0)).toInt().coerceAtLeast(12) // 1 GB: 12 MB bastano per 8 s anche in FHD
            return Buf(b.min, b.max, b.start, b.rebuffer, mb, if (App.tiny) 0 else b.back)
        }
        val b = (if (live) when (cls) {
        Line.WEAK -> Buf(12_000, 30_000, 1_500, 6_000, 16, 0)
        Line.GOOD -> Buf(15_000, 60_000, 800, 3_000, 32, 0)
        else -> Buf(15_000, 50_000, 1_000, 4_000, 24, 0)
    } else when (cls) {
        Line.WEAK -> Buf(20_000, 40_000, 2_500, 4_000, 32, 6_000)
        Line.GOOD -> Buf(25_000, 90_000, 800, 2_500, 64, 12_000)
        else -> Buf(20_000, 60_000, 1_000, 3_000, 48, 10_000)
        })
        val scale = when (mode) { "fast" -> 0.6; "stable" -> 1.6; else -> 1.0 }
        val min = (b.min * scale).toInt().coerceAtLeast(1)
        val max = (b.max * scale).toInt().coerceAtLeast(min)
        val mb = (b.mb * scale * (if (App.tiny) 0.75 else 1.0)).toInt().coerceAtLeast(4) // 1 GB: il video lascia memoria all'interfaccia
        val back = if (App.tiny) 0 else (b.back * scale).toInt().coerceAtLeast(0)
        return Buf(min, max, (b.start * scale).toInt().coerceIn(1, min), (b.rebuffer * scale).toInt().coerceIn(1, max), mb, back)
    }

    /** 4.1.24: quanto aspettare un server che non manda più niente prima di lasciarlo. In diretta 10 secondi (8 dove [short]); film e serie 20 */
    fun liveReadMs(live: Boolean, short: Boolean): Int = if (!live) 20_000 else if (short) 8_000 else 10_000

    /**
     * Quanto aspettare il server sul collegamento RIATTACCATO ([StitchSource]). Con la tolleranza ai cali ([solid]) 5 secondi, come prima.
     * Seconda verifica: con la sola «x.vero» restano i secondi del profilo ([readMs]: 8 MirkoTeam, 10 MaxPlayer), come nelle due app.
     * Quel tempo vale anche per la risposta alla richiesta nuova: un canale che il server sta facendo ripartire risponde spesso dopo 5-8
     * secondi, e con 5 ogni riattacco veniva lasciato un attimo prima della risposta (tre a vuoto, poi rotellina e canale riaperto da capo).
     */
    fun againReadMs(solid: Boolean, readMs: Int): Int = if (solid) 5_000 else readMs

    /** tetto di bitrate dell'ABR per classe della LINEA (§4, Line.net): sotto il tetto l'ABR resta attivo */
    fun maxBitrate(net: Int): Int = if (net == Line.WEAK) 5_000_000 else Int.MAX_VALUE
    fun maxQualityBitrate(quality: String, net: Int): Int = when (quality) {
        "480" -> 2_000_000
        "720" -> 4_000_000
        "1080" -> 8_000_000
        "max" -> Int.MAX_VALUE
        else -> maxBitrate(net)
    }

    /** 4.1.20: scorta dei profili MirkoTeam e MaxPlayer: gli stessi secondi anche in 4K, con il freno sulla memoria ([SafeLoad]).
     *  4.1.24: vale per tutta la TV in diretta (anche con la tolleranza ai cali, con la «Scorta» e senza profilo): contano prima i
     *  secondi, e se la memoria sta finendo ci si ferma alla misura di prima. [raise] = false: il tetto resta quello di prima, c'è solo il freno */
    private fun safeLoad(b: Buf, keep: Boolean = false, raise: Boolean = true): DefaultLoadControl {
        val free = try { (App.I.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).let { m -> android.app.ActivityManager.MemoryInfo().also { m.getMemoryInfo(it) } }.let { if (it.lowMemory) 0 else (it.availMem shr 20).toInt() } } catch (_: Throwable) { 0 }
        val cap = if (raise) SafeLoad.capMb(b.mb, b.max, (Runtime.getRuntime().maxMemory() shr 20).toInt(), free, App.memTight) else b.mb
        val a = DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE)
        if (keep) { alloc = a; allocCap = cap.toLong() shl 20 } // «Visione stabile» guarda quanta memoria è già piena ([Steady.slow])
        return SafeLoad(a, b, cap, b.mb shl 20) { App.memTight }
    }

    /** 4.1.25 «Film stabili»: scorta di film e serie con il tetto di [Film.capMb]; se Android dice che la memoria sta finendo non si carica
     *  oltre la misura di prima ([SafeLoad]) */
    private fun filmLoad(b: Buf): DefaultLoadControl {
        val free = try { (App.I.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).let { m -> android.app.ActivityManager.MemoryInfo().also { m.getMemoryInfo(it) } }.let { if (it.lowMemory) 0 else (it.availMem shr 20).toInt() } } catch (_: Throwable) { 0 }
        // chiavette e box in modalità leggera (1 GB compresi): la memoria resta quella di prima, come fa la diretta (revisione)
        val cap = Film.capMb(b.mb, (Runtime.getRuntime().maxMemory() shr 20).toInt(), free, App.memTight, App.tiny || App.lite || App.max)
        return SafeLoad(DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE), b, cap, b.mb shl 20) { App.memTight }
    }

    /** memoria della scorta del lettore in diretta con la «tolleranza ai cali» (riempimento dolce, [Solid.slow]) */
    @Volatile var alloc: DefaultAllocator? = null
    @Volatile var allocCap = 0L
    /** 4.1.12: tetto di tempo del lettore in diretta con «Visione stabile» accesa (0 = spenta) */
    @Volatile var stabMaxMs = 0

    /** le voci del pannello con cui si costruisce il lettore: se cambiano, il prossimo canale ne vuole uno nuovo */
    fun bufSig(): String = listOf("p.start", "p.buffer", "x.stab", "p.solid", "x.mode", "o.hw", "x.vero", "x.fluid", "x.film", "x.fermo").joinToString("|") { Remote.value(it) ?: "" }

    /** anteprima nella lista canali in corso (niente lavori di fondo nel frattempo) */
    @Volatile var previewing = false
        set(v) { if (field && !v) App.viewEnded(); field = v } // da qui contano i 15 secondi di menu prima delle prove dei DNS

    /** 4.1.24: un canale scelto dal cliente si sta aprendo (anteprima o schermo intero), dal suo OK al primo fotogramma e al massimo
     *  [OPENING_MS]: in quel tempo la guida TV non chiede niente al fornitore ([Epg.ask]) */
    const val OPENING_MS = 10_000L
    @Volatile private var openingUntil = 0L
    fun openStart() { openingUntil = android.os.SystemClock.elapsedRealtime() + OPENING_MS }
    fun openEnd() { openingUntil = 0L }
    fun isOpening(): Boolean = android.os.SystemClock.elapsedRealtime() < openingUntil

    @Volatile private var sharedMeter: DefaultBandwidthMeter? = null
    /** quota della banda usata dall'ABR del lettore aperto (come in [build]) */
    @Volatile var abrFraction = 0.70f
    /** stima iniziale del misuratore condiviso: un campione uguale a questa non è una misura */
    @Volatile var meterInitial = 0L
        private set

    /** un solo misuratore per app: ciò che ha imparato un canale HLS vale per il successivo (l'anteprima ne ha uno suo) */
    fun meterFor(ctx: Context, net: Int): DefaultBandwidthMeter {
        sharedMeter?.let { return it }
        synchronized(this) {
            sharedMeter?.let { return it }
            val init = Line.initialBps(net)
            val m = DefaultBandwidthMeter.Builder(ctx.applicationContext).setInitialBitrateEstimate(init).build()
            meterInitial = init
            sharedMeter = m
            return m
        }
    }

    /** la strada verso il server delle linee: nome anonimo, regole della rete (http, https), DNS cifrato. Un server muto si lascia dopo [readMs] */
    private fun lineNet(ctx: Context, httpsOnly: Boolean, readMs: Int): androidx.media3.datasource.DataSource.Factory {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(Remote.streamUa()) // nome anonimo (o quello scelto dal pannello): mai «KairosXC» nei flussi (3.5.0)
            // «auto»: i redirect da https a http si seguono (bilanciatori dei fornitori, come nelle altre app); «solo https»: no
            .setAllowCrossProtocolRedirects(!httpsOnly)
            .setConnectTimeoutMs(8_000) // con IPv6 morto si perderebbe tutto il timeout prima di passare all'IPv4
            // modalità semplice: un flusso muto per 8 s si chiude e si riapre lo stesso indirizzo (prima 20 s di attesa)
            .setReadTimeoutMs(readMs)
        // flussi progressivi (TS in diretta, film mp4/mkv): arrivano alla velocità del canale, o frenati dal buffer pieno,
        // non alla velocità della linea: il misuratore di banda non li conta (misura solo i segmenti HLS)
        val resolver = ResolvingDataSource.Resolver { given ->
            // rete (6 dicembre 2026, sera): il sistema ora permette il chiaro, la regola la fa il codice per ogni richiesta del lettore.
            // «solo https»: un http si rifiuta (onPlayerError lo riconosce con NetPolicy.cleartextError e prova una volta in https);
            // «auto»: un http va al gemello https se la prova lo ha trovato valido (Http.lineUrl, solo memoria), altrimenti resta
            var spec = given
            val u = spec.uri.toString()
            if (NetPolicy.isClear(u)) {
                if (httpsOnly) throw java.net.UnknownServiceException(NetPolicy.CLEAR_MSG)
                val real = Http.lineUrl(u)
                if (real != u) spec = spec.withUri(Uri.parse(real))
            }
            if (spec.isFlagSet(DataSpec.FLAG_DONT_CACHE_IF_LENGTH_UNKNOWN)) spec.buildUpon().setFlags(spec.flags or DataSpec.FLAG_MIGHT_NOT_USE_FULL_NETWORK_SPEED).build() else spec
        }
        // 3.6.1: con il DNS cifrato acceso il video va DIRETTO al server (DirectDoh: indirizzo dal DNS cifrato, nessun ponte);
        // spento, tutto come prima (DefaultHttpDataSource)
        // 4.0.3: senza il DNS cifrato del pannello, la strada di sempre; il DNS cifrato solo per il server che l'operatore blocca (SmartDns)
        val doh = DirectDoh.factory(Remote.streamUa(), 8_000L, readMs.toLong(), !httpsOnly)
        // 4.1.29 ([Filo]): un collegamento alla volta: prima si chiude quello già lasciato, poi si apre
        return FiloSource.Factory(DefaultDataSource.Factory(ctx, ResolvingDataSource.Factory(if (DnsInApp.on) doh else SmartSource.Factory(http, doh), resolver)))
    }

    /**
     * 4.1.27 ([Fermo.answer]): il canale c'è anche in HLS? Si chiedono la lista [url] e l'inizio dell'ultimo pezzo di video che contiene (se la
     * lista ne indica un'altra si passa da lì), per conto proprio e per la stessa strada dei flussi. [done] arriva da un altro filo. Un server
     * che tace è un «no» dopo 8 secondi.
     * (passo 4) Con la risposta [done] riceve anche se il «no» è sicuro: il server rifiuta quell'indirizzo (4xx che non è «occupato»),
     * oppure al posto della lista manda un'altra cosa. Un «no» che può passare da solo (5xx, tempo scaduto, collegamento rifiutato o
     * caduto, una risposta vuota, un pezzo di video ancora vuoto) non lo è. (passo 5) Lo decide [Fermo.sureAt], che ha la sua prova riga
     * per riga: qui gli si passano solo i fatti
     * 4.1.29: [done] riceve anche il codice del server, se ha rifiutato (0 = no); e la domanda si può interrompere ([Domanda]): dopo, [done] non arriva
     */
    fun askHls(ctx: Context, url: String, done: (Int, Boolean, Int) -> Unit): Domanda {
        val src = lineNet(ctx.applicationContext, NetPolicy.httpsOnly, 8_000).createDataSource()
        val d = Domanda()
        d.parte({ src.close() }) {
            var a = Fermo.MAYBE; var sure = false; var http = 0; var u = url; val b = ByteArray(65_536)
            try {
                for (hop in 1..3) {
                    if (d.basta) break
                    src.open(DataSpec(Uri.parse(u)))
                    if (d.basta) break // chiusa mentre il collegamento si apriva
                    var n = src.read(b, 0, b.size).coerceAtLeast(0)
                    val list = Fermo.listed(String(b, 0, n))
                    sure = Fermo.sureAt(hop, n, list, 200) // il server ha risposto bene: un rifiuto non arriva fin qui
                    if (!list) { a = if (hop > 1 && n > 0) Fermo.YES else Fermo.NO; break } // il video c'è; oppure un'altra cosa, o niente
                    while (n < b.size) { val k = src.read(b, n, b.size - n); if (k < 0) break; n += k }
                    val next = Fermo.lastIn(String(b, 0, n))
                    if (next.isEmpty() || n == b.size) break // il server la sta ancora preparando: non si sa
                    u = UriUtil.resolve(src.uri?.toString() ?: u, next)
                    src.close()
                }
            } catch (e: Throwable) { http = httpCode(e); a = Fermo.answer(http); sure = Fermo.sureAt(0, 0, false, http) } finally { try { src.close() } catch (_: Throwable) {} }
            if (!d.basta) done(a, sure, http)
        }
        return d
    }

    /**
     * 4.1.27 ([HlsNo]): di suo il lettore, prima di dire che un indirizzo non si apre, lo richiede altre tre volte in tre secondi. Mentre si apre
     * un canale ancora nero, un «no» che farebbe cambiare formato arriva subito: quali sono lo dice [Subito]. In tutti gli altri casi (canale già
     * partito, linea occupata da meno di 5 secondi, «x.fermo» spenta) resta la regola di serie, com'è sempre stata
     */
    private class ListPolicy : DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(i: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
            if (Subito.now(i.mediaLoadData.dataType == C.DATA_TYPE_MANIFEST, httpCode(i.exception), android.os.SystemClock.elapsedRealtime())) C.TIME_UNSET
            else super.getRetryDelayMsFor(i)
    }

    /**
     * [soft] = decodifica software (rimedio quando il decoder hardware si blocca); [cls] = classe effettiva (Line.cls(): memoria,
     * buffer, distanza dalla diretta); [net] = classe della linea (Line.net(): qualità, ABR). La chiavetta da 1 GB ha buffer
     * più piccoli ma, con la linea buona, la stessa qualità degli altri dispositivi.
     * 4.1.26, [plainTs] = come si legge il TS ([Fermo]): null = come sempre (le due opzioni speciali, tranne sulle chiavette da 1 GB);
     * true = «lettura semplice», come ExoPlayer di serie: niente opzioni speciali; false = «lettura speciale»: le due opzioni anche sulle
     * chiavette da 1 GB. Il riattacco sotto il lettore non cambia: lo decidono le voci del pannello, come prima
     */
    fun build(ctx: Context, live: Boolean, soft: Boolean = false, preview: Boolean = false, cls: Int = Line.cls(), net: Int = Line.net(), quality: String = Remote.player("p.quality", "auto"), hw: String = Remote.player("o.hw", "auto"), plainTs: Boolean? = null): ExoPlayer {
        // «Solo https» deciso qui, quando si crea la sorgente: vale per tutta la vita di questo lettore (6 dicembre 2026, sera)
        val httpsOnly = NetPolicy.httpsOnly
        // 4.1.22: anche il lettore dell'anteprima, che al 2° OK diventa lo schermo intero ([PvLend]): così con la tolleranza il canale non si riapre
        val solid = live && Remote.solid() && (!preview || PvLend.on())
        // 4.1.24 «x.vero»: il flusso TS si riattacca da solo sotto il lettore, come con la tolleranza ma senza il resto (niente rallentamento)
        val vero = live && Vero.now()
        val stitch = solid || (vero && (!preview || PvLend.on()))
        if (solid && preview) { alloc = null; allocCap = 0L } // la scorta dell'anteprima ha il suo freno ([SafeLoad])
        if (preview) stabMaxMs = 0 // quello del lettore di prima non vale qui: si rimette sotto, se la scorta c'è
        // con la tolleranza ai cali: un server muto si lascia dopo 8 s, 5 dopo un riattacco (la scorta copre)
        // 4.1.24: in diretta un server muto si lascia dopo 10 secondi, non 20 (MaxPlayer 10, MirkoTeam 8): dieci secondi di rotellina in
        // meno a ogni caduta. Dove erano già 8 restano 8, e 8 anche con «Come MirkoTeam» e «x.vero»
        val readMs = liveReadMs(live, (Remote.simple() && Modo.now() == Modo.OFF) || solid || (vero && Modo.now() == Modo.MIRKO)) // 16 dicembre 2026: film e serie aspettano come sempre
        // 3.6.2 (9 dicembre 2026, il titolare: «MaxPlayer con lo stesso TS sulla chiavetta da 1 GB va alla grande, la XC si blocca»):
        // sulle chiavette da 1 GB (Line.device() == "D") il TS si legge come ExoPlayer di serie, senza le due opzioni speciali
        // (fotogrammi non IDR come punto di partenza, ricerca dei confini dei fotogrammi): sui decoder MediaTek possono lasciare
        // l'immagine ferma con l'audio. Sugli altri dispositivi resta come prima (alcuni canali ne hanno bisogno per partire)
        // 4.1.26: per un canale la lettura la può decidere [plainTs]: semplice = senza le due opzioni, speciale = con.
        // Senza [plainTs] è la riga di prima: opzioni su tutti i dispositivi tranne le chiavette da 1 GB ([Fermo.plain])
        // 4.1.34: la ricerca dei confini non si chiede più a ExoPlayer, che spezzava ogni immagine in più pacchetti e certi decoder si piantavano con
        // l'audio che va: il separatore dove manca lo mette l'app ([KxExtractors]). Fra «speciale» e «semplice» resta solo la partenza da un
        // fotogramma non completo. Con la regola «ts.sep» a 0 torna tutto com'era fino alla 4.1.31
        val plain = Fermo.plain(plainTs, Line.device())
        val extractors: ExtractorsFactory = if (Regole.i(Reg.TS_SEP) != 0) KxExtractors(!plain) else DefaultExtractorsFactory().apply {
            if (!plain) setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS)
        }
        fun net(ms: Int) = lineNet(ctx, httpsOnly, ms)
        val dsf = if (stitch) StitchSource.Factory(net(readMs), net(againReadMs(solid, readMs)), vero) else net(readMs)
        val sources = DefaultMediaSourceFactory(dsf, extractors)
        if (live) sources.setLoadErrorHandlingPolicy(ListPolicy()) // 4.1.27: solo per il canale che non si apre ([HlsNo], [Subito])
        // HLS in diretta (§3): più lontani dal bordo e senza rincorsa sulle linee deboli, altrimenti i buffer sono irraggiungibili
        var hlsOffset = C.TIME_UNSET; var hlsMin = C.RATE_UNSET; var hlsMax = C.RATE_UNSET
        // 4.1.23: la «Scorta» vale anche per il lettore dell'anteprima, che al 2° OK è lo schermo intero: prima sul primo canale non faceva niente
        val stabS = if (live && (!preview || PvLend.on())) Remote.stabSec() else 0
        if (stabS > 0) { sources.setLiveTargetOffsetMs(minOf(stabS, 20) * 1000L).setLiveMinSpeed(1f).setLiveMaxSpeed(1f); hlsOffset = minOf(stabS, 20) * 1000L; hlsMin = 1f; hlsMax = 1f }
        else if (live && !preview) {
            // 4.1.25 «Partite fluide» (x.fluid): la diretta HLS non si rincorre mai (velocità sempre 1). Spenta: come prima, riga per riga
            val fluid = Fluid.now()
            when (cls) {
                Line.WEAK -> { sources.setLiveTargetOffsetMs(20_000).setLiveMinSpeed(1f).setLiveMaxSpeed(1f); hlsOffset = 20_000L; hlsMin = 1f; hlsMax = 1f }
                Line.NORMAL -> { val mx = if (fluid) 1f else 1.02f; sources.setLiveTargetOffsetMs(12_000).setLiveMaxSpeed(mx); hlsOffset = 12_000L; hlsMax = mx; if (fluid) { sources.setLiveMinSpeed(1f); hlsMin = 1f } }
                else -> if (fluid) { sources.setLiveMinSpeed(1f).setLiveMaxSpeed(1f); hlsMin = 1f; hlsMax = 1f } // linee veloci: solo la velocità; la distanza dalla diretta resta quella di prima
            }
        }
        // 4.0.2: i canali HLS letti come la MirkoTeam (vedi HlsFlagged); non sulle chiavette da 1 GB, come per il TS
        /* 4.1.9 (prova, 17 dicembre 2026, notte; il titolare: «perché la Pro va e non si blocca e la XC sì?»): l'HLS si legge come nella
           Kairos Pro, nel modo normale di ExoPlayer, su tutte le TV: senza le due opzioni di HlsFlagged (fotogrammi non completi) */
        val factory: androidx.media3.exoplayer.source.MediaSource.Factory = if (HLS_FLAGGED) HlsFlagged(sources, dsf, hlsOffset, hlsMin, hlsMax) else sources
        // memoria per il video: il tetto in byte è la vera protezione dagli OOM sulle chiavette (con «true» il lettore
        // lo ignorerebbe finché non raggiunge minBuffer). Anteprima: pochi secondi, si guarda per qualche istante
        val mode = if (live) Modo.now() else Modo.OFF
        // 4.1.24: tetto di memoria più largo solo dove c'è spazio: senza profilo le chiavette e i box in modalità leggera (1 GB compresi)
        // restano alla misura di prima, con in più il freno
        val raise = mode != Modo.OFF || !(App.lite || App.tiny || App.max)
        val load = if (preview && PvLend.on() && (mode != Modo.OFF || stabS > 0)) {
            // 4.1.23: con un «Buffer» aggiunto al profilo o con la «Scorta» si parte e si riparte come sempre: cambia quanto si riempie mentre il canale va
            val set = if (mode == Modo.OFF || Modo.ownBuf(mode, Remote.player("p.buffer", "mt"), Remote.startSec())) null else buf(live, cls)
            val b0 = if (mode != Modo.OFF) Modo.preview(mode, App.tiny, Remote.startSec(), cls, set) else Buf(8_000, 30_000, 1_000, 2_500, if (App.tiny) 12 else 24, 0)
            val b = Modo.previewStab(b0, stabS)
            if (stabS > 0) stabMaxMs = b.max
            safeLoad(Buf(b.min, b.max, b.start, b.rebuffer, b.mb, 0), keep = stabS > 0)
        }
        // 4.1.14: il lettore dell'anteprima può diventare lo schermo intero (PvLend): stessa partenza, più scorta se arriva
        // 4.1.24: anche lui con i secondi prima e il freno sulla memoria
        else if (preview && PvLend.on()) safeLoad(Buf(8_000, 30_000, 1_000, 2_500, if (App.tiny) 12 else 24, 0), raise = raise)
        else if (preview) DefaultLoadControl.Builder()
            .setBufferDurationsMs(2_500, 8_000, 1_000, 2_000)
            .setTargetBufferBytes(4 shl 20)
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBackBuffer(0, false)
            .build()
        else {
            val b0 = if (Modo.ownBuf(mode, Remote.player("p.buffer", "mt"), Remote.startSec())) Modo.buf(mode, App.tiny) else buf(live, cls) // i secondi scelti dal titolare vincono
            val fs = fastStartMs
            val b1 = if (live && fs > 0 && lineGood() && mode == Modo.OFF) Buf(b0.min, b0.max, minOf(b0.start, fs), b0.rebuffer, b0.mb, b0.back) else b0
            // 4.1.12 «Visione stabile» (come la Pro): tetto di tempo almeno scorta + 15 s, memoria quella di film e serie della classe
            val b = if (stabS > 0) Buf(b1.min, Steady.maxBufferMs(b1.max, stabS), b1.start, b1.rebuffer, maxOf(b1.mb, buf(false, cls).mb), b1.back) else b1
            stabMaxMs = if (stabS > 0) b.max else 0
            fastStartMs = 0
            // 4.1.24: tutta la diretta conta prima i secondi, con il freno sulla memoria (prima solo i due profili, e non con la tolleranza
            // ai cali né con la «Scorta»). Con quelle due la memoria in uso serve al riempimento dolce ([keep])
            if (live) safeLoad(b, keep = solid || stabS > 0, raise = raise)
            // 4.1.25 «Film stabili» (x.film): più film da parte, con il freno sulla memoria della diretta; spenta, tutto come prima
            else if (Film.now()) filmLoad(Film.buf(b, App.tiny || App.lite || App.max))
            else DefaultLoadControl.Builder()
                // 3.5.3: niente più «riparte con 1 s» in modalità semplice: MirkoTeam riparte con la scorta grande (vedi mtBuf)
                .setBufferDurationsMs(b.min, b.max, b.start, b.rebuffer)
                .setTargetBufferBytes(b.mb shl 20)
                .setPrioritizeTimeOverSizeThresholds(false)
                .setBackBuffer(b.back, false)
                .build()
        }
        val renderers = KxRenderersFactory(ctx)
            .setEnableDecoderFallback(true)
            // 3.6.4: FFmpeg solo dove il decoder della chiavetta non c'è (AC-3, MP2, DTS…): prima quello della chiavetta, poi FFmpeg
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        if (hw == "on") renderers.setMediaCodecSelector { mime, secure, tunneling ->
            MediaCodecUtil.getDecoderInfos(mime, secure, tunneling).filterNot { it.softwareOnly }
        } else if (hw == "off" || soft) renderers.setMediaCodecSelector { mime, secure, tunneling ->
            MediaCodecUtil.getDecoderInfos(mime, secure, tunneling).sortedBy { if (it.softwareOnly) 0 else 1 }
        }
        // stima iniziale: la banda salvata (×0,8) oppure 2 / 6 / 12 Mbps per classe; l'anteprima non insegna niente alla linea
        val meter = if (preview) DefaultBandwidthMeter.Builder(ctx).setInitialBitrateEstimate(Line.initialBps(net)).build() else meterFor(ctx, net)
        // ABR nei flussi HLS a più qualità (§4): quota di banda usabile e tempo prima di salire, per classe della linea
        val abr = when (net) {
            Line.WEAK -> AdaptiveTrackSelection.Factory(15_000, AdaptiveTrackSelection.DEFAULT_MAX_DURATION_FOR_QUALITY_DECREASE_MS, AdaptiveTrackSelection.DEFAULT_MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS, 0.55f)
            Line.GOOD -> AdaptiveTrackSelection.Factory(6_000, AdaptiveTrackSelection.DEFAULT_MAX_DURATION_FOR_QUALITY_DECREASE_MS, AdaptiveTrackSelection.DEFAULT_MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS, 0.80f)
            else -> AdaptiveTrackSelection.Factory(10_000, AdaptiveTrackSelection.DEFAULT_MAX_DURATION_FOR_QUALITY_DECREASE_MS, AdaptiveTrackSelection.DEFAULT_MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS, 0.70f)
        }
        if (!preview) abrFraction = when (net) { Line.WEAK -> 0.55f; Line.GOOD -> 0.80f; else -> 0.70f }
        val selector = DefaultTrackSelector(ctx, abr)
        // niente qualità più alta dello schermo (una TV 720p non scarica il 1080p)
        selector.setParameters(selector.buildUponParameters().setViewportSizeToPhysicalDisplaySize(ctx, true).setPreferredAudioLanguage("it"))
        // anteprima: nei canali HLS con più qualità si prende la più bassa adatta al riquadro
        if (preview) selector.setParameters(selector.buildUponParameters().setMaxVideoSize(960, 540).setMaxVideoBitrate(3_000_000))
        else if (quality == "auto") {
            // linea debole: tetto 1080p e 5 Mbps (mai forceHighestSupportedBitrate: sotto il tetto l'ABR resta attivo)
            if (net == Line.WEAK) selector.setParameters(selector.buildUponParameters().setMaxVideoSize(1920, 1080).setMaxVideoBitrate(maxBitrate(net)))
            // «Leggerissima»: con i flussi a più qualità si resta a 720p, il decoder delle chiavette vecchie respira
            if (App.max) selector.setParameters(selector.buildUponParameters().setMaxVideoSize(1280, 720))
        } else if (quality in listOf("1080", "720", "480")) {
            val cap = when (quality) { "1080" -> 1920 to 1080; "720" -> 1280 to 720; else -> 854 to 480 }
            selector.setParameters(selector.buildUponParameters().setMaxVideoSize(cap.first, cap.second).setMaxVideoBitrate(maxQualityBitrate(quality, net)))
        }
        val p = ExoPlayer.Builder(ctx, renderers)
            .setBandwidthMeter(if (preview) (if (live && Fermo.now()) FilmMeter(meter) else meter) else FilmMeter(WifiWatch.CapMeter(meter))) // 4.0.0: tetto del Wi-Fi debole, senza ricaricare; 4.1.25: si contano i byte arrivati ([FilmMeter]); 4.1.27: anche nell'anteprima, che al 2° OK diventa lo schermo intero (4.1.29: anche senza profilo, serve a [Nero])
            .setTrackSelector(selector)
            .setLoadControl(load)
            .setMediaSourceFactory(factory)
            .build()
        p.setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS)
        if (solid) p.setWakeMode(C.WAKE_MODE_NETWORK)
        // telefoni: cuffie staccate = pausa (niente audio a sorpresa dall'altoparlante). 4.1.27: non dove «Partite fluide» può cambiare gli Hz
        // dello schermo: su certi box in quel momento cade l'audio HDMI, Android lo annuncia come cuffie staccate e il canale restava in pausa
        p.setHandleAudioBecomingNoisy(!FluidScreen.changes(ctx))
        return p
    }

    /** 4.1.14: il lettore dell'anteprima passa a schermo intero: via i limiti del riquadro, restano quelli della qualità scelta */
    fun fullLimits(p: ExoPlayer, net: Int = Line.net(), quality: String = Remote.player("p.quality", "auto")) {
        val cap = when {
            quality == "1080" || (quality == "auto" && net == Line.WEAK && !App.max) -> 1920 to 1080
            quality == "720" || (quality == "auto" && App.max) -> 1280 to 720
            quality == "480" -> 854 to 480
            else -> Int.MAX_VALUE to Int.MAX_VALUE
        }
        try { p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setMaxVideoSize(cap.first, cap.second).setMaxVideoBitrate(maxQualityBitrate(quality, net)).build() } catch (_: Exception) {}
    }

    /** il flusso è HLS (segmenti) e non TS / progressivo; [hls] = indirizzo senza estensione che si è rivelato HLS */
    fun isHls(url: String, hls: Boolean = false): Boolean {
        val low = url.lowercase().substringBefore('?')
        return hls || low.endsWith(".m3u8") || low.endsWith(".m3u")
    }

    fun item(url: String, hls: Boolean = false): MediaItem {
        val b = MediaItem.Builder().setUri(Uri.parse(url))
        val low = url.lowercase().substringBefore('?')
        when {
            isHls(url, hls) -> b.setMimeType(MimeTypes.APPLICATION_M3U8)
            low.endsWith(".ts") -> b.setMimeType(MimeTypes.VIDEO_MP2T)
        }
        return b.build()
    }
}

/**
 * Rimedio di KAIROS TV per alcuni Fire TV (chip MediaTek MT8695): al cambio di superficie il decoder
 * si blocca (audio che continua, immagine ferma). Su quei modelli il decoder viene ricreato.
 */
object SurfaceFix {
    private val MODELS = setOf("AFTSSS", "AFTSS", "AFTMM")
    private const val KEY = "surfaceFixLearned"
    private const val RESET_KEY = "surfaceFixReset352"
    @Volatile private var learned: Boolean? = null
    fun needed(ctx: Context): Boolean {
        if (MODELS.contains(android.os.Build.MODEL)) return true
        return learned ?: read(ctx).also { learned = it }
    }
    /** 3.5.2: i «quadretti verdi» della 3.5.1 (tolti) potevano accendere per sempre il rimedio imparato con un falso allarme:
     *  alla prima apertura della 3.5.2 il valore imparato si azzera UNA volta (i modelli fissi in [MODELS] restano) */
    private fun read(ctx: Context): Boolean {
        val sp = ctx.applicationContext.getSharedPreferences("lite", Context.MODE_PRIVATE)
        if (!sp.getBoolean(RESET_KEY, false)) {
            try { sp.edit().remove(KEY).putBoolean(RESET_KEY, true).apply() } catch (_: Exception) {}
            return false
        }
        return sp.getBoolean(KEY, false)
    }
    fun learn(ctx: Context) {
        if (learned == true) return
        learned = true
        try { ctx.applicationContext.getSharedPreferences("lite", Context.MODE_PRIVATE).edit().putBoolean(KEY, true).putBoolean(RESET_KEY, true).apply() } catch (_: Exception) {}
    }
}

@OptIn(UnstableApi::class)
class KxRenderersFactory(private val ctx: Context) : DefaultRenderersFactory(ctx) {
    override fun buildVideoRenderers(
        context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean, eventHandler: Handler, eventListener: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long, out: ArrayList<Renderer>,
    ) {
        if (!SurfaceFix.needed(ctx)) {
            super.buildVideoRenderers(context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback, eventHandler, eventListener, allowedVideoJoiningTimeMs, out)
            return
        }
        out.add(object : MediaCodecVideoRenderer(
            context, codecAdapterFactory, mediaCodecSelector, allowedVideoJoiningTimeMs, enableDecoderFallback, eventHandler, eventListener, MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY,
        ) {
            override fun codecNeedsSetOutputSurfaceWorkaround(name: String): Boolean =
                !(name.startsWith("OMX.google") || name.startsWith("c2.android")) || super.codecNeedsSetOutputSurfaceWorkaround(name)
        })
    }
}
