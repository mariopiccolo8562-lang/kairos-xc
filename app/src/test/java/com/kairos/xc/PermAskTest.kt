package com.kairos.xc

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Il permesso «Installa app sconosciute» l'app non lo chiede più per sé quando c'è il Kairos Store (1 dicembre 2026). */
class PermAskTest {
    private val day = 86_400_000L
    private val now = 100 * day

    @Test fun conLoStoreNonSiChiedeMai() {
        assertFalse(PermAsk.due(false, true, 0L, now))
        assertFalse(PermAsk.due(false, true, now - 30 * day, now))
    }

    @Test fun senzaPermessoSiChiedeSempreMaNessunoRestaFuori() {
        assertTrue(PermAsk.due(false, false, 0L, now, 0)); assertTrue(PermAsk.due(false, false, 0L, now, 2))
        assertFalse(PermAsk.due(false, false, 0L, now, 3))
    }

    @Test fun senzaQuellaSchermataSiAspettaUnaSettimana() {
        assertTrue(PermAsk.due(false, false, 0L, now))
        assertFalse(PermAsk.due(false, false, now - 6 * day, now))
        assertTrue(PermAsk.due(false, false, now - 8 * day, now))
    }

    @Test fun chiHaGiaIlPermessoNonVedeNiente() {
        assertFalse(PermAsk.due(true, false, 0L, now))
        assertFalse(PermAsk.due(true, true, 0L, now))
    }
}
