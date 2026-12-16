package com.kairos.xc

import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.upstream.BandwidthMeter

/*
 * «Wi-Fi debole» (4.0.0, 16 dicembre 2026, sera; il titolare: «fai il punto 1, 2, 3, 4. Mi raccomando deve avvenire tutto senza fare
 * la rotellina»).
 *
 * 1. Durante la visione il segnale si guarda ogni 30 secondi. Debole (da -73 dBm in giù) per un minuto: nei canali HLS a più qualità
 *    il lettore scende da solo di un gradino. NON si cambia la scelta delle tracce (in ExoPlayer 1.4.1 cambiarla a visione partita
 *    butta la scorta e ricarica: HlsSampleStreamWrapper.selectTracks → primarySampleQueueDirty → rotellina): si mostra all'ABR una
 *    banda più bassa ([CapMeter]) e lui prende la qualità sotto al prossimo pezzo di video, come quando la linea rallenta. Segnale
 *    buono (da -68 in su) per 3 minuti: il tetto si toglie e l'ABR risale da solo quando la scorta lo permette. Nei canali con una
 *    qualità sola (quasi tutte le dirette TS) non si può scendere senza riaprire il canale: lì non si fa niente.
 * 2. Con il Wi-Fi debole all'apertura del lettore la scorta scelta dal pannello o da Velocizza (6 s) diventa 8 s ([boost]).
 * 3. Un blocco con il Wi-Fi debole: alla prossima Home (mai sopra al video) un avviso, al massimo uno al giorno ([homeWarn]).
 */
object WifiWatch {
    const val WEAK_DBM = -73
    const val GOOD_DBM = -68
    const val CHECK_MS = 30_000L
    /** controlli deboli di fila prima di scendere (1 minuto) e buoni di fila prima di togliere il tetto (3 minuti) */
    const val WEAK_N = 2
    const val GOOD_N = 6
    const val WARN_EVERY_MS = 24 * 3_600_000L

    fun weak(type: String, rssi: Int): Boolean = type == "wifi" && rssi in -120..WEAK_DBM
    fun good(type: String, rssi: Int): Boolean = type != "wifi" || rssi == 0 || rssi >= GOOD_DBM

    /** Wi-Fi debole adesso (dopo [WEAK_N] controlli) */
    @Volatile var weakNow = false
        private set
    /** tetto della banda mostrata all'ABR (bit/s), 0 = nessuno */
    @Volatile var capBps = 0L
        private set
    /** scorta allungata per il lettore aperto adesso (deciso all'apertura, non cambia a visione partita) */
    @Volatile var boost = false
        private set
    private var weakRun = 0
    private var goodRun = 0

    /** all'apertura del lettore (ExoPlayer o VLC): Wi-Fi debole già visto o letto adesso → scorta 8 s */
    fun openPlayer() {
        boost = try { weakNow || weak(Net.type(), Net.rssi()) } catch (_: Throwable) { false }
    }

    /** un controllo (ogni [CHECK_MS]); vero = lo stato è cambiato */
    fun sample(type: String, rssi: Int): Boolean {
        val was = weakNow
        if (weak(type, rssi)) { weakRun++; goodRun = 0; if (weakRun >= WEAK_N) weakNow = true }
        else if (good(type, rssi)) { goodRun++; weakRun = 0; if (goodRun >= GOOD_N) weakNow = false }
        else { weakRun = 0; goodRun = 0 } // fra -72 e -69: resta com'è
        return was != weakNow
    }

    /**
     * tetto per scendere di un gradino: la banda che l'ABR vede, per la quota [fraction] che usa, sta poco sotto la qualità in uso
     * [videoBps]; serve una qualità più bassa [lowerBps] nel canale. 0 = niente da fare
     */
    fun capFor(videoBps: Int, lowerBps: Int, fraction: Float): Long {
        if (videoBps <= 0 || lowerBps <= 0 || lowerBps >= videoBps || fraction <= 0f) return 0L
        return (videoBps * 0.9 / fraction).toLong().coerceAtLeast((lowerBps / fraction).toLong() + 1)
    }
    fun setCap(bps: Long) { capBps = bps.coerceAtLeast(0L) }
    /** canale nuovo: i numeri del tetto valevano per il canale di prima (si rimette dopo il primo controllo se il Wi-Fi resta debole) */
    fun newChannel() { capBps = 0L }

    /** punto 3: un blocco con il Wi-Fi debole (solo l'ora, sul dispositivo) */
    fun noteStall() { if (weakNow) try { Store.wifiStallAt = System.currentTimeMillis() } catch (_: Throwable) {} }
    /** alla Home: avviso da mostrare adesso? (una volta al giorno al massimo, solo dopo un blocco con il Wi-Fi debole) */
    fun homeWarn(now: Long = System.currentTimeMillis()): Boolean {
        val st = Store.wifiStallAt; val w = Store.wifiWarnAt
        if (st <= 0L || st <= w || now - w < WARN_EVERY_MS) return false
        Store.wifiWarnAt = now
        return true
    }
    const val HOME_MSG = "📶 Il segnale Wi-Fi della TV è debole: per vedere senza blocchi avvicina il router, usa un ripetitore o collega il cavo"

    /** il misuratore della banda visto dall'ABR: quello vero (che continua a imparare), con il tetto del Wi-Fi debole se c'è */
    @OptIn(UnstableApi::class)
    class CapMeter(private val inner: BandwidthMeter) : BandwidthMeter {
        override fun getBitrateEstimate(): Long { val e = inner.bitrateEstimate; val c = capBps; return if (c > 0L && e > c) c else e }
        override fun getTimeToFirstByteEstimateUs(): Long = inner.timeToFirstByteEstimateUs
        override fun getTransferListener(): TransferListener? = inner.transferListener
        override fun addEventListener(eventHandler: Handler, eventListener: BandwidthMeter.EventListener) = inner.addEventListener(eventHandler, eventListener)
        override fun removeEventListener(eventListener: BandwidthMeter.EventListener) = inner.removeEventListener(eventListener)
    }
}
