package com.kairos.xc

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** 4.0.2: HLS come la MirkoTeam: stesse due opzioni del TS diretto; distanza dalla diretta della XC solo se il canale non la dice */
class HlsFlaggedTest {
    @Test fun leDueOpzioni() {
        assertEquals(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS, HlsFlagged.FLAGS)
    }

    @Test fun distanzaDallaDiretta() {
        val item = MediaItem.Builder().setMediaId("canale-di-prova").build() // senza indirizzo: Uri di Android non c'è nelle prove JVM
        val out = HlsFlagged.withLive(item, 12_000L, C.RATE_UNSET, 1.02f)
        assertEquals(12_000L, out.liveConfiguration.targetOffsetMs)
        assertEquals(1.02f, out.liveConfiguration.maxPlaybackSpeed)
        assertEquals(C.RATE_UNSET, out.liveConfiguration.minPlaybackSpeed)
        // niente da cambiare: lo stesso oggetto
        assertSame(item, HlsFlagged.withLive(item, C.TIME_UNSET, C.RATE_UNSET, C.RATE_UNSET))
        // il canale la dice già: vince il canale
        val own = item.buildUpon().setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(5_000L).build()).build()
        assertEquals(5_000L, HlsFlagged.withLive(own, 12_000L, C.RATE_UNSET, C.RATE_UNSET).liveConfiguration.targetOffsetMs)
    }

    @org.junit.Test fun aftmmComeLaPro() {
        org.junit.Assert.assertFalse(HlsFlagged.useFor("B", "AFTMM"))
        org.junit.Assert.assertFalse(HlsFlagged.useFor("D", "AFTSS"))
        org.junit.Assert.assertTrue(HlsFlagged.useFor("B", "AFTKRT"))
        org.junit.Assert.assertTrue(HlsFlagged.useFor("C", null))
    }
}
