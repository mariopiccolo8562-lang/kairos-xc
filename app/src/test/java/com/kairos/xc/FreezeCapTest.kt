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
}
