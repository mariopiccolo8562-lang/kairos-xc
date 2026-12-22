package com.kairos.xc

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

/** 4.1.25: le domande al DNS cifrato non aspettano più in fila un servizio che non risponde (rete finta, nessuna domanda vera) */
class DohRaceTest {
    private val q = ByteArray(20)
    private val asked = Collections.synchronizedList(ArrayList<String>())
    @After fun tearDown() = Doh.reset()

    private fun net(behave: (String) -> ByteArray?) { Doh.reset(); asked.clear(); Doh.send = { u, _ -> asked.add(u.substring(8, 15)); behave(u) } }

    @Test fun seIlPreferitoRispondeSiFaUnaDomandaSola() {
        net { byteArrayOf(1) }
        assertEquals(1, Doh.ask(q)!![0].toInt()); Thread.sleep(60)
        assertEquals(listOf("1.1.1.1"), asked.toList())
    }

    @Test fun seIlPreferitoTaceRispondeIlSecondoSenzaAspettareCinqueSecondi() {
        net { u -> if (u.contains("1.1.1.1")) { Thread.sleep(3_000); null } else byteArrayOf(2) }
        val t0 = System.nanoTime(); val a = Doh.ask(q); val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals(2, a!![0].toInt()); assertTrue("in $ms ms", ms < 1_500)
        // la volta dopo si parte da quello che ha risposto
        asked.clear(); assertEquals(2, Doh.ask(q)!![0].toInt()); Thread.sleep(60); assertEquals(listOf("8.8.8.8"), asked.toList())
    }

    @Test fun seIlPreferitoRispondeMaleSiPassaSubitoAlSuccessivo() {
        net { u -> if (u.contains("1.1.1.1")) null else byteArrayOf(3) }
        val t0 = System.nanoTime(); val a = Doh.ask(q); val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals(3, a!![0].toInt()); assertTrue("senza aspettare: $ms ms", ms < Doh.HEDGE_MS)
    }

    @Test fun seNonRispondeNessunoSiRinunciaDopoAverliProvatiTutti() {
        net { null }
        assertNull(Doh.ask(q)); assertEquals(listOf("1.1.1.1", "8.8.8.8", "9.9.9.9"), asked.toList())
    }

    @Test fun unaRispostaTardivaDelPrimoValeLoStesso() {
        net { u -> if (u.contains("1.1.1.1")) { Thread.sleep(600); byteArrayOf(1) } else { Thread.sleep(5_000); null } }
        assertEquals(1, Doh.ask(q)!![0].toInt())
    }
}
