package com.kairos.xc

/**
 * Server candidati di una playlist (6 dicembre 2026), senza Android: provato in PortalCandsTest.
 *
 * Il pannello dà host + alts; prima l'app usava solo quelli, con lo schema e la porta scritti lì (di solito http:8080).
 * Ora, per ogni server «http://host:8080», si aggiunge come ULTIMO candidato il gemello «https://host» (porta 443, lo stesso
 * motore dietro Caddy): se l'operatore chiude la porta 8080 o taglia il traffico in chiaro, il passo «server» della scala dei
 * rimedi lo prova da solo. Con la politica «niente chiaro» del pannello ([complete] con cleartextOk = false) i server http
 * spariscono e restano solo gli https: i gemelli (di tutti gli http, qualunque porta) e quelli già https.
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

    private fun portOf(origin: String): Int {
        val t = origin.trim().trimEnd('/')
        val m = SCHEME.find(t) ?: return -1
        val rest = t.substring(m.range.last + 1).substringBefore('/')
        val p = if (rest.startsWith("[")) rest.substringAfter("]").removePrefix(":") else rest.substringAfter(':', "")
        return p.toIntOrNull() ?: -1
    }

    /** il gemello https (porta 443) di un server http: null se è già https o non è un indirizzo */
    fun httpsTwin(origin: String): String? {
        if (!isHttp(origin)) return null
        val h = hostOf(origin)
        return if (h.isEmpty()) null else "https://$h"
    }

    /**
     * Elenco finale dei candidati, senza doppioni (vedi [key]): [given] nell'ordine del pannello, poi i gemelli https dei server
     * http:8080 che non ci sono già. Con [cleartextOk] = false i server http escono e i gemelli valgono per tutti gli http.
     * [twinOk] (solo con [cleartextOk] = true, modalità «auto» della 3.5.0): il gemello si aggiunge solo se serve davvero; Portals
     * passa «dell'https di quel server non si sa ancora niente» (Http.twinUseful). Se la prova lo sa rotto il gemello porterebbe
     * il gradino «server» su un indirizzo che non va; se lo sa valido le richieste all'http vanno già in https (doppione).
     */
    fun complete(given: List<String>, cleartextOk: Boolean = true, twinOk: (String) -> Boolean = { true }): List<String> {
        val base = given.filter { it.isNotBlank() }.distinctBy(::key)
        val keep = if (cleartextOk) base else base.filterNot(::isHttp)
        val twins = base.filter { isHttp(it) && (!cleartextOk || portOf(it) == 8080) }.mapNotNull(::httpsTwin)
            .filter { !cleartextOk || try { twinOk(it) } catch (_: Throwable) { true } }
        return (keep + twins).distinctBy(::key)
    }
}
