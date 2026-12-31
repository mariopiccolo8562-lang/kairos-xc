package com.kairos.xc

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.0.4: lista HLS rotta → subito il TS dello stesso canale */
class HlsBrokenTest {
    private val urls = listOf("http://server.esempio:8080/live/u/p/1.m3u8", "http://server.esempio:8080/live/u/p/1.ts")

    @Test fun codiciGiusti() {
        assertEquals(PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED, HlsBroken.MANIFEST_MALFORMED)
        assertEquals(PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED, HlsBroken.MANIFEST_UNSUPPORTED)
    }

    @Test fun passaAlTs() {
        assertEquals(1, HlsBroken.tsIdx(3002, true, "hls", false, urls, 0))
        assertEquals(1, HlsBroken.tsIdx(3004, true, "hls", false, urls, 0))
    }

    @Test fun soloQuandoServe() {
        assertEquals("già fatto su questo canale", -1, HlsBroken.tsIdx(3002, true, "hls", true, urls, 0))
        assertEquals("si legge già il TS", -1, HlsBroken.tsIdx(3002, true, "ts", false, urls, 1))
        assertEquals("film e serie no", -1, HlsBroken.tsIdx(3002, false, "hls", false, urls, 0))
        assertEquals("altro errore: la scala di sempre", -1, HlsBroken.tsIdx(2001, true, "hls", false, urls, 0))
        assertEquals("nessun TS", -1, HlsBroken.tsIdx(3002, true, "hls", false, listOf(urls[0]), 0))
    }

    @Test fun vlcSoloInAutomatico() {
        assertTrue(HlsBroken.viaVlc("auto", "B"))
        assertFalse("chiavetta da 1 GB", HlsBroken.viaVlc("auto", "D"))
        assertFalse("ExoPlayer scelto", HlsBroken.viaVlc("exo", "B"))
    }

    @Test fun codiciDelFlusso() {
        assertEquals(PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED, HlsBroken.CONTAINER_MALFORMED)
        assertEquals(PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED, HlsBroken.CONTAINER_UNSUPPORTED)
    }

    /** il lettore in piccolo: che cosa manda il server a ogni apertura → le aperture fatte («vod» o «hls») e se il video parte */
    private fun apri(server: List<String>): Pair<List<String>, Boolean> {
        val fatte = ArrayList<String>(); var forced = false; var worked = false
        for (manda in server) {
            fatte.add(if (forced) "hls" else "vod")
            val code = when { manda == "film" && !forced -> 0; manda == "hls" && forced -> 0; forced -> 3002; else -> 3003 }
            if (code == 0) { if (forced) worked = true; return fatte to true }
            if (HlsBroken.wrongGuess(code, forced, worked)) forced = false
            if (HlsBroken.mayGuess(code, forced, false)) forced = true
        }
        return fatte to false
    }

    @Test fun unErroreDelServerNonRovinaIlFilm() {
        // il server sbaglia (pagina di errore) e poi torna a posto: il film parte
        assertEquals(listOf("vod", "hls", "vod") to true, apri(listOf("errore", "errore", "film")))
        assertEquals(listOf("vod", "hls", "vod", "hls", "vod") to true, apri(listOf("errore", "errore", "errore", "errore", "film")))
        // un indirizzo senza estensione che è davvero HLS si apre come prima, anche dopo un errore
        assertEquals(listOf("vod", "hls") to true, apri(listOf("hls", "hls")))
        assertEquals(listOf("vod", "hls", "vod", "hls") to true, apri(listOf("errore", "errore", "hls", "hls")))
    }

    @Test fun aVisionePartitaNonSiCambiaFormato() {
        assertFalse("un pezzo rovinato a metà film", HlsBroken.mayGuess(3001, false, true))
        assertTrue(HlsBroken.mayGuess(3001, false, false))
        assertFalse("altri errori", HlsBroken.mayGuess(2004, false, false))
        assertFalse("con l'HLS era partito: resta HLS", HlsBroken.wrongGuess(3002, true, true))
        assertFalse("errore di rete: non dice niente sul formato", HlsBroken.wrongGuess(2001, true, false))
        assertFalse(HlsBroken.wrongGuess(3002, false, false))
    }

    @Test fun ilLettoreUsaLeRegole() {
        val src = java.io.File("src/main/java/com/kairos/xc/PlayerActivity.kt").readText()
        val torna = src.indexOf("if (HlsBroken.wrongGuess(code, forceHls, forceHlsOk)) forceHls = false")
        val prova = src.indexOf("if (HlsBroken.mayGuess(code, forceHls, firstReady)) {")
        assertTrue("prima si corregge, poi si riprova", torna in 1 until prova)
        assertTrue("prima del passaggio al TS", torna < src.indexOf("val tsI = HlsBroken.tsIdx("))
        assertEquals("film nuovo, un'altra copia dello stesso film o canale nuovo: si riparte da capo", 3, src.split("forceHls = false; forceHlsOk = false").size - 1)
        assertTrue(src.contains("if (forceHls) forceHlsOk = true"))
    }
}
