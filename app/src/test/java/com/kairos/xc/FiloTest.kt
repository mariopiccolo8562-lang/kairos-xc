package com.kairos.xc

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** 4.1.29: un collegamento alla volta col fornitore, anche quando il server tace (TV simulata, 29 dicembre 2026) */
class FiloTest {
    /** un collegamento finto letto da un filo suo: la lettura resta appesa, come a un server che tace, finché qualcuno non chiude. Come nella rete
     *  vera, l'interruzione da sola non la sveglia (il segno resta sul filo) */
    private class Finto(muto: Boolean = true) {
        val chiusure = AtomicInteger(); private val pronto = CountDownLatch(1); val finito = CountDownLatch(1)
        @Volatile private var chiuso = false
        @Volatile var toccaALui: Boolean? = null
        val filo = Filo { chiusure.incrementAndGet(); chiuso = true }
        val t = Thread {
            filo.nuovo(); if (muto) filo.leggo()
            pronto.countDown()
            val limite = System.nanoTime() + 20_000_000_000L
            while (!chiuso && System.nanoTime() < limite) Thread.yield()
            filo.letto(); toccaALui = filo.chiude(); filo.chiuso(); finito.countDown()
        }
        fun via() = apply { t.isDaemon = true; t.start(); assertTrue(pronto.await(5, TimeUnit.SECONDS)) }
        fun fine() { chiuso = true; assertTrue(finito.await(5, TimeUnit.SECONDS)) }
    }
    private fun muto() = Thread.sleep(Filo.MUTO_MS + 100)
    private fun ms(che: () -> Unit): Long { val t = System.nanoTime(); che(); return (System.nanoTime() - t) / 1_000_000L }

    @Test fun lasciatoEMuto_siChiudeSubito() {
        val a = Finto().via(); a.t.interrupt(); muto()
        assertEquals(1, Filo.sgombera()); assertEquals("chiuso una volta sola", 1, a.chiusure.get())
        assertTrue("chi leggeva se ne va adesso, non dopo 8 secondi", a.finito.await(2, TimeUnit.SECONDS))
        assertTrue("e sa che non deve riattaccarsi", a.filo.tagliato); assertEquals("non richiude", false, a.toccaALui)
        assertEquals("non c'è più niente da chiudere", 0, Filo.sgombera()); assertEquals(1, a.chiusure.get())
    }

    @Test fun ancoraInUso_nonSiTocca() {
        val a = Finto().via(); muto()
        val t = ms { assertEquals("il server tace ma il lettore è ancora lì (è il suo tempo d'attesa)", 0, Filo.sgombera()) }
        assertTrue("e chi apre non aspetta: $t ms", t < Filo.ATTESA_MS); assertEquals(0, a.chiusure.get()); assertFalse(a.filo.tagliato)
        a.fine(); assertEquals("chiude chi leggeva, come sempre", true, a.toccaALui)
    }

    /** cambio di canale con il server che manda dati: il vecchio si chiude da solo in un attimo, e il nuovo si apre dopo, non prima */
    @Test fun siAspettaCheQuelloDiPrimaSiChiuda() {
        val a = Finto(muto = false).via(); a.t.interrupt()
        Thread { Thread.sleep(40); a.fine() }.apply { isDaemon = true }.start()
        assertEquals("non serve tagliare", 0, Filo.sgombera()); assertTrue("quando si apre è già chiuso", a.finito.await(0, TimeUnit.MILLISECONDS) || a.toccaALui == true)
        assertEquals("l'ha chiuso chi leggeva", 0, a.chiusure.get())
    }

    @Test fun nonSiAspettaPerSempre() {
        val a = Finto(muto = false).via(); a.t.interrupt()
        val t = ms { assertEquals("non sta leggendo: non si taglia", 0, Filo.sgombera()) }
        assertTrue("al massimo un quarto di secondo: $t ms", t in Filo.ATTESA_MS - 20..Filo.ATTESA_MS + 2_000); a.fine()
    }

    /** chi sta per aprire è stato lasciato a sua volta (cambi di canale di corsa): non apre */
    @Test fun lasciatoMentreAspetta() {
        val a = Finto(muto = false).via(); a.t.interrupt(); Thread.currentThread().interrupt()
        try { Filo.sgombera(); fail("doveva smettere") } catch (_: InterruptedException) {} finally { Thread.interrupted(); a.fine() }
    }

    @Test fun riaperto_siRicomincia() {
        val a = Finto().via(); a.t.interrupt(); muto(); assertEquals(1, Filo.sgombera()); assertTrue(a.finito.await(2, TimeUnit.SECONDS))
        a.filo.nuovo(); assertFalse(a.filo.tagliato); assertTrue("un'apertura non riuscita la chiude chi l'ha fatta", a.filo.chiude()); a.filo.chiuso()
        assertEquals("non resta niente ad aspettare", 0, Filo.sgombera()); assertTrue(ms { Filo.sgombera() } < Filo.ATTESA_MS)
    }

    /* ---- chi viene lasciato mentre si riattacca (TV simulata, 29 dicembre 2026) ---- */

    /** la rete finta: [apre] e [legge] fanno quello che farebbe la libreria di Android */
    private class Rete(val apre: () -> Long = { -1L }, val legge: () -> Int = { 1 }) : DataSource {
        var chiusure = 0
        override fun addTransferListener(transferListener: TransferListener) {}
        override fun open(dataSpec: DataSpec): Long = apre()
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = legge()
        override fun getUri(): Uri? = null
        override fun close() { chiusure++ }
    }
    /** un indirizzo qualunque: qui non lo guarda nessuno (costruirne uno vero chiede Android) */
    private val spec: DataSpec by lazy {
        val u = Class.forName("sun.misc.Unsafe"); val f = u.getDeclaredField("theUnsafe").apply { isAccessible = true }
        u.getMethod("allocateInstance", Class::class.java).invoke(f.get(null), DataSpec::class.java) as DataSpec
    }
    /** come OkHttp dentro Android: se il filo è interrotto cancella il segno e dà un errore, e il lettore lo incarta in uno dei suoi */
    private fun comeAndroid(): Nothing { assertTrue("il filo era stato interrotto", Thread.interrupted()); throw IOException("Source error", InterruptedIOException("thread interrupted")) }
    /** l'errore che esce, e se il filo sa ancora di essere stato lasciato */
    private fun esce(che: () -> Unit): Pair<Exception?, Boolean> { val e = try { che(); null } catch (x: Exception) { x }; return e to Thread.interrupted() }

    @Test fun lasciatoMentreLegge_nonSiRiattacca() {
        val f = FiloSource(Rete(legge = { comeAndroid() })); f.open(spec); Thread.currentThread().interrupt()
        val (e, segno) = esce { f.read(ByteArray(4), 0, 4) }; f.close()
        assertTrue("il riattacco si ferma solo con questo errore: $e", e is InterruptedIOException && e !is SocketTimeoutException); assertTrue("e il segno resta", segno)
    }

    @Test fun lasciatoMentreApre_smette() {
        val a = FiloSource(Rete(apre = { Thread.currentThread().interrupt(); comeAndroid() }))
        val (e, segno) = esce { a.open(spec) }; assertTrue("$e", e is InterruptedIOException); assertTrue(segno)
        // la risposta arriva quando ormai non la vuole più nessuno: si chiude subito, senza leggere
        val r = Rete(apre = { Thread.currentThread().interrupt(); -1L }); val b = FiloSource(r)
        val (e2, segno2) = esce { b.open(spec) }; assertTrue("$e2", e2 is InterruptedIOException); assertTrue(segno2); assertEquals(1, r.chiusure)
        assertEquals("non resta niente in attesa", 0, Filo.sgombera())
    }

    /** il server che tace, chiude o rifiuta è un'altra cosa: l'errore passa com'è e il riattacco fa il suo lavoro */
    @Test fun unErroreVero_passaComE() {
        for (x in listOf(IOException("Source error", SocketTimeoutException("timeout")), IOException("unexpected end of stream"), SocketTimeoutException("Read timed out"), IOException("x", InterruptedIOException("timeout")))) {
            val f = FiloSource(Rete(legge = { throw x })); f.open(spec); val (e, segno) = esce { f.read(ByteArray(4), 0, 4) }; f.close()
            assertTrue("$x diventa $e", e === x); assertFalse("$x", segno)
            val g = FiloSource(Rete(apre = { throw x })); val (e2, segno2) = esce { g.open(spec) }; assertTrue("$x diventa $e2", e2 === x); assertFalse(segno2)
        }
    }

    @Test fun interrotto_iModiDiDirlo() {
        for (e in listOf(InterruptedIOException("thread interrupted"), InterruptedIOException("interrupted"), InterruptedIOException(), InterruptedException(), IOException("a", IOException("b", InterruptedIOException())))) assertTrue("$e", Filo.interrotto(e))
        for (e in listOf(null, IOException("interrupted"), InterruptedIOException("timeout"), InterruptedIOException("deadline reached"), SocketTimeoutException(), IOException("a", SocketTimeoutException("timeout")))) assertFalse("$e", Filo.interrotto(e))
    }

    /** il nuovo aspetta anche chi è stato lasciato mentre si stava ancora collegando */
    @Test fun lasciatoMentreSiCollega_siAspetta() {
        val dentro = CountDownLatch(1); val esci = CountDownLatch(1); val r = Rete(apre = { dentro.countDown(); while (!esci.await(20, TimeUnit.SECONDS)) {}; -1L })
        val finito = CountDownLatch(1); val f = FiloSource(r)
        val t = Thread { try { f.open(spec) } catch (_: IOException) {} catch (_: InterruptedException) {}; finito.countDown() }.apply { isDaemon = true; start() }
        assertTrue(dentro.await(5, TimeUnit.SECONDS)); assertTrue("ancora voluto: non si aspetta", ms { Filo.sgombera() } < Filo.ATTESA_MS)
        t.interrupt(); assertEquals(0, Filo.sgombera()); assertTrue("quando si apre quello nuovo il vecchio se n'è andato", finito.await(1, TimeUnit.SECONDS))
        assertEquals(0, Filo.sgombera()); esci.countDown()
    }

    /** il canale fermato mentre il server tace: il collegamento si chiude subito, non quando si apre il prossimo ([Filo.presto]). Se no su una linea da un solo
     *  collegamento il server lo trovava ancora aperto e diceva «occupato» (visto con la TV simulata) */
    @Test fun fermandoIlCanale_siChiudeSubito() {
        fun corpo(file: String, da: String) = File("src/main/java/com/kairos/xc/$file.kt").readText().let { val i = it.indexOf(da); assertTrue(da, i >= 0); it.substring(i).substringBefore("\n    }\n") }
        for (f in listOf("private fun modeFail(", "private fun neroGo(", "private fun neroRestart(", "private fun lineBusy(", "private fun capStop(")) {
            val c = corpo("PlayerActivity", f); assertTrue(f, c.indexOf("Filo.presto()") > c.lastIndexOf(".stop() }") && c.contains(".stop() }"))
        }
        for (f in listOf("private fun pvFail(", "private fun pvEnd(")) { val c = corpo("LiveActivity", f); assertTrue(f, c.indexOf("Filo.presto()") > c.indexOf("p.stop() }") && c.contains("p.stop() }")) }
        // sempre prima della riapertura più svelta, che è dopo [Fermo.MIN_WAIT_MS]
        val ms = Regex("PRESTO_MS = longArrayOf\\((\\d+), (\\d+)\\)").find(File("src/main/java/com/kairos/xc/Filo.kt").readText())!!.groupValues.drop(1).map { it.toLong() }
        assertTrue("$ms", ms[0] > Filo.MUTO_MS && ms[1] + Filo.ATTESA_MS < Fermo.MIN_WAIT_MS)
    }

    /** sta sotto tutti i lettori, prima di aprire, e chi si era riattaccato da solo capisce che non deve farlo */
    @Test fun doveSta() {
        val p = File("src/main/java/com/kairos/xc/Players.kt").readText()
        assertTrue(p.substringAfter("private fun lineNet(").substringBefore("\n    }\n").contains("return FiloSource.Factory(DefaultDataSource.Factory("))
        val f = File("src/main/java/com/kairos/xc/Filo.kt").readText().substringAfter("class FiloSource(")
        assertTrue("prima si chiude, poi si apre", f.indexOf("Filo.sgombera()") in 1 until f.indexOf("real.open(dataSpec)"))
        assertTrue(f.contains("if (filo.tagliato || Filo.interrotto(e)) throw lasciato()"))
        assertTrue(File("src/main/java/com/kairos/xc/Solid.kt").readText().contains("(e is InterruptedIOException && e !is SocketTimeoutException)"))
        assertTrue("uscendo", File("src/main/java/com/kairos/xc/BaseActivity.kt").readText().substringAfter("override fun onStop() {").substringBefore("\n    }\n").contains("Filo.sgombera()"))
    }
}
