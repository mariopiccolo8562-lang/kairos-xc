package com.kairos.xc

/**
 * 4.1.25 (prova) «Partite fluide», voce «x.fluid» del pannello (22 dicembre 2026). Il titolare, con 300 mega: «immagine delle partite non
 * sono fluidi ma fanno dei micro scatti». Non è la linea. La TV italiana va a 25 o 50 immagini al secondo, lo schermo delle chiavette resta
 * a 60 Hz: ogni tanto un'immagine si ripete, e sulle panoramiche del campo si vede uno scattino continuo.
 * Con la voce accesa, mentre va un canale IN DIRETTA a schermo intero l'app chiede allo schermo i 50 Hz, se la TV li ha alla risoluzione
 * in uso ([pick]). Solo lì: nei menu e nei film lo schermo resta com'è (un film a 24 immagini a 50 Hz scatterebbe di più), e se il canale
 * risulta a 30 o 60 immagini la richiesta si toglie ([wrongFor]). Entrando e uscendo dal lettore lo schermo cambia modalità (un attimo di
 * nero su molte TV); cambiando canale dentro il lettore no.
 * Nei canali HLS in diretta la velocità resta sempre 1 (sulle linee «normali» prima arrivava a 1,02); la distanza dalla diretta non si
 * tocca. Il TS, il formato di quasi tutti i canali, non è mai stato rincorso: per lui conta solo lo schermo.
 * Spenta (di serie) tutto resta com'era. Al pannello l'app dice a quanti Hz è lo schermo nei menu e se i 50 ci sono ([tag]): è un dato
 * della TV, non un errore. Qui solo le regole, senza Android (FluidTest); lo schermo lo tocca [FluidScreen].
 */
object Fluid {
    /** accesa solo se lo dice il pannello */
    fun on(told: String?): Boolean = told == "on"
    fun now(): Boolean = on(Remote.value("x.fluid"))

    /** la frequenza della TV italiana */
    const val WANT_HZ = 50f
    /** il canale va a 30 o 60 immagini al secondo (non italiano): a 50 Hz scatterebbe più di prima, la richiesta si toglie. 0 = non si sa */
    fun wrongFor(fps: Double): Boolean = fps in 28.0..31.0 || fps in 57.0..61.0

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
