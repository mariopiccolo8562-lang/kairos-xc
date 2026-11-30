package com.kairos.xc

/**
 * Lista vuota dal server (30 novembre 2026, il titolare: «nonostante ci sta la lista, XC e Smarters risultano zero canali, sta
 * succedendo spesso»).
 *
 * Il difetto: quando il server della linea, in un momento di affanno, rispondeva alla richiesta dei canali con una lista vuota
 * (o con una risposta senza canali dentro), l'app la prendeva per buona: cancellava i canali che aveva, segnava le liste come
 * aggiornate e non riprovava per 12 ore. La linea era a posto, ma l'app restava a zero canali, senza nemmeno un avviso.
 *
 * La regola, senza Android (EmptyGuardTest); la applica [Sync]:
 * - una risposta vuota si richiede subito una seconda volta;
 * - canali vuoti e prima c'erano: restano quelli di prima e si riprova più tardi;
 * - canali vuoti e non ce n'erano: si riprova presto (2, 5, 15, 30 minuti), anche restando fermi sulla Home; solo dopo
 *   [LIVE_EMPTY_OK] volte di fila si prende per vero che la linea non ha canali;
 * - film o serie vuoti e prima c'erano: restano quelli di prima; alla [VOD_EMPTY_OK]ª volta di fila si prende per vero.
 */
object EmptyGuard {
    const val LIVE_EMPTY_OK = 6
    const val VOD_EMPTY_OK = 3

    enum class Act { TAKE, KEEP_OLD, RETRY_SOON }

    /**
     * [part] live / vod / series; [had] voci che c'erano; [got] voci arrivate; [emptyRuns] quante volte di fila, questa compresa,
     * il server ha mandato vuota questa parte.
     */
    fun decide(part: String, had: Int, got: Int, emptyRuns: Int): Act = when {
        got > 0 -> Act.TAKE
        part == "live" -> if (had > 0) Act.KEEP_OLD else if (emptyRuns < LIVE_EMPTY_OK) Act.RETRY_SOON else Act.TAKE
        had > 0 && emptyRuns < VOD_EMPTY_OK -> Act.KEEP_OLD
        else -> Act.TAKE
    }

    /** attesa prima di riprovare dopo un errore: corta quando il dispositivo è senza canali, mezz'ora negli altri casi */
    fun waitMs(noChannels: Boolean, fails: Int): Long = if (!noChannels) 30 * 60_000L else when {
        fails <= 1 -> 2 * 60_000L
        fails == 2 -> 5 * 60_000L
        fails == 3 -> 15 * 60_000L
        else -> 30 * 60_000L
    }

    /** la riga che si legge in Impostazioni («Ultimo tentativo non riuscito: …») */
    fun msg(part: String, kept: Boolean): String {
        val what = when (part) { "live" -> "dei canali"; "vod" -> "dei film"; else -> "delle serie" }
        val old = when (part) { "live" -> "i canali"; "vod" -> "i film"; else -> "le serie" }
        return if (kept) "il server ha mandato la lista $what vuota: restano $old di prima" else "il server non ha mandato i canali: riprovo tra poco"
    }
}
