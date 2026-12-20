package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.24: le liste aspettano i menu, senza più il limite di 30 minuti */
class CalmaTest {
    @Test fun nienteInVisioneSiParteSubito() { assertTrue(Calma().go(false)) }

    @Test fun durantePartitaNonSiParteMai() {
        val c = Calma()
        // tre ore di visione, un controllo ogni 3 secondi: prima a mezz'ora le liste partivano lo stesso
        assertEquals(0, (1..3_600).count { c.go(true) })
    }

    @Test fun dopoLaVisioneQuindiciSecondiDiMenu() {
        val c = Calma()
        assertFalse(c.go(true))
        assertEquals(listOf(false, false, false, false, true), (1..5).map { c.go(false) })
    }

    @Test fun cambioCanaleRicominciaAContare() {
        val c = Calma()
        c.go(true); repeat(4) { assertFalse(c.go(false)) }
        assertFalse("anteprima di un altro canale", c.go(true))
        assertEquals(listOf(false, false, false, false, true), (1..5).map { c.go(false) })
    }
}
