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
 * cliente è già tornato non parte più ([Pulse]). Chi esce non aspetta mai. Logica pura (SessioneTest).
 */
object Saluto {
    const val TRIES = 3
    /** per non tenere occupato il filo dei battiti quando il cliente torna subito */
    const val NET_MS = 4_000
    /** chiusura decisa dal pannello o da «Sei ancora lì?»: l'app aspetta al massimo un secondo e mezzo ([Pulse.leave]) */
    const val QUIT_NET_MS = 1_500

    /** si ripete? [code] = risposta (0 = non è arrivata), [done] = volte già provate. Un «no» del pannello (401, 403) è una risposta */
    fun again(code: Int, done: Int): Boolean = done < TRIES && (code <= 0 || code == 429 || code >= 500)

    fun waitMs(done: Int): Long = if (done <= 1) 2_000L else 5_000L
}
