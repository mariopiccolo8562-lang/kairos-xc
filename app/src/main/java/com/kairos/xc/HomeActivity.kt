package com.kairos.xc

import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Home a cerchi (stessa struttura di MirkoTeam):
 * - in alto: logo Kairos XC, nome del portale in uso, Cerca · VPN · Messaggi · Aggiorna;
 * - al centro: Diretta Live TV · Film On Demand · Serie TV;
 * - sotto i cerchi: «Eventi ora», una riga di solo testo con le partite in corso e le prossime (30 novembre 2026);
 * - in basso: Account (scelta del portale) · Preferiti, Impostazioni.
 * Leggera: niente liste né database qui, solo pulsanti; lo sfondo è un'unica immagine piccola.
 */
class HomeActivity : BaseActivity() {
    private companion object { val CIRCLES = intArrayOf(R.id.live, R.id.film, R.id.series) }
    private lateinit var portal: TextView
    private lateinit var portalSub: TextView
    private lateinit var sync: TextView
    private val syncL: () -> Unit = { showSync() }

    /* locandine dentro i cerchi (13 novembre 2026): Film e Serie con i titoli di tendenza che la linea ha davvero,
       Diretta con il logo dell'ultimo canale e il programma in onda. Spente con «Leggera»/«Leggerissima» e dal pannello. */
    private class Art(val image: String, val label: String)
    private var films: List<Art> = emptyList()
    private var series: List<Art> = emptyList()
    private var live: Art? = null
    private var artIndex = 0
    private var artReq = 0
    private var artShown = false
    private val artRotate = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed) return
            artIndex++
            showArt(true)
            App.main.postDelayed(this, 8_000L)
        }
    }

    /* «Eventi ora» (30 novembre 2026, il titolare: «aggiungiamo ad xc eventi ora?» — ha scelto la riga nella Home): le partite
       in corso (minuto e risultato) e le prossime, fra i cerchi e i pulsanti in basso; OK su una = «Dove vederla».
       Quali eventi e come scriverli lo decide [EventNow]; gli eventi sono quelli della schermata Eventi ([Events]).
       Leggera: solo testo; la prima lettura dal pannello parte 2,5 secondi dopo l'apertura della Home, poi ogni 2 o 5 minuti,
       solo con la Home in vista e solo se il telecomando è stato toccato negli ultimi 15 minuti (poi la riga si nasconde:
       un minuto fermo sarebbe sbagliato). In «Leggerissima» e dove non c'è posto la riga non c'è. */
    private lateinit var evRow: LinearLayout
    private var evShown: List<SportEvent> = emptyList()
    private var evRoom = false   // c'è posto fra i cerchi e i pulsanti in basso (sizeCircles)
    private var evChipW = 0      // larghezza massima di una voce
    private var evStopped = false
    private var evFirst = true
    private var lastKeyAt = 0L
    private val evL: () -> Unit = { ui { if (!isFinishing) fillEvents() } }
    private val evTick = object : Runnable {
        override fun run() {
            if (isFinishing || !evOn()) return
            val wait = EventNow.nextRefreshMs(evShown.any { it.live }, System.currentTimeMillis() - lastKeyAt)
            if (wait == 0L) { evStopped = true; fillEvents(); return } // Home lasciata accesa: basta letture, riga nascosta
            // all'apertura vale quello letto negli ultimi 5 minuti; ai giri dopo si rilegge davvero
            Events.refresh(!evFirst)
            evFirst = false
            App.main.postDelayed(this, wait)
        }
    }
    private fun evOn() = !App.max && evRoom

    override fun onUserInteraction() {
        super.onUserInteraction()
        lastKeyAt = System.currentTimeMillis()
        if (evStopped) { // qualcuno è tornato davanti alla TV: la riga riparte
            evStopped = false
            App.main.removeCallbacks(evTick)
            App.main.postDelayed(evTick, 1_500L)
        }
    }

    private fun fillEvents() {
        val now = System.currentTimeMillis()
        val list = if (evOn() && !evStopped && !EventNow.stale(Events.lastUpdatedAt(), now)) EventNow.pick(Events.visible(), now) else emptyList()
        evShown = list
        val had = evRow.childCount - 1 // il primo figlio è la scritta «EVENTI ORA»
        if (list.isEmpty()) {
            if (evRow.visibility != View.GONE) {
                if (evRow.findFocus() != null) findViewById<View>(R.id.live).requestFocus()
                evRow.visibility = View.GONE
            }
            return
        }
        // stesso numero di voci: cambiano solo le scritte, così la selezione del telecomando resta dov'è
        if (had != list.size) {
            val focusAt = (1..had).firstOrNull { evRow.getChildAt(it).isFocused }
            while (evRow.childCount > 1) evRow.removeViewAt(evRow.childCount - 1)
            repeat(list.size) { evRow.addView(evChip()) }
            if (focusAt != null) evRow.getChildAt(minOf(focusAt, list.size)).requestFocus()
        }
        for ((i, e) in list.withIndex()) paintChip(evRow.getChildAt(i + 1) as TextView, e, now)
        evRow.visibility = View.VISIBLE
    }

    private fun evChip(): TextView {
        val v = layoutInflater.inflate(R.layout.item_home_event, evRow, false) as TextView
        v.maxWidth = evChipW
        v.setOnClickListener { (it.tag as? SportEvent)?.let { e -> EventUi.where(this, e) } }
        // selezionata la voce diventa arancione: minuto e orario passano al bianco (paintChip)
        v.setOnFocusChangeListener { x, _ -> (x.tag as? SportEvent)?.let { e -> paintChip(x as TextView, e, System.currentTimeMillis()) } }
        Ui.zoom(v, 1.05f)
        return v
    }

    /** «● 67'  Inter 2-1 Milan» (minuto in rosso, come LIVE nella schermata Eventi) oppure «21:00  Juventus – Roma» (orario in giallo) */
    private fun paintChip(v: TextView, e: SportEvent, now: Long) {
        val c = EventNow.chip(e, now)
        val lead = if (c.live) "● " + c.lead else c.lead
        val s = SpannableString(lead + "  " + c.text)
        val color = if (v.isFocused) 0xFFFFFFFF.toInt() else if (c.live) 0xFFFF5A64.toInt() else 0xFFFFC233.toInt()
        s.setSpan(ForegroundColorSpan(color), 0, lead.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        s.setSpan(StyleSpan(Typeface.BOLD), 0, lead.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        v.text = s
        v.contentDescription = c.full
        v.tag = e
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 2 dicembre 2026, il titolare: niente più richiesta del PIN al primo avvio (il PIN si sceglie da Impostazioni)
        setContentView(R.layout.activity_home)
        clock(findViewById(R.id.clock))
        portal = findViewById(R.id.portal)
        portalSub = findViewById(R.id.portalSub)
        sync = findViewById(R.id.sync)
        evRow = findViewById(R.id.evRow)
        Events.listen(evL)
        // «Leggerissima»: niente immagine di sfondo (memoria minima)
        if (App.max) findViewById<ImageView>(R.id.bg).setImageDrawable(null)
        paintPhoto()
        sizeCircles()
        dress()

        val live = findViewById<View>(R.id.live)
        live.setOnClickListener { open(LiveActivity::class.java) }
        // Film e Serie: categorie a sinistra e locandine a griglia (come MirkoTeam)
        findViewById<View>(R.id.film).setOnClickListener { open(VodActivity::class.java) { putExtra("kind", "vod") } }
        findViewById<View>(R.id.series).setOnClickListener { open(VodActivity::class.java) { putExtra("kind", "series") } }
        findViewById<View>(R.id.search).setOnClickListener { open(SearchActivity::class.java) }
        findViewById<View>(R.id.events).setOnClickListener { open(EventiActivity::class.java) }
        findViewById<View>(R.id.lastCh).setOnClickListener { LastCh.playLast(this) }
        findViewById<View>(R.id.vpn).setOnClickListener { toggleVpn() }
        findViewById<View>(R.id.dns).setOnClickListener { dnsTap() }
        findViewById<View>(R.id.msg).setOnClickListener { showMessages() }
        findViewById<View>(R.id.update).setOnClickListener { update() }
        findViewById<View>(R.id.account).setOnClickListener { portals() }
        findViewById<View>(R.id.favorite).setOnClickListener { favorites() }
        findViewById<View>(R.id.settings).setOnClickListener { open(SettingsActivity::class.java) }
        findViewById<View>(R.id.temi).setOnClickListener { open(TemiActivity::class.java) }
        findViewById<View>(R.id.chiedi).setOnClickListener { open(ChiediActivity::class.java) }
        findViewById<View>(R.id.area).setOnClickListener { Area.enter(this) } // 4.1.25: stessa strada delle Impostazioni, con il PIN

        for (id in listOf(R.id.live, R.id.film, R.id.series)) Ui.zoom(findViewById(id), 1.08f)
        for (id in listOf(R.id.events, R.id.lastCh, R.id.search, R.id.vpn, R.id.dns, R.id.msg, R.id.update, R.id.account, R.id.favorite, R.id.settings, R.id.temi, R.id.chiedi, R.id.area)) Ui.zoom(findViewById(id), 1.08f)

        Sync.listen(syncL)
        live.requestFocus()
        for (id in intArrayOf(R.id.liveArt, R.id.filmArt, R.id.seriesArt)) {
            if (themed.mcc != 0) findViewById<ArtView>(id).shape = themed.id // cornici dei temi: ritaglio con la loro forma
            else findViewById<ImageView>(id).apply {
                outlineProvider = object : android.view.ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: android.graphics.Outline) { outline.setOval(0, 0, view.width, view.height) }
                }
                clipToOutline = true
            }
        }
        findViewById<ImageView>(R.id.liveArt).scaleType = ImageView.ScaleType.FIT_CENTER
    }

    // anche sulle chiavette leggere (13 novembre 2026): una locandina per cerchio, senza rotazione (vedi artRotate)
    private fun artOn() = !App.max && Remote.player("o.homeArt", "on") != "off"

    private fun loadArt() {
        if (!artOn()) { films = emptyList(); series = emptyList(); live = null; showArt(false); return }
        val pls = K.activeIds()
        val kids = K.kids
        val lastK = Store.lastLiveK
        val token = ++artReq
        bg {
            val trend = Trend.get()
            val tf = trend?.let { Db.findByTitles("vod", it.movies, pls, kids, 5) }.orEmpty().filter { it.img.startsWith("http") }
            val ts = trend?.let { Db.findByTitles("series", it.series, pls, kids, 5) }.orEmpty().filter { it.img.startsWith("http") }
            val f = if (tf.size >= 3) tf.mapIndexed { i, c -> Art(c.img, "N. ${i + 1} · ${c.name}") }
                else Db.cards("vod", Db.NEW, pls, kids, emptySet(), 12).filter { it.img.startsWith("http") }.take(5).map { Art(it.img, "Novità · ${it.name}") }
            val s = if (ts.size >= 3) ts.mapIndexed { i, c -> Art(c.img, "N. ${i + 1} · ${c.name}") }
                else Db.cards("series", Db.NEW, pls, kids, emptySet(), 12).filter { it.img.startsWith("http") }.take(5).map { Art(it.img, "Novità · ${it.name}") }
            val row = lastK.takeIf { it.isNotEmpty() }?.let { Db.oneByK("live", it) }?.takeIf { it.l("adult") == 0L }
            val prog = row?.let { try { Epg.now(K.pl(it.s("pl")), it.s("sid"), it.s("epg"), it.s("name")) } catch (_: Exception) { null } }
            val l = row?.let { Art(it.s("logo"), prog?.title?.takeIf { t -> t.isNotBlank() }?.let { t -> "Ora · $t" } ?: it.s("name")) }
            ui {
                if (token != artReq || isFinishing || isDestroyed) return@ui
                films = f
                series = s
                live = l
                showArt(false)
            }
        }
    }

    /** [animate]: la locandina nuova entra in dissolvenza (rotazione ogni 8 secondi) */
    private fun showArt(animate: Boolean) {
        fun put(artId: Int, nowId: Int, item: Art?, kind: Int, alpha: Float) {
            val art = findViewById<ImageView>(artId)
            val now = findViewById<TextView>(nowId)
            if (item == null || item.image.isBlank() && item.label.isBlank()) {
                Img.clear(art)
                art.setImageDrawable(null)
                art.alpha = 0f
                now.visibility = View.GONE
                return
            }
            now.text = item.label
            now.visibility = if (item.label.isBlank()) View.GONE else View.VISIBLE
            if (item.image.isBlank()) { Img.clear(art); art.setImageDrawable(null); art.alpha = 0f; return }
            val w = art.width.takeIf { it > 0 } ?: Ui.dp(this, 150)
            Img.load(art, item.image, w, w, kind)
            if (animate && !App.lite) {
                art.alpha = 0f
                art.animate().alpha(alpha).setDuration(500).start()
            } else art.alpha = alpha
        }
        put(R.id.liveArt, R.id.liveNow, live, Img.LOGO, 0.28f)
        put(R.id.filmArt, R.id.filmNow, films.takeIf { it.isNotEmpty() }?.let { it[artIndex % it.size] }, Img.POSTER, 0.5f)
        put(R.id.seriesArt, R.id.seriesNow, series.takeIf { it.isNotEmpty() }?.let { it[(artIndex + 1) % it.size] }, Img.POSTER, 0.5f)
        artShown = films.isNotEmpty() || series.isNotEmpty() || live != null
    }

    override fun onPause() {
        super.onPause()
        App.main.removeCallbacks(artRotate)
        App.main.removeCallbacks(evTick) // «Eventi ora»: fuori dalla Home non si legge niente
    }

    /** tema con cui è stata disegnata questa Home */
    private val themed: Temi.T get() = look
    /** foto mostrata adesso sullo sfondo ("" = quello dello stile) */
    private var shownPhoto = ""
    private var photoReq = 0

    /** sfondo con la foto del tema (4.1.18): si legge dal dispositivo fuori dal thread principale; se manca si scarica e intanto resta lo stile */
    private fun paintPhoto() {
        val p = Temi.now
        val want = if (p.photo && !App.max) p.key else ""
        val token = ++photoReq
        if (want.isEmpty()) {
            if (shownPhoto.isNotEmpty()) { shownPhoto = ""; findViewById<View>(R.id.bgShade).visibility = View.GONE; if (!App.max) findViewById<ImageView>(R.id.bg).setImageResource(R.drawable.home_bg) }
            return
        }
        if (want == shownPhoto) return
        if (Foto.file(p) == null) { Foto.want(p) { if (!isFinishing && !isDestroyed && !imagesReleased) paintPhoto() }; return }
        net {
            val b = Foto.bitmap(p)
            ui {
                if (token != photoReq || isFinishing || isDestroyed || imagesReleased || b == null) return@ui
                shownPhoto = want
                val bg = findViewById<ImageView>(R.id.bg)
                bg.setImageDrawable(android.graphics.drawable.BitmapDrawable(resources, b))
                findViewById<View>(R.id.bgShade).visibility = View.VISIBLE
                if (!App.lite) { bg.alpha = 0.3f; bg.animate().alpha(1f).setDuration(350).start() }
            }
        }
    }

    /** icone e scritte dei riquadri grandi nei temi (4.1.17); nel classico restano i cerchi con due righe */
    private fun dress() {
        if (themed.mcc == 0) return
        val scale = resources.displayMetrics.heightPixels / resources.displayMetrics.density / 540f
        for ((i, p) in listOf(R.id.liveIcon to R.drawable.hn_0_0, R.id.filmIcon to R.drawable.hn_1_0, R.id.seriesIcon to R.drawable.hn_2_0).withIndex()) {
            val icon = findViewById<ImageView>(p.first)
            icon.setImageResource(p.second)
            val label = (icon.parent as android.view.ViewGroup).getChildAt(1) as TextView
            label.text = arrayOf("DIRETTA", "FILM", "SERIE")[i]
            label.textSize = 16f * scale
            // Horror: carattere con le grazie del sistema, largo; niente file in più nell'app
            if (themed.id == "horror") { label.typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD); label.letterSpacing = .14f; label.textSize = 18f * scale }
            findViewById<TextView>(intArrayOf(R.id.liveNow, R.id.filmNow, R.id.seriesNow)[i]).setTextColor(0xCCFFFFFF.toInt())
        }
    }

    /** TEMI e CHIEDI AL FORNITORE: ci sono solo se accesi dal pannello (vedi [Remote.temi], [Remote.chiedi]) */
    private fun extraTiles() {
        findViewById<View>(R.id.temi).visibility = if (Remote.temi) View.VISIBLE else View.GONE
        findViewById<View>(R.id.chiediBox).visibility = if (Remote.chiedi) View.VISIBLE else View.GONE
        findViewById<View>(R.id.area).visibility = if (Area.on()) View.VISIBLE else View.GONE // spenta dal pannello o profilo bambini: non c'è
        findViewById<View>(R.id.chiediDot).visibility = if (Remote.chiedi && Chat.unread > 0) View.VISIBLE else View.GONE
    }

    /** è arrivata una risposta del fornitore: pallino e, una volta sola per risposta, l'avviso. Solo sulla Home, mai sopra il video */
    fun chatChanged() {
        if (isFinishing) return
        extraTiles()
        val n = Chat.unread
        if (!Remote.chiedi || n <= 0 || n == Store.chatTold || App.top !== this) return
        Store.chatTold = n
        Ui.dialog(this, "Il tuo fornitore ti ha risposto", "Vuoi leggere la risposta adesso?", "Leggi", "Dopo") { open(ChiediActivity::class.java) }
    }

    /** cerchi grandi quanto lo schermo permette (TV, chiavette e telefoni in orizzontale) */
    private fun sizeCircles() {
        val dm = resources.displayMetrics
        // diametro del cerchio visibile; l'immagine è più grande perché contiene anche l'alone (cerchio = 80%)
        val vis = minOf(dm.heightPixels * 0.38f, dm.widthPixels * 0.2f)
        val size = (vis / 0.80f).toInt()
        val gap = 0
        if (themed.mcc != 0) { sizeCards(dm); return }
        for ((i, id) in listOf(R.id.live, R.id.film, R.id.series).withIndex()) {
            val v = findViewById<View>(id)
            val lp = v.layoutParams as android.widget.LinearLayout.LayoutParams
            lp.width = size
            lp.height = size
            lp.leftMargin = if (i == 0) 0 else gap
            v.layoutParams = lp
            val icon = findViewById<View>(when (id) { R.id.live -> R.id.liveIcon; R.id.film -> R.id.filmIcon; else -> R.id.seriesIcon })
            icon.layoutParams.width = (vis * 0.42f).toInt()
            icon.layoutParams.height = (vis * 0.42f).toInt()
            // la locandina sta dentro l'anello (il cerchio visibile è l'80 %; l'anello ne prende un altro poco)
            val art = findViewById<View>(when (id) { R.id.live -> R.id.liveArt; R.id.film -> R.id.filmArt; else -> R.id.seriesArt })
            val inset = (size * 0.135f).toInt()
            (art.layoutParams as android.widget.FrameLayout.LayoutParams).setMargins(inset, inset, inset, inset)
            findViewById<TextView>(when (id) { R.id.live -> R.id.liveNow; R.id.film -> R.id.filmNow; else -> R.id.seriesNow }).maxWidth = (vis * 0.72f).toInt()
        }
        // «Eventi ora»: la riga sta fra i cerchi e i pulsanti in basso solo se c'è posto (sui telefoni in orizzontale no: lì resta
        // l'icona EVENTI). Conti in dp: bordo basso del cerchio che si vede, e punto dove comincerebbe la riga.
        val hDp = dm.heightPixels / dm.density
        val rowTop = hDp - (resources.getDimension(R.dimen.home_ev_bottom) + resources.getDimension(R.dimen.home_ev_h)) / dm.density
        evRoom = EventNow.fits(hDp / 2f + vis / dm.density / 2f, rowTop)
        // tre voci più la scritta «EVENTI ORA» devono stare nella larghezza dello schermo
        evChipW = ((dm.widthPixels - 2 * resources.getDimension(R.dimen.home_pad)) * 0.27f).toInt()
    }

    /** i tre riquadri dei temi: stesse misure delle immagini (alone compreso), in proporzione all'altezza dello schermo */
    private fun sizeCards(dm: android.util.DisplayMetrics) {
        val k = dm.heightPixels / 540f // pixel per ogni dp del disegno
        for ((i, id) in listOf(R.id.live, R.id.film, R.id.series).withIndex()) {
            val v = findViewById<View>(id)
            val lp = v.layoutParams as LinearLayout.LayoutParams
            lp.width = (themed.w * k).toInt(); lp.height = (themed.h * k).toInt()
            lp.leftMargin = if (i == 0) 0 else ((themed.gap - 2 * Temi.GLOW) * k).toInt() // gli aloni si sovrappongono
            v.layoutParams = lp
            val icon = findViewById<View>(intArrayOf(R.id.liveIcon, R.id.filmIcon, R.id.seriesIcon)[i])
            icon.layoutParams.width = (92 * k).toInt(); icon.layoutParams.height = (92 * k).toInt()
            val m = ((Temi.GLOW + 3) * k).toInt()
            (findViewById<View>(intArrayOf(R.id.liveArt, R.id.filmArt, R.id.seriesArt)[i]).layoutParams as android.widget.FrameLayout.LayoutParams).setMargins(m, m, m, m)
            findViewById<TextView>(intArrayOf(R.id.liveNow, R.id.filmNow, R.id.seriesNow)[i]).maxWidth = ((themed.w - 2 * Temi.GLOW) * 0.7f * k).toInt()
        }
        val hDp = dm.heightPixels / dm.density
        val rowTop = hDp - (resources.getDimension(R.dimen.home_ev_bottom) + resources.getDimension(R.dimen.home_ev_h)) / dm.density
        evRoom = EventNow.fits(hDp / 2f + (themed.h / 2f - Temi.GLOW) * 1.08f * k / dm.density, rowTop)
        evChipW = ((dm.widthPixels - 2 * resources.getDimension(R.dimen.home_pad)) * 0.27f).toInt()
    }

    private var permDlg: android.app.AlertDialog? = null

    /**
     * «Aggiornamenti automatici» (4.1.39; il titolare: «metti solo Apri, scelta obbligatoria»): solo «Apri», e INDIETRO non la chiude. Si torna qui
     * dopo la schermata di Android: con il permesso dato non compare più, senza ricompare. Chi non può darlo non resta fuori ([PermAsk]).
     */
    private fun askPerm() {
        try { permDlg?.dismiss() } catch (_: Throwable) {}
        permDlg = null
        if (isFinishing || !PermAsk.due(Remote.canInstall(), ViaStore.available(this), Store.permAskT, System.currentTimeMillis(), PermAsk.tries)) return
        permDlg = Ui.dialog(this, "Aggiornamenti automatici", "Per ricevere da sola le nuove versioni, Android chiede il tuo permesso una volta sola.\n\nPremi «Apri», attiva «Consenti da questa fonte» e poi torna indietro.", "Apri") {
            PermAsk.tries++
            // il dispositivo non ha quella schermata: si aprono le Impostazioni, e per una settimana non si chiede più
            if (!Remote.openInstallExact()) { Store.permAskT = System.currentTimeMillis(); Remote.openInstallPerm() }
        }?.also { it.setCancelable(false) }
    }

    override fun onResume() {
        super.onResume()
        LiveStart.menu() // 4.1.16: dal menu la TV in diretta riparte dall'inizio
        if (isFinishing) return
        if (Temi.cur !== themed) { TemiActivity.home(this); return } // 4.1.18: il tema è cambiato mentre si guardava o si era in un'altra pagina
        paintPhoto()
        askPerm()
        // 4.0.0: dopo un blocco con il Wi-Fi debole, un avviso alla Home (mai sopra al video), al massimo uno al giorno
        try { if (WifiWatch.homeWarn()) Ui.toast(WifiWatch.HOME_MSG) } catch (_: Throwable) {}
        fill()
        Sync.start()
        showSync()
        newMessages()
        chatChanged()
        loadArt()
        App.main.removeCallbacks(artRotate)
        if (artOn() && !App.lite) App.main.postDelayed(artRotate, 8_000L)
        // «Eventi ora»: subito quello che c'è già in memoria; la lettura dal pannello poco dopo, per non rallentare l'apertura
        lastKeyAt = System.currentTimeMillis()
        evStopped = false
        evFirst = true
        fillEvents()
        App.main.removeCallbacks(evTick)
        if (evOn()) App.main.postDelayed(evTick, 2_500L)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !isFinishing && Temi.cur !== themed) TemiActivity.home(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        Sync.unlisten(syncL)
        Events.unlisten(evL)
    }

    // sotto il lettore: via lo sfondo (1280×720) e i cerchi (360×360), tornano appena la Home si rivede
    override fun releaseImages() {
        findViewById<ImageView>(R.id.bg).setImageDrawable(null)
        shownPhoto = ""; photoReq++
        for (id in CIRCLES) findViewById<View>(id).background = null
        for (id in intArrayOf(R.id.liveArt, R.id.filmArt, R.id.seriesArt)) findViewById<ImageView>(id).let { Img.clear(it); it.setImageDrawable(null) }
    }

    override fun restoreImages() {
        findViewById<View>(R.id.bgShade).visibility = View.GONE
        if (!App.max) findViewById<ImageView>(R.id.bg).setImageResource(R.drawable.home_bg)
        paintPhoto()
        for (id in CIRCLES) findViewById<View>(id).setBackgroundResource(R.drawable.home_circle)
        if (artShown) showArt(false)
    }

    override fun onStateChanged() {
        super.onStateChanged()
        // il pannello ha spento i temi (o li ha accesi con un tema già scelto): la Home si ridisegna
        // con una finestra aperta sopra (permesso, aggiornamento, messaggio) si aspetta che il cliente la chiuda: vedi onWindowFocusChanged
        if (Temi.cur !== themed) { if (hasWindowFocus()) { TemiActivity.home(this); return } } else paintPhoto() // stesso stile, altra foto
        fill()
        newMessages()
        fillEvents() // il fornitore può aver cambiato gli sport da mostrare
    }

    /* ---------------- intestazione ---------------- */
    private fun fill() {
        val s = Panel.state
        val pl = K.active().firstOrNull()
        portal.text = (pl?.name ?: "").uppercase().ifEmpty { "KAIROS XC" }
        portalSub.text = when {
            s == null -> ""
            s.expires.isEmpty() -> "Abbonamento attivo"
            else -> "Scade il " + Ui.date(s.expires)
        }
        // VPN: solo se il fornitore la concede; accesa = piena, spenta = trasparente
        val vpn = findViewById<View>(R.id.vpn)
        // scudo anche quando la VPN la gestisce il fornitore (spenta, o consentita senza permesso): voce «shield» del pannello
        val show = s != null && (s.vpnShield || (s.vpnConf.isNotEmpty() && (s.vpnMode == "force" || (s.vpnMode == "allow" && s.perm("vpn")))))
        // 24 novembre 2026 (il titolare: «a tutte le app devono esserci in PRIMO PIANO PONTE, ROTEX, DNS e VPN»): sempre in vista;
        // verde accesa, gialla in avvio, grigia spenta o non prevista
        @Suppress("UNUSED_VARIABLE") val shown = show
        vpn.visibility = View.VISIBLE
        val vOn = KxVpn.state == "on" || (s?.vpnMode == "force" && KxVpn.active())
        val vCol = if (vOn) 0xFF2EE59D.toInt() else if (KxVpn.state == "connecting") 0xFFF5B041.toInt() else 0xCCFFFFFF.toInt()
        ((vpn as? android.view.ViewGroup)?.getChildAt(0) as? ImageView)?.imageTintList = android.content.res.ColorStateList.valueOf(vCol)
        vpn.alpha = if (vOn || KxVpn.state == "connecting") 1f else 0.75f
        findViewById<View>(R.id.msgDot).visibility = if (K.unseenMessages().isNotEmpty()) View.VISIBLE else View.GONE
        onDnsChanged()
        extraTiles()
    }

    /** tessera «DNS»: c'è quando il fornitore ha acceso il DNS cifrato; colore e frase in [DnsBadge] */
    override fun onDnsChanged() {
        rotTile()
        ponTile()
        tuneTile()
        val tile = findViewById<View>(R.id.dns) ?: return
        val st = dnsState()
        tile.visibility = View.VISIBLE // 24 novembre 2026: sempre in vista, grigia se il fornitore non lo ha acceso
        val c = if (st.isEmpty()) 0xCCFFFFFF.toInt() else DnsBadge.color(st)
        findViewById<ImageView>(R.id.dnsIcon).imageTintList = android.content.res.ColorStateList.valueOf(c)
        findViewById<TextView>(R.id.dnsLabel).setTextColor(c)
        tile.alpha = if (st == "off" || st.isEmpty()) 0.75f else 1f
        tile.contentDescription = if (st.isEmpty()) "DNS cifrato non attivo" else DnsBadge.text(st)
    }

    /** tessera «ROTAX DNS» (23 novembre 2026): c'è quando la lista in uso ha server di riserva; colore e frase in [RotBadge] */
    /** tessera «PONTE» (24 novembre 2026): c'è quando la lista passa dal Ponte del fornitore; colore e frase in [RotBadge] */
    private fun ponTile() {
        val tile = findViewById<View>(R.id.pon) ?: return
        val st = RotBadge.ponte(K.active().firstOrNull())
        tile.visibility = View.VISIBLE // sempre in vista: grigia se la lista non passa dal Ponte
        val c = if (st == null) 0xCCFFFFFF.toInt() else RotBadge.color(st)
        findViewById<ImageView>(R.id.ponIcon).imageTintList = android.content.res.ColorStateList.valueOf(c)
        findViewById<TextView>(R.id.ponLabel).setTextColor(c)
        tile.alpha = if (st == null) 0.75f else 1f
        tile.contentDescription = "PONTE " + RotBadge.ponteText(st ?: "")
        tile.setOnClickListener { Ui.toast(RotBadge.ponteText(st ?: "")) }
    }

    /** riquadro «✨ MIGLIORA» / «↩ COME PRIMA» (vedi [Tune]); c'è solo se il pannello lo accende */
    private var tuning = false
    private fun tuneTile() {
        val tile = findViewById<View>(R.id.tune) ?: return
        if (!Tune.shown()) { tile.visibility = View.GONE; return }
        tile.visibility = View.VISIBLE
        val on = Tune.applied
        findViewById<TextView>(R.id.tuneLabel).text = if (tuning) "MISURO…" else if (on) "COME\nPRIMA" else "VELOCIZZA\nLA TUA APP" // 16 dicembre 2026, il titolare: «Velocizza la tua app. Chiamala così»
        // «Come prima» in rosso (15 dicembre 2026, il titolare: «per dare l'idea al cliente che è meglio lasciare attivato l'automatismo»)
        val c = if (tuning) 0xFFFFD54F.toInt() else if (on) 0xFFFF5A5A.toInt() else 0xFFFFD54F.toInt()
        findViewById<ImageView>(R.id.tuneIcon).imageTintList = android.content.res.ColorStateList.valueOf(c)
        findViewById<TextView>(R.id.tuneLabel).setTextColor(c)
        tile.contentDescription = if (on) "Torna alle impostazioni di prima" else "Velocizza la tua app"
        tile.setOnClickListener { if (!tuning) { if (Tune.applied) tuneUndo() else tuneRun(false) } }
        tuneAuto()
    }
    /** controllo automatico in silenzio, dalla Home e mai durante la visione (vedi [Tune.autoDue]) */
    private var autoQueued = false
    private fun tuneAuto() {
        if (tuning || autoQueued || App.isPlayer(App.top)) return
        val now = System.currentTimeMillis()
        if (!Tune.autoDue(now, Store.tuneAt, Tune.undone, Tune.stallsHourSince(Store.tuneAt, now))) return
        autoQueued = true
        App.main.postDelayed({ autoQueued = false; if (!tuning && !isFinishing && !App.isPlayer(App.top) && Tune.shown()) tuneRun(true) }, 8_000L)
    }
    private fun tuneRun(quiet: Boolean) {
        val go = {
            tuning = true; tuneTile()
            // conto alla rovescia (15 dicembre 2026, il titolare: «un conto alla rovescia per fargli capire che dura 30 secondi»)
            val total = 32
            val box = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding(48, 24, 48, 8) }
            val num = TextView(this).apply { textSize = 40f; gravity = android.view.Gravity.CENTER; setTextColor(0xFFFFD54F.toInt()) }
            val bar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = total; progress = 0 }
            val phase = TextView(this).apply { textSize = 15f; gravity = android.view.Gravity.CENTER; setPadding(0, 16, 0, 0) }
            box.addView(num); box.addView(bar); box.addView(phase)
            val dlg = if (quiet) null else try { android.app.AlertDialog.Builder(this).setTitle("✨ Controllo in corso").setView(box).setCancelable(false).show() } catch (_: Exception) { null }
            val t0 = android.os.SystemClock.elapsedRealtime()
            var running = true
            val tick = object : Runnable { override fun run() {
                if (!running) return
                val el = ((android.os.SystemClock.elapsedRealtime() - t0) / 1000).toInt()
                val left = total - el
                num.text = if (left > 0) "$left" else "…"
                bar.progress = el.coerceAtMost(total)
                if (left <= 0) phase.text = "Quasi fatto…"
                App.main.postDelayed(this, 1000)
            } }
            phase.text = "Misuro la connessione internet…"
            if (!quiet) tick.run()
            bg {
                val c = TuneCheck.run({ App.isPlayer(App.top) }) { msg -> ui { phase.text = msg } }
                val p = Tune.plan(c)
                Tune.apply(p)
                Store.tuneAt = System.currentTimeMillis()
                ui {
                    running = false; App.main.removeCallbacks(tick); try { dlg?.dismiss() } catch (_: Exception) {}
                    tuning = false; tuneTile()
                    if (quiet) Ui.toast("✨ App velocizzata in automatico") else tuneResult(p)
                }
            }
        }
        if (quiet) go() else Ui.dialog(this, "✨ Velocizza la tua app", "Faccio un controllo completo per circa 30 secondi: internet, il server della tua lista, la TV e il Wi-Fi. Poi regolo da solo tutto quello che serve per vedere fluido.\n\nPotrai sempre tornare come prima.", "Inizia", "Annulla") { go() }
    }
    /** risultato in una finestra che scorre, testo a sinistra: niente righe tagliate (15 dicembre 2026, foto del titolare) */
    private fun tuneResult(p: Tune.Plan) {
        if (isFinishing) return
        val txt = "Cosa ho trovato:\n• " + p.found.joinToString("\n• ") + "\n\nCosa ho regolato:\n• " + p.done.joinToString("\n• ") +
            (if (p.lite != null) "\n\nLa modalità leggera vale dalla prossima apertura dell'app." else "") +
            "\n\nD'ora in poi controllo da solo ogni giorno e quando la visione si ferma. Ti consiglio di lasciarlo così."
        val tv = TextView(this).apply { text = txt; textSize = 16f; gravity = android.view.Gravity.START; setPadding(56, 20, 56, 12); setLineSpacing(0f, 1.15f) }
        val sv = android.widget.ScrollView(this).apply { addView(tv) }
        try { android.app.AlertDialog.Builder(this).setTitle("✨ Fatto").setView(sv).setPositiveButton("OK", null).show().also { Ui.buttons(it) } } catch (_: Exception) {}
    }
    private fun tuneUndo() {
        Ui.dialog(this, "↩ Come prima", "Rimetto le impostazioni che avevi prima?\n\nCosì l'app non si regola più da sola: la visione potrebbe fermarsi di più. Ti consigliamo di lasciare attivo «Velocizza la tua app».", "Sì, come prima", "No, lascia attivo", safe = true) {
            Tune.undo(); tuneTile(); Ui.toast("Impostazioni di prima rimesse")
        }
    }

    private fun rotTile() {
        val box = findViewById<View>(R.id.rotBox) ?: return
        val s = RotBadge.of(K.active().firstOrNull())
        box.visibility = View.VISIBLE // 24 novembre 2026: sempre in vista, grigia senza lista
        val c = if (s == null) 0xCCFFFFFF.toInt() else RotBadge.color(s.first)
        findViewById<ImageView>(R.id.rotIcon).imageTintList = android.content.res.ColorStateList.valueOf(c)
        findViewById<TextView>(R.id.rotLabel).setTextColor(c)
        findViewById<TextView>(R.id.rotCount).visibility = View.GONE // il numero dei DNS non interessa ai clienti (23 novembre 2026)
        val tile = findViewById<View>(R.id.rot)
        tile.contentDescription = if (s == null) "ROTAX DNS" else RotBadge.text(s.first, s.third, s.second)
        tile.setOnClickListener { Ui.toast(if (s == null) RotBadge.MSG else RotBadge.text(s.first, s.third, s.second)) }
    }

    private fun showSync() {
        when {
            Sync.running && Sync.quiet -> sync.visibility = View.GONE // chiesto dal pannello: in silenzio
            Sync.running -> { sync.visibility = View.VISIBLE; sync.text = "Aggiornamento liste… ${Sync.pct}%" }
            Sync.vpnWaiting -> { sync.visibility = View.VISIBLE; sync.text = VpnGate.BLOCKED_MSG } // 3.5.0: VPN «sempre attiva» non su
            Sync.error.isNotEmpty() -> { sync.visibility = View.VISIBLE; sync.text = "Liste non aggiornate" }
            else -> sync.visibility = View.GONE
        }
    }

    /* ---------------- Account = portali ---------------- */
    private fun portals() {
        val s = Panel.state ?: return
        val all = K.playlists()
        val cur = K.active().firstOrNull()
        val head = (if (s.name.isNotEmpty()) s.name + " · " else "") + (if (s.expires.isEmpty()) "abbonamento attivo" else "scade il " + Ui.date(s.expires))
        if (all.isEmpty()) { Ui.dialog(this, "Account", "$head\n\nNessun portale assegnato: chiedi al tuo fornitore."); return }
        if (!K.canSwitchPl()) {
            val why = if (all.size <= 1) "" else "\n\nIl portale lo sceglie il tuo fornitore."
            Ui.dialog(this, "Account", "$head\n\nPortale in uso: ${cur?.name ?: all[0].name}$why")
            return
        }
        val names = all.map { it.name.ifEmpty { "Portale" } }.toTypedArray()
        Ui.choose(this, "Account · scegli il portale", names, all.indexOfFirst { it.id == cur?.id }) { i ->
            val p = all[i]
            if (p.id == cur?.id) return@choose
            if (cur != null) Store.plPrev = cur.id
            Store.plChoice = p.id
            fill()
            // le liste del portale si scaricano solo se non ci sono già (o sono vecchie)
            Sync.start()
            showSync()
            Ui.toast("Portale: " + p.name)
        }
    }

    /* ---------------- altri pulsanti ---------------- */
    private fun favorites() {
        Ui.choose(this, "Preferiti", arrayOf("Canali preferiti", "Film preferiti", "Serie TV preferite"), -1) { i ->
            when (i) {
                0 -> open(LiveActivity::class.java) { putExtra("cat", Db.FAV) }
                1 -> open(VodActivity::class.java) { putExtra("kind", "vod"); putExtra("cat", Db.FAV) }
                else -> open(VodActivity::class.java) { putExtra("kind", "series"); putExtra("cat", Db.FAV) }
            }
        }
    }

    private fun update() {
        Sync.force()
        showSync()
        Ui.toast("Aggiornamento delle liste avviato")
        val a = this
        bg { if (UpdGate.manualCheck(Store.updMode)) Updater.check(a) } // «Aggiornamenti app» non automatici: qui in silenzio (il cliente ha chiesto le liste)
    }

    private fun toggleVpn() {
        val s = Panel.state ?: return
        if (s.vpnMode == "force") {
            // «sempre attiva»: se è spenta (permesso negato o errore) la si richiede di nuovo
            if (KxVpn.state != "on") { Vpns.retry(); Vpns.apply(this); Ui.toast("VPN in attivazione…") }
            else Ui.toast("VPN gestita dal fornitore")
            return
        }
        // spenta dal pannello, o consentita senza il permesso di accenderla: il cliente non la tocca
        if (!(s.vpnMode == "allow" && s.perm("vpn") && s.vpnConf.isNotEmpty())) { Ui.toast("VPN gestita dal fornitore"); return }
        Store.vpnUser = !Store.vpnUser
        if (Store.vpnUser) Vpns.retry()
        Vpns.apply(this)
        Ui.toast(if (Store.vpnUser) "VPN in attivazione…" else "VPN spenta")
        App.main.postDelayed({ if (!isFinishing) fill() }, 1500)
        fill()
    }

    private fun showMessages() {
        val m = Panel.state?.messages ?: emptyList()
        if (m.isEmpty()) { Ui.dialog(this, "Messaggi", "Nessun messaggio dal tuo fornitore."); return }
        Store.seenMsgs = Store.seenMsgs + m.map { it.id }
        fill()
        Ui.dialog(this, "Messaggi", m.joinToString("\n\n") { (if (it.title.isNotEmpty()) it.title + "\n" else "") + it.body })
    }

    /** messaggi nuovi del fornitore: compaiono da soli una volta */
    private fun newMessages() {
        val m = K.unseenMessages()
        if (m.isEmpty()) return
        val text = m.joinToString("\n\n") { (if (it.title.isNotEmpty()) it.title + "\n" else "") + it.body }
        Store.seenMsgs = Store.seenMsgs + m.map { it.id }
        fill()
        Ui.dialog(this, if (m.size == 1) "Messaggio dal tuo fornitore" else "Messaggi dal tuo fornitore", text)
    }

    /** INDIETRO sulla Home: si chiede conferma prima di chiudere l'app */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        Ui.dialog(this, "Vuoi uscire?", "Kairos XC si chiude. Canali e preferiti restano pronti per la prossima volta.", "Esci", "Annulla") {
            finishAffinity()
        }
    }
}
