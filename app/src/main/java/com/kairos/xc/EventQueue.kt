package com.kairos.xc

/**
 * Coda rotante degli eventi per il pannello (6 dicembre 2026), senza Android: provata in EventQueueTest.
 *
 * Prima il lettore teneva al massimo 20 eventi per schermata e li mandava solo alla chiusura: in una serata lunga il titolare
 * non vedeva niente finché il cliente non usciva, e dal 21º evento in poi si perdeva tutto. Qui la coda tiene gli ULTIMI
 * [cap] eventi (i più vecchi escono) e si svuota a pacchetti di [BATCH]: il pannello salva al massimo 20 voci per invio
 * (worker: items.slice(0, 20)), un pacchetto più grande perderebbe il resto.
 */
class EventQueue<T>(val cap: Int = 60) {
    companion object { const val BATCH = 20 }
    private val q = ArrayDeque<T>()
    /** eventi usciti dalla coda perché troppo vecchi (diagnostica) */
    var dropped = 0
        private set

    @Synchronized fun add(e: T) {
        q.addLast(e)
        while (q.size > cap) { q.removeFirst(); dropped++ }
    }

    @Synchronized fun size(): Int = q.size

    /** toglie e restituisce al massimo [max] eventi, i più vecchi per primi */
    @Synchronized fun drain(max: Int = BATCH): List<T> {
        val n = minOf(max, q.size)
        val out = ArrayList<T>(n)
        repeat(n) { out.add(q.removeFirst()) }
        return out
    }

    /** rimette in testa gli eventi che non sono partiti (invio fallito): si riprova al prossimo giro */
    @Synchronized fun putBack(items: List<T>) {
        for (e in items.asReversed()) q.addFirst(e)
        while (q.size > cap) { q.removeLast(); dropped++ }
    }

    @Synchronized fun clear() { q.clear() }
}
