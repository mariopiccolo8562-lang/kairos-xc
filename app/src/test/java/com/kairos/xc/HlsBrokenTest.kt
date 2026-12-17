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
}
