package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Formato TS/HLS per canale, con scadenza, e «formato già provato» contro il ping-pong (6 dicembre 2026) */
class FmtPrefTest {
    private val m = 60_000L
    @Before fun reset() { FmtPref.clear() }

    @Test fun diSerieSiParteDalPrimoFormato() {
        assertEquals(0, FmtPref.startIdx("pl|rai1", 10 * m, 2))
        assertEquals("un solo formato", 0, FmtPref.startIdx("pl|rai1", 10 * m, 1))
    }

    @Test fun ilFormatoBuonoValePerQuelCanaleENonPerIlPortale() {
        FmtPref.good("pl|rai1", 1, 10 * m)
        assertEquals(1, FmtPref.startIdx("pl|rai1", 11 * m, 2))
        assertEquals("altro canale dello stesso portale: come di serie", 0, FmtPref.startIdx("pl|rai2", 11 * m, 2))
    }

    @Test fun laPreferenzaScadeDopoMezzOra() {
        FmtPref.good("pl|rai1", 1, 10 * m)
        assertEquals(1, FmtPref.startIdx("pl|rai1", 39 * m, 2))
        assertEquals(0, FmtPref.startIdx("pl|rai1", 41 * m, 2))
    }

    @Test fun orologioRipartito() {
        FmtPref.good("pl|rai1", 1, 50 * m)
        assertEquals("istante nel futuro: dispositivo riavviato, si dimentica", 0, FmtPref.startIdx("pl|rai1", 5 * m, 2))
    }

    @Test fun formatoGiaProvatoFermaIlPingPong() {
        val k = "pl|sport1"
        // il TS (0) non va: si passa all'HLS (1)
        FmtPref.tried(k, 0, 10 * m)
        assertEquals(1, FmtPref.nextAlt(k, 0, 10 * m, 2))
        // anche l'HLS non va: non si torna sul TS, provato poco fa
        FmtPref.tried(k, 1, 10 * m + 15_000)
        assertNull("tutti provati: il passo «alt» si salta", FmtPref.nextAlt(k, 1, 10 * m + 20_000, 2))
        assertTrue(FmtPref.isTried(k, 0, 11 * m))
        // dopo 10 minuti si può riprovare
        assertEquals(0, FmtPref.nextAlt(k, 1, 21 * m, 2))
        assertFalse(FmtPref.isTried(k, 0, 21 * m))
    }

    @Test fun ilCanaleSuccessivoParteDalFormatoNonSegnato() {
        FmtPref.tried("pl|sport1", 0, 10 * m)
        assertEquals("il TS di questo canale non andava: si parte dall'HLS", 1, FmtPref.startIdx("pl|sport1", 11 * m, 2))
        assertEquals("un altro canale non c'entra", 0, FmtPref.startIdx("pl|sport2", 11 * m, 2))
    }

    @Test fun ilFormatoBuonoNonSiPrendeSeSegnato() {
        FmtPref.good("pl|rai1", 1, 10 * m)
        FmtPref.tried("pl|rai1", 1, 12 * m) // poi non è più andato
        assertEquals(0, FmtPref.startIdx("pl|rai1", 13 * m, 2))
        // torna a funzionare: il segno si toglie
        FmtPref.good("pl|rai1", 1, 14 * m)
        assertEquals(1, FmtPref.startIdx("pl|rai1", 15 * m, 2))
    }

    @Test fun chiaveVuotaIgnorata() {
        FmtPref.good("", 1, 10 * m); FmtPref.tried("", 0, 10 * m)
        assertEquals(0, FmtPref.startIdx("", 11 * m, 2))
    }
}
