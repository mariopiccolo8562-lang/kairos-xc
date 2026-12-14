package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** «Tolleranza ai cali del server» (14 dicembre 2026) */
class SolidTest {
    @Test fun riattaccoSubitoPoiConCalmaEMaiPerSempre() {
        assertEquals(0L, Solid.wait(0, 0, 0)); assertEquals(300L, Solid.wait(1, 100, 1)); assertEquals(3_500L, Solid.wait(40, 5_000, 5))
        assertEquals("oltre 15 s decidono i rimedi di sempre", -1L, Solid.wait(3, 15_000, 3)); assertEquals("canale che cade di continuo", -1L, Solid.wait(0, 0, 25))
    }
    @Test fun riempimentoDolce() {
        assertEquals(10_000L, Solid.target(0)); assertEquals(11_000L, Solid.target(8))
        assertTrue(Solid.slow(false, 3_000, 10_000, 1, 100, true)); assertFalse("piena", Solid.slow(true, 10_000, 10_000, 1, 100, true))
        assertTrue("in mezzo si resta", Solid.slow(true, 9_000, 10_000, 1, 100, true)); assertFalse(Solid.slow(false, 9_000, 10_000, 1, 100, true))
        assertFalse("memoria quasi piena", Solid.slow(true, 3_000, 10_000, 70, 100, true)); assertFalse("non scarica", Solid.slow(false, 3_000, 10_000, 1, 100, false))
        assertTrue(Solid.stuck(499)); assertFalse(Solid.stuck(600))
    }
}
