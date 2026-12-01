package com.kairos.xc

/**
 * Canale rotto: quale altra versione provare (1 dicembre 2026, il titolare: «canale rotto che prova da solo le altre versioni
 * (HD, SD, copie di riserva)»). Prima l'app provava solo le versioni più leggere. Ora, come ultimo passo, quando tutto il resto
 * è già stato provato e il canale è fermo, prova una alla volta le altre versioni dello stesso canale non ancora scartate:
 * prima quelle della stessa qualità (le copie di riserva), poi le più vicine, a parità prima la più leggera.
 * Mai una versione HEVC al posto di un canale che non lo è (su molti dispositivi non si vedrebbe).
 */
object VariantPick {
    class V(val id: Long, val q: Int, val hevc: Boolean)

    fun other(all: List<V>, curId: Long, curQ: Int, curHevc: Boolean, bad: Set<Long>): Long? =
        all.filter { it.id != curId && it.id !in bad && (!it.hevc || curHevc) }
            .minWithOrNull(compareBy<V>({ kotlin.math.abs(it.q - curQ) }, { if (it.q > curQ) 1 else 0 }, { it.id }))?.id
}
