package com.kairos.xc

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MtOnlyTest {
    @Test fun comeMirkoTeamInDiretta() {
        assertTrue(MtOnly.ON)
        for (c in listOf("cap", "startGuard", "freeze", "stuck", "slow", "drain", "drainStart", "reduced", "solid", "fmtGood")) assertTrue(c, MtOnly.skip(c, true, true))
        assertFalse("film e serie come prima", MtOnly.skip("cap", false, true))
        assertFalse("gli errori veri si curano ancora", MtOnly.skip("vpn", true, true))
    }
}
