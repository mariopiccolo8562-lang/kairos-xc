package com.kairos.xc

import java.util.concurrent.ConcurrentHashMap

/**
 * Memoria della prova https per origine (6 dicembre 2026, sera). Logica pura, senza Android: la provano le prove JVM (HttpsMemoTest).
 *
 * Modalità «auto» (vedi [NetPolicy]): per un server delle linee in `http://` si prova UNA volta il gemello https; l'esito si
 * ricorda per l'origine del gemello ([NetPolicy.httpsKey]: schema + host + porta): https valido per 24 ore, non valido per 6 ore.
 * Così l'avvio non rallenta e non c'è un doppio tentativo a ogni richiesta. La memoria resta anche a app chiusa (Store, con il
 * nome del server in impronta come per i «server in pausa»).
 */
object HttpsMemo {
    const val OK_MS = 24 * 60 * 60_000L
    const val KO_MS = 6 * 60 * 60_000L

    /** valore salvato: «1:scadenza» (https valido) o «0:scadenza» (https non valido) */
    fun encode(ok: Boolean, now: Long): String = (if (ok) "1:" else "0:") + (now + if (ok) OK_MS else KO_MS)

    /** esito ancora valido di un valore salvato: true / false, null se vuoto, rotto o scaduto */
    fun read(stored: String, now: Long): Boolean? {
        val i = stored.indexOf(':')
        if (i != 1) return null
        val until = stored.substring(2).toLongOrNull() ?: return null
        if (now >= until) return null
        return when (stored[0]) { '1' -> true; '0' -> false; else -> null }
    }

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

        /** esito ricordato per il server di [url]: true / false, null se non si sa (mai provato o scaduto) */
        fun get(url: String): Boolean? {
            val k = NetPolicy.httpsKey(url)
            if (k.isEmpty()) return null
            val s = mem[k] ?: (try { load(k) } catch (_: Exception) { "" }).also { mem[k] = it }
            return read(s, clock())
        }

        /** ricorda l'esito della prova https per il server di [url] */
        fun put(url: String, ok: Boolean) {
            val k = NetPolicy.httpsKey(url)
            if (k.isEmpty()) return
            val v = encode(ok, clock())
            mem[k] = v
            try { save(k, v) } catch (_: Exception) {}
        }

        /** indirizzo da usare in «auto» (vedi [NetPolicy.pick]); con «solo https» resta com'è */
        fun pick(url: String, httpsOnly: Boolean = NetPolicy.httpsOnly): String = NetPolicy.pick(url, get(url), httpsOnly)
    }
}
