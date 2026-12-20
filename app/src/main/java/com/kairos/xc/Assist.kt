package com.kairos.xc

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.Application
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import kotlin.concurrent.thread

/**
 * Comandi «ask» e «diag» del pannello (10 dicembre 2026), chiamati da [Remote] sul thread principale.
 *
 * - «ask»: una domanda del fornitore con 2 o 3 risposte, sulla schermata in primo piano, anche sopra il lettore (il video
 *   continua dietro). Non si chiude toccando fuori; INDIETRO = nessuna risposta; dopo 10 minuti si chiude da sola.
 *   Il pannello rimanda il comando a ogni battito finché non arriva la conferma, e [CmdBook] dopo 5 minuti lo rifà: la stessa
 *   domanda non si mostra mai due volte in questo processo (aperta = niente, già risposta = si conferma di nuovo l'esito).
 *   Se la schermata sotto la finestra si chiude o ne arriva un'altra in primo piano, la domanda la segue.
 * - «diag»: una riga JSON corta con memoria, video in corso, rete e classi di linea e dispositivo (vedi [DiagLine]).
 */
object Assist {
    /** la domanda resta aperta al massimo così */
    private const val ASK_MS = 10 * 60_000L

    private class Ask(val id: Long, val q: String, val o: List<String>, val w: Boolean, val reply: (Boolean, String) -> Unit) {
        var dlg: AlertDialog? = null
        var host: Activity? = null
        var over = false
        val timeout = Runnable { Assist.end(this, false, "nessuna risposta (10 min)") }
    }

    /** domande aperte in questo processo (a video o in attesa di una schermata): id → domanda. Solo thread principale */
    private val open = LinkedHashMap<Long, Ask>()
    /** domande già concluse in questo processo: id → esito (le ultime 30) */
    private val closed = object : LinkedHashMap<Long, Pair<Boolean, String>>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Pair<Boolean, String>>?): Boolean = size > 30
    }
    private var hooked = false

    /** domanda [id] con gli argomenti [a] del pannello; [reply] riceve l'esito (sul thread principale, una volta sola) */
    fun ask(id: Long, a: JSONObject?, reply: (Boolean, String) -> Unit) {
        closed[id]?.let { reply(it.first, it.second); return }
        open[id]?.let { k ->
            // già aperta: niente doppioni; solo se la sua schermata non c'è più si rimette su quella in primo piano
            if (k.dlg == null) show(k)
            return
        }
        val args = AskArgs.parse(a)
        val k = Ask(id, args.q, args.o, args.w, reply)
        open[id] = k
        hook()
        App.main.postDelayed(k.timeout, ASK_MS)
        show(k)
    }

    /** finestra della domanda sulla schermata in primo piano; se non ce n'è nessuna si mostra alla prossima (vedi [hook]) */
    private fun show(k: Ask) {
        if (k.over || k.dlg != null) return
        val a = App.top ?: return
        if (a.isFinishing || a.isDestroyed) return
        try {
            val b = AlertDialog.Builder(a).setTitle("Domanda dal tuo fornitore").setMessage(k.q).setCancelable(true)
            val c = b.context
            val box = LinearLayout(c)
            box.orientation = LinearLayout.VERTICAL
            val pad = Ui.dp(c, 20)
            box.setPadding(pad, Ui.dp(c, 4), pad, Ui.dp(c, 12))
            val btns = ArrayList<TextView>()
            for (opt in if (k.w) k.o + WRITE else k.o) {
                val t = TextView(c)
                t.text = opt
                t.textSize = 18f
                t.gravity = Gravity.CENTER
                t.isFocusable = true
                t.isClickable = true
                t.setPadding(pad, Ui.dp(c, 10), pad, Ui.dp(c, 10))
                t.background = buttonBg(c)
                t.setTextColor(ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf(android.R.attr.state_pressed), intArrayOf()),
                    intArrayOf(color(c, R.color.on_accent), color(c, R.color.on_accent), color(c, R.color.text)),
                ))
                t.setOnClickListener { if (k.w && opt == WRITE) write(k, box) else end(k, true, "risposta: $opt") }
                val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                lp.topMargin = Ui.dp(c, 8)
                box.addView(t, lp)
                btns.add(t)
            }
            // in alto e in basso il telecomando resta sulle risposte (non finisce sul testo della domanda)
            btns.firstOrNull()?.let { f -> f.id = View.generateViewId(); f.nextFocusUpId = f.id }
            btns.lastOrNull()?.let { l -> if (l.id == View.NO_ID) l.id = View.generateViewId(); l.nextFocusDownId = l.id }
            b.setView(box)
            // INDIETRO: nessuna risposta (la finestra si chiude da sola)
            b.setOnCancelListener { end(k, false, "nessuna risposta") }
            val d = b.create()
            d.setCanceledOnTouchOutside(false)
            d.show()
            k.dlg = d
            k.host = a
            // la prima risposta già selezionata col telecomando
            btns.firstOrNull()?.requestFocus()
        } catch (t: Throwable) {
            Log.w("KairosXC", "ask", t)
            k.dlg = null
            k.host = null
        }
    }

    private const val WRITE = "Scrivi"

    /** «Scrivi» (4.1.21): al posto delle risposte un campo di testo e «Invia»; INDIETRO chiude come sempre */
    private fun write(k: Ask, box: LinearLayout) {
        val c = box.context
        try {
            val e = android.widget.EditText(c)
            e.hint = "Scrivi qui"
            e.textSize = 18f
            e.maxLines = 3
            e.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            e.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            e.filters = arrayOf(android.text.InputFilter.LengthFilter(AskArgs.MAX_W))
            e.setTextColor(color(c, R.color.text))
            val send = { val x = AskArgs.written(e.text.toString()); if (x.isNotEmpty()) end(k, true, "risposta: $x") else e.requestFocus() }
            e.setOnEditorActionListener { _, _, _ -> send(); true }
            val b = TextView(c)
            b.text = "Invia"
            b.textSize = 18f
            b.gravity = Gravity.CENTER
            b.isFocusable = true
            b.isClickable = true
            b.setPadding(Ui.dp(c, 20), Ui.dp(c, 10), Ui.dp(c, 20), Ui.dp(c, 10))
            b.background = buttonBg(c)
            b.setTextColor(color(c, R.color.text))
            b.setOnClickListener { send() }
            box.removeAllViews()
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = Ui.dp(c, 8)
            box.addView(e, lp)
            box.addView(b, LinearLayout.LayoutParams(lp))
            // la finestra è nata senza campi di testo: senza questo la tastiera non si apre
            k.dlg?.window?.let {
                it.clearFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
                it.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            }
            e.requestFocus()
            e.post { (c.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager)?.showSoftInput(e, 0) }
        } catch (t: Throwable) {
            Log.w("KairosXC", "ask write", t)
            end(k, true, "risposta: vuole scriverti")
        }
    }

    /** sfondo delle risposte: colore dell'app sulla risposta selezionata, appena visibile sulle altre */
    private fun buttonBg(c: Context): StateListDrawable {
        fun shape(col: Int) = GradientDrawable().apply { cornerRadius = Ui.dp(c, 10).toFloat(); setColor(col) }
        val on = color(c, R.color.accent)
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(on))
            addState(intArrayOf(android.R.attr.state_pressed), shape(on))
            addState(intArrayOf(), shape(0x26FFFFFF))
        }
    }

    private fun color(c: Context, id: Int): Int = androidx.core.content.ContextCompat.getColor(c, id)

    /** chiude la finestra senza esito (la domanda resta aperta): la sua schermata se ne va o ne arriva un'altra davanti */
    private fun detach(k: Ask) {
        val d = k.dlg
        k.dlg = null
        k.host = null
        if (d != null) try { d.setOnCancelListener(null); d.dismiss() } catch (_: Throwable) {}
    }

    /** esito della domanda: una volta sola, poi la finestra si chiude */
    private fun end(k: Ask, ok: Boolean, info: String) {
        if (k.over) return
        k.over = true
        App.main.removeCallbacks(k.timeout)
        open.remove(k.id)
        closed[k.id] = ok to info
        detach(k)
        try { k.reply(ok, info) } catch (t: Throwable) { Log.w("KairosXC", "ask", t) }
    }

    /**
     * La domanda segue la schermata in primo piano: quando ne arriva un'altra (o torna l'app) si sposta lì; quando la sua
     * schermata si chiude si toglie prima che Android la distrugga (niente finestre rimaste appese).
     */
    private fun hook() {
        if (hooked) return
        hooked = true
        App.I.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) {
                if (open.isEmpty()) return
                App.main.postDelayed({ follow() }, 400)
            }
            override fun onActivityDestroyed(a: Activity) {
                if (open.isEmpty()) return
                var moved = false
                for (k in open.values) if (k.host === a) { detach(k); moved = true }
                if (moved) App.main.postDelayed({ follow() }, 400)
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
        })
    }

    /** domande aperte sulla schermata in primo piano (quelle già lì restano dove sono) */
    private fun follow() {
        try {
            val top = App.top ?: return
            if (top.isFinishing) return
            for (k in open.values.toList()) {
                if (k.over || (k.dlg != null && k.host === top)) continue
                detach(k)
                show(k)
            }
        } catch (t: Throwable) { Log.w("KairosXC", "ask", t) }
    }

    /**
     * Diagnostica: le statistiche del lettore e le classi di linea e dispositivo sul thread principale (come il battito),
     * memoria e rete su un thread suo (su alcune TV Android rispondono dopo secondi). [reply] arriva sul thread principale.
     */
    fun diag(reply: (Boolean, String) -> Unit) {
        val st: JSONObject? = try { if (Pulse.watching != null) Pulse.stats?.invoke() else null } catch (_: Throwable) { null }
        val line = try { Line.line() } catch (_: Throwable) { null }
        val dev = try { Line.device() } catch (_: Throwable) { null }
        thread(name = "kx-diag", isDaemon = true) {
            var out = "{}"
            try {
                var avail = 0L; var total = 0L; var low: Boolean? = null
                try {
                    val am = App.I.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                    val mi = ActivityManager.MemoryInfo()
                    am.getMemoryInfo(mi)
                    avail = mi.availMem; total = mi.totalMem; low = mi.lowMemory
                } catch (_: Throwable) {}
                val net = try { Net.type() } catch (_: Throwable) { null }
                val rssi = try { Net.rssi() } catch (_: Throwable) { 0 }
                // 3.6.21: in testa Velocizza (tu), lettore di film e serie (em, es) e avvio sicuro scattato (sb, ore fa)
                val extra = LinkedHashMap<String, Any?>()
                try { extra["tu"] = if (Tune.applied) "on" else if (Tune.undone) "undo" else "wait" } catch (_: Throwable) {}
                try { extra["em"] = Remote.engine("movie"); extra["es"] = Remote.engine("series") } catch (_: Throwable) {}
                try { Store.safeBootAt.takeIf { it > 0 }?.let { extra["sb"] = ((System.currentTimeMillis() - it) / 3_600_000L).coerceAtLeast(0L) } } catch (_: Throwable) {}
                // 4.0.3: DNS cifrato usato «solo se serve» (quante volte; mai il nome del server)
                try { SmartDns.used.takeIf { it > 0 }?.let { extra["dz"] = it } } catch (_: Throwable) {}
                extra.putAll(DiagLine.fields(avail, total, low, st, net, rssi, line, dev))
                out = DiagLine.build(extra)
            } catch (t: Throwable) { Log.w("KairosXC", "diag", t) }
            val line2 = out
            ui { reply(true, line2) }
        }
    }
}
