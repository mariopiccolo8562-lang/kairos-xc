package com.kairos.xc

/**
 * 4.1.14 (18 dicembre 2026; il titolare: «tutte queste voci me li metti», una volta come MirkoTeam e una come MaxPlayer, e «i pulsanti
 * nel pannello ci sono già, usa quelli»). La TV in diretta con uno dei due profili del pannello si comporta così:
 *
 *                              Come MirkoTeam                        Come MaxPlayer
 *  schermo intero              lo stesso video si allarga ([PvLend]), in tutti e due
 *  fermo senza errore          si aspetta (15 s in HLS, 25 s in TS), poi si riapre lo stesso canale
 *  errore                      si riapre subito, HLS e TS a turno,   si riprova aspettando ogni volta di più (2, 4, 8… 30 s)
 *                              senza limite
 *  «Canale non disponibile»    solo se il video non parte dopo [TRIES] tentativi
 *  scorta                      10 s; parte con 2,5 e riparte con 5   parte con 1-1,5 s, riparte con 2,5-3
 *
 * Il profilo si riconosce dalle voci che il pulsante del pannello manda già (il segno del pulsante non arriva all'app).
 * Film, serie e le TV con un altro profilo restano come prima. Logica pura, provata in ModoTest.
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

    fun now(): Int = of(Remote.engine("live"), Remote.liveFmt(), Remote.player("o.adaptQ", "true"), Remote.player("o.drainQ", "true"),
        Remote.player("p.buffer", "mt"), Remote.player("p.quality", "auto"))

    fun label(m: Int): String = if (m == MIRKO) "come MirkoTeam" else "come MaxPlayer"

    /** scorta della diretta; [tiny] = chiavetta da 1 GB */
    fun buf(m: Int, tiny: Boolean): Players.Buf = when {
        m == MIRKO -> Players.Buf(10_000, 12_000, 2_500, 5_000, if (tiny) 16 else 24, 0)
        tiny -> Players.Buf(6_000, 18_000, 1_000, 2_500, 16, 0)
        else -> Players.Buf(8_000, 25_000, 1_500, 3_000, 32, 0)
    }

    /** 4.1.20: scorta del lettore dell'anteprima, che al 2° OK diventa lo schermo intero ([PvLend]). Con i secondi scelti dal titolare
     *  ([sec]: «MirkoTeam Medio» 5, «MirkoTeam Piano» 8) vale quella scorta anche qui; prima entrando dall'anteprima non contava */
    fun preview(m: Int, tiny: Boolean, sec: Int, cls: Int): Players.Buf = if (sec > 0) Players.secBuf(cls, sec, tiny) else buf(m, tiny)

    /** attesa prima di riaprire un canale fermo, o che non parte, senza nessun errore */
    fun waitMs(fmt: String): Long = if (fmt == "hls") 15_000L else 25_000L
    /** immagine ferma con l'audio che va avanti */
    const val FREEZE_SEC = 15

    /** pausa prima di riaprire dopo [fails] tentativi falliti di fila (1 = il primo). Mai zero: una linea con un solo collegamento
     *  deve vedere chiuso quello di prima, e un server che rifiuta non va martellato */
    fun delayMs(m: Int, fails: Int): Long =
        if (m == MIRKO) (if (fails <= TRIES) 800L else 2_000L)
        else minOf(2_000L shl (fails - 1).coerceIn(0, 4), 30_000L)

    /** basta: solo se il video non è mai partito davvero */
    fun stop(played: Boolean, fails: Int): Boolean = !played && fails >= TRIES

    /** indirizzo del prossimo tentativo: MirkoTeam alterna i formati, ma solo dopo un errore */
    fun nextIdx(m: Int, error: Boolean, idx: Int, size: Int): Int = if (m == MIRKO && error && size > 1) (idx + 1) % size else idx
}
