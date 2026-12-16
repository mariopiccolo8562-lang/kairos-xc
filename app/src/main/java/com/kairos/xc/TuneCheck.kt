package com.kairos.xc

import android.content.Context
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock

/**
 * Controllo completo per «✨ Migliora la visione» (15 dicembre 2026, il titolare: «deve fare ed attivare tutto quello che lo
 * necessita in automatico e fare un controllo completo»). Dal thread di sottofondo, circa 30 secondi in tutto:
 * 1. internet: lo speed test del comando «speed» (download, upload, ping, jitter);
 * 2. il server VERO della linea: l'ultimo canale visto (o il primo della lista) aperto in TS per 8 s, senza mostrarlo: quanto
 *    arriva, il vuoto più lungo fra due pezzi e quanto ci mette a rispondere;
 * 3. la TV: memoria, versione di Android, decoder hardware per l'FHD e per l'HEVC;
 * 4. la rete di casa: Wi-Fi o cavo, e la forza del segnale Wi-Fi;
 * 5. le fermate degli ultimi 7 giorni (solo i numeri, sul dispositivo).
 * Niente di tutto questo esce dalla TV: il risultato serve solo a [Tune.plan].
 */
object TuneCheck {
    data class Result(
        val dl: Double = -1.0, val ul: Double = -1.0, val ping: Double = -1.0, val jitter: Double = -1.0,
        val lineOk: Boolean = false, val lineKbps: Int = 0, val lineGapMs: Long = 0, val lineFirstMs: Long = 0,
        val dev: String = "N", val ramMb: Int = 0, val sdk: Int = Build.VERSION.SDK_INT,
        val hw1080: Boolean = true, val hevc: Boolean = false,
        val wifi: Boolean = false, val rssi: Int = 0, val stalls: Int = 0,
    )

    /** [stop] diventa vero se il cliente inizia a guardare: tutto si ferma e si usa quello che si è misurato */
    fun run(stop: () -> Boolean, step: (String) -> Unit): Result {
        step("Misuro la connessione internet…")
        val sp = try { SpeedTest.measure(stop) } catch (_: Exception) { null }
        if (sp != null) try { SpeedTest.publish(sp) } catch (_: Throwable) {} // anche al pannello e alla partenza veloce (Players.lineGood)
        step("Provo il server della tua lista…")
        val ln = if (stop()) null else try { probeLine(stop) } catch (_: Exception) { null }
        step("Controllo la TV e il Wi-Fi…")
        val (hw, hevc) = decoders()
        val (wifi, rssi) = homeNet()
        return Result(
            dl = sp?.dl ?: -1.0, ul = sp?.ul ?: -1.0, ping = sp?.ping ?: -1.0, jitter = sp?.jitter ?: -1.0,
            lineOk = ln != null, lineKbps = ln?.first ?: 0, lineGapMs = ln?.second ?: 0, lineFirstMs = ln?.third ?: 0,
            dev = Line.device(), ramMb = Line.ramMb(), hw1080 = hw, hevc = hevc, wifi = wifi, rssi = rssi, stalls = Tune.stalls(),
        )
    }

    /** (kbit/s medi, vuoto più lungo in ms, primo dato in ms) dell'ultimo canale visto, o null se non si apre */
    private fun probeLine(stop: () -> Boolean): Triple<Int, Long, Long>? {
        val pls = K.activeIds()
        if (pls.isEmpty()) return null
        val favs = Store.favs("live")
        val id = Db.liveIds(Db.REC, pls, K.kids, favs, RecentLive.of(Store.recentLive(), pls)).firstOrNull()
            ?: Db.liveIds(Db.ALL, pls, K.kids, favs).firstOrNull() ?: return null
        val row = Db.one("live", id) ?: return null
        val url = Play.liveUrls(row).firstOrNull { !it.contains(".m3u8") } ?: return null
        val t0 = SystemClock.elapsedRealtime()
        val c = Http.open(Http.lineUrl(url), connectMs = 8_000, readMs = 5_000, ua = Remote.streamUa())
        try {
            val input = c.inputStream
            val buf = ByteArray(64 * 1024)
            var first = -1L; var last = 0L; var gap = 0L; var bytes = 0L
            while (!stop()) {
                val n = input.read(buf)
                val now = SystemClock.elapsedRealtime()
                if (n < 0) break
                if (first < 0) { first = now - t0; last = now }
                gap = maxOf(gap, now - last); last = now; bytes += n
                if (now - t0 - first >= 8_000) break
            }
            if (first < 0 || bytes < 100_000) return null
            val secs = ((last - t0 - first).coerceAtLeast(1)) / 1000.0
            return Triple((bytes * 8 / 1000 / secs).toInt(), gap, first)
        } finally { try { c.disconnect() } catch (_: Exception) {} }
    }

    /** (decoder hardware AVC che regge 1920×1080 a 50 fps, decoder hardware HEVC presente) */
    private fun decoders(): Pair<Boolean, Boolean> = try {
        var avc = false; var hevc = false
        for (info in MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos) {
            if (info.isEncoder) continue
            val n = info.name.lowercase()
            if (n.startsWith("omx.google.") || n.startsWith("c2.android.") || n.contains(".sw.")) continue
            for (t in info.supportedTypes) {
                if (t.equals("video/avc", true)) avc = avc || try { info.getCapabilitiesForType(t).videoCapabilities?.areSizeAndRateSupported(1920, 1080, 50.0) == true } catch (_: Exception) { false }
                if (t.equals("video/hevc", true)) hevc = true
            }
        }
        avc to hevc
    } catch (_: Exception) { true to false }

    /** (connesso in Wi-Fi, segnale in dBm; 0 = non si sa) */
    @Suppress("DEPRECATION")
    private fun homeNet(): Pair<Boolean, Int> = try {
        val cm = App.I.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val rssi = if (wifi) (App.I.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).connectionInfo?.rssi ?: 0 else 0
        wifi to (if (rssi in -120..-1) rssi else 0)
    } catch (_: Exception) { false to 0 }
}
