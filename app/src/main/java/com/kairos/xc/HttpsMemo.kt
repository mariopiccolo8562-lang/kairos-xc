package com.kairos.xc

import java.util.concurrent.ConcurrentHashMap

/**
 * Memoria della prova https per origine (6 dicembre 2026, sera). Logica pura, senza Android: la provano le prove JVM (HttpsMemoTest).
 *
 * Modalità «auto» (vedi [NetPolicy]): per un server delle linee in `http://` si prova UNA volta il gemello https; l'esito si
 * ricorda per l'origine del gemello ([NetPolicy.httpsKey]: schema + host + porta): https valido per 24 ore, non valido per 6 ore.
 * Così l'avvio non rallenta e non c'è un doppio tentativo a ogni richiesta. La memoria resta anche a app chiusa (Store, con il
 * nome del server in impronta come per i «server in pausa»).
 *
 * Correzioni dopo le revisioni (6 dicembre 2026, sera):
 * - un «https valido» scaduto vale ancora per lettori e immagini ([line]) finché una prova nuova non dice «no»: prima, alla scadenza,
 *   il primo canale andava in chiaro con utente e password nel percorso;
 * - la prova della radice (lettori e immagini) scrive solo se non si sa niente ([putIfUnknown]): non copre la prova vera di Http.open;
 * - dopo un flusso https rotto si prova l'http «senza ricordare» ([tryClear]); il «no» si ricorda solo se in http lo stesso
 *   flusso parte ([clearWorked]). Un canale spento dal fornitore non spegne più l'https di tutto il server.
 */
object HttpsMemo {
    const val OK_MS = 24 * 60 * 60_000L
    const val KO_MS = 6 * 60 * 60_000L
    /** quanto dura la prova dell'http «senza ricordare» dopo un flusso https rotto */
    const val TRY_MS = 90_000L
    /** prova della radice senza un esito chiaro (porta chiusa, tempo scaduto, pagina web): non si ripete prima di 30 minuti */
    const val ROOT_RETRY_MS = 30 * 60_000L

    /** valore salvato: «1:scadenza» (https valido) o «0:scadenza» (https non valido) */
    fun encode(ok: Boolean, now: Long): String = (if (ok) "1:" else "0:") + (now + if (ok) OK_MS else KO_MS)

    /** esito ancora valido di un valore salvato: true / false, null se vuoto, rotto o scaduto */
    fun read(stored: String, now: Long): Boolean? {
        val until = until(stored) ?: return null
        if (now >= until) return null
        return last(stored)
    }

    /** ultimo esito salvato anche se scaduto: true / false, null se vuoto o rotto */
    fun last(stored: String): Boolean? {
        if (until(stored) == null) return null
        return when (stored[0]) { '1' -> true; '0' -> false; else -> null }
    }

    private fun until(stored: String): Long? = if (stored.indexOf(':') != 1) null else stored.substring(2).toLongOrNull()

    /**
     * Quaderno degli esiti. [load]/[save] = dove si salvano (Store nell'app; niente nelle prove), [clock] = ora (finta nelle prove).
     * Le chiavi sono quelle di [NetPolicy.httpsKey]: indirizzi diversi dello stesso server condividono l'esito.
     */
    class Book(
        private val load: (String) -> String = { "" },
        private val save: (String, String) -> Unit = { _, _ -> },
        private val clock: () -> Long = { System.currentTimeMillis() },
    ) {
        private val mem = ConcurrentHashMap<String, String>()
        /** prove dell'http «senza ricordare»: origine → (indirizzo del flusso rotto, scadenza) */
        private val tries = ConcurrentHashMap<String, Pair<String, Long>>()
        /** prove della radice senza esito: origine → quando */
        private val roots = ConcurrentHashMap<String, Long>()
        /** 3.5.2: prima prova https di Http.open caduta per lettura scaduta (443 muta nella stretta di mano TLS): origine → quando */
        private val slows = ConcurrentHashMap<String, Long>()

        private fun stored(k: String): String = mem[k] ?: (try { load(k) } catch (_: Exception) { "" }).also { mem[k] = it }

        /** esito ricordato per il server di [url]: true / false, null se non si sa (mai provato o scaduto) */
        fun get(url: String): Boolean? {
            val k = NetPolicy.httpsKey(url)
            if (k.isEmpty()) return null
            return read(stored(k), clock())
        }

        /** ultimo esito salvato per il server di [url], anche se scaduto */
        fun last(url: String): Boolean? {
            val k = NetPolicy.httpsKey(url)
            if (k.isEmpty()) return null
            return HttpsMemo.last(stored(k))
        }

        /** ricorda l'esito della prova https per il server di [url] */
        fun put(url: String, ok: Boolean) {
            val k = NetPolicy.httpsKey(url)
            if (k.isEmpty()) return
            val v = encode(ok, clock())
            mem[k] = v
            try { save(k, v) } catch (_: Exception) {}
        }

        /** come [put], ma solo se per il server non si sa niente (prova della radice: la prova vera di Http.open vince sempre) */
        fun putIfUnknown(url: String, ok: Boolean): Boolean {
            if (get(url) != null) return false
            put(url, ok)
            return true
        }

        /**
         * Esito per lettori e immagini: false durante la prova dell'http ([tryClear]); poi quello valido; scaduto, vale ancora un
         * «https valido» (si resta in https finché una prova nuova non dice «no»); null se non si sa.
         */
        fun line(url: String): Boolean? {
            if (trying(url)) return false
            return get(url) ?: if (last(url) == true) true else null
        }

        /** il flusso https di [url] si è rotto: per [TRY_MS] il server va in http, senza ricordare niente */
        fun tryClear(url: String) {
            val k = NetPolicy.httpsKey(url)
            if (k.isNotEmpty()) tries[k] = url to clock() + TRY_MS
        }

        /** il server di [url] è nella prova dell'http «senza ricordare» */
        fun trying(url: String): Boolean {
            val k = NetPolicy.httpsKey(url)
            if (k.isEmpty()) return false
            val t = tries[k] ?: return false
            if (clock() < t.second) return true
            tries.remove(k, t)
            return false
        }

        /**
         * [url] è partito: se era proprio il flusso rotto in https e si è aperto in http durante la prova, l'https di questo server
         * non va (si ricorda «no» per 6 ore). true = ricordato. Un altro canale dello stesso server non conta.
         */
        fun clearWorked(url: String): Boolean {
            val k = NetPolicy.httpsKey(url)
            if (k.isEmpty()) return false
            val t = tries[k] ?: return false
            if (clock() >= t.second || t.first != url) return false
            tries.remove(k, t)
            put(url, false)
            return true
        }

        /** la prova della radice per il server di [url] si può fare (mai fatta senza esito negli ultimi [ROOT_RETRY_MS]) */
        fun rootDue(url: String): Boolean {
            val k = NetPolicy.httpsKey(url)
            if (k.isEmpty()) return false
            val at = roots[k] ?: return true
            return clock() - at >= ROOT_RETRY_MS
        }

        /**
         * 3.5.2: la prima prova https di Http.open per il server di [url] si può fare? No per [ROOT_RETRY_MS] dopo una prova caduta
         * per lettura scaduta ([firstSlow]): altrimenti ogni lista, giorno di guida e sync aspettava di nuovo tutto il tempo di
         * lettura di chi chiama (fino a 120 s). Intanto la prova della radice (lettura corta) decide e scrive l'esito.
         */
        fun firstDue(url: String): Boolean {
            val k = NetPolicy.httpsKey(url)
            if (k.isEmpty()) return false
            val at = slows[k] ?: return true
            val now = clock()
            if (at > now || now - at >= ROOT_RETRY_MS) { slows.remove(k, at); return true }
            return false
        }

        /** la prima prova https di Http.open per il server di [url] è caduta adesso per lettura scaduta (vedi [firstDue]) */
        fun firstSlow(url: String) {
            val k = NetPolicy.httpsKey(url)
            if (k.isNotEmpty()) slows[k] = clock()
        }

        /** la prova della radice per il server di [url] è partita adesso */
        fun rootTried(url: String) {
            val k = NetPolicy.httpsKey(url)
            if (k.isNotEmpty()) roots[k] = clock()
        }

        /** indirizzo da usare in «auto» per lettori e immagini (vedi [line] e [NetPolicy.pick]); con «solo https» resta com'è */
        fun pick(url: String, httpsOnly: Boolean = NetPolicy.httpsOnly): String = NetPolicy.pick(url, line(url), httpsOnly)
    }
}
