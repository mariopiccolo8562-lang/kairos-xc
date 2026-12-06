package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException
import java.net.UnknownServiceException

/** 3.5.0: niente chiaro. Indirizzi senza schema → https; http → https salvo «allowHttp»; redirect verso http rifiutati */
class NetPolicyTest {
    @Test fun senzaSchemaDiventaHttps() {
        assertEquals("https://linea.example", NetPolicy.fix("linea.example", allowHttp = false))
        assertEquals("https://linea.example", NetPolicy.fix(" linea.example:8080 ", allowHttp = false))
        assertEquals("https://linea.example", NetPolicy.fix("linea.example:8080", allowHttp = true)) // senza schema mai in chiaro
        assertEquals("https://203.0.113.10", NetPolicy.fix("203.0.113.10:8080", allowHttp = false))
        assertEquals("", NetPolicy.fix("  ", allowHttp = false))
    }

    @Test fun httpSenzaPermessoSaleAHttpsSenzaLaPortaDelChiaro() {
        assertEquals("https://linea.example/get.php?username=u&password=p", NetPolicy.fix("http://linea.example:8080/get.php?username=u&password=p", allowHttp = false))
        assertEquals("https://linea.example/live/u/p/1.ts", NetPolicy.fix("http://linea.example:80/live/u/p/1.ts", allowHttp = false))
        assertEquals("https://linea.example:8443/a", NetPolicy.fix("http://linea.example:8443/a", allowHttp = false)) // porta non del chiaro: resta
        assertEquals("https://[2001:db8::1]/a", NetPolicy.upgrade("http://[2001:db8::1]:8080/a")) // IPv6 con la porta del chiaro
        assertEquals("https://[2001:db8::1]/a", NetPolicy.upgrade("http://[2001:db8::1]/a")) // IPv6 senza porta: i due punti dentro le parentesi non sono una porta
    }

    @Test fun httpConPermessoDelPannelloResta() {
        val u = "http://linea.example:8080/live/u/p/1.ts"
        assertEquals(u, NetPolicy.fix(u, allowHttp = true))
        // ma il chiaro passa davvero solo dove il sistema non lo blocca (Android 5.1)
        assertTrue(NetPolicy.clearPossible(allowHttp = true, sdk = 22))
        assertFalse(NetPolicy.clearPossible(allowHttp = true, sdk = 23))
        assertFalse(NetPolicy.clearPossible(allowHttp = false, sdk = 22))
    }

    @Test fun httpsNonSiTocca() {
        val u = "https://linea.example:8443/xmltv.php?username=u"
        assertEquals(u, NetPolicy.fix(u, allowHttp = false))
        assertEquals(u, NetPolicy.fix(u, allowHttp = true))
        assertEquals(u, NetPolicy.upgrade(u))
    }

    @Test fun ilValoreDiSerieEIlCampoDelPannello() {
        // senza pannello (o pannello che non manda «allowHttp»): solo https
        NetPolicy.allowHttp = false
        assertEquals("https://linea.example/a", NetPolicy.fix("http://linea.example:8080/a"))
        NetPolicy.allowHttp = true
        assertEquals("http://linea.example:8080/a", NetPolicy.fix("http://linea.example:8080/a")) // Playlist.fixUrl delega qui
        NetPolicy.allowHttp = false
    }

    @Test fun redirectDaHttpsAHttpRifiutato() {
        assertFalse(NetPolicy.redirectOk("https://linea.example/lista.m3u", "http://cdn.example/lista.m3u"))
        assertTrue(NetPolicy.redirectOk("https://linea.example/lista.m3u", "https://cdn.example/lista.m3u"))
        assertTrue(NetPolicy.redirectOk("http://linea.example/a", "https://linea.example/a")) // salire va bene
        assertTrue(NetPolicy.redirectOk("http://linea.example/a", "http://linea.example/b"))
    }

    @Test fun erroreDelChiaroEDelDns() {
        assertTrue(NetPolicy.cleartextError(IOException("x", UnknownServiceException("CLEARTEXT communication to linea.example not permitted by network security policy"))))
        assertTrue(NetPolicy.cleartextError(IOException("Cleartext HTTP traffic to linea.example not permitted")))
        assertFalse(NetPolicy.cleartextError(IOException("Unable to connect")))
        assertFalse(NetPolicy.cleartextError(null))
        assertTrue(NetPolicy.dnsError(IOException("x", UnknownHostException("linea.example"))))
        assertFalse(NetPolicy.dnsError(IOException("timeout")))
    }

    @Test fun nomeDelServer() {
        assertEquals("linea.example", NetPolicy.hostOf("http://linea.example:8080/live/u/p/1.ts"))
        assertEquals("linea.example", NetPolicy.hostOf("https://u:p@linea.example/a"))
        assertEquals("[2001:db8::1]", NetPolicy.hostOf("http://[2001:db8::1]:8080/a"))
        assertEquals("linea.example", NetPolicy.hostOf("linea.example"))
    }

    @Test fun ilMessaggioAlClienteEChiaroEInItaliano() {
        assertTrue(NetPolicy.CLEAR_MSG.contains("https"))
        assertTrue(NetPolicy.CLEAR_MSG.contains("fornitore"))
    }
}
