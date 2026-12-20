package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.24 «come le app vere» (voce «x.vero» del pannello) */
class VeroTest {
    @Test fun spentaFinchéIlPannelloNonLaManda() {
        for (m in listOf(Modo.OFF, Modo.MIRKO, Modo.MAX)) { assertFalse(Vero.on(null, m)); assertFalse(Vero.on("off", m)); assertFalse("valore strano", Vero.on("si", m)) }
        assertTrue(Vero.on("on", Modo.MIRKO)); assertTrue(Vero.on("on", Modo.MAX))
        assertFalse("senza uno dei due profili non fa niente", Vero.on("on", Modo.OFF))
    }

    @Test fun mirkoRiapreSubitoMaxAspetta() {
        assertEquals("collegamento aperto da un pezzo: subito", 0L, Vero.delayMs(Modo.MIRKO, 1, 40_000))
        assertEquals(0L, Vero.delayMs(Modo.MIRKO, 500, 3_000))
        assertEquals("mai più di un'apertura al secondo", 700L, Vero.delayMs(Modo.MIRKO, 3, 300))
        assertEquals(1_000L, Vero.delayMs(Modo.MIRKO, 3, 0)); assertEquals("orologio strano", 1_000L, Vero.delayMs(Modo.MIRKO, 3, -50))
        assertEquals(listOf(2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L, 30_000L), (1..7).map { Vero.delayMs(Modo.MAX, it, 0) })
    }

    @Test fun perLaReteNonCiSiFermaMai() {
        for (played in listOf(true, false)) for (fails in listOf(1, 4, 5_000)) assertFalse(Vero.stop(played, fails, net = true))
        assertTrue("decoder che non parte, video mai visto: resta il messaggio", Vero.stop(false, Modo.TRIES, net = false))
        assertFalse(Vero.stop(false, Modo.TRIES - 1, net = false)); assertFalse("era partito", Vero.stop(true, 99, net = false))
    }

    @Test fun guaioDiRete() {
        for (c in listOf(2000, 2001, 2002, 2004, 2005, 2008, 1002)) assertTrue("$c", Vero.network(c))
        for (c in listOf(1000, 1003, 3001, 3003, 4001, 4003, 5001)) assertFalse("$c", Vero.network(c))
    }

    /** seconda verifica: il server risponde 200 e chiude senza video (canale che riparte, server pieno): non è un formato sbagliato */
    @Test fun chiusoPrimaDelVideoNonEUnFormatoSbagliato() {
        assertTrue("finito prima di cominciare", Vero.early(3001, alien = false)); assertTrue("risposta vuota", Vero.early(3003, alien = false))
        assertFalse("pagina d'errore al posto del video: resta la regola di prima", Vero.early(3003, alien = true)); assertFalse(Vero.early(3001, alien = true))
        for (c in listOf(1000, 2004, 3002, 3004, 4001, 4003, 5001)) assertFalse("$c", Vero.early(c, alien = false))
        // con la voce conta come la rete: nessun messaggio, si riapre (MirkoTeam al massimo una volta al secondo, MaxPlayer 2, 4, 8… 30 s)
        for (fails in listOf(1, 4, 5, 60)) {
            assertEquals(900L, Riapri.next(Modo.MIRKO, true, false, fails, net = true, sinceOpenMs = 100))
            assertTrue(Riapri.next(Modo.MAX, true, false, fails, net = true, sinceOpenMs = 100) in 2_000L..30_000L)
        }
        assertEquals("senza la correzione al quarto tentativo c'era il messaggio con OK", Riapri.STOP, Riapri.next(Modo.MIRKO, true, false, 4, net = false, sinceOpenMs = 100))
    }

    /** seconda verifica: gli avvisi che partono a ogni errore non diventano una riga al pannello ogni tre secondi */
    @Test fun avvisiSoloPerLePrimeRiapertureDiFila() {
        assertEquals("i quattro di quando ci si fermava al quarto tentativo", listOf(true, true, true, true, false, false), (0..5).map { Vero.tell(it) })
        assertFalse(Vero.tell(5_000))
    }

    @Test fun messaggioFinaleSoloSeIlServerRifiutaDiContinuo() {
        assertTrue(401 in Vero.REFUSED && 403 in Vero.REFUSED); assertFalse(404 in Vero.REFUSED); assertFalse("linea occupata, server pieno", 458 in Vero.REFUSED || 503 in Vero.REFUSED)
        assertFalse("un 403 solo", Vero.refusedForGood(1, 0)); assertFalse("tanti ma in pochi secondi: linea ancora occupata dal canale di prima", Vero.refusedForGood(9, 15_000))
        assertFalse("da tanto ma pochi", Vero.refusedForGood(3, 60_000)); assertTrue(Vero.refusedForGood(4, 20_000))
        assertTrue(Vero.MSG_REFUSED.contains("OK")); assertFalse("la riga piccola non chiede OK", Vero.NOTE.contains("OK"))
        assertFalse(Vero.note(1)); assertTrue(Vero.note(2))
    }

    /** il server chiude il TS: si richiede subito, sotto il lettore */
    @Test fun riattaccoSubito() {
        assertEquals("chiusura pulita dopo un collegamento buono", 0L, Vero.joinWait(0, 0, 60_000))
        assertEquals("collegamento durato un attimo: non più di uno al secondo", 1_000L, Vero.joinWait(0, 0, 0)); assertEquals(600L, Vero.joinWait(0, 0, 400))
        assertEquals(listOf(300L, 700L, 1_500L, 2_500L, 3_500L, 3_500L), (1..6).map { Vero.joinWait(it, 5_000, 60_000) })
        assertEquals("dopo 15 secondi senza video ci pensa il lettore", -1L, Vero.joinWait(2, Solid.GAP_MS, 60_000))
        assertTrue("niente tetto in dieci minuti: con la tolleranza al 25° ci si fermava", Solid.wait(0, 0, Solid.MAX_10MIN) < 0 && Vero.joinWait(0, 0, 60_000) == 0L)
    }
}
