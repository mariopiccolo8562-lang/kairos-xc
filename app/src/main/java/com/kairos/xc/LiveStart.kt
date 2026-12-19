package com.kairos.xc

/**
 * 4.1.15 (19 dicembre 2026; il titolare: «quando spengo e poi riapro l'app mi ritorna all'ultimo canale aperto… invece voglio che torna
 * all'inizio della lista»). Da dove si apre la TV in diretta: di ritorno da un canale ci si ritrova nella sua cartella; appena il cliente
 * esce dall'app (Home del telecomando, TV spenta, app chiusa) la volta dopo si riparte da «Tutti i canali», in cima.
 * 4.1.16 (il titolare: «quando ritorna nel menu o nella ricerca apre la cartella che aveva aperto precedentemente»): lo stesso anche
 * quando passa dal menu dell'app o dalla ricerca ([menu]).
 * Vive solo in memoria: con l'app chiusa è vuoto da sé. «Ultimo canale» e «Ultimi visti» usano lo Store e restano. Logica pura.
 */
object LiveStart {
    /** cartella e canale di questa visita all'app («» = si parte dall'inizio) */
    @Volatile var cat = ""
        private set
    @Volatile var k = ""
        private set
    /** cresce a ogni uscita e a ogni passaggio da menu o ricerca: la lista rimasta aperta sotto capisce che deve ripartire dall'inizio */
    @Volatile var visit = 0
        private set

    fun folder(id: String) { cat = id }
    fun channel(key: String) { if (key.isNotEmpty()) k = key }
    /** nessuna schermata dell'app è più visibile */
    fun left() { cat = ""; k = ""; visit++ }
    /** si vede il menu dell'app (Home) o la ricerca */
    fun menu() = left()
}
