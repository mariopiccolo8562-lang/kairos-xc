package com.kairos.xc

/**
 * Pannello spostabile solo verso domini conosciuti (3.5.0, dicembre 2026). Logica pura (PanelHostsTest).
 *
 * Il pannello può indicare un nuovo indirizzo per sé stesso («serverUrl» nelle impostazioni dello stato). Prima bastava che fosse
 * https e rispondesse a /api/player/ping: chi avesse controllato una risposta del pannello avrebbe potuto dirottare tutte le TV.
 * Ora l'indirizzo nuovo si accetta solo se il suo dominio è nella lista compilata nell'app (BuildConfig.PANEL_HOSTS, dalla
 * variabile del repository KAIROS_PANEL_HOSTS più i domini di KAIROS_SERVER_URL e KAIROS_SERVER_URL_OLD): valgono anche i
 * sottodomini. Nessun nome di persona nel codice: i domini stanno nelle variabili del repository.
 */
object PanelHosts {
    fun parse(csv: String): List<String> =
        csv.split(',').map { it.trim().lowercase().removePrefix("https://").removePrefix("http://").substringBefore('/').substringBefore(':') }
            .filter { it.isNotEmpty() && it.contains('.') }.distinct()

    /** [url] va bene come indirizzo del pannello: https, senza percorso, dominio nella lista o sotto uno della lista */
    fun allowed(url: String, hosts: List<String>): Boolean {
        val u = url.trim().trimEnd('/')
        if (!u.startsWith("https://")) return false
        val rest = u.removePrefix("https://")
        if (rest.contains('/') || rest.contains('?') || rest.contains('#') || rest.contains('@')) return false
        val host = rest.substringBefore(':').lowercase()
        if (host.isEmpty()) return false
        val port = rest.substringAfter(':', "")
        if (port.isNotEmpty() && (port.toIntOrNull() == null || port.toInt() !in 1..65535)) return false
        return hosts.any { h -> host == h || host.endsWith(".$h") }
    }

    fun allowed(url: String, csv: String): Boolean = allowed(url, parse(csv))
}
