package com.kairos.xc

import java.net.UnknownHostException
import java.net.UnknownServiceException

/**
 * Politica «niente chiaro» (3.5.0, dicembre 2026). Logica pura, senza Android: la provano le prove JVM (NetPolicyTest).
 *
 * Il titolare: app sicura e senza traffico in chiaro. Il sistema non permette più l'http (network_security_config.xml e
 * Manifest `usesCleartextTraffic=false`) e il codice porta da solo gli indirizzi a https:
 * - indirizzo senza schema («dominio:8080» o «dominio») → `https://dominio`: la porta 8080 è quella del chiaro e si toglie,
 *   lo stesso motore risponde in https sulla 443 (Caddy);
 * - indirizzo `http://` → stesso trattamento ([upgrade]), SALVO che il pannello mandi per questo dispositivo il campo
 *   facoltativo `allowHttp: true` nello stato di register (default false, vedi CONTRATTO-STATO.md): allora l'indirizzo
 *   resta com'è. Il chiaro però lo blocca comunque il sistema (Android 6+: non si può cambiare mentre l'app gira), quindi
 *   `allowHttp` serve a UNA cosa: mostrare al cliente il messaggio chiaro [CLEAR_MSG] invece di un errore muto. Solo su
 *   Android 5.1 (nessun blocco di sistema) con `allowHttp` il chiaro passa davvero ([clearPossible]).
 * - redirect da https a http: rifiutati ([redirectOk]), sia in Http.open sia in ExoPlayer (setAllowCrossProtocolRedirects(false)).
 *
 * Perché non un «domain-config» per i soli domini dichiarati dal pannello: il file di sicurezza della rete si legge
 * all'installazione e non si può cambiare mentre l'app gira; i domini delle linee cambiano dal pannello ogni giorno.
 */
object NetPolicy {
    /** il pannello ha concesso il chiaro a questo dispositivo (campo `allowHttp` dello stato; false se il pannello non lo manda) */
    @Volatile var allowHttp = false

    const val CLEAR_MSG = "Questa lista è in chiaro (http): chiedi al fornitore l'indirizzo https."
    /** porta tipica del chiaro Xtream: passando a https si toglie (443 di serie) */
    private val CLEAR_PORTS = setOf(80, 8080, 8000, 8880, 2082, 2086, 25461)

    fun isClear(u: String): Boolean = u.trim().startsWith("http://", ignoreCase = true)
    fun isSecure(u: String): Boolean = u.trim().startsWith("https://", ignoreCase = true)

    /**
     * Indirizzo da usare davvero. Senza schema → https. `http://` → https ([upgrade]) se il chiaro non è concesso, altrimenti
     * resta `http://` (e il sistema lo bloccherà con il messaggio chiaro, salvo Android 5.1).
     */
    fun fix(u: String, allowHttp: Boolean = this.allowHttp): String {
        val t = u.trim()
        return when {
            t.isEmpty() -> t
            isSecure(t) -> t
            isClear(t) -> if (allowHttp) t else upgrade(t)
            else -> upgrade("http://$t")
        }
    }

    /**
     * `http://host:8080/percorso` → `https://host/percorso`: lo stesso motore risponde in https sulla 443 (Caddy). Una porta che
     * non è tra quelle del chiaro resta (es. `:8443`). Un indirizzo già https non si tocca.
     */
    fun upgrade(u: String): String {
        val t = u.trim()
        if (!isClear(t)) return t
        val rest = t.substring("http://".length)
        val end = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }.let { if (it < 0) rest.length else it }
        var auth = rest.substring(0, end)
        val tail = rest.substring(end)
        val colon = auth.lastIndexOf(':')
        if (colon > 0 && !auth.endsWith("]")) {
            val port = auth.substring(colon + 1).toIntOrNull()
            if (port != null && port in CLEAR_PORTS) auth = auth.substring(0, colon)
        }
        return "https://$auth$tail"
    }

    /** un redirect si segue solo se non scende da https a http */
    fun redirectOk(from: String, to: String): Boolean = !(isSecure(from) && isClear(to))

    /** con `allowHttp` il chiaro passa davvero solo dove il sistema non lo blocca (Android 5.1, API 22) */
    fun clearPossible(allowHttp: Boolean, sdk: Int): Boolean = allowHttp && sdk < 23

    /** l'errore viene dal blocco del chiaro del sistema («CLEARTEXT communication … not permitted») */
    fun cleartextError(t: Throwable?): Boolean {
        var e = t
        var n = 0
        while (e != null && n++ < 8) {
            if (e is UnknownServiceException) return true
            val m = e.message ?: ""
            if (m.contains("CLEARTEXT", ignoreCase = true) || m.contains("Cleartext", ignoreCase = false)) return true
            e = e.cause
        }
        return false
    }

    /** l'errore è «nome del server non trovato» (DNS): serve a DnsShield.noteFail anche dal lettore */
    fun dnsError(t: Throwable?): Boolean {
        var e = t
        var n = 0
        while (e != null && n++ < 8) {
            if (e is UnknownHostException) return true
            e = e.cause
        }
        return false
    }

    /** nome del server di un indirizzo, vuoto se non si legge */
    fun hostOf(u: String): String = try {
        val t = u.trim()
        val i = t.indexOf("://")
        val rest = if (i >= 0) t.substring(i + 3) else t
        val end = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }.let { if (it < 0) rest.length else it }
        val auth = rest.substring(0, end).substringAfter('@')
        (if (auth.startsWith("[")) auth.substringBefore(']') + "]" else auth.substringBefore(':')).lowercase()
    } catch (_: Exception) { "" }
}
