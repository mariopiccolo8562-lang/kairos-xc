package com.kairos.xc

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * 4.1.29: un collegamento alla volta col fornitore. Trovato con la TV simulata: a un server collegato che non manda più niente il lettore resta in
 * ascolto fino a 8 secondi, e lasciarlo non basta a svegliarlo. Se intanto l'app riapriva il canale, o il cliente ne sceglieva un altro, per quegli
 * 8 secondi i collegamenti erano due: con una linea da una sola connessione è un rifiuto sicuro, proprio mentre si cerca di far ripartire il
 * canale. Lo stesso per un attimo a ogni cambio di canale, quando quello nuovo si apriva prima che il vecchio avesse finito di chiudersi. Era così
 * anche nella 4.1.24.
 *
 * Adesso chi apre un collegamento nuovo ([sgombera]) aspetta prima che si chiudano quelli già lasciati dal lettore (il filo che li legge è stato
 * interrotto). Se il server manda dati è questione di un attimo: chi legge se ne accorge da solo e chiude, come sempre. Se tace da [MUTO_MS] lo si
 * chiude da qui. In tutto non si aspetta mai più di [ATTESA_MS]. Un collegamento ancora in uso non si tocca mai.
 *
 * Seconda cosa, trovata allo stesso modo: chi era stato lasciato proprio mentre si riattaccava ([StitchSource]) non lo sapeva. La libreria di rete di
 * Android, quando si accorge che il filo è stato interrotto, dà un errore qualunque e cancella il segno: il riattacco lo prendeva per una caduta del
 * server e un secondo dopo riapriva, da solo e per nessuno, un collegamento in più. Adesso il segno si rimette ([interrotto]) e si smette lì.
 * Logica pura (FiloTest); [FiloSource] la mette sotto il lettore.
 */
class Filo(private val taglia: () -> Unit) {
    private var chi: Thread? = null
    private var vivo = false
    /** quando è cominciata la lettura in corso; 0 = nessuna */
    @Volatile private var legge = 0L
    /** l'ha chiuso un'apertura nuova: chi leggeva se ne va senza riattaccarsi ([StitchSource]) */
    @Volatile var tagliato = false
        private set

    /** si sta per aprire (di nuovo): già da qui, se chi apre viene lasciato, chi apre dopo di lui lo aspetta */
    @Synchronized fun nuovo() { chi = Thread.currentThread(); tagliato = false; vivo = true; legge = 0L; aperti.add(this) }
    /** non si è aperto */
    @Synchronized fun fallito() { vivo = false; chi = null; chiuso() }
    fun leggo() { legge = System.nanoTime() }
    fun letto() { legge = 0L }
    /** chi leggeva chiude: vero = tocca a lui, falso = l'ha già chiuso [sgombera] */
    @Synchronized fun chiude(): Boolean { vivo = false; chi = null; return !tagliato }
    /** chiuso davvero: chi vuole aprire può andare */
    fun chiuso() { aperti.remove(this) }

    @Synchronized private fun lasciato(): Boolean = chi !== Thread.currentThread() && (tagliato || !vivo || chi?.isInterrupted == true)
    @Synchronized private fun appeso(ora: Long): Boolean {
        val da = legge
        if (!vivo || da == 0L || ora - da < MUTO_MS * 1_000_000L || chi?.isInterrupted != true) return false
        vivo = false; tagliato = true
        return true
    }

    companion object {
        const val MUTO_MS = 100L
        const val ATTESA_MS = 250L
        /** quando si guarda, dopo aver fermato il lettore ([presto]): il filo che legge ci mette un attimo a essere interrotto, su una TV lenta di più */
        private val PRESTO_MS = longArrayOf(150, 450)

        /**
         * Il lettore è stato appena fermato: il canale si riapre fra poco, si passa all'altro formato o ci si arrende. Se il server taceva il collegamento
         * si chiude adesso. Prima lo chiudeva l'apertura dopo, nello stesso momento in cui chiedeva il canale: su una linea da un solo collegamento il
         * server lo trovava ancora aperto e rispondeva «occupato», e si perdeva più di un secondo (visto con la TV simulata: canale nero, cambio a 5
         * secondi, immagine a 7,7 al posto di 6,5). Davanti a una scritta, poi, la linea restava presa fino a 8 secondi. Thread principale
         */
        fun presto() { for (ms in PRESTO_MS) App.main.postDelayed({ bg { try { sgombera() } catch (_: InterruptedException) {} } }, ms) }

        private val aperti: MutableSet<Filo> = Collections.newSetFromMap(ConcurrentHashMap())

        /** l'errore [e] vuol dire «questo filo è stato lasciato»? Le librerie di rete lo dicono in modi diversi, spesso dentro un altro errore. Un
         *  tempo scaduto non lo è: quello è il server che tace */
        fun interrotto(e: Throwable?): Boolean {
            var c = e; var n = 0
            while (c != null && n++ < 8) {
                if (c is InterruptedException || c is InterruptedIOException && c !is SocketTimeoutException && (c.message ?: "interrupted").contains("interrupted", true)) return true
                c = c.cause
            }
            return false
        }

        /** aspetta che si chiudano i collegamenti lasciati dal lettore, e chiude quelli rimasti in ascolto di un server che tace; quanti ne ha chiusi */
        @Throws(InterruptedException::class)
        fun sgombera(): Int {
            var n = 0; val fine = System.nanoTime() + ATTESA_MS * 1_000_000L
            while (true) {
                for (f in aperti) if (f.appeso(System.nanoTime())) { n++; try { f.taglia() } catch (_: Throwable) {}; f.chiuso() }
                if (aperti.none { it.lasciato() } || System.nanoTime() > fine) return n
                Thread.sleep(5)
            }
        }
    }
}

/** la strada verso il server delle linee ([Players]) con [Filo] sotto: per il resto è [real], tale e quale */
@OptIn(UnstableApi::class)
class FiloSource(private val real: DataSource) : DataSource {
    class Factory(private val real: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = FiloSource(real.createDataSource())
    }
    private val filo = Filo { real.close() }

    override fun addTransferListener(transferListener: TransferListener) = real.addTransferListener(transferListener)
    private fun lasciato(): InterruptedIOException { Thread.currentThread().interrupt(); return InterruptedIOException("collegamento lasciato") }

    override fun open(dataSpec: DataSpec): Long {
        try { Filo.sgombera() } catch (_: InterruptedException) { throw lasciato() }
        filo.nuovo()
        val n = try { real.open(dataSpec) } catch (e: Exception) { filo.fallito(); throw if (Filo.interrotto(e)) lasciato() else e }
        if (Thread.currentThread().isInterrupted) { close(); throw lasciato() } // lasciato mentre si apriva: si chiude subito
        return n
    }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        filo.leggo()
        try { return real.read(buffer, offset, length) } catch (e: Exception) {
            if (filo.tagliato || Filo.interrotto(e)) throw lasciato()
            throw e
        } finally { filo.letto() }
    }
    override fun getUri(): Uri? = real.uri
    override fun getResponseHeaders(): Map<String, List<String>> = real.responseHeaders
    override fun close() { if (filo.chiude()) try { real.close() } finally { filo.chiuso() } }
}
