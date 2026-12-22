package com.kairos.xc

import org.json.JSONObject

/**
 * 4.1.26 «Immagine ferma: rimedi veri» ([Fermo]): la memoria. Il rimedio che su un canale ha rimesso in moto l'immagine (lettura semplice
 * o speciale del TS, decodifica software, il formato che va) si ricorda su questa TV per [KEEP_MS]: riaprendo quel canale si parte già da
 * lì, senza rivedere l'immagine ferma. Un rimedio ancora in uso non scade ([touch]). Passati quei giorni senza guardare il canale, lo si
 * riprova com'è di serie; se si ferma ancora si impara di nuovo. VLC non si ricorda. Al massimo [MAX] canali, i più recenti.
 * Chiave = canale (la «k» della voce dell'elenco, come [UhdMemo]). Logica pura in [get], [mark], [drop] e [stale] (FermoTest).
 */
object FermoMemo {
    const val KEEP_MS = 14 * 24 * 3_600_000L
    const val MAX = 150
    /** un rimedio in uso si segna di nuovo al massimo una volta al giorno (niente scritture sul disco a ogni canale) */
    const val TOUCH_MS = 24 * 3_600_000L
    val STEPS = setOf(Fermo.TS_PLAIN, Fermo.TS_SPECIAL, Fermo.SOFT, Fermo.FMT_HLS, Fermo.FMT_TS)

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

    /** il rimedio [step] di [key] è in uso e va ancora: è ora di segnarlo di nuovo? (c'è, è lo stesso, ed è stato segnato più di [TOUCH_MS] fa) */
    fun stale(saved: Map<String, Pair<String, Long>>, key: String, step: String, now: Long): Boolean {
        val v = saved[key] ?: return false
        return v.first == step && now - v.second >= TOUCH_MS
    }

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
    /** il rimedio ricordato è stato usato e l'immagine va: non deve scadere mentre serve */
    fun touch(key: String, step: String) {
        if (key.isEmpty() || step !in STEPS) return
        val m = load(); val now = System.currentTimeMillis()
        if (stale(m, key, step, now)) save(mark(m, key, step, now))
    }
}
