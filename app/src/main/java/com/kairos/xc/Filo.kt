package com.kairos.xc

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.InterruptedIOException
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

    /** si sta per aprire (di nuovo) */
    @Synchronized fun nuovo() { aperti.remove(this); tagliato = false; vivo = false; legge = 0L }
    /** il server ha risposto: da qui lo legge questo filo */
    @Synchronized fun aperto() { chi = Thread.currentThread(); vivo = true; aperti.add(this) }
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
        private val aperti: MutableSet<Filo> = Collections.newSetFromMap(ConcurrentHashMap())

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
    override fun open(dataSpec: DataSpec): Long {
        try { Filo.sgombera() } catch (_: InterruptedException) { Thread.currentThread().interrupt(); throw InterruptedIOException("collegamento lasciato") }
        filo.nuovo()
        return real.open(dataSpec).also { filo.aperto() }
    }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        filo.leggo()
        try { return real.read(buffer, offset, length) } catch (e: Exception) {
            if (filo.tagliato) throw InterruptedIOException("collegamento lasciato")
            throw e
        } finally { filo.letto() }
    }
    override fun getUri(): Uri? = real.uri
    override fun getResponseHeaders(): Map<String, List<String>> = real.responseHeaders
    override fun close() { if (filo.chiude()) try { real.close() } finally { filo.chiuso() } }
}
