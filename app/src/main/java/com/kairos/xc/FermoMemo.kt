package com.kairos.xc

import org.json.JSONObject

/**
 * 4.1.26 «Immagine ferma: rimedi veri» ([Fermo]): la memoria. Il rimedio che su un canale ha rimesso in moto l'immagine (lettura semplice
 * o speciale del TS, decodifica software, l'altro formato) si ricorda su questa TV per [KEEP_MS]: riaprendo quel canale si parte già da
 * lì, senza rivedere l'immagine ferma. Passati quei giorni il canale si riprova com'è di serie; se si ferma ancora si impara di nuovo.
 * VLC non si ricorda. Al massimo [MAX] canali, i più recenti. Chiave = canale (la «k» della voce dell'elenco, come [UhdMemo]).
 * In più, per tutta la TV: i canali guariti da una lettura negli ultimi sette giorni e la lettura imparata ([devPlain]).
 * Logica pura in [get], [mark] e [drop] (FermoTest).
 */
object FermoMemo {
    const val KEEP_MS = 14 * 24 * 3_600_000L
    const val MAX = 150
    val STEPS = setOf(Fermo.TS_PLAIN, Fermo.TS_SPECIAL, Fermo.SOFT, Fermo.FMT)

    /** rimedio ricordato per [key], null se non c'è o è scaduto. [saved]: canale → (rimedio, quando) */
    fun get(saved: Map<String, Pair<String, Long>>, key: String, now: Long): String? {
        val v = saved[key] ?: return null
        return if (key.isNotEmpty() && v.first in STEPS && now - v.second in 0 until KEEP_MS) v.first else null
    }

    /** nuova mappa con [step] segnato adesso per [key], senza le voci scadute, al massimo [MAX] */
    fun mark(saved: Map<String, Pair<String, Long>>, key: String, step: String, now: Long): Map<String, Pair<String, Long>> {
        if (key.isEmpty() || step !in STEPS) return saved
        return (saved.filter { it.key != key && now - it.value.second in 0 until KEEP_MS } + (key to (step to now)))
            .entries.sortedByDescending { it.value.second }.take(MAX).associate { it.key to it.value }
    }

    fun drop(saved: Map<String, Pair<String, Long>>, key: String): Map<String, Pair<String, Long>> = saved.filter { it.key != key }

    /* ---- sul disco ([Store.fermoMemo]: JSON { chiave: "rimedio|quando" }) ---- */
    private fun load(): Map<String, Pair<String, Long>> = try {
        val o = JSONObject(Store.fermoMemo)
        val m = HashMap<String, Pair<String, Long>>()
        for (k in o.keys()) { val v = o.optString(k); val i = v.lastIndexOf('|'); if (i > 0) m[k] = v.substring(0, i) to (v.substring(i + 1).toLongOrNull() ?: 0L) }
        m
    } catch (_: Exception) { emptyMap() }

    private fun save(m: Map<String, Pair<String, Long>>) {
        try { val o = JSONObject(); for ((k, v) in m) o.put(k, v.first + "|" + v.second); Store.fermoMemo = o.toString() } catch (_: Exception) {}
    }

    fun of(key: String): String? = if (key.isEmpty()) null else get(load(), key, System.currentTimeMillis())
    fun remember(key: String, step: String) { if (key.isEmpty() || step !in STEPS) return; save(mark(load(), key, step, System.currentTimeMillis())) }
    fun forget(key: String) { if (key.isEmpty()) return; val m = load(); if (m.containsKey(key)) save(drop(m, key)) }

    /* ---- la TV ([Store.fermoDev]: JSON { "on": 0/1, "p": { canale: quando }, "s": { canale: quando } }) ---- */
    @Volatile private var dev: Boolean? = null

    /** questa TV ha imparato che il TS si legge meglio con la lettura semplice */
    fun devPlain(): Boolean = dev ?: (try { JSONObject(Store.fermoDev).optInt("on", 0) == 1 } catch (_: Exception) { false }).also { dev = it }

    private fun times(o: JSONObject?): Map<String, Long> {
        val m = HashMap<String, Long>()
        if (o != null) for (k in o.keys()) m[k] = o.optLong(k)
        return m
    }

    /**
     * Il canale [key] è guarito passando alla lettura semplice ([plain]) o tornando alla speciale. Torna true se con questo la TV ha appena
     * cambiato lettura per tutti i canali: semplice dopo [Fermo.DEV_N] canali diversi guariti dalla semplice in sette giorni; di nuovo
     * quella di serie se, con la semplice imparata, altrettanti canali sono guariti solo tornando alla speciale.
     */
    @Synchronized fun devNote(key: String, plain: Boolean): Boolean {
        if (key.isEmpty()) return false
        return try {
            val now = System.currentTimeMillis()
            val o = try { JSONObject(Store.fermoDev) } catch (_: Exception) { JSONObject() }
            val on = o.optInt("on", 0) == 1
            // conta solo quello che può far cambiare idea: con la lettura di serie i canali guariti dalla semplice, con la semplice gli altri
            if (plain == on) return false
            val name = if (plain) "p" else "s"
            val seen = Fermo.note(times(o.optJSONObject(name)), key, now)
            val flip = Fermo.enough(seen, now)
            val out = JSONObject().put("on", if (flip) (if (plain) 1 else 0) else (if (on) 1 else 0))
            if (!flip) out.put(name, JSONObject(seen)) // se la TV ha cambiato lettura si riparte da zero
            Store.fermoDev = out.toString()
            if (flip) dev = plain
            flip
        } catch (_: Exception) { false }
    }
}
