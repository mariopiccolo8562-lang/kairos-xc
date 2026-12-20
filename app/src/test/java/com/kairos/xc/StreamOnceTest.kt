package com.kairos.xc

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.24: il limite di visioni del pannello si chiede una volta per canale */
class StreamOnceTest {
    @Test fun anteprimaPoiSchermoInteroUnaDomandaSola() {
        val s = StreamOnce()
        assertTrue("primo OK", s.need("pl:101", 1_000))
        s.ok("pl:101", 1_300)
        assertFalse("secondo OK, stesso canale", s.need("pl:101", 6_000))
        assertTrue("altro canale", s.need("pl:102", 6_000))
    }

    @Test fun ilSiScade() {
        val s = StreamOnce(); s.ok("pl:101", 1_000)
        assertFalse(s.need("pl:101", 1_000 + StreamOnce.KEEP_MS - 1)); assertTrue(s.need("pl:101", 1_000 + StreamOnce.KEEP_MS))
        assertTrue("orologio tornato indietro: si richiede", s.need("pl:101", 500))
    }

    @Test fun ilNoNonSiRicorda() {
        val s = StreamOnce(); s.ok("pl:101", 1_000); s.no("pl:101")
        assertTrue(s.need("pl:101", 2_000))
        s.ok("pl:101", 3_000); s.no("pl:999")
        assertFalse("il no di un altro canale non tocca questo", s.need("pl:101", 4_000))
    }

    @Test fun areaRiservataSempre() {
        val s = StreamOnce(); s.ok("", 1_000)
        assertTrue(s.need("", 1_001))
    }
}
