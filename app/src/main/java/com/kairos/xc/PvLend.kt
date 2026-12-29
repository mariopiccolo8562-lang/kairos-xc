package com.kairos.xc

import androidx.media3.exoplayer.ExoPlayer

/**
 * 4.1.14 «un lettore solo» (18 dicembre 2026; il titolare: sulla chiavetta di un cliente l'anteprima va e lo schermo intero resta
 * fermo, mentre con altre app va). Prima al 2° OK l'anteprima si chiudeva e lo schermo intero apriva un altro lettore e un altro
 * collegamento al server (a volte anche un'altra versione del canale). Ora il video dell'anteprima si allarga e basta: stesso
 * lettore, stesso collegamento, stessa superficie. Lo schermo intero ([PlayerOverActivity]) sta sopra, trasparente, con i suoi
 * comandi. Appena deve riaprire qualcosa (cambio canale, rimedi) lascia il lettore prestato e ne crea uno suo, come sempre.
 * Voce del pannello «x.unico»: «off» = come prima.
 */
object PvLend {
    /** un lettore in prestito: canale scelto [id], versione che sta andando [playId], indirizzo [url]. 4.1.27: [bytes0] =
     *  byte già contati ([FilmMeter]) quando l'anteprima si è aperta; [bufAt] = da quando sta caricando (elapsedRealtime, 0 = non sta caricando) */
    class Loan(val player: ExoPlayer, val id: Long, val playId: Long, val url: String, val shown: () -> Boolean, val bytes0: Long, val bufAt: Long, val onEnd: () -> Unit)

    private var loan: Loan? = null

    fun on(): Boolean = Remote.player("x.unico", "on") != "off"

    /** la regola senza Android (PvLendTest): stesso canale dell'anteprima, video già chiesto, lettore non fermato da un errore, VLC non imposto */
    fun ok(on: Boolean, fromPv: Boolean, engine: String, url: String, state: Int): Boolean =
        on && fromPv && engine != "vlc" && url.isNotEmpty() && (state == 2 || state == 3) // Player.STATE_BUFFERING, STATE_READY

    fun lend(l: Loan) { loan = l }

    /** lo schermo intero prende il lettore: una volta sola e solo per il canale giusto */
    fun take(id: Long): Loan? = loan?.takeIf { it.id == id }

    /** il prestito di [p] è finito; uno più nuovo non si tocca (la schermata vecchia si chiude dopo che la lista è tornata) */
    fun end(p: ExoPlayer?) {
        val l = loan ?: return
        if (p != null && l.player !== p) return
        loan = null
        try { l.onEnd() } catch (_: Throwable) {}
    }

    /** indirizzi del canale con in testa quello che sta già andando: (elenco, posizione) */
    fun urls(list: List<String>, playing: String): Pair<List<String>, Int> {
        val i = list.indexOf(playing)
        return if (i >= 0) list to i else (listOf(playing) + list) to 0
    }
}
