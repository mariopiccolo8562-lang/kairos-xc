package com.kairos.xc

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

/** Ricerca unica su canali, film e serie (archivio locale, istantanea). La regola dei nomi è in [SearchRule]. */
class SearchActivity : BaseActivity() {
    /** 4.1.16: di ritorno dalla ricerca la TV in diretta riparte dall'inizio */
    override fun onResume() { super.onResume(); LiveStart.menu() }

    private lateinit var query: EditText
    private lateinit var empty: TextView
    private lateinit var summary: TextView
    private val adapter = HitAdapter()
    private var seq = 0
    private val searchR = Runnable { search() }
    /** ricerca in corso: con un testo nuovo quella vecchia si ferma (non restano tre letture dell'archivio in parallelo) */
    private var cancel: android.os.CancellationSignal? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)
        query = findViewById(R.id.query)
        empty = findViewById(R.id.empty)
        summary = findViewById(R.id.summary)
        findViewById<View>(R.id.back).setOnClickListener { finish() }
        val rv = findViewById<RecyclerView>(R.id.results)
        rv.fast()
        rv.adapter = adapter
        query.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                App.main.removeCallbacks(searchR)
                App.main.postDelayed(searchR, 350)
            }
        })
        query.setOnEditorActionListener { _, _, _ -> if (adapter.items.isNotEmpty()) rv.post { rv.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() }; false }
        query.requestFocus()
    }

    override fun onDestroy() {
        super.onDestroy()
        App.main.removeCallbacks(searchR)
        cancel?.cancel()
    }

    private fun search() {
        val t = query.text.toString()
        val my = ++seq
        val pls = K.activeIds()
        val kids = K.kids
        cancel?.cancel()
        val cs = android.os.CancellationSignal().also { cancel = it }
        bg {
            val hits = try { Db.search(t, pls, kids, cs) } catch (_: android.os.OperationCanceledException) { return@bg }
            ui {
                if (my != seq || isFinishing) return@ui
                adapter.items = hits
                adapter.notifyDataSetChanged()
                empty.visibility = if (hits.isEmpty()) View.VISIBLE else View.GONE
                empty.text = if (!SearchRule.ok(t)) "Scrivi almeno 2 lettere" else "Nessun risultato per «${t.trim()}»"
                // quanti ne ha trovati: «12 canali · 3 film · 1 serie»
                summary.text = SearchRule.summary(hits.count { it.table == "live" }, hits.count { it.table == "vod" }, hits.count { it.table == "series" })
                summary.visibility = if (hits.isEmpty()) View.GONE else View.VISIBLE
            }
        }
    }

    private fun openHit(h: Db.Hit) {
        when (h.table) {
            "live" -> {
                if (Updater.blocked(this)) return // aggiornamento obbligatorio: prima l'installazione
                Store.setLastLive(h.id, h.k)
                val target = if (Play.liveVlc()) VlcActivity::class.java else PlayerActivity::class.java // 4.0.2: TS in VLC come Wolf (Play.liveByTs)
                startActivity(Intent(this, target).putExtra("kind", "live").putExtra("cat", h.cat).putExtra("rowId", h.id).putExtra("byTs", Play.liveByTs()))
            }
            else -> open(DetailActivity::class.java) { putExtra("table", h.table); putExtra("id", h.id); putExtra("k", h.k) }
        }
    }

    private inner class HitAdapter : RecyclerView.Adapter<HitAdapter.H>() {
        var items: List<Db.Hit> = emptyList()
        inner class H(v: View) : RecyclerView.ViewHolder(v) {
            val img: ImageView = v.findViewById(R.id.img)
            val name: TextView = v.findViewById(R.id.name)
            val kind: TextView = v.findViewById(R.id.kind)
            val sub: TextView = v.findViewById(R.id.sub)
        }
        override fun getItemCount() = items.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int): H {
            val h = H(LayoutInflater.from(p.context).inflate(R.layout.item_hit, p, false))
            h.itemView.setOnClickListener { val i = h.bindingAdapterPosition; if (i in items.indices) openHit(items[i]) }
            return h
        }
        override fun onBindViewHolder(h: H, i: Int) {
            val x = items[i]
            h.name.text = x.name
            // canali: sotto il nome la cartella (due canali con lo stesso nome si distinguono così)
            h.sub.text = x.sub
            h.sub.visibility = if (x.sub.isEmpty()) View.GONE else View.VISIBLE
            h.kind.text = when (x.table) { "live" -> "CANALE"; "vod" -> "FILM"; else -> "SERIE" }
            val s = Ui.dp(h.itemView.context, 36)
            Ui.img(h.img, x.img, s, s, if (x.table == "live") Img.LOGO else Img.POSTER)
        }

        // risultato uscito dallo schermo: il caricamento si annulla
        override fun onViewRecycled(h: H) { Img.clear(h.img) }
    }
}
