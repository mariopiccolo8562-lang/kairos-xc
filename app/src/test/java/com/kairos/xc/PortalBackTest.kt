package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.6.17: prova di nascosto del DNS principale prima di tornarci. Indirizzi inventati. */
class PortalBackTest {
    private val m = "http://server.esempio:8080"
    private val r1 = "http://nuovo.server.tv:8080"
    private val r2 = "http://altro.server.test:8080"
    private val c = listOf(m, r1, r2)
    private fun pl() = Playlist("pl-a", "A", "xtream", "", m, "u", "p", "", alts = listOf(r1, r2), mode = "auto")

    @Test fun pausaFinitaMaNonRiprovato() {
        assertFalse(PortalBack.waiting(0L, 1_000L)) // mai in pausa o già riprovato
        assertFalse(PortalBack.waiting(2_000L, 1_000L)) // ancora in pausa
        assertTrue(PortalBack.waiting(1_000L, 1_000L)) // pausa finita: da riprovare
    }

    @Test fun siRiprovanoSoloIDnsPrimaDiQuelloInUso() {
        val until = mapOf(m to 500L, r1 to 0L, r2 to 500L)
        assertEquals(listOf(m), PortalBack.due(c, r1, { until[it] ?: 0L }, 1_000L)) // sulla riserva 1: si riprova il principale
        assertEquals(listOf(m, r2), PortalBack.due(c, r2, { until[it] ?: 0L }, 1_000L))
        assertEquals(emptyList<String>(), PortalBack.due(c, m, { 0L }, 1_000L)) // sul principale buono: niente
    }

    @Test fun principaleRispondeTornaBuonoAltrimentiAltriTrentaMinuti() {
        val ok = mutableListOf<String>(); val again = mutableListOf<String>()
        fun run(answers: Boolean) = PortalBack.tick(
            listOf(pl()), now = 1_000L, probe = { _, _ -> answers }, cands = { c }, host = { r1 },
            until = { if (it == m) 500L else 0L }, ok = { ok += it }, again = { again += it }, eligible = { true },
        )
        assertEquals(1, run(true)); assertEquals(listOf(m), ok); assertTrue(again.isEmpty())
        assertEquals(0, run(false)); assertEquals(listOf(m), again)
    }

    @Test fun nienteProveSeNonServe() {
        var probes = 0
        val n = PortalBack.tick(
            listOf(pl()), now = 1_000L, probe = { _, _ -> probes++; true }, cands = { c }, host = { m },
            until = { 0L }, ok = {}, again = {}, eligible = { true },
        )
        assertEquals(0, n); assertEquals(0, probes) // sul principale e nessuno da riprovare: nessuna richiesta
        PortalBack.tick(listOf(pl()), now = 1_000L, probe = { _, _ -> probes++; true }, cands = { c }, host = { r1 },
            until = { 500L }, ok = {}, again = {}, eligible = { false }) // «Sempre il principale» / rotazione: non si tocca
        assertEquals(0, probes)
    }
}
