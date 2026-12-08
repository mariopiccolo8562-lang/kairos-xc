package com.kairos.xc

/**
 * Server candidati di una playlist (6 dicembre 2026), senza Android: provato in PortalCandsTest.
 *
 * Il pannello dà host + alts, con lo schema e la porta scritti lì (di solito http:8080). Dalla 3.5.2 in «auto» i candidati sono
 * SOLO quelli (il gemello «https://host» non è più una riserva, vedi [complete]). Con la politica «niente chiaro» del pannello
 * ([complete] con cleartextOk = false) i server http spariscono e restano solo gli https: i gemelli (di tutti gli http,
 * qualunque porta) e quelli già https.
 */
object PortalCands {
    private val SCHEME = Regex("^(https?)://", RegexOption.IGNORE_CASE)

    /** chiave di confronto fra server: schema + host + porta in minuscolo, senza la porta se è quella di serie (80 / 443) */
    fun key(origin: String): String {
        val t = origin.trim().trimEnd('/').lowercase()
        val m = SCHEME.find(t) ?: return t
        val scheme = m.groupValues[1]
        var rest = t.substring(m.range.last + 1)
        if (scheme == "http" && rest.endsWith(":80")) rest = rest.dropLast(3)
        if (scheme == "https" && rest.endsWith(":443")) rest = rest.dropLast(4)
        return "$scheme://$rest"
    }

    fun isHttp(origin: String): Boolean = origin.trim().lowercase().startsWith("http://")

    /** host senza schema né porta ("" se non è un indirizzo http/https) */
    fun hostOf(origin: String): String {
        val t = origin.trim().trimEnd('/')
        val m = SCHEME.find(t) ?: return ""
        val rest = t.substring(m.range.last + 1)
        // [indirizzo IPv6]:porta oppure host:porta
        val host = if (rest.startsWith("[")) rest.substringBefore("]") + "]" else rest.substringBefore(':')
        return host.substringBefore('/').lowercase()
    }

    /** il gemello https (porta 443) di un server http: null se è già https o non è un indirizzo */
    fun httpsTwin(origin: String): String? {
        if (!isHttp(origin)) return null
        val h = hostOf(origin)
        return if (h.isEmpty()) null else "https://$h"
    }

    /**
     * Elenco finale dei candidati, senza doppioni (vedi [key]): [given] nell'ordine del pannello.
     * 3.5.2 (8 dicembre 2026): con [cleartextOk] = true («auto», di serie) il gemello https:443 dello stesso host NON entra più fra
     * i server di riserva: nella 3.5.0/3.5.1 il passo «server» poteva passare al gemello, segnare giù l'http che andava e salvarlo
     * come scelta. L'https dello stesso server lo decide già [Http] richiesta per richiesta (HttpsMemo).
     * Con [cleartextOk] = false («Solo https» dal pannello) i server http escono e restano solo gli https: quelli scritti dal pannello
     * e i gemelli di tutti gli http (lì sono l'unico modo di raggiungere quei server, non una riserva in più).
     */
    fun complete(given: List<String>, cleartextOk: Boolean = true): List<String> {
        val base = given.filter { it.isNotBlank() }.distinctBy(::key)
        if (cleartextOk) return base
        val twins = base.filter(::isHttp).mapNotNull(::httpsTwin)
        return (base.filterNot(::isHttp) + twins).distinctBy(::key)
    }

    /**
     * 3.5.2: [chosen] (scelta salvata in Store.setPortalChoice da una 3.5.0/3.5.1) è un gemello https di un server http del
     * pannello e non un server scritto dal pannello: in «auto» va scartata all'avvio.
     */
    fun staleTwin(given: List<String>, chosen: String, cleartextOk: Boolean): Boolean {
        if (!cleartextOk || chosen.isBlank() || isHttp(chosen)) return false
        val k = key(chosen)
        if (given.any { key(it) == k }) return false
        return given.any { isHttp(it) && httpsTwin(it)?.let(::key) == k }
    }
}
