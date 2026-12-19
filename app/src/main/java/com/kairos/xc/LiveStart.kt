package com.kairos.xc

/**
 * 4.1.15 (19 dicembre 2026; il titolare: «quando spengo e poi riapro l'app mi ritorna all'ultimo canale aperto… invece voglio che torna
 * all'inizio della lista»). Da dove si apre la TV in diretta: finché il cliente resta nell'app si ritrova la cartella e il canale che
 * stava guardando; appena esce (Home del telecomando, TV spenta, app chiusa) la volta dopo si riparte da «Tutti i canali», in cima.
 * Vive solo in memoria: con l'app chiusa è vuoto da sé. «Ultimo canale» e «Ultimi visti» usano lo Store e restano. Logica pura.
 */
object LiveStart {
    /** cartella e canale di questa visita all'app («» = si parte dall'inizio) */
    @Volatile var cat = ""
        private set
    @Volatile var k = ""
        private set
    /** cresce a ogni uscita: la lista rimasta aperta sotto capisce che il cliente è uscito ed è rientrato */
    @Volatile var visit = 0
        private set

    fun folder(id: String) { cat = id }
    fun channel(key: String) { if (key.isNotEmpty()) k = key }
    /** nessuna schermata dell'app è più visibile */
    fun left() { cat = ""; k = ""; visit++ }
}
