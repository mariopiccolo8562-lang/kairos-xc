package com.kairos.xc

/**
 * 4.1.14 (18 dicembre 2026; il titolare: «tutte queste voci me li metti», una volta come MirkoTeam e una come MaxPlayer, e «i pulsanti
 * nel pannello ci sono già, usa quelli»). La TV in diretta con uno dei due profili del pannello si comporta così:
 *
 *                              Come MirkoTeam                        Come MaxPlayer
 *  schermo intero              lo stesso video si allarga ([PvLend]), in tutti e due
 *  fermo senza errore          si aspetta (15 s in HLS, 25 s in TS; 10 s se in TS non arriva più niente), poi si riapre lo stesso canale
 *  errore                      si riapre subito, HLS e TS a turno,   si riprova aspettando ogni volta di più (2, 4, 8… 30 s)
 *                              senza limite
 *  «Canale non disponibile»    solo se il video non parte dopo [TRIES] tentativi
 *  scorta                      10 s; parte con 2,5 e riparte con 5   parte con 1-1,5 s, riparte con 2,5-3
 *
 * Il profilo si riconosce dalle voci che il pulsante del pannello manda già (il segno del pulsante non arriva all'app).
 * Film, serie e le TV con un altro profilo restano come prima. Logica pura, provata in ModoTest.
 *
 * 4.1.24: con la voce «x.vero» del pannello le righe «errore» e «Canale non disponibile» diventano quelle delle due app vere (stesso
 * indirizzo, mai fermi per la rete: vedi [Vero]); la regola per riaprire, comune al riquadro dell'anteprima, è in [Riapri].
 *
 * 4.1.26: l'immagine ferma con l'audio che va non si riapre più ogni volta allo stesso modo, e un canale già visto non finisce più in
 * «Canale non disponibile»: vedi [Fermo] (accesa di serie con i due profili; «x.fermo» = «off» la spegne e tutto resta come qui sopra).
 */
object Modo {
    const val OFF = 0
    const val MIRKO = 1
    const val MAX = 2

    /** tentativi falliti di fila, con il video mai partito davvero, prima di «Canale non disponibile» */
    const val TRIES = 4
    /** visione buona di fila che azzera i tentativi */
    const val GOOD_SEC = 10

    fun of(engine: String, fmt: String, adapt: String, drain: String, buffer: String, quality: String): Int = when {
        adapt != "false" || drain != "false" || buffer != "balanced" || fmt != "ts" -> OFF
        engine == "exo" && quality == "auto" -> MIRKO
        engine == "auto" && quality == "max" -> MAX
        else -> OFF
    }

    /** 4.1.21 (il titolare: «Mirko rimane intatto aggiungendo solo opzioni»): il profilo detto dal pannello vince sulle voci, così qualità
     *  adattiva, qualità, buffer, formato e lettore si aggiungono senza toglierlo */
    fun pick(told: String?, seen: Int): Int = when (told) { "mt" -> MIRKO; "mxp" -> MAX; else -> seen }

    fun now(): Int = pick(Remote.value("x.mode"), seen())
    private fun seen(): Int = of(Remote.engine("live"), Remote.liveFmt(), Remote.player("o.adaptQ", "true"), Remote.player("o.drainQ", "true"),
        Remote.player("p.buffer", "mt"), Remote.player("p.quality", "auto"))

    fun label(m: Int): String = if (m == MIRKO) "come MirkoTeam" else "come MaxPlayer"

    /** scorta della diretta; [tiny] = chiavetta da 1 GB */
    /** la scorta del profilo vale se il pannello non ne ha aggiunta un'altra (Piccola, Grande) o dei secondi suoi */
    fun ownBuf(m: Int, setting: String, sec: Int): Boolean = m != OFF && sec <= 0 && setting == "balanced"

    fun buf(m: Int, tiny: Boolean): Players.Buf = when {
        m == MIRKO -> Players.Buf(Regole.i(Reg.MT_MIN), Regole.i(Reg.MT_MAX), Regole.i(Reg.MT_START), Regole.i(Reg.MT_BACK), if (tiny) 16 else 24, 0) // 10, 12, 2,5 e 5 s
        tiny -> Players.Buf(6_000, 18_000, 1_000, 2_500, 16, 0)
        else -> Players.Buf(Regole.i(Reg.MX_MIN), Regole.i(Reg.MX_MAX), Regole.i(Reg.MX_START), Regole.i(Reg.MX_BACK), 32, 0) // 8, 25, 1,5 e 3 s
    }

    /** 4.1.20: scorta del lettore dell'anteprima, che al 2° OK diventa lo schermo intero ([PvLend]). Con i secondi scelti dal titolare
     *  ([sec]: «MirkoTeam Medio» 5, «MirkoTeam Piano» 8) vale quella scorta anche qui; prima entrando dall'anteprima non contava.
     *  20 dicembre 2026 (il titolare: «tra anteprima e schermo intero fa la rotellina, con la 19 no»): i secondi scelti valgono come scorta che si
     *  riempie mentre il canale va; si parte e si riparte come nella 4.1.19, senza aspettare 5 o 8 secondi */
    /** 4.1.23: [set] = scorta di un «Buffer» aggiunto al profilo (Piccola, Grande…), null = quella del profilo: stessa regola dei secondi */
    fun preview(m: Int, tiny: Boolean, sec: Int, cls: Int, set: Players.Buf? = null): Players.Buf { val b = buf(m, tiny); val s = (if (sec > 0) Players.secBuf(cls, sec, tiny) else set) ?: return b; return Players.Buf(s.min, s.max, minOf(b.start, s.min), minOf(b.rebuffer, s.min), maxOf(s.mb, b.mb), 0) }

    /** 4.1.23: «Scorta» (x.stab) nel lettore dell'anteprima: si parte e si riparte come prima, cresce solo quanto si può mettere da parte */
    fun previewStab(b: Players.Buf, sec: Int): Players.Buf = if (sec <= 0) b else Players.Buf(b.min, Steady.maxBufferMs(b.max, sec), b.start, b.rebuffer, b.mb, b.back)

    /** attesa prima di riaprire un canale fermo, o che non parte, senza nessun errore */
    fun waitMs(fmt: String): Long = if (fmt == "hls") Regole.l(Reg.WAIT_HLS) else Regole.l(Reg.WAIT_TS) // 15 e 25 s
    /** 4.1.20: in TS, a visione partita, il server non manda più NIENTE da così tanto: aspettare non serve, si riapre. Se i dati arrivano
     *  piano si aspetta [waitMs] come prima. In HLS i pezzi arrivano ogni 6-10 secondi: lì vale sempre [waitMs] */
    val DEAD_MS: Long get() = Regole.l(Reg.WAIT_DEAD) // 10 s
    fun dead(fmt: String, started: Boolean, stuckMs: Long, noDataMs: Long): Boolean = fmt == "ts" && started && stuckMs >= DEAD_MS && noDataMs >= DEAD_MS
    /** immagine ferma con l'audio che va avanti (4.1.26: con [Fermo] ci si accorge dopo [Fermo.SEC] secondi; questi restano se il decoder butta fotogrammi) */
    val FREEZE_SEC: Int get() = Regole.i(Reg.MODO_FREEZE) // 10; 4.1.20: era 15

    /** pausa prima di riaprire dopo [fails] tentativi falliti di fila (1 = il primo). Mai zero: una linea con un solo collegamento
     *  deve vedere chiuso quello di prima, e un server che rifiuta non va martellato */
    fun delayMs(m: Int, fails: Int): Long =
        if (m == MIRKO) (if (fails <= TRIES) 800L else 2_000L)
        else minOf(2_000L shl (fails - 1).coerceIn(0, 4), 30_000L)

    /** basta: solo se il video non è mai partito davvero */
    fun stop(played: Boolean, fails: Int): Boolean = !played && fails >= TRIES

    /** indirizzo del prossimo tentativo: MirkoTeam alterna i formati dopo un errore; 4.1.20: anche quando riaprire lo stesso canale non è
     *  bastato ([fails] = tentativi di fila, 2 = il secondo) */
    fun nextIdx(m: Int, error: Boolean, idx: Int, size: Int, fails: Int = 1): Int = if (m == MIRKO && size > 1 && (error || fails % 2 == 0)) (idx + 1) % size else idx

    /* 4.1.20, regola n. 1 del titolare («meglio scendere di qualità che bloccarsi»): con MirkoTeam, se il canale si blocca di continuo, una
       versione più leggera dello stesso canale (FHD → HD), se c'è. Solo dopo blocchi veri e solo per quel canale: scegliendolo di nuovo
       riparte dalla versione di prima. «Come MaxPlayer» resta sulla qualità scelta, come l'app vera */
    const val LIGHT_FAILS = 3
    const val LIGHT_EPS = 3
    const val LIGHT_WIN_MS = 5 * 60_000L
    const val LIGHT_MAX = 2
    /** 4.1.23: la versione più leggera ha 6 secondi per partire, poi si torna a quella che andava ([Ritorno]). Se il titolare ha chiesto
     *  più scorta prima di partire ([startMs]: Medio 5 s, Piano 8 s) quei secondi si aggiungono */
    fun lightMs(startMs: Int): Long = 6_000L + (startMs - 2_500).coerceAtLeast(0)
    /** 4.1.23: rifiuti di fila ([http]) da aspettare subito dopo una discesa, prima di dire che la versione leggera non va. 429, 458 e 509 dicono
     *  proprio «linea già occupata»: con un solo collegamento certi fornitori contano quello di prima anche per 15 secondi, e tornare indietro
     *  non servirebbe, sarebbe occupata anche lì. 403 e 503 possono voler dire altro: tre volte, come sempre */
    fun slotMax(m: Int, http: Int): Int = if (m != OFF && (http == 429 || http == 458 || http == 509)) 6 else 3
    /** 4.1.23: una versione leggera rimasta muta o nera si salta per così tanto, non per sempre: può essere stato il server, giù per tutte */
    const val QUIET_MS = 10 * 60_000L
    /** [fails] riaperture di fila, [eps] blocchi visti negli ultimi 5 minuti, [downs] discese già fatte su questo canale.
     *  4.1.21: con la qualità adattiva aggiunta al profilo ([adapt]) scende già al secondo blocco, anche «Come MaxPlayer» */
    fun lighter(m: Int, played: Boolean, fails: Int, eps: Int, downs: Int, adapt: Boolean = false): Boolean {
        if (m == OFF || !played || downs >= LIGHT_MAX || (m == MAX && !adapt)) return false
        return fails >= (if (adapt) 2 else LIGHT_FAILS) || eps >= (if (adapt) 2 else LIGHT_EPS)
    }
}
