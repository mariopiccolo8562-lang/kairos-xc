package com.kairos.xc

import java.security.MessageDigest

/**
 * Identità della TV verso il pannello: codice e segreto «di una volta». Logica pura (IdentityTest).
 *
 * Il CODICE (KXAB-7Q2M) si ricava dall'identificativo Android: reinstallando l'app resta lo stesso, così il pannello riconosce la TV.
 *
 * Il SEGRETO fino alla 3.4 si ricavava anche lui dall'identificativo, con queste costanti: reinstallando, la TV tornava collegata da
 * sola. Dalla 3.5 il segreto in uso è casuale (Store.newIdentity + Rekey), ma il pannello conosce ancora quello vecchio per ogni TV
 * collegata prima: un'app installata DA ZERO (reinstallazione, «Svuota dati») si presenta prima con [legacySecret], il pannello la
 * riconosce, e nel primo battito passa da sola al segreto casuale (Panel.rekey). Senza questo passo la TV reinstallata riceveva
 * «locked» (6 dicembre 2026: «xc 3.5.0 mi dice lista zero canali», pannello: «Tentativo con codice già in uso»).
 */
object Identity {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    /** valore uguale per tutti su alcuni Android 2.x / box economici */
    private const val BAD_AID = "9774d56d682e549c"

    /** l'identificativo Android è buono per ricavarne codice e segreto */
    fun stable(aid: String): Boolean = aid.length >= 8 && aid != BAD_AID && aid.any { it != '0' }

    /** codice della TV dall'identificativo (formato KXAB-7Q2M), lo stesso della 3.4 */
    fun code(pkg: String, aid: String): String {
        val h = MessageDigest.getInstance("SHA-256").digest("kairos-tv:code:$pkg:$aid".toByteArray())
        fun ch(i: Int) = ALPHABET[(h[i].toInt() and 0xFF) % ALPHABET.length]
        return "KX" + ch(0) + ch(1) + "-" + ch(2) + ch(3) + ch(4) + ch(5)
    }

    /** segreto «di una volta» (3.4): lo stesso che il pannello ha salvato per le TV collegate prima della 3.5 */
    fun legacySecret(pkg: String, aid: String, appId: String): String {
        val h = MessageDigest.getInstance("SHA-256").digest("kairos-tv:secret:$pkg:$aid:$appId".toByteArray())
        return b64url(h)
    }

    /**
     * 3.5.2: esito della prova di register con l'altro segreto dopo «locked» (Panel.register). "ok" = il pannello lo riconosce;
     * "retry" = la prova è caduta per rete (codice <= 0), 429 (troppe richieste), errore del pannello (5xx, anche con un JSON
     * leggibile: pannello sovraccarico) o risposta non leggibile: si riprova più tardi
     * ([altDelayMs]); "done" = il pannello ha risposto davvero di no: non si insiste. Nella 3.5.0/3.5.1 la prova si faceva UNA
     * volta per processo: se cadeva per rete la TV restava su «codice già usato» fino al riavvio dell'app.
     */
    fun altOutcome(code: Int, readable: Boolean): String = when {
        code in 200..299 && readable -> "ok"
        code <= 0 || code == 429 || code >= 500 || !readable -> "retry"
        else -> "done"
    }

    /** attesa prima della prova successiva dopo [fails] prove cadute (1 = la prima): 30 s, 1, 2, 4, 8 minuti, poi 15 al massimo */
    fun altDelayMs(fails: Int): Long = minOf(30_000L shl (fails - 1).coerceIn(0, 5), 15 * 60_000L)

    /** Base64 url-safe senza «=» (come il pannello: `^[A-Za-z0-9_-]{32,100}$`). Scritto a mano: niente android.util.Base64 (così si
     *  prova sulla JVM) e niente java.util.Base64 (c'è solo da Android 8) */
    fun b64url(b: ByteArray): String {
        val t = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        val sb = StringBuilder((b.size + 2) / 3 * 4)
        var i = 0
        while (i < b.size) {
            val b0 = b[i].toInt() and 0xFF
            val b1 = if (i + 1 < b.size) b[i + 1].toInt() and 0xFF else -1
            val b2 = if (i + 2 < b.size) b[i + 2].toInt() and 0xFF else -1
            sb.append(t[b0 shr 2])
            sb.append(t[((b0 and 3) shl 4) or (if (b1 < 0) 0 else b1 shr 4)])
            if (b1 >= 0) sb.append(t[((b1 and 15) shl 2) or (if (b2 < 0) 0 else b2 shr 6)])
            if (b2 >= 0) sb.append(t[b2 and 63])
            i += 3
        }
        return sb.toString()
    }
}
