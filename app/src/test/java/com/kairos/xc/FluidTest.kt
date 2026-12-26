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
        for (f in listOf(29.97, 30.0, 59.94, 60.0)) assertEquals("$f", Fluid.WRONG, Fluid.kind(f))
        for (f in listOf(23.976, 24.0, 25.0, 50.0)) assertEquals("$f", Fluid.RIGHT, Fluid.kind(f))
        for (f in listOf(0.0, 15.0, 27.3, 38.0, 100.0)) assertEquals("$f", Fluid.UNKNOWN, Fluid.kind(f))
    }

    /** le letture di un secondo di un canale, una dopo l'altra */
    private fun reads(vararg fps: Double, dropped: Boolean = false, on: FluidFps = FluidFps()): FluidFps = on.also { x -> fps.forEach { x.read(it, dropped) } }

    @Test fun servonoCinqueLettureUguali() {
        val c = reads(59.0, 60.1, 61.2, 59.5)
        assertEquals("quattro non bastano", Fluid.UNKNOWN, c.kind)
        assertEquals("alla quinta sì", Fluid.WRONG, reads(60.0, on = c).kind)
        assertEquals("canale italiano", Fluid.RIGHT, reads(24.0, 26.0, 25.0, 25.1, 24.9).kind)
        c.reset()
        assertEquals("canale nuovo: si ricomincia", Fluid.UNKNOWN, reads(60.0, 60.0, 60.0, 60.0, on = c).kind)
    }

    @Test fun unaChiavettaCheFaticaNonFaSembrareUnaPartitaUnCanaleATrenta() {
        // il caso trovato in revisione: 50, 20, 20 con la media di prima faceva 30,8 e i 50 Hz si toglievano
        val c = reads(50.0, 20.0, 20.0, 50.0, 50.0)
        assertEquals(Fluid.UNKNOWN, c.kind)
        assertEquals("i secondi con fotogrammi buttati non contano, per quanti siano", Fluid.UNKNOWN, reads(30.0, 30.0, 30.0, 30.0, 30.0, 30.0, 30.0, dropped = true, on = c).kind)
        assertEquals("e non rovinano il conto già fatto", Fluid.RIGHT, reads(50.0, 49.0, 51.0, on = c).kind)
        assertEquals("un canale a 25 che recupera un attimo (35) non è un canale a 30", Fluid.UNKNOWN, reads(25.0, 25.0, 25.0, 35.0, 25.0, 25.0).kind)
    }

    @Test fun ilFormatoCheLoDiceBastaDaSolo() {
        val c = FluidFps()
        c.declared(0.0); assertEquals("TS: il formato non lo dice", Fluid.UNKNOWN, c.kind)
        c.declared(59.94); assertEquals(Fluid.WRONG, c.kind)
        assertEquals("si decide una volta per apertura", Fluid.WRONG, reads(25.0, 25.0, 25.0, 25.0, 25.0, on = c).kind)
    }

    /** una lettura di un secondo come la fa il lettore: lo schermo a [hz] non può mostrare più di [hz] immagini, le altre ExoPlayer le salta */
    private fun second(channel: Double, hz: Int, jitter: Int = 0): Double {
        val all = Math.round(channel).toInt() + jitter
        return Fluid.rate(minOf(all, hz), maxOf(all - hz, 0), 1_000L)
    }

    @Test fun unCanaleASessantaSiRiconosceAncheConLoSchermoACinquanta() {
        assertEquals("solo i fotogrammi mostrati: sembrava un canale a 50", Fluid.RIGHT, Fluid.kind(Fluid.rate(50, 0, 1_000L)))
        assertEquals("con quelli saltati è a 60", Fluid.WRONG, Fluid.kind(Fluid.rate(50, 10, 1_000L)))
        for (hz in listOf(50, 60)) {
            for (c in listOf(59.94, 60.0, 29.97)) assertEquals("$c a $hz Hz", Fluid.WRONG, reads(*DoubleArray(5) { second(c, hz, it % 3 - 1) }).kind)
            for (c in listOf(25.0, 50.0)) assertEquals("$c a $hz Hz", Fluid.RIGHT, reads(*DoubleArray(5) { second(c, hz, it % 3 - 1) }).kind)
        }
        val pa = java.io.File("src/main/java/com/kairos/xc/PlayerActivity.kt").readText()
        assertTrue("con la voce spenta si conta come nella 4.1.24", pa.contains("Fluid.rate(n - fpsN, if (live && Fluid.now()) maxOf(skip - fpsSkip, 0) else 0, now - fpsT)"))
        assertEquals(50.0, Fluid.rate(51, 0, 1_020L), 0.001)
    }

    /** lo schermo come lo tratta il lettore (PlayerActivity: applyFluid e checkFluid): quante volte cambia modalità guardando questi canali in fila */
    private fun switches(vararg channels: Double): Int {
        var hz = 60
        var n = 0
        var no = false
        val fps = FluidFps()
        fun apply() { val want = if (no) 60 else 50; if (want != hz) { hz = want; n++ } }
        for (c in channels) {
            apply() // tune
            fps.reset() // startUrl
            repeat(8) {
                fps.read(second(c, hz), false)
                val k = when (fps.kind) { Fluid.WRONG -> true; Fluid.RIGHT -> false; else -> null }
                if (k != null && k != no) { no = k; apply() }
            }
        }
        return n
    }

    @Test fun cambiandoCanaleLoSchermoCambiaSoloSeServe() {
        assertEquals("canali italiani: solo entrando", 1, switches(25.0, 50.0, 25.0))
        assertEquals("primo canale a 60: entrando, e poi via", 2, switches(60.0))
        assertEquals("fra canali a 30 e 60 lo schermo non si tocca più (prima due volte a ogni cambio)", 2, switches(60.0, 60.0, 30.0, 60.0))
        assertEquals("da 60 a 50 e ritorno: una volta per canale", 4, switches(60.0, 50.0, 60.0))
        val pa = java.io.File("src/main/java/com/kairos/xc/PlayerActivity.kt").readText()
        assertEquals("decide solo checkFluid", 1, pa.split("fluidNo = no").size - 1)
        assertEquals("falso solo alla nascita, non a ogni canale", 1, pa.split("fluidNo = false").size - 1)
        assertTrue("si misura anche con il riquadro spento", pa.contains("(!resOn() && !(live && Fluid.now()))"))
    }

    @Test fun ilDatoPerIlPannelloRestaQuelloDeiMenu() {
        val hz = listOf(60f, 50f)
        assertEquals("uscendo dal lettore lo schermo è ancora a 50: si tiene il dato di prima", "60/50", Fluid.tag("60/50", true, 50f, hz))
        assertEquals("tornato a 60", "60/50", Fluid.tag("60/50", true, 60f, hz))
        assertEquals("l'app non ha mai chiesto niente: la TV è davvero a 50", "50", Fluid.tag("60/50", false, 50f, hz))
        assertEquals("prima lettura", "50", Fluid.tag("", false, 50f, hz)); assertEquals("50", Fluid.tag("50", true, 50f, hz))
    }

    @Test fun cuffieStaccateInPausaTranneDoveLoSchermoCambia() {
        assertTrue(Fluid.changes(listOf(60f, 50f))); assertTrue(Fluid.changes(listOf(59.94f, 50f, 24f)))
        assertFalse("solo 60", Fluid.changes(listOf(60f))); assertFalse("solo 50: non cambia mai", Fluid.changes(listOf(50f)))
        assertFalse("telefono", Fluid.changes(listOf(60f, 90f, 120f))); assertFalse(Fluid.changes(emptyList()))
        val players = java.io.File("src/main/java/com/kairos/xc/Players.kt").readText()
        assertTrue(players.contains("p.setHandleAudioBecomingNoisy(!FluidScreen.changes(ctx))"))
        val screen = java.io.File("src/main/java/com/kairos/xc/FluidScreen.kt").readText()
        assertTrue("con la voce spenta come nella 4.1.24", screen.contains("if (Build.VERSION.SDK_INT < 23 || !Fluid.now()) return false"))
        assertTrue("il lettore dell'anteprima si rifà se la voce cambia", players.substringAfter("fun bufSig()").substringBefore("\n").contains("\"x.fluid\""))
    }
}
