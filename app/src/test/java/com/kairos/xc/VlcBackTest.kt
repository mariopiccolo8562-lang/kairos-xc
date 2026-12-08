package com.kairos.xc

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 3.5.2: un canale che va solo in VLC deve poter tornare a VLC (prima bloccato per tutta la sessione) */
class VlcBackTest {
    @Before fun pulito() = VlcBack.clear()

    @Test fun laPrimaVoltaSi() { assertTrue(VlcBack.allowed("live:pl:1", 1_000L)) }

    @Test fun dopoUnRitornoFallitoUnaPausaPoiDiNuovoSi() {
        VlcBack.failed("live:pl:1", 10_000L)
        assertFalse("subito dopo: niente ping-pong", VlcBack.allowed("live:pl:1", 10_000L + 60_000L))
        assertTrue("altro canale", VlcBack.allowed("live:pl:2", 10_000L + 60_000L))
        assertTrue("dopo 3 minuti si torna a VLC", VlcBack.allowed("live:pl:1", 10_000L + VlcBack.FAIL_MS))
    }

    @Test fun usciteNormaliNonBloccano() {
        VlcBack.failed("movie:pl:7", 5_000L)
        VlcBack.ok("movie:pl:7")
        assertTrue(VlcBack.allowed("movie:pl:7", 6_000L))
    }

    @Test fun orologioRipartito() {
        VlcBack.failed("live:pl:1", 500_000L)
        assertTrue(VlcBack.allowed("live:pl:1", 1_000L))
    }

    /** niente giro senza fine ExoPlayer → VLC → ExoPlayer durante i tentativi automatici, anche dopo 3 minuti */
    @Test fun tentativiAutomaticiMaiDiNuovoVlc() {
        VlcBack.failed("live:pl:1", 10_000L)
        assertFalse(VlcBack.allowed("live:pl:1", 10_000L + VlcBack.FAIL_MS + 60_000L, autoRetry = true))
        assertTrue("canale senza ritorni falliti", VlcBack.allowed("live:pl:2", 20_000L, autoRetry = true))
        assertTrue("dopo OK del cliente (niente autoRetry) e 3 minuti sì", VlcBack.allowed("live:pl:1", 10_000L + VlcBack.FAIL_MS))
    }
}
