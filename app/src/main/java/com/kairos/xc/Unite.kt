package com.kairos.xc

import java.text.Normalizer

/**
 * 4.1.38 «Lista ridotta» (31 dicembre 2026). Il titolare: «togliendo le cartelle doppie e fare una cartella unica con dentro i canali», solo TV in
 * diretta; poi: «default tipo acceso lista ridotta con canali nascosti, se qualcuno vuole lista full che vede tutto con un pulsante io accendo dal
 * pannello». Voce «x.unisci»: accesa di serie, «off» dal pannello = lista completa, com'è dal fornitore.
 *
 *  1. Cartelle: «SKY SPORT», «SKY SPORT FHD» e «Sky Sport HD» diventano una cartella sola, al posto della prima. Si uniscono solo i nomi che senza la
 *     sigla della qualità sono uguali: niente somiglianze («Sky Sport 24» e «Sky Sport +1» restano a parte).
 *  2. Canali: in una cartella ogni canale si vede una volta. Le altre copie non si perdono: sono le versioni a cui l'app passa quando quella scelta
 *     non va ([Db.variants]), e in «Tutti i canali», nella ricerca, nei preferiti e negli ultimi visti ci sono sempre tutte.
 *  3. Il 4K resta visibile accanto al canale normale: chi ha la TV adatta lo deve poter scegliere.
 *
 * Nel dubbio non si nasconde: nomi vuoti, righe di separazione e lo stesso nome ripetuto molte volte (gli eventi) restano tutti in vista.
 * Le liste salvate non cambiano, la scelta si fa quando si legge: spenta la voce torna subito tutto. Logica pura (UniteTest).
 */
object Unite {
    fun now(): Boolean = Remote.player("x.unisci", "on") != "off"

    /* ---- la copia nascosta fa da riserva ---- */
    /** si passa a un'altra copia? [fails] = tentativi falliti di fila sul canale mai partito, [http] = risposta del server (0 = nessuna).
     *  «Non c'è» (404, 410) è una risposta sicura e basta una volta; per il resto due, il primo può essere un singhiozzo */
    fun due(fails: Int, http: Int): Boolean = fails >= if (http == 404 || http == 410) 1 else 2
    /** finite le copie, dopo quanto si rifà il giro */
    const val REST_MS = 60_000L
    /** per quanto ci si ricorda che di quel canale andava un'altra copia (solo con l'app aperta) */
    const val KEEP_MS = 30 * 60_000L
    private class Good(val k: String, val at: Long)
    private val good = object : LinkedHashMap<String, Good>(16, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Good>?): Boolean = size > 50 }
    @Synchronized fun works(k: String, copy: String, now: Long) { if (k.isNotEmpty() && copy.isNotEmpty()) { if (k == copy) good.remove(k) else good[k] = Good(copy, now) } }
    @Synchronized fun known(k: String, now: Long): String = good[k]?.takeIf { now - it.at in 0..KEEP_MS }?.k.orEmpty()
    @Synchronized fun forget(k: String) { good.remove(k) }

    // i numeri da soli («1080», «720») no: possono essere il numero di un canale
    private val DROP = hashSetOf("4k", "uhd", "2160p", "fhd", "1080p", "1080i", "hd", "720p", "sd", "576p", "576i", "480p",
        "hevc", "h265", "x265", "h264", "x264", "avc", "50fps", "60fps", "hdr", "hdr10", "backup", "riserva")

    /** le parole del nome senza le sigle della qualità; «+1» è una parola, perché «Cinema +1» non è «Cinema 1» */
    private fun words(name: String): List<String> {
        var n = name
        // «ᶠᴴᴰ», «⁴ᴷ», accenti: solo se serve, i nomi sono migliaia
        if (n.any { it.code > 127 }) n = Normalizer.normalize(n, Normalizer.Form.NFKD)
        n = n.lowercase(java.util.Locale.ROOT)
        val w = ArrayList<String>()
        val sb = StringBuilder()
        fun end() { if (sb.isNotEmpty()) { w.add(sb.toString()); sb.setLength(0) } }
        for (c in n) when {
            Character.isLetterOrDigit(c) -> sb.append(c)
            c == '+' -> { end(); w.add("+") }
            Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> {}
            else -> end()
        }
        end()
        val out = ArrayList<String>(w.size)
        var i = 0
        while (i < w.size) {
            val a = w[i]; val b = w.getOrNull(i + 1)
            if ((a == "full" || a == "ultra") && b == "hd") { i += 2; continue }
            if (a == "h" && (b == "265" || b == "264")) { i += 2; continue }
            if (a !in DROP) out.add(a)
            i++
        }
        return out
    }

    private fun mark(c: Char) = !Character.isLetterOrDigit(c) && !c.isWhitespace()

    /** nome da confrontare; "" = da lasciare com'è */
    fun key(name: String): String {
        val t = name.trim()
        if (t.length >= 2 && t[0] == t[1] && mark(t[0])) return "" // «#### SPORT ####»: un titolo di separazione, non un canale
        val sb = StringBuilder()
        for (w in words(t)) {
            // due numeri vicini restano due numeri («Canale 1 1» non è «Canale 11»)
            if (sb.isNotEmpty() && sb.last().isDigit() && w[0].isDigit()) sb.append('.')
            sb.append(w)
        }
        return if (sb.any { it.isLetter() }) sb.toString() else ""
    }

    /* ---------------- cartelle ---------------- */
    /** [solo] = da lasciare a parte (nascosta dal fornitore, per adulti) */
    class F(val id: String, val pl: String, val name: String, val solo: Boolean = false)
    class Group(val id: String, val name: String, val ids: List<String>, val names: List<String>)

    /** le cartelle unite, nell'ordine della lista; quelle senza doppioni hanno un solo [Group.ids] e il loro nome */
    fun folders(list: List<F>): List<Group> {
        val by = LinkedHashMap<String, ArrayList<F>>()
        for (f in list) {
            val k = if (f.solo) "" else key(f.name)
            by.getOrPut(if (k.isEmpty()) "=" + f.id else f.pl + "|" + k) { ArrayList() }.add(f)
        }
        return by.values.map { g -> Group(g[0].id, if (g.size == 1) g[0].name else title(g.map { it.name }), g.map { it.id }, g.map { it.name }) }
    }

    private val TOKEN = Regex("(?i)(?<![\\p{L}\\p{N}])(4k|uhd|2160p|fhd|full\\s?hd|ultra\\s?hd|1080[pi]|hd|720p|sd|576[pi]|480p|hevc|h\\.?\\s?265|x265|h\\.?\\s?264|x264|avc|50fps|60fps|hdr(?:10)?|backup|riserva)(?![\\p{L}\\p{N}])")
    private val EMPTY = Regex("[(\\[{]\\s*[)\\]}]")
    private val SPACES = Regex("\\s+")

    /** le sigle scritte piccole («ᶠᴴᴰ») come lettere normali; accenti e simboli restano */
    private fun plain(n: String) = if (n.none { it.code > 127 }) n else Normalizer.normalize(Normalizer.normalize(n, Normalizer.Form.NFKD), Normalizer.Form.NFC)

    /** il nome della cartella unita: quello che è già senza sigla, altrimenti il primo ripulito */
    private fun title(names: List<String>): String {
        names.firstOrNull { !TOKEN.containsMatchIn(plain(it)) }?.let { return it }
        val t = SPACES.replace(EMPTY.replace(TOKEN.replace(plain(names[0]), " "), " "), " ").trim().trimEnd('-', '|', '/', '•', '·', ':', ' ')
        return t.ifEmpty { names[0] }
    }

    /* ---------------- canali ---------------- */
    /** oltre queste copie identiche (stesso nome, stessa qualità) non sono riserve: sono eventi con lo stesso nome */
    const val COPIE = 3

    class Ch(val key: String, val score: Int)

    fun ch(name: String, q: Int, hevc: Boolean): Ch {
        val k = key(name)
        return Ch(if (k.isEmpty()) "" else if (q >= 4) "$k|4k" else k, score(q, hevc))
    }

    /** quale copia si vede: prima il FHD, poi l'HD, le stesse in HEVC (non tutti i dispositivi lo reggono), per ultima la SD */
    private fun score(q: Int, hevc: Boolean): Int = (if (q <= 1) 4 else if (q == 2) 1 else 0) + (if (hevc) 2 else 0)

    /** [map]: riga che si vede → riga vera; [at]: riga vera → riga che si vede */
    class Pick(val map: IntArray, val at: IntArray)

    fun pick(rows: List<Ch>): Pick {
        val by = HashMap<String, ArrayList<Int>>()
        rows.forEachIndexed { i, r -> if (r.key.isNotEmpty()) by.getOrPut(r.key) { ArrayList(2) }.add(i) }
        val at = IntArray(rows.size) { -1 }
        val map = ArrayList<Int>(rows.size)
        for (i in rows.indices) {
            if (at[i] >= 0) continue
            val g = by[rows[i].key]
            if (g == null || g.size == 1 || g.groupingBy { rows[it].score }.eachCount().values.any { it > COPIE }) { at[i] = map.size; map.add(i); continue }
            // il canale sta dove compare la prima copia, così l'ordine del fornitore resta
            for (j in g) at[j] = map.size
            map.add(g.minWithOrNull(compareBy<Int>({ rows[it].score }, { it }))!!)
        }
        return Pick(map.toIntArray(), at)
    }
}
