package com.kairos.xc

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.SocketTimeoutException

/** «Prova le strade»: la parte senza rete (lettura delle risposte e codici per il pannello). Indirizzi solo finti (*.test) */
class StradeTest {
    @Test fun status() {
        assertEquals("200", Strade.statusOf("HTTP/1.1 200 OK\r\nX: y\r\n\r\n"))
        assertEquals("403", Strade.statusOf("HTTP/1.0 403 Forbidden\r\n\r\n"))
        assertEquals(null, Strade.statusOf("garbage"))
    }

    @Test fun redirect() {
        val h = "HTTP/1.1 302 Found\r\nLocation: http://altro.server.test:8080/live/a/b/1.ts\r\n\r\n"
        assertEquals("http://altro.server.test:8080/live/a/b/1.ts", Strade.locationHost(h, "server.esempio.test"))
        assertEquals("", Strade.locationHost("HTTP/1.1 302 Found\r\nLocation: http://server.esempio.test/x\r\n\r\n", "server.esempio.test"))
        assertEquals("", Strade.locationHost("HTTP/1.1 302 Found\r\nLocation: /relativo\r\n\r\n", "server.esempio.test"))
        assertEquals("", Strade.locationHost("HTTP/1.1 200 OK\r\nLocation: http://altro.test/\r\n\r\n", "server.esempio.test"))
    }

    @Test fun classify() {
        assertEquals(Strade.CUT, Strade.classify(java.io.IOException("reset"), connected = true))
        assertEquals(Strade.REFUSED, Strade.classify(ConnectException("Connection refused"), connected = false))
        assertEquals(Strade.TIMEOUT, Strade.classify(SocketTimeoutException("connect timed out"), connected = false))
    }

    @Test fun ok() {
        assertTrue(Strade.ok("200")); assertTrue(Strade.ok("302"))
        assertFalse(Strade.ok("403")); assertFalse(Strade.ok("T")); assertFalse(Strade.ok("-"))
    }

    @Test fun hosts() {
        val a = JSONObject("""{"h":[["pl1","http://server.esempio.test:8080/"],["pl2","ftp://no.test"],["","http://x.test"]]}""")
        assertEquals(mapOf("pl1" to "http://server.esempio.test:8080"), Strade.hostsOf(a))
        assertEquals(emptyMap<String, String>(), Strade.hostsOf(null))
    }

    @Test fun encodeShortNoAddresses() {
        val r = Strade.Res(orig = true).apply {
            sysN = 2; dohN = 2; same = true
            apiSys = Strade.Hit("T"); apiDoh = Strade.Hit("200", 3); mode = "C"
            ts = listOf(Strade.Hit("200", 512), Strade.Hit("200", 510), Strade.Hit("403"), Strade.Hit("X"))
            hls = Strade.Hit("200", 2); tls443 = "K"
        }
        val s = Strade.encode(r)
        assertTrue(s.length < 200)
        val j = JSONObject(s)
        assertEquals(1, j.getInt("o")); assertEquals("T", j.getJSONArray("a").getString(0)); assertEquals("C", j.getString("m"))
        assertEquals(4, j.getJSONArray("t").length()); assertEquals("K", j.getString("s"))
        assertFalse(s.contains("esempio") || s.contains("http"))
        assertEquals("nolinea", JSONObject(Strade.encode(Strade.Res(noLine = true))).getString("e"))
    }
}
