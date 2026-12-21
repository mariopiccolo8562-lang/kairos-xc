package com.kairos.xc

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Ui {
    fun dp(c: Context, v: Int): Int = (v * c.resources.displayMetrics.density + 0.5f).toInt()

    /** leggero ingrandimento sull'elemento selezionato col telecomando (spento in modalità leggera) */
    fun zoom(v: View, scale: Float = 1.05f) {
        if (App.lite) return
        val prev = v.onFocusChangeListener
        v.setOnFocusChangeListener { x, has ->
            prev?.onFocusChange(x, has)
            x.animate().scaleX(if (has) scale else 1f).scaleY(if (has) scale else 1f).setDuration(110).start()
        }
    }

    fun toast(msg: String) {
        Toast.makeText(App.I, msg, Toast.LENGTH_LONG).show()
    }

    fun date(ymd: String): String =
        if (ymd.length == 10 && ymd[4] == '-') ymd.substring(8, 10) + "/" + ymd.substring(5, 7) + "/" + ymd.substring(0, 4) else ymd

    private val HM = SimpleDateFormat("HH:mm", Locale.ITALY)
    private val DAY = SimpleDateFormat("EEEE d MMMM", Locale.ITALY)
    fun hm(ms: Long): String = synchronized(HM) { HM.format(Date(ms)) }
    fun today(): String = synchronized(DAY) { DAY.format(Date()) }

    fun clock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format(Locale.ITALY, "%d:%02d:%02d", h, m, sec) else String.format(Locale.ITALY, "%d:%02d", m, sec)
    }

    fun minutes(ms: Long): String {
        val m = (ms / 60_000).coerceAtLeast(0)
        return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
    }

    fun num(n: Int): String = String.format(Locale.ITALY, "%,d", n).replace(',', '.')

    private val AV = intArrayOf(
        0xFFFFB547.toInt(), 0xFF4FD1C5.toInt(), 0xFF7C9CFF.toInt(), 0xFFFF7A8A.toInt(), 0xFF8BD17C.toInt(), 0xFFC08CFF.toInt(),
        0xFFFF9F5A.toInt(), 0xFF5AC8FF.toInt(), 0xFFE8D25A.toInt(), 0xFFFF6FB0.toInt(), 0xFF6FE0A8.toInt(), 0xFFB0B8C8.toInt(),
    )
    fun avatarColor(av: String): Int {
        val n = av.removePrefix("a").toIntOrNull() ?: 1
        return AV[(n - 1).mod(AV.size)]
    }
    /** spazi tra le parole: compilata una volta sola (le iniziali si calcolano a ogni riga della lista canali) */
    private val WS = Regex("\\s+")
    fun initials(name: String): String =
        name.trim().split(WS).filter { it.isNotEmpty() }.take(2).joinToString("") { it.substring(0, 1).uppercase(Locale.ITALY) }.ifEmpty { "?" }

    /** cerchio colorato con le iniziali (profili, account) */
    fun avatar(t: TextView, name: String, av: String, radiusDp: Int) {
        val g = GradientDrawable()
        g.shape = GradientDrawable.RECTANGLE
        g.cornerRadius = dp(t.context, radiusDp).toFloat()
        g.setColor(avatarColor(av))
        t.background = g
        t.text = initials(name)
    }

    /** immagine decodificata alla misura mostrata ([w]×[h] pixel), a 16 bit sui dispositivi deboli; [kind]: vedi [Img] */
    fun img(v: ImageView, url: String?, w: Int, h: Int, kind: Int = Img.LOGO) = Img.load(v, url, w, h, kind)

    /** [onCancel]: «[cancel]» o INDIETRO (es. «Più tardi» sulla proposta di aggiornamento, poi parte il contenuto che aspettava) */
    fun dialog(a: Activity, title: String, msg: String, ok: String = "OK", cancel: String? = null, safe: Boolean = false, onCancel: (() -> Unit)? = null, onOk: (() -> Unit)? = null): AlertDialog? {
        if (a.isFinishing) return null
        val b = AlertDialog.Builder(a).setTitle(title).setMessage(msg).setPositiveButton(ok) { _, _ -> onOk?.invoke() }
        if (cancel != null) b.setNegativeButton(cancel, if (onCancel == null) null else android.content.DialogInterface.OnClickListener { _, _ -> onCancel() })
        if (onCancel != null) b.setOnCancelListener { onCancel() }
        return try { b.show().also { buttons(it, safe) } } catch (_: Exception) { null }
    }

    /**
     * Finestre col telecomando (4.1.17; il titolare: «clicco ok per uscire e mi ritorna alla home e devo uscire di nuovo»). Android
     * dava il fuoco al riquadro che contiene i pulsanti: il primo OK andava su «Annulla» e il secondo lo premeva. Ora il fuoco parte
     * dal pulsante giusto ([safe] = quello che non cambia niente, per le eliminazioni), si vede quale è scelto, e il riquadro non
     * prende più il fuoco. [focus] false = solo l'aspetto (finestre con un campo o un elenco).
     */
    fun buttons(d: AlertDialog, safe: Boolean = false, focus: Boolean = true) {
        try {
            val ids = listOf(AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL, AlertDialog.BUTTON_POSITIVE)
            val all = ids.mapNotNull { i -> d.getButton(i)?.takeIf { it.visibility == View.VISIBLE && it.text.isNotEmpty() } }
            for (b in all) {
                b.setBackgroundResource(R.drawable.bg_dlg_btn)
                b.setTextColor(androidx.core.content.ContextCompat.getColor(d.context, R.color.text))
                b.isAllCaps = false
                b.setPadding(dp(d.context, 20), dp(d.context, 8), dp(d.context, 20), dp(d.context, 8))
                (b.layoutParams as? ViewGroup.MarginLayoutParams)?.let { it.leftMargin = dp(d.context, 10); b.layoutParams = it }
                (b.parent as? View)?.let { it.setPadding(it.paddingLeft, it.paddingTop, it.paddingRight, dp(d.context, 14)) }
                var p = b.parent
                while (p is ViewGroup) { if (p is android.widget.ScrollView || p is android.widget.HorizontalScrollView) p.isFocusable = false; p = p.parent }
            }
            if (!focus) return
            val b = (if (safe) d.getButton(AlertDialog.BUTTON_NEGATIVE) else null)?.takeIf { it in all } ?: d.getButton(AlertDialog.BUTTON_POSITIVE)
            b?.requestFocus()
            b?.post { if (!b.isFocused) b.requestFocus() }
        } catch (_: Throwable) {}
    }

    fun input(a: Activity, title: String, hint: String, numeric: Boolean, initial: String = "", secret: Boolean = false, max: Int = 0, onOk: (String) -> Unit) {
        if (a.isFinishing) return
        val e = EditText(a)
        e.hint = hint
        e.setText(initial)
        e.setSingleLine()
        e.setTextColor(androidx.core.content.ContextCompat.getColor(a, R.color.text))
        e.setHintTextColor(androidx.core.content.ContextCompat.getColor(a, R.color.dim))
        if (numeric) e.inputType = if (secret) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD else InputType.TYPE_CLASS_NUMBER
        if (max > 0) e.filters = arrayOf<android.text.InputFilter>(android.text.InputFilter.LengthFilter(max)) // 4.1.25: il PIN non accetta più di [max] cifre
        val box = LinearLayout(a)
        val pad = dp(a, 20)
        box.setPadding(pad, dp(a, 8), pad, 0)
        box.addView(e, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        try {
            AlertDialog.Builder(a).setTitle(title).setView(box)
                .setPositiveButton("OK") { _, _ -> onOk(e.text.toString().trim()) }
                .setNegativeButton("Annulla", null).show().also { buttons(it, focus = false) }
            e.requestFocus()
        } catch (_: Exception) {}
    }

    fun choose(a: Activity, title: String, items: Array<String>, checked: Int, onPick: (Int) -> Unit) {
        if (a.isFinishing) return
        try {
            AlertDialog.Builder(a).setTitle(title)
                .setSingleChoiceItems(items, checked) { d, i -> d.dismiss(); onPick(i) }
                .setNegativeButton("Annulla", null).show().also { buttons(it, focus = false) }
        } catch (_: Exception) {}
    }

    /** codice grande al centro (collegamento di un'altra TV) */
    fun bigCode(a: Activity, title: String, code: String, note: String) {
        if (a.isFinishing) return
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        val pad = dp(a, 24)
        box.setPadding(pad, dp(a, 8), pad, 0)
        val t = TextView(a)
        t.text = code
        t.textSize = 44f
        t.letterSpacing = 0.12f
        t.setTextColor(androidx.core.content.ContextCompat.getColor(a, R.color.text))
        t.typeface = android.graphics.Typeface.DEFAULT_BOLD
        val n = TextView(a)
        n.text = note
        n.setTextColor(androidx.core.content.ContextCompat.getColor(a, R.color.muted))
        n.textSize = 15f
        n.gravity = Gravity.CENTER
        box.addView(t)
        box.addView(n)
        try { AlertDialog.Builder(a).setTitle(title).setView(box).setPositiveButton("Fatto", null).show() } catch (_: Exception) {}
    }
}
