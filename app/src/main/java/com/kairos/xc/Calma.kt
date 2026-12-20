package com.kairos.xc

/**
 * 4.1.24: le liste (decine di MB da scaricare e da riscrivere nell'archivio) aspettano i menu. Prima aspettavano la fine della visione
 * al massimo 30 minuti, poi partivano lo stesso: a circa 30, 60 e 90 minuti di partita la chiavetta scaricava e riscriveva le liste
 * sulla stessa linea e sulla stessa memoria del canale. Ora non c'è più un limite.
 * Chi ha appena smesso di guardare spesso riapre subito un altro canale: dopo una visione si aspettano [quiet] controlli di fila
 * senza lettore (uno ogni 3 secondi). Se non si stava guardando niente si parte subito, come prima. Logica pura (CalmaTest).
 */
class Calma(private val quiet: Int = 5) {
    private var seen = false
    private var calm = 0

    /** un controllo: [watching] = lettore a schermo intero o anteprima accesi. true = si può partire */
    fun go(watching: Boolean): Boolean {
        if (watching) { seen = true; calm = 0; return false }
        return !seen || ++calm >= quiet
    }
}
