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
    /** 4.1.20 */
    @Test fun serverMuto() {
        assertTrue(Modo.dead("ts", true, 10_000, 10_000))
        assertFalse("i dati arrivano piano: si aspetta", Modo.dead("ts", true, 20_000, 2_000))
        assertFalse("non ancora partito", Modo.dead("ts", false, 20_000, 20_000))
        assertFalse("HLS a pezzi", Modo.dead("hls", true, 12_000, 12_000))
    }
    @Test fun altroFormatoSeRiaprireNonBasta() {
        assertEquals(0, Modo.nextIdx(Modo.MIRKO, false, 0, 2, 1)); assertEquals(1, Modo.nextIdx(Modo.MIRKO, false, 0, 2, 2)); assertEquals(1, Modo.nextIdx(Modo.MIRKO, false, 1, 2, 3))
        assertEquals("MaxPlayer resta", 0, Modo.nextIdx(Modo.MAX, false, 0, 2, 2)); assertEquals(0, Modo.nextIdx(Modo.MIRKO, false, 0, 1, 2))
    }
    @Test fun versionePiuLeggeraSoloSeSiBloccaDavvero() {
        assertFalse(Modo.lighter(Modo.MIRKO, true, 2, 2, 0)); assertTrue(Modo.lighter(Modo.MIRKO, true, 3, 0, 0)); assertTrue(Modo.lighter(Modo.MIRKO, true, 0, 3, 1))
        assertFalse("al massimo due volte", Modo.lighter(Modo.MIRKO, true, 9, 9, 2)); assertFalse("mai partito", Modo.lighter(Modo.MIRKO, false, 9, 0, 0)); assertFalse("Max resta sulla qualità scelta", Modo.lighter(Modo.MAX, true, 9, 9, 0))
    }
    @Test fun scortaIn4K() {
        assertEquals("chiavetta da 1 GB, memoria buona", 38, SafeLoad.capMb(16, 12_000, 384, 260, false))
        assertEquals("memoria già poca: come prima", 16, SafeLoad.capMb(16, 12_000, 384, 260, true))
        assertEquals("poca memoria libera", 24, SafeLoad.capMb(16, 12_000, 384, 120, false)); assertEquals("mai meno di prima", 16, SafeLoad.capMb(16, 12_000, 64, 20, false))
        assertTrue(SafeLoad.capMb(32, 60_000, 512, 2_000, false) <= 80)
    }

    @Test fun nonDisponibileSoloSeNonParte() {
        assertFalse(Modo.stop(false, 3)); assertTrue(Modo.stop(false, 4))
        assertFalse("era partito: si riprova sempre", Modo.stop(true, 500))
    }

    @Test fun scortaAncheDallAnteprima() {
        for (tiny in listOf(true, false)) {
            val o = Modo.preview(Modo.MIRKO, tiny, 0, Line.GOOD); val b = Modo.buf(Modo.MIRKO, tiny)
            org.junit.Assert.assertEquals("Ottimale resta com'era", listOf(b.min, b.max, b.start, b.rebuffer, b.mb, b.back), listOf(o.min, o.max, o.start, o.rebuffer, o.mb, o.back))
            for (s in listOf(5, 8)) { val x = Modo.preview(Modo.MIRKO, tiny, s, Line.GOOD); org.junit.Assert.assertEquals("parte come la 4.1.19", listOf(b.start, b.rebuffer), listOf(x.start, x.rebuffer)); org.junit.Assert.assertTrue(x.max > x.start && x.min >= x.start) }
        }
    }

    /** 4.1.23: «Scorta» e «Buffer» aggiunti al profilo valgono anche sul primo canale aperto dall'anteprima */
    @Test fun scortaAggiuntaDallAnteprima() {
        for (m in listOf(Modo.MIRKO, Modo.MAX)) for (tiny in listOf(true, false)) {
            val b = Modo.preview(m, tiny, 0, Line.GOOD)
            org.junit.Assert.assertSame("senza scorta niente cambia", b, Modo.previewStab(b, 0))
            for (s in listOf(10, 20, 30)) {
                val x = Modo.previewStab(b, s)
                org.junit.Assert.assertEquals("si parte e si riparte come prima", listOf(b.min, b.start, b.rebuffer, b.mb), listOf(x.min, x.start, x.rebuffer, x.mb))
                org.junit.Assert.assertEquals("la scorta chiesta ci sta", s * 1_000L, Steady.targetMs(s, x.max))
            }
            val set = Players.Buf(24_000, 96_000, 1_280, 4_800, 38, 0)
            val g = Modo.preview(m, tiny, 0, Line.GOOD, set)
            org.junit.Assert.assertEquals("Buffer Grande", listOf(24_000, 96_000, b.start, b.rebuffer), listOf(g.min, g.max, g.start, g.rebuffer)); org.junit.Assert.assertTrue(g.mb >= 38)
            org.junit.Assert.assertEquals("i secondi scelti dal titolare vincono", Modo.preview(m, tiny, 5, Line.GOOD).max, Modo.preview(m, tiny, 5, Line.GOOD, set).max)
        }
    }

    /** 4.1.21: il profilo lo dice il pannello, le voci aggiunte non lo tolgono */
    @Test fun dettoDalPannello() {
        org.junit.Assert.assertEquals(Modo.MIRKO, Modo.pick("mt", Modo.OFF)); org.junit.Assert.assertEquals(Modo.MAX, Modo.pick("mxp", Modo.MIRKO))
        for (m in listOf(Modo.OFF, Modo.MIRKO, Modo.MAX)) org.junit.Assert.assertEquals("pannello che non lo dice: come prima", m, Modo.pick(null, m))
        // adattiva aggiunta: scende al secondo blocco, anche con Max; senza, tutto come nella 4.1.20
        org.junit.Assert.assertTrue(Modo.lighter(Modo.MIRKO, true, 0, 2, 0, true)); org.junit.Assert.assertFalse(Modo.lighter(Modo.MIRKO, true, 0, 2, 0))
        org.junit.Assert.assertTrue(Modo.lighter(Modo.MAX, true, 2, 0, 0, true)); org.junit.Assert.assertFalse(Modo.lighter(Modo.MAX, true, 9, 9, 0)); org.junit.Assert.assertFalse(Modo.lighter(Modo.OFF, true, 9, 9, 0, true))
        // scorta: quella del profilo, se il pannello non ne aggiunge una
        org.junit.Assert.assertTrue(Modo.ownBuf(Modo.MIRKO, "balanced", 0)); org.junit.Assert.assertFalse(Modo.ownBuf(Modo.MIRKO, "stable", 0)); org.junit.Assert.assertFalse(Modo.ownBuf(Modo.MAX, "balanced", 8)); org.junit.Assert.assertFalse(Modo.ownBuf(Modo.OFF, "balanced", 0))
    }
}
