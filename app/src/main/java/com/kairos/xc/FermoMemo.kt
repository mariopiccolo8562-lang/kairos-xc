package com.kairos.xc

import org.json.JSONObject

/**
 * «Immagine ferma» ([Fermo]): gli appunti sul disco, uno per canale. Dal 26 dicembre 2026 (4.1.27; il titolare: «Togli la memoria») non si
 * ricorda più quale rimedio è servito: ogni canale si apre sempre dall'indirizzo normale. Resta scritto solo che cosa NON serve:
 *  - «no-hls», «no-ts»: su quel canale l'altro formato è stato provato e non va ([NO_MS]); non si cambia più dopo pochi secondi, e nella scala
 *    dei rimedi è l'ultimo;
 *  - «busy-hls», «busy-ts»: non si sa ([BUSY_MS]): alla domanda «c'è l'HLS?» il server ha detto «non si sa» o un no che può passare
 *    da solo, oppure la domanda ha fatto cadere il TS, oppure (passo 5) a 4 secondi dal cambio l'HLS non si muoveva ancora e il cliente è
 *    andato via prima di saperne di più; e, per il TS come altro formato, provato ma la linea era occupata o non è partito in tempo, che
 *    non è una prova;
 *  - «deny-hls» (passo 3): alla domanda il server ha detto di no, e il no è sicuro ([Fermo.sure]: l'HLS non esiste). Vale un giorno e
 *    per il lettore è come «busy-hls»; in più dice a [Visti] che lì i blocchi si contano subito ([denied]);
 *  - «slow-hls» (passo 4): oggi l'HLS messo dall'app qui non ce l'ha fatta: a 7 secondi dal cambio non si muoveva, o l'app lo ha lasciato
 *    senza una prova contro di lui ([Fermo.late], [Fermo.gone]). Vale un giorno e per il lettore è come «busy-hls»; in più (passo 5) dice
 *    a [Visti] che lì i blocchi si contano subito, come con «deny-hls» ([slow]).
 * Fra questi tre, uno che sa di più non si cambia con uno che sa di meno ([Fermo.keep]).
 * Si scrive subito, nel momento in cui lo si sa (prima solo dopo dieci secondi buoni con l'indirizzo di partenza: chi guardava un canale per
 * mezzo minuto rifaceva la stessa prova a ogni apertura). Un caso solo aspetta ancora che il canale vada: quando l'indirizzo di partenza non
 * ha mai mostrato niente e l'altro formato sì ([Fermo.noteNow]). Si toglie se l'altro formato un giorno va dopo che quello di partenza ha
 * avuto i suoi 10 secondi, o se l'HLS messo dopo pochi secondi si muove in tempo ([FermoFmt.prompt]). Al massimo [MAX] canali, i più
 * recenti. Chiave = canale (la «k» della voce dell'elenco, come [UhdMemo]). Logica pura in [noted] e [write] (FermoTest).
 */
object FermoMemo {
    const val MAX = 150
    const val NO_MS = 3 * 24 * 3_600_000L
    const val BUSY_MS = 24 * 3_600_000L
    /** quanto vale un appunto; 0 = nome che non c'è (più) */
    fun life(note: String): Long = when (note) { "no-hls", "no-ts" -> NO_MS; "busy-hls", "busy-ts", Fermo.DENIED, Fermo.SLOW -> BUSY_MS; else -> 0L }

    /** le voci ancora valide. [notes]: canale → (appunto, quando) */
    fun live(notes: Map<String, Pair<String, Long>>, now: Long): Map<String, Pair<String, Long>> = notes.filter { now - it.value.second in 0 until life(it.value.first) }
    fun noted(notes: Map<String, Pair<String, Long>>, key: String, now: Long): String = live(notes, now)[key]?.first ?: ""
    /** nuova mappa con l'appunto [note] scritto adesso per [key], senza quelli scaduti, al massimo [MAX] */
    fun write(notes: Map<String, Pair<String, Long>>, key: String, note: String, now: Long): Map<String, Pair<String, Long>> =
        if (key.isEmpty() || life(note) == 0L) notes
        else (live(notes, now) - key + (key to (note to now))).entries.sortedByDescending { it.value.second }.take(MAX).associate { it.key to it.value }

    /** l'appunto [note] dice che qui l'altro formato (HLS se [hls]) non serve? */
    fun useless(note: String, hls: Boolean): Boolean = note == Fermo.note(hls, proven = true)
    /** e allora, o anche solo se l'ultima prova non è riuscita, niente cambio dopo pochi secondi */
    fun calm(note: String, hls: Boolean): Boolean = useless(note, hls) || note == Fermo.note(hls, proven = false) || denied(note, hls) || slow(note, hls)
    /** 4.1.29 ([Nero]): l'appunto dice che qui l'HLS non andava, o il server aveva detto che non c'è? Su un canale ancora nero si chiede lo stesso, e si
     *  cambia solo con un «c'è» detto adesso. «Non si sa» («busy-hls») non basta: lì non aveva provato nessuno */
    fun doubt(note: String, hls: Boolean): Boolean = useless(note, hls) || denied(note, hls) || slow(note, hls)
    /** (passo 3) alla domanda «c'è l'HLS?» il server ha detto di no ([Fermo.asked]): per il lettore è come «l'ultima prova non è riuscita»
     *  ([calm]); per i blocchi visti vuol dire che lì l'HLS non è una cura in arrivo ([Visti.state]) */
    fun denied(note: String, hls: Boolean): Boolean = hls && note == Fermo.DENIED
    /** (passo 4) oggi l'HLS messo dall'app qui non ce l'ha fatta ([Fermo.SLOW]): per il lettore è come «l'ultima prova non è riuscita»
     *  ([calm]); per i blocchi visti (passo 5) è come il «no» sicuro: lì l'HLS non è una cura in arrivo ([Visti.state]) */
    fun slow(note: String, hls: Boolean): Boolean = hls && note == Fermo.SLOW

    /* ---- sul disco ([Store.fermoNotes]: JSON { chiave: "appunto|quando" }) ---- */
    private fun load(): Map<String, Pair<String, Long>> = try {
        val o = JSONObject(Store.fermoNotes)
        val m = HashMap<String, Pair<String, Long>>()
        for (k in o.keys()) { val v = o.optString(k); val i = v.lastIndexOf('|'); if (i > 0) m[k] = v.substring(0, i) to (v.substring(i + 1).toLongOrNull() ?: 0L) }
        m
    } catch (_: Exception) { emptyMap() }
    private fun save(m: Map<String, Pair<String, Long>>) { try { val o = JSONObject(); for ((k, v) in m) o.put(k, v.first + "|" + v.second); Store.fermoNotes = o.toString() } catch (_: Exception) {} }

    /** l'appunto di [key] che vale adesso, "" = nessuno */
    fun of(key: String): String = if (key.isEmpty()) "" else noted(load(), key, System.currentTimeMillis())
    fun note(key: String, note: String) { if (key.isNotEmpty()) save(write(load(), key, note, System.currentTimeMillis())) }
    fun forget(key: String) { val m = load(); if (key in m) save(m - key) }
    /** una volta sola: via i ricordi della prova 4.1.26 («il canale parte già da lì») e gli appunti di allora che non valgono più */
    fun clean() { if (Store.dropFermoMemo()) save(live(load(), System.currentTimeMillis())) }
}
