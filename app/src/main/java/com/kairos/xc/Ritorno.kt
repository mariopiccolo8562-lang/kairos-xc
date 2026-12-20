package com.kairos.xc

/**
 * 4.1.23: la strada del ritorno quando l'app scende da sola a una versione più leggera dello stesso canale ([Modo.lighter] e discesa
 * anticipata). Le versioni che andavano si ricordano tutte, in ordine: se quella leggera dà errore, resta muta, nera o ferma si torna
 * all'ultima; se poi muore anche quella, a quella prima ancora. Prima con MirkoTeam e MaxPlayer non si tornava mai, e una versione
 * leggera morta voleva dire rotellina senza fine. Logica pura (RitornoTest).
 */
class Ritorno {
    /** versioni lasciate che andavano: in fondo l'ultima */
    private val via = ArrayList<Long>()
    private var at = 0L
    /** la versione in uso ha già dato [Modo.GOOD_SEC] secondi di visione buona */
    private var sure = false
    /** si è scesi e la versione leggera non ha ancora dimostrato di andare */
    val trying: Boolean get() = via.isNotEmpty() && !sure

    /** si scende da [cur]. Se anche [cur] era in prova, si torna sempre all'ultima che andava davvero */
    fun down(cur: Long, now: Long) { if (!trying) via.add(cur); sure = false; at = now }
    /** ogni apertura ha i suoi secondi: le attese per la linea ancora occupata (un solo collegamento) non contano */
    fun opened(now: Long) { at = now }
    /** visione buona sulla versione [cur]; quella di prima ancora a video mentre si prepara il cambio non vale */
    fun good(cur: Long) { if (via.isNotEmpty() && cur != via[via.size - 1]) sure = true }
    fun clear() { via.clear(); sure = false }
    /** si è tornati all'ultima versione che andava: se muore anche lei resta la strada per quella prima */
    fun undo() { if (via.isNotEmpty()) via.removeAt(via.size - 1); sure = via.isNotEmpty() }
    /** la versione leggera non parte da [limitMs] */
    fun late(now: Long, limitMs: Long): Boolean = trying && now - at >= limitMs
    /** [cur] non va: versione a cui tornare, 0 = nessuna. In prova basta un guasto; se andava, solo dopo [fails] riaperture di fila a vuoto */
    fun back(cur: Long, fails: Int): Long { val from = if (via.isEmpty()) 0L else via[via.size - 1]; return if (from <= 0L || cur == from || (sure && fails < Modo.TRIES)) 0L else from }
}
