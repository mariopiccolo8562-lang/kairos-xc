package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** «Aggiornamenti app» decisi dal pannello: Automatici (auto) | Bloccati (block) | Solo con il mio via (ask). Vedi CONTRATTO-UPD.md */
class UpdGateTest {
    @Test
    fun campoAssenteOSconosciutoVuolDireAutomaticiComeOggi() {
        // pannello vecchio (3.4.59 ↔ pannello di oggi): nessun campo → aggiornamento consentito, come oggi
        assertEquals(UpdGate.AUTO, UpdGate.fromRegister(null))
        assertEquals(UpdGate.AUTO, UpdGate.fromRegister(""))
        assertEquals(UpdGate.AUTO, UpdGate.fromRegister("auto"))
        assertEquals(UpdGate.AUTO, UpdGate.norm("boh"))
        assertEquals(UpdGate.BLOCK, UpdGate.norm(" BLOCK "))
        assertEquals(UpdGate.ASK, UpdGate.norm("ask"))
    }

    @Test
    fun ilBattitoCambiaIlValoreSoloSeLoManda() {
        assertEquals(UpdGate.BLOCK, UpdGate.fromBeat("block", UpdGate.AUTO))
        assertEquals(UpdGate.ASK, UpdGate.fromBeat("ask", UpdGate.BLOCK))
        // pannello vecchio: il battito non ha «um» → resta quello di register (o di prima)
        assertEquals(UpdGate.ASK, UpdGate.fromBeat(null, UpdGate.ASK))
        assertEquals(UpdGate.BLOCK, UpdGate.fromBeat("", UpdGate.BLOCK))
        // valore salvato rotto → auto
        assertEquals(UpdGate.AUTO, UpdGate.fromBeat(null, "xyz"))
    }

    @Test
    fun automaticiComeOggi() {
        assertTrue(UpdGate.autoCheck(UpdGate.AUTO))
        assertTrue(UpdGate.manualCheck(UpdGate.AUTO))
        assertTrue(UpdGate.panelCheck(UpdGate.AUTO))
        assertTrue(UpdGate.canOffer(UpdGate.AUTO))
        assertEquals("Versione installata 3.5.0", UpdGate.settingsHint(UpdGate.AUTO, "3.5.0"))
    }

    @Test
    fun bloccatiNienteControlloNienteProposteNemmenoDalPannello() {
        assertFalse(UpdGate.autoCheck(UpdGate.BLOCK))
        assertFalse(UpdGate.manualCheck(UpdGate.BLOCK))
        assertFalse(UpdGate.panelCheck(UpdGate.BLOCK))
        assertFalse(UpdGate.canOffer(UpdGate.BLOCK))
        assertEquals("Versione installata 3.5.0 · Aggiornamenti gestiti dal fornitore", UpdGate.settingsHint(UpdGate.BLOCK, "3.5.0"))
        assertEquals("Aggiornamenti gestiti dal fornitore", UpdGate.MANAGED)
    }

    @Test
    fun soloConIlMioViaControllaSoloSuRichiestaDelPannello() {
        assertFalse(UpdGate.autoCheck(UpdGate.ASK))
        assertFalse(UpdGate.manualCheck(UpdGate.ASK))
        assertTrue(UpdGate.panelCheck(UpdGate.ASK))
        assertTrue(UpdGate.canOffer(UpdGate.ASK)) // la versione trovata dopo il via si propone e si installa come sempre
        assertEquals("Versione installata 3.5.0 · Aggiornamenti gestiti dal fornitore", UpdGate.settingsHint(UpdGate.ASK, "3.5.0"))
    }

    @Test
    fun passandoABloccatiLaVersioneInAttesaSiDimentica() {
        assertTrue(UpdGate.dropPending(UpdGate.AUTO, UpdGate.BLOCK))
        assertTrue(UpdGate.dropPending(UpdGate.ASK, UpdGate.BLOCK))
        assertFalse(UpdGate.dropPending(UpdGate.BLOCK, UpdGate.BLOCK))
        assertFalse(UpdGate.dropPending(UpdGate.BLOCK, UpdGate.AUTO))
        assertFalse(UpdGate.dropPending(UpdGate.AUTO, UpdGate.ASK))
    }
}
