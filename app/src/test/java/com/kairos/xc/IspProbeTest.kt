package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IspProbeTest {
    @Test fun soloGliErroriDiRetePossonoEssereUnBlocco() {
        assertTrue(IspProbe.looksNetwork("io_network_connection_failed"))
        assertTrue(IspProbe.looksNetwork("io_network_connection_timeout"))
        assertTrue(IspProbe.looksNetwork("UnknownHostException"))
        assertTrue("nome non risolto segnato dal lettore (6 dicembre 2026)", IspProbe.looksNetwork("dns · nome non risolto · server.example"))
        assertTrue("canale che non parte: si controlla lo stesso (il controllo decide)", IspProbe.looksNetwork("avvio lento"))
        assertFalse("il server ha risposto: non è l'operatore", IspProbe.looksNetwork("io_bad_http_status · http 404"))
        assertFalse(IspProbe.looksNetwork("io_bad_http_status · HTTP 403"))
        assertFalse(IspProbe.looksNetwork("decoding_failed"))
        assertFalse(IspProbe.looksNetwork(""))
    }

    @Test fun bloccoProvatoSoloSeIlPannelloLoRaggiungeEIlDispositivoNo() {
        assertTrue(IspProbe.blocked(deviceReach = false, panelReach = true))
        assertFalse("server spento per tutti", IspProbe.blocked(deviceReach = false, panelReach = false))
        assertFalse("il pannello non ha risposto: non si sa", IspProbe.blocked(deviceReach = false, panelReach = null))
        assertFalse(IspProbe.blocked(deviceReach = true, panelReach = true))
    }

    @Test fun ilServerSiRicavaDallIndirizzoDelCanale() {
        assertEquals("http://server.esempio:8080", IspProbe.originOf("http://server.esempio:8080/live/u/p/1.ts"))
        assertEquals("https://server.esempio", IspProbe.originOf("https://server.esempio/movie/u/p/2.mkv?x=1"))
        assertEquals("", IspProbe.originOf("rtmp://server.esempio/live"))
        assertEquals("", IspProbe.originOf("non è un indirizzo"))
        assertEquals("", IspProbe.originOf(""))
    }

    @Test fun alMassimoUnaVoltaOgniCinqueMinuti() {
        assertFalse(IspProbe.due(now = 1_000_000L, last = 1_000_000L - 60_000L))
        assertTrue(IspProbe.due(now = 1_000_000L, last = 1_000_000L - IspProbe.EVERY_MS - 1))
    }

    @Test fun ilRicontrolloInviaUnaProvaSoloSeIlDispositivoNonArrivaEIlPannelloSi() {
        assertEquals(120_000L, IspProbe.RECHECK_DELAY_MS)
        assertTrue(IspProbe.recheckBlocked(deviceReach = false, panelReach = true))
        assertFalse(IspProbe.recheckBlocked(deviceReach = true, panelReach = true))
        assertFalse(IspProbe.recheckBlocked(deviceReach = false, panelReach = false))
        assertFalse(IspProbe.recheckBlocked(deviceReach = false, panelReach = null))
    }

    @Test fun perchéNonCiSiArriva() {
        // 6 dicembre 2026: oltre al TCP connect una GET breve; si distingue il motivo
        assertEquals(IspWhy.DNS, IspWhy.classify(java.net.UnknownHostException("server.example"), connected = false))
        assertEquals(IspWhy.REFUSED, IspWhy.classify(java.net.ConnectException("Connection refused"), connected = false))
        assertEquals(IspWhy.TIMEOUT, IspWhy.classify(java.net.SocketTimeoutException("connect timed out"), connected = false))
        assertEquals("la connessione si è aperta ma poi nessun dato: DPI", IspWhy.CUT, IspWhy.classify(java.net.SocketTimeoutException("Read timed out"), connected = true))
        assertEquals(IspWhy.CUT, IspWhy.classify(java.net.SocketException("Connection reset"), connected = true))
        assertEquals(IspWhy.CUT, IspWhy.classify(java.io.EOFException(), connected = true))
        assertEquals("TLS interrotto dopo l'apertura", IspWhy.CUT, IspWhy.classify(javax.net.ssl.SSLHandshakeException("Remote host terminated the handshake"), connected = true))
        assertEquals("nome non risolto anche se segnalato da un altro errore", IspWhy.DNS, IspWhy.classify(java.net.SocketException("Unable to resolve host"), connected = false))
        assertEquals(IspWhy.TIMEOUT, IspWhy.classify(java.net.NoRouteToHostException("No route"), connected = false))
        assertTrue(IspWhy.reach(IspWhy.OK)); assertFalse(IspWhy.reach(IspWhy.CUT))
    }

    @Test fun laProvaSulla443SiFaSoloSeIlServerEHttp8080() {
        assertEquals("https://server.example", IspProbe.twinToProbe("http://server.example:8080"))
        assertEquals(null, IspProbe.twinToProbe("https://server.example"))
        assertEquals(null, IspProbe.twinToProbe("http://server.example:2095"))
    }

    /** 3.5.2: la prova https controlla il nome nel certificato; un nome sbagliato a connessione aperta conta come dati tagliati */
    @Test fun certificatoDiUnAltroNome() {
        assertEquals(IspWhy.CUT, IspWhy.classify(javax.net.ssl.SSLPeerUnverifiedException("certificato di un altro nome"), connected = true))
        assertEquals(false, IspWhy.reach(IspWhy.CUT))
    }
}
