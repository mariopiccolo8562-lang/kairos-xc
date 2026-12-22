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

    @Test fun iCinquantaHertzSoloNelLettoreInDiretta() {
        val src = java.io.File("src/main/java/com/kairos/xc")
        val players = java.io.File(src, "Players.kt").readText()
        assertTrue("con la voce spenta la riga di prima resta", players.contains("if (fluid) 1f else 1.02f"))
        assertFalse("sulle linee veloci la distanza dalla diretta non si tocca", players.contains("LIVE_OFFSET_MS"))
        val base = java.io.File(src, "BaseActivity.kt").readText()
        assertTrue("nei menu si legge soltanto", base.contains("FluidScreen.read(this)") && !base.contains("FluidScreen.apply("))
        val pa = java.io.File(src, "PlayerActivity.kt").readText()
        assertTrue(pa.contains("FluidScreen.apply(this, Fluid.now() && live && !fluidNo)"))
        assertEquals("nessun'altra schermata chiede i 50 Hz", listOf("PlayerActivity.kt"), src.listFiles()!!.filter { it.name != "FluidScreen.kt" && it.readText().contains("FluidScreen.apply(") }.map { it.name })
    }

    @Test fun canaliATrentaOSessantaImmaginiRestanoASessantaHertz() {
        for (f in listOf(29.97, 30.0, 59.94, 60.0)) assertTrue("$f", Fluid.wrongFor(f))
        for (f in listOf(0.0, 23.976, 24.0, 25.0, 50.0)) assertFalse("$f", Fluid.wrongFor(f))
    }
}
