package com.kairos.xc

/**
 * Ricerca per nome (30 novembre 2026, il titolare: «se cerco roma esce roma calcio ecc., juve, napoli ecc.; se metto moto gp
 * ecc.» e «dopo la ricerca mi fai uscire tutti i canali con quel nome»).
 *
 * Prima la ricerca voleva il testo scritto preciso, spazi compresi («moto gp» non trovava «MotoGP»), dava al più 60 canali e
 * non diceva in che cartella stavano. Ora:
 * - contano le parole, in qualunque ordine: «sky uno» trova «SKY SPORT UNO»;
 * - spazi, trattini e punti non contano: «moto gp», «moto-gp» e «motogp» trovano tutti «Sky Sport MotoGP» e «MOTO GP»;
 * - i canali escono tutti (fino a [MAX_LIVE]), ognuno con la sua cartella accanto; film e serie restano come prima.
 * Qui c'è la regola, senza Android (SearchRuleTest); la lettura dell'archivio è in [Db.search].
 */
object SearchRule {
    /** canali: in pratica tutti quelli con quel nome; film e serie: come prima */
    const val MAX_LIVE = 300
    const val MAX_VOD = 60

    /** le parole cercate (al più quattro: oltre non serve e ogni parola è una condizione in più per l'archivio) */
    fun words(text: String): List<String> = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(4)

    /** il testo senza spazi, trattini, punti e trattini bassi: «moto gp», «moto-gp» e «motogp» diventano uguali */
    fun squash(text: String): String = text.filterNot { it == ' ' || it == '\t' || it == '-' || it == '.' || it == '_' }

    /** si cerca con almeno due caratteri veri */
    fun ok(text: String): Boolean = squash(text).length >= 2

    /** lo stesso «senza spazi» scritto per l'archivio (colonna name) */
    const val SQL_SQUASH = "REPLACE(REPLACE(REPLACE(REPLACE(name,' ',''),'-',''),'.',''),'_','')"

    /** la regola in chiaro, uguale a quella che [Db.search] chiede all'archivio per i canali */
    fun matches(name: String, text: String): Boolean {
        if (!ok(text)) return false
        val n = name.lowercase()
        val t = text.lowercase()
        return words(t).all { n.contains(it) } || squash(n).contains(squash(t))
    }

    /** la riga sotto la casella: «12 canali · 3 film · 1 serie» (solo quello che c'è) */
    fun summary(live: Int, vod: Int, series: Int): String = listOfNotNull(
        if (live > 0) "$live " + (if (live == 1) "canale" else "canali") + (if (live >= MAX_LIVE) " (i primi)" else "") else null,
        if (vod > 0) "$vod film" else null,
        if (series > 0) "$series serie" else null,
    ).joinToString(" · ")
}
