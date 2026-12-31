package com.kairos.xc

/**
 * La finestra «Aggiornamenti automatici», con cui l'app chiede per sé il permesso «Installa app sconosciute»
 * (1 dicembre 2026, il titolare: «la questione dei permessi te li chiede troppe volte»). Se sul dispositivo c'è un Kairos Store
 * che installa gli aggiornamenti, il permesso ce l'ha già lui: l'app non lo chiede più. Senza Store resta come prima,
 * al più una volta a settimana.
 * 4.1.39 (il titolare: «metti solo Apri, scelta obbligatoria»): si chiede finché il permesso non c'è. [noScreenAt] è la volta in cui il dispositivo
 * non aveva la schermata del permesso: lì si aspetta una settimana. E dopo [MAX] volte aperta senza riuscirci si entra lo stesso, fino alla prossima
 * apertura dell'app: su certe TV quell'interruttore non c'è, e il cliente resterebbe fuori per sempre.
 */
object PermAsk {
    const val EVERY_MS = 7 * 86_400_000L

    const val MAX = 3
    /** volte in cui si è premuto «Apri» da quando l'app è aperta */
    @Volatile var tries = 0

    fun due(canInstall: Boolean, storeInstalls: Boolean, noScreenAt: Long, now: Long, tries: Int = 0): Boolean =
        !canInstall && !storeInstalls && tries < MAX && now - noScreenAt > EVERY_MS
}
