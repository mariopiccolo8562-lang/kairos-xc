package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** «✨ Migliora la visione» (15 dicembre 2026): le scelte secondo rete, TV e fermate */
class TuneTest {
    @Test fun tvDebole() {
        val p = Tune.plan(80.0, 5.0, "D", 0)
        assertEquals("720", p.set["p.quality"]); assertEquals("5", p.set["p.start"]); assertEquals("on", p.lite)
    }
    @Test fun reteLenta() {
        val p = Tune.plan(4.0, 5.0, "N", 0)
        assertEquals("8", p.set["p.start"]); assertEquals("720", p.set["p.quality"]); assertNull(p.lite)
    }
    @Test fun reteConCali() {
        assertEquals("6", Tune.plan(50.0, 45.0, "O", 0).set["p.start"])
        assertEquals("6", Tune.plan(50.0, 5.0, "O", 6).set["p.start"])
        assertEquals("8", Tune.plan(50.0, 5.0, "O", 12).set["p.start"])
        assertEquals("6", Tune.plan(9.0, 5.0, "N", 0).set["p.start"])
    }
    @Test fun reteBuona() {
        val p = Tune.plan(90.0, 4.0, "O", 1)
        assertEquals("3", p.set["p.start"]); assertEquals("auto", p.set["p.quality"]); assertEquals("on", p.set["p.solid"])
    }
    @Test fun velocitaNonMisurata() {
        // senza misura si decide dalla TV e dalle fermate
        assertEquals("3", Tune.plan(-1.0, 0.0, "O", 0).set["p.start"])
        assertEquals("5", Tune.plan(-1.0, 0.0, "D", 0).set["p.start"])
    }
    @Test fun valoriAmmessi() {
        for (dl in listOf(-1.0, 3.0, 9.0, 40.0)) for (d in listOf("D", "N", "O")) for (s in listOf(0, 6, 12)) {
            val p = Tune.plan(dl, 10.0, d, s)
            assertEquals(true, p.set["p.start"] in listOf("3", "5", "6", "7", "8"))
            assertEquals(true, p.set["p.quality"] in listOf("auto", "720"))
        }
    }
}
