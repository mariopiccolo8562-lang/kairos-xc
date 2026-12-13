package com.kairos.xc

/**
 * «Modalità pulita» (3.6.5, 13 dicembre 2026, il titolare: «la XC si blocca, non è fluida come MirkoTeam»). Voce del pannello
 * «o.plain» (on / off); se la voce manca è SPENTA e l'app fa esattamente come la 3.6.4. Si spegne dal pannello, senza un altro
 * aggiornamento dell'app. Qui solo le regole, senza Android (provate in PlainTest).
 *
 * Accesa, vale solo per la TV in diretta e solo DOPO che il canale ha mostrato il video la prima volta (prima resta tutto
 * com'è: StartGuard, scala dei rimedi). Da lì l'app fa come un lettore ExoPlayer di serie: aspetta sulla stessa connessione
 * invece di chiuderla e riaprirla.
 *  - rotellina: si interviene dopo [WAIT_SEC] secondi fermi (prima 10-12), e i secondi in cui la scorta cresce non contano;
 *  - l'unico rimedio è riaprire lo STESSO indirizzo, al massimo una volta ogni [SAME_GAP_MS]: mai altro formato, altro server,
 *    altra versione, versione più leggera, VLC, né lo stop con «il canale non risponde» finché la connessione è viva;
 *  - ma un canale che dopo [STALL_ROUNDS_MAX] attese di fila (circa 2 minuti) non ha più mostrato il video non resta a girare
 *    per sempre: torna la scala dei rimedi di sempre (altro formato, altro server, e alla fine il messaggio);
 *  - connessione caduta davvero (errore di rete, flusso chiuso, risposta 403/404/5xx): stesso indirizzo, subito la prima volta
 *    e poi con pause crescenti, al massimo [DEAD_MAX] volte; oltre, si torna alla scala dei rimedi di sempre;
 *  - immagine ferma: al massimo [FREEZE_MAX] ricariche per canale in [FREEZE_WINDOW_MS], poi si aspetta e basta (niente VLC né
 *    decodifica software: scelta della modalità, scritta nel CHANGELOG); immagine a scatti: solo la riga al pannello;
 *    video nero con l'audio (nessuna immagine mai mostrata) ed errori del decoder: la scala di sempre, lì la rete non c'entra;
 *  - niente cuscinetto, niente discesa anticipata, niente cambi di qualità da soli;
 *  - dopo un blocco il video riparte con [REBUFFER_MS] di scorta (prima 8 s); la scorta prima di partire non cambia;
 *  - i tentativi dopo «non risponde» (GiveUp) si azzerano solo dopo [GOOD_SEC] secondi di visione buona di fila.
 */
object Plain {
    /** secondi fermi (rotellina) prima di intervenire a visione partita */
    const val WAIT_SEC = 30
    /** tetto in ogni caso, anche se la scorta cresce piano piano senza mai far ripartire il video */
    const val HARD_SEC = 90
    /** fra due riaperture dello stesso indirizzo per una rotellina */
    const val SAME_GAP_MS = 60_000L
    /** attese piene di fila (ognuna [WAIT_SEC] secondi fermi) senza che il video sia mai ripartito: alla quarta, circa 2 minuti, la scala di sempre */
    const val STALL_ROUNDS_MAX = 4
    /** la scorta «cresce» se in un secondo è aumentata di almeno tanto (ms di video) */
    const val GROW_MS = 200L
    /** ricariche per immagine ferma: quante, e in quanto tempo, per canale */
    const val FREEZE_MAX = 2
    const val FREEZE_WINDOW_MS = 10 * 60_000L
    /** riaperture dello stesso indirizzo dopo una connessione caduta, prima di tornare alla scala dei rimedi */
    const val DEAD_MAX = 5
    /** scorta con cui il video riparte dopo un blocco (ms) */
    const val REBUFFER_MS = 4_000
    /** secondi di visione buona di fila dopo i quali i conteggi dei tentativi si azzerano */
    const val GOOD_SEC = 45
    /** la stessa riga «in attesa» al pannello al massimo una volta ogni tanto (per tipo di problema) */
    const val NOTE_GAP_MS = 60_000L

    /** cosa scrivere nel registro del pannello quando non si fa niente apposta (mai «risolto»: non è un rimedio riuscito) */
    const val WAIT_ACTION = "attesa sulla stessa connessione (modalità pulita)"
    const val REPORT_ACTION = "solo segnalato (modalità pulita)"
    const val SAME_ACTION = "riaperto lo stesso canale"
    const val RELOAD_ACTION = "ricaricato"

    /**
     * La modalità pulita comanda adesso? [on] = voce del pannello; [live] = TV in diretta; [started] = il canale scelto ha già
     * mostrato il video almeno una volta; [yielded] = su questo canale si è già tornati alla scala di sempre (troppi errori di fila).
     */
    fun active(on: Boolean, live: Boolean, started: Boolean, yielded: Boolean): Boolean = on && live && started && !yielded

    /** la scorta è cresciuta nell'ultimo secondo? [prev] = lettura di un secondo fa (-1 = non c'è), [cur] = adesso (ms) */
    fun growing(prev: Long, cur: Long): Boolean = prev >= 0L && cur - prev >= GROW_MS

    /** secondi fermi dopo questo secondo: se la scorta cresce il secondo non conta */
    fun waitTick(sec: Int, growing: Boolean): Int = if (growing) sec else sec + 1

    /** si è aspettato abbastanza? [sec] = secondi fermi contati (senza quelli con la scorta in crescita), [total] = tutti */
    fun waitOver(sec: Int, total: Int): Boolean = sec >= WAIT_SEC || total >= HARD_SEC

    /** si può riaprire lo stesso indirizzo per una rotellina? [lastAt] = l'ultima volta (0 = mai) */
    fun sameAllowed(now: Long, lastAt: Long): Boolean = lastAt <= 0L || now - lastAt >= SAME_GAP_MS

    /** si può ricaricare per un'immagine ferma? [times] = istanti delle ricariche già fatte su questo canale */
    fun freezeAllowed(times: List<Long>, now: Long): Boolean = times.count { now - it < FREEZE_WINDOW_MS } < FREEZE_MAX

    /** pausa prima di riaprire lo stesso indirizzo dopo una connessione caduta: [done] = riaperture già fatte (la prima subito) */
    fun deadDelayMs(done: Int): Long = 1_500L * done.coerceIn(0, 4)

    /** flusso chiuso dal server: pausa prima di ricollegarsi; [n] = quale ricollegamento è (1 = il primo, subito) */
    fun endedDelayMs(n: Int): Long = deadDelayMs(n - 1)

    /**
     * Cosa fare a visione partita. [kind] = stall / freeze / error (come nella scala dei rimedi), [err] = descrizione.
     * Risposte: "same" riaprire lo stesso indirizzo (rotellina) · "reload" ricaricare (immagine ferma) · "reconnect" stesso
     * indirizzo dopo [deadDelayMs] (connessione caduta) · "wait" niente, si aspetta · "report" niente, solo la riga al pannello
     * · "ladder" la scala dei rimedi di sempre (errore del decoder, video nero, troppe riaperture di fila, oppure rotellina
     * da [STALL_ROUNDS_MAX] attese di fila). [rounds] = attese piene di fila, questa compresa, senza video ripartito.
     */
    fun decide(kind: String, err: String, decoderError: Boolean, now: Long, lastSameAt: Long, freezes: List<Long>, dead: Int, rounds: Int): String = when {
        // il decoder non è un problema di rete: lì serve la scala di sempre (decodifica software, VLC)
        decoderError -> "ladder"
        kind == "freeze" -> when {
            // audio senza nemmeno un'immagine: il video non è mai partito davvero, ed è il decoder (non la rete): scala di sempre
            err == "video nero" -> "ladder"
            err == "immagine a scatti" -> "report"
            freezeAllowed(freezes, now) -> "reload"
            else -> "wait"
        }
        // il video non è più ripartito da circa 2 minuti: non si resta a girare per sempre, torna la scala di sempre
        kind == "stall" -> if (rounds >= STALL_ROUNDS_MAX) "ladder" else if (sameAllowed(now, lastSameAt)) "same" else "wait"
        else -> if (dead < DEAD_MAX) "reconnect" else "ladder"
    }

    /** scorta dopo un blocco (ms): in diretta con la modalità pulita [REBUFFER_MS], mai più della scorta massima [max] */
    fun rebufferMs(on: Boolean, live: Boolean, ms: Int, max: Int): Int = if (on && live) REBUFFER_MS.coerceAtMost(max).coerceAtLeast(1) else ms

    /** secondi di visione buona di fila dopo questo secondo */
    fun goodTick(sec: Int, playing: Boolean): Int = if (playing) (sec + 1).coerceAtMost(GOOD_SEC + 1) else 0

    /** arrivare a «pronto» azzera i tentativi dopo «non risponde»? Di serie sì; con la modalità pulita in diretta no ([GOOD_SEC]) */
    fun readyResetsGiveUp(on: Boolean, live: Boolean): Boolean = !(on && live)

    /** la riga «in attesa» si manda? [lastAt] = l'ultima dello stesso tipo (0 = mai) */
    fun noteAllowed(now: Long, lastAt: Long): Boolean = lastAt <= 0L || now - lastAt >= NOTE_GAP_MS
}
