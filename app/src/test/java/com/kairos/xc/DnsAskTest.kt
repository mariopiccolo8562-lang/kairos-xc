package com.kairos.xc

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsAskTest {
    @Test fun alPrimoAvvioNonSiChiede() {
        assertFalse("nessun problema e nessuna richiesta del cliente: niente finestra", DnsAsk.due(needed = false, byUser = false))
    }

    @Test fun siChiedeSoloQuandoServeOLoChiedeIlCliente() {
        assertTrue(DnsAsk.due(needed = true, byUser = false))
        assertTrue(DnsAsk.due(needed = false, byUser = true))
    }

    @Test fun serveSoloSeIlNomeDelServerNonSiTrovaMaInternetRisponde() {
        assertTrue(DnsAsk.blockedName(lineResolves = false, panelResolves = true))
        assertFalse("senza internet non si trova niente: non è il DNS dell'operatore", DnsAsk.blockedName(lineResolves = false, panelResolves = false))
        assertFalse(DnsAsk.blockedName(lineResolves = true, panelResolves = true))
        assertFalse(DnsAsk.blockedName(lineResolves = true, panelResolves = false))
    }
}
