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
}
