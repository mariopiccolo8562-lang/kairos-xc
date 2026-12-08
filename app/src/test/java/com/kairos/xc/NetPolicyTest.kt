package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.net.UnknownServiceException
import javax.net.ssl.SSLHandshakeException

/**
 * 3.5.0, 6 dicembre 2026 (sera). «auto» (di serie): http resta, https se il server lo ha valido (scelta in [NetPolicy.pick]);
 * «solo https» (`httpsOnly` dal pannello): tutto in https come prima; pannello e aggiornamenti mai in http.
 */
class NetPolicyTest {
    @Test fun soloHttpsSenzaSchemaDiventaHttps() {
        assertEquals("https://linea.example", NetPolicy.fix("linea.example", httpsOnly = true))
        assertEquals("https://linea.example", NetPolicy.fix(" linea.example:8080 ", httpsOnly = true))
        assertEquals("https://203.0.113.10", NetPolicy.fix("203.0.113.10:8080", httpsOnly = true))
        assertEquals("", NetPolicy.fix("  ", httpsOnly = true))
    }

    @Test fun autoSenzaSchemaDiventaHttpConLaPorta() {
        // senza schema: http://… e poi a ogni richiesta si prova prima il gemello https ([pick])
        assertEquals("http://linea.example:8080", NetPolicy.fix(" linea.example:8080 ", httpsOnly = false))
        assertEquals("http://203.0.113.10:8080", NetPolicy.fix("203.0.113.10:8080", httpsOnly = false))
        assertEquals("https://linea.example", NetPolicy.pick(NetPolicy.fix("linea.example:8080", httpsOnly = false), verdict = true, httpsOnly = false))
        assertEquals("http://linea.example:8080", NetPolicy.pick(NetPolicy.fix("linea.example:8080", httpsOnly = false), verdict = false, httpsOnly = false))
        assertEquals("", NetPolicy.fix("  ", httpsOnly = false))
    }

    @Test fun soloHttpsHttpSaleAHttpsSenzaLaPortaDelChiaro() {
        assertEquals("https://linea.example/get.php?username=u&password=p", NetPolicy.fix("http://linea.example:8080/get.php?username=u&password=p", httpsOnly = true))
        assertEquals("https://linea.example/live/u/p/1.ts", NetPolicy.fix("http://linea.example:80/live/u/p/1.ts", httpsOnly = true))
        assertEquals("https://linea.example:8443/a", NetPolicy.fix("http://linea.example:8443/a", httpsOnly = true)) // porta non del chiaro: resta
        assertEquals("https://[2001:db8::1]/a", NetPolicy.upgrade("http://[2001:db8::1]:8080/a")) // IPv6 con la porta del chiaro
        assertEquals("https://[2001:db8::1]/a", NetPolicy.upgrade("http://[2001:db8::1]/a")) // IPv6 senza porta: i due punti dentro le parentesi non sono una porta
    }

    @Test fun autoHttpRestaComeLoDaIlPannello() {
        val u = "http://linea.example:8080/live/u/p/1.ts"
        assertEquals(u, NetPolicy.fix(u, httpsOnly = false))
    }

    @Test fun autoSceltaDellIndirizzo() {
        val u = "http://linea.example:8080/player_api.php?username=u&password=p"
        // https valido → il gemello sulla 443; non valido o non ancora provato → l'http del pannello, porta compresa
        assertEquals("https://linea.example/player_api.php?username=u&password=p", NetPolicy.pick(u, verdict = true, httpsOnly = false))
        assertEquals(u, NetPolicy.pick(u, verdict = false, httpsOnly = false))
        assertEquals(u, NetPolicy.pick(u, verdict = null, httpsOnly = false))
        // con «solo https» pick non tocca niente (l'indirizzo è già passato da fix)
        assertEquals(u, NetPolicy.pick(u, verdict = true, httpsOnly = true))
    }

    @Test fun httpsNonScendeMaiAHttp() {
        val u = "https://linea.example:8443/xmltv.php?username=u"
        assertEquals(u, NetPolicy.fix(u, httpsOnly = false))
        assertEquals(u, NetPolicy.fix(u, httpsOnly = true))
        assertEquals(u, NetPolicy.upgrade(u))
        for (v in listOf(true, false, null)) for (only in listOf(true, false)) assertEquals(u, NetPolicy.pick(u, v, only))
    }

    @Test fun ilValoreDiSerieEAutoEIlCampoDelPannello() {
        // senza pannello (o pannello che non manda «httpsOnly»): «auto»
        NetPolicy.httpsOnly = false
        assertEquals("http://linea.example:8080/a", NetPolicy.fix("http://linea.example:8080/a")) // Playlist.fixUrl delega qui
        NetPolicy.httpsOnly = true
        assertEquals("https://linea.example/a", NetPolicy.fix("http://linea.example:8080/a"))
        NetPolicy.httpsOnly = false
        // il vecchio «allowHttp» non decide più niente
        NetPolicy.allowHttp = false
        assertEquals("http://linea.example:8080/a", NetPolicy.fix("http://linea.example:8080/a"))
        NetPolicy.allowHttp = true
        assertEquals("http://linea.example:8080/a", NetPolicy.fix("http://linea.example:8080/a"))
        NetPolicy.allowHttp = false
    }

    @Test fun pannelloEAggiornamentiMaiInChiaro() {
        // strict = pannello, aggiornamenti, rekey: il chiaro non passa in nessuna modalità
        assertFalse(NetPolicy.clearOk(strict = true, httpsOnly = false))
        assertFalse(NetPolicy.clearOk(strict = true, httpsOnly = true))
        assertFalse(NetPolicy.redirectOk("https://pannello.example/api/player/register", "http://pannello.example/x", NetPolicy.clearOk(strict = true, httpsOnly = false)))
        assertFalse(NetPolicy.redirectOk("https://dl.example/get/xc.apk", "http://cdn.example/xc.apk", NetPolicy.clearOk(strict = true, httpsOnly = false)))
        // gli indirizzi stessi: solo https (PanelHosts, UpdFeed)
        assertFalse(PanelHosts.allowed("http://pannello.example", listOf("pannello.example")))
        assertTrue(PanelHosts.allowed("https://pannello.example", listOf("pannello.example")))
        assertFalse(UpdFeed.valid(30500, "http://dl.example/get/xc.apk"))
        assertEquals(emptyList<String>(), UpdFeed.bases("http://dl.example"))
        assertFalse(UpdFeed.apkUrls("http://dl.example/get/xc.apk", "https://dl.example", "xc").any { it.startsWith("http://") })
    }

    @Test fun lineeIlChiaroPassaSoloInAuto() {
        assertTrue(NetPolicy.clearOk(strict = false, httpsOnly = false))
        assertFalse(NetPolicy.clearOk(strict = false, httpsOnly = true))
    }

    @Test fun redirectDaHttpsAHttp() {
        // «solo https» e pannello: rifiutato
        assertFalse(NetPolicy.redirectOk("https://linea.example/lista.m3u", "http://cdn.example/lista.m3u"))
        assertFalse(NetPolicy.redirectOk("https://linea.example/lista.m3u", "http://cdn.example/lista.m3u", clearOk = false))
        // «auto», server delle linee: si segue (bilanciatori dei fornitori in http)
        assertTrue(NetPolicy.redirectOk("https://linea.example/lista.m3u", "http://198.51.100.7:8080/lista.m3u", clearOk = true))
        assertTrue(NetPolicy.redirectOk("https://linea.example/lista.m3u", "https://cdn.example/lista.m3u"))
        assertTrue(NetPolicy.redirectOk("http://linea.example/a", "https://linea.example/a")) // salire va bene
        assertTrue(NetPolicy.redirectOk("http://linea.example/a", "http://linea.example/b"))
    }

    @Test fun rispostaDelGemelloHttps() {
        // prima prova: 400 (certificato cliente), 404 (altro sito sulla 443), 5xx, 495-497 → https non valido
        assertFalse(NetPolicy.httpsAnswer(400, first = true))
        assertFalse(NetPolicy.httpsAnswer(404, first = true))
        assertFalse(NetPolicy.httpsAnswer(502, first = true))
        assertFalse(NetPolicy.httpsAnswer(496, first = true))
        assertTrue(NetPolicy.httpsAnswer(200, first = true))
        assertTrue(NetPolicy.httpsAnswer(302, first = true))
        assertTrue(NetPolicy.httpsAnswer(401, first = true)) // credenziali sbagliate: risponde davvero, anche in http sarebbe uguale
        assertTrue(NetPolicy.httpsAnswer(403, first = true))
        // «No required SSL certificate was sent» vale sempre come «no», anche dopo
        assertFalse(NetPolicy.httpsAnswer(400, first = false, body = "<center>No required SSL certificate was sent</center>"))
        assertTrue(NetPolicy.httpsAnswer(404, first = false))
        // pagina web al posto delle API Xtream, di una M3U o di una guida: per tutti i percorsi (dopo le revisioni, non solo .php)
        assertTrue(NetPolicy.wrongPage("http://linea.example:8080/player_api.php?username=u", "text/html; charset=UTF-8"))
        assertFalse(NetPolicy.wrongPage("http://linea.example:8080/player_api.php?username=u", "application/json"))
        assertTrue(NetPolicy.wrongPage("http://linea.example:8080/lista.m3u", "text/html"))
        assertFalse(NetPolicy.wrongPage("http://linea.example:8080/lista.m3u", "audio/x-mpegurl"))
        assertFalse(NetPolicy.wrongPage("http://linea.example:8080/get.php", null))
        // risposta buona per Http.open (liste, API, guide)
        assertTrue(NetPolicy.lineAnswer("http://linea.example:8080/player_api.php", 200, "application/json"))
        assertFalse(NetPolicy.lineAnswer("http://linea.example:8080/player_api.php", 404, "application/json"))
        assertFalse(NetPolicy.lineAnswer("http://linea.example:8080/player_api.php", 200, "text/html"))
        assertFalse(NetPolicy.lineAnswer("http://linea.example:8080/xmltv.php", 502, null))
    }

    @Test fun provaDellaRadiceEPiuStretta() {
        // un sito o un CDN valido sulla 443 (pagina 200/403, redirect con pagina) non dice niente dell'Xtream sulla 8080
        assertNull(NetPolicy.rootAnswer(200, "text/html; charset=utf-8"))
        assertNull(NetPolicy.rootAnswer(403, "text/html"))
        assertNull(NetPolicy.rootAnswer(404, "application/json"))
        assertNull(NetPolicy.rootAnswer(502, null))
        // risposta vera, non pagina web: valido
        assertEquals(true, NetPolicy.rootAnswer(200, "application/json"))
        assertEquals(true, NetPolicy.rootAnswer(401, null))
        // certificato: no chiaro
        assertEquals(false, NetPolicy.rootAnswer(496, "text/html"))
        assertEquals(false, NetPolicy.rootAnswer(400, "text/html", "<center>No required SSL certificate was sent</center>"))
        assertNull(NetPolicy.rootAnswer(400, "text/html", "Bad Request"))
        // errori: il TLS dice «no»
        assertEquals(false, NetPolicy.rootError(SSLHandshakeException("autofirmato")))
        assertEquals(false, NetPolicy.rootError(IOException("x", SSLHandshakeException("altro nome"))))
        // 3.5.2: la 443 che rifiuta o non risponde si ricorda «no»
        assertEquals(false, NetPolicy.rootError(ConnectException("443 chiusa")))
        assertEquals(false, NetPolicy.rootError(java.net.SocketTimeoutException("lenta")))
        assertEquals(false, NetPolicy.rootError(IOException("x", ConnectException("Connection refused"))))
        // nome non trovato o rete assente: non si sa
        assertNull(NetPolicy.rootError(UnknownHostException("linea.example")))
        assertNull(NetPolicy.rootError(ConnectException("Network is unreachable")))
        assertNull(NetPolicy.rootError(java.net.NoRouteToHostException("nessuna strada")))
        assertNull(NetPolicy.rootError(IOException("altro")))
    }

    @Test fun erroreDellaProvaHttps() {
        assertEquals(false, NetPolicy.httpsError(SSLHandshakeException("certificato di un altro nome")))
        assertEquals(false, NetPolicy.httpsError(ConnectException("443 chiusa")))
        assertEquals(false, NetPolicy.httpsError(IOException("x", SSLHandshakeException("autofirmato"))))
        assertNull(NetPolicy.httpsError(UnknownHostException("linea.example"))) // nome non trovato: niente da ricordare
    }

    /** 3.5.2: la prima prova https di Http.open scrive «no» se la 443 rifiuta o resta muta, non se il server è solo lento */
    @Test fun provaHttpsQuandoRicordareNo() {
        assertTrue("443 chiusa", NetPolicy.probeNo(ConnectException("443 chiusa"), 50L, 20_000))
        assertTrue("connessione scaduta (4 s)", NetPolicy.probeNo(java.net.SocketTimeoutException("connect timed out"), 4_000L, 20_000))
        assertFalse("lettura scaduta: server lento", NetPolicy.probeNo(java.net.SocketTimeoutException("timeout"), 20_000L, 20_000))
        assertFalse("nome non trovato", NetPolicy.probeNo(UnknownHostException("linea.example"), 10L, 20_000))
        assertTrue("certificato", NetPolicy.probeNo(SSLHandshakeException("autofirmato"), 300L, 20_000))
    }

    /** 3.5.2 (terza rifinitura): la lettura corta vale solo alla prima prova; mai più lunga di quella di chi chiama */
    @Test fun letturaCortaSoloAllaPrimaProva() {
        assertEquals(NetPolicy.FIRST_READ_MS, NetPolicy.firstReadMs(true, 90_000))
        assertEquals(NetPolicy.FIRST_READ_MS, NetPolicy.firstReadMs(true, 120_000))
        assertEquals(3_000, NetPolicy.firstReadMs(true, 3_000))
        assertEquals(90_000, NetPolicy.firstReadMs(false, 90_000))
        assertTrue("più della connessione corta (4 s): connessione e lettura scadute restano distinte", NetPolicy.FIRST_READ_MS > 4_000)
    }

    /** 3.5.2 (quarta rifinitura): prima prova https buona con la lettura corta → si rifà col tempo pieno, solo la prima volta */
    @Test fun primaProvaBuonaSiRifaColTempoPieno() {
        for (rd in listOf(30_000, 90_000, 120_000)) {
            assertTrue("prima prova con lettura corta: corpo col tempo pieno", NetPolicy.reopenFull(true, NetPolicy.firstReadMs(true, rd), rd))
            assertFalse("esito già ricordato: la lettura è già piena", NetPolicy.reopenFull(false, NetPolicy.firstReadMs(false, rd), rd))
        }
        assertFalse("chi chiama ha già una lettura corta: niente seconda richiesta", NetPolicy.reopenFull(true, NetPolicy.firstReadMs(true, 3_000), 3_000))
        assertFalse(NetPolicy.reopenFull(true, NetPolicy.FIRST_READ_MS, NetPolicy.FIRST_READ_MS))
    }

    /** 3.5.2: lettura scaduta alla prima prova (443 muta nella stretta di mano TLS): niente «no», ma prova della radice dovuta */
    @Test fun provaHttpsLetturaScadutaProvaDellaRadice() {
        assertTrue("lettura scaduta dopo tutto readMs", NetPolicy.probeSlow(java.net.SocketTimeoutException("Read timed out"), 120_000L, 120_000))
        assertTrue(NetPolicy.probeSlow(IOException("x", java.net.SocketTimeoutException("timeout")), 20_500L, 20_000))
        assertFalse("connessione scaduta (4 s): è già «no»", NetPolicy.probeSlow(java.net.SocketTimeoutException("connect timed out"), 4_000L, 20_000))
        assertFalse("443 chiusa", NetPolicy.probeSlow(ConnectException("443 chiusa"), 50L, 20_000))
        assertFalse("nome non trovato", NetPolicy.probeSlow(UnknownHostException("linea.example"), 30_000L, 20_000))
        assertFalse("certificato", NetPolicy.probeSlow(SSLHandshakeException("autofirmato"), 30_000L, 20_000))
        // 3.5.2 (terza rifinitura): prima prova con la lettura corta (6 s) anche se chi chiama aspetta 90-120 s
        val rd = NetPolicy.firstReadMs(true, 120_000)
        assertTrue("443 muta nel TLS: prova della radice dopo 6 s, non 120", NetPolicy.probeSlow(java.net.SocketTimeoutException("Read timed out"), 6_100L, rd))
        assertFalse(NetPolicy.probeNo(java.net.SocketTimeoutException("Read timed out"), 6_100L, rd))
        assertTrue("connessione scaduta (4 s) resta «no»", NetPolicy.probeNo(java.net.SocketTimeoutException("connect timed out"), 4_050L, rd))
        assertFalse(NetPolicy.probeSlow(java.net.SocketTimeoutException("connect timed out"), 4_050L, rd))
        // mai tutte e due: o si ricorda «no», o si passa alla prova della radice
        for (el in listOf(50L, 4_000L, 19_999L, 20_000L, 90_000L)) {
            val e = java.net.SocketTimeoutException("t")
            assertFalse(NetPolicy.probeNo(e, el, 20_000) && NetPolicy.probeSlow(e, el, 20_000))
        }
    }

    @Test fun chiaveDellaMemoriaEOrigineHttps() {
        assertEquals("https://linea.example", NetPolicy.httpsKey("http://linea.example:8080/live/u/p/1.ts"))
        assertEquals("https://linea.example", NetPolicy.httpsKey("http://LINEA.example/get.php?x=1"))
        assertEquals("https://linea.example:8443", NetPolicy.httpsKey("http://linea.example:8443/a"))
        assertEquals("https://linea.example", NetPolicy.httpsKey("https://linea.example:443/a"))
        assertEquals("https://[2001:db8::1]", NetPolicy.httpsKey("http://[2001:db8::1]:8080/a"))
        assertEquals("", NetPolicy.httpsKey("rtmp://linea.example/a"))
    }

    @Test fun erroreDelChiaroEDelDns() {
        assertTrue(NetPolicy.cleartextError(IOException("x", UnknownServiceException("CLEARTEXT communication to linea.example not permitted by network security policy"))))
        assertTrue(NetPolicy.cleartextError(IOException("Cleartext HTTP traffic to linea.example not permitted")))
        assertTrue(NetPolicy.cleartextError(IOException("x", UnknownServiceException(NetPolicy.CLEAR_MSG)))) // rifiuto di «solo https» nel lettore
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
