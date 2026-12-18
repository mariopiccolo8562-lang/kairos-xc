package com.kairos.xc

/**
 * Regole dell'«Area riservata» (18 dicembre 2026), senza Android (AreaRulesTest): PIN, tentativi, parole del pannello, chiavi salvate.
 * Il titolare: «a me interessa che i film adulti sia solo ed esclusivamente adulto a vederli visto che i clienti hanno bambini».
 */
object AreaRules {
    const val DEFAULT = "0000"
    const val MAX_FAILS = 5
    const val WAIT_MS = 5 * 60_000L

    /** null = PIN buono, altrimenti la frase per il cliente. 0000 è quello iniziale, 1234 lo indovina un bambino */
    fun pinError(p: String): String? = when {
        p.length != 4 || !p.all { it in '0'..'9' } -> "Il PIN deve avere 4 cifre"
        p == DEFAULT -> "0000 è il PIN iniziale: scegline un altro"
        p == "1234" || p.toSet().size == 1 -> "PIN troppo facile: scegline un altro"
        else -> null
    }

    fun check(p: String, stored: String): Boolean = p.trim() == stored.ifEmpty { DEFAULT }

    /** attesa rimasta dopo [MAX_FAILS] PIN sbagliati (0 = si può provare); orologio spostato indietro: al massimo [WAIT_MS] */
    fun waitLeft(until: Long, now: Long): Long = (until - now).coerceIn(0L, WAIT_MS)

    /** parole scritte dal titolare nel pannello (parti di nome di categoria); sotto le 3 lettere non valgono: prenderebbero tutto */
    fun words(raw: String): List<String> = raw.split(',', ';', '\n', '\r').map { AdultFilter.norm(it) }.filter { it.length >= 3 }.distinct().take(60)

    /** categoria per adulti: regola comune delle app Kairos, oppure una delle parole del titolare */
    fun isCat(name: String, words: List<String>): Boolean {
        if (AdultFilter.cat(name)) return true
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
