package com.kairos.xc

/**
 * 4.1.24: le liste (decine di MB da scaricare e da riscrivere nell'archivio) aspettano i menu. Prima aspettavano la fine della visione
 * al massimo 30 minuti, poi partivano lo stesso: a circa 30, 60 e 90 minuti di partita la chiavetta scaricava e riscriveva le liste
 * sulla stessa linea e sulla stessa memoria del canale. Ora non c'è più un limite.
 * Chi ha appena smesso di guardare spesso riapre subito un altro canale: dopo una visione si aspettano [quiet] controlli di fila
 * senza lettore (uno ogni 3 secondi). Se non si stava guardando niente si parte subito, come prima. Logica pura (CalmaTest).
 */
class Calma(private val quiet: Int = QUIET, watched: Boolean = false) {
    /** si è visto guardare qualcosa ([watched] = lo si sa già: la parte è stata appena lasciata a metà per un canale partito) */
    private var seen = watched
    private var calm = 0

    companion object {
        /** controlli di fila senza lettore dopo una visione (uno ogni 3 secondi: 15 secondi di menu) */
        const val QUIET = 5
        /**
         * Seconda verifica: una parte lasciata a metà perché è partito un canale si ricomincia DA CAPO, e ogni volta è una lista intera
         * richiesta di nuovo al fornitore. Chi salta fra lista e anteprime ogni mezzo minuto la faceva ripartire e buttare via a ogni
         * giro, senza finirla mai. Dopo [aborts] volte a metà si aspettano menu più lunghi: 15 e 30 secondi, 1, 2, 4 e al massimo 5 minuti.
         */
        fun quietFor(aborts: Int): Int = (QUIET shl aborts.coerceIn(0, 5)).coerceAtMost(100)

        /**
         * Seconda verifica, prove dei DNS: «fuori dalla visione» vuol dire da almeno [AFTER_MS]. Fra il riquadro dell'anteprima che si
         * spegne e lo schermo intero che si apre c'è un attimo in cui non risulta acceso nessuno dei due, e proprio lì parte il battito
         * di «anteprima finita»: la prova del DNS partiva mentre il canale si apriva. [endedAt] = quando è finita l'ultima visione (0 = mai)
         */
        const val AFTER_MS = 15_000L
        fun after(now: Long, endedAt: Long): Boolean = endedAt == 0L || now - endedAt !in 0 until AFTER_MS
    }

    /** un controllo: [watching] = lettore a schermo intero o anteprima accesi. true = si può partire */
    fun go(watching: Boolean): Boolean {
        if (watching) { seen = true; calm = 0; return false }
        return !seen || ++calm >= quiet
    }
}
