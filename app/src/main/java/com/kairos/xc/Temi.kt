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
        T("horror", "Horror", 906, 248, 274, 30), // 4.1.19 (il titolare: «nella xc mi proponi un tema horror»): tre lapidi
    )
    const val GLOW = 24

    fun of(id: String): T = ALL.firstOrNull { it.id == id } ?: ALL[0]
    /** accesi? Dal pannello (on/off); senza scelta del pannello solo nelle versioni di prova */
    fun on(rc: String?, prova: Boolean): Boolean = if (rc == "on") true else if (rc == "off") false else prova

    /* ---- tema deciso dal pannello e foto (4.1.18, 19 dicembre 2026; il titolare: «le immagini ed i temi fammeli scegliere dal pannello e
       arrivano ai clienti, anche il cliente può scegliere il tema, posso anche scegliere ogni quanto fargli cambiare temi… temi stagionali»).
       Quale tema, per chi e fino a quando lo decide il server (voce «tema» = id|stile|versione della foto|impronta|1 se bloccato).
       Un tema con la foto è uno dei sei stili con un altro sfondo nella Home: la foto si scarica una volta e resta sul dispositivo ([Foto]).
       Se il cliente può cambiarlo, la sua scelta vale finché l'impronta resta quella: al cambio dopo torna il tema del titolare. */
    /** [id] = stile oppure foto («tema-natale», «mia-1»); [base] = stile di riquadri e colori; [v] = versione della foto, 0 = niente foto */
    class Pick(val id: String, val base: T, val v: Long, val stamp: String = "", val lock: Boolean = false) {
        val photo: Boolean get() = v > 0 && id != base.id
        val key: String get() = if (photo) "$id-$v" else id
    }
    private val ID = Regex("[a-z0-9][a-z0-9-]{1,39}")
    /** voce «tema» del pannello; null = il titolare non ha deciso niente (o è scritta male) */
    fun parse(s: String?): Pick? {
        val p = s?.split('|') ?: return null
        if (p.size < 5 || !ID.matches(p[0]) || ALL.none { it.id == p[1] }) return null
        val v = p[2].toLongOrNull()?.takeIf { it >= 0 } ?: return null
        return Pick(p[0], of(p[1]), v, p[3].take(16), p[4] == "1")
    }
    /** quale tema si vede: [panel] = quello del titolare, [mine] = la scelta del cliente fatta con l'impronta [myStamp] */
    fun decide(panel: Pick?, temi: Boolean, mine: Pick, myStamp: String): Pick = when {
        panel != null && (panel.lock || myStamp != panel.stamp) -> panel
        temi -> mine
        else -> Pick("classico", ALL[0], 0)
    }
    /** scelta del cliente salvata: id + «stile|versione» per le foto */
    fun mine(id: String, extra: String): Pick {
        val x = extra.split('|'); val v = x.getOrNull(1)?.toLongOrNull() ?: 0L
        return if (v > 0 && ID.matches(id)) Pick(id, of(x[0]), v) else of(id).let { Pick(it.id, it, 0) }
    }
    val now: Pick get() = decide(parse(Remote.tema), Remote.temi, mine(Store.theme, Store.themeX), Store.themeStamp)
    /** il cliente ha scelto [id]: vale fino al prossimo cambio deciso dal titolare */
    fun choose(id: String, base: String = "", v: Long = 0) {
        Store.theme = id; Store.themeX = if (v > 0) "$base|$v" else ""; Store.themeStamp = parse(Remote.tema)?.stamp ?: ""
    }
    val cur: T get() = now.base

    /** configurazione della schermata con il tema scelto; null = classico, non si tocca niente */
    fun config(t: T): Configuration? {
        val m = t.mcc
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
            "horror" -> { // lapide: arco in alto, base più larga (stesse misure di temi.html)
                fun x(f: Float) = l + w * f
                fun y(f: Float) = t + h * f
                p.moveTo(x(.035f), y(.905f)); p.lineTo(x(.035f), y(.36f)); p.cubicTo(x(.035f), y(.08f), x(.28f), y(0f), x(.5f), y(0f))
                p.cubicTo(x(.72f), y(0f), x(.965f), y(.08f), x(.965f), y(.36f)); p.lineTo(x(.965f), y(.905f)); p.lineTo(x(1f), y(.905f)); p.lineTo(x(1f), y(1f)); p.lineTo(x(0f), y(1f)); p.lineTo(x(0f), y(.905f)); p.close()
            }
            else -> { val k = (if (id == "orbita") 100f else 34f) * dp; val q = minOf(k, w / 2, h / 2); p.addRoundRect(android.graphics.RectF(l, t, r, b), q, q, Path.Direction.CW) }
        }
        return p
    }
}

/**
 * Foto dei temi (4.1.18): si chiedono al pannello una volta, con il codice e il segreto della TV, e restano in una cartella dell'app (al massimo
 * tre). Solo dalla Home, mai mentre si guarda. Senza foto (rete assente, non ancora arrivata) resta lo sfondo dello stile: la Home è sempre intera.
 */
object Foto {
    private const val KEEP = 3
    private val busy = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var retryAt = 0L
    private fun dir() = java.io.File(App.I.filesDir, "temi")
    fun file(p: Temi.Pick): java.io.File? = if (!p.photo) null else java.io.File(dir(), p.key + ".img").takeIf { it.length() > 0 }

    /** scarica adesso la foto di [p] (thread di rete); true = è sul dispositivo */
    fun fetch(p: Temi.Pick): Boolean {
        if (!p.photo || file(p) != null) return true
        val data = Panel.themePhoto(p.id) ?: return false
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(data, 0, data.size, o)
        if (o.outWidth !in 320..4096 || o.outHeight !in 180..4096) return false
        val d = dir().apply { mkdirs() }; val tmp = java.io.File(d, "tmp"); val out = java.io.File(d, p.key + ".img")
        tmp.writeBytes(data)
        if (!tmp.renameTo(out)) { tmp.delete(); return false }
        d.listFiles()?.filter { it.name.endsWith(".img") && it != out }?.sortedByDescending { it.lastModified() }?.drop(KEEP - 1)?.forEach { it.delete() }
        return true
    }
    /** la foto del tema in uso manca: si scarica in silenzio, poi [done] sul thread principale. Dopo un errore si riprova tra un minuto */
    fun want(p: Temi.Pick, done: () -> Unit) {
        if (!p.photo || App.max || file(p) != null || System.currentTimeMillis() < retryAt || !busy.compareAndSet(false, true)) return
        net { try { if (fetch(p)) ui(done) else retryAt = System.currentTimeMillis() + 60_000 } catch (_: Throwable) { retryAt = System.currentTimeMillis() + 60_000 } finally { busy.set(false) } }
    }
    /** quante volte rimpicciolire mentre si legge il file (potenza di 2), per non superare [maxW] */
    fun sample(w: Int, maxW: Int): Int { var s = 1; while (w / (s * 2) >= maxW) s *= 2; return s }
    /** foto pronta da mettere nello sfondo: due byte per punto, al massimo 1280 punti (960 sulle TV leggere); null = niente */
    fun bitmap(p: Temi.Pick): android.graphics.Bitmap? = try {
        file(p)?.let { f ->
            val max = if (App.lite) 960 else 1280
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(f.path, o)
            val w = o.outWidth; val h = o.outHeight
            if (w <= 0 || h <= 0) null else {
                o.inJustDecodeBounds = false; o.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565; o.inSampleSize = sample(w, max)
                // misura giusta già mentre si legge: mai due copie in memoria
                if (w / o.inSampleSize > max) { o.inScaled = true; o.inDensity = w / o.inSampleSize; o.inTargetDensity = max }
                android.graphics.BitmapFactory.decodeFile(f.path, o)?.apply { density = android.graphics.Bitmap.DENSITY_NONE }
            }
        }
    } catch (_: Throwable) { null }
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
