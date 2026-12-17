package com.kairos.xc

/**
 * 4.0.7 «al massimo 15 secondi» (17 dicembre 2026). Il titolare: «30 secondi sono tanti, il canale che ha problemi deve far uscire la
 * scritta canale non disponibile e il cliente apre un altro canale, o in alternativa l'app passa da sola su un formato differente»;
 * alla proposta «prima un'altra versione, poi il messaggio, 15 secondi in tutto»: «Sì fallo».
 *
 * Contati da quando il cliente SCEGLIE il canale (non da ogni passo dei rimedi, che prima avevano ognuno i suoi secondi):
 * - a [OTHER_MS] senza immagine: un'altra versione dello stesso canale (FHD invece di UHD, HD…), una volta;
 * - a [CAP_MS] senza immagine: basta, «Canale non disponibile in questo momento. Prova un altro canale» (OK riprova);
 * - canale partito che poi resta in caricamento per [CAP_MS] di fila: lo stesso messaggio (niente rotellina infinita).
 * Logica pura, provata in StartCapTest.
 */
object StartCap {
    const val OTHER_MS = 6_000L
    const val CAP_MS = 15_000L

    /** "" = niente, "other" = prova un'altra versione, "stop" = canale non disponibile */
    fun decide(sincePick: Long, shown: Boolean, otherTried: Boolean, bufferingFor: Long): String = when {
        !shown && sincePick >= CAP_MS -> "stop"
        !shown && sincePick >= OTHER_MS && !otherTried -> "other"
        shown && bufferingFor >= CAP_MS -> "stop"
        else -> ""
    }
}
