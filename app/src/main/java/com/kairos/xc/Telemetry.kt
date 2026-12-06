package com.kairos.xc

import org.json.JSONArray
import org.json.JSONObject

/**
 * Eventi di riproduzione verso il pannello (/api/player/errors) in tempo reale (6 dicembre 2026).
 * La coda è una sola per l'app ([EventQueue], ultimi 60 eventi), ci scrivono ExoPlayer (PlayerActivity.event) e VLC
 * (VlcActivity): si svuota a ogni battito del pannello (Pulse.beat, ogni 20 s in visione), quando l'app va in sfondo e,
 * come riserva, dal giro del lettore se è passato oltre un minuto ([STALE_MS]). Pacchetti da 20 (limite del pannello).
 * Un invio fallito rimette gli eventi in coda: si riprova al battito successivo.
 */
object Telemetry {
    const val STALE_MS = 60_000L
    internal val queue = EventQueue<JSONObject>(60)
    /** chi spedisce (Panel.errors); sostituibile nelle prove */
    @Volatile var sender: (JSONArray) -> Unit = { Panel.errors(it) }
    @Volatile private var lastFlush = 0L
    private val flushing = java.util.concurrent.atomic.AtomicBoolean(false)

    fun add(e: JSONObject) { queue.add(e) }
    fun pending(): Int = queue.size()

    /** svuota la coda, un pacchetto alla volta, sul thread di chi chiama (rete: mai dal thread principale) */
    fun flush() {
        if (!flushing.compareAndSet(false, true)) return
        try {
            while (true) {
                val batch = queue.drain()
                if (batch.isEmpty()) break
                val a = JSONArray()
                for (e in batch) a.put(e)
                try { sender(a) } catch (_: Throwable) { queue.putBack(batch); break }
            }
            lastFlush = android.os.SystemClock.elapsedRealtime()
        } finally { flushing.set(false) }
    }

    /** dal giro del lettore: se c'è qualcosa in coda da oltre [STALE_MS] parte un invio in sottofondo */
    fun flushIfStale(now: Long = android.os.SystemClock.elapsedRealtime()) {
        if (queue.size() == 0 || now - lastFlush < STALE_MS) return
        lastFlush = now
        net { flush() }
    }
}
