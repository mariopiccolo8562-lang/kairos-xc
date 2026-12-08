package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.5.3: scorta «Come MirkoTeam» (Players.mtBuf) e avvio lento che non scatta mentre la scorta si riempie */
class MtBufferTest {
    @Test fun scortaGrandePrimaDiPartireEDopoUnBlocco() {
        for (cls in listOf(Line.WEAK, Line.NORMAL, Line.GOOD)) {
            val b = Players.mtBuf(true, cls)
            assertEquals("diretta: 8 s prima di partire", 8_000, b.start)
            assertEquals("diretta: 8 s dopo un blocco (prima 3-6 s, in modalità semplice 1 s)", 8_000, b.rebuffer)
            assertTrue(b.min >= b.start && b.max >= b.min)
            val v = Players.mtBuf(false, cls)
            assertEquals(6_000, v.start); assertTrue(v.min >= v.start)
        }
    }

    @Test fun quandoVale() {
        assertTrue(Players.mtMode("mt", false))
        assertTrue("modalità semplice = come MirkoTeam", Players.mtMode("balanced", true))
        assertFalse(Players.mtMode("balanced", false)); assertFalse(Players.mtMode("stable", false))
    }

    @Test fun avvioLentoNonScattaMentreSiRiempie() {
        assertEquals(20, StartGuard.mtNa(10)); assertEquals(30, StartGuard.mtNa(30))
        assertEquals("a 12 s con la scorta MirkoTeam si aspetta ancora", "", StartGuard.decide(12_000, false, false, 0, StartGuard.mtNa(10), false, true))
        assertEquals("na", StartGuard.decide(20_000, false, false, 0, StartGuard.mtNa(10), false, true))
    }
}
