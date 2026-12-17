package com.kairos.xc

import org.junit.Assert.assertFalse
import org.junit.Test

class PlayersHlsTest {
    @Test fun hlsComeLaPro() { assertFalse("4.1.9: HLS letto come nella Kairos Pro", Players.HLS_FLAGGED) }
}
