package com.kairos.xc

import org.json.JSONObject

/**
 * 4.0.9 «UHD che si congela → FHD, e resta FHD» (17 dicembre 2026). Sulla TV del titolare CANALE 5 UHD dava «Immagine ferma» 9 volte
 * in un'ora: il video gira ma l'immagine si congela, i rimedi di sempre rimettevano il 4K e dopo pochi minuti si fermava di nuovo.
 * Il titolare: «Sì, preparala» («immagine ferma su UHD → FHD, e resta FHD per quel canale»).
 * - Immagine ferma, avvio lento o blocco su una versione UHD: si passa al FHD dello stesso canale (VariantPick.firstTry) e il canale
 *   si ricorda per [KEEP_MS] su questa TV: riaperto in quel tempo parte direttamente dal FHD, senza riprovare il 4K.
 * Chiave = canale (la «k» della versione di partenza, uguale per la stessa voce dell'elenco). Logica pura in [avoid] (UhdMemoTest).
 */
object UhdMemo {
    const val KEEP_MS = 12 * 3_600_000L
    private const val MAX = 60

    fun avoid(saved: Map<String, Long>, key: String, now: Long): Boolean {
        val t = saved[key] ?: return false
        return key.isNotEmpty() && now - t in 0 until KEEP_MS
    }

    /** nuova mappa con [key] segnato adesso, senza le voci scadute, al massimo [MAX] */
    fun mark(saved: Map<String, Long>, key: String, now: Long): Map<String, Long> =
        (saved.filter { now - it.value in 0 until KEEP_MS } + (key to now)).entries.sortedByDescending { it.value }.take(MAX).associate { it.key to it.value }

    fun load(): Map<String, Long> = try { val o = JSONObject(Store.uhdMemo); o.keys().asSequence().associateWith { o.optLong(it) } } catch (_: Exception) { emptyMap() }
    fun isAvoided(key: String): Boolean = avoid(load(), key, System.currentTimeMillis())
    fun remember(key: String) { if (key.isEmpty()) return; Store.uhdMemo = JSONObject(mark(load(), key, System.currentTimeMillis())).toString() }
}
