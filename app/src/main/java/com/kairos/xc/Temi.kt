package com.kairos.xc

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Path
import android.util.AttributeSet
import android.widget.ImageView

/**
 * Temi dell'app (4.1.17, 19 dicembre 2026; il titolare: «fai in modo che cliccando cambi tema e colore, mettimi almeno 3 anche
 * futuristici»). Ogni tema è un insieme di risorse con il qualificatore «mccNNN» (colori, sfondi, cornici: docs/src/temi.py e
 * temi.html): la schermata mette quel numero nella sua configurazione e Android sceglie da solo le risorse giuste in tutta l'app.
 * «classico» sono le risorse di sempre.
 *
 * Spenti di serie nelle versioni ufficiali: li accende il pannello (voce «x.temi»). Nelle versioni di prova si vedono da soli.
 */
object Temi {
    /** [w] × [h]: misure in dp della cornice dei tre riquadri grandi, alone compreso (24 dp per lato), su uno schermo alto 540 dp */
    class T(val id: String, val name: String, val mcc: Int, val w: Int, val h: Int, val gap: Int)

    val ALL = listOf(
        T("classico", "Classico", 0, 0, 0, 0),
        T("fuoco", "Fuoco", 901, 244, 254, 34),
        T("neon", "Neon City", 902, 256, 280, 26),
        T("orbita", "Orbita", 903, 226, 298, 42),
        T("titanio", "Titanio oro", 904, 258, 254, 34),
        T("matrix", "Matrix", 905, 284, 254, 14),
    )
    const val GLOW = 24

    fun of(id: String): T = ALL.firstOrNull { it.id == id } ?: ALL[0]
    /** accesi? Dal pannello (on/off); senza scelta del pannello solo nelle versioni di prova */
    fun on(rc: String?, prova: Boolean): Boolean = if (rc == "on") true else if (rc == "off") false else prova
    val cur: T get() = if (Remote.temi) of(Store.theme) else ALL[0]

    /** configurazione della schermata con il tema scelto; null = classico, non si tocca niente */
    fun config(): Configuration? {
        val m = cur.mcc
        if (m == 0) return null
        // fontScale 0 = «non detto»: con il valore di serie (1) si perderebbe la grandezza dei caratteri scelta dal cliente
        return Configuration().apply { fontScale = 0f; mcc = m }
    }

    /** contorno del riquadro [id] dentro il rettangolo l,t,r,b (per le locandine): stesse forme di temi.html */
    fun path(id: String, l: Float, t: Float, r: Float, b: Float, dp: Float): Path {
        val p = Path(); val w = r - l; val h = b - t
        fun poly(vararg v: Float) { for (i in v.indices step 2) { val x = l + w * v[i]; val y = t + h * v[i + 1]; if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close() }
        when (id) {
            "neon" -> poly(.5f, 0f, 1f, .25f, 1f, .75f, .5f, 1f, 0f, .75f, 0f, .25f)
            "titanio" -> poly(.14f, 0f, .86f, 0f, 1f, .14f, 1f, .86f, .86f, 1f, .14f, 1f, 0f, .86f, 0f, .14f)
            "matrix" -> poly(.16f, 0f, 1f, 0f, .84f, 1f, 0f, 1f)
            else -> { val k = (if (id == "orbita") 100f else 34f) * dp; val q = minOf(k, w / 2, h / 2); p.addRoundRect(android.graphics.RectF(l, t, r, b), q, q, Path.Direction.CW) }
        }
        return p
    }
}

/** locandina dentro un riquadro grande della Home, ritagliata con la forma del tema */
class ArtView(c: Context, a: AttributeSet?) : ImageView(c, a) {
    var shape = ""
    private var path: Path? = null
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); path = null }
    override fun onDraw(canvas: Canvas) {
        if (shape.isEmpty() || drawable == null) { super.onDraw(canvas); return }
        val p = path ?: Temi.path(shape, 0f, 0f, width.toFloat(), height.toFloat(), resources.displayMetrics.density * resources.displayMetrics.heightPixels / resources.displayMetrics.density / 540f).also { path = it }
        val n = canvas.save()
        canvas.clipPath(p)
        super.onDraw(canvas)
        canvas.restoreToCount(n)
    }
}
