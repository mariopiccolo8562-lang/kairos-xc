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

    /* ---- guida di riserva ----
       Trovato in revisione (c'era già nella 4.1.24): per la riserva un canale era «coperto» se aveva un programma qualsiasi, anche finito da
       ieri e anche scritto dalla riserva stessa. Con una lista M3U, o un fornitore senza guida, i titoli duravano un giorno e poi mai più. */
    /** una guida del fornitore costruita da più di così è finita: ne contiene al massimo 24 ore */
    const val PROVIDER_S = 24 * 3600L
    /** senza guida del fornitore i programmi della riserva si rinnovano quando ne restano meno di 12 ore: il giro passa ogni 8, e così ce
     *  ne sono altre 4 di margine (TV spenta, o il cliente che guarda: durante la visione non si scarica) */
    const val RENEW_S = 12 * 3600L

    /** i canali con programmi cortissimi tengono i programmi fino a 14 ore avanti ([XmltvLimiter]): più di [RENEW_S] e più di un giro. Meno se
     *  la guida stessa è più corta (12 ore quella del fornitore sulle chiavette da 1 GB) */
    const val NEAR_S = 14 * 3600L
    /** quanti di questi programmi in più, per tutti i canali insieme: una sessantina di canali da 6 minuti (una trentina sulle chiavette da 1 GB) */
    fun nearTotal(small: Boolean): Int = if (small) 3_000 else 6_000

    /** nel database non c'è (più) la guida del fornitore: mai costruita ([builtAt] = 0), o costruita da più di un giorno. In secondi */
    fun onlyReserve(now: Long, builtAt: Long): Boolean = builtAt <= 0L || now - builtAt >= PROVIDER_S

    /** un canale è coperto, e la riserva non lo tocca, se ha un programma che finisce dopo questo istante (secondi) */
    fun coveredAfter(now: Long, builtAt: Long): Long = if (onlyReserve(now, builtAt)) now + RENEW_S else now

    /**
     * Prima si legge tutto, poi si scrive in memoria. Prima di questa versione i titoli si cancellavano e solo dopo si leggeva il database:
     * le righe disegnate in quel momento restavano vuote, e se la lettura falliva restavano vuote tutte.
     * [keys] = tutti i canali: chi non ha programmi riceve un elenco vuoto. false = lettura fallita, in memoria non si è toccato niente.
     */
    fun refill(keys: Collection<String>, read: () -> Map<String, List<Prog>>, put: (String, List<Prog>) -> Unit): Boolean {
        val found = try { read() } catch (_: Throwable) { return false }
        // prima i canali vuoti, per ultimi quelli con un titolo: con una lista enorme la memoria è piena e butta quello scritto per primo.
        // Al contrario restavano i vuoti e sparivano i titoli (chiavette da 1 GB, più di 6.000 canali diversi)
        for (key in keys) if (found[key].isNullOrEmpty()) put(key, emptyList())
        for (key in keys) found[key]?.let { if (it.isNotEmpty()) put(key, it) }
        return true
    }
}
