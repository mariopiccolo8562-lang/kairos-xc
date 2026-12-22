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
    /** dopo un riattacco, così tanti secondi senza che si muova niente = il canale si riapre */
    const val STILL_SEC = 5
    private val WAITS = longArrayOf(0, 300, 700, 1_500, 2_500, 3_500)

    /** indirizzo TS in onda: solo quello si riattacca (mai liste HLS, segmenti, film) */
    @Volatile var liveTs: String = ""
    /** riattacchi riusciti da quando è aperto il canale */
    @Volatile var joins = 0
    /** 4.1.26: quando è riuscito l'ultimo riattacco (orologio che non salta, millisecondi di [System.nanoTime]): va nelle prove
     *  dell'immagine ferma ([Fermo.proof]), per capire se si è fermata subito dopo */
    @Volatile var joinAt = 0L
    /** 4.1.24: all'indirizzo in onda il server ha risposto con qualcosa che non è un flusso TS (pagina d'errore, lista). Lo segna
     *  [StitchSource] ai primi byte, si azzera a ogni apertura del canale: distingue «ha chiuso senza mandare video» ([Vero.early]) */
    @Volatile var alien = false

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

/**
 * Orologio di un flusso TS (20 dicembre 2026, trovato dal banco di prova). Quando il server cade e riparte, il video nuovo spesso ricomincia
 * a contare da zero (o da qualche secondo prima): il lettore, riattaccato, aspettava un tempo già passato e l'immagine restava ferma. Qui si
 * tiene il conto dell'ultimo tempo di ogni traccia e, dopo un riattacco, i tempi nuovi (PTS e DTS) si spostano in modo che continuino
 * da lì. Se dopo il riattacco le tracce sono diverse non si ricuce: si riapre il canale. Senza Android (SolidTest).
 */
class TsClock {
    private val pk = ByteArray(PKT)
    private var fill = 0
    private val last = HashMap<Int, Long>()
    private var pmtPid = -1
    private var tracks = ""
    private var check = false // dopo un riattacco: le tracce vanno confrontate
    private var find = false // dopo un riattacco: lo spostamento va ancora trovato
    private var shift = 0L

    /** riattaccati: ritorna quanti byte mancano per chiudere il pacchetto rimasto a metà */
    fun rejoin(): Int { val miss = if (fill > 0) PKT - fill else 0; fill = 0; check = true; find = true; return miss }

    /** passa i byte; con [out] escono i pacchetti interi con i tempi giusti. false = flusso diverso da prima, non si può ricucire */
    fun feed(b: ByteArray, off: Int, len: Int, out: java.io.ByteArrayOutputStream?): Boolean {
        var i = off; val end = off + len
        while (i < end) {
            val n = minOf(PKT - fill, end - i); System.arraycopy(b, i, pk, fill, n); fill += n; i += n
            if (fill < PKT) break
            if (pk[0] != SYNC) { // fuori passo: si riparte dal prossimo inizio di pacchetto
                var k = 1; while (k < PKT && pk[k] != SYNC) k++
                out?.write(pk, 0, k); System.arraycopy(pk, k, pk, 0, PKT - k); fill = PKT - k; continue
            }
            fill = 0
            if (!packet(out != null)) return false
            out?.write(pk, 0, PKT)
        }
        return true
    }

    private fun u(i: Int) = pk[i].toInt() and 0xFF

    private fun packet(fix: Boolean): Boolean {
        if (u(1) and 0x40 == 0) return true // solo dove comincia una tabella o un fotogramma
        val pid = ((u(1) and 0x1F) shl 8) or u(2); val afc = (u(3) shr 4) and 3
        if (afc and 1 == 0) return true
        val p = 4 + if (afc and 2 != 0) 1 + u(4) else 0
        if (p >= PKT - 9) return !(fix && shift != 0L && last.containsKey(pid))
        if (pid == 0) { pat(p); return true }
        if (pid == pmtPid) return pmt(p)
        if (u(p) != 0 || u(p + 1) != 0 || u(p + 2) != 1) return true
        val id = u(p + 3); if (id !in 0xC0..0xEF && id != 0xBD && id != 0xFD) return true
        val has = u(p + 7) shr 6; if (has and 2 == 0) return true
        val need = p + if (has == 3) 19 else 14
        if (need > PKT) return !fix // tempi a cavallo di due pacchetti: rarissimo, non si ricuce
        val raw = ts(if (has == 3) p + 14 else p + 9)
        if (fix && find) {
            val was = last[pid] ?: return true
            val gap = near(raw + shift - was)
            if (gap <= 0L || gap > GAP_OK) shift = (was + STEP - raw) and MASK
            find = false
        }
        last[pid] = (raw + shift) and MASK
        if (fix && shift != 0L) { put(p + 9, (ts(p + 9) + shift) and MASK); if (has == 3) put(p + 14, (raw + shift) and MASK) }
        return true
    }

    private fun pat(p0: Int) {
        val p = p0 + 1 + u(p0); if (p + 12 > PKT || u(p) != 0) return
        val end = minOf(p + 3 + (((u(p + 1) and 0x0F) shl 8) or u(p + 2)) - 4, PKT); var i = p + 8
        while (i + 4 <= end) { if (((u(i) shl 8) or u(i + 1)) != 0) { pmtPid = ((u(i + 2) and 0x1F) shl 8) or u(i + 3); return }; i += 4 }
    }

    private fun pmt(p0: Int): Boolean {
        val p = p0 + 1 + u(p0); if (p + 12 > PKT || u(p) != 2) return true
        val end = minOf(p + 3 + (((u(p + 1) and 0x0F) shl 8) or u(p + 2)) - 4, PKT)
        var i = p + 12 + (((u(p + 10) and 0x0F) shl 8) or u(p + 11)); val s = StringBuilder()
        while (i + 5 <= end) { s.append(u(i)).append(':').append(((u(i + 1) and 0x1F) shl 8) or u(i + 2)).append(' '); i += 5 + (((u(i + 3) and 0x0F) shl 8) or u(i + 4)) }
        val now = s.toString()
        if (check) { check = false; if (tracks.isNotEmpty() && now != tracks) return false }
        tracks = now; return true
    }

    private fun ts(i: Int): Long = ((u(i).toLong() shr 1 and 7) shl 30) or (u(i + 1).toLong() shl 22) or ((u(i + 2).toLong() shr 1) shl 15) or (u(i + 3).toLong() shl 7) or (u(i + 4).toLong() shr 1)
    private fun put(i: Int, v: Long) {
        pk[i] = ((u(i) and 0xF1) or ((v shr 30).toInt() and 7 shl 1)).toByte(); pk[i + 1] = (v shr 22).toByte()
        pk[i + 2] = (((v shr 15).toInt() and 0x7F shl 1) or 1).toByte(); pk[i + 3] = (v shr 7).toByte(); pk[i + 4] = (((v.toInt() and 0x7F) shl 1) or 1).toByte()
    }

    companion object {
        const val PKT = 188
        private const val SYNC = 0x47.toByte()
        private const val MASK = (1L shl 33) - 1
        private const val STEP = 3_600L // 40 ms
        /** un salto in avanti così piccolo è il normale seguito: non si tocca niente */
        const val GAP_OK = 45_000L
        /** differenza fra due tempi a 33 bit, con il segno */
        fun near(d: Long): Long { val m = d and MASK; return if (m > MASK / 2) m - MASK - 1 else m }
    }
}

/** sorgente che si riattacca da sola allo stesso flusso TS in diretta: chi legge vede un flusso solo.
 *  4.1.24, [real] = «x.vero»: le attese sono quelle di [Vero.joinWait] (una chiusura pulita si richiede sempre subito, come fanno MirkoTeam
 *  e MaxPlayer); senza, quelle della tolleranza ai cali ([Solid.wait]), come prima.
 *  4.1.26, [join] = false: «lettura semplice» ([Fermo]). Non si riattacca MAI e i byte passano come arrivano, senza toccarli; resta solo
 *  lo sguardo al primo byte, che dice se al posto del video è arrivata una pagina d'errore ([Solid.alien]) */
@OptIn(UnstableApi::class)
class StitchSource(private val first: DataSource.Factory, private val again: DataSource.Factory, private val real: Boolean = false, private val join: Boolean = true) : DataSource {
    class Factory(private val first: DataSource.Factory, private val again: DataSource.Factory, private val real: Boolean = false, private val join: Boolean = true) : DataSource.Factory {
        override fun createDataSource(): DataSource = StitchSource(first, again, real, join)
    }
    private val listeners = ArrayList<TransferListener>()
    private var cur: DataSource? = null
    private var spec: DataSpec? = null
    private var on = false
    /** è proprio l'indirizzo in onda, dall'inizio (anche quando la risposta ha una lunghezza e non si riattacca) */
    private var mine = false
    private var total = 0L
    /** byte arrivati dal collegamento in corso */
    private var got = 0L
    private var openedAt = 0L
    private var gapAt = 0L
    private var tries = 0
    private val history = ArrayList<Long>()
    private var clock: TsClock? = null
    private var sewn = false // dopo il primo riattacco i byte passano da [clock]
    private val tmp = ByteArray(TsClock.PKT * 64)
    private val out = java.io.ByteArrayOutputStream(TsClock.PKT * 66)
    private var ready = ByteArray(0)
    private var readyAt = 0
    private fun mono() = System.nanoTime() / 1_000_000L

    override fun addTransferListener(l: TransferListener) { listeners.add(l); cur?.addTransferListener(l) }
    private fun fresh(f: DataSource.Factory): DataSource = f.createDataSource().also { s -> listeners.forEach { s.addTransferListener(it) } }

    override fun open(dataSpec: DataSpec): Long {
        val s = fresh(first); cur = s; spec = dataSpec; total = 0L; got = 0L; gapAt = 0L; tries = 0
        clock = TsClock(); sewn = false; ready = ByteArray(0); readyAt = 0
        mine = false
        val len = s.open(dataSpec)
        mine = dataSpec.position == 0L && dataSpec.uri.toString() == Solid.liveTs
        on = join && len == C.LENGTH_UNSET.toLong() && mine
        openedAt = mono()
        return len
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        while (true) {
            if (readyAt < ready.size) { val k = minOf(length, ready.size - readyAt); System.arraycopy(ready, readyAt, buffer, offset, k); readyAt += k; return k }
            var err: IOException? = null
            val n = try { if (sewn) cur!!.read(tmp, 0, tmp.size) else cur!!.read(buffer, offset, length) } catch (e: IOException) {
                if (!on || (e is InterruptedIOException && e !is SocketTimeoutException) || Thread.currentThread().isInterrupted) throw e
                err = e; C.RESULT_END_OF_INPUT
            }
            if (n > 0) {
                if (total == 0L && buffer[offset] != 0x47.toByte()) { on = false; if (mine) Solid.alien = true } // non è un flusso TS (lista HLS, pagina d'errore)
                total += n; got += n
                if (gapAt > 0L && mono() - openedAt > Solid.GOOD_MS) { gapAt = 0L; tries = 0 }
                if (!sewn) { if (on) clock?.feed(buffer, offset, n, null); return n }
                out.reset()
                if (!clock!!.feed(tmp, 0, n, out)) { on = false; throw IOException("flusso diverso dopo il riattacco") } // si riapre il canale
                ready = out.toByteArray(); readyAt = 0
                continue
            }
            if (n == 0) return 0
            if (!on || total < 200_000L || !rejoin()) { if (err != null) throw err; return C.RESULT_END_OF_INPUT }
            sewn = true; ready = ByteArray(clock!!.rejoin()) { -1 }; readyAt = 0 // chiude il pacchetto rimasto a metà
        }
    }

    /** true = riattaccato. Le attese si interrompono se il lettore viene chiuso o cambia canale */
    private fun rejoin(): Boolean {
        val s = spec ?: return false
        if (real && got >= Vero.JOIN_OK_BYTES) { gapAt = 0L; tries = 0 } // il collegamento di prima aveva dato video: questo è un buco nuovo
        if (gapAt == 0L) gapAt = mono()
        while (true) {
            val now = mono(); history.removeAll { now - it > 600_000L }
            val w = if (real) Vero.joinWait(tries, now - gapAt, now - openedAt) else Solid.wait(tries, now - gapAt, history.size)
            if (w < 0L || s.uri.toString() != Solid.liveTs) return false
            tries++; history.add(now)
            try { cur?.close() } catch (_: Exception) {}
            try { if (w > 0L) Thread.sleep(w) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); throw InterruptedIOException() }
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
            val d = fresh(again); cur = d
            try { d.open(s); openedAt = mono(); got = 0L; Solid.joins++; Solid.joinAt = openedAt; return true } catch (e: IOException) {
                if (e is InterruptedIOException && e !is SocketTimeoutException) throw e
            }
        }
    }

    override fun getUri(): Uri? = cur?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = cur?.responseHeaders ?: emptyMap()
    override fun close() { try { cur?.close() } finally { cur = null } }
}
