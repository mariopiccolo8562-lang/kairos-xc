package com.kairos.xc

/**
 * 4.1.25 (prova) «Partite fluide», voce «x.fluid» del pannello (22 dicembre 2026). Il titolare, con 300 mega: «immagine delle partite non
 * sono fluidi ma fanno dei micro scatti». Non è la linea. La TV italiana va a 25 o 50 immagini al secondo, lo schermo delle chiavette resta
 * a 60 Hz: ogni tanto un'immagine si ripete, e sulle panoramiche del campo si vede uno scattino continuo.
 * Con la voce accesa, mentre va un canale IN DIRETTA a schermo intero l'app chiede allo schermo i 50 Hz, se la TV li ha alla risoluzione
 * in uso ([pick]). Solo lì: nei menu e nei film lo schermo resta com'è (un film a 24 immagini a 50 Hz scatterebbe di più), e se il canale
 * risulta a 30 o 60 immagini la richiesta si toglie ([kind]). Entrando e uscendo dal lettore lo schermo cambia modalità (un attimo di
 * nero su molte TV). 4.1.27: cambiando canale dentro il lettore resta com'è finché non si sa quante immagini ha il canale nuovo
 * ([FluidFps]); poi cambia, una volta sola, soltanto se quel canale vuole altro.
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
    /** che canale è per lo schermo: non si sa; 25 o 50 immagini al secondo (i 50 Hz vanno bene); 30 o 60 (non italiano: a 50 Hz scatterebbe
     *  più di prima) */
    const val UNKNOWN = 0
    const val RIGHT = 1
    const val WRONG = 2
    /** i margini tengono conto che una lettura di un secondo può sbagliare di uno o due fotogrammi. Un 24 conta con i 25, come prima */
    fun kind(fps: Double): Int = when {
        fps in 23.5..26.6 || fps in 47.5..52.5 -> RIGHT
        fps in 28.0..32.0 || fps in 57.0..63.0 -> WRONG
        else -> UNKNOWN
    }

    /** 4.1.27: quante immagini al secondo manda il canale, da quelle mostrate ([shown]) e saltate ([skipped]) in [ms]. Con lo schermo a 50 Hz
     *  ExoPlayer di un canale a 60 ne mostra 50 e le altre 10 le salta, perché cadono nello stesso giro dello schermo: a contare solo quelle
     *  mostrate sembrava un canale a 50, e i 50 Hz non si toglievano mai */
    fun rate(shown: Int, skipped: Int, ms: Long): Double = (shown + skipped) * 1000.0 / ms

    fun near(a: Float, b: Float): Boolean = kotlin.math.abs(a - b) < 0.6f

    /** fra le frequenze che lo schermo offre alla risoluzione in uso, quella da chiedere; null = i 50 Hz non ci sono, non si chiede niente */
    fun pick(rates: List<Float>, want: Float = WANT_HZ): Float? = rates.firstOrNull { near(it, want) }

    /** per il pannello: «60/50» = schermo a 60 Hz e i 50 ci sono; «60» = solo 60; «50» = già a 50. Vuoto se non si sa */
    fun tag(cur: Float, rates: List<Float>): String {
        if (cur <= 0f) return ""
        val c = Math.round(cur)
        return if (!near(cur, WANT_HZ) && pick(rates) != null) "$c/50" else "$c"
    }

    /** 4.1.27: uscendo dal lettore lo schermo è ancora per un attimo ai 50 Hz chiesti dall'app ([asked]): si tiene il dato di prima, letto nei
     *  menu. Se no al pannello risultava «50» una TV che sta a 60 */
    fun tag(old: String, asked: Boolean, cur: Float, rates: List<Float>): String =
        if (asked && near(cur, WANT_HZ) && old.endsWith("/50")) old else tag(cur, rates)

    /** 4.1.27: lo schermo può passare da altri Hz ai 50 (o tornare indietro) mentre si guarda? */
    fun changes(rates: List<Float>): Boolean = pick(rates) != null && rates.any { !near(it, WANT_HZ) }
}

/**
 * 4.1.27: quante immagini al secondo ha il canale aperto, per decidere una volta sola che cosa chiedere allo schermo ([Fluid.kind]).
 * Se lo dice il formato (HLS) basta quello; se no (TS) servono [NEED] letture di un secondo di fila che dicano la stessa cosa. Prima bastava
 * una media: due secondi lenti di una partita a 50 su una chiavetta debole sembravano un canale a 30, e i 50 Hz si toglievano.
 * I secondi in cui il decoder ha buttato fotogrammi non contano: lì si vede la fatica della chiavetta, non il canale.
 */
class FluidFps {
    var kind = Fluid.UNKNOWN
        private set
    private var last = Fluid.UNKNOWN
    private var n = 0

    /** canale aperto (o riaperto): si ricomincia */
    fun reset() { kind = Fluid.UNKNOWN; last = Fluid.UNKNOWN; n = 0 }

    /** quello che dichiara il formato del video; 0 = non lo dice */
    fun declared(fps: Double) { if (kind == Fluid.UNKNOWN) kind = Fluid.kind(fps) }

    /** una lettura di un secondo; [dropped] = in quel secondo sono stati buttati fotogrammi */
    fun read(fps: Double, dropped: Boolean) {
        if (kind != Fluid.UNKNOWN || dropped) return
        val k = Fluid.kind(fps)
        n = if (k == Fluid.UNKNOWN) 0 else if (k == last) n + 1 else 1
        last = k
        if (n >= NEED) kind = k
    }

    companion object { const val NEED = 5 }
}
