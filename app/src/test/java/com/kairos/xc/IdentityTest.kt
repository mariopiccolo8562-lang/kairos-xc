package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 6 dicembre 2026: la TV reinstallata con la 3.5 deve presentarsi con il segreto «di una volta» (quello della 3.4, che il pannello
 * conosce), altrimenti riceve «locked» e la lista resta a zero canali. I valori attesi sono calcolati a parte (sha256 + base64 url).
 */
class IdentityTest {
    @Test fun ilSegretoDiUnaVoltaEQuelloDella34() {
        assertEquals("Iw0cYdg8aB0zpjm_Yf0pAn1g8oR3uG6jUFmMBq_c_4s", Identity.legacySecret("com.kairos.xc", "0123456789abcdef", "com.kairos.xc"))
        assertEquals("SPc5-8SE1v6NXMgI7FP8vvlwyhiRmmug6irhI1c0kHM", Identity.legacySecret("com.kairos.xc", "a1b2c3d4e5f60718", "com.kairos.xc"))
    }

    @Test fun ilSegretoVaBenePerIlPannello() {
        val s = Identity.legacySecret("com.kairos.xc", "0123456789abcdef", "com.kairos.xc")
        assertTrue(Rekey.validSecret(s))
        assertEquals(43, s.length) // 32 byte in base64 senza «=»
        assertFalse(s.contains('+') || s.contains('/') || s.contains('='))
    }

    @Test fun ilCodiceEQuelloDella34() {
        assertEquals("KXLZ-GKTJ", Identity.code("com.kairos.xc", "0123456789abcdef"))
        assertEquals("KXBN-57L4", Identity.code("com.kairos.xc", "a1b2c3d4e5f60718"))
    }

    @Test fun identificativoBuonoONo() {
        assertTrue(Identity.stable("0123456789abcdef"))
        assertFalse(Identity.stable(""))
        assertFalse(Identity.stable("1234567"))            // troppo corto
        assertFalse(Identity.stable("9774d56d682e549c"))   // uguale per tutti su certi box
        assertFalse(Identity.stable("0000000000000000"))   // tutti zeri
    }

    @Test fun base64UrlSenzaUguale() {
        assertEquals("AP8QAQ", Identity.b64url(byteArrayOf(0, 0xFF.toByte(), 16, 1)))
        assertEquals("--8", Identity.b64url(byteArrayOf(0xFB.toByte(), 0xEF.toByte())))
        assertEquals("Pg", Identity.b64url(byteArrayOf(62)))
        assertEquals("", Identity.b64url(ByteArray(0)))
    }
}
