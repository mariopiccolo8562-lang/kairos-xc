package com.kairos.xc

/**
 * 4.1.24: una regola sola per riaprire un canale in diretta che si è chiuso, ha dato errore o è rimasto fermo, a schermo intero e nel
 * riquadro dell'anteprima. Prima il riquadro non riprovava: al primo errore scriveva «Anteprima non disponibile», e se il server
 * chiudeva il flusso restava fermo sull'ultima immagine, senza rotellina.
 *  - con «Come MirkoTeam» e «Come MaxPlayer»: tentativi e attese del profilo ([Modo]); con «x.vero» quelle delle app vere ([Vero]);
 *  - senza profilo (vale solo per il riquadro: lo schermo intero ha la sua scala dei rimedi) si riprova lo stesso indirizzo dopo
 *    1,5 secondi per tentativo: cinque volte se il canale era partito, due se non è mai partito. Un errore che non è di rete (decoder,
 *    formato) ferma subito il riquadro, come prima: con OK lo schermo intero ha tutti i suoi rimedi.
 * Logica pura (RiapriTest).
 */
object Riapri {
    /** basta: messaggio a schermo intero, «Anteprima non disponibile» nel riquadro */
    const val STOP = -1L
    const val PLAIN_TRIES = 5
    const val PLAIN_START_TRIES = 2
    const val PLAIN_STEP_MS = 1_500L

    /**
     * Seconda verifica: il riquadro dell'anteprima non insiste per sempre. A schermo intero il cliente guarda e vede che l'app riprova;
     * il riquadro invece resta acceso anche con la TV lasciata sulla lista dei canali (di notte, a TV spenta e chiavetta accesa). Con un
     * canale spento, con un profilo erano una riapertura ogni 3-5 secondi (4 richieste al server l'una) senza fine, e finché il riquadro
     * «va» le liste e le prove dei DNS non partono mai. Dopo [PREVIEW_MAX_MS] senza video il riquadro si ferma con la sua scritta
     * («Anteprima non disponibile · OK: schermo intero», che non chiede niente): con OK lo schermo intero riprova con tutte le sue regole.
     */
    const val PREVIEW_MAX_MS = 120_000L
    /** [downMs] = da quanto il riquadro non mostra video buono (dal primo tentativo fallito di questa serie) */
    fun previewOver(downMs: Long): Boolean = downMs >= PREVIEW_MAX_MS

    /**
     * Millisecondi da aspettare prima di riaprire lo stesso canale, oppure [STOP].
     * [fails] = tentativi falliti di fila (1 = il primo); [played] = il video è andato davvero ([Modo.GOOD_SEC]); [net] = guaio di rete;
     * [sinceOpenMs] = da quanto è stato aperto l'indirizzo; [refusals] = rifiuti chiari di fila (401, 403), da [refusedMs].
     * 4.1.26 ([Fermo]), [shown] = da quando il cliente ha scelto il canale si è vista un'immagine vera (o una radio): con un profilo, con o
     * senza «x.vero», un canale già visto non si ferma più con il messaggio per i tentativi falliti. Resta il rifiuto continuo del server
     * (401, 403). Senza profilo (il riquadro dell'anteprima) non cambia niente.
     * 4.1.27, [mine] = quanti di quei tentativi erano dell'indirizzo di partenza (0 = questo guaio l'ha dato l'altro formato, messo dall'app).
     * Con un profilo il messaggio dipende solo da quelli: un HLS rotto provato dall'app non deve fermare un canale il cui TS sta per ripartire.
     */
    fun next(mode: Int, vero: Boolean, played: Boolean, fails: Int, net: Boolean, sinceOpenMs: Long, refusals: Int = 0, refusedMs: Long = 0L, shown: Boolean = false, mine: Int = fails): Long = when {
        mode == Modo.OFF -> if (!net || fails > (if (played) PLAIN_TRIES else PLAIN_START_TRIES)) STOP else PLAIN_STEP_MS * fails
        !vero -> if (!shown && Modo.stop(played, mine)) STOP else Modo.delayMs(mode, fails)
        Vero.refusedForGood(refusals, refusedMs) || (!shown && Vero.stop(played, mine, net)) -> STOP
        else -> Vero.delayMs(mode, fails, sinceOpenMs)
    }
}
