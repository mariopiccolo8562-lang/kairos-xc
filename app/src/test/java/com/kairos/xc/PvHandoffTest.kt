package com.kairos.xc

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PvHandoffTest {
    @Test fun fireTvUnVideoAllaVolta() {
        assertFalse(PvHandoff.twoVideosOk("Amazon", "AFTMM"))
        assertFalse(PvHandoff.twoVideosOk("Amazon", "AFTKRT"))
        assertFalse(PvHandoff.twoVideosOk(null, "AFTSS"))
        assertTrue(PvHandoff.twoVideosOk("Xiaomi", "MiTV-AFKR0"))
        assertTrue(PvHandoff.twoVideosOk("Philips", "TA5"))
        assertTrue(PvHandoff.twoVideosOk(null, null))
    }
}
