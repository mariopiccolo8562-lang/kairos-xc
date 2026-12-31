package com.kairos.xc

import android.content.Intent
import android.database.Cursor
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.graphics.drawable.GradientDrawable
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.RecyclerView

/**
 * TV in diretta, tre colonne: categorie · canali · anteprima con guida (adesso / dopo).
 * Scorrendo si vedono logo e guida; OK una volta fa partire il canale nel riquadro,
 * OK di nuovo apre lo schermo intero (il riquadro si chiude prima: un solo video alla volta).
 */
class LiveActivity : BaseActivity() {
    private lateinit var cats: RecyclerView
    private lateinit var channels: RecyclerView
    /** il cursore che scappa sulla freccia in alto torna sull'elenco dei canali (28 novembre 2026) */
    private lateinit var guard: ListGuard
    private lateinit var empty: TextView
    private lateinit var catName: TextView
    private lateinit var pvideo: FrameLayout
    private lateinit var pspin: ProgressBar
    private lateinit var phint: TextView
    private lateinit var plogo: ImageView
    private lateinit var pch: TextView
    private lateinit var nowTitle: TextView
    private lateinit var nowRow: View
    private lateinit var nowTime: TextView
    private lateinit var nowBar: ProgressBar
    private lateinit var nowLeft: TextView
    private lateinit var nowDesc: TextView
    private lateinit var next: TextView
    private lateinit var favBtn: ImageButton

    private lateinit var catAdapter: CatAdapter
    private val chAdapter = ChannelAdapter()
    private var curCat = Db.ALL
    private var pendingCat: Db.Cat? = null
    private var curRow: Db.Row? = null
    private var curPos = -1
    private var restoreK = ""
    private var visit = LiveStart.visit
    private var favSet: Set<String> = emptySet()
    private var seq = 0
    private var loadedSig = ""
    private var verWas = Sync.ver("live")
    /** appena i canali sono ricaricati (film e serie arrivano dopo) si rilegge, restando sul canale selezionato */
    private val syncL: () -> Unit = {
        val v = Sync.ver("live")
        if (v != verWas && !isFinishing) { curRow?.let { restoreK = it.s("k") }; loadCats(refresh = true) }
        verWas = v
    }

    private var player: ExoPlayer? = null
    private var pview: PlayerView? = null

    private val loadCatR = Runnable { loadChannels() }
    private val previewR = Runnable { updatePreview() }
    /** canale partito nel riquadro: il prossimo OK su di lui apre lo schermo intero */
    private var previewId = 0L
    /** anteprima non partita su questo canale: il prossimo OK apre lo schermo intero, come dice la scritta sul riquadro (prima la riprovava) */
    private var failedK = ""
    private var previewK = ""
    /** 24 novembre 2026 (il titolare: «il canale in visione mettimi un pallino verde, qualcosa che si vede il canale aperto anche
     *  mentre faccio zapping»): canale aperto = quello nel riquadro dell'anteprima, altrimenti l'ultimo guardato a schermo intero da
     *  questa lista. Pallino verde a destra del nome, controllato a ogni riga disegnata e una volta al secondo */
    private var lastFullK = ""
    private fun openKey(): String = if (previewId != 0L) previewK else lastFullK
    private val openTick = object : Runnable { override fun run() { markOpen(); App.main.postDelayed(this, 1000) } }
    private fun openDot(t: TextView, on: Boolean) {
        val d = t.compoundDrawablesRelative
        if ((d[2] != null) == on) return
        val dot = if (!on) null else GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xFF2EE66F.toInt())
            setStroke(Ui.dp(this@LiveActivity, 3), 0x552EE66F)
            Ui.dp(this@LiveActivity, 14).let { setSize(it, it) }
        }
        t.compoundDrawablePadding = Ui.dp(this, 8)
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(d[0], d[1], dot, d[3])
    }
    private fun markOpen() {
        if (!::channels.isInitialized) return
        val ok = openKey()
        for (i in 0 until channels.childCount) (channels.getChildViewHolder(channels.getChildAt(i)) as? ChannelAdapter.H)?.let { openDot(it.name, it.k.isNotEmpty() && it.k == ok) }
    }
    private var previewName = ""
    /** 4.1.14: versione e indirizzo che stanno andando nel riquadro, e se si è già vista un'immagine (PvLend) */
    private var previewPlayId = 0L
    private var previewUrl = ""
    private var previewShown = false
    /** voci del pannello con cui è stato costruito il lettore del riquadro ([Players.bufSig]) */
    private var pvSig = ""
    /** nome sul riquadro mentre l'anteprima va (resta quello del canale in onda) */
    private var previewLabel = ""
    private var videoSeq = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_live)
        clock(findViewById(R.id.clock))
        cats = findViewById(R.id.cats)
        channels = findViewById(R.id.channels)
        empty = findViewById(R.id.empty)
        catName = findViewById(R.id.catName)
        pvideo = findViewById(R.id.pvideo)
        pspin = findViewById(R.id.pspin)
        phint = findViewById(R.id.phint)
        pmsg = findViewById(R.id.pmsg)
        plogo = findViewById(R.id.plogo)
        pch = findViewById(R.id.pch)
        nowTitle = findViewById(R.id.nowTitle)
        nowRow = findViewById(R.id.nowRow)
        nowTime = findViewById(R.id.nowTime)
        nowBar = findViewById(R.id.nowBar)
        nowLeft = findViewById(R.id.nowLeft)
        nowDesc = findViewById(R.id.nowDesc)
        next = findViewById(R.id.next)
        favBtn = findViewById(R.id.fav)
        findViewById<View>(R.id.pbox).clipToOutline = true
        findViewById<View>(R.id.pbox).setOnClickListener { onChannelClick(curPos) } // telefoni: tocco sul riquadro

        findViewById<View>(R.id.back).setOnClickListener { finish() }
        findViewById<View>(R.id.search).setOnClickListener { open(SearchActivity::class.java) }
        vpnShield(findViewById(R.id.vpnShield))
        findViewById<View>(R.id.watch).setOnClickListener { curRow?.let { playRow(it.l("_id"), it.s("k")) } }
        favBtn.setOnClickListener { curRow?.let { favKey(it.s("k"), -1) } }

        catAdapter = CatAdapter(
            onFocus = { c, _ -> if (c.id != curCat) { pendingCat = c; App.main.removeCallbacks(loadCatR); App.main.postDelayed(loadCatR, 260) } },
            onClick = { c, _ -> pendingCat = c; App.main.removeCallbacks(loadCatR); loadChannels(focus = true) },
            onRight = { channels.focusVisible() },
            // cursore arrivato sulle categorie da fuori (pulsanti in alto, elenco aggiornato): torna sulla categoria in uso
            onStray = { App.main.post { if (!isFinishing && cats.hasFocus()) cats.focusAt(catAdapter.selected) } },
        )
        cats.fast()
        cats.adapter = catAdapter
        channels.fast()
        channels.adapter = chAdapter
        guard = ListGuard(channels, findViewById<View>(R.id.back).parent as View).also { it.attach() }

        curCat = intent.getStringExtra("cat") ?: LiveStart.cat.ifEmpty { Db.ALL } // 4.1.15: uscito e rientrato = dall'inizio
        restoreK = LiveStart.k
        favSet = Store.favs("live")
        Sync.listen(syncL)
        loadCats()
    }

    override fun onResume() {
        super.onResume()
        lendEnd() // di ritorno dallo schermo intero sopra l'anteprima: il riquadro torna piccolo e si spegne
        if (handoff) handoffEnd() // di ritorno dallo schermo intero prima del suo primo fotogramma: l'anteprima si spegne
        App.main.removeCallbacks(openTick); App.main.post(openTick)
        favSet = Store.favs("live")
        // 4.1.25: i titoli della guida si rileggono dal database dell'app (niente fornitore) e le righe si ridisegnano.
        // 4.1.27: si avvisa per tutta la lista, non solo per le righe a video. Quelle appena uscite dallo schermo la lista le tiene pronte e le
        // rimetteva com'erano, senza titolo. Subito si ridisegnano comunque solo quelle a video, le altre quando tornano
        Epg.warm { if (!isFinishing) chAdapter.notifyItemRangeChanged(0, chAdapter.itemCount) }
        // 4.1.15: uscito dall'app con questa lista aperta e poi rientrato (4.1.16: o passato dalla ricerca): si riparte da «Tutti i canali», in cima. Di ritorno dallo
        // schermo intero no: si resta sul canale appena guardato (restoreK, da onActivityResult)
        if (visit != LiveStart.visit) {
            visit = LiveStart.visit
            if (restoreK.isEmpty() && loadedSig.isNotEmpty() && !intent.hasExtra("cat")) {
                curCat = Db.ALL; curRow = null; curPos = 0; lastFullK = ""
                cats.scrollToPosition(0)
                loadCats()
                return
            }
        }
        // portale o profilo cambiati mentre si guardava (pannello, Impostazioni): elenco del portale giusto
        // (di ritorno dal lettore resta il canale guardato, già indicato in onActivityResult)
        if (loadedSig.isNotEmpty() && sig() != loadedSig) { if (restoreK.isEmpty()) curRow?.let { restoreK = it.s("k") }; loadCats(refresh = true); return }
        chAdapter.notifyDataSetChanged()
    }

    /** con la Home decisa dal fornitore (primo piano / nascoste): se il pannello la cambia, le categorie si riordinano */
    private fun sig() = K.activeIds().joinToString(",") + "|" + K.kids + "|" + Store.profileId + "|" + HomeCfg.key() + "|" + Unite.now()

    override fun onPause() {
        super.onPause()
        tvRow = null
        App.main.removeCallbacks(openTick)
        if (!handoff && !grown) stopVideo() // passaggio allo schermo intero: l'anteprima si spegne da sola (handoffEnd)
    }

    /** 4.1.29 ([TvGuardia]): TV spenta: anche l'anteprima si ferma e lascia la linea; quando torna riparte. A schermo intero ci pensa la sua schermata */
    private var tvRow: Db.Row? = null
    override fun onTv(spenta: Boolean) {
        if (spenta) {
            if (grown || handoff || previewId == 0L) return
            val r = pvRow
            stopVideo(); releaseVideo()
            tvRow = r
            if (r != null) { pmsg.text = TvSpenta.TESTO; pmsg.visibility = View.VISIBLE }
        } else tvRow?.let { r -> tvRow = null; seatOff(); startVideo(r) }
    }

    /** una radio nel riquadro va anche a schermo spento, come a schermo intero ([TvGuardia]) */
    override fun soloAudio(): Boolean = previewId != 0L && player?.let { p ->
        p.playbackState == Player.STATE_READY && try { p.currentTracks.groups.let { g -> !g.isEmpty() && g.none { it.type == androidx.media3.common.C.TRACK_TYPE_VIDEO } } } catch (_: Throwable) { false }
    } == true

    /** «Disconnetti» dal pannello: anche l'anteprima nel riquadro si ferma, in silenzio (prima continuava sotto l'avviso) */
    override fun onKicked() {
        stopVideo()
    }

    override fun onStop() {
        super.onStop()
        if (!handoff && !grown) releaseVideo() // lettore dell'anteprima liberato: si ricrea al prossimo OK (nel passaggio lo libera handoffEnd)
    }

    override fun onDestroy() {
        super.onDestroy()
        Sync.unlisten(syncL)
        App.main.removeCallbacks(loadCatR)
        App.main.removeCallbacks(previewR)
        pvQuiet()
        releaseVideo()
        chAdapter.swap(null)
    }

    // il pannello ha cambiato qualcosa: si ricarica solo se cambiano playlist o profilo, senza spostare la selezione
    override fun onStateChanged() {
        if (sig() != loadedSig) { curRow?.let { restoreK = it.s("k") }; loadCats(refresh = true) }
        pvInt.arriva(Play.firma(), pvMono())
        pvIntervento()
    }

    /** 4.1.29 ([Intervento]): impostazioni nuove del pannello mentre il riquadro è fermo: si riapre una volta con quelle. Se va, niente */
    private val pvInt = Intervento()
    private fun pvIntervento() {
        val now = pvMono()
        val guaio = previewId != 0L && !grown && !handoff && !stopped && !isFinishing && !pvLinea.scritta && (pvWait || (pvBufAt > 0L && now - pvBufAt >= Diario.MIN_MS)) && Net.type() != "none"
        if (!pvInt.tocca(guaio, now)) return
        val r = pvRow ?: return
        try {
            Telemetry.add(org.json.JSONObject().put("t", System.currentTimeMillis()).put("problem", "info").put("action", Intervento.RIGA).put("outcome", "applicato")
                .put("err", pvInt.cambiate() + " (anteprima)").put("title", r.s("name")).put("id", r.s("k")).put("k", "live").put("engine", "exo").put("fmt", if (Players.isHls(previewUrl)) "hls" else "ts"))
        } catch (_: Throwable) {}
        startVideo(r)
    }

    /* ---------------- categorie ---------------- */
    private fun loadCats(refresh: Boolean = false) {
        loadedSig = sig()
        val pls = K.activeIds()
        val kids = K.kids
        val favs = Store.favs("live")
        val recent = RecentLive.of(Store.recentLive(), pls)
        bg {
            // in cima quelle in primo piano, in fondo quelle nascoste dal fornitore
            val list = HomeCfg.order(Db.cats("live", pls, kids)) { it.name }
            val total = Db.count("live", pls, kids)
            val seen = Db.recentCount(pls, kids, recent)
            // 4.1.38: la cartella di prima può essere finita dentro un'altra ([Unite])
            val was = curCat
            val main = Db.mainCat(was, pls)
            ui {
                if (isFinishing) return@ui
                val all = fixedCats(this, "live", total, favs.count { f -> pls.any { f.startsWith("$it:") } }, seen) + list
                if (curCat == was) curCat = main
                var idx = all.indexOfFirst { it.id == curCat }
                if (idx < 0) { idx = 0; curCat = Db.ALL }
                // elenco delle categorie ridisegnato: se il cursore era lì, torna sulla categoria in uso (prima finiva sui pulsanti in alto)
                val catsHad = cats.hasFocus()
                catAdapter.set(all, idx)
                if (catsHad) cats.focusAt(idx)
                pendingCat = all[idx]
                loadChannels(focus = !refresh)
            }
        }
    }

    /** [focus]: porta il cursore sulla lista (avvio o OK su una categoria) */
    private fun loadChannels(focus: Boolean = false) {
        val c = pendingCat ?: return
        val changed = c.id != curCat
        pendingCat = null
        curCat = c.id
        if (!intent.hasExtra("cat")) { Store.lastLiveCat = c.id; LiveStart.folder(c.id) } // aperta da «Preferiti»: non cambia l'apertura normale
        val i = catAdapter.items.indexOfFirst { it.id == c.id }
        if (i >= 0) catAdapter.select(i)
        catName.text = "· " + c.name
        val pls = K.activeIds()
        val kids = K.kids
        val favs = Store.favs("live")
        val recent = if (c.id == Db.REC) RecentLive.of(Store.recentLive(), pls) else emptyList()
        val want = restoreK
        val my = ++seq
        bg {
            val cur = Db.live(c.id, pls, kids, favs, recent)
            var at = -1
            if (want.isNotEmpty()) at = Db.posOf(cur, want)
            // la finestra del cursore si riempie qui, intorno al canale da mostrare (non sul thread dell'interfaccia)
            try { cur.moveToPosition(at.coerceAtLeast(0)) } catch (_: Exception) {}
            ui {
                if (isFinishing || my != seq) { cur.close(); return@ui }
                val hadFocus = channels.hasFocus()
                val lm = channels.layoutManager as? androidx.recyclerview.widget.LinearLayoutManager
                val prevFirst = lm?.findFirstVisibleItemPosition() ?: 0
                val prevFocus = if (hadFocus) channels.focusedChild?.let { channels.getChildAdapterPosition(it) }?.takeIf { it >= 0 } ?: curPos else -1
                // elenco nuovo: il canale selezionato si rilegge dal cursore nuovo
                curPos = -1; curRow = null
                // cursore sull'elenco: mentre si scambia lo tiene l'elenco stesso (prima la riga che spariva lo passava alla
                // freccia in alto)
                if (hadFocus) channels.park()
                chAdapter.swap(cur)
                val count = cur.count
                empty.visibility = if (count == 0) View.VISIBLE else View.GONE
                if (count == 0) empty.text = when {
                    c.id == Db.FAV -> "Nessun preferito: tieni premuto OK su un canale per aggiungerlo."
                    c.id == Db.REC -> "Qui trovi gli ultimi canali che hai guardato."
                    Sync.running -> "Sto caricando i canali…"
                    else -> "Nessun canale."
                }
                when {
                    at >= 0 -> { restoreK = ""; if (focus || hadFocus || !cats.hasFocus()) { focusChannel(at); onChannelFocus(at) } else channels.scrollToPosition(at) }
                    // stesso elenco aggiornato in sottofondo: si resta dov'eri, non si torna al canale 1
                    count > 0 && !changed && !focus && prevFocus >= 0 -> { val p = prevFocus.coerceAtMost(count - 1); focusChannel(p); onChannelFocus(p) }
                    count > 0 && !changed && !focus -> channels.scrollToPosition(prevFirst.coerceIn(0, count - 1))
                    count > 0 && (focus || hadFocus || (!cats.hasFocus() && currentFocus == null)) -> { channels.scrollToPosition(0); focusChannel(0) }
                    else -> channels.scrollToPosition(0)
                }
                // elenco vuoto con il cursore sull'elenco: va sulla categoria in uso (non sulla freccia in alto); cursore tenuto
                // dall'elenco senza un canale da ritrovare: va su un canale in vista
                if (count == 0 && hadFocus) cats.focusAt(catAdapter.selected)
                else if (hadFocus) channels.post { if (channels.isFocused) channels.focusVisible() }
            }
        }
    }

    private fun focusChannel(pos: Int) {
        channels.scrollToPosition(pos)
        guard.last = pos
        // appena l'elenco lo ha disegnato (prima due soli tentativi: sulle chiavette lente andavano a vuoto)
        channels.focusWhenReady(pos)
    }

    /* ---------------- canale selezionato ---------------- */
    private fun onChannelFocus(pos: Int) {
        if (pos == curPos && curRow != null) return
        curPos = pos
        val c = chAdapter.cursor ?: return
        curRow = try { if (c.isClosed || !c.moveToPosition(pos)) return; Db.current(c) } catch (_: Exception) { return }
        // l'anteprima NON si ferma spostandosi: continua sul canale che sta andando finché non si preme OK su un altro.
        // Stesso canale ritrovato dopo un aggiornamento dell'elenco: si aggiorna solo il suo numero interno.
        if (previewId != 0L && curRow?.s("k") == previewK) previewId = curRow?.l("_id") ?: previewId
        previewHint()
        // 4.1.24: il cursore si è spostato: la guida chiesta per il canale di prima non serve più (non quando sopra c'è lo schermo intero, che ha la sua)
        if (!stopped && !grown) Epg.drop()
        App.main.removeCallbacks(previewR)
        App.main.postDelayed(previewR, 180)
    }

    /**
     * OK sul canale: se è quello in anteprima si apre a schermo intero,
     * altrimenti l'anteprima passa a questo canale (1° OK anteprima, 2° OK schermo intero).
     */
    private fun onChannelClick(pos: Int) {
        val c = chAdapter.cursor ?: return
        val k = try { if (pos < 0 || c.isClosed || !c.moveToPosition(pos)) return; c.getString(1) ?: "" } catch (_: Exception) { return }
        if (posto.aspetta && k == seatK) { posto.ok(); return } // 4.1.29: davanti a «una sola connessione» OK richiede il posto
        if (!previewOn() || (previewId > 0 && k == previewK) || k == failedK) { failedK = ""; play(pos); return }
        if (pos != curPos || curRow == null) onChannelFocus(pos) // al tocco (telefoni) il canale non prende il focus
        startVideo()
    }

    /** scritta sul riquadro: cosa succede premendo OK sul canale selezionato */
    private fun previewHint() {
        if (previewId == 0L) { idleHint(); return }
        val r = curRow
        if (r == null || r.s("k") == previewK) hint(key() + " · schermo intero")
        else hint("In onda: $previewName · " + key() + " per cambiare")
    }

    private fun key() = if (channels.isInTouchMode) "Tocca" else "OK"

    private fun hint(t: String?) {
        if (grown) return // video a tutto schermo: la scritta torna con il riquadro
        if (t == null) { phint.visibility = View.GONE; return }
        phint.text = t
        phint.visibility = View.VISIBLE
    }

    /** suggerimento nel riquadro quando il video non è partito */
    private fun idleHint() = hint(if (posto.aspetta && curRow?.s("k") == seatK) key() + " · riprova" else if (previewOn() && curRow != null) key() + " · anteprima" else null)

    /**
     * 4.1.29: il pannello ha detto no all'anteprima («è ammessa una sola connessione»). Prima la scritta era un avviso che spariva dopo un
     * attimo; adesso resta nel riquadro, OK sullo stesso canale richiede, e l'app richiede da sola ogni 15 secondi ([Posto]). Appena il posto
     * è libero l'anteprima di quel canale parte. Un altro canale scelto con OK, lo schermo intero o l'uscita la tolgono
     */
    private val posto = Posto({ !isFinishing && !stopped && !grown && !handoff }) { pmsg.text = it; pmsg.visibility = View.VISIBLE }
    private lateinit var pmsg: TextView
    private var seatK = ""
    private fun waitSeat(r: Db.Row, text: String) {
        seatOff()
        seatK = r.s("k")
        posto.aspetta(seatK, "live", r.s("name"), text) { seatOff(); startVideo(r) }
        idleHint()
    }
    private fun seatOff() {
        App.main.removeCallbacks(pvLineaR)
        pvLinea.basta()
        posto.basta()
        seatK = ""
        if (::pmsg.isInitialized) pmsg.visibility = View.GONE
    }

    private fun updatePreview() {
        val r = curRow ?: return
        val name = r.s("name")
        previewHint()
        pch.text = if (previewId != 0L) previewLabel else (if (r.l("num") > 0) r.l("num").toString() + " · " else "") + name
        Ui.img(plogo, r.s("logo"), Ui.dp(this, 72), Ui.dp(this, 72))
        favBtn.setImageResource(if (favSet.contains(r.s("k"))) R.drawable.ic_heart_fill else R.drawable.ic_heart)
        nowTitle.text = name
        nowRow.visibility = View.GONE
        nowDesc.text = ""
        next.visibility = View.GONE
        val p = K.pl(r.s("pl"))
        val sid = r.s("sid")
        // senza server Xtream resta la guida XMLTV (se è stata letta): si riconosce il canale dall'id della guida o dal nome
        if ((p?.xt == null || sid.isEmpty()) && !Epg.ready()) { nowDesc.text = "Guida TV non disponibile per questo canale."; return }
        val pos = curPos
        // 4.1.24: una richiesta alla volta e su un thread suo, mai mentre un canale si sta aprendo ([Epg.ask]). Prima ogni canale toccato
        // dal cursore occupava per 10 + 15 secondi uno dei due thread da cui partiva anche l'anteprima
        Epg.ask(p, sid, 4, r.s("epg"), r.s("name")) { list ->
            if (curRow !== r || isFinishing) return@ask // già passati a un altro canale
            showEpg(list)
            chAdapter.notifyItemChanged(pos)
        }
    }

    private fun showEpg(list: List<Prog>) {
        val now = list.firstOrNull()
        if (now == null) { nowDesc.text = "Nessuna informazione sul programma."; return }
        nowTitle.text = now.title
        nowRow.visibility = View.VISIBLE
        nowTime.text = Ui.hm(now.start) + " – " + Ui.hm(now.end)
        nowBar.progress = now.progress()
        nowLeft.text = "mancano " + Ui.minutes(now.end - System.currentTimeMillis())
        nowDesc.text = now.desc
        val n = list.getOrNull(1)
        if (n != null) { next.visibility = View.VISIBLE; next.text = "DOPO   " + Ui.hm(n.start) + "   " + n.title }
    }

    /* ---------------- anteprima nel riquadro (al primo OK) ---------------- */
    /** il video parte solo quando il cliente lo chiede: scorrere la lista resta leggero anche sulle chiavette vecchie */
    private fun previewOn(): Boolean = Store.preview != "off"

    /* 4.1.24: il riquadro riprova con la stessa regola dello schermo intero ([Riapri]). Prima al primo errore scriveva «Anteprima non
       disponibile», e se il server chiudeva il flusso restava fermo sull'ultima immagine, senza rotellina */
    private var pvFails = 0
    private var pvPlayed = false
    private var pvGood = 0
    private var pvWait = false
    private var pvOpenAt = 0L
    private var pvBufAt = 0L
    private var pvRefN = 0
    private var pvRefAt = 0L
    /** da quando il riquadro non mostra video buono (0 = va): oltre [Riapri.PREVIEW_MAX_MS] si ferma */
    private var pvDownAt = 0L
    /** 4.1.27: byte contati all'apertura ([PvLend.Loan]); risposte «occupato» aspettate ([Fermo.slotHold], [HlsNo.waits]) */
    private var pvBytes0 = 0L
    private var pvSlotN = 0
    /* 4.1.27 ([HlsNo]): il canale parte in HLS (scelto dal pannello o a mano) e l'HLS non si apre: il riquadro prova il TS dello stesso canale, con
       o senza profilo. Prima apriva solo il primo indirizzo, e restava nero per due minuti anche dove il TS andava */
    /** l'altro formato dello stesso canale ("" = non c'è, o «x.fermo» è spenta) e l'indirizzo di partenza. 4.1.29: prima solo dall'HLS al TS, adesso
     *  anche dal TS all'HLS ([Nero]); quello che vale solo per l'HLS di partenza ([HlsNo]) guarda [pvHls] */
    private var pvTs = ""
    private var pvHome = ""
    private fun pvHls(): Boolean = pvTs.isNotEmpty() && Players.isHls(pvHome)
    /* 4.1.29 «cinque secondi di nero» ([Nero]), la stessa regola dello schermo intero, con o senza profilo: molti clienti aprono prima qui. I secondi
       passati qui contano anche dopo il secondo OK ([Nero.tell]). [pvAnswer] = «c'è l'HLS?»; [pvDark] = secondi di audio senza immagine; [pvMove] =
       secondi di fila con l'immagine che si muove; [pvFirma] e [pvMem] = firma del canale e «si è partiti dal formato che andava bene l'ultima volta» */
    private val pvNero = Nero()
    private var pvAnswer = Fermo.NONE
    private var pvSure = false
    private var pvAskN = 0
    private var pvDark = 0
    private var pvMove = 0
    private var pvN = -1
    private var pvFirma = ""
    private var pvMem = false
    /** come a schermo intero (PlayerActivity.mioAt e mioVia): da quando il server rifiuta il formato imparato; lo si è lasciato per questo */
    private var pvMemAt = 0L
    private var pvMemVia = false
    /** la domanda «c'è l'HLS?» in viaggio: si chiude appena non serve più ([pvAskBasta]) */
    private var pvDom: Domanda? = null
    private var pvNote = ""
    private val pvNo = HlsNo()
    /** resta sul TS o torna all'HLS? La stessa regola dello schermo intero */
    private val pvFmt = FermoFmt()
    /** perché l'HLS è stato lasciato ("" = non lo si è lasciato): lo schermo intero riparte dal TS e lo dice al pannello */
    private var pvWhy = ""
    /** secondi di video di questa apertura */
    private var pvSec = 0
    /** il riquadro è sul TS messo dall'app */
    private fun pvAway(): Boolean = pvTs.isNotEmpty() && previewUrl == pvTs
    /** il riquadro passa a [url], un altro indirizzo dello stesso canale: si apre alla prossima riapertura */
    private fun pvGo(url: String) {
        previewUrl = url; previewShown = false; pvSlotN = 0
        Solid.liveTs = if ((Remote.solid() || Vero.now()) && PvLend.on() && !Players.isHls(url)) url else ""; Solid.joins = 0
    }
    private fun pvMono(): Long = android.os.SystemClock.elapsedRealtime()
    private val pvRetryR = Runnable { pvOpen() }
    private val pvTick = object : Runnable { override fun run() { val my = videoSeq; pvVpn(); if (my == videoSeq) pvCheck(); if (my == videoSeq) pvIntervento(); if (my == videoSeq && previewId != 0L) App.main.postDelayed(this, 1_000) } }
    /** 4.1.29: VPN obbligatoria caduta con il riquadro acceso: il video andava avanti fuori dal tunnel (lo schermo intero si ferma già). Si chiude,
     *  e [startVideo] riapre lo stesso canale solo se la VPN torna */
    private fun pvVpn() {
        if (previewId == 0L || grown || handoff || !Vpns.gateClosed()) return
        val r = pvRow
        stopVideo()
        if (r != null) startVideo(r)
    }

    /** niente più tentativi né controlli in programma per il riquadro */
    private fun pvQuiet() {
        pvWait = false
        pvNo.close(); Subito.close(); pvAskBasta()
        App.main.removeCallbacks(pvRetryR)
        App.main.removeCallbacks(pvTick)
    }

    /** apre (o riapre) nel riquadro l'indirizzo dell'anteprima */
    private fun pvOpen() {
        pvWait = false
        val p = player ?: return
        if (previewId == 0L || grown || handoff || isFinishing || previewUrl.isEmpty()) return
        pvOpenAt = pvMono(); pvBufAt = 0L; pvSec = 0; pvDark = 0; pvMove = 0; pvN = -1
        pvNero.opened(pvOpenAt)
        pvBytes0 = FilmMeter.bytes.get()
        HlsNo.opening = if (pvHls() && !pvAway() && pvFmt.backOk(pvOpenAt) && !pvNero.lineWait(pvOpenAt)) pvNo else null
        val hls = Players.isHls(previewUrl); val dark = Fermo.now() && !pvPlayed
        Subito.open(hls = dark && hls && ((pvAway() && pvNero.quick) || (pvMem && !pvAway())), ts = dark && !hls && !pvAway() && pvTs.isNotEmpty() && !pvNero.used && pvAnswer != Fermo.NO,
            line = dark && !hls && pvAway() && pvNero.line)
        Solid.alien = false
        p.setMediaItem(Players.item(previewUrl))
        p.prepare()
        p.playWhenReady = true
    }

    /** una volta al secondo mentre il riquadro va: la visione buona azzera i tentativi; fermo in caricamento senza errore = si riapre */
    private fun pvCheck() {
        val p = player ?: return
        if (previewId == 0L || grown || handoff) return
        val n = p.videoDecoderCounters?.let { it.ensureUpdated(); it.renderedOutputBufferCount } ?: 0
        val radio = p.playbackState == Player.STATE_READY && pvVideo(p) == false
        pvMove = if (p.isPlaying && (radio || (previewShown && n != pvN))) pvMove + 1 else 0; pvN = n
        pvDark = if (p.isPlaying && !previewShown && !radio) pvDark + 1 else 0
        if (pvMove >= Modo.GOOD_SEC) pvBuono()
        if (pvNeroTick() || pvWait) return
        if (p.isPlaying) {
            pvBufAt = 0L; pvSec++
            if (++pvGood >= Modo.GOOD_SEC) {
                pvPlayed = true; pvFails = 0; pvRefN = 0; pvDownAt = 0L; pvSlotN = 0
                if (pvAway()) pvTs = "" else if (Players.isHls(previewUrl)) pvNo.good() // il TS va: da qui è lui l'indirizzo del riquadro
            }
            return
        }
        pvGood = 0
        if (p.playbackState != Player.STATE_BUFFERING || !p.playWhenReady) { pvBufAt = 0L; return }
        val now = pvMono()
        if (pvBufAt == 0L) pvBufAt = now
        val max = Modo.waitMs(if (Players.isHls(previewUrl)) "hls" else "ts").let { if (pvAway()) pvNero.waitMs(now, Players.isHls(previewUrl), 2_500, it) else it }
        if (now - pvBufAt >= max) pvFail(net = true, refused = false, mute = true, why = HlsNo.mute(previewShown, max / 1000))
    }

    /** il flusso ha il video? null = non si sa ancora */
    private fun pvVideo(p: Player): Boolean? = try { p.currentTracks.groups.let { g -> if (g.isEmpty()) null else g.any { it.type == androidx.media3.common.C.TRACK_TYPE_VIDEO } } } catch (_: Throwable) { null }

    /** 4.1.29 ([Nero]): canale ancora nero nel riquadro: a 3 secondi si chiede se l'HLS c'è, a 5 si cambia. true = si sta cambiando */
    private fun pvNeroTick(): Boolean {
        val p = player ?: return false
        if (previewId == 0L || grown || handoff || isFinishing || pvTs.isEmpty()) return false
        val now = pvMono()
        val ready = p.playbackState == Player.STATE_READY
        if (previewShown || (ready && pvVideo(p) == false)) { pvNero.shown(now); if (previewShown && Players.isHls(previewUrl)) Ricordo.lineOk(pvFirma); return false }
        if (pvLinea.scritta) { pvNero.again(); return false }
        if (Net.type() == "none" || Vpns.gateClosed()) { pvNero.shift(now); return false }
        val load = p.playbackState == Player.STATE_BUFFERING
        if (load || ready) pvNero.feed(now, p.totalBufferedDuration, FilmMeter.bytes.get())
        // l'altro formato, messo perché era nero, ha l'audio e nemmeno lui l'immagine: si torna a quello di partenza
        if (pvAway()) { if (!pvWait && pvNero.quick && pvDark >= Fermo.SEC) { pvFail(net = true, refused = false, mute = true, why = "video nero da $pvDark s"); return true }; return false }
        if (pvFmt.left > 0 || (!load && !ready && !pvWait)) return false
        val hls = Players.isHls(previewUrl)
        when (pvNero.tick(now, hls, true, pvAnswer, pvSure, 2_500, if (ready) pvDark else -1, doubt = FermoMemo.doubt(pvNote, true), slow = Ricordo.isSlow(previewK, pvFirma), tried = Ricordo.wasTried(previewK, pvFirma), lineNo = Ricordo.lineNo(pvFirma))) {
            Nero.ASK -> pvAsk()
            Nero.GO -> {
                if (pvWait) { App.main.removeCallbacks(pvRetryR); pvWait = false }
                pvFail(net = true, refused = false, mute = true, why = Nero.why(pvNero.ms(now), hls, Fermo.plain(null, Line.device())), black = true)
                return true
            }
        }
        return false
    }

    /** «c'è anche in HLS?», mentre il TS continua a provare ([Players.askHls]). Vale solo la risposta all'ultima domanda, per il canale di adesso */
    private fun pvAsk() {
        val before = FermoFmt.hlsAt; val at = pvMono()
        pvAnswer = Fermo.ASKING; FermoFmt.hlsAt = at
        val my = videoSeq; val asked = ++pvAskN
        pvDom = Players.askHls(this, pvTs) { a, sure, http -> App.main.post {
            if (Fermo.answerMine(asked, pvAskN, my, videoSeq, pvAnswer)) {
                pvDom = null
                if (http >= 400 && FermoFmt.hlsAt == at) FermoFmt.hlsAt = before // rifiutata: nessun collegamento aperto (PlayerActivity.fermoAsk)
                pvAnswer = Nero.read(a, http, Ricordo.wasOk(pvFirma)); pvSure = sure; pvNeroTick()
            }
        } }
    }
    private fun pvAskBasta() { pvDom?.close(); pvDom = null; if (pvAnswer == Fermo.ASKING) pvAnswer = Fermo.NONE }

    /** l'immagine va da [Modo.GOOD_SEC] secondi: se è l'altro formato, e quello di partenza non era partito, la prossima volta si comincia da qui
     *  ([Ricordo]: finché l'app resta aperta). Se invece è partito da solo quello di partenza, dopo che l'altro non era andato, lì è solo lento */
    private fun pvBuono() {
        if (!Fermo.now()) return
        val hls = Players.isHls(previewUrl)
        if (pvNero.swapped) { if (pvNero.fair) Ricordo.learn(previewK, pvFirma, hls, home = pvPanelHls, late = pvNero.late); pvNero.keep() }
        else if (pvNero.failed && previewUrl == pvHome) { Ricordo.slow(previewK, pvFirma); pvNero.keep() }
        else if (pvMemVia && previewUrl == pvHome) { pvMemVia = false; Ricordo.forget(previewK) }
    }
    /** 4.1.29: si era partiti dal formato imparato e oggi non va: si riparte dal primo indirizzo, come un canale appena scelto (PlayerActivity.neroRestart).
     *  L'altro resta possibile: prima, se il primo era nero come sempre, il riquadro non ne usciva più */
    private fun pvRestart(line: Boolean, no: Boolean) {
        if (line) pvMemVia = true else Ricordo.gone(previewK, pvFirma, no)
        val was = previewUrl
        pvAskBasta(); pvMem = false; pvMemAt = 0L; pvWhy = ""
        pvGo(pvTs); pvHome = previewUrl; pvTs = was
        pvNo.open(); pvFmt.open(); pvNero.open(); pvAnswer = Fermo.NONE; pvSure = false
        if (line) pvFails = maxOf(pvFails, Modo.TRIES - 1)
    }
    /** il primo indirizzo del canale, quello del «Formato» del pannello, è un HLS */
    private var pvPanelHls = false

    /* 4.1.29 ([Occupata]): il server dei canali dice «linea già in uso», e insiste: la stessa scritta dello schermo intero, nel riquadro. Si
       riprova piano da soli, con la scritta a video finché il canale non va; OK apre lo schermo intero, come dopo «Anteprima non disponibile» */
    private val pvLinea = Occupata()
    private var pvRow: Db.Row? = null
    private val pvLineaR = Runnable { if (!isFinishing && !stopped && !grown && !handoff && previewId == 0L && pvLinea.scritta) pvRow?.let { startVideo(it, linea = true) } }
    private fun pvOccupata(p: Player) {
        val now = pvMono()
        pvLinea.mostra(now)
        pvEnd(p)
        pmsg.text = Occupata.TESTO + "\n" + key() + " su questo canale: schermo intero"; pmsg.visibility = View.VISIBLE // il suggerimento in alto è coperto dalla scritta
        hint(key() + ": schermo intero")
        App.main.removeCallbacks(pvLineaR)
        val ms = pvLinea.pausa(now)
        if (ms != Occupata.MAI) App.main.postDelayed(pvLineaR, ms)
    }
    /** 4.1.29: i tentativi dietro la scritta non sono «sta guardando»: si tiene da parte, e lo si dice quando il canale va ([pvDice]) */
    private var pvSay: Pulse.Watch? = null
    private fun pvDice() { pvSay?.let { pvSay = null; Pulse.watch(it) } }
    /** il riquadro si ferma: niente più in onda, e il pannello lo sa */
    private fun pvEnd(p: Player) {
        pvQuiet()
        try { p.stop() } catch (_: Exception) {}
        Filo.presto()
        if (previewId != 0L) Pulse.zitta(this)
        pvSay = null
        Limite.forget() // il posto è libero per un'altra TV, come quando si arrende lo schermo intero
        previewId = 0
        failedK = previewK
        Players.previewing = false
        Players.openEnd()
        pview?.visibility = View.INVISIBLE
        pspin.visibility = View.GONE
    }

    /** il flusso del riquadro si è chiuso, ha dato errore o è fermo: si riapre lo stesso indirizzo, oppure «Anteprima non disponibile».
     *  [net] = guaio di rete; [refused] = rifiuto chiaro del server (401, 403); [busy] = occupato o vietato ([SLOT_BUSY]). 4.1.27: [code] e [http] =
     *  errore del lettore e risposta del server (0 = non c'è); [mute] = aperto e rimasto senza dati; [why] = il motivo, per il pannello. 4.1.29:
     *  [black] = ancora nero dopo 5 secondi, si passa all'altro formato ([Nero]) */
    private fun pvFail(net: Boolean, refused: Boolean, busy: Boolean = false, code: Int = 0, http: Int = 0, mute: Boolean = false, why: String = "", black: Boolean = false) {
        val p = player ?: return
        if (previewId == 0L || grown || handoff || pvWait || isFinishing) return
        pvGood = 0; pvBufAt = 0L
        val now = pvMono()
        // (come a schermo intero: non sull'HLS messo in fretta, da lì prima si torna al TS)
        val full = code in 2000..2999 && pvLinea.risposta(http, now)
        if (full && !(pvAway() && pvNero.quick && !pvNero.gone && Players.isHls(previewUrl))) { pvOccupata(p); return }
        if (pvLinea.scritta) { seatOff(); pvDice() } // adesso il guaio è un altro
        else if (mute && pvNero.quick) pvLinea.basta() // collegati, ma senza dati: non è più la linea occupata
        if (busy || refused) pvNero.again() // 4.1.29: linea occupata o rifiutata: non è il formato, i secondi di nero ripartono
        // 4.1.27 ([HlsNo]): il TS messo al posto dell'HLS ha fatto vedere il canale: da qui è lui l'indirizzo del riquadro, con le regole di sempre
        // (4.1.29: non un HLS messo perché era nero, e nero anche lui: da lì si torna al TS, [Nero])
        val buio = pvNero.quick && pvDark > 0 && Players.isHls(previewUrl)
        if (pvAway() && (previewShown || (pvSec >= FermoFmt.SEEN_SEC && !buio))) pvTs = ""
        val away = pvAway()
        // il TS non va nemmeno lui: si torna all'HLS, e al TS non prima di un minuto ([FermoFmt]). Se è un rifiuto il conto dei rifiuti continua
        // 4.1.29: come a schermo intero (PlayerActivity.fermoFailed): «occupato» anche in TS è la linea; e un HLS messo in fretta si lascia al 2° «vietato»
        val both = away && busy && ((pvNero.line && !Players.isHls(previewUrl)) || (pvNero.quick && Players.isHls(previewUrl) && pvNero.refuse(now, http, pvFirma)))
        // [sec] = secondi di canale visto: l'audio senza immagine di un HLS nero non è un canale che va
        val sec = if (buio) 0 else pvSec
        val left = away && (both || pvFmt.fail(now, sec, busy, pvNero.busyMs(Players.isHls(previewUrl), Ricordo.wasOk(pvFirma), Fermo.busyMs(http)), passing = !mute && net && !busy && (http == 0 || http >= 500)))
        if (left && !busy && pvNero.quick && Players.isHls(previewUrl)) Ricordo.tried(previewK, pvFirma) // provato e non va: la prossima volta il primo formato ha qualche secondo in più
        if (left) { if (pvNero.line && busy) pvFmt.open() else pvFmt.leave(now, sec); pvNero.back(now, busy); pvWhy = ""; pvGo(pvHome); if (!refused) FermoFmt.hlsAt = now }
        // 4.1.27: tornati dallo schermo intero dove l'app era passata all'HLS: la linea può risultare ancora in uso. Si aspetta, con delle
        // pause, senza contare il tentativo né il rifiuto (come a schermo intero, [Fermo.slotHold])
        // (4.1.29: e senza profilo dopo che l'app ha provato l'altro formato, «occupato» anche lui: è la linea, e il riquadro la aspetta)
        val hold = busy && !away && (Modo.now() != Modo.OFF || pvFmt.left > 0) && Fermo.now() && Fermo.slotHold(now, FermoFmt.hlsAt)
        // l'HLS di partenza non è mai andato e non si apre: tocca al TS. Con la rete di casa assente no: lì il formato non c'entra
        // Si guarda prima di aspettare la linea ([hold]): il secondo rifiuto di fila, o 5 secondi di «occupato», bastano anche lì
        val none = code in 2000..2999 && Net.type() == "none"
        // il formato imparato e il server lo rifiuta: è la linea, si aspetta qui senza contare i tentativi ([Nero.MINE_MS])
        val shut = pvMem && !away && !none && !previewShown && !pvPlayed && (busy || refused)
        if (shut && pvMemAt == 0L) pvMemAt = now
        val waitMine = shut && now - pvMemAt < Nero.MINE_MS
        // 4.1.29 ([Nero]): dal TS all'HLS quando è nero da 5 secondi, o subito se il server dice che il TS non c'è (404, 410) e l'HLS non l'ha già negato
        val turn = pvTs.isNotEmpty() && !away && !none && !waitMine && (if (black) true else if (!pvHls()) !mute && !busy && !refused && !previewShown && !pvPlayed && pvAnswer != Fermo.NO && Nero.sureNo(code, http)
            else if (mute) !pvNo.was else pvNo.fail(code, http, now)) && pvFmt.backOk(now) && (black || !pvNero.lineWait(now))
        val daCapo = pvMem && !away && !waitMine && (turn || shut) // si riparte dal primo indirizzo ([pvRestart])
        val slot = (hold || waitMine) && !turn && !daCapo
        // sul TS appena messo «occupato» può essere ancora l'apertura di prima: si aspetta con le pause di quel caso, come a schermo intero
        val held = slot || (busy && away && !left)
        // prima di quei 5 secondi si aspetta: non è un tentativo fallito, se no il riquadro si fermava con la scritta prima di provare il TS
        val waits = pvHls() && !away && !turn && !daCapo && !held && pvFmt.backOk(now) && pvNo.waits(code, now)
        if (waits) pvSlotN++ else if (!held) pvFails++
        if (refused && (!slot || waitMine)) { if (pvRefN++ == 0) pvRefAt = now } else pvRefN = 0
        if (pvDownAt == 0L) pvDownAt = now
        // pezzi dell'HLS che non si leggono: anche senza profilo si fa il secondo tentativo, quello dopo il quale tocca al TS
        val again = pvHls() && !away && !pvNo.was && code in 3000..3999 && pvFmt.backOk(now)
        // il riquadro non insiste per sempre: dopo due minuti senza video si ferma con la sua scritta ([Riapri.previewOver])
        val wait = if (Riapri.previewOver(now - pvDownAt)) Riapri.STOP else if (turn || daCapo) Fermo.MIN_WAIT_MS else if (held) { ++pvSlotN; pvNero.slotWait(pvSlotN, Fermo.slotWait(pvSlotN), waitMine) }
            else Riapri.next(Modo.now(), Vero.now(), pvPlayed, pvFails + (if (waits) pvSlotN else 0), net || again, now - pvOpenAt, pvRefN, now - pvRefAt, mine = pvFails).let { if (waits) pvNo.pause(it, now) else it }
        if (wait == Riapri.STOP) {
            if (pvLinea.colpa(now)) { pvOccupata(p); return } // 4.1.29
            pvEnd(p)
            hint("Anteprima non disponibile · " + key() + ": schermo intero")
            return
        }
        pvWait = true
        try { p.stop() } catch (_: Exception) {} // il collegamento di prima si chiude prima di riaprire
        Filo.presto()
        if (daCapo) pvRestart(line = shut, no = Players.isHls(previewUrl) && Nero.sureNo(code, http))
        else if (turn) { pvAskBasta(); pvWhy = why; pvGo(pvTs); pvFmt.arrive(now); pvNero.swap(now, fast = true, busy = busy && !refused, no = Nero.sureNo(code, http)) }
        pspin.visibility = View.VISIBLE
        App.main.removeCallbacks(pvRetryR)
        App.main.postDelayed(pvRetryR, wait)
    }

    /** [row] = il canale che aspettava il posto ([waitSeat]); null = quello su cui sta il cursore. [linea] = tentativo da solo dietro la scritta
     *  della linea occupata ([pvOccupata]): la scritta resta finché il canale non va */
    private fun startVideo(row: Db.Row? = null, linea: Boolean = false) {
        if (!previewOn() || isFinishing) return
        if (Updater.blocked(this)) return // aggiornamento obbligatorio: prima l'installazione
        val r = row ?: curRow ?: return
        if (!linea) seatOff()
        val full = Play.liveUrls(r).firstOrNull() ?: run { if (linea) seatOff() else playRow(r.l("_id"), r.s("k")); return }
        pvRow = r
        // canale diverso già in anteprima: si chiude prima (un decoder e una visione alla volta per il pannello)
        if (previewId != 0L) stopVideo()
        val id = r.l("_id")
        previewId = id
        pvInt.aperto(Play.firma()) // 4.1.29
        failedK = ""
        Players.previewing = true // niente lavori di fondo (liste, APK) finché il riquadro va
        Players.openStart() // 4.1.24: finché il canale si apre la guida TV non chiede niente al fornitore
        previewK = r.s("k")
        // quello che si sa dell'HLS è del canale di prima: si azzera subito. Con un secondo OK svelto, prima che questo canale si apra ([playRow]), passava allo schermo intero
        pvNo.open(); pvFmt.open(); pvWhy = ""; pvTs = ""; pvNero.open(); pvAnswer = Fermo.NONE; pvSure = false; pvAskN++
        previewName = r.s("name")
        previewLabel = (if (r.l("num") > 0) r.l("num").toString() + " · " else "") + r.s("name")
        val my = ++videoSeq
        pspin.visibility = View.VISIBLE
        previewHint() // 4.1.29: il canale che aspettava il posto può non essere quello del cursore
        if (row != null) pch.text = previewLabel
        // 4.1.24 «x.vero»: nel riquadro il canale scelto, non la sua versione HD (vedi QualityPolicy.previewQ)
        val chosen = Vero.now()
        val weak = App.tiny || App.max || Line.device() == "D"
        // con «x.vero» il canale scelto passa dagli stessi tetti dello schermo intero (PlayerActivity.tune): «Qualità video», «Leggerissima»,
        // qualità adattiva. Letti qui, sul thread principale, come fa lo schermo intero
        val adapt = Remote.player("o.adaptQ", "true") != "false"
        val qSet = Remote.player("p.quality", "auto")
        val dev = Line.device()
        val screen4k = Line.screen4k(this)
        val heavyCap = Line.heavyCap()
        val lineQ = QualityPolicy.lineQ(Line.net() == Line.WEAK, Line.bw, Line.bwFresh())
        // 4.1.24: thread dell'avvio dei canali ([chan]). Prima era quello della guida TV, delle prove dei DNS e degli invii al pannello
        chan {
            // canali FHD e 4K: la versione HD dello stesso canale se la playlist ne ha (niente HEVC: pesa di più da decodificare),
            // altrimenti la più leggera; i canali HD e SD restano come sono
            val light = try {
                val vs = Db.variants(r)
                val q0 = Quality.rank(r.s("name"))
                // un 4K che questa TV non regge (chiavetta debole, o congelato qui nelle ultime 12 ore: UhdMemo) resta alla regola di sempre
                val no4k = q0 >= 4 && (weak || (chosen && UhdMemo.isAvoided(r.s("k"))))
                if (chosen && !no4k)
                    QualityPolicy.previewPick(QualityPolicy.V(id, r.l("q").toInt(), r.l("hevc") == 1L), vs.map { QualityPolicy.V(it.id, it.q, it.hevc) }, adapt, qSet, App.max, dev, screen4k, heavyCap, lineQ)
                        ?.let { pick -> vs.firstOrNull { it.id == pick } }
                else QualityPolicy.previewQ(q0, vs.map { it.q to it.hevc }, chosen, no4k)?.let { q -> vs.firstOrNull { it.q == q && !it.hevc } }
            } catch (_: Exception) { null }
            val all = light?.let { Db.one("live", it.id) }?.let { Play.liveUrls(it) }?.ifEmpty { null } ?: Play.liveUrls(r)
            val url0 = all.firstOrNull() ?: full
            val fermo = Fermo.now() // 4.1.27 ([HlsNo]), 4.1.29 ([Nero])
            // VPN «sempre attiva»: anche l'anteprima passa dalla VPN. 3.5.0: senza VPN niente anteprima (si riaccende da sola)
            if (!Vpns.awaitForced()) { ui { if (my == videoSeq) { previewId = 0; Players.previewing = false; Players.openEnd(); pspin.visibility = View.GONE; seatOff(); idleHint(); Ui.toast(VpnGate.BLOCKED_MSG) } }; return@chan }
            if (my != videoSeq) return@chan // nel frattempo si è passati a un altro canale
            // Seconda verifica: se il pannello ha appena detto «limite raggiunto» a questa TV, finché non dice sì l'anteprima aspetta la
            // risposta come prima della 4.1.24 ([Limite.wary]): una TV oltre il limite non riapre il collegamento con il fornitore a ogni OK
            val k = r.s("k")
            // 4.1.29: e lo stesso i tentativi da soli dietro la scritta della linea occupata: il posto è stato lasciato ([pvEnd]), si richiede
            val first = Limite.wary() || (linea && Panel.streamLimited())
            val block = if (first) Limite.first(k, "live", r.s("name")) else null
            ui {
                if (isFinishing || my != videoSeq || previewK != k) return@ui
                // 4.1.29 ([Ricordo]): se l'ultima volta, con l'app ancora aperta, il canale era partito solo con l'altro formato si comincia da lì
                pvPanelHls = Players.isHls(url0); pvFirma = Ricordo.sig(Remote.liveFmt(), url0)
                val buono = if (fermo && all.isNotEmpty()) Ricordo.start(k, pvFirma, all.map { Players.isHls(it) }) else 0
                val url = all.getOrNull(buono) ?: url0
                val ts = if (fermo) all.firstOrNull { Players.isHls(it) != Players.isHls(url) } ?: "" else ""
                if (block != null) { previewId = 0; Players.previewing = false; Players.openEnd(); pspin.visibility = View.GONE; waitSeat(r, block); return@ui }
                // 4.1.23: il pannello ha cambiato la scorta: il lettore del riquadro si rifà (al 2° OK è lui lo schermo intero)
                if (player != null && pvSig != Players.bufSig()) releaseVideo()
                val p = player ?: Players.build(this, true, preview = true).also { pl ->
                    player = pl
                    pvSig = Players.bufSig()
                    val v = PlayerView(this)
                    v.useController = false
                    v.setShutterBackgroundColor(0)
                    pvideo.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                    v.player = pl
                    pview = v
                    pl.addListener(object : Player.Listener {
                        override fun onPlaybackStateChanged(state: Int) {
                            if (previewId == 0L || grown) return
                            if (state == Player.STATE_READY && pvLinea.scritta) { seatOff(); pvDice() } // 4.1.29: la linea si è liberata
                            pspin.visibility = if (state == Player.STATE_BUFFERING || pvWait) View.VISIBLE else View.GONE
                            // 4.1.24: il server ha chiuso il flusso: si riapre (prima il riquadro restava sull'ultima immagine)
                            if (state == Player.STATE_ENDED) pvFail(net = true, refused = false, why = "il flusso si è chiuso")
                            if (state == Player.STATE_READY) { if (pvAway()) pvNo.close() else pvNo.ready(); Subito.close() } // partito: da qui la lista ha i suoi tentativi di sempre
                        }
                        override fun onRenderedFirstFrame() { previewShown = true; Players.openEnd() }
                        override fun onPlayerError(error: PlaybackException) {
                            if (grown) return // a schermo intero ci pensa la sua schermata
                            // 4.1.24: come lo schermo intero, si riprova ([Riapri]); «Anteprima non disponibile» solo quando lì ci sarebbe il messaggio
                            // con «x.vero»: il TS chiuso dal server prima di mandare video è un guaio del server, si riprova ([Vero.early])
                            // (solo con la sorgente che si riattacca, [PvLend]: è lei che riconosce una pagina d'errore al posto del video)
                            val early = Vero.now() && PvLend.on() && !Players.isHls(previewUrl) && Vero.early(error.errorCode, Solid.alien)
                            val http = if (error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) httpCode(error) else 0
                            pvFail(Vero.network(error.errorCode) || early, refused = http in Vero.REFUSED, busy = http in SLOT_BUSY, code = error.errorCode, http = http,
                                why = error.errorCodeName.removePrefix("ERROR_CODE_").lowercase(java.util.Locale.ROOT) + httpSuffix(error))
                        }
                    })
                }
                pview?.visibility = View.VISIBLE
                previewUrl = url; previewShown = false
                Solid.liveTs = if ((Remote.solid() || chosen) && PvLend.on() && !Players.isHls(url)) url else ""; Solid.joins = 0 // prima di aprire: la tolleranza vale già dall'anteprima
                previewPlayId = if (url0 == full) id else light?.id ?: id
                pvFails = 0; pvPlayed = false; pvGood = 0; pvRefN = 0; pvDownAt = 0L; pvSlotN = 0
                pvHome = url; pvTs = ts; pvNo.open(); pvFmt.open(); pvWhy = ""
                pvMem = buono > 0; pvMemAt = 0L; pvMemVia = false; pvNero.open(); pvAnswer = Fermo.NONE; pvSure = false
                pvNote = if (fermo && Modo.now() != Modo.OFF) FermoMemo.of(k) else "" // gli appunti ci sono solo con un profilo
                App.main.removeCallbacks(pvRetryR)
                pvOpen()
                App.main.removeCallbacks(pvTick)
                App.main.postDelayed(pvTick, 1_000)
                // 4.1.24: il limite di visioni del pannello si chiede adesso, a canale già partito: l'anteprima è una visione come le
                // altre, ma non aspetta più la risposta. Se è un no il riquadro si ferma con la scritta del pannello.
                // Il pannello viene a sapere che cosa si guarda solo dopo il suo sì (subito, se l'abbonamento non ha un limite): vedi [Limite]
                val w = Pulse.Watch("live", "", r.s("name"), k, "", r.s("pl"))
                Pulse.parla(this, null); pvSay = null
                val yes: () -> Unit = { if (!isFinishing && !grown && previewId != 0L && previewK == k) { if (pvLinea.scritta) pvSay = w else Pulse.watch(w) } }
                // [first]: il sì è già arrivato qui sopra, prima dell'avvio
                if (first) yes() else Limite.ask(k, "live", r.s("name"), allowed = yes) { no ->
                    if (!isFinishing && !grown && previewId != 0L && previewK == k) { stopVideo(); if (!stopped) waitSeat(r, no) }
                }
            }
        }
    }

    /** [continua] = lo stesso canale si apre subito a schermo intero: il permesso del pannello resta ([Pulse.zitta]) */
    private fun stopVideo(continua: Boolean = false) {
        videoSeq++
        seatOff()
        pvQuiet()
        if (previewId != 0L) Pulse.zitta(this, continua)
        pvSay = null
        previewId = 0
        previewUrl = ""
        Players.previewing = false
        Players.openEnd()
        player?.let { try { it.stop(); it.clearMediaItems() } catch (_: Exception) {} }
        pview?.visibility = View.INVISIBLE
        pspin.visibility = View.GONE
        idleHint()
        // sul riquadro torna il nome del canale selezionato
        curRow?.let { pch.text = (if (it.l("num") > 0) it.l("num").toString() + " · " else "") + it.s("name") }
    }

    private fun releaseVideo() {
        try { player?.release() } catch (_: Exception) {}
        player = null
        pview?.player = null
        pvideo.removeAllViews()
        pview = null
    }

    /* ---------------- azioni ---------------- */
    private fun play(pos: Int) {
        val c = chAdapter.cursor ?: return
        val (id, k) = try { if (pos < 0 || c.isClosed || !c.moveToPosition(pos)) return; c.getLong(0) to (c.getString(1) ?: "") } catch (_: Exception) { return }
        playRow(id, k)
    }

    private fun playRow(id: Long, k: String) {
        if (Updater.blocked(this)) return // aggiornamento obbligatorio: prima l'installazione
        if (grown) return
        if (growFull(id, k)) return
        val target = if (Play.liveVlc()) VlcActivity::class.java else PlayerActivity::class.java // 4.0.2: TS in VLC come Wolf (Play.liveByTs)
        /* 16 dicembre 2026 (il titolare: «anche IBO One si apre molto veloce, il fornitore permette la doppia apertura per circa 2/3
           secondi»): arrivando dall'anteprima dello STESSO canale, lo schermo intero parte con poca scorta (Players.fastStart) e, sulle TV
           che reggono due video insieme, l'anteprima resta accesa finché lo schermo intero non mostra il primo fotogramma (al massimo
           [HANDOFF_MS]): niente schermo nero né attesa. Sulle chiavette deboli resta «un decoder alla volta» */
        val fromPv = previewId != 0L && previewK == k
        if (fromPv && pvFirma.isNotEmpty()) pvNero.tell(id, pvMono(), pvAnswer, pvSure).let { Nero.pass(it) } // 4.1.29: i secondi di nero passati qui contano
        val hlsWhy = if (fromPv) pvWhy else ""; val hlsN = if (fromPv) pvNo.tell() else 0; val hlsBusy = if (fromPv) pvNo.busyAt else 0L
        val keep = fromPv && target == PlayerActivity::class.java && !App.lite && !App.tiny && !App.max && Line.device() != "D" && PvHandoff.twoVideosOk(android.os.Build.MANUFACTURER, android.os.Build.MODEL)
        if (keep) {
            handoff = true
            // 4.1.24: il collegamento dell'anteprima si chiude PRIMA che lo schermo intero apra il suo (linee con un solo collegamento:
            // per 3 secondi erano due). Il riquadro resta con l'ultima immagine finché lo schermo intero mostra la sua
            pvQuiet()
            try { player?.stop() } catch (_: Exception) {}
            Players.onFullReady = { App.main.post { handoffEnd() } }
            App.main.removeCallbacks(handoffR); App.main.postDelayed(handoffR, HANDOFF_MS)
        } else {
            stopVideo(continua = fromPv)
            releaseVideo() // un solo decoder alla volta: l'anteprima si chiude prima dello schermo intero
        }
        Store.setLastLive(id, k)
        LiveStart.channel(k)
        lastFullK = k
        @Suppress("DEPRECATION")
        startActivityForResult(Intent(this, target).putExtra("kind", "live").putExtra("cat", curCat).putExtra("rowId", id).putExtra("byTs", Play.liveByTs()).putExtra("fromPv", fromPv).putExtra("hlsWhy", hlsWhy).putExtra("hlsN", hlsN).putExtra("hlsBusy", hlsBusy), 7)
    }

    /* ---------------- 4.1.14 «un lettore solo» (PvLend) ---------------- */
    private var grown = false
    private var shrink: (() -> Unit)? = null

    /** 2° OK sul canale in anteprima: il riquadro si allarga a tutto schermo, senza chiudere né riaprire niente */
    private fun growFull(id: Long, k: String): Boolean {
        val p = player ?: return false
        if (!PvLend.ok(PvLend.on(), previewId != 0L && previewK == k, Remote.engine("live"), previewUrl, p.playbackState)) return false
        videoSeq++
        grown = true
        Nero.pass(pvNero.tell(id, pvMono(), pvAnswer, pvSure)) // 4.1.29: i secondi di nero passati qui contano (prima di [pvQuiet], che chiude la domanda in viaggio)
        pvQuiet() // 4.1.24: da qui riapre lo schermo intero, non il riquadro
        Players.previewing = false
        PvLend.lend(PvLend.Loan(p, id, previewPlayId, previewUrl, { previewShown }, pvBytes0, pvBufAt) {
            // lo schermo intero ha il suo lettore o si è chiuso: quello dell'anteprima si libera (il pannello lo sa già da lì)
            previewId = 0
            previewUrl = ""
            releaseVideo()
        })
        growBox()
        Players.fullLimits(p)
        Store.setLastLive(id, k)
        LiveStart.channel(k)
        lastFullK = k
        @Suppress("DEPRECATION")
        startActivityForResult(Intent(this, PlayerOverActivity::class.java).putExtra("kind", "live").putExtra("cat", curCat).putExtra("rowId", id).putExtra("fromPv", true).putExtra("hlsWhy", pvWhy).putExtra("hlsN", pvNo.tell()).putExtra("hlsBusy", pvNo.busyAt), 7)
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
        return true
    }

    /** il video resta nella sua finestra e nella sua superficie: cambiano solo le misure di quello che ha intorno */
    private fun growBox() {
        val root = (pvideo.rootView.findViewById<View>(R.id.topbar)).parent as View
        val body = findViewById<View>(R.id.body)
        val col = findViewById<View>(R.id.preview)
        val box = findViewById<View>(R.id.pbox)
        val hide = ArrayList<View>().apply {
            add(findViewById(R.id.topbar)); add(cats); add(findViewById(R.id.chBox))
            val b = box as ViewGroup
            for (i in 0 until b.childCount) b.getChildAt(i).let { if (it !== pvideo) add(it) }
        }
        val vis = hide.map { it.visibility }
        val pad = intArrayOf(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom)
        val bodyTop = (body.layoutParams as ViewGroup.MarginLayoutParams).topMargin
        val colW = col.layoutParams.width
        val colM = (col.layoutParams as ViewGroup.MarginLayoutParams).leftMargin
        val boxH = box.layoutParams.height
        val bg = box.background
        fun set(full: Boolean) {
            root.setPadding(if (full) 0 else pad[0], if (full) 0 else pad[1], if (full) 0 else pad[2], if (full) 0 else pad[3])
            body.layoutParams = (body.layoutParams as ViewGroup.MarginLayoutParams).also { it.topMargin = if (full) 0 else bodyTop }
            col.layoutParams = (col.layoutParams as ViewGroup.MarginLayoutParams).also { it.width = if (full) ViewGroup.LayoutParams.MATCH_PARENT else colW; it.leftMargin = if (full) 0 else colM }
            box.layoutParams = box.layoutParams.also { it.height = if (full) ViewGroup.LayoutParams.MATCH_PARENT else boxH }
            box.clipToOutline = !full
            box.background = if (full) android.graphics.drawable.ColorDrawable(0xFF000000.toInt()) else bg
        }
        hide.forEach { it.visibility = View.GONE }
        set(true)
        shrink = {
            hide.forEachIndexed { i, v -> v.visibility = vis[i] }
            set(false)
        }
    }

    private fun lendEnd() {
        if (!grown) return
        PvLend.end(null)
        grown = false
        shrink?.invoke(); shrink = null
        Pulse.zitta(this) // se lo schermo intero non è mai partito parla ancora il riquadro
        stopVideo()
        if (curPos >= 0) channels.focusWhenReady(curPos)
    }

    /** anteprima tenuta accesa mentre parte lo schermo intero (vedi playRow) */
    private var handoff = false
    private val HANDOFF_MS = 3_000L
    private val handoffR = Runnable { handoffEnd() }
    private fun handoffEnd() {
        if (!handoff) return
        handoff = false
        Players.onFullReady = null
        App.main.removeCallbacks(handoffR)
        previewId = 0
        Pulse.zitta(this) // la parola l'ha già presa lo schermo intero: qui si cancella solo se non è mai partito
        stopVideo()
        if (!hasWindowFocus() || isFinishing) releaseVideo()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 7) {
            Pulse.zitta(this) // 29 dicembre: lo schermo intero non è mai partito: nessuno guarda, e il permesso del pannello finisce qui
            lendEnd()
            val k = data?.getStringExtra("chK").orEmpty()
            if (k.isNotEmpty()) { lastFullK = k; restoreK = k; LiveStart.channel(k) }
            // in «Ultimi visti» l'elenco si rilegge sempre: il canale appena guardato è salito in testa
            if (k.isNotEmpty() || curCat == Db.REC) { pendingCat = catAdapter.items.find { it.id == curCat }; loadChannels() }
            refreshRecent()
        }
    }

    /** il numero accanto a «Ultimi visti», dopo aver guardato un canale a schermo intero */
    private fun refreshRecent() {
        val pls = K.activeIds()
        val kids = K.kids
        val recent = RecentLive.of(Store.recentLive(), pls)
        bg {
            val n = Db.recentCount(pls, kids, recent)
            ui {
                if (isFinishing) return@ui
                val i = catAdapter.items.indexOfFirst { it.id == Db.REC }
                if (i >= 0 && catAdapter.items[i].count != n) { catAdapter.items[i].count = n; catAdapter.notifyItemChanged(i) }
            }
        }
    }

    private fun toggleFav(pos: Int) {
        val c = chAdapter.cursor ?: return
        val k = try { if (pos < 0 || c.isClosed || !c.moveToPosition(pos)) return; c.getString(1) ?: return } catch (_: Exception) { return }
        favKey(k, pos)
    }

    /** preferito acceso/spento per chiave stabile; [pos] = riga da ridisegnare (-1 = tutte) */
    private fun favKey(k: String, pos: Int) {
        if (k.isEmpty()) return
        val on = Store.toggleFav("live", k)
        favSet = Store.favs("live")
        if (pos >= 0) chAdapter.notifyItemChanged(pos) else chAdapter.notifyDataSetChanged()
        if (curRow?.s("k") == k) favBtn.setImageResource(if (on) R.drawable.ic_heart_fill else R.drawable.ic_heart)
        Ui.toast(if (on) "Aggiunto ai preferiti" else "Tolto dai preferiti")
        catAdapter.items.find { it.id == Db.FAV }?.let { it.count = Store.favsIn("live", K.activeIds()).size; catAdapter.notifyItemChanged(1) }
        if (curCat == Db.FAV) { pendingCat = catAdapter.items.find { it.id == Db.FAV }; loadChannels() }
    }


    /* ---------------- lista canali ---------------- */
    private inner class ChannelAdapter : CursorAdapter<ChannelAdapter.H>() {
        inner class H(v: View) : RecyclerView.ViewHolder(v) {
            val num: TextView = v.findViewById(R.id.num)
            val logo: ImageView = v.findViewById(R.id.logo)
            val initials: TextView = v.findViewById(R.id.initials)
            val name: TextView = v.findViewById(R.id.name)
            val now: TextView = v.findViewById(R.id.now)
            val bar: ProgressBar = v.findViewById(R.id.bar)
            val fav: ImageView = v.findViewById(R.id.fav)
            /** chiave stabile del canale in questa riga (per il pallino del canale aperto) */
            var k = ""
        }

        override fun onCreateViewHolder(p: ViewGroup, t: Int): H {
            val h = H(LayoutInflater.from(p.context).inflate(R.layout.item_channel, p, false))
            h.itemView.setOnFocusChangeListener { _, has -> if (has) onChannelFocus(h.bindingAdapterPosition) }
            h.itemView.setOnClickListener { onChannelClick(h.bindingAdapterPosition) }
            h.itemView.setOnLongClickListener { toggleFav(h.bindingAdapterPosition); true }
            h.itemView.setOnKeyListener { _, code, e ->
                when {
                    code == KeyEvent.KEYCODE_MENU && e.action == KeyEvent.ACTION_UP -> { toggleFav(h.bindingAdapterPosition); true }
                    // SINISTRA: torna sempre alla categoria in uso, anche dopo aver scorso tanti canali
                    code == KeyEvent.KEYCODE_DPAD_LEFT && e.action == KeyEvent.ACTION_DOWN -> { cats.focusAt(catAdapter.selected); true }
                    // SU e GIÙ non escono mai dall'elenco: in fondo alla categoria il cursore resta sull'ultimo canale (prima
                    // saltava su una categoria a sinistra o sui pulsanti del riquadro). Dal primo canale SU va ai pulsanti in alto
                    (code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_DPAD_UP) && e.action == KeyEvent.ACTION_DOWN -> {
                        val first = h.bindingAdapterPosition == 0
                        if (first && code == KeyEvent.KEYCODE_DPAD_UP) guard.wantTop() // dal primo canale si sale di proposito
                        channels.keepInside(h.itemView, code == KeyEvent.KEYCODE_DPAD_UP, first, cats)
                    }
                    else -> false
                }
            }
            return h
        }

        override fun bind(h: H, c: Cursor, position: Int) {
            val num = c.getLong(4)
            val name = c.getString(5) ?: ""
            val logo = c.getString(6)
            h.num.text = if (num > 0) num.toString() else ""
            h.name.text = name
            h.initials.text = Ui.initials(name)
            val size = Ui.dp(h.itemView.context, 38)
            Ui.img(h.logo, if (App.max) null else logo, size, size) // «Leggerissima»: solo iniziali, niente immagini da scaricare
            val k = c.getString(1) ?: ""
            h.k = k; openDot(h.name, k.isNotEmpty() && k == openKey())
            h.fav.visibility = if (favSet.contains(k)) View.VISIBLE else View.GONE
            val p = K.pl(c.getString(2) ?: "")
            val now = Epg.now(p, c.getString(7) ?: "", c.getString(9) ?: "", name) // 4.1.27: solo quello in onda davvero; con un buco nella guida niente titolo
            if (now != null) {
                h.now.visibility = View.VISIBLE
                h.now.text = now.title
                h.bar.visibility = View.VISIBLE
                h.bar.progress = now.progress()
            } else {
                h.now.visibility = View.GONE
                h.bar.visibility = View.GONE
            }
        }

        // riga uscita dallo schermo: il caricamento del logo si annulla
        override fun onViewRecycled(h: H) { Img.clear(h.logo) }
    }
}
