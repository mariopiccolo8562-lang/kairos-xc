package com.kairos.xc

/**
 * Formato della diretta (0 = TS, 1 = HLS) per CANALE e con scadenza (6 dicembre 2026). Niente Android: provato in FmtPrefTest.
 *
 * Prima c'era una preferenza per PORTALE, aggiornata a ogni «pronto» e senza scadenza: bastava che un m3u8 arrivasse a «pronto»
 * una volta (anche dopo un «formato alternativo») perché tutti i canali di quel portale partissero in HLS da lì in avanti, e il
 * passo «alt» poteva ripetersi a ogni giro della scala dei rimedi (ping-pong TS ↔ HLS, ogni volta con una connessione nuova).
 *
 * Ora:
 *  - la preferenza si salva solo dopo [SETTLE_MS] di visione senza blocchi, per quel canale, e vale [GOOD_MS];
 *  - un formato che non è andato si segna «già provato» per quel canale per [TRIED_MS]: il passo «alt» non ci torna sopra,
 *    e il canale successivo con lo stesso formato parte dall'altro.
 * Gli istanti sono di un orologio monotono (SystemClock.elapsedRealtime): un valore nel futuro vuol dire orologio ripartito.
 */
object FmtPref {
    const val GOOD_MS = 30 * 60_000L
    const val TRIED_MS = 10 * 60_000L
    /** il formato è «buono» dopo 30 s di visione senza blocchi */
    const val SETTLE_MS = 30_000L
    private const val MAX = 400

    private val good = LinkedHashMap<String, Pair<Int, Long>>() // canale → (formato, quando)
    private val tried = LinkedHashMap<String, Long>() // "canale#formato" → quando

    private fun trim(now: Long) {
        good.entries.removeAll { now - it.value.second > GOOD_MS || it.value.second > now }
        tried.entries.removeAll { now - it.value > TRIED_MS || it.value > now }
        while (good.size > MAX) good.remove(good.keys.first())
        while (tried.size > MAX) tried.remove(tried.keys.first())
    }

    /** il formato [idx] del canale [key] va bene (visione regolare da [SETTLE_MS]) */
    @Synchronized fun good(key: String, idx: Int, now: Long) {
        if (key.isEmpty() || idx < 0) return
        good[key] = idx to now
        tried.remove("$key#$idx")
        trim(now)
    }

    /** il formato [idx] del canale [key] non è andato: per [TRIED_MS] non lo si riprova */
    @Synchronized fun tried(key: String, idx: Int, now: Long) {
        if (key.isEmpty() || idx < 0) return
        tried["$key#$idx"] = now
        val g = good[key]
        if (g != null && g.first == idx) good.remove(key)
        trim(now)
    }

    /** formato buono di recente per il canale [key], o null (LineFmt vale solo per i canali senza un formato loro) */
    @Synchronized fun goodIdx(key: String, now: Long): Int? { trim(now); return good[key]?.first }

    @Synchronized fun isTried(key: String, idx: Int, now: Long): Boolean {
        trim(now)
        return tried.containsKey("$key#$idx")
    }

    /** formato da cui partire fra [n] disponibili: quello buono di recente se non è segnato, altrimenti il primo non segnato, altrimenti 0 */
    @Synchronized fun startIdx(key: String, now: Long, n: Int): Int {
        if (n <= 1) return 0
        trim(now)
        val g = good[key]?.first
        if (g != null && g in 0 until n && !tried.containsKey("$key#$g")) return g
        return (0 until n).firstOrNull { !tried.containsKey("$key#$it") } ?: 0
    }

    /** il formato dopo [cur] (in giro) non ancora segnato per questo canale; null = li ho già provati tutti di recente */
    @Synchronized fun nextAlt(key: String, cur: Int, now: Long, n: Int): Int? {
        if (n <= 1) return null
        trim(now)
        return (1 until n).map { (cur + it) % n }.firstOrNull { !tried.containsKey("$key#$it") }
    }

    @Synchronized fun clear() { good.clear(); tried.clear() }
}
