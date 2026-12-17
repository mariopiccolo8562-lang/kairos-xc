package com.kairos.xc

/**
 * 4.1.7 (prova, 17 dicembre 2026, sera; il titolare: «fai la XC uguale come MirkoTeam, fai una prova solo con le opzioni che ha
 * MirkoTeam, mi stanno chiamando che non va»). Con [ON] la TV in diretta va sempre in «modalità semplice» e in più si spengono i
 * rimedi automatici che MirkoTeam non ha: cambio di versione dopo 4 s e «Canale non disponibile» dopo 8 s (StartCap), guardia
 * dell'avvio, immagine ferma (FreezeCap), rotellina lunga, discese di qualità, memoria dei canali 4K (UhdMemo) e dei canali che hanno
 * fatto piantare l'app (Unavail). Il canale si apre e si aspetta. Restano: gli errori veri del lettore (FixLadder), film e serie come prima.
 */
object MtOnly {
    const val ON = true
    /** i controlli del lettore da saltare in diretta (logica pura, MtOnlyTest) */
    val SKIP = setOf("cap", "startGuard", "freeze", "stuck", "slow", "drain", "drainStart", "reduced")
    fun skip(check: String, live: Boolean, simple: Boolean): Boolean = live && simple && SKIP.contains(check)
}
