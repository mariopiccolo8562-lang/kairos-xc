package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.25 «Partite fluide» (voce «x.fluid» del pannello) */
class FluidTest {
    @Test fun spentaFinchéIlPannelloNonLaManda() {
        assertFalse(Fluid.on(null)); assertFalse(Fluid.on("off")); assertFalse("valore strano", Fluid.on("50")); assertTrue(Fluid.on("on"))
    }

    @Test fun siChiedonoICinquantaHertzSoloSeLaTvLiHa() {
        assertEquals(50f, Fluid.pick(listOf(60f, 50f, 24f))!!, 0.01f)
        assertEquals("49,99 è 50", 49.99f, Fluid.pick(listOf(59.94f, 49.99f))!!, 0.01f)
        assertNull("solo 60: non si chiede niente", Fluid.pick(listOf(60f))); assertNull(Fluid.pick(emptyList()))
        assertNull("i 25 Hz non sono i 50", Fluid.pick(listOf(60f, 25f)))
        assertTrue(Fluid.near(50f, 50.4f)); assertFalse(Fluid.near(50f, 51f))
    }

    @Test fun quelloCheSiDiceAlPannello() {
        assertEquals("60/50", Fluid.tag(60f, listOf(60f, 50f))); assertEquals("60", Fluid.tag(60f, listOf(60f)))
        assertEquals("50", Fluid.tag(50f, listOf(60f, 50f))); assertEquals("60/50", Fluid.tag(59.94f, listOf(59.94f, 50f)))
        assertEquals("", Fluid.tag(0f, listOf(60f)))
    }

    @Test fun laDirettaHlsStaIndietroQuantoSulleLineeNormali() {
        assertEquals(12_000L, Fluid.LIVE_OFFSET_MS)
        val src = java.io.File("src/main/java/com/kairos/xc")
        val players = java.io.File(src, "Players.kt").readText()
        assertTrue("con la voce spenta la riga di prima resta", players.contains("if (fluid) 1f else 1.02f"))
        assertTrue(java.io.File(src, "BaseActivity.kt").readText().contains("FluidScreen.apply(this)"))
    }
}
