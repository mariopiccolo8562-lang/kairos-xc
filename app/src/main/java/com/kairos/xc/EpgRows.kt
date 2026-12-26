package com.kairos.xc

/**
 * 4.1.27: le regole dei titoli della guida nella lista dei canali e nel cerchio LIVE della Home, senza Android (EpgRowsTest).
 * Dalla 4.1.25 in memoria ci sono anche i programmi delle prossime ore: chi legge deve guardare se sono già cominciati. Trovato in
 * revisione: su un canale con un buco nella guida (niente fino alla partita delle 20:45) la partita risultava in onda già alle 18.
 */
object EpgRows {
    /** il programma in onda adesso: già cominciato e non ancora finito. Con un buco nella guida non c'è, e la riga resta senza titolo.
     *  [lists] in ordine di precedenza: vince la prima che ha qualcosa in onda */
    fun onAir(now: Long, vararg lists: List<Prog>?): Prog? {
        for (list in lists) list?.firstOrNull { it.start <= now && it.end > now }?.let { return it }
        return null
    }

    /** i programmi letti dal database, raccolti per canale: solo quelli non finiti a [now] (secondi), al massimo [max] per canale, con la
     *  correzione d'orario [shift] della guida (la stessa di [Epg.fromXmltv]) */
    class Found(private val now: Long, private val shift: Long, private val max: Int) {
        private val map = HashMap<String, ArrayList<Prog>>()

        fun add(keys: Collection<String>, title: String, start: Long, stop: Long) {
            if (stop + shift <= now) return
            val programme = Prog(title, "", (start + shift) * 1000L, (stop + shift) * 1000L)
            for (key in keys) {
                val list = map.getOrPut(key) { ArrayList(max) }
                if (list.size < max) list.add(programme)
            }
        }

        fun all(): Map<String, List<Prog>> {
            map.values.forEach { list -> list.sortBy { it.start } }
            return map
        }
    }

    /**
     * Prima si legge tutto, poi si scrive in memoria. Prima di questa versione i titoli si cancellavano e solo dopo si leggeva il database:
     * le righe disegnate in quel momento restavano vuote, e se la lettura falliva restavano vuote tutte.
     * [keys] = tutti i canali: chi non ha programmi riceve un elenco vuoto. false = lettura fallita, in memoria non si è toccato niente.
     */
    fun refill(keys: Collection<String>, read: () -> Map<String, List<Prog>>, put: (String, List<Prog>) -> Unit): Boolean {
        val found = try { read() } catch (_: Throwable) { return false }
        for (key in keys) put(key, found[key] ?: emptyList())
        return true
    }
}
