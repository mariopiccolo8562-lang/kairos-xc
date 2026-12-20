package com.kairos.xc

/**
 * 4.1.23: la strada del ritorno quando l'app scende da sola a una versione più leggera dello stesso canale ([Modo.lighter] e discesa
 * anticipata). La versione che andava si ricorda: se quella leggera dà errore, resta muta, nera o ferma si torna lì. Prima con
 * MirkoTeam e MaxPlayer non si tornava mai, e una versione leggera morta voleva dire rotellina senza fine. Logica pura (RitornoTest).
 */
class Ritorno {
    private var from = 0L
    private var at = 0L
    /** la versione leggera ha già dato [Modo.GOOD_SEC] secondi di visione buona */
    private var sure = false
    /** si è scesi e la versione leggera non ha ancora dimostrato di andare */
    val trying: Boolean get() = from > 0L && !sure

    /** si scende da [cur]. Se anche [cur] era in prova, si torna sempre all'ultima che andava davvero */
    fun down(cur: Long, now: Long) { if (!trying) from = cur; sure = false; at = now }
    /** ogni apertura ha i suoi secondi: le attese per la linea ancora occupata (un solo collegamento) non contano */
    fun opened(now: Long) { at = now }
    /** visione buona sulla versione [cur]; [from] ancora a video mentre si prepara il cambio non vale */
    fun good(cur: Long) { if (from > 0L && cur != from) sure = true }
    fun clear() { from = 0L; sure = false }
    /** la versione leggera non parte da [limitMs] */
    fun late(now: Long, limitMs: Long): Boolean = trying && now - at >= limitMs
    /** [cur] non va: versione a cui tornare, 0 = nessuna. In prova basta un guasto; se andava, solo dopo [fails] riaperture di fila a vuoto */
    fun back(cur: Long, fails: Int): Long = if (from <= 0L || cur == from || (sure && fails < Modo.TRIES)) 0L else from
}
