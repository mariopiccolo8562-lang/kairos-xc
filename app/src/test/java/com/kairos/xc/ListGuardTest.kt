package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lista vuota dal server ([ListGuard]): cosa si tiene, cosa si rifiuta e quando si riprova. */
class ListGuardTest {
    private val min = 60_000L

    @Test
    fun unaListaConDentroQualcosaSiPrendeSempre() {
        for (part in listOf("live", "vod", "series")) {
            assertEquals(ListGuard.Act.TAKE, ListGuard.decide(part, 9000, 8990, 0))
            assertEquals(ListGuard.Act.TAKE, ListGuard.decide(part, 0, 1, 0))
        }
    }

    @Test
    fun canaliVuotiEPrimaCeranoRestanoQuelliDiPrima() {
        // quante volte lo ripeta il server non conta: i canali che c'erano non si cancellano
        for (runs in 1..50) assertEquals(ListGuard.Act.KEEP_OLD, ListGuard.decide("live", 9000, 0, runs))
    }

    @Test
    fun canaliVuotiESenzaCanaliSiRiprovaPrestoPoiSiPrendePerVero() {
        for (runs in 1 until ListGuard.LIVE_EMPTY_OK) assertEquals(ListGuard.Act.RETRY_SOON, ListGuard.decide("live", 0, 0, runs))
        // linea davvero senza canali (solo film): dopo sei volte di fila si smette di insistere
        assertEquals(ListGuard.Act.TAKE, ListGuard.decide("live", 0, 0, ListGuard.LIVE_EMPTY_OK))
        assertEquals(ListGuard.Act.TAKE, ListGuard.decide("live", 0, 0, 99))
    }

    @Test
    fun filmESerieVuotiRestanoQuelliDiPrimaFinoAllaTerzaVolta() {
        for (part in listOf("vod", "series")) {
            assertEquals(ListGuard.Act.KEEP_OLD, ListGuard.decide(part, 4000, 0, 1))
            assertEquals(ListGuard.Act.KEEP_OLD, ListGuard.decide(part, 4000, 0, 2))
            assertEquals(ListGuard.Act.TAKE, ListGuard.decide(part, 4000, 0, 3))
            // non ce n'erano e non ne arrivano: niente da tenere, niente errore (molte linee non hanno serie)
            assertEquals(ListGuard.Act.TAKE, ListGuard.decide(part, 0, 0, 1))
        }
    }

    @Test
    fun senzaCanaliSiRiprovaPresto() {
        assertEquals(2 * min, ListGuard.waitMs(true, 1))
        assertEquals(5 * min, ListGuard.waitMs(true, 2))
        assertEquals(15 * min, ListGuard.waitMs(true, 3))
        assertEquals(30 * min, ListGuard.waitMs(true, 4))
        assertEquals(30 * min, ListGuard.waitMs(true, 40))
        // con i canali di prima ancora al loro posto non c'è fretta: mezz'ora, come sempre
        for (n in 1..5) assertEquals(30 * min, ListGuard.waitMs(false, n))
    }

    @Test
    fun leRigheDiImpostazioni() {
        assertEquals("il server ha mandato la lista dei canali vuota: restano i canali di prima", ListGuard.msg("live", true))
        assertEquals("il server ha mandato la lista dei film vuota: restano i film di prima", ListGuard.msg("vod", true))
        assertEquals("il server ha mandato la lista delle serie vuota: restano le serie di prima", ListGuard.msg("series", true))
        assertTrue(ListGuard.msg("live", false).contains("riprovo"))
    }
}
