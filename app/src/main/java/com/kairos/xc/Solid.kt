package com.kairos.xc

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException

/**
 * «Tolleranza ai cali del server» (voce «p.solid» del pannello, 14 dicembre 2026), SPENTA di serie. Il titolare: «come possiamo fare
 * in modo che le applicazioni tollerano un problema al server: abbassamento di segnale, balance non proprio perfetti e qualche
 * carenza di flusso». Con la voce accesa, solo TV in diretta in TS:
 *  1. il server chiude o tace: il lettore si riattacca allo stesso indirizzo mentre va avanti il video già scaricato ([StitchSource]).
 *     Prima ExoPlayer finiva (o buttava) la scorta e il canale ripartiva da capo;
 *  2. riempimento dolce: il canale va l'1% più lento finché non ci sono [FILL_MS] di video da parte. È il «dolce» di Kairos Pro
 *     (Steady): al 3% sulla TV del titolare si vedeva a scatti;
 *  3. il Wi-Fi resta sveglio durante la visione (Players.build).
 * Qui le regole, senza Android (SolidTest).
 */
object Solid {
    const val SLOW = 0.99f
    const val FILL_MS = 10_000L
    const val WINDOW_MS = 180_000L
    const val REST_MS = 600_000L
    /** quanto a lungo si prova a riattaccarsi in un singolo buco: oltre, tocca ai rimedi di sempre */
    const val GAP_MS = 15_000L
    /** un collegamento andato avanti così a lungo è buono: il buco dopo è un altro */
    const val GOOD_MS = 20_000L
    /** più di così in dieci minuti non è un calo: il canale non va, decidono i rimedi di sempre */
    const val MAX_10MIN = 25
    private val WAITS = longArrayOf(0, 300, 700, 1_500, 2_500, 3_500)

    /** indirizzo TS in onda: solo quello si riattacca (mai liste HLS, segmenti, film, anteprime) */
    @Volatile var liveTs: String = ""
    /** riattacchi riusciti da quando è aperto il canale */
    @Volatile var joins = 0

    /** attesa prima del tentativo numero [n] (da 0) di questo buco, -1 = basta */
    fun wait(n: Int, gapMs: Long, in10min: Int): Long = if (gapMs >= GAP_MS || in10min >= MAX_10MIN) -1L else WAITS[n.coerceIn(0, WAITS.size - 1)]

    fun target(startSec: Int): Long = maxOf(FILL_MS, startSec * 1_000L + 3_000L)
    /** rallentare adesso? [alloc]/[cap] = memoria della scorta usata e massima: vicino al tetto il lettore smette di leggere la diretta */
    fun slow(now: Boolean, buffered: Long, target: Long, alloc: Long, cap: Long, loading: Boolean): Boolean {
        if (!loading || (cap > 0 && alloc >= cap * 7 / 10) || (cap > 0 && !now && alloc >= cap * 6 / 10)) return false
        return if (buffered >= target) false else if (buffered < target - 2_500L) true else now
    }
    /** dopo tre minuti la scorta non è cresciuta: rallentare non serve, si riposa */
    fun stuck(gainMs: Long): Boolean = gainMs < 500L
}

/** sorgente che si riattacca da sola allo stesso flusso TS in diretta: chi legge vede un flusso solo */
@OptIn(UnstableApi::class)
class StitchSource(private val first: DataSource.Factory, private val again: DataSource.Factory) : DataSource {
    class Factory(private val first: DataSource.Factory, private val again: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = StitchSource(first, again)
    }
    private val listeners = ArrayList<TransferListener>()
    private var cur: DataSource? = null
    private var spec: DataSpec? = null
    private var on = false
    private var total = 0L
    private var openedAt = 0L
    private var gapAt = 0L
    private var tries = 0
    private val history = ArrayList<Long>()
    private fun mono() = System.nanoTime() / 1_000_000L

    override fun addTransferListener(l: TransferListener) { listeners.add(l); cur?.addTransferListener(l) }
    private fun fresh(f: DataSource.Factory): DataSource = f.createDataSource().also { s -> listeners.forEach { s.addTransferListener(it) } }

    override fun open(dataSpec: DataSpec): Long {
        val s = fresh(first); cur = s; spec = dataSpec; total = 0L; gapAt = 0L; tries = 0
        val len = s.open(dataSpec)
        on = len == C.LENGTH_UNSET.toLong() && dataSpec.position == 0L && dataSpec.uri.toString() == Solid.liveTs
        openedAt = mono()
        return len
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        while (true) {
            var err: IOException? = null
            val n = try { cur!!.read(buffer, offset, length) } catch (e: IOException) {
                if (!on || (e is InterruptedIOException && e !is SocketTimeoutException) || Thread.currentThread().isInterrupted) throw e
                err = e; C.RESULT_END_OF_INPUT
            }
            if (n > 0) {
                if (total == 0L && buffer[offset] != 0x47.toByte()) on = false // non è un flusso TS (lista HLS, pagina d'errore)
                total += n
                if (gapAt > 0L && mono() - openedAt > Solid.GOOD_MS) { gapAt = 0L; tries = 0 }
                return n
            }
            if (n == 0) return 0
            if (!on || total < 200_000L || !rejoin()) { if (err != null) throw err; return C.RESULT_END_OF_INPUT }
        }
    }

    /** true = riattaccato. Le attese si interrompono se il lettore viene chiuso o cambia canale */
    private fun rejoin(): Boolean {
        val s = spec ?: return false
        if (gapAt == 0L) gapAt = mono()
        while (true) {
            val now = mono(); history.removeAll { now - it > 600_000L }
            val w = Solid.wait(tries, now - gapAt, history.size); if (w < 0L || s.uri.toString() != Solid.liveTs) return false
            tries++; history.add(now)
            try { cur?.close() } catch (_: Exception) {}
            try { if (w > 0L) Thread.sleep(w) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); throw InterruptedIOException() }
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
            val d = fresh(again); cur = d
            try { d.open(s); openedAt = mono(); Solid.joins++; return true } catch (e: IOException) {
                if (e is InterruptedIOException && e !is SocketTimeoutException) throw e
            }
        }
    }

    override fun getUri(): Uri? = cur?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = cur?.responseHeaders ?: emptyMap()
    override fun close() { try { cur?.close() } finally { cur = null } }
}
