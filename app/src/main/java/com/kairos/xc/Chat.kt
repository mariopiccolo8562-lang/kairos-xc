package com.kairos.xc

import org.json.JSONObject

/**
 * «Chiedi al fornitore» (4.1.17, 19 dicembre 2026; il titolare: «così che il cliente mandi un messaggio a me sul pannello e Telegram
 * ed io possa rispondere dal pannello»). La voce c'è solo se il pannello la accende (x.chiedi). I messaggi stanno sul pannello
 * (/api/player/chat): l'app non ne tiene copia. Il battito porta «chat» = numero dell'ultima risposta ancora da leggere (0 = niente).
 */
object Chat {
    class Msg(val id: Long, val mine: Boolean, val text: String, val t: Long)

    @Volatile var unread = 0L
        private set

    fun beat(n: Long) {
        if (n == unread) return
        unread = n
        ui { (App.top as? HomeActivity)?.chatChanged() }
    }
    fun read() { unread = 0 }

    fun parse(j: JSONObject?): List<Msg> {
        val a = j?.optJSONArray("msgs") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { Msg(it.optLong("id"), it.optInt("me") == 1, it.optString("text"), it.optLong("t")) }
    }

    /** frasi pronte: testo e se aggiungere il canale visto per ultimo */
    class Phrase(val icon: String, val text: String, val channel: Boolean = false)
    val PHRASES = listOf(
        Phrase("📺", "Un canale non va", true), Phrase("🔄", "Voglio rinnovare"),
        Phrase("🎬", "Cerco un film o una serie"), Phrase("📱", "Aggiungere un'altra TV"),
        Phrase("⏳", "Si blocca o va a scatti", true), Phrase("📞", "Fatti sentire"),
    )
    /** testo da mandare: con il canale quando serve ed è conosciuto */
    fun compose(p: Phrase, channel: String): String = if (p.channel && channel.isNotBlank()) "${p.text}: ${channel.trim().take(80)}" else p.text
}
