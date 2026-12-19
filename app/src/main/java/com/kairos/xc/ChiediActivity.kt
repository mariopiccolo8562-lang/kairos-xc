package com.kairos.xc

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** «CHIEDI AL FORNITORE» (4.1.17): frasi pronte o testo libero a sinistra, la conversazione a destra. Vedi [Chat] */
class ChiediActivity : BaseActivity() {
    private lateinit var list: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var info: TextView
    private var channel = ""
    private var busy = false
    private var shown = ""
    private val poll = object : Runnable { override fun run() { load(); App.main.postDelayed(this, 20_000) } }
    private fun d(v: Int) = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { setPadding(d(26), d(20), d(26), d(20)) }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        left.addView(TextView(this, null, 0, R.style.T_Title).apply { text = "Chiedi al fornitore" })
        info = TextView(this, null, 0, R.style.T_Small).apply { text = HINT; setPadding(0, d(2), 0, d(10)) }
        left.addView(info)
        var row: LinearLayout? = null
        var first: View? = null
        for ((i, p) in Chat.PHRASES.withIndex()) {
            if (i % 2 == 0) { row = LinearLayout(this); left.addView(row, LinearLayout.LayoutParams(-1, 0, 1f)) }
            val b = button("${p.icon}  ${p.text}") { confirm(Chat.compose(p, channel)) }
            row!!.addView(b, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(if (i % 2 == 0) 0 else d(8), 0, 0, d(8)) })
            if (i == 0) first = b
        }
        left.addView(button("✏️  Scrivi tu il messaggio…") { Ui.input(this, "Scrivi al fornitore", "Il tuo messaggio", false) { if (it.isNotBlank()) send(it) } }, LinearLayout.LayoutParams(-1, 0, 1f))
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = GradientDrawable().apply { setColor(0x80000000.toInt()); cornerRadius = d(14).toFloat(); setStroke(d(1), 0x33FFFFFF) }; setPadding(d(12), d(10), d(12), d(10)) }
        right.addView(TextView(this, null, 0, R.style.T_Body).apply { text = "La tua conversazione"; setTextColor(0xFFFFFFFF.toInt()); setTypeface(typeface, android.graphics.Typeface.BOLD) })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll = ScrollView(this).apply { addView(list); isFocusable = true; setPadding(0, d(6), 0, 0) }
        right.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(left, LinearLayout.LayoutParams(0, -1, 1.35f))
        root.addView(right, LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = d(20) })
        setContentView(root)
        first?.requestFocus()
        // ultimo canale visto, da aggiungere a «Un canale non va»: mai quelli per adulti
        val k = Store.lastLiveK
        bg { val n = k.takeIf { it.isNotEmpty() }?.let { Db.oneByK("live", it) }?.takeIf { it.l("adult") == 0L }?.s("name").orEmpty(); ui { channel = n } }
        say("Carico…")
    }

    override fun onResume() { super.onResume(); App.main.removeCallbacks(poll); poll.run() }
    override fun onPause() { super.onPause(); App.main.removeCallbacks(poll) }

    private fun button(t: String, go: () -> Unit) = TextView(this, null, 0, R.style.T_Body).apply {
        text = t; setTextColor(0xFFFFFFFF.toInt()); gravity = Gravity.CENTER_VERTICAL; maxLines = 2
        setBackgroundResource(R.drawable.bg_btn); isFocusable = true; isClickable = true
        setPadding(d(16), d(4), d(12), d(4)); setOnClickListener { go() }
    }

    private fun confirm(t: String) { Ui.dialog(this, "Mando questo messaggio?", "«$t»", "Invia", "Annulla") { send(t) } }

    private fun send(t: String) {
        if (busy) return
        busy = true; info.text = "Invio…"
        bg {
            try { val m = Panel.chat("send", t); ui { busy = false; info.text = "✓ Inviato. La risposta arriva qui e sulla Home."; show(m) } }
            catch (e: Exception) { ui { busy = false; info.text = "Non inviato: " + (e.message ?: "errore") } }
        }
    }

    private fun load() {
        if (busy) return
        net { try { val m = Panel.chat("list"); ui { if (!isFinishing) { Chat.read(); show(m) } } } catch (e: Exception) { ui { if (shown.isEmpty()) say(e.message ?: "Errore") } } }
    }

    private fun say(t: String) { list.removeAllViews(); list.addView(TextView(this, null, 0, R.style.T_Small).apply { text = t }) }

    private fun show(m: List<Chat.Msg>) {
        val sig = m.joinToString { "${it.id}" } + "|"
        if (sig == shown) return
        shown = sig
        if (m.isEmpty()) { say("Ancora nessun messaggio."); return }
        list.removeAllViews()
        for (x in m) {
            val b = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(d(11), d(7), d(11), d(7))
                background = GradientDrawable().apply {
                    cornerRadius = d(12).toFloat()
                    if (x.mine) { orientation = GradientDrawable.Orientation.LEFT_RIGHT; colors = intArrayOf(getColorOf(R.color.fill1), getColorOf(R.color.fill2)) } else setColor(0x33FFFFFF)
                }
            }
            b.addView(TextView(this, null, 0, R.style.T_Body).apply { text = x.text; setTextColor(0xFFFFFFFF.toInt()) })
            b.addView(TextView(this, null, 0, R.style.T_Small).apply { text = (if (x.mine) "" else "Fornitore · ") + WHEN.format(java.util.Date(x.t)); setTextColor(0xB3FFFFFF.toInt()); textSize = 10f })
            list.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity = if (x.mine) Gravity.RIGHT else Gravity.LEFT; topMargin = d(7); if (x.mine) leftMargin = d(28) else rightMargin = d(28) })
        }
        scroll.post { scroll.scrollTo(0, list.height) }
    }

    private fun getColorOf(id: Int) = androidx.core.content.ContextCompat.getColor(this, id)

    private companion object {
        const val HINT = "Scegli una frase con OK, oppure scrivi tu"
        val WHEN = java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.ITALY)
    }
}
