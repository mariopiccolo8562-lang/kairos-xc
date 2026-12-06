package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Test

/** Canale che non parte (portato dal Player): le regole di [StartGuard] */
class StartGuardTest {
    private fun d(sec: Double, ready: Boolean = false, shown: Boolean = false, alt: Int = 6, na: Int = 12, altDone: Boolean = false, canAlt: Boolean = true) =
        StartGuard.decide((sec * 1000).toLong(), ready, shown, alt, na, altDone, canAlt)

    @Test fun vociDelPannello() {
        assertEquals(6, StartGuard.altSec(6)); assertEquals(4, StartGuard.altSec(4)); assertEquals(10, StartGuard.altSec(10))
        assertEquals("0 = mai", 0, StartGuard.altSec(0)); assertEquals(0, StartGuard.altSec(-1))
        assertEquals("minimo 3", 3, StartGuard.altSec(1)); assertEquals("massimo 30", 30, StartGuard.altSec(99))
        assertEquals(12, StartGuard.naSec(12)); assertEquals(20, StartGuard.naSec(20))
        assertEquals("0 = mai", 0, StartGuard.naSec(0)); assertEquals("minimo 6", 6, StartGuard.naSec(2)); assertEquals("massimo 60", 60, StartGuard.naSec(300))
    }

    @Test fun diSerie6e12() {
        assertEquals("", d(0.0)); assertEquals("", d(5.9))
        assertEquals("alt", d(6.0)); assertEquals("alt", d(8.0))
        assertEquals("già provato: si aspetta", "", d(8.0, altDone = true))
        assertEquals("na", d(12.0, altDone = true)); assertEquals("na", d(30.0, altDone = true))
    }

    @Test fun canaleGiaPartito() {
        assertEquals("immagine vista", "", d(20.0, shown = true))
        assertEquals("pronto (anche una radio senza immagine)", "", d(20.0, ready = true))
    }

    @Test fun senzaAltroFormato() {
        assertEquals("", d(8.0, canAlt = false))
        assertEquals("na", d(12.0, canAlt = false))
    }

    @Test fun voceMai() {
        assertEquals("altro formato mai", "", d(8.0, alt = 0))
        assertEquals("avvio lento mai", "", d(60.0, na = 0, altDone = true))
        assertEquals("tutti e due mai", "", d(120.0, alt = 0, na = 0))
    }

    @Test fun avvioLentoPrimaDelCambio() {
        // pannello con l'avvio lento più presto del cambio di formato: vince l'avvio lento (server di riserva)
        assertEquals("na", d(10.0, alt = 15, na = 10))
    }
}
