package com.kairos.xc

/**
 * Ricerca per nome (30 novembre 2026, il titolare: «se cerco roma esce roma calcio ecc., juve, napoli ecc.; se metto moto gp
 * ecc.» e «dopo la ricerca mi fai uscire tutti i canali con quel nome»).
 *
 * - contano le parole, in qualunque ordine: «sky uno» trova «SKY SPORT UNO»;
 * - spazi, trattini e punti non contano: «moto gp», «moto-gp» e «motogp» trovano tutti «Sky Sport MotoGP» e «MOTO GP»;
 * - i canali escono tutti (fino a [MAX_LIVE]), ognuno con la sua cartella accanto.
 * 1 gennaio 2027 (il titolare: la parola in qualunque punto del titolo, la parola scritta male, i titoli suggeriti), la stessa
 * regola della Kairos Pro:
 * - gli accenti non contano: «citta» trova «Città»;
 * - davanti i nomi più giusti ([rank]), non più solo l'alfabeto;
 * - una parola scritta male («anellli») si prova solo se con le parole giuste non c'è niente ([fuzzy]);
 * - sotto la casella al più [MAX_TIPS] titoli ([tips]).
 * Qui c'è la regola, senza Android (SearchRuleTest); la lettura dell'archivio è in [Db.search].
 */
object SearchRule {
    /** canali: in pratica tutti quelli con quel nome; film e serie: come prima */
    const val MAX_LIVE = 300
    const val MAX_VOD = 60
    /** titoli simili a una parola scritta male, per ogni tipo */
    const val MAX_NEAR = 30
    const val MAX_TIPS = 5
    /** nome che non c'entra */
    const val NO = 99f

    private const val SEP = " \t'’`´\"“”«»-–—._:;,!?()[]{}|/\\#*&+"
    private val MARKS = Regex("[\\u0300-\\u036f]")
    private val SPACES = Regex("\\s+")

    /** minuscole e senza accenti */
    fun fold(text: String): String {
        val s = text.lowercase()
        for (c in s) if (c.code > 127) return MARKS.replace(java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD), "")
        return s
    }

    private fun split(s: String): List<String> {
        val out = ArrayList<String>()
        var a = 0
        for (i in 0..s.length) if (i == s.length || SEP.indexOf(s[i]) >= 0) { if (i > a) out.add(s.substring(a, i)); a = i + 1 }
        return out
    }

    /** le parole cercate (al più quattro: oltre non serve e ogni parola è una condizione in più per l'archivio) */
    fun words(text: String): List<String> {
        val raw = fold(text).trim()
        return split(raw).take(4).ifEmpty { if (raw.isEmpty()) emptyList() else listOf(raw) }
    }

    /** il testo senza spazi, trattini, punti e trattini bassi: «moto gp», «moto-gp» e «motogp» diventano uguali */
    fun squash(text: String): String = text.filterNot { it == ' ' || it == '\t' || it == '-' || it == '.' || it == '_' }

    /** si cerca con almeno due caratteri veri */
    fun ok(text: String): Boolean = squash(text).length >= 2

    /** lo stesso «senza spazi» scritto per l'archivio (colonna name) */
    const val SQL_SQUASH = "REPLACE(REPLACE(REPLACE(REPLACE(name,' ',''),'-',''),'.',''),'_','')"

    /** per l'archivio: nomi con lettere fuori dall'alfabeto inglese (accenti): li controlla [rank], SQLite non li sa confrontare */
    const val SQL_ACCENT = "length(name) <> length(CAST(name AS BLOB))"

    /** testo cercato pronto per il confronto */
    class Q(text: String) {
        val raw = SPACES.replace(fold(text).trim(), " ")
        val words = words(text)
        /** senza spazi: da quattro lettere in su, sennò «to me» troverebbe «customer» */
        val sq = squash(raw).let { if (it.length >= 4) it else "" }
    }

    /** dove sta [w] in [n]: 2 = parola intera, 1 = inizio di parola, 0 = in mezzo, -1 = non c'è */
    private fun at(n: String, w: String): Int {
        var best = -1
        var i = n.indexOf(w)
        while (i >= 0) {
            if (i > 0 && SEP.indexOf(n[i - 1]) < 0) { if (best < 0) best = 0 }
            else {
                val e = i + w.length
                if (e >= n.length || SEP.indexOf(n[e]) >= 0) return 2
                best = 1
            }
            i = n.indexOf(w, i + 1)
        }
        return best
    }

    /** quanto è giusto il nome [n] (già passato da [fold]): 0 = il migliore … 6; -1 = non c'entra */
    fun rank(n: String, q: Q): Int {
        if (q.words.isEmpty()) return -1
        val f = at(n, q.raw)
        if (f == 2) return if (n.startsWith(q.raw)) 0 else 1
        if (f == 1) return if (n.startsWith(q.raw)) 2 else 3
        var low = 2
        for (w in q.words) { low = minOf(low, at(n, w)); if (low < 0) break }
        if (low > 0) return 4
        if (low == 0) return 5
        return if (q.sq.isNotEmpty() && squash(n).contains(q.sq)) 6 else -1
    }

    /** la regola in chiaro, uguale a quella che [Db.search] chiede all'archivio */
    fun matches(name: String, text: String): Boolean = ok(text) && rank(fold(name), Q(text)) >= 0

    /** errori perdonati in una parola: nessuno sotto le 4 lettere, uno fino a 7, due da 8 in su */
    private fun slack(w: String) = if (w.length < 4) 0 else if (w.length < 8) 1 else 2

    /** ha senso provare con gli errori? (solo parole corte: no) */
    fun canFuzzy(q: Q): Boolean = q.words.any { slack(it) > 0 }

    /** lettere sbagliate, mancanti, in più o scambiate tra [w] e la parola [t] (o il suo inizio, se [w] è lunga) */
    private fun near(w: String, t: String, k: Int): Float {
        val a = w.length
        val b = t.length
        if (b < a - k || (a < 6 && b > a + k)) return NO
        val m = minOf(b, a + k)
        var p2: IntArray? = null
        var p = IntArray(m + 1) { it }
        for (i in 1..a) {
            val c = IntArray(m + 1)
            c[0] = i
            var low = i
            for (j in 1..m) {
                var v = minOf(p[j] + 1, c[j - 1] + 1, p[j - 1] + (if (w[i - 1] == t[j - 1]) 0 else 1))
                val pp = p2
                if (pp != null && j > 1 && w[i - 1] == t[j - 2] && w[i - 2] == t[j - 1]) v = minOf(v, pp[j - 2] + 1)
                c[j] = v
                if (v < low) low = v
            }
            if (low > k) return NO
            p2 = p
            p = c
        }
        if (m == b && p[b] <= k) return p[b].toFloat()
        if (a < 6) return NO
        val s = p.min()
        return if (s <= k) s + 0.5f else NO // solo l'inizio della parola: vale un po' meno
    }

    /** nome simile al testo scritto male: 0 = uguale, più alto = più lontano, [NO] = non c'entra. [n] già passato da [fold] */
    fun fuzzy(n: String, q: Q): Float {
        var tot = 0f
        var ws: List<String>? = null
        for (w in q.words) {
            val k = slack(w)
            if (k == 0) { if (at(n, w) < 1) return NO; continue }
            var miss = 0 // lettere di [w] che nel nome non ci sono proprio: quasi tutti i titoli si scartano qui
            for (i in w.indices) if (w.indexOf(w[i]) == i && n.indexOf(w[i]) < 0 && ++miss > k) return NO
            val list = ws ?: split(n).also { ws = it }
            var best = NO
            for (t in list) { best = minOf(best, near(w, t, k)); if (best == 0f) break }
            if (best > k + 0.5f) return NO
            tot += best
        }
        return tot
    }

    private val CC = Regex("^[\\s|\\[\\](){}#*.]*([A-Z]{2}|ITA|UK|USA|ESP|FRA|GER|DEU|ALB|POR|NLD|POL|ROM|TUR|SUI|AUT|BEL|GRE)\\s*[|:\\])-]+\\s*")
    private val PAR = Regex("[\\[(][^\\])]*[\\])]")
    private val QUAL = Regex("(?<![a-z0-9_])(fhd|uhd|hd|sd|4k|8k|hevc|h ?26[45]|1080[pi]?|720p?|576[pi]?|480p?|2160p?|[0-9]{2}fps|fps)(?![a-z0-9_])", RegexOption.IGNORE_CASE)
    private val EDGE = charArrayOf(' ', '\t', '-', '|', ':', '.')

    /** titolo da suggerire: senza sigla del paese, parentesi, qualità */
    fun title(name: String): String {
        val t = SPACES.replace(QUAL.replace(PAR.replace(CC.replace(name, ""), " "), " "), " ").trim(*EDGE)
        return if (t.length >= 2) t else name.trim()
    }

    /** al più [MAX_TIPS] titoli diversi, dai nomi già in ordine; quello già scritto per intero non si ripete */
    fun tips(names: List<String>, text: String): List<String> {
        val seen = hashSetOf(SPACES.replace(fold(text).trim(), " "))
        val out = ArrayList<String>()
        for (n in names) { val t = title(n); if (seen.add(fold(t))) out.add(t); if (out.size >= MAX_TIPS) break }
        return out
    }

    /** la riga sotto la casella: «12 canali · 3 film · 1 serie» (solo quello che c'è) */
    fun summary(live: Int, vod: Int, series: Int): String = listOfNotNull(
        if (live > 0) "$live " + (if (live == 1) "canale" else "canali") + (if (live >= MAX_LIVE) " (i primi)" else "") else null,
        if (vod > 0) "$vod film" else null,
        if (series > 0) "$series serie" else null,
    ).joinToString(" · ")
}
