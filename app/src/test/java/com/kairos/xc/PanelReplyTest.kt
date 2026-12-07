package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class PanelReplyTest {
    private val cloudflare404 = "<!DOCTYPE html><html><body><h1>There is nothing here yet</h1></body></html>"

    @Test fun paginaDErroreDiCloudflare_siProvanoLeRiserve() {
        assertTrue(PanelReply.broken(404, PanelReply.json(cloudflare404)))
    }

    @Test fun erroreDelServer_siProvanoLeRiserve() {
        assertTrue(PanelReply.broken(502, PanelReply.json("""{"error":"bad gateway"}""")))
        assertTrue(PanelReply.broken(200, PanelReply.json("")))
    }

    @Test fun rispostaDelPannello_ancheSeRifiuta_restaQui() {
        assertFalse(PanelReply.broken(200, PanelReply.json("""{"status":"active"}""")))
        assertFalse(PanelReply.broken(403, PanelReply.json("""{"status":"locked"}""")))
        assertFalse(PanelReply.broken(429, PanelReply.json("""{"error":"Troppe richieste"}""")))
    }

    @Test fun rispostaDiRiserva_soloSeDaPannello() {
        assertTrue(PanelReply.usable(200, PanelReply.json("""{"status":"pending"}""")))
        assertTrue(PanelReply.usable(403, PanelReply.json("""{"status":"locked"}""")))
        assertFalse(PanelReply.usable(404, PanelReply.json(cloudflare404)))
        assertFalse(PanelReply.usable(503, PanelReply.json("""{"error":"x"}""")))
        assertFalse(PanelReply.usable(0, PanelReply.json("""{"ok":true}""")))
    }

    @Test fun pingDelPannello() {
        assertTrue(PanelReply.isKairosPing(200, """{"ok":true,"service":"kairos","time":1}"""))
        assertFalse(PanelReply.isKairosPing(200, "OK"))
        assertFalse(PanelReply.isKairosPing(200, """{"ok":true}"""))
        assertFalse(PanelReply.isKairosPing(200, """{"service":"altro"}"""))
        assertFalse(PanelReply.isKairosPing(404, """{"service":"kairos"}"""))
        assertNull(PanelReply.json("non json"))
    }

    @Test fun rispostaTroppoGrande_siFermaSenzaEsaurireLaMemoria() {
        val ok = Capped(ByteArrayInputStream(ByteArray(1000) { 'a'.code.toByte() }), 1000).bufferedReader().use { it.readText() }
        assertEquals(1000, ok.length)
        try {
            Capped(ByteArrayInputStream(ByteArray(1001)), 1000).bufferedReader().use { it.readText() }
            fail("doveva fermarsi oltre il limite")
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().contains("troppo grande"))
        }
    }
}
