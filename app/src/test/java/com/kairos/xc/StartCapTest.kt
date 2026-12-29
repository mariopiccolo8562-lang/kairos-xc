package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    /** 4.1.29: il canale non ha colpa se manca internet, se la VPN obbligatoria è giù, o se è l'app che riapre dopo un'attesa */
    @Test fun leAtteseNonSonoColpaDelCanale() {
        val s = java.io.File("src/main/java/com/kairos/xc/PlayerActivity.kt").readText()
        val cap = s.substringAfter("private fun checkCap() {").substringBefore("\n    }")
        assertTrue(cap.indexOf("(Net.type() == \"none\" || Vpns.gateClosed())) { capFrom = now; return }") in 1 until cap.indexOf("\"stop\" -> capStop"))
        for (r in listOf("private val netWaitR", "private val giveUpR")) {
            val b = s.substringAfter(r).substringBefore("\n    }")
            assertTrue(r, b.indexOf("capAgain(") in 1 until b.lastIndexOf("startUrl()"))
        }
        assertTrue("l'attesa del permesso prima di una riprova", s.contains("else if (retry) capAgain(other = pickOther)"))
        // tornata la rete dopo un'ora, il canale ha tutti i suoi secondi
        assertEquals("", StartCap.decide(1_000, false, false, 1_000)); assertEquals("stop", StartCap.decide(StartCap.CAP_MS, false, true, StartCap.CAP_MS))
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
