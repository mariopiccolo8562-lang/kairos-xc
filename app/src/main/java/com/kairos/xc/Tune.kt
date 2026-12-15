package com.kairos.xc

import org.json.JSONObject

/**
 * «✨ Migliora la visione» (15 dicembre 2026, il titolare: «un pulsante al cliente dentro l'app che attiva le migliori
 * impostazioni per lui, tenendo conto della rete, della RAM, di tutto», «il pulsante migliora la visione e ritorna come prima
 * si può mettere alla pagina home?», «fallo sempre di prova per me»).
 * Riquadro in Home, solo se il pannello accende la voce «h.tune» (spenta di serie). Al tocco: misura la rete (lo stesso speed
 * test del comando «speed», circa 20 s), legge la classe della TV (memoria) e le fermate degli ultimi 7 giorni, poi sceglie
 * scorta, tolleranza ai cali, tetto della qualità e modalità leggera. Le scelte sono quelle del CLIENTE (Impostazioni): quello che
 * il pannello impone vince sempre, come per ogni altra scelta del cliente. «↩ Come prima» rimette i valori di prima.
 * Le regole sono pure ([plan]) e provate in TuneTest.
 */
object Tune {
    /** voci che il pulsante può cambiare (scelte del cliente) */
    val KEYS = listOf("p.start", "p.solid", "p.quality")
    private const val LITE = "liteMode"
    private const val WEEK = 7L * 24 * 3600_000

    class Plan(val set: Map<String, String>, val lite: String?, val why: String)

    /**
     * [dl] Mbit/s in download (≤ 0 = non misurato), [jitter] ms, [dev] classe della TV (D debole, N normale, O ottima),
     * [stalls] fermate negli ultimi 7 giorni
     */
    fun plan(dl: Double, jitter: Double, dev: String, stalls: Int): Plan {
        val unstable = jitter > 30 || stalls >= 5
        return when {
            dev == "D" -> Plan(mapOf("p.start" to "5", "p.solid" to "on", "p.quality" to "720"), "on",
                "TV con poca memoria: modalità leggera, qualità fino a 720p e 5 secondi di scorta")
            dl in 0.1..5.0 -> Plan(mapOf("p.start" to "8", "p.solid" to "on", "p.quality" to "720"), null,
                "Connessione lenta: qualità fino a 720p e 8 secondi di scorta")
            dl in 0.1..12.0 || unstable -> Plan(mapOf("p.start" to if (stalls >= 10) "8" else "6", "p.solid" to "on", "p.quality" to "auto"), null,
                "Connessione con qualche calo: ${if (stalls >= 10) 8 else 6} secondi di scorta e riaggancio automatico ai cali")
            else -> Plan(mapOf("p.start" to "3", "p.solid" to "on", "p.quality" to "auto"), null,
                "Connessione buona: partenza veloce (3 secondi) e riaggancio automatico ai cali")
        }
    }

    /* ---------------- fermate degli ultimi 7 giorni (solo numeri e ore, sul dispositivo) ---------------- */
    fun stallNote(now: Long = System.currentTimeMillis()) {
        val keep = stallTimes().filter { now - it in 0..WEEK }.takeLast(199) + now
        Store.tuneStalls = keep.joinToString(",")
    }
    fun stalls(now: Long = System.currentTimeMillis()): Int = stallTimes().count { now - it in 0..WEEK }
    private fun stallTimes(): List<Long> = Store.tuneStalls.split(',').mapNotNull { it.trim().toLongOrNull() }

    /* ---------------- applica / come prima ---------------- */
    val applied: Boolean get() = Store.tunePrev.isNotEmpty()

    fun apply(p: Plan) {
        if (!applied) {
            val prev = JSONObject()
            for (k in KEYS) prev.put(k, Store.playerOption(k, ""))
            prev.put(LITE, Store.liteRaw())
            Store.tunePrev = prev.toString()
        }
        for ((k, v) in p.set) Store.setPlayerOption(k, v)
        p.lite?.let { Store.liteMode = it }
    }

    fun undo() {
        val prev = try { JSONObject(Store.tunePrev) } catch (_: Exception) { null } ?: return
        for (k in KEYS) Store.setPlayerOption(k, prev.optString(k, ""))
        if (prev.has(LITE)) Store.liteMode = prev.optString(LITE, "auto").ifEmpty { "auto" }
        Store.tunePrev = ""
    }

    /** il pannello ha acceso il pulsante? (voce «h.tune») */
    fun shown(): Boolean = Remote.flag("h.tune")
}
