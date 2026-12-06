package com.kairos.xc

/**
 * Cambio del segreto del dispositivo (3.5.0, dicembre 2026): decisioni pure, senza rete né Android (RekeyTest).
 *
 * Fino alla 3.4 il segreto si ricavava dall'identificativo Android con costanti scritte nel codice: su Android 5-7 qualunque
 * app lo ricalcolava. Dalla 3.5 il segreto è casuale (32 byte) e sta nella cassaforte (Vault). Perché nessuna TV cada:
 * 1. alla prima apertura l'app genera il segreto nuovo e lo SALVA prima di mandarlo (così ogni tentativo manda lo stesso);
 * 2. manda al pannello POST /api/player/rekey {code, secret: vecchio, newSecret: nuovo} (formato in CONTRATTO-REKEY.md);
 * 3. solo con «ok» passa al nuovo. Con un pannello vecchio (rotta assente: 404/405) resta il vecchio e riprova più tardi.
 */
object Rekey {
    enum class Outcome { COMMIT, RETRY_SOON, RETRY_LATER, KEEP_OLD }

    const val SOON_MS = 60 * 60_000L          // errore di rete o del server: tra un'ora
    const val LATER_MS = 24 * 60 * 60_000L    // pannello che non ha ancora la rotta: domani

    /** esito della chiamata: [http] = codice (0 = nessuna risposta), [ok] = campo «ok» del corpo (null se manca) */
    fun outcome(http: Int, ok: Boolean?): Outcome = when {
        http in 200..299 && ok == true -> Outcome.COMMIT
        http == 404 || http == 405 || http == 501 -> Outcome.RETRY_LATER     // pannello vecchio: la rotta non c'è ancora
        http == 401 || http == 403 -> Outcome.KEEP_OLD                        // segreto vecchio non riconosciuto: non si tocca niente
        http == 400 -> Outcome.RETRY_LATER                                    // formato non accettato: si riprova con la versione dopo
        else -> Outcome.RETRY_SOON                                            // 0, 429, 5xx: più tardi
    }

    /** si deve riprovare adesso? [nextAt] = istante del prossimo tentativo salvato (0 = mai provato) */
    fun due(nextAt: Long, now: Long): Boolean = now >= nextAt

    fun nextAt(o: Outcome, now: Long): Long = when (o) {
        Outcome.COMMIT -> 0L
        Outcome.RETRY_SOON -> now + SOON_MS
        Outcome.RETRY_LATER -> now + LATER_MS
        Outcome.KEEP_OLD -> now + LATER_MS
    }

    /** il segreto va bene per il pannello (worker.js: `^[A-Za-z0-9_-]{32,100}$`) */
    fun validSecret(s: String): Boolean = s.length in 32..100 && s.all { it.isLetterOrDigit() || it == '_' || it == '-' }
}
