package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Test

/** 4.0.7: al massimo 15 secondi dalla scelta del canale, prima un'altra versione e poi «Canale non disponibile» */
class StartCapTest {
    @Test fun nonParte() {
        // 4.1.11: come la Kairos Pro, 6 e 12 secondi
        assertEquals("", StartCap.decide(5_000, false, false, 5_000))
        assertEquals("other", StartCap.decide(6_000, false, false, 6_000))
        assertEquals("", StartCap.decide(10_000, false, true, 2_000))
        assertEquals("stop", StartCap.decide(12_000, false, true, 3_000))
        assertEquals("stop", StartCap.decide(15_000, false, true, 9_000))
        assertEquals("stop", StartCap.decide(15_000, false, false, 0))
    }

    @Test fun partitoSoloConUnaImmagine() {
        assertEquals(true, StartCap.shown(true, true, true))
        assertEquals("4.1.3: pronto ma nessuna immagine non è partito", false, StartCap.shown(false, true, true))
        assertEquals("tracce non ancora note", false, StartCap.shown(false, true, null))
        assertEquals("radio: pronta e senza video", true, StartCap.shown(false, true, false))
        assertEquals(false, StartCap.shown(false, false, false))
    }

    @Test fun partitoPoiFermo() {
        assertEquals("", StartCap.decide(600_000, true, false, 0))
        assertEquals("", StartCap.decide(600_000, true, false, 5_000))
        assertEquals("other", StartCap.decide(600_000, true, false, 6_000))
        assertEquals("", StartCap.decide(600_000, true, true, 11_000))
        assertEquals("stop", StartCap.decide(600_000, true, false, 12_000))
    }
}

/** 4.0.8: un canale UHD che non va passa prima al FHD dello stesso canale */
class VariantFirstTest {
    private val v = listOf(VariantPick.V(1, 4, true), VariantPick.V(2, 4, false), VariantPick.V(3, 3, true), VariantPick.V(4, 3, false), VariantPick.V(5, 2, false))
    @Test fun uhdPassaAlFhd() {
        assertEquals(4L, VariantPick.firstTry(v, 1, 4, true, emptySet()))
        assertEquals(3L, VariantPick.firstTry(v, 1, 4, true, setOf(4L)))
    }
    @Test fun gliAltriComePrima() {
        assertEquals(VariantPick.other(v, 4, 3, false, emptySet()), VariantPick.firstTry(v, 4, 3, false, emptySet()))
    }
}
