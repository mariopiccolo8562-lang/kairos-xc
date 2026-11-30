package com.kairos.xc

/**
 * «Ultimi visti» dei canali (30 novembre 2026, il titolare: «la xc ha gli ultimi visti?» — per i canali c'era solo l'ultimo,
 * il tasto ULTIMO; ha scelto di avere l'elenco). Nella lista dei canali c'è la cartella «Ultimi visti» con gli ultimi
 * [MAX] canali guardati, dal più recente.
 *
 * Qui c'è solo il conto dell'elenco (RecentLiveTest); lo salva [Store.setLastLive], che viene chiamato ogni volta che un
 * canale parte a schermo intero, e lo legge [Db.live] con la cartella [Db.REC].
 */
object RecentLive {
    const val MAX = 20
    /** un canale rimasto acceso meno di così era solo di passaggio (zapping): non entra nell'elenco */
    const val MIN_MS = 15_000L

    /** quello che c'è da salvare: l'elenco nuovo e quello di prima (serve se il canale appena partito si rivela di passaggio) */
    class Next(val list: List<String>, val before: List<String>)

    /**
     * [list] = chiavi dei canali dal più recente; [before] = l'elenco com'era prima che partisse il canale in testa;
     * [k] = il canale che parte adesso; [lastAt] = quando è partito quello in testa. Null = niente da salvare.
     *
     * Il canale va in testa, senza doppioni. Se quello in testa è durato meno di [MIN_MS] era di passaggio: si riparte
     * dall'elenco di prima. Così passare sopra un canale col telecomando non lo aggiunge e, se era già nell'elenco, non lo
     * toglie e non lo sposta.
     */
    fun push(list: List<String>, before: List<String>, k: String, now: Long, lastAt: Long): Next? {
        if (k.isEmpty() || list.firstOrNull() == k) return null // lo stesso canale che riparte (cambio di versione, ricarica)
        val gap = now - lastAt
        val passing = list.isNotEmpty() && gap >= 0L && gap < MIN_MS
        val base = if (passing) before else list
        return Next((listOf(k) + base.filter { it != k }).take(MAX), base)
    }

    /** solo i canali del portale in uso (le chiavi cominciano con l'id della playlist) */
    fun of(list: List<String>, pls: List<String>): List<String> = list.filter { key -> pls.any { key.startsWith("$it:") } }
}
