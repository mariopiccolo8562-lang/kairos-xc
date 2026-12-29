package com.kairos.xc

/**
 * 4.1.24 «come le app vere» (20 dicembre 2026). Il titolare: sulle linee dove MirkoTeam e MaxPlayer vanno bene la XC si blocca e fa la
 * rotellina. Messi a confronto i comportamenti, con «Come MirkoTeam» e «Come MaxPlayer» la XC faceva quattro cose che le due app non
 * fanno. Con la voce del pannello «x.vero» = «on» (spenta finché il pannello non la manda; vale solo insieme a uno dei due profili):
 *  1. il server chiude il TS in diretta: si richiede subito lo stesso indirizzo mentre va avanti il video già scaricato ([StitchSource],
 *     la sorgente della tolleranza ai cali). Una chiusura più corta della scorta non si vede. Prima si aspettava la fine della scorta
 *     e poi si apriva l'altro formato;
 *  2. errore: si riapre lo STESSO indirizzo. Il formato (TS o HLS) lo sceglie il pannello, non è mai un rimedio;
 *  3. per un guaio di rete non ci si ferma mai: MirkoTeam riapre subito, MaxPlayer dopo 2, 4, 8, 16 e 30 secondi, con una riga piccola
 *     che non chiede OK. Il messaggio finale resta solo se il server rifiuta di continuo (401, 403);
 *  4. l'anteprima apre il canale scelto, non la sua versione HD. Valgono i tetti di sempre («Leggerissima», «Qualità video», qualità
 *     adattiva), come per lo schermo intero aperto senza anteprima ([QualityPolicy.previewPick]).
 * Con la voce spenta tutto resta come nella 4.1.23. Qui solo le regole, senza Android (VeroTest).
 * 4.1.26: il punto 2 vale per gli errori. Per l'immagine ferma con l'audio che va c'è la scala dei rimedi di [Fermo], dove l'altro formato
 * è uno dei gradini; e un canale già visto non si ferma più con il messaggio nemmeno per un guaio che non è di rete ([Riapri.next]).
 */
object Vero {
    /** accesa solo se lo dice il pannello ([told]) e solo con uno dei due profili */
    fun on(told: String?, mode: Int): Boolean = told == "on" && mode != Modo.OFF
    fun now(): Boolean = on(Remote.value("x.vero"), Modo.now())

    /* ---- 3: mai fermi per la rete ---- */
    /** guaio di rete, dai codici del lettore: collegamento, tempo scaduto, risposta HTTP (2000-2999), fuori dalla finestra della diretta
     *  (1002). Non il decoder né un formato che la TV non sa leggere */
    fun network(code: Int): Boolean = code in 2000..2999 || code == 1002

    /** il server ha risposto ma ha chiuso prima di mandare video che si riconosca (risposta vuota, canale che sta ripartendo, server
     *  pieno). Il lettore lo chiama errore di formato (3001 «finito prima di cominciare», 3003 «non riconosciuto»), ma è un guaio del
     *  server: con la voce si riapre come per la rete, senza messaggio. [alien] = è arrivato qualcosa che non è un flusso TS (una pagina
     *  d'errore): lì resta la regola di prima */
    fun early(code: Int, alien: Boolean): Boolean = (code == 3001 || code == 3003) && !alien

    /** ci si ferma con il messaggio? Per la rete mai. Per il resto come prima: solo se il video non è mai partito ([Modo.stop]) */
    fun stop(played: Boolean, fails: Int, net: Boolean): Boolean = !net && Modo.stop(played, fails)

    /** fra due aperture dello stesso indirizzo passa almeno un secondo: «subito» non deve diventare un martello sul server */
    val OPEN_GAP_MS: Long get() = Regole.l(Reg.VERO_GAP) // 1 s

    /** pausa prima di riaprire dopo [fails] tentativi falliti di fila; [sinceOpenMs] = da quanto è stato aperto l'indirizzo.
     *  MirkoTeam: subito. MaxPlayer: 2, 4, 8, 16, 30 secondi */
    fun delayMs(mode: Int, fails: Int, sinceOpenMs: Long): Long =
        if (mode == Modo.MIRKO) (OPEN_GAP_MS - sinceOpenMs).coerceIn(0L, OPEN_GAP_MS) else Modo.delayMs(Modo.MAX, fails)

    /** risposte che sono un rifiuto chiaro del server */
    val REFUSED = setOf(401, 403)
    val REFUSED_N: Int get() = Regole.i(Reg.VERO_REFUSED_N) // 4
    val REFUSED_MS: Long get() = Regole.l(Reg.VERO_REFUSED_MS) // 20 s
    /** [n] rifiuti di fila da [forMs]: non è più la linea ancora occupata dal canale di prima (certi fornitori la contano fino a 15 secondi) */
    fun refusedForGood(n: Int, forMs: Long): Boolean = n >= REFUSED_N && forMs >= REFUSED_MS

    const val MSG_REFUSED = "Collegamento rifiutato.\nLa linea può essere già in uso su un'altra TV.\n(OK per riprovare)"
    const val NOTE = "Il canale non risponde: riprovo da solo"
    /** la riga piccola compare dal secondo tentativo di fila: un singhiozzo solo non si annuncia */
    fun note(fails: Int): Boolean = fails >= 2

    /** con la voce un canale che non va si riapre senza fine: gli avvisi che partono a ogni errore (evento «dns» al pannello, scudo DNS)
     *  si danno per i primi quattro errori di fila, come quando al quarto tentativo ci si fermava. [fails] = tentativi già falliti */
    fun tell(fails: Int): Boolean = fails < Modo.TRIES

    /* ---- 1: riattacco sotto il lettore ([StitchSource]) ---- */
    /** un collegamento che ha dato almeno così tanto video era buono: la chiusura dopo è un buco nuovo, si richiede subito */
    const val JOIN_OK_BYTES = 188L * 1_000
    private val WAITS = longArrayOf(0, 300, 700, 1_500, 2_500, 3_500)

    /** attesa prima del tentativo numero [n] (da 0) di questo buco, cominciato da [gapMs]; -1 = basta, ci pensa il lettore con le
     *  attese del profilo. Niente tetto in dieci minuti: come nelle due app, una chiusura pulita si richiede sempre */
    fun joinWait(n: Int, gapMs: Long, sinceOpenMs: Long): Long =
        if (gapMs >= Solid.GAP_MS) -1L else maxOf(WAITS[n.coerceIn(0, WAITS.size - 1)], (OPEN_GAP_MS - sinceOpenMs).coerceIn(0L, OPEN_GAP_MS))
}
