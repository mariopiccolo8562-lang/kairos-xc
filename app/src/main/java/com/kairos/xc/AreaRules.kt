package com.kairos.xc

/**
 * Regole dell'«Area riservata» (18 dicembre 2026), senza Android (AreaRulesTest): PIN, tentativi, parole del pannello, chiavi salvate.
 * Il titolare: «a me interessa che i film adulti sia solo ed esclusivamente adulto a vederli visto che i clienti hanno bambini».
 */
object AreaRules {
    const val DEFAULT = "0000"
    /** cifre del PIN: il campo dove si scrive non ne accetta di più (4.1.25; prima se ne potevano scrivere quante si voleva) */
    const val PIN_LEN = 4
    const val MAX_FAILS = 5
    const val WAIT_MS = 5 * 60_000L

    /** null = PIN buono, altrimenti la frase per il cliente. 0000 è quello iniziale, 1234 lo indovina un bambino */
    fun pinError(p: String): String? = when {
        p.length != PIN_LEN || !p.all { it in '0'..'9' } -> "Il PIN deve avere 4 cifre"
        p == DEFAULT -> "0000 è il PIN iniziale: scegline un altro"
        p == "1234" || p.toSet().size == 1 -> "PIN troppo facile: scegline un altro"
        else -> null
    }

    fun check(p: String, stored: String): Boolean = p.trim() == stored.ifEmpty { DEFAULT }

    /** attesa rimasta dopo [MAX_FAILS] PIN sbagliati (0 = si può provare); orologio spostato indietro: al massimo [WAIT_MS] */
    fun waitLeft(until: Long, now: Long): Long = (until - now).coerceIn(0L, WAIT_MS)

    /** parole scritte dal titolare nel pannello (parti di nome di categoria); sotto le 3 lettere non valgono: prenderebbero tutto */
    fun words(raw: String): List<String> = raw.split(',', ';', '\n', '\r').map { AdultFilter.norm(it) }.filter { it.length >= 3 }.distinct().take(60)

    /*
     * Che cosa sta nell'area: SOLO il porno (il titolare, 18 dicembre 2026: «il pin solo sui film adulti. Cartelle xxx, adulti, insomma solo
     * sui film hard porno»). Più stretta di [AdultFilter], che serve alla Home: «Erotici», «Sexy», «Horror VM18», «Animazione per adulti» e il
     * film «xXx» restano nelle liste normali, senza PIN. Stesse espressioni nella Pro e nel pannello (esempi comuni: hard-vectors.json).
     */
    private val HARD = Regex("""\bxxx\b|\bporn|hentai|brazzers|playboy|hustler|dorcel|only\s*fans|\bmilf\b|\bnsfw\b|\bx[\s-]?rated\b|\bhot\s*club\b|red\s*light|private\s*tv|\bhard\s*core\b|\bhard\b(?!\s*(?:rock|dis[ck]|style))|\bsex\b(?!\s*(?:education|and|e\b))""")
    private val AGE = Regex("""\b18\s*\+|\+\s*18\b|\bv\.?\s*m\.?\s*18\b|vietato ai minori""")
    private val GENRE = Regex("""horror|thriller|azione|action|commedi|comedy|dramm|drama|crime|guerra|\bwar\b|fantas|sci[\s-]?fi|music|document|\bsport|\bgam(?:e|ing)|gioch""")
    private val CARTOON = Regex("""\banim(?!e\b)|cartoon|cartoni|\byoung\b""")
    private val NOT = Regex("""adult\s*swim|\bdie\s+hard\b|adulter[ioy]""")
    private val T_HARD = Regex("""\bxxx\b|\bporn|hentai|brazzers|playboy\s*tv|hustler\s*tv|dorcel|only\s*fans""")
    private val T_AGE = Regex("""\b18\s*\+|\+\s*18\b""")
    /** i film «xXx» con Vin Diesel */
    private val T_FILM = Regex("""^(?:\W*(?:it|ita|en|4k|hd|fhd|uhd)\b)*\W*xxx(?:\W*(?:it|ita|en|4k|hd|fhd|uhd|hevc)\b)*\W*$|\bxxx\W*(?:2002|2005|2017)\b|\bxxx\b.*(?:\bxander\b|the next level|state of the union)""")

    fun hardCat(name: String?): Boolean {
        val n = NOT.replace(AdultFilter.ascii(AdultFilter.norm(name)), " ")
        if (HARD.containsMatchIn(n)) return true
        if (GENRE.containsMatchIn(n)) return false
        return AGE.containsMatchIn(n) || ("adult" in n && !CARTOON.containsMatchIn(n))
    }

    /** canale, film o serie fuori dalle cartelle dell'area: solo i nomi inequivocabili; «18+» vale per i canali, nei film è l'età consigliata */
    fun hardTitle(name: String?, live: Boolean): Boolean {
        val n = AdultFilter.ascii(AdultFilter.norm(name))
        return if (live) T_HARD.containsMatchIn(n) || T_AGE.containsMatchIn(n) else T_HARD.containsMatchIn(n) && !T_FILM.containsMatchIn(n)
    }

    /** categoria dell'area: regola qui sopra, oppure una delle parole del titolare */
    fun isCat(name: String, words: List<String>): Boolean {
        if (hardCat(name)) return true
        if (words.isEmpty()) return false
        val n = AdultFilter.norm(name)
        return words.any { n.contains(it) }
    }

    /** chiavi dei contenuti per adulti, un insieme per tipo: un canale e un film possono avere lo stesso numero */
    class Keys(val live: Set<String>, val vod: Set<String>, val series: Set<String>) {
        fun of(kind: String): Set<String> = when (kind) { "live" -> live; "vod" -> vod; else -> series }
        /** posizione, «già visto» o «Continua a guardare»: chiave del film, della serie, «ep:serie:episodio» (anche con «#d» in fondo) */
        fun watched(key: String): Boolean {
            val k = key.removeSuffix("#d")
            return if (k.startsWith("ep:")) k.removePrefix("ep:").substringBeforeLast(':') in series else k in vod
        }
    }
}
