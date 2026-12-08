package com.kairos.xc

import java.net.UnknownHostException
import java.net.UnknownServiceException

/**
 * Politica della rete (3.5.0, dicembre 2026). Logica pura, senza Android: la provano le prove JVM (NetPolicyTest, HttpsMemoTest).
 *
 * 6 dicembre 2026, sera (prova sulla TV del titolare): «niente chiaro per tutti» lasciava senza canali tanti clienti, perché molti
 * server delle linee (fornitori terzi) NON hanno un https valido sulla 443 (certificato intestato a un altro nome, o la 443 chiede
 * un certificato cliente e risponde 400). Le altre app Kairos vanno sia in http sia in https. Ora:
 * - il sistema permette il chiaro (network_security_config.xml e Manifest `usesCleartextTraffic=true`): la politica la fa il codice;
 * - modalità «auto» (di serie) per i server delle LINEE: https se il server lo ha valido (certificato verificato dal sistema, la
 *   prova la fa Http e il risultato si ricorda per origine in [HttpsMemo]), altrimenti l'indirizzo http così come lo dà il pannello
 *   (porta compresa). Un indirizzo già https resta https. I redirect da https a http dei server delle linee si seguono;
 * - modalità «solo https» per cliente: campo `httpsOnly: true` nello stato di register ([httpsOnly], assente = false). Come la 3.5.0
 *   di prima: senza schema o `http://` → https ([upgrade]), un http rimasto si rifiuta con [CLEAR_MSG], redirect verso http rifiutati;
 * - SEMPRE https, in tutte e due le modalità: pannello Kairos Control, aggiornamenti dell'app, rekey (Http.open con `strict`).
 *
 * Il vecchio campo `allowHttp` si legge ancora (compatibilità con i pannelli che lo mandano) ma non decide più niente: con «auto» il
 * chiaro passa già dove serve.
 */
object NetPolicy {
    /** il pannello vuole SOLO https per questo dispositivo (campo `httpsOnly` dello stato; false se il pannello non lo manda) */
    @Volatile var httpsOnly = false
    /** campo `allowHttp` dello stato, letto per compatibilità: dal 6 dicembre 2026 (sera) non decide più niente, vedi [httpsOnly] */
    @Volatile var allowHttp = false

    const val CLEAR_MSG = "Questa lista è in chiaro (http): chiedi al fornitore l'indirizzo https."
    /** porta tipica del chiaro Xtream: passando a https si toglie (443 di serie) */
    private val CLEAR_PORTS = setOf(80, 8080, 8000, 8880, 2082, 2086, 25461)

    fun isClear(u: String): Boolean = u.trim().startsWith("http://", ignoreCase = true)
    fun isSecure(u: String): Boolean = u.trim().startsWith("https://", ignoreCase = true)

    /**
     * Indirizzo di un server delle linee nella forma del pannello. Già https → resta. «solo https»: senza schema o `http://` →
     * https ([upgrade]). «auto»: `http://` resta com'è (porta compresa), senza schema → `http://…`; poi a ogni richiesta [pick]
     * sceglie il gemello https se la prova lo ha trovato valido.
     */
    fun fix(u: String, httpsOnly: Boolean = this.httpsOnly): String {
        val t = u.trim()
        return when {
            t.isEmpty() -> t
            isSecure(t) -> t
            isClear(t) -> if (httpsOnly) upgrade(t) else t
            else -> if (httpsOnly) upgrade("http://$t") else "http://$t"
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

    /**
     * Modalità «auto»: l'indirizzo da usare davvero. [verdict] = esito ricordato della prova https per l'origine (true valido,
     * false no, null non si sa). Solo un `http://` con https valido cambia (nel suo gemello [upgrade]); tutto il resto resta.
     */
    fun pick(u: String, verdict: Boolean?, httpsOnly: Boolean = this.httpsOnly): String =
        if (!httpsOnly && isClear(u) && verdict == true) upgrade(u) else u

    /** chiave della memoria https: origine (schema + host + porta) del gemello https di [u], vedi [PortalCands.key] */
    fun httpsKey(u: String): String {
        val up = upgrade(u)
        if (!isSecure(up)) return ""
        val rest = up.trim().substring("https://".length)
        val end = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }.let { if (it < 0) rest.length else it }
        return PortalCands.key("https://" + rest.substring(0, end).substringAfter('@'))
    }

    /**
     * Il chiaro può passare? Mai verso pannello / aggiornamenti / rekey ([strict]) e mai con «solo https»; con «auto» sì, verso i
     * server delle linee.
     */
    fun clearOk(strict: Boolean, httpsOnly: Boolean = this.httpsOnly): Boolean = !strict && !httpsOnly

    /** un redirect si segue se non scende da https a http, oppure se il chiaro è permesso ([clearOk]: «auto», server delle linee) */
    fun redirectOk(from: String, to: String, clearOk: Boolean = false): Boolean = clearOk || !(isSecure(from) && isClear(to))

    /**
     * Risposta del gemello https. 495/496/497 (errori del certificato di nginx) = https non valido. Alla PRIMA prova ([first])
     * valgono «no» anche 400 (es. «No required SSL certificate was sent»: la 443 chiede un certificato cliente), 404 (sulla 443
     * c'è un altro sito) e 5xx: meglio l'http del pannello, che le altre app usano già. Tutto il resto è una risposta vera.
     */
    fun httpsAnswer(code: Int, first: Boolean, body: String = ""): Boolean = when {
        code in 495..497 -> false
        code == 400 && (body.contains("SSL", ignoreCase = true) || body.contains("certificate", ignoreCase = true)) -> false
        first && (code == 400 || code == 404 || code >= 500) -> false
        else -> code in 100..599
    }

    /**
     * Il server delle linee risponde con una pagina web (text/html)? Liste M3U, API Xtream (player_api, get.php), guide XMLTV non
     * sono mai pagine: sulla 443 c'è un altro sito (pagina del fornitore, dominio parcheggiato, CDN davanti alla 80). Vale come
     * risposta sbagliata. Dopo le revisioni (6 dicembre 2026, sera) per tutti i percorsi, non solo `.php` (es. `/lista.m3u`):
     * sbagliare in questa direzione vuol dire solo restare sull'http del pannello. [url] resta per chi lo passa già.
     */
    @Suppress("UNUSED_PARAMETER")
    fun wrongPage(url: String, contentType: String?): Boolean = (contentType ?: "").trim().startsWith("text/html", ignoreCase = true)

    /**
     * Risposta buona di un server delle linee a una richiesta di Http.open (liste, API, guide): come la prima prova di
     * [httpsAnswer] (niente 400, 404, 5xx, errori del certificato) e non una pagina web ([wrongPage]).
     */
    fun lineAnswer(url: String, code: Int, contentType: String?): Boolean = httpsAnswer(code, first = true) && !wrongPage(url, contentType)

    /**
     * Prova della radice `https://server/` (lettori e immagini, che non passano da Http.open). Più stretta della prova vera:
     * true solo con una risposta vera che non è una pagina web; false solo se il certificato o la 443 dicono chiaramente «no»
     * (495/496/497, 400 «No required SSL certificate»); null = non si sa (404, 5xx, pagina web: decide la prova vera della lista).
     */
    fun rootAnswer(code: Int, contentType: String?, body: String = ""): Boolean? = when {
        code in 495..497 -> false
        code == 400 && (body.contains("SSL", ignoreCase = true) || body.contains("certificate", ignoreCase = true)) -> false
        httpsAnswer(code, first = true) && !(contentType ?: "").trim().startsWith("text/html", ignoreCase = true) -> true
        else -> null
    }

    /**
     * Errore della prova della radice: false per un errore TLS (certificato autofirmato, intestato a un altro nome, 443 che
     * chiede un certificato cliente) e, dalla 3.5.2, anche per la 443 che rifiuta la connessione o non risponde in tempo: così
     * si ricorda «no» e il server resta in http senza riprovare a ogni logo. Nome non trovato o rete assente = null (non si sa).
     */
    fun rootError(t: Throwable?): Boolean? {
        var e = t
        var n = 0
        while (e != null && n++ < 8) {
            if (e is javax.net.ssl.SSLException) return false
            if (e is java.net.UnknownHostException || e is java.net.NoRouteToHostException) return null
            if (e is java.net.ConnectException) return if ((e.message ?: "").contains("unreachable", ignoreCase = true)) null else false
            if (e is java.net.SocketTimeoutException) return false
            e = e.cause
        }
        return null
    }

    /**
     * Errore durante la prova https: null = non si sa (nome del server non trovato: anche l'http fallirebbe, non si ricorda
     * niente); false = https non valido (TLS, certificato, nome sbagliato nel certificato, porta chiusa, tempo scaduto).
     */
    fun httpsError(t: Throwable?): Boolean? = if (dnsError(t)) null else false

    /**
     * 3.5.2: tempo di lettura della PRIMA prova https di Http.open. Vale per tutta quella connessione (su Android
     * HttpURLConnection è OkHttp: cambiare readTimeout dopo il codice di risposta non tocca il socket già aperto), per questo
     * una prima prova riuscita si chiude e la richiesta si rifà col tempo pieno di chi chiama ([reopenFull]). Senza, una 443 muta nella stretta di mano TLS teneva le liste ferme 90-120 s prima di passare
     * all'http. Un po' più della connessione corta (4 s): così [probeNo]/[probeSlow], che confrontano il tempo passato con
     * questo valore, distinguono ancora una connessione scaduta («no») da una lettura scaduta (prova della radice).
     */
    const val FIRST_READ_MS = 6_000

    fun firstReadMs(first: Boolean, readMs: Int): Int = if (first) minOf(readMs, FIRST_READ_MS) else readMs

    /**
     * 3.5.2: la prima prova https ([first]) ha risposto bene con la lettura corta [probeReadMs]; true = quella connessione si
     * chiude e la stessa richiesta (solo GET senza corpo, ripetibile) si rifà in https col tempo di lettura [readMs] di chi chiama,
     * così il corpo di una lista o di una guida che arriva a pezzi lenti non cade a metà. Solo la prima volta per quel server:
     * poi l'esito è ricordato e la lettura è già piena. Se la lettura corta è già quella di chi chiama non serve rifarla.
     */
    fun reopenFull(first: Boolean, probeReadMs: Int, readMs: Int): Boolean = first && probeReadMs < readMs

    /**
     * 3.5.2: la prima prova https di Http.open è fallita con [t] dopo [elapsedMs]; [readMs] = tempo di lettura di chi chiama.
     * true = si ricorda «https no» (6 h). Non per un nome non trovato ([httpsError] null) e non per un tempo di LETTURA scaduto
     * (connessione aperta, server solo lento a rispondere: EPG, liste grandi): lì l'https c'è, l'http farebbe lo stesso.
     * Un tempo di CONNESSIONE scaduto (443 muta, corta: 4 s) arriva prima di [readMs] e resta «no».
     */
    fun probeNo(t: Throwable?, elapsedMs: Long, readMs: Int): Boolean {
        if (httpsError(t) != false) return false
        var e = t
        var n = 0
        while (e != null && n++ < 8) {
            if (e is java.net.SocketTimeoutException) return elapsedMs < readMs
            e = e.cause
        }
        return true
    }

    /**
     * 3.5.2: la prima prova https di Http.open è caduta per tempo di LETTURA scaduto ([elapsedMs] >= [readMs]): connessione TCP
     * aperta ma nessuna risposta (anche la stretta di mano TLS appesa). Non si ricorda «no» ([probeNo]) ma il server non rifà la
     * prima prova per 30 minuti (HttpsMemo.Book.firstDue) e parte la prova della radice, con lettura corta, che scrive l'esito.
     */
    fun probeSlow(t: Throwable?, elapsedMs: Long, readMs: Int): Boolean {
        if (httpsError(t) != false) return false
        var e = t
        var n = 0
        while (e != null && n++ < 8) {
            if (e is java.net.SocketTimeoutException) return elapsedMs >= readMs
            e = e.cause
        }
        return false
    }

    /** l'errore viene dal blocco del chiaro («CLEARTEXT communication … not permitted», o il rifiuto di «solo https») */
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
