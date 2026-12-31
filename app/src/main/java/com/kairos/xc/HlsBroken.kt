package com.kairos.xc

/**
 * 4.0.4 «lista HLS rotta → subito TS» (17 dicembre 2026; il titolare, guardando «Canali con problemi»: parsing_manifest_malformed
 * in 4 canali su 7, «Sì, preparale»). Il fornitore a volte manda la lista HLS (.m3u8) rotta: ExoPlayer non la sa leggere e la scala
 * di recupero arrivava al TS solo dopo qualche tentativo (rotellina). Ora al primo errore della lista si passa subito al TS dello
 * stesso canale, una volta per canale: con il lettore della diretta su «Automatico» il TS lo apre VLC (FFmpeg, «come Wolf»),
 * altrimenti (chiavetta da 1 GB, ExoPlayer scelto dal pannello, VLC appena fallito) il TS lo apre il lettore normale.
 */
object HlsBroken {
    /** codici di ExoPlayer per «lista HLS rotta o illeggibile» (PlaybackException.ERROR_CODE_PARSING_MANIFEST_*) */
    const val MANIFEST_MALFORMED = 3002
    const val MANIFEST_UNSUPPORTED = 3004

    fun isListError(code: Int): Boolean = code == MANIFEST_MALFORMED || code == MANIFEST_UNSUPPORTED

    /** codici di ExoPlayer per «questo flusso non lo riconosco» (PlaybackException.ERROR_CODE_PARSING_CONTAINER_*) */
    const val CONTAINER_MALFORMED = 3001
    const val CONTAINER_UNSUPPORTED = 3003

    /**
     * 4.1.38 (31 dicembre 2026, rapporto errori: film con parsing_manifest_malformed a ogni tentativo). Quando il lettore non riconosce il flusso
     * l'app prova una volta a leggerlo come HLS (indirizzi senza estensione). Ma bastava che il server mandasse una volta sola una pagina di
     * errore al posto del film: l'app lo credeva HLS e ci restava fino al film dopo, così falliva anche con il server tornato a posto.
     * Si prova l'HLS solo se il video non è mai partito in questa apertura ([shown])
     */
    fun mayGuess(code: Int, forced: Boolean, shown: Boolean): Boolean = !forced && !shown && (code == CONTAINER_MALFORMED || code == CONTAINER_UNSUPPORTED)

    /** l'HLS provato così non è HLS: si torna al formato vero. Non se con l'HLS il video era partito ([worked]): lì è la lista a essere rotta */
    fun wrongGuess(code: Int, forced: Boolean, worked: Boolean): Boolean = forced && !worked && isListError(code)

    /** indirizzo TS a cui passare, oppure -1: solo in diretta, solo se si stava leggendo l'HLS e una volta sola per canale */
    fun tsIdx(code: Int, live: Boolean, fmt: String, done: Boolean, urls: List<String>, cur: Int): Int {
        if (!live || done || fmt != "hls" || !isListError(code)) return -1
        return urls.indices.firstOrNull { it != cur && !Players.isHls(urls[it]) } ?: -1
    }

    /** con il TS si va in VLC: lettore «Automatico» e non chiavetta da 1 GB (come Play.liveByTsRule) */
    fun viaVlc(engine: String, device: String?): Boolean = engine == "auto" && device != "D"
}
