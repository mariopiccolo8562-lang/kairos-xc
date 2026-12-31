package com.kairos.xc

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject

/**
 * Perché l'app si è chiusa (4.1.39, 31 dicembre 2026; il titolare: «la XC prova si riavvia da sola durante la visione dopo 50 minuti»). Fino alla 4.1.38
 * al pannello arrivava solo l'app piantata ([Watchdog]): se cadeva di colpo, o la chiudeva Android, non restava scritto niente.
 *
 * Ogni 20 secondi, con l'app davanti, si segna che è viva: memoria libera, che cosa si guarda e da quanto. All'avvio dopo, se l'ultima volta non è
 * finita con una chiusura voluta, si scrive al pannello che cosa è successo, con le stesse parole della Kairos Pro. Da Android 11 il motivo lo dice il
 * sistema; prima si vede solo che è sparita e quanta memoria c'era: «può essere la memoria», mai di più. Non è una chiusura strana (e non si scrive)
 * con l'app in sfondo, lo schermo spento, il dispositivo riacceso o un aggiornamento appena installato.
 *
 * Mai il testo dell'errore: può contenere l'indirizzo di un server. Solo il tipo e il punto del codice. Il cliente non vede niente.
 */
object Chiusura {
    private const val OGNI_MS = 20_000L
    private const val MAX = 5
    private const val DAY_MS = 24 * 60 * 60_000L

    /** che cosa si sapeva all'ultimo segno di vita */
    class Vita(val t: Long, val pid: Int, val davanti: Boolean, val acceso: Boolean, val boot: Int, val bootAt: Long, val ver: Int,
        val libera: Long, val totale: Long, val riserva: Boolean, val k: String, val titolo: String, val minuti: Long)
    /** come lo dice Android (11 e dopo) */
    class Uscita(val motivo: Int, val stato: Int, val t: Long, val pid: Int, val detto: String = "")

    /* ---------------- logica pura (ChiusuraTest) ---------------- */
    /** era in uso, e nessuno ha spento il dispositivo o installato un aggiornamento? */
    fun strana(v: Vita, bootOra: Int, bootAtOra: Long, verOra: Int): Boolean {
        if (!v.davanti || !v.acceso || v.ver != verOra) return false
        if (v.boot >= 0 && bootOra >= 0) return v.boot == bootOra
        return v.bootAt <= 0L || Math.abs(bootAtOra - v.bootAt) < 5 * 60_000L
    }

    /** la riga di Android che parla di quell'apertura: stesso processo, non prima dell'ultimo segno di vita */
    fun sua(v: Vita, l: List<Uscita>): Uscita? = l.filter { it.pid == v.pid && it.t >= v.t - 5_000L }.maxByOrNull { it.t }

    /** il motivo in parole; «(memoria)» e «(crash)» sono i segni che il pannello conosce. null = chiusura voluta: non si scrive niente */
    fun motivo(u: Uscita?): String? = when (u?.motivo) {
        null -> ""
        ApplicationExitInfo.REASON_LOW_MEMORY -> "chiusa da Android (memoria)"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "caduto il lettore video o una libreria, segnale ${u.stato} (crash)"
        ApplicationExitInfo.REASON_CRASH -> "errore dell'app (crash)"
        ApplicationExitInfo.REASON_ANR -> "app ferma, chiusa da Android (crash)"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "app non partita (crash)"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "chiusa da Android: usava troppo"
        ApplicationExitInfo.REASON_SIGNALED -> "chiusa dal sistema, segnale ${u.stato}"
        ApplicationExitInfo.REASON_EXIT_SELF, ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_USER_STOPPED,
        ApplicationExitInfo.REASON_PERMISSION_CHANGE, ApplicationExitInfo.REASON_DEPENDENCY_DIED -> null
        // dando il permesso degli aggiornamenti Android chiude l'app da solo («REQUEST_INSTALL_PACKAGES changed»): è il cliente, non un guasto
        else -> if (u.detto.contains("REQUEST_INSTALL_PACKAGES")) null
            else "chiusa dal sistema, motivo ${u.motivo}" + u.detto.replace(Regex("[^A-Za-z ]+"), " ").trim().take(24).let { if (it.isEmpty()) "" else ": $it" }
    }

    /** caduta dell'app o chiusa da fuori? Per il pannello due «killed» sono memoria che manca, e metterebbe la modalità leggera: una caduta non lo è */
    fun tipo(motivo: String): String = if (motivo.contains("(crash)")) "crash" else "killed"

    /** la riga per il pannello (al massimo 120 caratteri): prima il motivo, che non si deve mai tagliare */
    fun testo(v: Vita, motivo: String): String = listOf(motivo,
        "memoria libera: " + (if (v.libera >= 0) "${v.libera} MB" else "?") + (if (v.totale > 0) " su ${v.totale}" else "") + (if (v.riserva) " (sistema in riserva)" else ""),
        if (v.k.isNotEmpty()) "guardava da ${v.minuti} min" else "nei menu").filter { it.isNotEmpty() }.joinToString(" · ").take(120)

    /** errore non gestito: tipo e punto del codice, senza il testo */
    fun errore(e: Throwable): String {
        var c: Throwable = e
        var n = 0
        while (c.cause != null && n++ < 5) c = c.cause!!
        val top = c.stackTrace.firstOrNull { it.className.startsWith("com.kairos") } ?: c.stackTrace.firstOrNull()
        return ("errore interno · ${c.javaClass.simpleName.ifEmpty { "Errore" }}" + (top?.let { " @ ${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" } ?: "")).take(120)
    }

    private fun riga(t: Long, problem: String, err: String, k: String, titolo: String): JSONObject = JSONObject().put("t", t).put("problem", problem)
        .put("action", "app chiusa").put("outcome", "chiuso").put("err", err).put("title", titolo.take(80)).put("k", k)

    /* ---------------- sul dispositivo ---------------- */
    private lateinit var p: SharedPreferences
    @Volatile private var pronta = false
    @Volatile private var davanti = false
    /** in diretta il nome è quello del canale (il titolo è il programma, e cambia mentre si guarda); per film e serie il titolo */
    private fun nome(w: Pulse.Watch?): String = w?.ch?.ifEmpty { null } ?: w?.title ?: ""
    private var vista = "" // che cosa si guarda e da quando
    private var vistaDa = 0L

    private fun boot(c: Context): Int = try { if (Build.VERSION.SDK_INT >= 24) Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, -1) else -1 } catch (_: Throwable) { -1 }
    private fun bootAt(): Long = System.currentTimeMillis() - SystemClock.elapsedRealtime()

    /** all'avvio, prima di tutto il resto: com'è finita l'ultima volta? */
    fun start(c: Context) {
        try {
            p = c.getSharedPreferences("chiusura", Context.MODE_PRIVATE)
            pronta = true
            if (p.getBoolean("viva", false)) {
                val v = Vita(p.getLong("t", 0L), p.getInt("pid", 0), p.getBoolean("davanti", false), p.getBoolean("acceso", false), p.getInt("boot", -1), p.getLong("bootAt", 0L),
                    p.getInt("ver", 0), p.getLong("libera", -1L), p.getLong("totale", 0L), p.getBoolean("riserva", false), p.getString("k", "") ?: "", p.getString("titolo", "") ?: "", p.getLong("minuti", 0L))
                if (strana(v, boot(c), bootAt(), BuildConfig.VERSION_CODE)) {
                    val u = if (Build.VERSION.SDK_INT >= 30) sua(v, uscite(c)) else null
                    motivo(u)?.let { segna(riga(u?.t ?: v.t, tipo(it), testo(v, it), v.k, v.titolo)) }
                }
                p.edit().putBoolean("viva", false).commit()
            }
        } catch (_: Throwable) {}
        val prima = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, e ->
            try {
                val w = Pulse.watching
                segna(riga(System.currentTimeMillis(), "crash", errore(e), w?.state ?: "", nome(w)))
                voluta()
            } catch (_: Throwable) {}
            prima?.uncaughtException(th, e)
        }
    }

    @androidx.annotation.RequiresApi(30)
    private fun uscite(c: Context): List<Uscita> = try {
        (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getHistoricalProcessExitReasons(c.packageName, 0, 10).map { Uscita(it.reason, it.status, it.timestamp, it.pid, it.description ?: "") }
    } catch (_: Throwable) { emptyList() }

    private val giro = object : Runnable {
        override fun run() { if (!davanti) return; vivo(); App.main.postDelayed(this, OGNI_MS) }
    }

    /** l'app è davanti, o non più: si scrive subito, una chiusura un attimo dopo non deve sembrare «in uso» */
    fun davanti(si: Boolean) {
        davanti = si
        App.main.removeCallbacks(giro)
        if (si) giro.run() else vivo()
    }

    private fun vivo() {
        if (!pronta) return
        try {
            val c = App.I
            val w = Pulse.watching
            val chiave = if (w == null) "" else "${w.state}|${w.chId}|${nome(w)}"
            if (chiave != vista) { vista = chiave; vistaDa = SystemClock.elapsedRealtime() }
            val m = ActivityManager.MemoryInfo()
            (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(m)
            val acceso = try { (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive } catch (_: Throwable) { true }
            p.edit().putBoolean("viva", true).putLong("t", System.currentTimeMillis()).putInt("pid", android.os.Process.myPid()).putBoolean("davanti", davanti).putBoolean("acceso", acceso)
                .putInt("boot", boot(c)).putLong("bootAt", bootAt()).putInt("ver", BuildConfig.VERSION_CODE).putLong("libera", m.availMem shr 20).putLong("totale", m.totalMem shr 20)
                .putBoolean("riserva", m.lowMemory || App.memTight).putString("k", w?.state ?: "").putString("titolo", nome(w))
                .putLong("minuti", if (w == null) 0L else (SystemClock.elapsedRealtime() - vistaDa) / 60_000L).apply()
        } catch (_: Throwable) {}
    }

    /** chiusura decisa dall'app o dal pannello, o già raccontata: al prossimo avvio niente da scrivere */
    fun voluta() {
        davanti = false
        if (pronta) try { p.edit().putBoolean("viva", false).commit() } catch (_: Throwable) {}
    }

    @Synchronized private fun segna(o: JSONObject) {
        val a = JSONArray(p.getString("righe", "[]") ?: "[]")
        a.put(o)
        while (a.length() > MAX) a.remove(0)
        p.edit().putString("righe", a.toString()).commit() // subito sul disco: il processo sta per finire
    }

    @Synchronized private fun righe(): String = p.getString("righe", "[]") ?: "[]"
    /** via le prime [n], già consegnate: intanto può esserne arrivata un'altra */
    @Synchronized private fun tolte(n: Int) {
        val a = JSONArray(righe())
        for (i in 0 until n) if (a.length() > 0) a.remove(0)
        p.edit().putString("righe", a.toString()).commit()
    }

    private val invio = java.util.concurrent.atomic.AtomicBoolean(false)
    /** le righe rimaste, mandate quando il pannello risponde; si tolgono solo se le ha prese (se arrivano due volte, il pannello ne tiene una).
     *  Mentre si aspetta la rete niente lucchetto: chi scrive un errore che sta chiudendo l'app non deve restare fermo */
    fun manda() {
        if (!pronta || !invio.compareAndSet(false, true)) return
        try {
            val a = JSONArray(righe())
            if (a.length() == 0) return
            val ora = System.currentTimeMillis()
            val b = JSONArray()
            for (i in 0 until a.length()) a.optJSONObject(i)?.takeIf { ora - it.optLong("t") in 0 until DAY_MS }?.let { b.put(it.put("dev", Line.device())) }
            if (Panel.errorsOk(b)) tolte(a.length())
        } finally { invio.set(false) }
    }
}
