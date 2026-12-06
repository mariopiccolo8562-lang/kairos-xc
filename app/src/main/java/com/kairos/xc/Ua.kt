package com.kairos.xc

/**
 * Nome con cui l'app si presenta in rete (3.5.0, dicembre 2026). Logica pura (UaTest).
 *
 * Prima ogni richiesta (liste, EPG, flussi, speed test) portava «KairosTV/x.y KairosXC/x.y»: un filtro dell'operatore o del
 * server riconosceva l'app al primo pacchetto. Ora:
 * - verso le linee, le guide e lo speed test: un nome [generic], come il browser di Android, senza nulla di Kairos;
 * - verso il pannello (sempre in https): il nome di sempre [panel], perché il pannello riconosce l'app da lì
 *   (worker.js, appFrom: «KairosXC/»), insieme al campo «ver» che l'app manda nel battito e nell'apertura.
 */
object Ua {
    /** solo caratteri ASCII stampabili: alcuni box hanno nomi di modello che l'intestazione HTTP rifiuta */
    fun clean(model: String): String = model.filter { it.code in 32..126 }.trim().ifEmpty { "Android" }

    /** versione di Android (es. «11»), solo ASCII; «10» se manca */
    fun release(r: String): String = r.filter { it.code in 32..126 }.trim().ifEmpty { "10" }

    /** come il browser di sistema, senza il nome dell'app */
    fun generic(release: String, model: String): String =
        "Mozilla/5.0 (Linux; Android ${release(release)}; ${clean(model)}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    /** solo per il pannello: il nome con cui l'app si è sempre presentata (il pannello la riconosce da «KairosXC/») */
    fun panel(release: String, model: String, version: String): String =
        "Mozilla/5.0 (Linux; Android ${release(release)}; ${clean(model)}) KairosTV/$version KairosXC/$version"

    /** un nome è anonimo se non contiene niente di Kairos */
    fun anonymous(ua: String): Boolean = !ua.contains("kairos", ignoreCase = true)
}
