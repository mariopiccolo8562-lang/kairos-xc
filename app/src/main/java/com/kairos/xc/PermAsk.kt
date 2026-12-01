package com.kairos.xc

/**
 * La finestra «Aggiornamenti automatici», con cui l'app chiede per sé il permesso «Installa app sconosciute»
 * (1 dicembre 2026, il titolare: «la questione dei permessi te li chiede troppe volte»). Se sul dispositivo c'è un Kairos Store
 * che installa gli aggiornamenti, il permesso ce l'ha già lui: l'app non lo chiede più. Senza Store resta come prima,
 * al più una volta a settimana.
 */
object PermAsk {
    const val EVERY_MS = 7 * 86_400_000L

    fun due(canInstall: Boolean, storeInstalls: Boolean, lastAsk: Long, now: Long): Boolean =
        !canInstall && !storeInstalls && now - lastAsk > EVERY_MS
}
