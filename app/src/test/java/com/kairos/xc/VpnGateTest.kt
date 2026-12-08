package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** VPN «Sempre attiva» a prova di caduta (fail-closed): dalla 3.5.2 solo con vpn.strict=true esplicito dal pannello */
class VpnGateTest {
    @Test fun failClosedSoloConForceEStrictTrueEsplicito() {
        // 3.5.2: assente = non rigida (prima era rigida e bloccava liste e canali senza configurazione o senza pannello)
        assertFalse("strict assente", VpnGate.strict("force", null))
        assertTrue(VpnGate.strict("force", true))
        assertFalse("il pannello ha chiesto il comportamento di prima", VpnGate.strict("force", false))
        assertFalse(VpnGate.strict("allow", true))
        assertFalse(VpnGate.strict("off", null))
    }

    @Test fun conFailClosedSiVaAvantiSoloConLaVpnSu() {
        assertTrue(VpnGate.mayProceed(strict = true, state = "on"))
        for (s in listOf("off", "connecting", "error", "denied")) assertFalse("stato $s", VpnGate.mayProceed(strict = true, state = s))
        // senza fail-closed: come prima, dopo l'attesa si va avanti comunque
        for (s in listOf("off", "connecting", "error", "denied", "on")) assertTrue(VpnGate.mayProceed(strict = false, state = s))
    }

    @Test fun lAttesaFinisceConLaVpnSuOSenzaStrictSuUnoStatoFermo() {
        assertTrue(VpnGate.waitOver(strict = true, state = "on", refused = false))
        assertFalse("con fail-closed su «error» si continua ad aspettare la riaccensione", VpnGate.waitOver(strict = true, state = "error", refused = false))
        assertFalse(VpnGate.waitOver(strict = true, state = "off", refused = true))
        assertTrue(VpnGate.waitOver(strict = false, state = "error", refused = false))
        assertTrue(VpnGate.waitOver(strict = false, state = "denied", refused = false))
        assertTrue(VpnGate.waitOver(strict = false, state = "off", refused = true))
        assertFalse(VpnGate.waitOver(strict = false, state = "connecting", refused = false))
    }

    @Test fun riaccensione5Poi15Poi30() {
        assertEquals(5_000L, VpnGate.retryDelay(0))
        assertEquals(15_000L, VpnGate.retryDelay(1))
        assertEquals(30_000L, VpnGate.retryDelay(2))
        assertEquals(30_000L, VpnGate.retryDelay(9))
        assertEquals(5_000L, VpnGate.retryDelay(-3))
    }

    @Test fun vaRiaccesaSoloSeRichiestaENonSuNeInAccensione() {
        assertTrue(VpnGate.needsRestart(wanted = true, state = "off"))
        assertTrue(VpnGate.needsRestart(wanted = true, state = "error"))
        assertFalse(VpnGate.needsRestart(wanted = true, state = "on"))
        assertFalse(VpnGate.needsRestart(wanted = true, state = "connecting"))
        assertFalse(VpnGate.needsRestart(wanted = false, state = "off"))
    }

    @Test fun ilMessaggioAlCliente() {
        assertEquals("Connessione protetta non disponibile · riprovo…", VpnGate.BLOCKED_MSG)
        assertTrue(VpnGate.WAIT_MS >= 6_000L)
    }

    /** 3.5.2: senza strict si aspetta la VPN al massimo 6 s come nella 3.4.59; 8 s solo con strict=true */
    @Test fun attesaMassima() {
        assertEquals(6_000L, VpnGate.waitMs(strict = false))
        assertEquals(8_000L, VpnGate.waitMs(strict = true))
    }

    /** 3.5.2: lo stato del pannello (anche la copia salvata) senza «strict» non è rigido */
    @Test fun statoDelPannello() {
        fun st(vpn: String) = State.parse(org.json.JSONObject("{\"status\":\"active\",\"vpn\":$vpn}"))
        assertFalse(st("{\"mode\":\"force\"}").vpnStrict)
        assertFalse(st("{\"mode\":\"force\",\"strict\":false}").vpnStrict)
        assertTrue(st("{\"mode\":\"force\",\"strict\":true}").vpnStrict)
        assertFalse(State.parse(org.json.JSONObject("{\"status\":\"active\"}")).vpnStrict)
    }
}
