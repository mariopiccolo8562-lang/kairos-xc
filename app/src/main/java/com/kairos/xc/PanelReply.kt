package com.kairos.xc

import org.json.JSONObject

/**
 * Quando una risposta viene davvero dal pannello Kairos (7 dicembre 2026). Logica pura (PanelReplyTest).
 *
 * Giovedì 4 dicembre l'indirizzo workers.dev del pannello rispondeva con la pagina di Cloudflare «There is nothing here yet»
 * (HTTP 404, una pagina HTML). L'app tornava agli indirizzi di riserva solo se il pannello non rispondeva proprio; con una pagina
 * d'errore restava lì e mostrava «pagina non valida». Ora:
 * - [broken]: risposta che non è del pannello (pagina non JSON, oppure errore del server 5xx) → si provano le riserve;
 * - [usable]: una riserva si accetta solo se risponde da pannello (JSON e codice sotto 500), mai con un'altra pagina d'errore;
 * - [isKairosPing]: un indirizzo nuovo indicato dal pannello vale solo se /api/player/ping risponde {"service":"kairos"}.
 */
object PanelReply {
    fun json(text: String?): JSONObject? = try { if (text.isNullOrBlank()) null else JSONObject(text) } catch (_: Exception) { null }

    /** il pannello non c'è a questo indirizzo (o è in errore): conviene provare le riserve */
    fun broken(code: Int, body: JSONObject?): Boolean = code >= 500 || body == null

    /** una riserva va bene solo se risponde da pannello */
    fun usable(code: Int, body: JSONObject?): Boolean = code in 1..499 && body != null

    /** risposta di /api/player/ping del pannello Kairos */
    fun isKairosPing(code: Int, text: String?): Boolean = code == 200 && json(text)?.optString("service") == "kairos"
}
