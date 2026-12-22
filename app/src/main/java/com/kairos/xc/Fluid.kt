package com.kairos.xc

/**
 * 4.1.25 (prova) «Partite fluide», voce «x.fluid» del pannello (22 dicembre 2026). Il titolare, con 300 mega: «immagine delle partite non
 * sono fluidi ma fanno dei micro scatti». Non è la linea. Lette le cause nel lettore:
 *  1. la TV italiana va a 25 o 50 immagini al secondo, lo schermo delle chiavette resta a 60 Hz: ogni tanto un'immagine si ripete, e sulle
 *     panoramiche del campo si vede uno scattino continuo. Con la voce accesa l'app chiede allo schermo i 50 Hz, se la TV li ha alla
 *     risoluzione in uso ([pick]); lo chiede ogni schermata dell'app, così lo schermo cambia una volta sola e non a ogni canale;
 *  2. nei canali HLS in diretta il lettore accelerava e rallentava un po' (fino al 2-3%) per restare attaccato alla diretta: con la voce
 *     accesa la velocità è sempre 1 e la diretta sta [LIVE_OFFSET_MS] indietro. Il TS (il formato di quasi tutti i canali) non è mai
 *     stato rincorso: per lui conta solo il punto 1.
 * Spenta (di serie) tutto resta com'era. Al pannello l'app dice a quanti Hz è lo schermo e se i 50 ci sono ([tag]): è un dato della TV,
 * non un errore. Qui solo le regole, senza Android (FluidTest); lo schermo lo tocca [FluidScreen].
 */
object Fluid {
    /** accesa solo se lo dice il pannello */
    fun on(told: String?): Boolean = told == "on"
    fun now(): Boolean = on(Remote.value("x.fluid"))

    /** la frequenza della TV italiana */
    const val WANT_HZ = 50f
    /** quanto indietro sta la diretta HLS con la voce accesa, anche sulle linee veloci (prima: quello che diceva il fornitore, pochi secondi) */
    const val LIVE_OFFSET_MS = 12_000L

    fun near(a: Float, b: Float): Boolean = kotlin.math.abs(a - b) < 0.6f

    /** fra le frequenze che lo schermo offre alla risoluzione in uso, quella da chiedere; null = i 50 Hz non ci sono, non si chiede niente */
    fun pick(rates: List<Float>, want: Float = WANT_HZ): Float? = rates.firstOrNull { near(it, want) }

    /** per il pannello: «60/50» = schermo a 60 Hz e i 50 ci sono; «60» = solo 60; «50» = già a 50. Vuoto se non si sa */
    fun tag(cur: Float, rates: List<Float>): String {
        if (cur <= 0f) return ""
        val c = Math.round(cur)
        return if (!near(cur, WANT_HZ) && pick(rates) != null) "$c/50" else "$c"
    }
}
