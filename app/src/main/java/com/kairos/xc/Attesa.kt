package com.kairos.xc

/**
 * 4.1.29 (il titolare: «se apre su altro dispositivo app gli dica ammessa una sola connessione esci dall'altro dispositivo»): che cosa fa la
 * TV a cui il pannello ha detto di no. Prima restava la scritta e basta (nell'anteprima spariva dopo un attimo), e OK non faceva niente: chi
 * spegneva l'altro dispositivo doveva cambiare canale per riprovare. Adesso la scritta resta, OK richiede subito, e l'app richiede da sola ogni
 * [EVERY_MS] finché il posto si libera. Si chiede solo al pannello: il fornitore non si tocca, così chi sta guardando sull'altro dispositivo
 * non se ne accorge.
 *
 * Due cautele:
 *  - una domanda senza risposta (pannello lento, rete che cade) non è un sì: aprire il canale potrebbe togliere la linea a chi guarda. Alla
 *    seconda di fila però si apre, e con OK subito: il pannello spento non deve chiudere fuori un cliente in regola;
 *  - da sola l'app riprova per [AUTO_MS] dall'ultimo tasto. Una TV dimenticata sulla scritta, altrimenti, prenderebbe il posto da sola appena
 *    l'altra si ferma un momento, e chi guardava davvero si troverebbe fuori. Dopo resta la scritta, e basta OK.
 *
 * Logica pura (AttesaTest); la parte con Android è [Posto].
 */
class Attesa {
    /** si aspetta che il posto si liberi */
    var on = false
        private set
    private var seq = 0
    private var busy = false
    private var from = 0L
    private var mute = 0

    /** il pannello ha detto no: si comincia ad aspettare */
    fun comincia(now: Long) { seq++; on = true; busy = false; from = now; mute = 0 }

    /** canale cambiato, uscita, posto trovato per un'altra strada: le risposte in viaggio non valgono più */
    fun basta() { seq++; on = false; busy = false }

    /** il cliente ha premuto un tasto: c'è qualcuno davanti alla TV */
    fun tasto(now: Long) { from = now }

    /** si può chiedere adesso? Il numero da ridare a [esito], o 0 se non si aspetta niente o c'è già una domanda in viaggio */
    fun chiede(): Int { if (!on || busy) return 0; busy = true; return seq }

    /** fra quanto si richiede da soli; [MAI] = solo con OK */
    fun pausa(now: Long): Long = if (now - from in 0 until AUTO_MS) EVERY_MS else MAI

    /** la risposta alla domanda [t]: [risposto] = il pannello ha detto qualcosa, [no] = ancora occupato, [mano] = l'ha chiesta il cliente */
    fun esito(t: Int, risposto: Boolean, no: Boolean, mano: Boolean): Int {
        if (!on || t != seq) return VECCHIA
        busy = false
        if (risposto) mute = 0 else mute++
        if (if (risposto) no else !(mano || mute >= MUTE_MAX)) return ANCORA
        on = false
        return VIA
    }

    companion object {
        const val EVERY_MS = 15_000L
        const val AUTO_MS = 10 * 60_000L
        const val MUTE_MAX = 2
        const val MAI = -1L
        const val VECCHIA = 0; const val ANCORA = 1; const val VIA = 2

        /** la scritta del pannello così com'è, e sotto che cosa fare; [auto] = l'app sta riprovando da sola */
        fun testo(no: String, auto: Boolean): String = no.trim() + (if (auto) "\n(Riprovo da solo · OK per riprovare subito)" else "\n(OK per riprovare)")

        /** se il pannello dice no senza una scritta sua */
        fun diSerie(max: Int): String = if (max == 1) "È ammessa una sola connessione.\nEsci dall'altro dispositivo e riprova."
            else "Hai raggiunto il limite di visioni contemporanee.\nEsci da un altro dispositivo e riprova."
    }
}
