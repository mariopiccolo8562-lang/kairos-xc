package com.kairos.xc

/**
 * 4.1.0 «immagine ferma o nera: altra versione, poi Canale non disponibile» (17 dicembre 2026). Un cliente con la 4.0.9 vedeva i canali
 * Sky Cinema neri: il canale «partiva» ma l'immagine restava ferma, e su un canale non UHD l'app usava ancora la scala lunga dei rimedi
 * (8 secondi per accorgersene, poi ricariche): il cliente chiudeva da solo. Ora, in diretta, dopo [FREEZE_SEC] secondi di immagine ferma
 * un'altra versione dello stesso canale (una volta per canale scelto); se si ferma ancora, il messaggio «Canale non disponibile».
 * Logica pura, provata in FreezeCapTest.
 */
object FreezeCap {
    const val FREEZE_SEC = 4

    /** "other" = prova un'altra versione, "stop" = canale non disponibile */
    fun decide(otherTried: Boolean): String = if (otherTried) "stop" else "other"
}
