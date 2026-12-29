package com.kairos.xc

/**
 * 4.1.29 (29 dicembre 2026; il titolare: «se il cliente esce nel pannello vedo sempre che è collegato», «assicurati che se esce veramente
 * esca»). Il pannello deve poter dire se una richiesta è di QUESTA apertura dell'app o di quella che il cliente ha appena chiuso: una lettura
 * dello stato, o un «posso guardare?», partiti un attimo prima dell'uscita arrivavano dopo il «vado via» e rimettevano la TV in linea per
 * qualche minuto. Perciò ogni battito, ogni lettura dello stato e ogni «posso guardare?» portano due campi:
 *  - «sid» = un nome a caso per ogni apertura dell'app (lettere e cifre, niente che dica chi è il cliente). Cambia anche quando l'app torna
 *    davanti dopo essere andata in sfondo ([nuova]). Finché l'app è in sfondo resta quello vecchio: chi arriva in ritardo si riconosce;
 *  - «sq» = un numero che cresce a ogni richiesta.
 * Dopo il «vado via» con un sid il pannello non conta più niente di quel sid; un sid nuovo vale subito. Un pannello che non li conosce li
 * ignora. Logica pura (SessioneTest).
 */
class Sessione(private val fresh: () -> String = { casuale() }) {
    /** quello che una richiesta porta con sé */
    class Segno(val sid: String, val sq: Long)

    private var sid = fresh()
    private var sq = 0L

    /** l'app è (di nuovo) davanti: da qui le richieste hanno un nome nuovo */
    @Synchronized fun nuova() {
        val old = sid
        // due nomi uguali di fila farebbero scartare al pannello il ritorno del cliente
        for (i in 0 until 5) { sid = fresh(); if (sid != old) return }
    }

    /** il nome di adesso: chi prepara una richiesta che parte dopo lo legge subito, e poi chiama [segna] con questo */
    @Synchronized fun sid(): String = sid

    /** per una richiesta che parte adesso */
    @Synchronized fun segna(): Segno = Segno(sid, ++sq)

    /** per una richiesta di quando l'app si chiamava [of] (il saluto dell'uscita, che può partire a cliente già tornato) */
    @Synchronized fun segna(of: String): Segno = Segno(of, ++sq)

    companion object {
        const val LEN = 12
        fun casuale(): String = java.util.UUID.randomUUID().toString().replace("-", "").take(LEN)
        /** quella dell'app in uso */
        val ora = Sessione()
    }
}

/**
 * 4.1.29: il «vado via» si ripete. Prima partiva una volta sola: con il Wi-Fi che va via un attimo, o il pannello che non risponde, si
 * perdeva, e il cliente risultava ancora in visione per 3-4 minuti. Adesso, se la risposta non arriva, si riprova dopo 2 e dopo 5 secondi, tre
 * volte in tutto. Fra una volta e l'altra non c'è niente che tenga sveglia la TV: se si addormenta il tentativo parte al risveglio, e se il
 * cliente è già tornato non parte più ([Pulse]). Chi esce non aspetta mai.
 *
 * Con la rete che manca più a lungo quelle tre volte finivano in 7 secondi, e il saluto si perdeva lo stesso (TV simulata, 29 dicembre 2026:
 * rete spenta per 40 secondi). Adesso, finché il pannello non si raggiunge, si continua piano per [FINO_MS]: dopo quel tempo il pannello non
 * conta più la TV per conto suo, e un saluto arrivato la mattina dopo direbbe «visto adesso». Senza rete in casa non parte niente: si guarda
 * ogni [RETE_MS] se è tornata. Un pannello che risponde male (429, 5xx) si lascia stare dopo tre volte, come prima.
 * Logica pura (SessioneTest).
 */
object Saluto {
    const val TRIES = 3
    const val FINO_MS = 4 * 60_000L
    const val RETE_MS = 3_000L
    /** per non tenere occupato il filo dei battiti quando il cliente torna subito */
    const val NET_MS = 4_000
    /** chiusura decisa dal pannello o da «Sei ancora lì?»: l'app aspetta al massimo un secondo e mezzo ([Pulse.leave]) */
    const val QUIT_NET_MS = 1_500

    /** serve ancora, dopo [ms] dall'uscita? */
    fun vale(ms: Long): Boolean = ms in 0 until FINO_MS

    /** si ripete? [code] = risposta (0 = non è arrivata), [done] = volte già provate, [ms] = da quanto si è usciti. Un «no» del pannello
     *  (401, 403) è una risposta */
    fun again(code: Int, done: Int, ms: Long = 0L): Boolean = if (code <= 0) vale(ms) else done < TRIES && (code == 429 || code >= 500)

    /** provate le prime volte, senza rete in casa ([Net.type]) non si chiede: si aspetta che torni */
    fun aspetta(done: Int, rete: String): Boolean = done >= TRIES && rete == "none"

    fun waitMs(done: Int): Long = if (done <= 1) 2_000L else if (done <= 6) 5_000L else 15_000L
}
