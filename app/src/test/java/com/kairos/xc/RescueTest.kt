package com.kairos.xc

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.0.5: l'app appesa durante la visione riparte da sola, al massimo 2 volte in 10 minuti */
class RescueTest {
    private val now = 10_000_000L

    @Test fun riparte() {
        assertTrue(Rescue.wanted(true, true, 8_000L, emptyList(), now))
        assertTrue(Rescue.wanted(true, true, 30_000L, listOf(now - 11 * 60_000L), now))
    }

    @Test fun soloQuandoServe() {
        assertFalse("non nel lettore", Rescue.wanted(false, true, 20_000L, emptyList(), now))
        assertFalse("app non a video", Rescue.wanted(true, false, 20_000L, emptyList(), now))
        assertFalse("solo un rallentamento", Rescue.wanted(true, true, 7_000L, emptyList(), now))
        assertFalse("già 2 volte in 10 minuti", Rescue.wanted(true, true, 20_000L, listOf(now - 60_000L, now - 120_000L), now))
    }
}
