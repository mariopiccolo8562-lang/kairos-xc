package com.kairos.xc

/**
 * 4.1.29: TV spenta con la chiavetta accesa (chiavetta alimentata dalla presa, o TV che non la avvisa): il canale andava avanti per ore a
 * schermo spento, con la linea occupata e il pannello che giustamente diceva «sta guardando». Qui si usa solo quello che Android dice davvero:
 *  - lo schermo è spento;
 *  - l'HDMI, che c'era, non c'è più.
 * Se resta così per [DOPO_MS] di fila la visione si ferma, la linea si libera e il pannello lo sa; quando la TV torna il canale riparte da solo.
 *
 * La regola è prudente, perché fermare chi sta guardando è peggio che lasciare acceso un canale:
 *  - conta solo un passaggio da «c'è» a «non c'è» visto mentre l'app è davanti: chi l'HDMI non ce l'ha (telefono, TV con l'app dentro) o non lo
 *    segnala non viene mai fermato;
 *  - un buco più corto (amplificatore, cambio di uscita audio, cambio di Hz) fa ripartire il conto da zero;
 *  - un tasto del telecomando dopo lo stacco dice che davanti c'è qualcuno: quello stacco non conta più;
 *  - con l'audio su cuffie o Bluetooth l'HDMI muto non vuol dire TV spenta;
 *  - su una TV con l'app dentro l'HDMI è quello della soundbar: non conta mai ([fidati]);
 *  - se si è fermato per l'HDMI, il cliente preme un tasto e l'HDMI non torna entro [PROVA_MS], la TV era accesa: su questo dispositivo quel
 *    segnale non è vero, e non si usa più ([credibile]).
 *
 * Logica pura (TvSpentaTest); la parte con Android è [TvGuardia].
 */
class TvSpenta(credibile: Boolean) {
    /** l'HDMI di questo dispositivo dice il vero */
    var credibile = credibile
        private set
    /** la visione è ferma perché la TV risulta spenta */
    var ferma = false
        private set
    private var hdmiVisto = false; private var hdmiVia = false; private var hdmiScusato = false
    private var schermoVisto = false; private var schermoVia = false; private var schermoScusato = false
    private var da = 0L
    private var prova = 0L

    /** l'app è appena tornata davanti: si ricomincia da capo, e per contare l'HDMI va rivisto collegato */
    fun riapri() {
        ferma = false; da = 0L; prova = 0L
        hdmiVisto = false; hdmiVia = false; hdmiScusato = false
        schermoVisto = false; schermoVia = false; schermoScusato = false
    }

    fun hdmi(collegato: Boolean) {
        if (collegato) { hdmiVisto = true; hdmiVia = false; hdmiScusato = false; prova = 0L } else hdmiVia = hdmiVisto
    }

    fun schermo(acceso: Boolean) {
        if (acceso) { schermoVisto = true; schermoVia = false; schermoScusato = false } else schermoVia = schermoVisto
    }

    /** un tasto del telecomando: davanti alla TV c'è qualcuno */
    fun tasto(now: Long) {
        if (ferma && hdmiVia && !schermoVia) prova = now
        if (hdmiVia) hdmiScusato = true
        if (schermoVia) schermoScusato = true
    }

    /**
     * Da chiamare a ogni novità e ogni pochi secondi. [visione] = si sta guardando qualcosa (anche nell'anteprima); [altrove] = l'audio esce da
     * cuffie o Bluetooth; [soloAudio] = è una radio, che si ascolta anche a schermo spento.
     */
    fun passo(now: Long, visione: Boolean, altrove: Boolean = false, soloAudio: Boolean = false): Int {
        if (prova > 0L && now - prova >= PROVA_MS) { prova = 0L; credibile = false }
        val spenta = (schermoVia && !schermoScusato && !soloAudio) || (credibile && hdmiVia && !hdmiScusato && !altrove)
        if (!spenta) {
            da = 0L
            if (!ferma) return NIENTE
            ferma = false
            return RIPARTE
        }
        if (da == 0L) da = now
        if (ferma || !visione || now - da < DOPO_MS) return NIENTE
        ferma = true
        return FERMA
    }

    /** perché risulta spenta, per la riga al pannello */
    fun perche(): String = if (schermoVia && !schermoScusato) "schermo spento da ${DOPO_MS / 60_000} minuti" else "HDMI staccato da ${DOPO_MS / 60_000} minuti"

    companion object {
        const val DOPO_MS = 3 * 60_000L
        const val PROVA_MS = 60_000L
        const val NIENTE = 0; const val FERMA = 1; const val RIPARTE = 2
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
