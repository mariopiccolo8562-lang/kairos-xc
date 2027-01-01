package com.kairos.xc

import org.json.JSONObject

/**
 * 4.1.12 (18 dicembre 2026; il titolare: «controlla perché alcuni nonostante siano nel menu non gli arriva l'aggiornamento»).
 * A che punto è l'aggiornamento su questa TV, mandato al pannello a ogni battito («upd»): prima il pannello vedeva solo
 * «versione vecchia» e non il perché. Nessun indirizzo, nessun dato del cliente: solo uno stato da un elenco chiuso, la versione
 * attesa, quante volte il download non è riuscito, un motivo breve (da un elenco chiuso), lo spazio libero in MB e l'ora.
 *
 * Stati: dl = sta scaricando · dlerr = download non riuscito (why: rete, spazio, file, firma, http) · ready = scaricata, si
 * aspetta che il cliente esca dall'app o prema «Installa» · ask = schermata «Installa» di Android aperta · perm = manca il
 * permesso «Installa app sconosciute» · paused = rimandato perché il cliente guarda un canale · wait = non scarica da sola
 * (dati mobili o scaricamento automatico spento) · blocked = aggiornamenti «Bloccati» dal pannello · nocheck = il file degli
 * aggiornamenti non si raggiunge. Vuoto = niente da aggiornare.
 */
object UpdState {
    val STATES = setOf("dl", "dlerr", "ready", "ask", "perm", "paused", "wait", "blocked", "nocheck")
    val WHY = setOf("", "rete", "spazio", "file", "firma", "http", "dati", "spento", "da sola")
    @Volatile var st = ""; private set
    @Volatile var why = ""; private set
    @Volatile var ver = ""; private set
    @Volatile var fails = 0; private set
    @Volatile var at = 0L; private set

    @Synchronized fun set(s: String, v: String = ver, w: String = "") {
        if (s !in STATES) return
        val ww = if (w in WHY) w else ""
        if (v != ver) fails = 0
        if (s == "dlerr") fails++
        if (s != st || ww != why || v != ver) at = System.currentTimeMillis()
        st = s; why = ww; ver = v
    }

    @Synchronized fun clear() { st = ""; why = ""; ver = ""; fails = 0; at = 0L }

    /** motivo breve di un download non riuscito, dal messaggio dell'errore (mai il messaggio stesso: può contenere un indirizzo) */
    fun whyOf(e: Throwable): String {
        val m = (e.message ?: "").lowercase()
        return when {
            "enospc" in m || "no space" in m || "spazio" in m -> "spazio"
            "firm" in m || "chiave" in m -> "firma"
            "apk" in m || "danneggiat" in m || "corrisponde" in m || "versione" in m -> "file"
            "http " in m || "404" in m -> "http"
            else -> "rete"
        }
    }

    /** che cosa legge il cliente mentre si scarica: [pct] 0-99, 100 = pronta, meno di 0 = si è fermata per [why] (1 gennaio 2027: senza, sembrava bloccata) */
    fun screen(pct: Int, why: String = ""): String = when {
        pct >= 100 -> "Versione nuova pronta: premi «Installa»."
        pct >= 0 -> "Sto scaricando la versione nuova: $pct%. Poi premi «Installa»."
        else -> "Lo scaricamento si è fermato: " + when (why) {
            "spazio" -> "manca spazio sulla TV. Libera un po' di spazio"
            "rete" -> "la connessione non ce l'ha fatta. Controlla Internet"
            "http" -> "il file adesso non risponde. Aspetta un minuto"
            else -> "il file arrivato non è buono. Si riscarica da capo"
        } + ", poi premi «Aggiorna ora»."
    }

    fun freeMb(): Long = try { App.I.cacheDir.usableSpace / (1024L * 1024L) } catch (_: Throwable) { -1L }

    fun json(): JSONObject? = if (st.isEmpty()) null else
        JSONObject().put("st", st).put("v", ver.take(20)).put("n", fails).put("why", why).put("t", at).put("free", freeMb())
}
