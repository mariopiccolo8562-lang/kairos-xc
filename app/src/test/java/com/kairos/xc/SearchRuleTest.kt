package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ricerca per nome ([SearchRule]): parole in qualunque ordine, spazi e trattini che non contano. Nomi di canali inventati. */
class SearchRuleTest {
    private val names = listOf("ROMA TV HD", "AS ROMA CHANNEL FHD", "DAZN 1 ROMA - NAPOLI", "Sky Sport MotoGP FHD", "MOTO GP 4K", "SKY SPORT UNO HD", "JUVENTUS TV", "Cinema Romance", "Rai 1")
    private fun find(text: String) = names.filter { SearchRule.matches(it, text) }

    @Test
    fun unaParolaTrovaTuttiICanaliCheLaContengono() {
        // «roma»: anche dentro un nome più lungo; maiuscole e minuscole non contano
        assertEquals(listOf("ROMA TV HD", "AS ROMA CHANNEL FHD", "DAZN 1 ROMA - NAPOLI", "Cinema Romance"), find("roma"))
        assertEquals(listOf("JUVENTUS TV"), find("Juve"))
        assertEquals(listOf("DAZN 1 ROMA - NAPOLI"), find("napoli"))
    }

    @Test
    fun spaziETrattiniNonContano() {
        // prima «moto gp» non trovava «MotoGP» (e «motogp» non trovava «MOTO GP»)
        assertEquals(listOf("Sky Sport MotoGP FHD", "MOTO GP 4K"), find("moto gp"))
        assertEquals(listOf("Sky Sport MotoGP FHD", "MOTO GP 4K"), find("motogp"))
        assertEquals(listOf("Sky Sport MotoGP FHD", "MOTO GP 4K"), find("moto-gp"))
        assertEquals(listOf("DAZN 1 ROMA - NAPOLI"), find("roma napoli"))
    }

    @Test
    fun paroleInQualunqueOrdine() {
        assertEquals(listOf("SKY SPORT UNO HD"), find("sky uno"))
        assertEquals(listOf("SKY SPORT UNO HD"), find("uno sky"))
        assertEquals(listOf("Sky Sport MotoGP FHD", "SKY SPORT UNO HD"), find("sky sport"))
        assertTrue(find("sky cinema uno").isEmpty()) // tutte le parole devono esserci
    }

    @Test
    fun servonoAlmenoDueCaratteri() {
        assertFalse(SearchRule.ok(""))
        assertFalse(SearchRule.ok(" r "))
        assertFalse(SearchRule.ok("- ."))
        assertTrue(SearchRule.ok("r1"))
        assertTrue(find("r").isEmpty())
    }

    @Test
    fun alPiuQuattroParole() {
        assertEquals(listOf("a", "b", "c", "d"), SearchRule.words("  a  b c d e f "))
        assertEquals("motogp4k", SearchRule.squash("moto-gp_4.k"))
    }

    @Test
    fun rigaDelConto() {
        assertEquals("12 canali · 3 film · 1 serie", SearchRule.summary(12, 3, 1))
        assertEquals("1 canale", SearchRule.summary(1, 0, 0))
        assertEquals("2 film", SearchRule.summary(0, 2, 0))
        assertEquals("", SearchRule.summary(0, 0, 0))
        // arrivati al massimo si dice che sono i primi
        assertEquals("300 canali (i primi)", SearchRule.summary(300, 0, 0))
    }
}
