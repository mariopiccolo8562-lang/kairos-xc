package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Test

/** 4.1.0: immagine ferma in diretta → prima un'altra versione, poi «Canale non disponibile» */
class FreezeCapTest {
    @Test fun ordine() {
        assertEquals(4, FreezeCap.FREEZE_SEC)
        assertEquals("other", FreezeCap.decide(false))
        assertEquals("stop", FreezeCap.decide(true))
        assertEquals("stop", FreezeCap.decide(true, 30_000L))
        assertEquals("4.1.2: dopo 2 minuti buoni si ricomincia", "other", FreezeCap.decide(true, 121_000L))
    }
    @Test fun poi_vlc() {
        assertEquals(true, FreezeCap.vlc("auto", 900)); assertEquals(true, FreezeCap.vlc("exo", 1300)); assertEquals(true, FreezeCap.vlc("exo", 0))
        assertEquals("1 GB con ExoPlayer scelto: resta il messaggio", false, FreezeCap.vlc("exo", 950))
    }
}
