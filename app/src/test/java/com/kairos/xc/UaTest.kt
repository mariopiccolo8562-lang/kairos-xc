package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.5.0: verso linee, guide e speed test l'app è anonima; il suo nome va solo al pannello */
class UaTest {
    @Test fun versoLeLineeNienteKairos() {
        val ua = Ua.generic("11", "AFTSSS")
        assertTrue(Ua.anonymous(ua))
        assertTrue(ua.startsWith("Mozilla/5.0 (Linux; Android 11; AFTSSS)"))
        assertFalse(ua.contains("XC"))
    }

    @Test fun versoIlPannelloIlNomeDiSempre() {
        val ua = Ua.panel("11", "AFTSSS", "3.5.0")
        assertFalse(Ua.anonymous(ua))
        assertTrue("il pannello riconosce l'app da «KairosXC/»", ua.contains("KairosXC/3.5.0"))
        assertTrue(ua.contains("KairosTV/3.5.0"))
    }

    @Test fun modelliConCaratteriStraniEVuoti() {
        assertEquals("Android", Ua.clean("  "))
        assertEquals("BoxTV", Ua.clean("Box\u00A0TV\u2122")) // caratteri non ASCII tolti, come prima
        assertTrue(Ua.generic("", "").startsWith("Mozilla/5.0 (Linux; Android 10; Android)"))
        assertTrue(Ua.generic("9", "X").all { it.code in 32..126 })
    }
}
