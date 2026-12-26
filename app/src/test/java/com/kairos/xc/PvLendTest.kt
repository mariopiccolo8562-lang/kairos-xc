package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PvLendTest {
    private val u = "http://server.esempio:8080/a.ts"
    @Test fun siAllargaSoloIlCanaleInAnteprima() {
        assertTrue(PvLend.ok(true, true, "auto", u, 3))
        assertTrue("anche mentre sta ancora caricando", PvLend.ok(true, true, "exo", u, 2))
        assertFalse("canale diverso", PvLend.ok(true, false, "auto", u, 3))
        assertFalse("spento dal pannello", PvLend.ok(false, true, "auto", u, 3))
        assertFalse("VLC scelto dal pannello", PvLend.ok(true, true, "vlc", u, 3))
        assertFalse("video non ancora chiesto", PvLend.ok(true, true, "auto", "", 2))
        assertFalse("fermo per un errore", PvLend.ok(true, true, "auto", u, 1))
        assertFalse("finito", PvLend.ok(true, true, "auto", u, 4))
    }
    @Test fun indirizzoInCorsoResta() {
        assertEquals(listOf("a", "b") to 1, PvLend.urls(listOf("a", "b"), "b"))
        assertEquals(listOf("c", "a", "b") to 0, PvLend.urls(listOf("a", "b"), "c"))
        assertEquals(listOf("c") to 0, PvLend.urls(emptyList(), "c"))
    }

    /** 4.1.27: l'anteprima che si muove si allarga e basta, anche se per quel canale c'è un rimedio ricordato */
    @Test fun lAnteprimaSiMuoveAdesso() {
        assertTrue("fotogrammi nuovi dopo l'ultimo controllo", PvLend.moving(true, 12, 5_000)); assertTrue("controllo appena fatto", PvLend.moving(true, 0, 100))
        assertFalse("ferma da due secondi", PvLend.moving(true, 0, 2_000)); assertFalse("un fotogramma solo, il primo", PvLend.moving(true, 1, -1)); assertFalse("mai mosso", PvLend.moving(true, 0, -1))
        assertFalse("sta caricando", PvLend.moving(false, 30, 100))
    }
}
