package com.kairos.xc

/**
 * 4.1.29: TV spenta con la chiavetta accesa (chiavetta alimentata dalla presa, o TV che non la avvisa): il canale andava avanti per ore a
 * schermo spento, con la linea occupata e il pannello che giustamente diceva «sta guardando».
 *
 * La regola viene prima di tutto: un canale non si ferma MAI mentre qualcuno guarda. Perciò si ferma solo quando è sicuro, cioè quando Android
 * lo dice due volte e per [DOPO_MS] di fila:
 *  - lo schermo è spento e il dispositivo è in standby, oppure
 *  - lo schermo è spento e l'HDMI, che c'era, non c'è più.
 * Allora la visione si ferma, la linea si libera e il pannello lo sa; quando la TV torna il canale riparte da solo.
 *
 * Un segnale solo non è sicuro e non ferma niente: l'HDMI staccato è un avviso dell'AUDIO (un amplificatore, uno sdoppiatore o un cambio di Hz
 * lo fanno sparire con l'immagine a video), e «schermo spento» a dispositivo sveglio si contraddice. In quei casi parte solo una riga per il
 * pannello ([DUBBIO]), una per volta che succede, e il canale va avanti.
 *
 * Non contano mai, nemmeno per la riga:
 *  - chi un segnale non ce l'ha o non lo dà (telefono, TV con l'app dentro): vale solo un passaggio da «c'è» a «non c'è» visto con l'app davanti;
 *  - un buco più corto: il conto riparte da zero;
 *  - uno stacco dopo il quale qualcuno usa il telecomando: davanti c'è una persona;
 *  - l'audio su cuffie o Bluetooth, e le radio: si ascoltano anche a schermo spento;
 *  - l'HDMI di una TV con l'app dentro: è quello della soundbar ([fidati]);
 *  - l'HDMI di un dispositivo dove il segnale si è già rivelato falso: riga partita, il cliente preme un tasto e l'HDMI non torna entro
 *    [PROVA_MS], quindi la TV era accesa ([credibile]).
 *
 * Logica pura (TvSpentaTest); la parte con Android è [TvGuardia].
 */
class TvSpenta(credibile: Boolean) {
    /** l'HDMI di questo dispositivo dice il vero */
    var credibile = credibile
        private set
    /** la visione è ferma perché la TV è spenta */
    var ferma = false
        private set
    private var hdmiVisto = false; private var hdmiVia = false; private var hdmiScusato = false
    private var schermoVisto = false; private var schermoVia = false; private var schermoScusato = false
    private var standby = false
    /** da quando è sicuro, e da quando c'è almeno un segnale (0 = no) */
    private var da = 0L
    private var forse = 0L
    /** la riga del segnale non sicuro è già partita, per questa volta */
    private var detta = false
    private var prova = 0L

    /** l'app è appena tornata davanti: si ricomincia da capo, e per contare l'HDMI va rivisto collegato */
    fun riapri() {
        ferma = false; da = 0L; forse = 0L; detta = false; prova = 0L; standby = false
        hdmiVisto = false; hdmiVia = false; hdmiScusato = false
        schermoVisto = false; schermoVia = false; schermoScusato = false
    }

    fun hdmi(collegato: Boolean) {
        if (collegato) { hdmiVisto = true; hdmiVia = false; hdmiScusato = false; prova = 0L } else hdmiVia = hdmiVisto
    }

    /** [acceso] null = Android non lo dice: non conta; [standby] = il dispositivo dorme */
    fun schermo(acceso: Boolean?, standby: Boolean = false) {
        this.standby = standby
        when (acceso) {
            true -> { schermoVisto = true; schermoVia = false; schermoScusato = false }
            false -> schermoVia = schermoVisto
            null -> { schermoVia = false; schermoScusato = false }
        }
    }

    /** un tasto del telecomando: davanti alla TV c'è qualcuno */
    fun tasto(now: Long) {
        if (detta && hdmiVia && !hdmiScusato && !schermoVia) prova = now
        if (hdmiVia) hdmiScusato = true
        if (schermoVia) schermoScusato = true
    }

    private fun buio() = schermoVia && !schermoScusato
    private fun stacco() = credibile && hdmiVia && !hdmiScusato

    /**
     * Da chiamare a ogni novità e ogni pochi secondi. [visione] = si sta guardando qualcosa (anche nell'anteprima); [altrove] = l'audio esce da
     * cuffie o Bluetooth; [soloAudio] = è una radio.
     */
    fun passo(now: Long, visione: Boolean, altrove: Boolean = false, soloAudio: Boolean = false): Int {
        if (prova > 0L && now - prova >= PROVA_MS) { prova = 0L; credibile = false }
        val segno = (buio() || stacco()) && !altrove && !soloAudio
        val sicura = segno && buio() && (standby || stacco())
        if (!segno) { forse = 0L; detta = false } else if (forse == 0L) forse = now
        if (!sicura) {
            da = 0L
            if (ferma) { ferma = false; return RIPARTE }
            if (!segno || !visione || detta || now - forse < DOPO_MS) return NIENTE
            detta = true
            return DUBBIO
        }
        if (da == 0L) da = now
        if (ferma || !visione || now - da < DOPO_MS) return NIENTE
        ferma = true
        return FERMA
    }

    /** che cosa dice Android, per la riga al pannello */
    fun perche(): String {
        val min = "da ${DOPO_MS / 60_000} minuti"
        return when {
            !buio() -> "HDMI staccato $min, lo schermo non risulta spento"
            standby -> "schermo spento $min, dispositivo in standby"
            stacco() -> "schermo spento e HDMI staccato $min"
            else -> "schermo spento $min, dispositivo sveglio"
        }
    }

    companion object {
        const val DOPO_MS = 3 * 60_000L
        const val PROVA_MS = 60_000L
        /** [DUBBIO] = il segnale non è sicuro: solo la riga al pannello, la visione non si tocca */
        const val NIENTE = 0; const val FERMA = 1; const val RIPARTE = 2; const val DUBBIO = 3
        const val RIGA_FERMA = "TV spenta: visione fermata, linea libera"
        const val RIGA_DUBBIO = "TV forse spenta: segnale non sicuro, la visione continua"
        /** resta sullo schermo mentre è ferma: se la TV invece è accesa il cliente sa che cosa fare */
        const val TESTO = "Visione in pausa: la TV risultava spenta.\nPremi un tasto per riprendere."

        /** l'HDMI di questo dispositivo parla della TV? [tipo] = che cosa dice di essere sull'HDMI («0» o «tv» = è una TV, «4» o «playback_device» =
         *  chiavetta o box, vuoto = non lo dice). Se non lo dice vale solo se non ha un altoparlante suo */
        fun fidati(tipo: String, altoparlante: Boolean): Boolean {
            val t = tipo.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            return if (t.isEmpty()) !altoparlante else t.none { it == "0" || it == "tv" }
        }
    }
}
