package com.kairos.xc

import org.json.JSONObject

/**
 * Regole dei comandi «ask» (domanda al cliente) e «diag» (diagnostica) del pannello, 10 dicembre 2026.
 * Qui solo i conti, senza Android (provati in AssistRulesTest); le finestre e la lettura dei dati sono in [Assist].
 */

/** Argomenti della domanda: {"q": "<domanda>", "o": ["Sì","No","Pochi"]}, ripuliti; se mancano o non vanno, quelli di serie */
object AskArgs {
    const val DEF_Q = "L'app funziona bene?"
    val DEF_O = listOf("Sì", "No", "Pochi")
    const val MAX_Q = 200
    const val MAX_O = 20

    /** [w]: oltre alle risposte pronte il cliente può scrivere (4.1.21, «Come va?» del pannello) */
    class Ask(val q: String, val o: List<String>, val w: Boolean = false)
    const val MAX_W = 180

    /** domanda e risposte dagli argomenti del comando (null o sbagliati = quelli di serie) */
    fun parse(a: JSONObject?): Ask {
        val q = try { a?.opt("q") as? String } catch (_: Exception) { null }
        val o = try {
            a?.optJSONArray("o")?.let { arr -> (0 until arr.length()).map { arr.opt(it) as? String } }
        } catch (_: Exception) { null }
        return Ask(question(q), options(o), try { (a?.optInt("w", 0) ?: 0) == 1 } catch (_: Exception) { false })
    }

    /** testo scritto dal cliente, su una riga */
    fun written(s: String?): String = clean(s, MAX_W)

    fun question(q: String?): String = clean(q, MAX_Q).ifEmpty { DEF_Q }

    /** da 2 a 3 risposte non vuote e diverse (oltre la terza si lasciano); meno di 2 = quelle di serie */
    fun options(o: List<String?>?): List<String> {
        val l = o.orEmpty().map { clean(it, MAX_O) }.filter { it.isNotEmpty() }.distinct().take(3)
        return if (l.size >= 2) l else DEF_O
    }

    /**
     * Testo su una riga: i caratteri di controllo (a capo, tabulazioni…) diventano spazi, quelli invisibili di formato si
     * tolgono, gli spazi doppi si uniscono; al massimo [max] caratteri, senza tagliare a metà un'emoji.
     */
    fun clean(s: String?, max: Int): String {
        if (s.isNullOrEmpty()) return ""
        val b = StringBuilder(minOf(s.length, max + 8))
        var space = false
        for (ch in s) {
            if (Character.getType(ch) == Character.FORMAT.toInt()) continue
            val sp = Character.isISOControl(ch) || Character.isWhitespace(ch) || Character.isSpaceChar(ch)
            if (sp) { space = b.isNotEmpty(); continue }
            if (space) { b.append(' '); space = false }
            b.append(ch)
            if (b.length > max + 4) break
        }
        var out = if (b.length > max) b.substring(0, max) else b.toString()
        if (out.isNotEmpty() && Character.isHighSurrogate(out.last())) out = out.dropLast(1)
        return out.trim()
    }
}

/**
 * Riga della diagnostica per il pannello: JSON compatto di al massimo [MAX] caratteri (il pannello e Panel.cmdAck ne tengono
 * 200). Ogni voce è facoltativa: le vuote non si scrivono, e se la riga è troppo lunga si tolgono le ultime.
 */
object DiagLine {
    const val MAX = 195
    /** testi lunghi al massimo così (una voce non deve mangiarsi la riga) */
    private const val MAX_STR = 24
    private const val MB = 1024L * 1024L

    /** riga dalle voci in ordine di importanza; valori ammessi: numeri, sì/no (1/0), testi. Mai un'eccezione */
    fun build(fields: Map<String, Any?>): String {
        val parts = ArrayList<String>()
        for ((k, v) in fields) {
            val j = try { value(v) } catch (_: Exception) { null } ?: continue
            if (k.isEmpty()) continue
            parts.add(quote(k) + ":" + j)
        }
        while (parts.isNotEmpty() && 2 + parts.sumOf { it.length } + parts.size - 1 > MAX) parts.removeAt(parts.size - 1)
        return "{" + parts.joinToString(",") + "}"
    }

    /**
     * Voci in ordine: memoria (MB liberi, MB totali, memoria bassa), video in corso dalle statistiche del lettore [st]
     * (risoluzione, fps, kbps, codec, decodifica hw/sw, fotogrammi persi, blocchi nell'ultima ora, formato, motore), rete
     * (tipo, potenza del Wi-Fi in dBm), classe della linea e del dispositivo. [availMem]/[totalMem] in byte, ≤ 0 = non si sa.
     */
    fun fields(availMem: Long, totalMem: Long, low: Boolean?, st: JSONObject?, net: String?, rssi: Int, line: String?, dev: String?): LinkedHashMap<String, Any?> {
        val m = LinkedHashMap<String, Any?>()
        if (availMem > 0) m["fm"] = availMem / MB
        if (totalMem > 0) m["tm"] = totalMem / MB
        if (low != null) m["lo"] = low
        if (st != null) {
            m["res"] = str(st, "res")
            num(st, "fps")?.let { if (it > 0) m["fps"] = Math.round(it) }
            num(st, "bitrate")?.let { if (it > 0) m["br"] = Math.round(it / 1000.0) }
            m["c"] = str(st, "codec")
            m["d"] = str(st, "dec")
            num(st, "dropped")?.let { if (it >= 0) m["dr"] = Math.round(it) }
            num(st, "stallsH")?.let { if (it >= 0) m["st"] = Math.round(it) }
            m["f"] = str(st, "fmt")
            m["e"] = str(st, "engine")
        }
        m["n"] = net
        if (rssi in -120..-1) m["r"] = rssi
        m["l"] = line
        m["v"] = dev
        return m
    }

    private fun str(o: JSONObject, k: String): String? = (try { o.opt(k) } catch (_: Exception) { null }) as? String
    private fun num(o: JSONObject, k: String): Double? =
        ((try { o.opt(k) } catch (_: Exception) { null }) as? Number)?.toDouble()?.takeIf { !it.isNaN() && !it.isInfinite() }

    private fun value(v: Any?): String? = when (v) {
        null -> null
        is Boolean -> if (v) "1" else "0"
        is Int, is Long, is Short, is Byte -> v.toString()
        is Float, is Double -> {
            val d = (v as Number).toDouble()
            when {
                d.isNaN() || d.isInfinite() -> null
                d == Math.rint(d) && Math.abs(d) < 1e15 -> d.toLong().toString()
                else -> (Math.round(d * 10) / 10.0).toString()
            }
        }
        is String -> {
            var s = AskArgs.clean(v, MAX_STR)
            if (s.isNotEmpty() && Character.isHighSurrogate(s.last())) s = s.dropLast(1)
            if (s.isEmpty()) null else quote(s)
        }
        else -> null
    }

    private fun quote(s: String): String {
        val b = StringBuilder(s.length + 2).append('"')
        for (ch in s) {
            when {
                ch == '"' -> b.append("\\\"")
                ch == '\\' -> b.append("\\\\")
                ch < ' ' || ch == ' ' || ch == ' ' -> b.append(String.format("\\u%04x", ch.code))
                else -> b.append(ch)
            }
        }
        return b.append('"').toString()
    }
}
