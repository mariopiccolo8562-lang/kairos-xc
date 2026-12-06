package com.kairos.xc

/**
 * Perché il dispositivo non arriva al server (6 dicembre 2026), senza Android: provato in IspProbeTest.
 * Prima IspProbe faceva solo il TCP connect: un operatore che lascia aprire la connessione e poi taglia i dati (DPI) passava
 * per «raggiungibile». Ora si fa anche una GET breve e si distingue:
 *  - [DNS] nome non risolto;  - [REFUSED] collegamento rifiutato;  - [TIMEOUT] nessuna risposta all'apertura;
 *  - [CUT] connessione aperta ma dati tagliati (TLS interrotto, chiusura o silenzio dopo la richiesta);  - [OK] il server risponde.
 */
object IspWhy {
    const val OK = "ok"
    const val DNS = "nome non risolto"
    const val REFUSED = "rifiutato"
    const val TIMEOUT = "timeout"
    const val CUT = "dati tagliati"

    /** [connected] = il TCP connect era riuscito quando è arrivato l'errore */
    fun classify(t: Throwable, connected: Boolean): String {
        val name = t.javaClass.simpleName
        val msg = (t.message ?: "").lowercase()
        if (name == "UnknownHostException" || msg.contains("unable to resolve") || msg.contains("unknownhost")) return DNS
        if (connected) return CUT // TLS interrotto, reset, chiusura o silenzio dopo la richiesta: la connessione c'era
        if (name == "ConnectException" || msg.contains("refused")) return REFUSED
        return TIMEOUT
    }

    fun reach(why: String): Boolean = why == OK
}
