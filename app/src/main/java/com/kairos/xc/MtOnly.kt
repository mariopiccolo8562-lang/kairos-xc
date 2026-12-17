package com.kairos.xc

/**
 * 4.1.7 (prova, 17 dicembre 2026, sera; il titolare: «fai la XC uguale come MirkoTeam, fai una prova solo con le opzioni che ha
 * MirkoTeam, mi stanno chiamando che non va»). Con [ON] la TV in diretta va sempre in «modalità semplice» e in più si spengono i
 * rimedi automatici che MirkoTeam non ha: cambio di versione dopo 4 s e «Canale non disponibile» dopo 8 s (StartCap), guardia
 * dell'avvio, immagine ferma (FreezeCap), rotellina lunga, discese di qualità, memoria dei canali 4K (UhdMemo) e dei canali che hanno
 * fatto piantare l'app (Unavail). Il canale si apre e si aspetta.
 * 4.1.8 (il titolare: «devi fare un'app come MirkoTeam con le sole opzioni, le altre devi togliere tutto», «spegni tutto, poi se occorre
 * accendo io»): spenti anche i rimedi sugli errori del lettore (altro formato, VLC, server di riserva, lista HLS rotta → TS, decodifica
 * software…), la versione di partenza scelta in base alla linea o allo schermo, la memoria del formato, la «tolleranza», il lettore VLC
 * per il TS e il riavvio da solo dell'app appesa. Su un errore: il canale si ferma e si legge «Canale non disponibile» (OK per riprovare).
 * Restano soltanto le cose di base di ogni lettore: tornare alla diretta se si resta indietro, aspettare la rete se cade il Wi-Fi.
 */
object MtOnly {
    const val ON = true
    /** i controlli del lettore da saltare in diretta (logica pura, MtOnlyTest) */
    val SKIP = setOf("cap", "startGuard", "freeze", "stuck", "slow", "drain", "drainStart", "reduced", "solid", "fmtGood")
    fun skip(check: String, live: Boolean, simple: Boolean): Boolean = live && simple && SKIP.contains(check)
}
