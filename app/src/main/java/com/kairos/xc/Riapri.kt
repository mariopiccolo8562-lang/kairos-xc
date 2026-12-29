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
    val PLAIN_TRIES: Int get() = Regole.i(Reg.PLAIN_TRIES) // 5
    const val PLAIN_START_TRIES = 2
    val PLAIN_STEP_MS: Long get() = Regole.l(Reg.PLAIN_STEP) // 1,5 s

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

/**
 * 4.1.27 «Formato HLS» e il canale che in HLS non si apre (29 dicembre 2026; video del titolare: anteprima nera con la rotellina, «già attivato
 * hls e non va»). Con l'HLS scelto dal pannello o a mano, l'anteprima e lo schermo intero con un profilo riaprivano sempre lo stesso indirizzo:
 * dove il server l'HLS non lo dà (molti rispondono 404 o 403 se per quella linea non è abilitato) il canale restava nero per sempre, e il TS
 * dello stesso canale andava. Adesso, se quel canale in HLS non è mai andato, si prova il TS ([now]):
 *  - il «no» è chiaro ([sure]: 404, 410, una lista rotta o una pagina al suo posto): subito;
 *  - rifiuto (401, 403), server che non risponde, errore suo (5xx), pezzi che non si leggono: al secondo tentativo di fila. Il primo può
 *    essere la linea ancora occupata dal canale di prima, o un singhiozzo;
 *  - linea occupata (429, 458, 509, e 503): si aspetta, di solito è il canale di prima. Ma se dopo [BUSY_MS] dalla prima risposta non è ancora
 *    passata si prova il TS: c'è chi risponde così solo all'HLS, e il canale restava nero per sempre. Un «occupato» in mezzo agli altri errori
 *    fa ripartire il loro conto, non quei secondi: anche da 503 e 502 alternati si esce. (29 dicembre, «cinque secondi di nero», vedi [Nero])
 *    Erano 15 secondi, adesso 5: il TS si chiede una volta sola, e se dice «occupato» anche lui è davvero la linea, e si torna subito ad
 *    aspettare sull'HLS ([Nero.line]). Così chi risponde «occupato» solo all'HLS parte 10 secondi prima, e chi ha il canale di prima ancora
 *    contato parte quando la linea si libera, nel formato scelto, come prima;
 *  - un errore del decoder non è dell'indirizzo: regole di prima.
 * L'HLS che si apre e poi tace lo vede il controllo dei secondi: erano 15, adesso 5 ([Nero.GO_MS]), nel riquadro come a schermo intero, e un
 * paio di più se i pezzi di video stanno arrivando.
 * Solo dall'HLS di partenza al TS. Se nemmeno il TS va decide [FermoFmt], come per ogni altro cambio: niente avanti e indietro. Spento con
 * «x.fermo» = «off». Un oggetto per schermata, azzerato a ogni canale scelto ([open]). Logica pura, il tempo lo dà chi chiama (HlsNoTest).
 */
class HlsNo {
    companion object {
        /** l'HLS che si sta aprendo adesso e che, con un «no», lascerebbe il posto al TS; null = nessuno. Lo legge il lettore ([Players]): un «no» che
         *  basta per cambiare lo dice subito, senza richiedere la lista altre tre volte (tre secondi) */
        @Volatile var opening: HlsNo? = null

        /** motivo di un'apertura rimasta senza dati per [sec] secondi, con le parole dello schermo intero; [shown] = un'immagine si era vista */
        fun mute(shown: Boolean, sec: Long): String = (if (shown) STUCK else DARK) + "$sec s"
        /** nelle righe del pannello è un'attesa («stall»), non un errore («error») */
        fun kind(why: String): String = if (why.startsWith(DARK) || why.startsWith(STUCK)) "stall" else "error"
        private const val DARK = "non parte in "
        private const val STUCK = "fermo da "

        /** il server ha detto chiaramente che quell'HLS non c'è? [code] = errore del lettore, [http] = codice della risposta (0 = nessuna) */
        fun sure(code: Int, http: Int): Boolean = HlsBroken.isListError(code) || code == NOT_FOUND || (http !in Vero.REFUSED && Fermo.sure(http, page = false))
        private const val NOT_FOUND = 2005
        /** da qui in su è il decoder, l'audio o la protezione del video, non l'indirizzo */
        private const val DECODER = 4000
        private fun busy(http: Int): Boolean = http in SLOT_BUSY && http !in Vero.REFUSED
        /** da quanto l'HLS deve dire «occupato» prima di provare il TS */
        const val BUSY_MS = 5_000L
        /** mentre si aspetta, la pausa dove prima ci si fermava con la scritta */
        const val STOP_MS = 5_000L
    }

    /** aperture di fila di questo HLS andate a vuoto (non la linea occupata) */
    @Volatile var n = 0
        private set

    /** l'HLS di questo canale è andato davvero: da qui un suo errore non fa più cambiare formato, valgono le regole di prima */
    @Volatile var was = false
        private set

    /** quando l'HLS di questo canale ha detto «occupato» la prima volta; 0 = mai */
    @Volatile var busyAt = 0L
        private set

    /** l'HLS si è aperto dopo l'ultimo «occupato»: quell'attesa è finita, anche se l'immagine non è ancora andata [Modo.GOOD_SEC] secondi */
    private var up = false

    /** canale scelto; [told] e [busyAt] = quello che si sa già dal riquadro dell'anteprima per lo stesso canale ([tell]) */
    fun open(told: Int = 0, busyAt: Long = 0L) { was = told < 0; n = told.coerceAtLeast(0); this.busyAt = busyAt; up = false }
    /** quello che lo schermo intero deve sapere: aperture andate a vuoto, oppure -1 = l'HLS è andato */
    fun tell(): Int = if (was) -1 else n
    /** l'immagine dell'HLS va da [Modo.GOOD_SEC] secondi */
    fun good() { was = true; n = 0; busyAt = 0L; up = false }
    /** l'HLS si è aperto. I secondi di «occupato» non si azzerano (se torna a dirlo si contano ancora), ma da qui un errore diverso segue la sua
     *  regola: prima, 15 secondi dopo un «occupato» già passato, bastava un singhiozzo per lasciare un HLS che si vedeva */
    fun ready() { up = true; close() }

    /** l'HLS è partito, o la schermata non lo sta più aprendo: la lista ha di nuovo i suoi tentativi di sempre ([opening]) */
    fun close() { if (opening === this) opening = null }

    /** con questo errore, arrivato a [at], si passa al TS adesso? */
    fun now(code: Int, http: Int, at: Long): Boolean = when {
        was || code >= DECODER -> false
        busyAt > 0L && at - busyAt >= BUSY_MS && (busy(http) || !up) -> true
        busy(http) -> false
        else -> sure(code, http) || n >= 1
    }

    /** il lettore ha appena ricevuto [http] per la lista: i secondi di «occupato» si contano da qui. Prima si contavano da quando il lettore, dopo le sue tre
     *  richieste, lo diceva all'app: quattro secondi dopo, e i [BUSY_MS] diventavano nove. Arriva dal filo del lettore */
    fun heard(http: Int, at: Long) { if (!was && busy(http) && busyAt == 0L) busyAt = at }

    /** l'HLS ha dato questo errore: si segna. true = si passa al TS */
    fun fail(code: Int, http: Int, at: Long): Boolean {
        val go = now(code, http, at); val wait = busy(http)
        n = if (wait || code >= DECODER) 0 else n + 1
        if (wait) { up = false; if (busyAt == 0L) busyAt = at }
        return go
    }

    /** si sta aspettando che la linea si liberi, e i [BUSY_MS] non sono ancora passati? Non è un tentativo fallito: non deve fermare niente */
    fun waits(code: Int, at: Long): Boolean = !was && code < DECODER && busyAt > 0L && at - busyAt < BUSY_MS
    /** la pausa mentre si aspetta: quella di sempre ([wait]), ma non oltre i [BUSY_MS]; e dove ci si sarebbe fermati ([Riapri.STOP]) si riprova */
    fun pause(wait: Long, at: Long): Long = minOf(if (wait == Riapri.STOP) STOP_MS else wait, (busyAt + BUSY_MS - at).coerceAtLeast(Fermo.MIN_WAIT_MS))
}

/**
 * 4.1.29: quali «no» del server il lettore deve dire subito. Di suo, prima di dirlo all'app, richiede lo stesso indirizzo altre tre volte: quasi quattro
 * secondi, e con lo schermo nero sono tutti secondi persi. Fuori da questi casi resta la regola di serie, com'è sempre stata:
 *  - la lista dell'HLS di partenza, quando quel «no» basta per passare al TS ([HlsNo.now]);
 *  - la lista dell'HLS messo in fretta al posto di un TS nero ([hls]): ogni rifiuto. Le pause le decide l'app, una richiesta al secondo ([Nero.slotWait]);
 *    prima i 5 secondi dell'HLS se li mangiavano le tre richieste del lettore, e con un solo collegamento il canale partiva dopo un minuto e mezzo. Lo
 *    stesso per l'HLS imparato ([Ricordo]) che la linea rifiuta ([Nero.MINE_MS]);
 *  - il TS ancora nero, con l'altro formato mai provato ([ts]): solo se il server dice che quell'indirizzo non c'è (404, 410…);
 *  - lo stesso per la lista dell'HLS di partenza senza profilo ([home]), dove [HlsNo] non conta: il TS partiva dopo 3 secondi (visto con la TV simulata);
 *  - il TS chiesto perché l'HLS di partenza diceva «occupato» ([line]): se lo dice anche lui è la linea, e una risposta basta.
 * Lo legge il filo del lettore ([Players]), lo scrive la schermata a ogni apertura. Appena il canale parte si spegne ([close]). Prove in HlsNoTest.
 */
object Subito {
    @Volatile private var hls = false
    @Volatile private var ts = false
    @Volatile private var line = false
    @Volatile private var home = false
    /** si apre adesso: [hls] = l'HLS messo in fretta, o quello imparato; [ts] = un TS che, se non c'è, lascia il posto all'altro formato; [line] = il TS chiesto perché l'HLS
     *  di partenza diceva «occupato»; [home] = l'HLS di partenza senza profilo */
    fun open(hls: Boolean, ts: Boolean, line: Boolean = false, home: Boolean = false) { this.hls = hls; this.ts = ts; this.line = line; this.home = home }
    /** il canale è partito, o la schermata non lo sta più aprendo */
    fun close() { hls = false; ts = false; line = false; home = false }
    /** [list] = è la lista di un HLS; [http] = il codice del server (0 = nessuna risposta); [at] = adesso */
    fun now(list: Boolean, http: Int, at: Long): Boolean {
        if (!list) return (ts && http >= 400 && Nero.sureNo(0, http)) || (line && http in Occupata.DICE)
        val no = HlsNo.opening
        no?.heard(http, at)
        return no?.now(0, http, at) == true || (hls && http >= 400) || (home && http >= 400 && Nero.sureNo(0, http))
    }
}
