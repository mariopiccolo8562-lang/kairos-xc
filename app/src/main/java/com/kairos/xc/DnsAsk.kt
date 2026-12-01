package com.kairos.xc

/**
 * Quando l'app può mostrare la richiesta di Android per il DNS cifrato («Richiesta di connessione… desidera configurare una
 * connessione VPN»). 1 dicembre 2026, il titolare, con la foto di quella finestra sulla TV di un cliente: «tutti questi messaggi
 * devono sparire ed attivarsi in automatico, confonde il cliente».
 *
 * Quella finestra è di Android: nessuna app può toglierla o accettarla al posto del cliente. Quello che l'app può fare è non
 * farla comparire quando non serve:
 * - se Android il permesso l'ha già dato, il DNS cifrato si accende da solo, in silenzio (come prima);
 * - se non l'ha mai dato, al primo avvio NON si chiede più. Si chiede solo quando serve davvero: l'app non trova l'indirizzo di
 *   un server mentre il resto di internet risponde (è il DNS dell'operatore che non lo dà), oppure il cliente tocca lui la voce.
 */
object DnsAsk {
    /** la richiesta si può mostrare: serve davvero, o l'ha chiesta il cliente */
    fun due(needed: Boolean, byUser: Boolean): Boolean = needed || byUser

    /** il nome del server della linea non si trova ma quello del pannello sì: internet c'è, è il DNS che non risponde per quel nome */
    fun blockedName(lineResolves: Boolean, panelResolves: Boolean): Boolean = !lineResolves && panelResolves
}
