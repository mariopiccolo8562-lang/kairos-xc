package com.kairos.xc

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** «TEMI» (4.1.17): gli stili con la loro anteprima e, dalla 4.1.18, i temi con la foto che il titolare lascia scegliere; OK e l'app si
 *  ridisegna subito. Vedi [Temi] */
class TemiActivity : BaseActivity() {
    companion object {
        private val THUMB = mapOf("classico" to R.drawable.th_classico, "fuoco" to R.drawable.th_fuoco, "neon" to R.drawable.th_neon,
            "orbita" to R.drawable.th_orbita, "titanio" to R.drawable.th_titanio, "matrix" to R.drawable.th_matrix, "horror" to R.drawable.th_horror)
        /** Home da capo, con i colori nuovi; sotto non resta niente disegnato con quelli vecchi */
        fun home(a: Activity) {
            a.startActivity(Intent(a, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            a.finish()
        }
    }
    private val k by lazy { resources.displayMetrics.heightPixels / 540f }
    private fun d(v: Int) = (v * k).toInt()
    private lateinit var box: LinearLayout
    private lateinit var info: TextView
    private var busy = false
    private var moved = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(d(24), d(20), d(24), d(16)); clipChildren = false; clipToPadding = false }
        box.addView(TextView(this, null, 0, R.style.T_Title).apply { text = "Scegli il tema"; gravity = Gravity.CENTER })
        info = TextView(this, null, 0, R.style.T_Small).apply { text = "Premi OK: cambia subito. Puoi cambiarlo quando vuoi."; gravity = Gravity.CENTER; setPadding(0, d(2), 0, d(10)) }
        box.addView(info)
        val cur = Temi.now.id
        val first = rows(Temi.ALL, { it.id == cur }) { t, on -> card(t.name, on, { setImageResource(THUMB.getValue(t.id)) }) { pick(t.name) { Temi.choose(t.id) } } }
        setContentView(ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(box, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)) })
        // si parte dal tema in uso; dopo il primo disegno, perché aprendo la pagina Android dà il fuoco al primo riquadro
        first?.let { f -> f.requestFocus(); f.post { f.requestFocus() } }
        net { val l = try { Panel.themeList() } catch (_: Exception) { emptyList() }; ui { if (!isFinishing && !isDestroyed) photos(l, cur) } }
    }

    override fun onUserInteraction() { super.onUserInteraction(); moved = true }

    /** temi con la foto: sotto ai sei stili */
    private fun photos(l: List<Panel.ThemeItem>, cur: String) {
        if (l.isEmpty()) return
        box.addView(TextView(this, null, 0, R.style.T_Body).apply { text = "Con la foto"; setTextColor(0xFFFFFFFF.toInt()); gravity = Gravity.CENTER; setPadding(0, d(10), 0, d(4)) })
        val on = rows(l, { it.id == cur }) { t, sel ->
            card(t.name, sel, { if (t.mini.startsWith("data:")) Panel.dataImage(t.mini)?.let { b -> setImageBitmap(BitmapFactory.decodeByteArray(b, 0, b.size)) } else Img.load(this, Panel.base + t.mini, 320, 180, Img.BACKDROP) }) {
                pick(t.name, Temi.Pick(t.id, Temi.of(t.base), t.v)) { Temi.choose(t.id, Temi.of(t.base).id, t.v) }
            }
        }
        if (on != null && !moved) on.post { on.requestFocus() } // in uso c'è una foto: si parte da lì, se il cliente non si è già mosso
    }

    /** righe da tre; torna il riquadro in uso */
    private fun <X> rows(l: List<X>, sel: (X) -> Boolean, make: (X, Boolean) -> View): View? {
        var cur: View? = null
        for (part in l.chunked(3)) {
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER; clipChildren = false }
            for (x in part) {
                val c = make(x, sel(x)); if (sel(x)) cur = c
                row.addView(c, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(d(7), d(5), d(7), d(5)) })
            }
            box.addView(row)
        }
        return cur
    }

    private fun card(name: String, on: Boolean, art: ImageView.() -> Unit, go: () -> Unit): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_row); isFocusable = true; isClickable = true
            setPadding(d(8), d(8), d(8), d(6)); contentDescription = name
        }
        card.addView(ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(0x33000000); art() }, LinearLayout.LayoutParams(d(264), d(149)))
        card.addView(TextView(this, null, 0, R.style.T_Body).apply { text = if (on) "✓ $name" else name; setTextColor(0xFFFFFFFF.toInt()); setPadding(0, d(4), 0, 0); maxWidth = d(264); isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.END })
        card.setOnClickListener { go() }
        Ui.zoom(card, 1.04f)
        return card
    }

    /** [photo]: prima si scarica la foto (pochi secondi), così la Home si apre già con lei; se non arriva si apre lo stesso, con lo stile */
    private fun pick(name: String, photo: Temi.Pick? = null, save: () -> Unit) {
        if (busy) return
        if (!Remote.temi) { Ui.toast("Il tema lo sceglie il tuo fornitore"); finish(); return } // bloccato dal pannello mentre la pagina era aperta
        busy = true
        fun go() { if (isFinishing || isDestroyed) return; save(); Ui.toast("Tema: $name"); home(this) }
        if (photo == null || App.max) { go(); return }
        Ui.toast("Preparo «$name»…")
        net { try { Foto.fetch(photo) } catch (_: Throwable) {}; ui { go() } }
    }
}
