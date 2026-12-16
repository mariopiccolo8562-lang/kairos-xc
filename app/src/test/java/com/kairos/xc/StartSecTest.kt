package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** «Scorta prima di partire» 3, 5, 6, 7, 8 secondi (14 dicembre 2026) */
class StartSecTest {
    @Test fun parteERiparteConISecondiScelti() {
        for (sec in listOf(3, 5, 6, 7, 8)) for (cls in listOf(Line.WEAK, Line.NORMAL, Line.GOOD)) for (tiny in listOf(true, false)) {
            val b = Players.secBuf(cls, sec, tiny)
            assertEquals(sec * 1_000, b.start); assertEquals(sec * 1_000, b.rebuffer)
            assertTrue(b.min >= b.start && b.max >= b.min); assertTrue("12 MB bastano per 8 s a 10 Mbps", b.mb >= 12)
        }
    }
    @Test fun ilRiempimentoNonEUnGuasto() {
        assertEquals(13, StartGuard.secNa(10, 3)); assertEquals(18, StartGuard.secNa(10, 8)); assertEquals(30, StartGuard.secNa(30, 8))
        assertEquals("senza scelta: come prima", 10, StartGuard.stuckSec(0)); assertEquals(10, StartGuard.stuckSec(3)); assertEquals(14, StartGuard.stuckSec(8))
    }
}

/** partenza veloce solo con internet buono (16 dicembre 2026) */
class FastStartTest {
    private val now = 10_000_000_000L
    @Test fun buono() = org.junit.Assert.assertTrue(Players.lineGood(now, 60f, 10f, now - 3600_000L, "normal"))
    @Test fun lento() = org.junit.Assert.assertFalse(Players.lineGood(now, 8f, 10f, now - 3600_000L, "normal"))
    @Test fun ballerino() = org.junit.Assert.assertFalse(Players.lineGood(now, 60f, 80f, now - 3600_000L, "normal"))
    @Test fun vecchio() = org.junit.Assert.assertFalse(Players.lineGood(now, 60f, 10f, now - 30 * 3600_000L, "normal"))
    @Test fun blocchi() = org.junit.Assert.assertFalse(Players.lineGood(now, 90f, 5f, now - 60_000L, "weak"))
    @Test fun lineaBuonaDalLettore() = org.junit.Assert.assertTrue(Players.lineGood(now, 0f, 0f, 0L, "good"))
}
