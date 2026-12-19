package com.kairos.xc

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** «TEMI» (4.1.17): sei temi con la loro anteprima; OK e l'app si ridisegna subito. Vedi [Temi] */
class TemiActivity : BaseActivity() {
    companion object {
        private val THUMB = mapOf("classico" to R.drawable.th_classico, "fuoco" to R.drawable.th_fuoco, "neon" to R.drawable.th_neon,
            "orbita" to R.drawable.th_orbita, "titanio" to R.drawable.th_titanio, "matrix" to R.drawable.th_matrix)
        /** Home da capo, con i colori nuovi; sotto non resta niente disegnato con quelli vecchi */
        fun home(a: Activity) {
            a.startActivity(Intent(a, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            a.finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val k = resources.displayMetrics.heightPixels / 540f
        fun d(v: Int) = (v * k).toInt()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(d(24), d(20), d(24), d(12)); clipChildren = false; clipToPadding = false }
        box.addView(TextView(this, null, 0, R.style.T_Title).apply { text = "Scegli il tema"; gravity = Gravity.CENTER })
        box.addView(TextView(this, null, 0, R.style.T_Small).apply { text = "Premi OK: cambia subito. Puoi cambiarlo quando vuoi."; gravity = Gravity.CENTER; setPadding(0, d(2), 0, d(10)) })
        val cur = Temi.cur
        var first: View? = null
        for (r in 0 until 2) {
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER; clipChildren = false }
            for (t in Temi.ALL.subList(r * 3, r * 3 + 3)) {
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.bg_row); isFocusable = true; isClickable = true
                    setPadding(d(8), d(8), d(8), d(6)); contentDescription = t.name
                }
                card.addView(FrameLayout(this).apply { addView(ImageView(context).apply { setImageResource(THUMB.getValue(t.id)); scaleType = ImageView.ScaleType.CENTER_CROP }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }, LinearLayout.LayoutParams(d(264), d(149)))
                card.addView(TextView(this, null, 0, R.style.T_Body).apply {
                    text = if (t === cur) "✓ ${t.name}" else t.name; setTextColor(0xFFFFFFFF.toInt()); setPadding(0, d(4), 0, 0)
                })
                card.setOnClickListener {
                    Store.theme = t.id
                    Ui.toast("Tema: ${t.name}")
                    home(this)
                }
                Ui.zoom(card, 1.04f)
                row.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(d(7), d(5), d(7), d(5)) })
                if (t === cur) first = card
            }
            box.addView(row)
        }
        setContentView(box)
        // si parte dal tema in uso; dopo il primo disegno, perché aprendo la pagina Android dà il fuoco al primo riquadro
        first?.let { f -> f.requestFocus(); f.post { f.requestFocus() } }
    }
}
