package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.5.2: dopo «non risponde» al massimo 3 nuovi tentativi automatici ogni 30 s, poi il messaggio chiaro */
class GiveUpTest {
    @Test fun treTentativiOgni30Secondi() {
        assertEquals(3, GiveUp.MAX)
        assertEquals(30_000L, GiveUp.DELAY_MS)
        assertTrue(GiveUp.more(0)); assertTrue(GiveUp.more(1)); assertTrue(GiveUp.more(2))
        assertFalse(GiveUp.more(3)); assertFalse(GiveUp.more(10))
    }

    @Test fun messaggioChiaroSenzaPromesse() {
        assertFalse(GiveUp.FINAL_LIVE.contains("Riprovo da solo"))
        assertFalse(GiveUp.FINAL_VOD.contains("Riprovo da solo"))
        assertTrue(GiveUp.FINAL_LIVE.contains("OK"))
    }

    /** una versione più leggera o un'altra copia del canale (scala dei rimedi) e il tentativo automatico non azzerano il conteggio */
    @Test fun unaVarianteNonAzzeraITentativi() {
        assertTrue("canale scelto dal cliente", GiveUp.resetsCount(variant = false, retry = false))
        assertFalse("versione più leggera / altra copia", GiveUp.resetsCount(variant = true, retry = false))
        assertFalse("tentativo automatico che riapre il canale", GiveUp.resetsCount(variant = false, retry = true))
        assertFalse(GiveUp.resetsCount(variant = true, retry = true))
        // giro completo: 3 tentativi, ognuno con la scala che passa a una variante, poi il messaggio chiaro
        var n = 0
        while (GiveUp.more(n)) { n++; if (GiveUp.resetsCount(variant = true, retry = false)) n = 0 }
        assertEquals(3, n)
    }
}
