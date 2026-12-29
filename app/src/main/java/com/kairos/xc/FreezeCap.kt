package com.kairos.xc

/**
 * 4.1.0 «immagine ferma o nera: altra versione, poi Canale non disponibile» (17 dicembre 2026). Un cliente con la 4.0.9 vedeva i canali
 * Sky Cinema neri: il canale «partiva» ma l'immagine restava ferma, e su un canale non UHD l'app usava ancora la scala lunga dei rimedi
 * (8 secondi per accorgersene, poi ricariche): il cliente chiudeva da solo. Ora, in diretta, dopo [FREEZE_SEC] secondi di immagine ferma
 * un'altra versione dello stesso canale (una volta per canale scelto); se si ferma ancora, il messaggio «Canale non disponibile».
 * Logica pura, provata in FreezeCapTest.
 */
object FreezeCap {
    val FREEZE_SEC: Int get() = Regole.i(Reg.CAP_FREEZE) // 4
    /** 4.1.2: dopo tanto di visione buona dal cambio di versione, un'immagine ferma conta di nuovo come la prima (non subito il messaggio) */
    const val FRESH_MS = 120_000L

    /**
     * "other" = prova un'altra versione (o, se non ce n'è, ricarica una volta), "stop" = canale non disponibile.
     * [otherTried] = per questo canale è già stato fatto il cambio; [sinceOtherMs] = da quanto (millisecondi)
     */
    fun decide(otherTried: Boolean, sinceOtherMs: Long = 0L): String = if (otherTried && sinceOtherMs < FRESH_MS) "stop" else "other"

    /** 4.1.13: prima del messaggio si passa a VLC? Con «ExoPlayer» scelto (a mano o da Velocizza) non sulle chiavette da 1 GB: VLC vuole più memoria */
    fun vlc(engine: String, ramMb: Int): Boolean = engine == "auto" || (engine == "exo" && ramMb !in 1..1100)
}
