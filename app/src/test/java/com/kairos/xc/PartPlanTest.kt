package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** liste a pezzi: un pezzo mancato non ferma gli altri e si richiede una volta (14 dicembre 2026) */
class PartPlanTest {
    @Test fun unPezzoMancatoNonFermaGliAltri() {
        val p = PartPlan()
        assertFalse(p.skip("a")); p.ok("a")
        assertFalse(p.skip("a")); p.failed("a", 0, "vod", true)
        assertFalse("le serie si chiedono lo stesso", p.skip("a")); p.ok("a")
        assertEquals(listOf(0 to "vod"), p.retry())
        assertTrue("una volta sola", p.retry().isEmpty())
    }
    @Test fun serverMuto() {
        val p = PartPlan()
        p.skip("a"); p.failed("a", 0, "live", true); assertFalse(p.skip("a")); p.failed("a", 0, "vod", true)
        assertTrue("due errori di fila: basta", p.skip("a")); p.missed(0, "series")
        assertTrue("non ha mandato niente: si aspetta il giro dopo", p.retry().isEmpty())
        assertFalse("un altro server non c'entra", p.skip("b"))
    }
    @Test fun saltatoSiRecupera() {
        val p = PartPlan()
        p.skip("a"); p.ok("a"); p.skip("a"); p.failed("a", 0, "vod", true); p.failed("a", 0, "vod", true); assertTrue(p.skip("a")); p.missed(0, "series")
        assertEquals(listOf(0 to "vod", 0 to "series"), p.retry())
    }
}
