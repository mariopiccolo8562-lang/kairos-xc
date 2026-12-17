package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.0.9: il canale UHD che si congela resta FHD per 12 ore su quella TV */
class UhdMemoTest {
    private val now = 100_000_000L
    @Test fun ricordato() {
        assertTrue(UhdMemo.avoid(mapOf("c5" to now - 3_600_000L), "c5", now))
        assertFalse(UhdMemo.avoid(mapOf("c5" to now - 13 * 3_600_000L), "c5", now))
        assertFalse(UhdMemo.avoid(emptyMap(), "c5", now))
    }
    @Test fun segnaEPulisce() {
        val m = UhdMemo.mark(mapOf("vecchio" to now - 13 * 3_600_000L, "i1" to now - 1_000L), "c5", now)
        assertEquals(setOf("i1", "c5"), m.keys)
    }
}
