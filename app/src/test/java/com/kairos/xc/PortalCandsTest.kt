package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

/** Server candidati di una playlist; dalla 3.5.2 il gemello https:443 non è più una riserva in «auto». Indirizzi inventati. */
class PortalCandsTest {
    @Test fun gemelloHttps() {
        assertEquals("https://server.example", PortalCands.httpsTwin("http://server.example:8080"))
        assertEquals("https://203.0.113.10", PortalCands.httpsTwin("http://203.0.113.10:8080"))
        assertNull("già https", PortalCands.httpsTwin("https://server.example"))
        assertNull(PortalCands.httpsTwin("non è un indirizzo"))
        assertEquals("", PortalCands.hostOf("ftp://x"))
    }

    /** 3.5.2: in «auto» il gemello https:443 non entra mai fra i server di riserva */
    @Test fun inAutoNienteGemelloFraLeRiserve() {
        val c = PortalCands.complete(listOf("http://server.example:8080", "http://riserva.example:8080"))
        assertEquals(listOf("http://server.example:8080", "http://riserva.example:8080"), c)
        assertEquals(listOf("http://server.example:8080"), PortalCands.complete(listOf("http://server.example:8080"), cleartextOk = true))
        assertEquals(listOf("http://server.example:2095"), PortalCands.complete(listOf("http://server.example:2095")))
        assertEquals(listOf("http://server.example"), PortalCands.complete(listOf("http://server.example")))
    }

    @Test fun unHttpsScrittoDalPannelloResta() {
        val c = PortalCands.complete(listOf("http://server.example:8080", "https://server.example"))
        assertEquals(listOf("http://server.example:8080", "https://server.example"), c)
        assertEquals(2, PortalCands.complete(listOf("http://server.example:8080", "https://server.example:443")).size)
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
        assertEquals(listOf("http://server.example:8080"), PortalCands.complete(listOf("http://server.example:8080", "", "http://SERVER.example:8080/")))
    }

    /** 3.5.2: una scelta salvata che è il gemello https (3.5.0/3.5.1) si scarta all'avvio */
    @Test fun sceltaGemelloSalvataSiScarta() {
        val dato = listOf("http://server.example:8080", "http://riserva.example:8080")
        assertTrue(PortalCands.staleTwin(dato, "https://server.example", cleartextOk = true))
        assertTrue(PortalCands.staleTwin(dato, "https://riserva.example:443", cleartextOk = true))
        assertFalse("server del pannello", PortalCands.staleTwin(dato, "http://riserva.example:8080", cleartextOk = true))
        assertFalse("https scritto dal pannello", PortalCands.staleTwin(dato + "https://server.example", "https://server.example", cleartextOk = true))
        assertFalse("https di un altro host", PortalCands.staleTwin(dato, "https://altro.example", cleartextOk = true))
        assertFalse("nessuna scelta", PortalCands.staleTwin(dato, "", cleartextOk = true))
        assertFalse("«Solo https»: lì il gemello è il server", PortalCands.staleTwin(dato, "https://server.example", cleartextOk = false))
    }
}
