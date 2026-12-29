package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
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
            filo.nuovo(); filo.aperto(); if (muto) filo.leggo()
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
        try { Filo.sgombera(); org.junit.Assert.fail("doveva smettere") } catch (_: InterruptedException) {} finally { Thread.interrupted(); a.fine() }
    }

    @Test fun riaperto_siRicomincia() {
        val a = Finto().via(); a.t.interrupt(); muto(); assertEquals(1, Filo.sgombera()); assertTrue(a.finito.await(2, TimeUnit.SECONDS))
        a.filo.nuovo(); assertFalse(a.filo.tagliato); assertTrue("un'apertura non riuscita la chiude chi l'ha fatta", a.filo.chiude())
    }

    /** sta sotto tutti i lettori, prima di aprire, e chi si era riattaccato da solo capisce che non deve farlo */
    @Test fun doveSta() {
        val p = File("src/main/java/com/kairos/xc/Players.kt").readText()
        assertTrue(p.substringAfter("private fun lineNet(").substringBefore("\n    }\n").contains("return FiloSource.Factory(DefaultDataSource.Factory("))
        val f = File("src/main/java/com/kairos/xc/Filo.kt").readText().substringAfter("class FiloSource(")
        assertTrue("prima si chiude, poi si apre", f.indexOf("Filo.sgombera()") in 1 until f.indexOf("real.open(dataSpec)"))
        assertTrue(f.contains("if (filo.tagliato) throw InterruptedIOException("))
        assertTrue(File("src/main/java/com/kairos/xc/Solid.kt").readText().contains("(e is InterruptedIOException && e !is SocketTimeoutException)"))
        assertTrue("uscendo", File("src/main/java/com/kairos/xc/BaseActivity.kt").readText().substringAfter("override fun onStop() {").substringBefore("\n    }\n").contains("Filo.sgombera()"))
    }
}
