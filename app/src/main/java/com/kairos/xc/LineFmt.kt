package com.kairos.xc

/**
 * Formato della diretta per LINEA, ricordato per 7 giorni anche a app chiusa (7 dicembre 2026). Il titolare: «si blocca e dopo
 * una trentina di secondi cerca un altro formato e funziona». FmtPref ricorda il formato buono solo per quel canale, 30 minuti e
 * finché l'app resta aperta: ogni canale nuovo ripartiva dal formato che sulla linea non va, e con la «Modalità semplice» il
 * blocco passava da due riaperture dello stesso indirizzo prima del formato alternativo (circa 30 s).
 *
 * Ora per ogni linea (playlist) si contano le volte che un formato è andato bene (30 s di visione senza blocchi, come FmtPref)
 * e quelle che non è andato. Un formato è «quello della linea» se è andato bene almeno [MIN_WINS] volte e più di quante volte è
 * fallito, e l'altro è fallito almeno una volta. Le voci più vecchie di [KEEP_MS] si dimenticano. Niente Android: LineFmtTest.
 * Salvato come testo (Store.lineFmt): «linea\u0001formato\u0001vinte\u0001perse\u0001quando» una per riga.
 */
object LineFmt {
    const val KEEP_MS = 7 * 86_400_000L
    const val MIN_WINS = 2
    private const val MAX_LINES = 50

    private class Rec(val wins: IntArray = IntArray(2), val fails: IntArray = IntArray(2), var t: Long = 0L)
    private val m = LinkedHashMap<String, Rec>()
    @Volatile private var loaded = false
    /** dove salvare e da dove leggere (Store.lineFmt nell'app; nelle prove resta in memoria) */
    @Volatile var io: Pair<() -> String, (String) -> Unit>? = null

    @Synchronized private fun load() {
        if (loaded) return
        loaded = true
        val txt = try { io?.first?.invoke().orEmpty() } catch (_: Exception) { "" }
        for (line in txt.split('\n')) {
            val f = line.split('\u0001')
            if (f.size != 6 || f[0].isEmpty()) continue
            val r = Rec(); try {
                r.wins[0] = f[1].toInt(); r.wins[1] = f[2].toInt(); r.fails[0] = f[3].toInt(); r.fails[1] = f[4].toInt(); r.t = f[5].toLong()
            } catch (_: Exception) { continue }
            m[f[0]] = r
        }
    }

    @Synchronized private fun save() {
        val txt = m.entries.joinToString("\n") { (k, r) -> listOf(k, r.wins[0], r.wins[1], r.fails[0], r.fails[1], r.t).joinToString("\u0001") }
        try { io?.second?.invoke(txt) } catch (_: Exception) {}
    }

    @Synchronized private fun trim(now: Long) {
        m.entries.removeAll { now - it.value.t > KEEP_MS || it.value.t > now + 86_400_000L }
        while (m.size > MAX_LINES) m.remove(m.keys.first())
    }

    private fun rec(line: String, now: Long): Rec { val r = m.remove(line) ?: Rec(); r.t = now; m[line] = r; return r }

    /** il formato [idx] (0 = TS, 1 = HLS) è andato bene sulla linea [line] */
    @Synchronized fun good(line: String, idx: Int, now: Long) {
        if (line.isEmpty() || idx !in 0..1) return
        load(); val r = rec(line, now); r.wins[idx] = (r.wins[idx] + 1).coerceAtMost(1000); trim(now); save()
    }

    /** il formato [idx] non è andato sulla linea [line] (blocco o canale che non parte) */
    @Synchronized fun bad(line: String, idx: Int, now: Long) {
        if (line.isEmpty() || idx !in 0..1) return
        load(); val r = rec(line, now); r.fails[idx] = (r.fails[idx] + 1).coerceAtMost(1000); trim(now); save()
    }

    /** il formato che sulla linea [line] funziona, oppure null se non c'è ancora una differenza chiara */
    @Synchronized fun preferred(line: String, now: Long): Int? {
        if (line.isEmpty()) return null
        load(); trim(now)
        val r = m[line] ?: return null
        for (i in 0..1) {
            val o = 1 - i
            if (r.wins[i] >= MIN_WINS && r.wins[i] > r.fails[i] && r.fails[o] >= 1 && r.fails[o] >= r.wins[o]) return i
        }
        return null
    }

    @Synchronized fun clear() { m.clear(); loaded = true; save() }
}
