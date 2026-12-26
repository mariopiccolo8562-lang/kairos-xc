package com.kairos.xc

import org.json.JSONObject

/**
 * 4.1.26 «Immagine ferma: rimedi veri» ([Fermo]): la memoria. Il rimedio che su un canale ha rimesso in moto l'immagine (lettura semplice
 * o speciale del TS, decodifica software, il formato che va) si ricorda su questa TV per [KEEP_MS]: riaprendo quel canale si parte già da
 * lì, senza rivedere l'immagine ferma. Un rimedio ancora in uso non scade ([touch]). Passati quei giorni senza guardare il canale, lo si
 * riprova com'è di serie; se si ferma ancora si impara di nuovo. VLC non si ricorda. Al massimo [MAX] canali, i più recenti.
 * Chiave = canale (la «k» della voce dell'elenco, come [UhdMemo]). Logica pura in [get], [mark], [drop] e [stale] (FermoTest).
 *
 * 4.1.27: accanto ai rimedi ci sono gli appunti ([noted], [write], [useless], [sure]), uno per canale e ognuno con la sua scadenza:
 *  - «no-hls», «no-ts»: quell'altro formato è stato provato e lì non serve ([NO_MS]); «busy-hls», «busy-ts»: la linea era occupata, il
 *    collegamento è caduto o non è partito in tempo, che non è una prova ([BUSY_MS]): si scrive solo quando il canale va con quello di
 *    partenza. Finché l'appunto vale il canale non cambia formato dopo 4 secondi; con «no-» l'altro formato è anche l'ultimo dei rimedi;
 *  - «once-hls», «once-ts»: il canale non partiva e con quel formato è andato, ma una volta sola. Può essere stato un attimo del server: il
 *    rimedio si ricorda solo se succede di nuovo, almeno [GAP_MS] dopo;
 *  - «bad-hls», «bad-ts»: il formato ricordato ha dato un guaio e il canale è andato con quello di partenza. Se succede di nuovo, almeno
 *    [GAP_MS] dopo, il ricordo si toglie ([doubt]).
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

    /* ---- 4.1.27: gli appunti ---- */
    const val NO_MS = 3 * 24 * 3_600_000L
    const val BUSY_MS = 24 * 3_600_000L
    /** due guai più vicini di così sono lo stesso guaio */
    const val GAP_MS = 10 * 60_000L
    /** quanto vale un appunto; 0 = nome che non c'è (più) */
    fun life(note: String): Long = when (note) { "no-hls", "no-ts", "bad-hls", "bad-ts" -> NO_MS; "busy-hls", "busy-ts" -> BUSY_MS; "once-hls", "once-ts" -> KEEP_MS; else -> 0L }

    fun noted(notes: Map<String, Pair<String, Long>>, key: String, now: Long): String? {
        val v = notes[key] ?: return null
        return if (key.isNotEmpty() && now - v.second in 0 until life(v.first)) v.first else null
    }
    /** nuova mappa con l'appunto [note] scritto adesso per [key], senza quelli scaduti, al massimo [MAX] */
    fun write(notes: Map<String, Pair<String, Long>>, key: String, note: String, now: Long): Map<String, Pair<String, Long>> {
        if (key.isEmpty() || life(note) == 0L) return notes
        return (notes.filter { it.key != key && now - it.value.second in 0 until life(it.value.first) } + (key to (note to now)))
            .entries.sortedByDescending { it.value.second }.take(MAX).associate { it.key to it.value }
    }
    /** l'appunto [note] dice che qui l'altro formato (HLS se [hls]) non serve? */
    fun useless(note: String?, hls: Boolean): Boolean = note == Fermo.note(hls, proven = true)
    /** e allora, o anche solo se l'ultima prova non è riuscita, niente cambio dopo 4 secondi */
    fun calm(note: String?, hls: Boolean): Boolean = useless(note, hls) || note == Fermo.note(hls, proven = false)
    private fun named(kind: String, step: String): String = when (step) { Fermo.FMT_HLS -> "$kind-hls"; Fermo.FMT_TS -> "$kind-ts"; else -> "" }
    /** l'appunto [n] c'era già su questo canale, e non da pochi minuti: adesso è una conferma */
    private fun again(notes: Map<String, Pair<String, Long>>, key: String, n: String, now: Long): Boolean =
        n.isNotEmpty() && noted(notes, key, now) == n && now - notes.getValue(key).second >= GAP_MS
    /** il formato [step] aveva già fatto partire questo canale un'altra volta */
    fun sure(notes: Map<String, Pair<String, Long>>, key: String, step: String, now: Long): Boolean = again(notes, key, named("once", step), now)
    /** il formato ricordato [step] aveva già dato un guaio un'altra volta: il ricordo non è più vero */
    fun wrong(notes: Map<String, Pair<String, Long>>, key: String, step: String, now: Long): Boolean = again(notes, key, named("bad", step), now)

    /* ---- sul disco ([Store.fermoMemo]: JSON { chiave: "rimedio|quando" }; gli appunti in [Store.fermoNotes], fatti uguali) ---- */
    private fun load(): Map<String, Pair<String, Long>> = read(Store.fermoMemo)
    private fun read(json: String): Map<String, Pair<String, Long>> = try {
        val o = JSONObject(json)
        val m = HashMap<String, Pair<String, Long>>()
        for (k in o.keys()) { val v = o.optString(k); val i = v.lastIndexOf('|'); if (i > 0) m[k] = v.substring(0, i) to (v.substring(i + 1).toLongOrNull() ?: 0L) }
        m
    } catch (_: Exception) { emptyMap() }

    private fun json(m: Map<String, Pair<String, Long>>): String { val o = JSONObject(); for ((k, v) in m) o.put(k, v.first + "|" + v.second); return o.toString() }
    private fun save(m: Map<String, Pair<String, Long>>) { try { Store.fermoMemo = json(m) } catch (_: Exception) {} }
    private fun saveNotes(m: Map<String, Pair<String, Long>>) { try { Store.fermoNotes = json(m) } catch (_: Exception) {} }

    fun of(key: String): String? = if (key.isEmpty()) null else get(load(), key, System.currentTimeMillis())
    /** il rimedio [step] funziona su [key]: si ricorda. Se è un formato l'appunto del canale non serve più */
    fun remember(key: String, step: String) {
        if (key.isEmpty() || step !in STEPS) return
        save(mark(load(), key, step, System.currentTimeMillis()))
        if (Fermo.base(step) == Fermo.FMT) { val n = read(Store.fermoNotes); if (n.containsKey(key)) saveNotes(drop(n, key)) }
    }
    /** il rimedio di [key] non è più vero: via, e con lui gli appunti «una volta ha funzionato» e «una volta non è andato» */
    fun forget(key: String) {
        if (key.isEmpty()) return
        val m = load(); if (m.containsKey(key)) save(drop(m, key))
        val n = read(Store.fermoNotes); if (n[key]?.first?.let { it.startsWith("once-") || it.startsWith("bad-") } == true) saveNotes(drop(n, key))
    }
    /** l'altro formato qui non è servito ([Fermo.note]) */
    fun note(key: String, note: String) { if (key.isEmpty() || life(note) == 0L) return; saveNotes(write(read(Store.fermoNotes), key, note, System.currentTimeMillis())) }
    /** l'appunto di [key] che vale adesso ([useless], [calm]) */
    fun notedNow(key: String): String? = if (key.isEmpty()) null else noted(read(Store.fermoNotes), key, System.currentTimeMillis())
    /** il formato ricordato [step] ha dato un guaio e senza il canale va. true = era già successo, il ricordo si può togliere; se no si scrive
     *  l'appunto (quello di pochi minuti fa resta com'è, come in [confirmed]) */
    fun doubt(key: String, step: String): Boolean {
        val n = named("bad", step)
        if (key.isEmpty() || n.isEmpty()) return false
        val now = System.currentTimeMillis(); val notes = read(Store.fermoNotes)
        if (wrong(notes, key, step, now)) return true
        if (noted(notes, key, now) != n) saveNotes(write(notes, key, n, now))
        return false
    }
    /**
     * Il canale non partiva e con il formato [step] va. true = si può ricordare (lo si ricordava già, oppure è la seconda volta). Altrimenti si
     * scrive l'appunto e si aspetta una conferma; quello di pochi minuti fa resta com'è, se no la conferma non arriverebbe mai
     */
    fun confirmed(key: String, step: String): Boolean {
        val n = named("once", step)
        if (key.isEmpty() || n.isEmpty()) return false
        val now = System.currentTimeMillis()
        if (get(load(), key, now) == step) return true
        val notes = read(Store.fermoNotes)
        if (sure(notes, key, step, now)) return true
        if (noted(notes, key, now) != n) saveNotes(write(notes, key, n, now))
        return false
    }
    /** il rimedio ricordato è stato usato e l'immagine va: non deve scadere mentre serve */
    fun touch(key: String, step: String) {
        if (key.isEmpty() || step !in STEPS) return
        val m = load(); val now = System.currentTimeMillis()
        if (stale(m, key, step, now)) save(mark(m, key, step, now))
    }
}
