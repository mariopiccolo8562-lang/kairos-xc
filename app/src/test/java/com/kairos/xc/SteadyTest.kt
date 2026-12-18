package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.12 «Visione stabile» come la Pro: le stesse regole */
class SteadyTest {
    @Test fun valoriDellaVoce() {
        assertEquals(0, Steady.sec("off")); assertEquals(0, Steady.sec("q")); assertEquals(0, Steady.sec("15")); assertEquals(0, Steady.sec(""))
        assertEquals(10, Steady.sec("10")); assertEquals(20, Steady.sec("20l")); assertEquals(30, Steady.sec("30"))
        assertEquals(0.99f, Steady.speed(1)); assertEquals(0.97f, Steady.speed(3))
    }
    @Test fun tettoEScorta() {
        assertEquals(45_000, Steady.maxBufferMs(30_000, 30)); assertEquals(60_000, Steady.maxBufferMs(60_000, 10))
        assertEquals(30_000L, Steady.targetMs(30, 45_000)); assertEquals(2_000L, Steady.targetMs(30, 10_000)); assertEquals(0L, Steady.targetMs(10, 5_000))
    }
    @Test fun quandoRallentare() {
        assertTrue(Steady.slow(false, 1_000, 10_000, 0, 0, true))
        assertFalse(Steady.slow(false, 1_000, 10_000, 0, 0, false)) // non scarica più
        assertFalse(Steady.slow(true, 10_000, 10_000, 0, 0, true)) // scorta piena
        assertTrue(Steady.slow(true, 8_000, 10_000, 0, 0, true)); assertFalse(Steady.slow(false, 8_000, 10_000, 0, 0, true)) // in mezzo resta com'è
        assertFalse(Steady.slow(true, 1_000, 10_000, 71, 100, true)); assertFalse(Steady.slow(false, 1_000, 10_000, 61, 100, true)) // memoria
        assertFalse(Steady.slow(false, 0, 0, 0, 0, true)); assertTrue(Steady.stuck(400)); assertFalse(Steady.stuck(600))
    }
}
