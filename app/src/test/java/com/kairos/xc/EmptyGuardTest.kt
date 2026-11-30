package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lista vuota dal server ([EmptyGuard]): cosa si tiene, cosa si rifiuta e quando si riprova. */
class EmptyGuardTest {
    private val min = 60_000L

    @Test
    fun unaListaConDentroQualcosaSiPrendeSempre() {
        for (part in listOf("live", "vod", "series")) {
            assertEquals(EmptyGuard.Act.TAKE, EmptyGuard.decide(part, 9000, 8990, 0))
            assertEquals(EmptyGuard.Act.TAKE, EmptyGuard.decide(part, 0, 1, 0))
        }
    }

    @Test
    fun canaliVuotiEPrimaCeranoRestanoQuelliDiPrima() {
        // quante volte lo ripeta il server non conta: i canali che c'erano non si cancellano
        for (runs in 1..50) assertEquals(EmptyGuard.Act.KEEP_OLD, EmptyGuard.decide("live", 9000, 0, runs))
    }

    @Test
    fun canaliVuotiESenzaCanaliSiRiprovaPrestoPoiSiPrendePerVero() {
        for (runs in 1 until EmptyGuard.LIVE_EMPTY_OK) assertEquals(EmptyGuard.Act.RETRY_SOON, EmptyGuard.decide("live", 0, 0, runs))
        // linea davvero senza canali (solo film): dopo sei volte di fila si smette di insistere
        assertEquals(EmptyGuard.Act.TAKE, EmptyGuard.decide("live", 0, 0, EmptyGuard.LIVE_EMPTY_OK))
        assertEquals(EmptyGuard.Act.TAKE, EmptyGuard.decide("live", 0, 0, 99))
    }

    @Test
    fun filmESerieVuotiRestanoQuelliDiPrimaFinoAllaTerzaVolta() {
        for (part in listOf("vod", "series")) {
            assertEquals(EmptyGuard.Act.KEEP_OLD, EmptyGuard.decide(part, 4000, 0, 1))
            assertEquals(EmptyGuard.Act.KEEP_OLD, EmptyGuard.decide(part, 4000, 0, 2))
            assertEquals(EmptyGuard.Act.TAKE, EmptyGuard.decide(part, 4000, 0, 3))
            // non ce n'erano e non ne arrivano: niente da tenere, niente errore (molte linee non hanno serie)
            assertEquals(EmptyGuard.Act.TAKE, EmptyGuard.decide(part, 0, 0, 1))
        }
    }

    @Test
    fun senzaCanaliSiRiprovaPresto() {
        assertEquals(2 * min, EmptyGuard.waitMs(true, 1))
        assertEquals(5 * min, EmptyGuard.waitMs(true, 2))
        assertEquals(15 * min, EmptyGuard.waitMs(true, 3))
        assertEquals(30 * min, EmptyGuard.waitMs(true, 4))
        assertEquals(30 * min, EmptyGuard.waitMs(true, 40))
        // con i canali di prima ancora al loro posto non c'è fretta: mezz'ora, come sempre
        for (n in 1..5) assertEquals(30 * min, EmptyGuard.waitMs(false, n))
    }

    @Test
    fun leRigheDiImpostazioni() {
        assertEquals("il server ha mandato la lista dei canali vuota: restano i canali di prima", EmptyGuard.msg("live", true))
        assertEquals("il server ha mandato la lista dei film vuota: restano i film di prima", EmptyGuard.msg("vod", true))
        assertEquals("il server ha mandato la lista delle serie vuota: restano le serie di prima", EmptyGuard.msg("series", true))
        assertTrue(EmptyGuard.msg("live", false).contains("riprovo"))
    }
}
