package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.25 «Film stabili» (voce «x.film» del pannello) */
class FilmTest {
    @Test fun spentaFinchéIlPannelloNonLaManda() {
        assertFalse(Film.on(null)); assertFalse(Film.on("off")); assertFalse("valore strano", Film.on("si")); assertTrue(Film.on("on"))
    }

    @Test fun misura() {
        assertEquals("9 secondi di film in 10", 0.9, Film.ratio(9_000, 10_000), 0.001)
        assertEquals("meno di 3 secondi non dicono niente", 0.0, Film.ratio(2_000, 2_900), 0.0)
        assertEquals(0.0, Film.ratio(0, 10_000), 0.0); assertEquals(0.0, Film.ratio(-5, 10_000), 0.0)
        assertEquals("10 MB in 10 secondi = 8 Mbps", 8.0, Film.mbps(10_000_000, 10_000), 0.001)
        assertEquals(0.0, Film.mbps(10_000_000, 1_000), 0.0); assertEquals(0.0, Film.mbps(0, 10_000), 0.0)
        assertEquals("arrivano 7,2 Mbps a 0,9: ne servono 8", 8.0, Film.needMbps(7.2, 0.9), 0.001)
        assertEquals(0.0, Film.needMbps(7.2, 0.0), 0.0); assertEquals(0.0, Film.needMbps(0.0, 0.9), 0.0)
    }

    @Test fun scortaPerGuardareDieciMinuti() {
        assertEquals("film che arriva a 0,9: un minuto di scorta", 60_000L, Film.reserveMs(1, 0.9))
        assertEquals("a 0,95: mezzo minuto", 30_000L, Film.reserveMs(1, 0.95))
        assertEquals("molto lento: mai più di un minuto", Film.MAX_RESERVE_MS, Film.reserveMs(1, 0.5))
        assertEquals("server veloce, primo blocco: 10 secondi", 10_000L, Film.reserveMs(1, 3.0))
        assertEquals("non misurato: conta il numero dei blocchi", listOf(10_000L, 20_000L, 30_000L, 45_000L, 45_000L), (1..5).map { Film.reserveMs(it, 0.0) })
        assertEquals("vale la più grande delle due", 45_000L, Film.reserveMs(4, 0.97))
        assertEquals(0L, Film.byRatio(1.0)); assertEquals(0L, Film.byRatio(0.0)); assertEquals(0L, Film.byRatio(-1.0))
    }

    @Test fun quandoSiRiparte() {
        assertEquals(listOf(20_000L, 40_000L, 120_000L), listOf(5_000L, 20_000L, 60_000L).map { Film.waitMs(it) })
        assertFalse("ancora in attesa", Film.go(10_000, 30_000, 5_000, 60_000, 0, 0))
        assertTrue("scorta pronta", Film.go(30_000, 30_000, 5_000, 60_000, 0, 0))
        assertTrue("tempo scaduto", Film.go(10_000, 30_000, 60_000, 60_000, 0, 0))
        assertTrue("memoria della scorta piena", Film.go(10_000, 30_000, 5_000, 60_000, Film.FULL_MS, 0))
        assertTrue("server muto", Film.go(10_000, 30_000, 5_000, 60_000, 0, Film.MUTE_MS))
        assertFalse(Film.go(10_000, 30_000, 5_000, 60_000, Film.FULL_MS - 1, Film.MUTE_MS - 1))
    }

    @Test fun unFilmMessoInPausaRestaInPausa() {
        // il cliente preme OK mentre gira la rotellina; poi il film è «pronto» con 6 secondi da parte e ne vorrebbe 30: senza questa regola
        // l'app faceva scorta e alla fine lo faceva ripartire lei
        assertFalse("in pausa: niente scorta, quindi niente ripartenza", Film.pauseFor(false, 6_000, 30_000))
        assertTrue("senza pausa: scorta e poi si riparte", Film.pauseFor(true, 6_000, 30_000))
        assertFalse("scorta già pronta: non ci si ferma", Film.pauseFor(true, 30_000, 30_000))
        val pa = java.io.File("src/main/java/com/kairos/xc/PlayerActivity.kt").readText()
        for (f in listOf("private fun filmCushion(", "private fun cushion(", "private fun startCushion("))
            assertTrue(f, pa.substringAfter(f).substringBefore("cushioning = true").contains("Film.pauseFor(p.playWhenReady, "))
        assertTrue("un film in pausa non si ricarica da solo, né per attesa lunga né per un errore",
            pa.contains("p.playbackState != Player.STATE_BUFFERING || filmPaused()") && pa.contains("if (filmPaused()) { hideSpin(); bufferingSince = 0L; return }"))
    }

    @Test fun percentualeEScritta() {
        assertEquals(50, Film.pct(15_000, 30_000)); assertEquals("mai 100: a 100 si è già ripartiti", 99, Film.pct(40_000, 30_000))
        assertEquals(0, Film.pct(-10, 30_000)); assertEquals(99, Film.pct(1, 0))
        assertTrue(Film.text(45).contains("45%")); assertFalse("nessuna colpa a video", Film.text(45).contains("server", true))
    }

    @Test fun piùFilmDaParteSenzaToccareLaPartenza() {
        val b = Film.buf(Players.Buf(25_000, 90_000, 6_000, 6_000, 64, 12_000), false)
        assertEquals(listOf(30_000, 150_000, 6_000, 6_000, 64, 12_000), listOf(b.min, b.max, b.start, b.rebuffer, b.mb, b.back))
        assertEquals("TV in modalità leggera (1 GB compresi): un minuto e mezzo", 90_000, Film.buf(Players.Buf(25_000, 50_000, 6_000, 6_000, 32, 0), true).max)
        assertEquals("mai meno di prima", 200_000, Film.buf(Players.Buf(40_000, 200_000, 6_000, 6_000, 64, 0), false).max)
    }

    @Test fun tettoDiMemoria() {
        assertEquals("memoria larga: 128 MB", 128, Film.capMb(64, 512, 900, false))
        assertEquals("un quarto della memoria dell'app", 96, Film.capMb(64, 384, 900, false))
        assertEquals("un quinto di quella libera", 80, Film.capMb(64, 512, 400, false))
        assertEquals("mai meno di prima", 64, Film.capMb(64, 192, 100, false))
        assertEquals("memoria già poca: la misura di prima", 64, Film.capMb(64, 512, 900, true))
        assertEquals("TV in modalità leggera: la misura di prima, come la diretta", 24, Film.capMb(24, 256, 300, false, light = true))
        assertTrue(Film.text(40).startsWith(Film.PREFIX))
    }
}
