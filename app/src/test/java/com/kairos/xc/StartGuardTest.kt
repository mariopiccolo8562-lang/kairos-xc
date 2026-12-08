package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Canale che non parte (portato dal Player): le regole di [StartGuard]. 3.5.2: tempi della 3.4.59, niente prima di 10 s */
class StartGuardTest {
    private fun d(sec: Double, ready: Boolean = false, shown: Boolean = false, alt: Int = StartGuard.altSec(StartGuard.ALT_DEF),
                  na: Int = StartGuard.naSec(StartGuard.NA_DEF), altDone: Boolean = false, canAlt: Boolean = true) =
        StartGuard.decide((sec * 1000).toLong(), ready, shown, alt, na, altDone, canAlt)

    @Test fun vociDelPannello() {
        assertEquals("di serie l'altro formato a parte non c'è", 0, StartGuard.altSec(StartGuard.ALT_DEF))
        assertEquals(10, StartGuard.naSec(StartGuard.NA_DEF))
        assertEquals(10, StartGuard.altSec(10)); assertEquals(20, StartGuard.altSec(20))
        assertEquals("0 = mai", 0, StartGuard.altSec(0)); assertEquals(0, StartGuard.altSec(-1))
        assertEquals("minimo 10 anche se il pannello dice 6", 10, StartGuard.altSec(6)); assertEquals("massimo 30", 30, StartGuard.altSec(99))
        assertEquals(12, StartGuard.naSec(12)); assertEquals(20, StartGuard.naSec(20))
        assertEquals("0 = mai", 0, StartGuard.naSec(0)); assertEquals("minimo 10", 10, StartGuard.naSec(2)); assertEquals("minimo 10", 10, StartGuard.naSec(6))
        assertEquals("massimo 60", 60, StartGuard.naSec(300))
    }

    @Test fun diSerieNienteFinoA10Secondi() {
        for (t in listOf(0.0, 5.9, 6.0, 8.0, 9.9)) assertEquals("a $t s", "", d(t))
        assertEquals("na", d(10.0)); assertEquals("na", d(30.0))
    }

    @Test fun vecchieVociDelPannelloNonAnticipano() {
        // un pannello che manda ancora 6 e 12 (3.5.1): niente a 6 s, l'altro formato a 10 s. Poi il conteggio RIPARTE con il
        // formato nuovo (PlayerActivity.startUrl): l'avvio lento arriva 12 s dopo, non 2 s dopo (cambio server a 22 s, non a 12)
        val alt = StartGuard.altSec(6); val na = StartGuard.naSec(12)
        assertEquals("", d(6.0, alt = alt, na = na)); assertEquals("", d(9.9, alt = alt, na = na))
        assertEquals("alt", d(10.0, alt = alt, na = na))
        for (t in listOf(0.0, 2.0, 9.9, 11.9)) assertEquals("formato nuovo da $t s: si aspetta", "", d(t, alt = alt, na = na, altDone = true))
        assertEquals("na", d(12.0, alt = alt, na = na, altDone = true))
    }

    @Test fun canaleGiaPartito() {
        assertEquals("immagine vista", "", d(20.0, shown = true))
        assertEquals("pronto (anche una radio senza immagine)", "", d(20.0, ready = true))
    }

    @Test fun senzaAltroFormato() {
        assertEquals("", d(8.0, alt = 10, canAlt = false))
        assertEquals("na", d(12.0, alt = 10, canAlt = false))
    }

    @Test fun voceMai() {
        assertEquals("altro formato mai", "", d(9.0, alt = 0, na = 0))
        assertEquals("avvio lento mai", "", d(60.0, na = 0, altDone = true))
        assertEquals("tutti e due mai", "", d(120.0, alt = 0, na = 0))
    }

    @Test fun avvioLentoPrimaDelCambio() {
        assertEquals("na", d(10.0, alt = 15, na = 10))
    }

    @Test fun formatoGiaProvatoSoloPerUnGuastoVero() {
        assertFalse("altro formato chiesto da StartGuard", StartGuard.altMarksTried("", ""))
        assertFalse("avvio solo lento", StartGuard.altMarksTried("stall", FixLadder.SLOW_START))
        assertTrue(StartGuard.altMarksTried("error", "io_bad_http_status · HTTP 404"))
        assertTrue(StartGuard.altMarksTried("stall", "rotellina per oltre 10 s"))
    }

    /** formato già cambiato da StartGuard: l'avvio lento non torna al formato di prima (ping-pong) ma passa al server */
    @Test fun avvioLentoNienteSecondoCambioDiFormato() {
        assertFalse("formato già cambiato in questa apertura", StartGuard.altInLadder(FixLadder.SLOW_START, true))
        assertTrue("prima volta: si prova l'altro formato", StartGuard.altInLadder(FixLadder.SLOW_START, false))
        assertTrue("guasto vero: il passo resta", StartGuard.altInLadder("io_bad_http_status · HTTP 404", true))
    }
}
