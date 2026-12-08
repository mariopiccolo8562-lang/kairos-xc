package com.kairos.xc

/**
 * VPN «Sempre attiva» a prova di caduta (3.5.0, dicembre 2026). Decisioni pure (VpnGateTest), le applica [Vpns].
 *
 * Prima: con vpn.mode «force» liste e video aspettavano la VPN al massimo 6 s e poi partivano COMUNQUE in chiaro (nessun
 * kill-switch). Con `vpn.strict: true` ESPLICITO nello stato (3.5.2: assente = non rigida, vedi CONTRATTO-STATO.md):
 * - con «force» e VPN non attiva NON si aprono liste né flussi: schermata «Connessione protetta non disponibile · riprovo…»
 *   e nuovo tentativo da soli;
 * - la VPN caduta si riaccende da sola: dopo 5 s, poi 15, poi 30 (e ogni 30 finché non torna).
 */
object VpnGate {
    const val BLOCKED_MSG = "Connessione protetta non disponibile · riprovo…"
    /** quanto aspettare la VPN prima di dire «non disponibile» (solo con strict) */
    const val WAIT_MS = 8_000L
    /** 3.5.2: senza strict al massimo 6 s, poi si parte comunque (come nella 3.4.59) */
    const val SOFT_WAIT_MS = 6_000L

    /** attesa massima della VPN prima di liste e flussi */
    fun waitMs(strict: Boolean): Long = if (strict) WAIT_MS else SOFT_WAIT_MS
    private val BACKOFF = longArrayOf(5_000L, 15_000L, 30_000L)

    /** fail-closed attivo: modalità «force» e il pannello ha messo strict=true (3.5.2: assente = non rigida) */
    fun strict(mode: String, strictFlag: Boolean?): Boolean = mode == "force" && strictFlag == true

    /**
     * Si può andare avanti? [state] = stato della VPN (off | connecting | on | error | denied). Con [strict] solo «on»; senza,
     * come prima: dopo l'attesa si va avanti comunque.
     */
    fun mayProceed(strict: Boolean, state: String): Boolean = if (strict) state == "on" else true

    /** l'attesa è finita: VPN su, oppure (senza strict) uno stato da cui non si esce più da soli */
    fun waitOver(strict: Boolean, state: String, refused: Boolean): Boolean =
        state == "on" || (!strict && (state == "error" || state == "denied" || refused))

    /** dopo quanto riprovare ad accendere la VPN caduta: tentativo [attempt] (0 = il primo) */
    fun retryDelay(attempt: Int): Long = BACKOFF[attempt.coerceIn(0, BACKOFF.size - 1)]

    /** una VPN richiesta che non è su né in accensione va riaccesa */
    fun needsRestart(wanted: Boolean, state: String): Boolean = wanted && state != "on" && state != "connecting"
}
