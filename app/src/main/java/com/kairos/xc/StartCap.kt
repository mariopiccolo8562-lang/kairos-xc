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
    // 4.0.8 (il titolare: «15 secondi sono tanti»; scelti 4 e 8: i canali sani partono in 1,5-4 secondi)
    // 4.1.11 (18 dicembre 2026, il titolare: «anche come la Pro per i secondi»): le attese della Kairos Pro (StartGuard 6 e 12 s)
    val OTHER_MS: Long get() = Regole.l(Reg.CAP_OTHER) // 6 s
    val CAP_MS: Long get() = Regole.l(Reg.CAP_STOP) // 12 s

    /**
     * 4.1.3 (17 dicembre 2026; il titolare, sui canali Sky Primafila: «rimane schermo bianco», «ci mette una vita ad aprirlo», «sistemalo
     * tu»): il canale conta come partito solo con un'IMMAGINE vera sullo schermo ([firstFrame]) oppure se è una radio (pronto e senza
     * traccia video: [hasVideo] = false). Prima bastava che il flusso rispondesse («pronto»): un canale senza immagine non arrivava mai
     * agli 8 secondi del messaggio. [hasVideo] = null: tracce non ancora note
     */
    fun shown(firstFrame: Boolean, ready: Boolean, hasVideo: Boolean?): Boolean = firstFrame || (ready && hasVideo == false)

    /** "" = niente, "other" = prova un'altra versione, "stop" = canale non disponibile */
    fun decide(sincePick: Long, shown: Boolean, otherTried: Boolean, bufferingFor: Long): String = when {
        !shown && sincePick >= CAP_MS -> "stop"
        !shown && sincePick >= OTHER_MS && !otherTried -> "other"
        shown && bufferingFor >= CAP_MS -> "stop"
        shown && bufferingFor >= OTHER_MS && !otherTried -> "other" // 4.0.8: anche a metà visione prima l'altra versione (UHD → FHD)
        else -> ""
    }
}
