package com.kairos.xc

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

/** Schermata dell'«Area riservata» (vedi [Area]): categorie, titoli e una ricerca che cerca solo qui. Le parole non si salvano. */
class AreaActivity : BaseActivity() {
    /** riga dell'elenco: categoria (click = si apre), titolo (click = PIN) o comando */
    private class Line(val name: String, val sub: String, val tag: String, val img: String, val logo: Boolean, val click: () -> Unit)

    private lateinit var query: EditText
    private lateinit var empty: TextView
    private lateinit var summary: TextView
    private lateinit var list: RecyclerView
    private val adapter = LineAdapter()
    private var seq = 0
    private var cat: Db.AreaCat? = null
    /** riga da cui si è aperta la categoria: tornando indietro il cursore torna lì */
    private var catPos = 0
    private var cancel: android.os.CancellationSignal? = null
    private val loadR = Runnable { load() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)
        query = findViewById(R.id.query)
        empty = findViewById(R.id.empty)
        summary = findViewById(R.id.summary)
        list = findViewById(R.id.results)
        query.hint = "Cerca solo nell'area riservata"
        // la tastiera non deve suggerire né imparare le parole scritte qui
        query.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        query.imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        query.isSaveEnabled = false
        findViewById<View>(R.id.back).setOnClickListener { @Suppress("DEPRECATION") onBackPressed() }
        list.fast()
        list.adapter = adapter
        query.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { App.main.removeCallbacks(loadR); App.main.postDelayed(loadR, 350) }
        })
        query.setOnEditorActionListener { _, _, _ -> list.focusVisible(); false }
        if (!Area.open) { finish(); return }
        load(focus = 0)
    }

    override fun onStateChanged() { if (!Area.on()) finish() }

    override fun finish() { Area.close(); super.finish() }

    override fun onDestroy() {
        super.onDestroy()
        App.main.removeCallbacks(loadR)
        cancel?.cancel()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            query.text.isNotEmpty() -> { query.setText(""); App.main.removeCallbacks(loadR); load(focus = 0) }
            cat != null -> { cat = null; load(focus = catPos) }
            else -> finish()
        }
    }

    private fun plural(kind: String, n: Int) = when (kind) {
        "live" -> if (n == 1) "1 canale" else "$n canali"
        "vod" -> "$n film"
        else -> "$n serie"
    }

    /** [focus] >= 0: il cursore va su quella riga */
    private fun load(focus: Int = -1) {
        val my = ++seq
        val text = query.text.toString()
        val pls = K.activeIds()
        val c = cat
        cancel?.cancel()
        val cs = android.os.CancellationSignal().also { cancel = it }
        bg {
            val lines = ArrayList<Line>()
            var head = ""
            var none = ""
            try {
                when {
                    text.isNotBlank() -> {
                        Db.search(text, pls, false, cs, area = true).forEach { lines.add(item(it)) }
                        none = if (!SearchRule.ok(text)) "Scrivi almeno 2 lettere" else "Nessun risultato"
                    }
                    c != null -> {
                        Db.areaItems(c, pls, cs).forEach { lines.add(item(it)) }
                        head = c.name
                        if (lines.size >= Db.AREA_MAX) head += " · i primi ${Db.AREA_MAX}: per gli altri usa la ricerca"
                        none = "Nessun contenuto."
                    }
                    else -> {
                        Db.areaCats(pls).forEachIndexed { i, x ->
                            lines.add(Line(x.name, plural(x.kind, x.count), when (x.kind) { "live" -> "CANALI"; "vod" -> "FILM"; else -> "SERIE" }, "", false) { cat = x; catPos = i; load(focus = 0) })
                        }
                        head = if (lines.isEmpty()) "Nella tua lista non ci sono contenuti per adulti" else "Il PIN si rimette per ogni canale, film o episodio"
                        lines.add(Line("Cambia PIN", "Serve il PIN attuale", "", "", false) { Area.ask(this, "PIN attuale") { Area.choose(this) {} } })
                    }
                }
            } catch (_: android.os.OperationCanceledException) { return@bg }
            ui {
                if (my != seq || isFinishing) return@ui
                adapter.items = lines
                adapter.notifyDataSetChanged()
                empty.visibility = if (lines.isEmpty()) View.VISIBLE else View.GONE
                empty.text = none
                summary.text = head
                summary.visibility = if (head.isEmpty()) View.GONE else View.VISIBLE
                if (focus >= 0) {
                    if (lines.isEmpty()) findViewById<View>(R.id.back).requestFocus()
                    else { val p = focus.coerceAtMost(lines.size - 1); list.scrollToPosition(p); list.focusWhenReady(p) }
                }
            }
        }
    }

    private fun item(h: Db.Hit) = Line(h.name, h.sub, when (h.table) { "live" -> "CANALE"; "vod" -> "FILM"; else -> "SERIE" }, h.img, h.table == "live") { openHit(h) }

    private fun openHit(h: Db.Hit) {
        if (h.table != "live") { // il PIN lo chiede la scheda, su «Guarda» o sull'episodio
            open(DetailActivity::class.java) { putExtra("table", h.table); putExtra("id", h.id); putExtra("k", h.k); putExtra(Area.EXTRA, true) }
            return
        }
        if (Updater.blocked(this)) return // aggiornamento obbligatorio: prima l'installazione
        Area.ask(this, h.name) {
            val target = if (Play.liveVlc()) VlcActivity::class.java else PlayerActivity::class.java
            startActivity(Intent(this, target).putExtra("kind", "live").putExtra("cat", Db.ALL).putExtra("rowId", h.id).putExtra("byTs", Play.liveByTs()).putExtra(Area.EXTRA, true))
        }
    }

    override fun releaseImages() = list.releaseImages()
    override fun restoreImages() = list.restoreImages()

    private inner class LineAdapter : RecyclerView.Adapter<LineAdapter.H>() {
        var items: List<Line> = emptyList()
        inner class H(v: View) : RecyclerView.ViewHolder(v) {
            val img: ImageView = v.findViewById(R.id.img)
            val name: TextView = v.findViewById(R.id.name)
            val kind: TextView = v.findViewById(R.id.kind)
            val sub: TextView = v.findViewById(R.id.sub)
        }
        override fun getItemCount() = items.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int): H {
            val h = H(LayoutInflater.from(p.context).inflate(R.layout.item_hit, p, false))
            h.itemView.setOnClickListener { items.getOrNull(h.bindingAdapterPosition)?.click?.invoke() }
            return h
        }
        override fun onBindViewHolder(h: H, i: Int) {
            val x = items[i]
            h.name.text = x.name
            h.sub.text = x.sub
            h.sub.visibility = if (x.sub.isEmpty()) View.GONE else View.VISIBLE
            h.kind.text = x.tag
            (h.img.parent as View).visibility = if (x.img.isEmpty()) View.GONE else View.VISIBLE
            val s = Ui.dp(h.itemView.context, 36)
            if (x.img.isEmpty()) Img.clear(h.img) else Ui.img(h.img, x.img, s, s, if (x.logo) Img.LOGO else Img.POSTER)
        }
        override fun onViewRecycled(h: H) { Img.clear(h.img) }
    }
}
