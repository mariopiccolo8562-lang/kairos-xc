package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModoTest {
    /** le voci che i due pulsanti del pannello mandano alla XC */
    @Test fun riconosceIDuePulsantiDelPannello() {
        assertEquals(Modo.MIRKO, Modo.of("exo", "ts", "false", "false", "balanced", "auto"))
        assertEquals(Modo.MAX, Modo.of("auto", "ts", "false", "false", "balanced", "max"))
    }
    @Test fun gliAltriProfiliRestanoComePrima() {
        assertEquals("XC di serie", Modo.OFF, Modo.of("auto", "auto", "false", "false", "mt", "auto"))
        assertEquals("Ottimale", Modo.OFF, Modo.of("auto", "ts", "true", "false", "balanced", "max"))
        assertEquals("Medio", Modo.OFF, Modo.of("auto", "ts", "true", "false", "balanced", "auto"))
        assertEquals("Piano", Modo.OFF, Modo.of("auto", "ts", "true", "true", "stable", "720"))
        assertEquals("Come Wolf", Modo.OFF, Modo.of("vlc", "ts", "false", "false", "balanced", "auto"))
        assertEquals("Connessioni lente", Modo.OFF, Modo.of("exo", "ts", "true", "false", "balanced", "720"))
    }
    @Test fun scorta() {
        val k = Modo.buf(Modo.MIRKO, false)
        assertEquals(listOf(10_000, 2_500, 5_000), listOf(k.min, k.start, k.rebuffer))
        for (t in listOf(true, false)) assertTrue(Modo.buf(Modo.MAX, t).start in 1_000..2_000)
    }
    @Test fun fermoSenzaErrore() {
        assertEquals(15_000L, Modo.waitMs("hls")); assertEquals(25_000L, Modo.waitMs("ts"))
        assertEquals("stesso canale", 0, Modo.nextIdx(Modo.MIRKO, false, 0, 2))
    }
    @Test fun errori() {
        assertEquals("HLS e TS a turno", listOf(1, 0), listOf(Modo.nextIdx(Modo.MIRKO, true, 0, 2), Modo.nextIdx(Modo.MIRKO, true, 1, 2)))
        assertEquals(0, Modo.nextIdx(Modo.MAX, true, 0, 2)); assertEquals(0, Modo.nextIdx(Modo.MIRKO, true, 0, 1))
        assertEquals(listOf(2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L), (1..6).map { Modo.delayMs(Modo.MAX, it) })
        assertTrue((1..50).all { Modo.delayMs(Modo.MIRKO, it) in 800L..2_000L })
    }
    @Test fun nonDisponibileSoloSeNonParte() {
        assertFalse(Modo.stop(false, 3)); assertTrue(Modo.stop(false, 4))
        assertFalse("era partito: si riprova sempre", Modo.stop(true, 500))
    }

    @Test fun scortaAncheDallAnteprima() {
        for (tiny in listOf(true, false)) {
            val o = Modo.preview(Modo.MIRKO, tiny, 0, Line.GOOD); val b = Modo.buf(Modo.MIRKO, tiny)
            org.junit.Assert.assertEquals("Ottimale resta com'era", listOf(b.min, b.max, b.start, b.rebuffer, b.mb, b.back), listOf(o.min, o.max, o.start, o.rebuffer, o.mb, o.back))
            for (s in listOf(5, 8)) { val x = Modo.preview(Modo.MIRKO, tiny, s, Line.GOOD); org.junit.Assert.assertEquals(listOf(s * 1000, s * 1000), listOf(x.start, x.rebuffer)); org.junit.Assert.assertTrue(x.max > x.start && x.min >= x.start) }
        }
    }
}
