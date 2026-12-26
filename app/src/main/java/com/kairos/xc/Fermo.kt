package com.kairos.xc

/**
 * 4.1.26 (prova) «Immagine ferma: rimedi veri» (22 dicembre 2026; il titolare: «Trova la causa, sistema tutto una volta per sempre»).
 * Con «Come MirkoTeam» e «Come MaxPlayer» un'immagine ferma con l'audio che va (spesso il PRIMO fotogramma di un canale appena aperto, e poi
 * più niente) aveva una risposta sola: aspettare 10 secondi e riaprire lo STESSO indirizzo con lo STESSO lettore. Si fermava di nuovo allo
 * stesso modo, e dopo quattro volte usciva «Canale non disponibile». I rimedi veri c'erano solo senza profilo. Ora, con un profilo:
 *  1. se l'immagine si ferma APPENA APERTO il canale (i primi fotogrammi e poi più niente) si passa subito all'altro formato: dal TS
 *     all'HLS, dall'HLS al TS ([steps]; il titolare: «se cerca ts e non va passa a hls, e se poi hls non va passa al ts»). Se si ferma
 *     dopo un po' di visione, la prima volta si riapre lo stesso canale così com'è ([SAME], il controllo: se basta era un singhiozzo);
 *  2. se si ferma DI NUOVO ci si accorge dopo [SEC] secondi e ogni riapertura cambia UNA cosa: l'altro formato, la lettura del TS
 *     semplice al posto di quella speciale (o il contrario), la decodifica software (solo dove il dispositivo ce la fa: [softOk], e
 *     solo se poi l'immagine è fluida: [healthy]). Un rimedio che non serve si toglie prima di provare il successivo. Anche un canale
 *     che non parte per niente prova l'altro formato: subito se si apre ma non arriva nulla, ogni due tentativi per un errore di formato ([flip]);
 *  3. finiti i rimedi non si martella il server: il canale resta com'è, con il suo audio, per [REST_MS], poi si ricomincia;
 *  4. un canale di cui si è già vista un'immagine non finisce più in «Canale non disponibile» ([Riapri.next], «shown») e non passa a VLC
 *     (VLC ha il suo «Canale non disponibile»): VLC resta l'ultimo tentativo solo per un canale che non si è mai visto;
 *  5. il rimedio che ha rimesso in moto l'immagine si dice al pannello e si ricorda per quel canale ([FermoMemo]): la volta dopo il
 *     canale parte già così. Il controllo, se è bastato lui, non insegna niente.
 * «Lettura semplice» = il TS letto come fa ExoPlayer di serie (e MaxPlayer), senza le due opzioni speciali. Il riattacco sotto il lettore
 * ([StitchSource]) resta com'è. Che siano le due opzioni a fermare l'immagine sui decoder MediaTek è un sospetto forte, non una prova: per
 * questo ogni riga porta al pannello i contatori del decoder ([proof]) e l'app non cambia lettura a tutta la TV da sola.
 * Tutto spento con la voce del pannello «x.fermo» = «off»: allora è la 4.1.25, pari pari. Qui solo le regole, senza Android (FermoTest).
 *
 * 4.1.27 (26 dicembre 2026, dopo due revisioni: diventa l'aggiornamento per tutti, non deve mai andare peggio della 4.1.24):
 *  - il cambio di formato dopo [FIRST_SEC] secondi è una PROVA: se l'altro formato non va, per qualunque motivo, si torna subito
 *    all'indirizzo di partenza con i 10 secondi di sempre (un canale che parte da solo dopo 5-9 secondi si vede), prima di ogni altro
 *    rimedio. E per qualche giorno ci si ricorda che lì l'altro formato non serve ([note]). Se però la prova non diceva niente (linea
 *    occupata, HLS lento: [proven]) e quello di partenza resta fermo per tutti i suoi 10 secondi, l'altro formato si riprova subito ([again]);
 *  - il formato scelto dall'app che peggiora si lascia dopo pochi guai, senza fare avanti e indietro ([FermoFmt]);
 *  - un'immagine che cambia ogni qualche secondo (radio con la copertina) non è ferma ([lean], [slow]);
 *  - dopo un HLS scelto dall'app una risposta «occupato» sul canale dopo si aspetta ([slotHold]).
 */
object Fermo {
    /** accesa di serie, e solo con uno dei due profili; il pannello la spegne con «off» */
    fun on(told: String?): Boolean = told != "off"
    fun now(): Boolean = on(Remote.value("x.fermo"))

    /* ---- 1: quando ci si accorge ---- */
    const val SEC = 6
    /**
     * Secondi di immagine ferma con l'audio che va prima di fare qualcosa. [again] = in questo episodio l'immagine si è già fermata una
     * volta (o il canale parte da un rimedio ricordato): solo allora si fa prima. La prima volta restano i 10 secondi di sempre: un canale
     * che parte lontano dal suo primo fotogramma intero, o che manda un'immagine ogni 6-10 secondi, non è fermo. [dropping] = in quei
     * secondi il decoder ha buttato fotogrammi: lavora ma è in ritardo, può riprendersi da solo, e restano i 10 secondi. 4.1.27, [slow] =
     * il canale manda un'immagine ogni tanto (radio con la copertina, [lean] e [slow]): sempre i 10 secondi della 4.1.24
     */
    fun sec(again: Boolean, dropping: Boolean, slow: Boolean = false): Int = if (again && !dropping && !slow) SEC else Modo.FREEZE_SEC
    /** canale appena aperto che resta fermo ai primi fotogrammi, con l'altro formato a disposizione: dopo così pochi secondi si passa
     *  all'altro formato (il titolare: «10 secondi sono tanti, il cliente cambia prima»). Restano i 10 se il decoder butta fotogrammi */
    const val FIRST_SEC = 4
    fun first(dropping: Boolean, slow: Boolean = false): Int = if (dropping || slow) Modo.FREEZE_SEC else FIRST_SEC
    /** 4.1.27: tempo che ha l'altro formato, provato dopo [FIRST_SEC] secondi, per far vedere qualcosa; poi si torna a quello di partenza.
     *  [startMs] = scorta chiesta prima di partire: chi ne vuole di più aspetta di più */
    fun tryMs(startMs: Int): Long = Modo.lightMs(startMs) + 2_000L

    /* ---- 4.1.27: un'immagine ogni tanto non è un'immagine ferma ---- */
    const val LEAN_KBPS = 600L
    const val LEAN_BYTES = 1_000_000L
    /**
     * Il canale manda troppo poco per essere una TV: è una radio con una copertina. [bytes] arrivati in [ms] (di orologio per il TS, di
     * video per l'HLS), [total] da quando si è aperto. Si guarda solo se non si sa quanti fotogrammi al secondo ha. Meno di 3 secondi = non si sa
     */
    fun lean(bytes: Long, ms: Long, total: Long, few: Boolean = false): Boolean {
        val k = if (few) FEW_X else 1L
        return ms >= 3_000L && total < LEAN_BYTES * k && bytes * 8 / ms < LEAN_KBPS * k
    }
    /** [few]: nei secondi fermi il decoder non ha ricevuto quasi niente ([queued] dati): può essere una copertina che cambia ogni 5-9 secondi, e
     *  una radio così può mandare anche 2 Mbit/s. Il limite per dirla radio diventa [FEW_X] volte più alto. Una TV ferma con pochi dati non
     *  perde il rimedio: ha i 10 secondi di sempre al posto di [FIRST_SEC] */
    const val FEW_X = 4L
    fun few(queued: Int): Boolean = queued <= 1
    /** dopo [gapSec] secondi fermi sono arrivati [frames] fotogrammi: così fa una copertina che si rinnova. Un canale che riparte ne manda tanti */
    fun tick(gapSec: Int, frames: Int): Boolean = gapSec >= 3 && frames in 1..3
    /** [ticks] = quante volte è successo su questo canale scelto: una può essere un caso, due no */
    fun slow(ticks: Int): Boolean = ticks >= 2
    /** il motivo più lungo che il pannello tiene per intero */
    const val WHY_MAX = 120

    /* ---- 2: la scala dei rimedi ---- */
    const val SAME = "same"
    const val TS = "ts"
    const val SOFT = "soft"
    const val FMT = "fmt"
    const val VLC = "vlc"
    /** i rimedi come si ricordano ([FermoMemo]): la lettura e il formato con il loro nome, non «l'altro» */
    const val TS_PLAIN = "ts-plain"
    const val TS_SPECIAL = "ts-special"
    const val FMT_HLS = "fmt-hls"
    const val FMT_TS = "fmt-ts"

    /**
     * Gradini di un episodio, in ordine (il titolare, 22 dicembre 2026: «se cerca ts e non va passa a hls, e se poi hls non va passa al ts»).
     * [atStart] = l'immagine si è fermata ai primi fotogrammi di un'apertura: il canale così non parte, non c'è niente da ricontrollare, e
     * si passa SUBITO all'altro formato. Se invece si è fermata dopo un po' di visione, il primo gradino è la riapertura di prima ([SAME],
     * il controllo: può essere un singhiozzo). Poi, sempre: l'altro formato, la lettura del TS cambiata, la decodifica software, VLC.
     * [ts] = il canale è un TS; [soft] = la decodifica software si può accendere; [altFmt] = il canale ha anche l'altro formato; [vlc] =
     * si può passare a VLC; [skip] = gradino da non fare (è il rimedio con cui il canale sta già andando, o quello ricordato che non è
     * servito). Mai vuota: se non c'è niente da cambiare resta la riapertura di prima.
     * 4.1.27: subito dopo l'altro formato provato [atStart] c'è di nuovo [SAME], il ritorno all'indirizzo di partenza: il canale poteva
     * partire da solo dopo 5-9 secondi. [quick] = no se ha già avuto i suoi 10 secondi: allora non serve ridarglieli. [fmtLast] = su
     * questo canale l'altro formato non è servito (o lo si è appena lasciato): si prova per ultimo, dopo la lettura e la decodifica.
     */
    fun steps(atStart: Boolean, ts: Boolean, soft: Boolean, altFmt: Boolean, vlc: Boolean, skip: String = "", fmtLast: Boolean = false, quick: Boolean = true): List<String> {
        val l = ArrayList<String>(5)
        val fmt = altFmt && skip != FMT
        if (!atStart) l.add(SAME)
        if (fmt && !fmtLast) { l.add(FMT); if (atStart && quick) l.add(SAME) }
        if (ts && skip != TS) l.add(TS)
        if (soft && skip != SOFT) l.add(SOFT)
        if (fmt && fmtLast) l.add(FMT)
        if (vlc) l.add(VLC)
        if (l.isEmpty()) l.add(SAME)
        return l
    }

    /**
     * Il canale non parte per un guaio che non è l'immagine ferma (per quella c'è la scala): si prova l'altro formato? Solo finché il
     * canale non ha mai mostrato un'immagine ([shown]; 4.1.27: con il formato in uso, non con l'altro. Prima bastava averne vista una con
     * l'HLS e, tolto quello, un TS che non parte restava lì per sempre). Subito se «si apre ma non arriva niente» ([stall]: ha già aspettato 15-25
     * secondi); ogni due tentativi falliti di fila ([fails]) per un errore che non è di rete (formato, decoder). Mai se il server
     * rifiuta o è occupato ([net] senza [stall], oppure [refused]): cambiare formato non libera la linea, e si farebbe solo un
     * collegamento in più. [useless] = lì l'altro formato non era servito: si riprova prima un'altra volta quello in uso.
     */
    fun flip(shown: Boolean, stall: Boolean, net: Boolean, refused: Boolean, fails: Int, useless: Boolean = false): Boolean =
        !shown && !refused && fails > 0 && ((stall && (!useless || fails >= 2)) || (!net && fails % 2 == 0))

    /** il gradino dopo i [done] già fatti; null = finiti */
    fun next(done: Int, steps: List<String>): String? = steps.getOrNull(done)
    /** 4.1.27: il gradino in prova [trying] è il cambio di formato fatto dopo pochi secondi? Allora il prossimo è il ritorno all'indirizzo
     *  di partenza, e ci si va al primo guaio, qualunque sia */
    fun quickTry(trying: String, done: Int, steps: List<String>): Boolean = base(trying) == FMT && next(done, steps) == SAME
    /**
     * 4.1.27: il guaio dato dall'altro formato è una prova contro di lui? Sì un'immagine ferma, un formato rotto, un 404. No la linea occupata, il
     * collegamento caduto, il server in difficoltà (5xx) o un HLS che non fa in tempo a partire: lì non si sa ancora
     */
    fun proven(freeze: Boolean, net: Boolean, busy: Boolean, http: Int): Boolean = freeze || (!busy && (!net || http in 400..499))
    /** la prova dopo pochi secondi non diceva niente: dopo il ritorno all'indirizzo di partenza ([SAME], il gradino numero [done]) l'altro
     *  formato si riprova, stavolta con tutto il suo tempo, prima della lettura semplice e della decodifica software */
    fun again(steps: List<String>, done: Int): List<String> = steps.take(done + 1) + FMT + steps.drop(done + 1)
    /** quanto si aspetta la linea «occupata» sull'altro formato in prova, da quando lo dice: 429, 458 e 509 vogliono dire proprio quello (è
     *  l'apertura appena chiusa, e c'è chi la conta per mezzo minuto), 403 e 503 possono voler dire altro */
    fun busyMs(http: Int): Long = if (http == 429 || http == 458 || http == 509) SLOT_MS else 15_000L

    /** finita la scala: per così tanto non si riapre più niente (il canale va avanti con l'audio e l'ultima immagine), poi si ricomincia */
    const val REST_MS = 60_000L
    fun resting(now: Long, until: Long): Boolean = now < until
    /** 4.1.27: rimedi finiti, prima del riposo: il canale in onda può restare com'è? Solo se è già l'indirizzo giusto ([same]: non l'ultimo provato),
     *  con il lettore di serie ([built]) e sta andando ([playing]); altrimenti si riapre una volta */
    fun restAsIs(freeze: Boolean, same: Boolean, built: Boolean, playing: Boolean): Boolean = freeze && same && built && playing
    const val REST_NOTE = "L'immagine non arriva: riprovo tra poco"

    /** lettura in uso davvero. [told] = null quella di serie (speciale; semplice solo sulle chiavette da 1 GB, [device] «D»), true semplice, false speciale */
    fun plain(told: Boolean?, device: String?): Boolean = told ?: (device == "D")
    /** il gradino «ts»: dalla speciale alla semplice (true), dalla semplice alla speciale (false) */
    fun toggle(told: Boolean?, device: String?): Boolean = !plain(told, device)
    /** due lettori costruiti così leggono il TS allo stesso modo? */
    fun same(a: Boolean?, b: Boolean?, device: String?): Boolean = plain(a, device) == plain(b, device)
    /** nome con cui si ricorda il gradino [step]: [plain] = lettura a cui è passato «ts»; [hls] = formato a cui è passato «fmt». "" = non si ricorda */
    fun memo(step: String, plain: Boolean = false, hls: Boolean = false): String = when (step) {
        TS -> if (plain) TS_PLAIN else TS_SPECIAL
        FMT -> if (hls) FMT_HLS else FMT_TS
        SOFT -> SOFT
        else -> ""
    }
    /**
     * 4.1.27: l'altro formato (quello che si chiama HLS se [hls]) è stato provato e non è servito: come si scrive ([FermoMemo.useless]).
     * Senza una prova ([proven]) vale un giorno, quanto basta per non pagare di nuovo il cambio dopo pochi secondi a ogni apertura
     */
    fun note(hls: Boolean, proven: Boolean): String = (if (proven) "no-" else "busy-") + (if (hls) "hls" else "ts")
    /** il gradino da cui viene un rimedio ricordato */
    fun base(memo: String): String = when (memo) { TS_PLAIN, TS_SPECIAL -> TS; FMT_HLS, FMT_TS -> FMT; else -> memo }

    /** scritta per le righe del pannello */
    fun label(step: String): String = when (step) {
        TS_PLAIN -> "lettura semplice del video"
        TS_SPECIAL -> "lettura speciale del video"
        SOFT -> "decodifica software"
        FMT_HLS -> "altro formato (HLS)"
        FMT_TS -> "altro formato (TS)"
        VLC -> "passato a VLC"
        else -> "riaperto lo stesso canale"
    }

    /* ---- la decodifica software: solo dove serve davvero ---- */
    /** si può provare su questo video? Solo H.264 fino a 1080 righe (sopra, o in HEVC, le chiavette danno pochi fotogrammi al secondo);
     *  sulle chiavette da 1 GB ([device] «D») solo fino alla SD, come sempre. Misura o formato non ancora noti = no */
    fun softOk(height: Int, mime: String?, device: String?): Boolean =
        mime == "video/avc" && height in 1..(if (device == "D") 576 else 1080)
    /** tempo massimo per vedere se la decodifica software dà un'immagine fluida; poi il gradino è fallito */
    const val SOFT_MS = 30_000L
    /**
     * L'immagine tornata con la decodifica software è fluida? [frames] mostrati e [dropped] buttati in [ms]; [fps] = quelli del canale
     * (0 = non si sa). Servono almeno 12 fotogrammi al secondo (o il 60% di quelli del canale, se sono di più) e pochi buttati: un
     * fotogramma ogni tanto non è un rimedio, è un'altra immagine a scatti, e non si ricorda.
     */
    fun healthy(frames: Int, dropped: Int, ms: Long, fps: Float): Boolean {
        if (ms < 1000L) return false
        val per = frames * 1000f / ms
        // (un centesimo di margine: 30 fotogrammi al secondo su un canale da 50 sono proprio il 60%, e i conti con la virgola non sono esatti)
        return per + 0.01f >= maxOf(12f, if (fps > 0f) fps * 0.6f else 0f) && dropped * 3 <= frames
    }

    /* ---- attese ---- */
    /** dopo un'immagine ferma si riapre mai prima di così («Mai zero», vedi [Modo.delayMs]): anche con MirkoTeam e «x.vero» */
    const val MIN_WAIT_MS = 800L
    /** un gradino della scala non aspetta mai più di così, con tutti e due i profili: il giro ha già il suo riposo ([REST_MS]) */
    const val STEP_MAX_MS = 2_000L

    /**
     * Pausa prima di riaprire. [wait] = quella del profilo ([Riapri.next]); [freeze] = il guaio è un'immagine ferma o nera; [stepped] = si
     * sta provando un gradino della scala; [slow] = canale già visto che continua a dare un guaio per cui prima ci si sarebbe fermati con il
     * messaggio (non di rete, oppure di rete senza «x.vero» su un canale mai andato per 10 secondi); [fails] = tentativi di fila.
     * Senza più il messaggio un guaio così sarebbe una riapertura al secondo per sempre: dal quinto tentativo di fila si aspetta 2, 4, 8,
     * 16, 30 secondi, con tutti e due i profili (mai meno di quanto aspettava già il profilo).
     */
    fun waitMs(wait: Long, freeze: Boolean, stepped: Boolean, slow: Boolean, fails: Int): Long {
        if (stepped) return wait.coerceIn(MIN_WAIT_MS, STEP_MAX_MS)
        val w = if (freeze) maxOf(wait, MIN_WAIT_MS) else wait
        return if (slow && fails > Modo.TRIES) maxOf(w, backoff(fails)) else w
    }
    /** 2, 4, 8, 16, 30 secondi dal quinto tentativo di fila; prima niente */
    fun backoff(fails: Int): Long = if (fails > Modo.TRIES) Modo.delayMs(Modo.MAX, fails - Modo.TRIES) else 0L

    /* ---- 4.1.27: linee con un solo collegamento, dopo un HLS scelto dall'app ---- */
    /** un HLS non ha un collegamento da chiudere: certi fornitori lo contano ancora «in uso» per una trentina di secondi */
    const val SLOT_MS = 40_000L
    /** una risposta «occupato» (403, 458, 509…) adesso può essere ancora l'HLS di prima? [hlsAt] = ultimo momento in cui riceveva dati, 0 = mai */
    fun slotHold(now: Long, hlsAt: Long): Boolean = hlsAt > 0L && now - hlsAt in 0 until SLOT_MS
    /** pausa prima di richiedere il canale per la [n]ª volta (da 1) mentre si aspetta che la linea si liberi */
    fun slotWait(n: Int): Long = (1_000L + 1_000L * n.coerceAtLeast(1)).coerceAtMost(5_000L)

    /* ---- 4: il pannello lo deve sapere ---- */
    const val UNSOLVED = "il canale continua a fermarsi: l'app riprova da sola"
    /** la riga «non risolto», una per canale scelto ([told] = già mandata), quando i tentativi di fila arrivano a [Modo.TRIES] e non ci si
     *  ferma. [quietNet] = guaio di rete con «x.vero»: lì resta il silenzio della 4.1.24 (un server occupato per venti secondi a inizio
     *  partita non è un errore vero; c'è già il controllo dell'operatore) */
    fun unsolved(told: Boolean, fails: Int, quietNet: Boolean): Boolean = !told && fails >= Modo.TRIES && !quietNet

    /* ---- la lettura semplice scelta dall'app non mostra niente ---- */
    /** secondi con il video riconosciuto ma senza nessuna immagine prima di lasciare la lettura semplice (certi canali hanno bisogno di
     *  quella speciale per partire). [startMs] = scorta chiesta prima di partire: chi ne vuole di più aspetta di più, come in [Modo.lightMs] */
    fun blindSec(startMs: Int): Int = (Modo.lightMs(startMs) / 1000L).toInt()

    /* ---- il rimedio ricordato non va più ---- */
    /** l'immagine si è fermata nei primi fotogrammi dell'apertura ([frames] mostrati fin lì): con il rimedio ricordato il canale non
     *  parte, e allora si dimentica. Se si ferma dopo minuti di visione è un guaio nuovo: il rimedio resta e si riapre */
    const val START_FRAMES = 50
    fun atStart(frames: Int): Boolean = frames in 0..START_FRAMES

    /* ---- le prove per la causa ---- */
    /**
     * Coda del motivo di ogni riga «immagine ferma» (l'inizio resta «immagine ferma…» o «video nero…»: il pannello le riconosce da lì).
     * [frames] = fotogrammi mostrati da questa apertura; [queued] = dati dati al decoder nei secondi fermi; [dropped] = fotogrammi buttati
     * in quei secondi; [joins] = riattacchi sotto il lettore, l'ultimo [joinAgoSec] secondi fa (meno di 0 = non si sa); [plain] = lettura
     * del TS (null = non è un TS); [sw] = decoder software (null = non si sa). Corta: il pannello tiene 120 caratteri del motivo.
     * In coda tanti e mostrati zero = decoder muto; buttati che crescono = video in ritardo; in coda zero = fotogrammi tenuti da parte.
     */
    fun proof(frames: Int, queued: Int, dropped: Int, joins: Int, joinAgoSec: Int, plain: Boolean?, sw: Boolean?): String =
        " · fotogrammi $frames, coda $queued, saltati $dropped, riattacchi $joins" + (if (joins > 0 && joinAgoSec >= 0) " ($joinAgoSec s fa)" else "") +
            (if (plain == null) "" else if (plain) " · semplice" else " · speciale") + (if (sw == null) "" else if (sw) " · sw" else " · hw")
}
