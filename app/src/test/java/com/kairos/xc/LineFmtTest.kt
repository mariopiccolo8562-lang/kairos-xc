package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class LineFmtTest {
    private var saved = ""
    @Before fun setUp() { LineFmt.io = ({ saved } to { s: String -> saved = s }); LineFmt.clear() }

    @Test fun dopoDueCanaliBuoniInHls_eTsChesiBlocca_laLineaPreferisceHls() {
        val t = 1_000_000_000L
        assertNull(LineFmt.preferred("linea1", t))
        LineFmt.bad("linea1", 0, t)
        LineFmt.good("linea1", 1, t + 1)
        assertNull(LineFmt.preferred("linea1", t + 2)) // un canale solo non basta
        LineFmt.good("linea1", 1, t + 3)
        assertEquals(1, LineFmt.preferred("linea1", t + 4))
        assertNull(LineFmt.preferred("linea2", t + 4)) // le altre linee non cambiano
    }

    @Test fun seIlTsVaBeneLoStesso_nienteCambio() {
        val t = 2_000_000_000L
        LineFmt.good("l", 1, t); LineFmt.good("l", 1, t)
        assertNull(LineFmt.preferred("l", t)) // il TS non è mai fallito
        LineFmt.bad("l", 0, t); LineFmt.good("l", 0, t); LineFmt.good("l", 0, t)
        assertNull(LineFmt.preferred("l", t)) // il TS va più volte di quante fallisce
    }

    @Test fun siRicordaDopoLaChiusuraESiDimenticaDopoSetteGiorni() {
        val t = 3_000_000_000L
        LineFmt.bad("l", 0, t); LineFmt.good("l", 1, t); LineFmt.good("l", 1, t)
        // app riaperta: si rilegge dal testo salvato
        val txt = saved
        LineFmt.io = ({ txt } to { s: String -> saved = s })
        val f = LineFmt::class.java.getDeclaredField("loaded"); f.isAccessible = true; f.setBoolean(LineFmt, false)
        val mm = LineFmt::class.java.getDeclaredField("m"); mm.isAccessible = true; (mm.get(LineFmt) as MutableMap<*, *>).clear()
        assertEquals(1, LineFmt.preferred("l", t + 1))
        assertNull(LineFmt.preferred("l", t + LineFmt.KEEP_MS + 1))
    }
}
