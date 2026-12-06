package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.5.0: cambio del segreto del dispositivo senza far cadere nessuno */
class RekeyTest {
    @Test fun soloConOkSiPassaAlNuovo() {
        assertEquals(Rekey.Outcome.COMMIT, Rekey.outcome(200, true))
        assertEquals(Rekey.Outcome.RETRY_SOON, Rekey.outcome(200, false))
        assertEquals(Rekey.Outcome.RETRY_SOON, Rekey.outcome(200, null))
    }

    @Test fun pannelloVecchioSiRiprovaDomaniETuttoRestaComEra() {
        assertEquals(Rekey.Outcome.RETRY_LATER, Rekey.outcome(404, null))
        assertEquals(Rekey.Outcome.RETRY_LATER, Rekey.outcome(405, null))
        assertEquals(Rekey.Outcome.RETRY_LATER, Rekey.outcome(400, null))
    }

    @Test fun segretoVecchioNonRiconosciutoNonSiToccaNiente() {
        assertEquals(Rekey.Outcome.KEEP_OLD, Rekey.outcome(403, false))
        assertEquals(Rekey.Outcome.KEEP_OLD, Rekey.outcome(401, null))
    }

    @Test fun reteGiuSiRiprovaTraUnOra() {
        assertEquals(Rekey.Outcome.RETRY_SOON, Rekey.outcome(0, null))
        assertEquals(Rekey.Outcome.RETRY_SOON, Rekey.outcome(429, null))
        assertEquals(Rekey.Outcome.RETRY_SOON, Rekey.outcome(503, null))
        val now = 1_000_000L
        assertEquals(now + Rekey.SOON_MS, Rekey.nextAt(Rekey.Outcome.RETRY_SOON, now))
        assertEquals(now + Rekey.LATER_MS, Rekey.nextAt(Rekey.Outcome.RETRY_LATER, now))
        assertEquals(0L, Rekey.nextAt(Rekey.Outcome.COMMIT, now))
        assertTrue(Rekey.due(0L, now))
        assertFalse(Rekey.due(now + 1, now))
    }

    @Test fun formatoDelSegretoComeLoVuoleIlPannello() {
        assertTrue(Rekey.validSecret("A".repeat(43)))
        assertTrue(Rekey.validSecret("abc-DEF_019" + "x".repeat(32)))
        assertFalse(Rekey.validSecret("corto"))
        assertFalse(Rekey.validSecret("a".repeat(101)))
        assertFalse(Rekey.validSecret("a".repeat(31) + "="))
    }
}
