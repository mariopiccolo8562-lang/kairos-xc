package com.kairos.xc

/**
 * Liste a pezzi (canali, film, serie): cosa fare quando un pezzo non arriva (14 dicembre 2026). Senza Android, provato in
 * PartPlanTest; lo usa [Sync].
 * - un pezzo mancato non ferma gli altri; due errori di fila sullo stesso server sì (è il server che non risponde);
 * - alla fine i pezzi mancati o saltati si richiedono una volta sola, solo se quel server ha mandato almeno un pezzo:
 *   se non ha mandato niente si aspetta il giro dopo, come prima.
 */
class PartPlan {
    companion object { const val PAUSE_MS = 8_000L; const val MAX_ROW = 2 }
    private val row = HashMap<String, Int>()
    private val good = HashSet<String>()
    private val todo = LinkedHashMap<Pair<Int, String>, String>()
    private var last = ""

    fun skip(pl: String): Boolean { last = pl; return (row[pl] ?: 0) >= MAX_ROW }
    fun ok(pl: String) { row[pl] = 0; good.add(pl) }
    /** [again] = il pezzo si può richiedere (le M3U no: sono un file solo, già riprovato) */
    fun failed(pl: String, i: Int, part: String, again: Boolean) { row[pl] = (row[pl] ?: 0) + 1; if (again) todo[i to part] = pl }
    /** saltato perché il server non rispondeva */
    fun missed(i: Int, part: String) { todo[i to part] = last }
    fun retry(): List<Pair<Int, String>> = todo.filterValues { it in good }.keys.toList().also { todo.clear() }
}
