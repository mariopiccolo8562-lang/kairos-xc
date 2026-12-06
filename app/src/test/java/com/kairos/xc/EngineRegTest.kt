package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** App in sfondo: tutti i motori video si fermano (portato dal Player) */
class EngineRegTest {
    private class Fake(val boom: Boolean = false) : Stoppable {
        var stops = 0
        override fun stop() { stops++; if (boom) throw IllegalStateException("motore già chiuso") }
    }

    @Test
    fun inSfondoSiFermanoTutti() {
        val a = Fake(); val b = Fake(); val c = Fake()
        EngineReg.add(a); EngineReg.add(b); EngineReg.add(c)
        EngineReg.remove(c) // rilasciato dalla sua schermata: non si tocca più
        var hook = 0
        EngineReg.onBackground = { hook++ }
        try {
            assertTrue(EngineReg.silence() >= 2)
            assertEquals(1, a.stops); assertEquals(1, b.stops); assertEquals(0, c.stops)
            assertEquals("la schermata viene avvisata una volta", 1, hook)
        } finally { EngineReg.onBackground = null; EngineReg.remove(a); EngineReg.remove(b) }
    }

    @Test
    fun unMotoreCheDaErroreNonSalvaGliAltri() {
        val bad = Fake(boom = true); val good = Fake()
        EngineReg.add(bad); EngineReg.add(good)
        EngineReg.onBackground = { throw IllegalStateException("schermata già chiusa") }
        try {
            EngineReg.silence()
            assertEquals(1, bad.stops); assertEquals("quello buono si ferma lo stesso", 1, good.stops)
        } finally { EngineReg.onBackground = null; EngineReg.remove(bad); EngineReg.remove(good) }
    }

    @Test
    fun fermareDueVolteNonFaDanni() {
        val a = Fake()
        EngineReg.add(a); EngineReg.add(a)
        try { EngineReg.silence(); EngineReg.silence(); assertEquals(2, a.stops) } finally { EngineReg.remove(a) }
    }
}
