package com.kairos.xc

import android.database.Cursor
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

/** Film o Serie TV: generi a sinistra, locandine a griglia, ricerca in alto */
class VodActivity : BaseActivity() {
    private lateinit var table: String
    private lateinit var cats: RecyclerView
    private lateinit var grid: RecyclerView
    private lateinit var empty: TextView
    private lateinit var query: EditText
    private lateinit var catAdapter: CatAdapter
    private val posters = PosterAdapter()
    private lateinit var glm: GridLayoutManager
    /** il cursore che scappa sulla freccia in alto torna sulla griglia (28 novembre 2026) */
    private lateinit var guard: ListGuard
    private var curCat = Db.ALL
    private var pendingCat: Db.Cat? = null
    private var favSet: Set<String> = emptySet()
    private var seq = 0
    private var loadedSig = ""
    private var verWas = -1
    /** appena film (o serie) sono ricaricati si rilegge, senza aspettare il resto */
    private val syncL: () -> Unit = {
        val v = Sync.ver(table)
        if (verWas >= 0 && v != verWas && !isFinishing) loadCats(refresh = true)
        verWas = v
    }
    private var posterW = 0
    private var posterH = 0

    private val loadR = Runnable { load() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_vod)
        table = if (intent.getStringExtra("kind") == "series") "series" else "vod"
        curCat = intent.getStringExtra("cat") ?: Db.ALL // per esempio i Preferiti dalla Home
        clock(findViewById(R.id.clock))
        findViewById<TextView>(R.id.title).text = if (table == "series") "Serie TV" else "Film"
        findViewById<View>(R.id.back).setOnClickListener { finish() }
        cats = findViewById(R.id.cats)
        grid = findViewById(R.id.grid)
        empty = findViewById(R.id.empty)
        query = findViewById(R.id.query)
        posterW = resources.getDimensionPixelSize(R.dimen.poster_w)
        posterH = resources.getDimensionPixelSize(R.dimen.poster_h)

        catAdapter = CatAdapter(
            onFocus = { c, _ -> if (c.id != curCat) { pendingCat = c; App.main.removeCallbacks(loadR); App.main.postDelayed(loadR, 280) } },
            onClick = { c, _ -> pendingCat = c; App.main.removeCallbacks(loadR); load(focus = true) },
            onRight = { focusGrid() },
            // cursore arrivato sulle categorie da fuori (pulsanti in alto, elenco aggiornato): torna sulla categoria in uso
            onStray = { App.main.post { if (!isFinishing && cats.hasFocus()) focusCats() } },
        )
        cats.fast()
        cats.adapter = catAdapter
        glm = GridLayoutManager(this, 6)
        grid.layoutManager = glm
        grid.fast()
        grid.adapter = posters
        guard = ListGuard(grid, findViewById<View>(R.id.back).parent as View).also { it.attach() }
        grid.addOnLayoutChangeListener { v, l, _, r, _, ol, _, or2, _ ->
            if (r - l != or2 - ol) {
                val item = posterW + Ui.dp(this, 14)
                val span = ((v.width - v.paddingLeft - v.paddingRight) / item).coerceAtLeast(2)
                if (span != glm.spanCount) glm.spanCount = span
            }
        }
        query.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                pendingCat = catAdapter.items.getOrNull(catAdapter.selected)
                App.main.removeCallbacks(loadR)
                App.main.postDelayed(loadR, 450)
            }
        })
        query.setOnEditorActionListener { v, _, _ ->
            // «Cerca» sulla tastiera: si chiude e si va ai risultati (se ce ne sono)
            (getSystemService(INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager)?.hideSoftInputFromWindow(v.windowToken, 0)
            App.main.removeCallbacks(loadR)
            pendingCat = catAdapter.items.getOrNull(catAdapter.selected)
            load(focus = true)
            true
        }
        favSet = Store.favs(table)
        verWas = Sync.ver(table)
        Sync.listen(syncL)
        loadCats()
    }

    /** con la Home decisa dal fornitore (primo piano / nascoste): se il pannello la cambia, le categorie si riordinano */
    private fun sig() = K.activeIds().joinToString(",") + "|" + K.kids + "|" + Store.profileId + "|" + HomeCfg.key()

    override fun onResume() {
        super.onResume()
        val before = favSet
        favSet = Store.favs(table)
        when {
            // portale o profilo cambiati nel frattempo
            loadedSig.isNotEmpty() && sig() != loadedSig -> loadCats(refresh = true)
            // categorie non ancora caricate (prima apertura): niente da aggiornare
            catAdapter.items.isEmpty() -> {}
            recentKeys().size != (catAdapter.items.find { it.id == Db.REC }?.count ?: 0) -> loadCats(refresh = true)
            curCat == Db.REC -> { pendingCat = catAdapter.items.find { it.id == Db.REC }; load(keep = true) }
            // tolto/aggiunto un preferito dalla scheda: la griglia Preferiti e il conteggio si aggiornano
            before != favSet -> {
                catAdapter.items.find { it.id == Db.FAV }?.let { it.count = Store.favsIn(table, K.activeIds()).size; catAdapter.notifyItemChanged(1) }
                if (curCat == Db.FAV) { pendingCat = catAdapter.items.find { it.id == Db.FAV }; load(keep = true) }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Sync.unlisten(syncL)
        App.main.removeCallbacks(loadR)
        posters.swap(null)
    }

    override fun onStateChanged() { if (sig() != loadedSig) loadCats(refresh = true) }

    private fun loadCats(refresh: Boolean = false) {
        loadedSig = sig()
        val pls = K.activeIds()
        val kids = K.kids
        val favs = Store.favs(table)
        bg {
            // in cima quelle in primo piano, in fondo quelle nascoste dal fornitore
            val list = HomeCfg.order(Db.cats(table, pls, kids)) { it.name }
            val total = Db.count(table, pls, kids)
            ui {
                if (isFinishing) return@ui
                val all = fixedCats(this, table, total, favs.count { f -> pls.any { f.startsWith("$it:") } }, recentKeys().size) + list
                var idx = all.indexOfFirst { it.id == curCat }
                if (idx < 0) idx = 0
                // elenco delle categorie ridisegnato: se il cursore era lì, torna sulla categoria in uso (prima finiva sui pulsanti in alto)
                val catsHad = cats.hasFocus()
                catAdapter.set(all, idx)
                if (catsHad) cats.focusAt(idx)
                pendingCat = all[idx]
                load(focus = !refresh, keep = refresh)
            }
        }
    }

    /** [focus]: porta il cursore sulle locandine; [keep]: aggiornamento, la lista resta dov'è */
    private fun load(focus: Boolean = false, keep: Boolean = false) {
        val c = pendingCat ?: return
        pendingCat = null
        curCat = c.id
        val i = catAdapter.items.indexOfFirst { it.id == c.id }
        if (i >= 0) catAdapter.select(i)
        // categoria per adulti con il controllo genitori attivo: vuota finché non si inserisce il PIN (OK sulla categoria)
        if (Parental.locked(c.adult)) {
            seq++; posters.swap(null)
            empty.visibility = View.VISIBLE
            empty.text = "Categoria protetta dal controllo genitori.\nPremi OK sulla categoria e inserisci il PIN."
            if (focus) Parental.ask(this) { pendingCat = c; load(focus = true) }
            return
        }
        val pls = K.activeIds()
        val kids = K.kids
        val favs = Store.favs(table)
        val text = query.text.toString()
        val rec = recentKeys()
        val my = ++seq
        // aggiornamento in sottofondo: più o meno dove sta guardando il cliente, per preparare lì le righe dell'elenco nuovo
        val near = if (keep) glm.findFirstVisibleItemPosition().coerceAtLeast(0) else 0
        bg {
            val cur = Db.vod(table, c.id, pls, kids, text, favs, rec)
            // la finestra del cursore si riempie qui, intorno a quel punto (non sul thread dell'interfaccia)
            if (keep) try { cur.moveToPosition(near.coerceAtMost((cur.count - 1).coerceAtLeast(0))) } catch (_: Exception) {}
            ui {
                if (isFinishing || my != seq) { cur.close(); return@ui }
                val hadFocus = grid.hasFocus()
                // elenco aggiornato in sottofondo (liste ricaricate): si resta sullo stesso titolo, allo stesso punto dello
                // schermo. Prima il cursore si perdeva: finiva sui pulsanti in alto e da lì, al primo GIÙ, su una categoria
                val focusPos = if (keep && hadFocus) grid.focusedChild?.let { grid.getChildAdapterPosition(it) } ?: -1 else -1
                val anchor = if (!keep) -1 else if (focusPos >= 0) focusPos else glm.findFirstVisibleItemPosition()
                val anchorTop = if (anchor >= 0) (glm.findViewByPosition(anchor)?.top ?: grid.paddingTop) - grid.paddingTop else 0
                val anchorK = if (anchor >= 0) keyAt(posters.cursor, anchor) else ""
                // cursore sulla griglia: mentre l'elenco si scambia lo tiene la griglia stessa. Prima la riga che spariva lo
                // passava alla freccia in alto (28 novembre 2026: categoria nuova arrivata mentre si scorreva già)
                if (hadFocus) grid.park()
                posters.swap(cur)
                val n = cur.count
                if (!keep) { grid.scrollToPosition(0); guard.last = -1 }
                else if (n > 0 && anchor >= 0) {
                    val at = ListNav.findNear(n, anchor, 200, anchorK) { i -> keyAt(cur, i) }
                    val to = (if (at >= 0) at else anchor).coerceIn(0, n - 1)
                    glm.scrollToPositionWithOffset(to, anchorTop)
                    if (focusPos >= 0) { guard.last = to; grid.focusWhenReady(to) }
                }
                // elenco vuoto con il cursore sulla griglia: va sulla categoria in uso (non sulla freccia in alto)
                if (n == 0 && hadFocus) focusCats()
                empty.visibility = if (n == 0) View.VISIBLE else View.GONE
                if (n == 0) empty.text = when {
                    text.isNotBlank() -> "Nessun risultato per «$text»"
                    c.id == Db.FAV -> "Nessun preferito: tieni premuto OK su una locandina per aggiungerla."
                    c.id == Db.REC -> "Niente da continuare."
                    Sync.running -> "Sto caricando i contenuti…"
                    else -> "Nessun contenuto."
                }
                // al primo titolo appena la griglia lo ha disegnato (prima un solo tentativo: sulle chiavette lente andava a vuoto e
                // il cursore restava sulla freccia in alto)
                if (n > 0 && !keep && (focus || hadFocus) && !query.hasFocus()) { guard.last = 0; grid.focusWhenReady(0) }
                // cursore tenuto dalla griglia senza un titolo da ritrovare: va su un titolo in vista
                else if (n > 0 && hadFocus && focusPos < 0) grid.post { if (grid.isFocused) grid.focusVisible() }
            }
        }
    }

    /** «Continua a guardare»: film (o serie) iniziati, dal più recente; per le serie la serie intera */
    private fun recentKeys(): List<String> {
        val pls = K.activeIds()
        return Store.recent().mapNotNull {
            if (table == "series") it.optString("group").takeIf { g -> it.optString("kind") == "series" && g.isNotEmpty() }
            else it.optString("id").takeIf { _ -> it.optString("kind", "movie") == "movie" }
        }.filter { k -> pls.any { k.startsWith("$it:") } }.distinct() // solo il portale in uso
    }

    private fun focusCats() = cats.focusAt(catAdapter.selected)
    private fun focusGrid() = grid.focusVisible()

    /** chiave del titolo alla posizione [pos] dell'elenco ('' se non si legge) */
    private fun keyAt(c: Cursor?, pos: Int): String =
        try { if (c != null && !c.isClosed && pos >= 0 && c.moveToPosition(pos)) c.getString(1) ?: "" else "" } catch (_: Exception) { "" }

    private fun openAt(pos: Int) {
        val c = posters.cursor ?: return
        if (pos < 0 || c.isClosed) return
        val (id, k) = try { if (!c.moveToPosition(pos)) return; c.getLong(0) to (c.getString(1) ?: "") } catch (_: Exception) { return }
        open(DetailActivity::class.java) { putExtra("table", table); putExtra("id", id); putExtra("k", k); if (curCat == Db.REC) putExtra("autoplay", true) }
    }

    private fun toggleFav(pos: Int) {
        val c = posters.cursor ?: return
        val k = try { if (pos < 0 || c.isClosed || !c.moveToPosition(pos)) return; c.getString(1) ?: return } catch (_: Exception) { return }
        val on = Store.toggleFav(table, k)
        favSet = Store.favs(table)
        Ui.toast(if (on) "Aggiunto ai preferiti" else "Tolto dai preferiti")
        catAdapter.items.find { it.id == Db.FAV }?.let { it.count = Store.favsIn(table, K.activeIds()).size; catAdapter.notifyItemChanged(1) }
        if (curCat == Db.FAV) { pendingCat = catAdapter.items.find { it.id == Db.FAV }; load(keep = true) }
    }

    /** voto «★ 7,3» per testo del server: String.format pesa sulle chiavette e i voti diversi sono pochi, si formatta una volta sola */
    private val starsMemo = HashMap<String, String>()
    private fun stars(raw: String): String = starsMemo[raw] ?: run {
        val v = raw.toDoubleOrNull()?.takeIf { it > 0 }
        val t = if (v == null) "" else "★ " + String.format(java.util.Locale.ITALY, "%.1f", if (v > 10) v / 10 else v)
        if (starsMemo.size > 500) starsMemo.clear()
        starsMemo[raw] = t
        t
    }

    private inner class PosterAdapter : CursorAdapter<PosterAdapter.H>() {
        inner class H(v: View) : RecyclerView.ViewHolder(v) {
            val img: ImageView = v.findViewById(R.id.img)
            val ph: TextView = v.findViewById(R.id.ph)
            val title: TextView = v.findViewById(R.id.title)
            val meta: TextView = v.findViewById(R.id.meta)
        }

        override fun onCreateViewHolder(p: ViewGroup, t: Int): H {
            val h = H(LayoutInflater.from(p.context).inflate(R.layout.item_poster, p, false))
            h.itemView.findViewById<View>(R.id.box).clipToOutline = true
            h.itemView.setOnClickListener { openAt(h.bindingAdapterPosition) }
            h.itemView.setOnLongClickListener { toggleFav(h.bindingAdapterPosition); true }
            h.itemView.setOnKeyListener { _, code, e ->
                val pos = h.bindingAdapterPosition
                when {
                    code == KeyEvent.KEYCODE_MENU && e.action == KeyEvent.ACTION_UP -> { toggleFav(pos); true }
                    // prima colonna: SINISTRA va sempre alle categorie (la griglia altrimenti salta al film della riga sopra)
                    code == KeyEvent.KEYCODE_DPAD_LEFT && e.action == KeyEvent.ACTION_DOWN && pos >= 0 && pos % glm.spanCount == 0 -> { focusCats(); true }
                    // prima riga: SU va alla ricerca
                    code == KeyEvent.KEYCODE_DPAD_UP && e.action == KeyEvent.ACTION_DOWN && pos in 0 until glm.spanCount -> { guard.wantTop(); query.requestFocus(); true }
                    // SU e GIÙ non escono mai dalla griglia: in fondo alla categoria il cursore resta sull'ultimo titolo
                    // (prima saltava su una categoria a sinistra, che caricava la sua lista)
                    (code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_DPAD_UP) && e.action == KeyEvent.ACTION_DOWN ->
                        grid.keepInside(h.itemView, code == KeyEvent.KEYCODE_DPAD_UP, false, cats)
                    else -> false
                }
            }
            // titolo lungo: sul film dove sei scorre per intero (prima restava tagliato con «…»)
            val focusBefore = h.itemView.onFocusChangeListener
            h.itemView.setOnFocusChangeListener { v, has -> h.title.isSelected = has; focusBefore?.onFocusChange(v, has) }
            Ui.zoom(h.itemView, 1.06f)
            return h
        }

        // colonne: _id, k, pl, cat, name, img, sid, ext, url, rating, year
        override fun bind(h: H, c: Cursor, position: Int) {
            val name = c.getString(4) ?: ""
            h.title.text = if (table == "vod" && Store.watched(c.getString(1) ?: "")) "✓ $name" else name // già visto (22 novembre 2026)
            h.ph.text = name
            val year = c.getString(10) ?: ""
            val r = stars(c.getString(9) ?: "")
            h.meta.text = if (year.isEmpty()) r else if (r.isEmpty()) year else "$year · $r"
            // «Leggerissima»: locandine decodificate più piccole (un terzo della memoria in meno)
            if (App.max) Ui.img(h.img, c.getString(5), posterW * 2 / 3, posterH * 2 / 3, Img.POSTER) else Ui.img(h.img, c.getString(5), posterW, posterH, Img.POSTER)
        }

        // riga uscita dallo schermo: il suo caricamento si annulla e la locandina torna libera
        override fun onViewRecycled(h: H) { Img.clear(h.img) }
    }

    override fun releaseImages() = grid.releaseImages()
    override fun restoreImages() = grid.restoreImages()
}
