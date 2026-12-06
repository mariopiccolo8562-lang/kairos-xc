package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Candidato automatico https:443 dello stesso server quando l'indirizzo è http:8080 (6 dicembre 2026). Indirizzi inventati. */
class PortalCandsTest {
    @Test fun gemelloHttps() {
        assertEquals("https://server.example", PortalCands.httpsTwin("http://server.example:8080"))
        assertEquals("https://203.0.113.10", PortalCands.httpsTwin("http://203.0.113.10:8080"))
        assertNull("già https", PortalCands.httpsTwin("https://server.example"))
        assertNull(PortalCands.httpsTwin("non è un indirizzo"))
        assertEquals("", PortalCands.hostOf("ftp://x"))
    }

    @Test fun ilGemelloVaInCodaAiServerDelPannello() {
        val c = PortalCands.complete(listOf("http://server.example:8080", "http://riserva.example:8080"))
        assertEquals(listOf("http://server.example:8080", "http://riserva.example:8080", "https://server.example", "https://riserva.example"), c)
    }

    @Test fun nienteGemelloSeIlPannelloLoDaGia() {
        val c = PortalCands.complete(listOf("http://server.example:8080", "https://server.example"))
        assertEquals(listOf("http://server.example:8080", "https://server.example"), c)
        // porta 443 scritta per esteso: è lo stesso server
        assertEquals(2, PortalCands.complete(listOf("http://server.example:8080", "https://server.example:443")).size)
    }

    @Test fun soloPerLaPorta8080ConIlChiaroPermesso() {
        assertEquals(listOf("http://server.example:2095"), PortalCands.complete(listOf("http://server.example:2095")))
        assertEquals(listOf("http://server.example"), PortalCands.complete(listOf("http://server.example")))
    }

    @Test fun chiaroVietatoRestanoSoloGliHttps() {
        // politica «niente chiaro» del pannello: gli http escono, i gemelli (di tutti gli http) e gli https restano, senza doppioni
        val c = PortalCands.complete(listOf("http://server.example:8080", "http://198.51.100.7:2095", "https://altro.example"), cleartextOk = false)
        assertEquals(listOf("https://altro.example", "https://server.example", "https://198.51.100.7"), c)
        // solo http: il gemello https è l'unico candidato
        assertEquals(listOf("https://server.example"), PortalCands.complete(listOf("http://server.example:8080"), cleartextOk = false))
    }

    @Test fun chiaveDiConfronto() {
        assertEquals(PortalCands.key("http://Server.Example:80/"), PortalCands.key("http://server.example"))
        assertEquals(PortalCands.key("https://server.example:443"), PortalCands.key("https://server.example"))
        assert(PortalCands.key("http://server.example:8080") != PortalCands.key("https://server.example")) { "http:8080 e https:443 sono due server diversi" }
        assert(PortalCands.key("http://server.example") != PortalCands.key("https://server.example")) { "lo schema conta" }
    }

    @Test fun doppioniEVuoti() {
        assertEquals(listOf("http://server.example:8080", "https://server.example"), PortalCands.complete(listOf("http://server.example:8080", "", "http://SERVER.example:8080/")))
    }
}
