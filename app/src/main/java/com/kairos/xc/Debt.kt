package com.kairos.xc

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import org.json.JSONObject

/**
 * Avviso del debito (pannello, 28-29 novembre 2026, il titolare: «la scritta del pagamento mettila in primo piano anche alle
 * altre app e fammi scegliere se metterlo in primo piano sempre anche quando guardo il film, solo notifica oppure solo appena
 * apro app»). Il modo lo decide il pannello: scritta fissa in alto nei menu (bar), anche sopra il film e i canali (video),
 * promemoria grande in mezzo ogni N minuti per qualche secondo (remind, secs). La finestra all'apertura la manda il pannello
 * come messaggio (solo se fa parte del modo). Arriva con l'apertura (debt, debtMode) e con ogni battito (dbt, dbm); senza modo
 * (pannello di prima) vale la scritta fissa in alto, anche sul film.
 */
object Debt {
    @Volatile var text = ""
        private set
    @Volatile private var bar = true
    @Volatile private var video = true
    @Volatile private var remind = 0
    @Volatile private var secs = 10
    /** promemoria in vista adesso (solo sul thread principale) */
    private var flash = false
    private var armed = ""
    private const val TAG = "kx-debt"

    private val flashEnd = Runnable { flash = false; render() }
    private val remindTask = object : Runnable {
        override fun run() {
            if (text.isEmpty() || remind <= 0) return
            flash = true
            render()
            App.main.removeCallbacks(flashEnd)
            App.main.postDelayed(flashEnd, secs * 1000L)
            App.main.postDelayed(this, remind * 60_000L)
        }
    }

    /** dal pannello: testo ('' = niente debito da mostrare) e modo (null = pannello di prima) */
    fun update(t: String?, m: JSONObject?) {
        text = (t ?: "").trim().take(160)
        bar = m?.optBoolean("bar", true) ?: true
        video = m?.optBoolean("video", true) ?: true
        remind = (m?.optInt("remind", 0) ?: 0).coerceIn(0, 240)
        secs = (m?.optInt("secs", 10) ?: 10).coerceIn(3, 60)
        App.main.post { arm(); render() }
    }

    /** promemoria: il primo 15 secondi dopo, poi ogni N minuti; si riparte solo se testo o tempi cambiano */
    private fun arm() {
        val key = "$text|$remind|$secs"
        if (key == armed) return
        armed = key
        App.main.removeCallbacks(remindTask)
        App.main.removeCallbacks(flashEnd)
        flash = false
        if (text.isNotEmpty() && remind > 0) App.main.postDelayed(remindTask, 15_000L)
    }

    /** scritta sulla schermata in primo piano */
    fun render() {
        (App.top as? BaseActivity)?.let { show(it) }
    }

    /** sulla schermata [a]: in alto (menu, o anche sul film se scelto) oppure grande in mezzo durante il promemoria */
    fun show(a: BaseActivity) {
        val root = a.window?.decorView as? ViewGroup ?: return
        var v = root.findViewWithTag<TextView>(TAG)
        val visible = text.isNotEmpty() && (flash || (if (App.isPlayer(a)) video else bar))
        if (!visible) { v?.visibility = View.GONE; return }
        if (v == null) { v = make(a); root.addView(v) }
        val d = a.resources.displayMetrics.density
        fun px(dp: Int) = (dp * d).toInt()
        v.text = "⚠ $text"
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (flash) 22f else 13f)
        v.setPadding(px(if (flash) 26 else 12), px(if (flash) 12 else 4), px(if (flash) 26 else 12), px(if (flash) 12 else 4))
        (v.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
            lp.gravity = if (flash) Gravity.CENTER else Gravity.TOP or Gravity.CENTER_HORIZONTAL
            lp.topMargin = if (flash) 0 else px(8)
            v.layoutParams = lp
        }
        v.visibility = View.VISIBLE
        v.bringToFront()
    }

    private fun make(a: BaseActivity): TextView = TextView(a).apply {
        tag = TAG
        setTextColor(Color.WHITE)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        maxLines = 2
        background = GradientDrawable().apply {
            cornerRadius = 999f
            setColor(Color.argb(240, 143, 20, 32))
            setStroke((2 * a.resources.displayMetrics.density).toInt(), Color.argb(220, 255, 150, 160))
        }
        isFocusable = false
        isFocusableInTouchMode = false
        isClickable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        elevation = 60f
        layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
    }
}
