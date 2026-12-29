package com.kairos.xc

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 4.1.29 ([Domanda]): la domanda «c'è l'HLS?» si chiude quando non serve più. Prima restava aperta fino a 8 secondi, a canale già cambiato, con l'app
 * chiusa o la VPN caduta: su una linea con un solo collegamento era quello a prendersi il posto. Fili veri, niente rete.
 */
class DomandaTest {
    /** un collegamento finto: la lettura resta ferma finché non lo si chiude, e non ascolta le interruzioni (come una lettura di rete vera) */
    private class Finto {
        val aperti = AtomicInteger(); val chiusure = AtomicInteger(); private val giu = CountDownLatch(1)
        fun leggi() { aperti.incrementAndGet(); while (true) try { giu.await(); break } catch (_: InterruptedException) {} ; throw java.io.IOException("chiuso") }
        fun close() { chiusure.incrementAndGet(); giu.countDown() }
    }
    private fun CountDownLatch.arriva() = await(5, TimeUnit.SECONDS)

    @Test fun chiusaAMetaIlCollegamentoSiChiudeELaRispostaNonArriva() {
        val f = Finto(); val dentro = CountDownLatch(1); val fuori = CountDownLatch(1); val risposte = AtomicInteger(); val d = Domanda()
        d.parte({ f.close() }) { try { dentro.countDown(); f.leggi() } catch (_: java.io.IOException) {}; if (!d.basta) risposte.incrementAndGet(); fuori.countDown() }
        assertTrue(dentro.arriva()); assertFalse(d.basta); assertEquals("finché serve non la tocca nessuno", 0, f.chiusure.get())
        d.close(); assertTrue(d.basta); assertTrue("la lettura ferma si sblocca", fuori.arriva()); assertTrue(f.chiusure.get() >= 1); assertEquals(0, risposte.get())
        d.close(); assertEquals("due volte non fa danni", 0, risposte.get())
    }

    /** chiusa mentre il collegamento si sta ancora aprendo: chiuderlo una volta sola non basta, non c'è ancora niente da chiudere */
    @Test fun chiusaMentreSiApre() {
        val f = Finto(); val via = CountDownLatch(1); val fuori = CountDownLatch(1); val prime = AtomicInteger(); val aperto = java.util.concurrent.atomic.AtomicBoolean()
        val d = Domanda(); val dentro = CountDownLatch(1)
        d.parte({ if (aperto.get()) f.close() else prime.incrementAndGet() }) {
            dentro.countDown(); while (true) try { via.await(); break } catch (_: InterruptedException) {}
            aperto.set(true); try { f.leggi() } catch (_: java.io.IOException) {}; fuori.countDown()
        }
        assertTrue(dentro.arriva()); d.close(); Thread.sleep(Domanda.OGNI_MS / 2); via.countDown()
        assertTrue("si insiste finché la lettura non è finita", fuori.arriva()); assertTrue(prime.get() >= 1)
    }

    @Test fun chiusaPrimaDiPartireNonApreNiente() {
        val d = Domanda(); val n = AtomicInteger(); d.close(); d.parte({}) { n.incrementAndGet() }; Thread.sleep(100); assertEquals(0, n.get())
    }

    /** finita da sola: chi la chiude dopo non aspetta e non tocca il collegamento */
    @Test fun finitaDaSola() {
        val d = Domanda(); val f = Finto(); val r = CountDownLatch(1); d.parte({ f.close() }) { if (!d.basta) r.countDown() }
        assertTrue("la risposta arriva", r.arriva()); Thread.sleep(100); val t = System.nanoTime(); d.close(); assertTrue("chi chiama è il filo delle schermate", System.nanoTime() - t < 500_000_000L)
        Thread.sleep(100); assertEquals(0, f.chiusure.get())
    }

    /** la domanda vera passa di qui, controlla prima di ogni collegamento e non risponde dopo la chiusura */
    @Test fun askHlsLaUsa() {
        val pl = java.io.File("src/main/java/com/kairos/xc/Players.kt").readText(); val f = pl.substring(pl.indexOf("fun askHls(")).substringBefore("\n    }\n")
        for (w in listOf("): Domanda {", "if (d.basta) break", "if (!d.basta) done(a, sure, http)", "d.parte({ src.close() })")) assertTrue(w, f.contains(w))
    }
}
