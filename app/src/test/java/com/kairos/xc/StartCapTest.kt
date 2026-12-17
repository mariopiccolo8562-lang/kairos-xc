package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Test

/** 4.0.7: al massimo 15 secondi dalla scelta del canale, prima un'altra versione e poi «Canale non disponibile» */
class StartCapTest {
    @Test fun nonParte() {
        assertEquals("", StartCap.decide(3_000, false, false, 3_000))
        assertEquals("other", StartCap.decide(6_000, false, false, 6_000))
        assertEquals("", StartCap.decide(9_000, false, true, 3_000))
        assertEquals("stop", StartCap.decide(15_000, false, true, 9_000))
        assertEquals("stop", StartCap.decide(15_000, false, false, 0))
    }

    @Test fun partitoPoiFermo() {
        assertEquals("", StartCap.decide(600_000, true, false, 0))
        assertEquals("", StartCap.decide(600_000, true, false, 14_000))
        assertEquals("stop", StartCap.decide(600_000, true, false, 15_000))
    }
}
