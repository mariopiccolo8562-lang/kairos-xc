package com.kairos.xc

/**
 * «Cuscinetto d'avvio» (3.4.49, 30 novembre 2026). Il titolare: «non risolvi il problema della visione: avere un'app che non
 * dia mai problemi». Nello storico dei blocchi del pannello un cliente aveva un blocco su otto canali diversi in dieci minuti:
 * ogni canale partiva con un secondo scarso di video già scaricato e alla prima esitazione del flusso si fermava.
 *
 * Il rimedio che c'era («cuscinetto crescente», vedi PlayerActivity.cushion) arriva DOPO il blocco e vale solo per quel canale:
 * al canale successivo si ricomincia da capo. Qui la lezione resta: se nell'ultima mezz'ora almeno due canali diversi si sono
 * bloccati poco dopo la partenza, i canali successivi partono solo quando hanno qualche secondo di video da parte. Il cliente
 * vede il caricamento un attimo più lungo (al massimo [MAX_WAIT_MS]) al posto della rotellina a metà visione.
 *
 * Vale solo per chi ha avuto blocchi: per tutti gli altri i canali partono veloci come prima. Dopo mezz'ora senza blocchi, o
 * riaprendo l'app, si torna alla partenza veloce. Niente Android: provato in StartCushionTest.
 */
object StartCushion {
    /** un blocco è «alla partenza» se arriva entro un minuto da quando il canale ha cominciato ad andare */
    const val EARLY_MS = 60_000L
    const val WINDOW_MS = 30 * 60_000L
    /** attesa massima alla partenza del canale, anche se il video da parte non è ancora arrivato al traguardo */
    const val MAX_WAIT_MS = 4_000L
    private val early = ArrayList<Pair<Long, String>>() // (quando, canale)

    private fun trim(now: Long) {
        early.removeAll { now - it.first > WINDOW_MS || it.first > now } // «it.first > now»: orologio ripartito
        while (early.size > 40) early.removeAt(0)
    }

    /** un blocco breve sul canale [key], arrivato [sinceStart] ms dopo la partenza del canale */
    @Synchronized fun mark(now: Long, key: String, sinceStart: Long) {
        if (key.isEmpty() || sinceStart < 0L || sinceStart > EARLY_MS) return
        early.add(now to key)
        trim(now)
    }

    /** quanti ms di video deve avere da parte il prossimo canale prima di partire: 0 = partenza veloce di sempre */
    @Synchronized fun want(now: Long): Long {
        trim(now)
        val channels = early.map { it.second }.distinct().size
        return when {
            channels >= 4 -> 5_000L
            channels >= 2 -> 3_000L
            else -> 0L
        }
    }

    @Synchronized fun clear() { early.clear() }
}
