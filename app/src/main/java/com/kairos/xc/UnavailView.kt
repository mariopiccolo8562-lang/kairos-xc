package com.kairos.xc

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.sin

/**
 * 4.1.25 (prova) schermata «CANALE NON DISPONIBILE» (21 dicembre 2026; il titolare, con la foto di un'altra app: «un canale non disponibile o
 * che non funziona puoi fare come il video che ti metto? Ovviamente con la scritta Kairos»). Al posto del riquadro di testo su fondo nero:
 * fondo grigio con le colline scure, puntini che scendono piano, la scritta KAIROS in una cornice luminosa, sotto la scritta rossa e, in
 * piccolo, il consiglio che c'era già (prova un altro canale, OK per riprovare).
 *
 * Disegnata qui, senza immagini né video: non pesa sull'APK e non scarica niente. Sulle TV in modalità leggera va più piano e con meno
 * puntini. Si spegne da sola appena il messaggio del lettore sparisce o cambia ([show] riceve il controllo), così nessun punto del lettore
 * deve ricordarsi di toglierla; se il disegno fallisce torna il riquadro di testo di prima.
 */
class UnavailView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    private var hint: List<String> = emptyList()
    private var active: () -> Boolean = { false }
    private var onHide: () -> Unit = {}
    private var t0 = 0L
    private val light = App.lite || App.tiny || App.max
    private val n = if (light) 14 else 42
    private val rnd = java.util.Random(7L)
    private val x0 = FloatArray(n) { rnd.nextFloat() }
    private val y0 = FloatArray(n) { rnd.nextFloat() }
    private val sp = FloatArray(n) { 0.012f + rnd.nextFloat() * 0.03f }
    private val sz = FloatArray(n) { 0.6f + rnd.nextFloat() * 1.6f }
    private val ph = FloatArray(n) { rnd.nextFloat() * 6.28f }
    private val bold: Typeface = try { androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.poppins_bold) ?: Typeface.DEFAULT_BOLD } catch (_: Throwable) { Typeface.DEFAULT_BOLD }
    private val bg = Paint()
    private val hill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFFFFFFF.toInt() }
    private val name = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textAlign = Paint.Align.CENTER; typeface = bold }
    private val red = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF2B2B.toInt(); textAlign = Paint.Align.CENTER; typeface = bold }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD8D8D8.toInt(); textAlign = Paint.Align.CENTER }
    private val hill1 = Path()
    private val hill2 = Path()
    private val box = RectF()

    /** accende la schermata. [lines] = il consiglio in piccolo; [stillOn] = finché è vero resta; [hidden] = chiamato quando si spegne */
    fun show(lines: List<String>, stillOn: () -> Boolean, hidden: () -> Unit) {
        hint = lines.take(3); active = stillOn; onHide = hidden
        if (visibility != VISIBLE) { t0 = SystemClock.uptimeMillis(); visibility = VISIBLE }
        invalidate()
    }

    fun hide() {
        val h = onHide
        onHide = {}; active = { false }
        if (visibility != GONE) visibility = GONE
        h()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val fw = w.toFloat(); val fh = h.toFloat()
        bg.shader = LinearGradient(0f, 0f, 0f, fh, intArrayOf(0xFF4A4A4C.toInt(), 0xFF2B2B2D.toInt(), 0xFF141416.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        hill1.reset(); hill1.moveTo(0f, fh * 0.80f); hill1.cubicTo(fw * 0.25f, fh * 0.66f, fw * 0.45f, fh * 0.86f, fw * 0.70f, fh * 0.74f); hill1.quadTo(fw * 0.88f, fh * 0.66f, fw, fh * 0.72f); hill1.lineTo(fw, fh); hill1.lineTo(0f, fh); hill1.close()
        hill2.reset(); hill2.moveTo(0f, fh * 0.92f); hill2.cubicTo(fw * 0.30f, fh * 0.80f, fw * 0.55f, fh * 0.97f, fw, fh * 0.84f); hill2.lineTo(fw, fh); hill2.lineTo(0f, fh); hill2.close()
        box.set(fw * 0.24f, fh * 0.20f, fw * 0.76f, fh * 0.60f)
        name.textSize = fh * 0.155f; name.letterSpacing = 0.10f
        fit(name, "KAIROS", box.width() * 0.80f)
        name.setShadowLayer(fh * 0.02f, 0f, 0f, 0xCCFFFFFF.toInt())
        red.textSize = fh * 0.085f; red.letterSpacing = 0.06f
        fit(red, TITLE, fw * 0.88f)
        red.setShadowLayer(fh * 0.022f, 0f, 0f, 0xFFFF2B2B.toInt())
        small.textSize = fh * 0.034f
    }

    private fun fit(p: Paint, s: String, max: Float) { val w = p.measureText(s); if (w > max && w > 0f) p.textSize = p.textSize * max / w }

    override fun onDraw(c: Canvas) {
        if (!active()) { post { if (!active()) hide() }; return } // nel frattempo può essere arrivato un messaggio nuovo: si ricontrolla
        try { paint(c) } catch (_: Throwable) { post { hide() }; return }
        // un giro solo in attesa: senza questo, due messaggi vicini facevano partire due giri di disegno insieme (revisione)
        removeCallbacks(next); postDelayed(next, if (light) 120L else 40L)
    }
    private val next = Runnable { if (visibility == VISIBLE) invalidate() }

    private fun paint(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val t = (SystemClock.uptimeMillis() - t0) / 1000f
        c.drawRect(0f, 0f, w, h, bg)
        hill.color = 0xFF1A1A1C.toInt(); c.drawPath(hill1, hill)
        hill.color = 0xFF0B0B0C.toInt(); c.drawPath(hill2, hill)
        // puntini che scendono in diagonale, ognuno con la sua velocità e un tremolio
        val u = h / 360f
        for (i in 0 until n) {
            val yy = (y0[i] + sp[i] * t) % 1f
            val xx = (x0[i] + sp[i] * 0.35f * t + 0.01f * sin(t * 0.7f + ph[i])) % 1f
            dot.alpha = (120 + 110 * sin(t * 1.3f + ph[i])).toInt().coerceIn(30, 235)
            c.drawCircle(xx * w, yy * h, sz[i] * u, dot)
        }
        // cornice luminosa: tre passate, dalla più larga e tenue alla più stretta e piena
        val r = h * 0.02f
        frame.strokeWidth = h * 0.030f; frame.alpha = 28; c.drawRoundRect(box, r, r, frame)
        frame.strokeWidth = h * 0.018f; frame.alpha = 70; c.drawRoundRect(box, r, r, frame)
        frame.strokeWidth = h * 0.008f; frame.alpha = 255; c.drawRoundRect(box, r, r, frame)
        val cx = w / 2f
        c.drawText("KAIROS", cx, box.centerY() - (name.descent() + name.ascent()) / 2f, name)
        // la scritta rossa respira piano
        red.alpha = (225 + 30 * sin(t * 2.2f)).toInt().coerceIn(170, 255)
        val ry = h * 0.775f
        c.drawText(TITLE, cx, ry, red)
        var y = ry + small.textSize * 2.0f
        for (line in hint) { c.drawText(line, cx, y, small); y += small.textSize * 1.35f }
    }

    companion object {
        const val TITLE = "CANALE NON DISPONIBILE"
    }
}
