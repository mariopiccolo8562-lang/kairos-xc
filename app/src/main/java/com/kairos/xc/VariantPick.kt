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

    /** 4.0.8 (il titolare: «ok» al passaggio da UHD a FHD): un canale 4K (q = 4) che non parte o si ferma passa per prima cosa al
     *  FHD (q = 3) dello stesso canale, il non HEVC se c'è; senza FHD vale [other]. Per gli altri canali vale [other] */
    fun firstTry(all: List<V>, curId: Long, curQ: Int, curHevc: Boolean, bad: Set<Long>): Long? =
        (if (curQ >= 4) all.filter { it.id != curId && it.id !in bad && it.q == 3 }.minWithOrNull(compareBy<V>({ if (it.hevc) 1 else 0 }, { it.id }))?.id else null)
            ?: other(all, curId, curQ, curHevc, bad)

    /** 4.1.23: la riga letta adesso ([k], [key], [pl]) è ancora la versione che si voleva? Se era già stata aperta ([seen] = la sua chiave) deve
     *  essere proprio lei; se no basta che sia una versione dello stesso canale ([key0], [pl0]) */
    fun still(k: String, key: String, pl: String, seen: String?, key0: String, pl0: String): Boolean = if (seen != null) k == seen else key == key0 && pl == pl0

    fun other(all: List<V>, curId: Long, curQ: Int, curHevc: Boolean, bad: Set<Long>): Long? =
        all.filter { it.id != curId && it.id !in bad && (!it.hevc || curHevc) }
            .minWithOrNull(compareBy<V>({ kotlin.math.abs(it.q - curQ) }, { if (it.q > curQ) 1 else 0 }, { it.id }))?.id
}
