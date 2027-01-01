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

    // ---- 1 gennaio 2027: parola in qualunque punto, accenti, parola scritta male, titoli suggeriti (stesse storie in pro-cerca.test.mjs) ----
    private val films = listOf("Il Signore degli Anelli - Le due torri", "IT | Avatar (2009) FHD", "Avatar - La via dell'acqua", "La Città Incantata", "Spider-Man: No Way Home", "Interstellar", "Alla ricerca di Nemo", "Matrix", "Mare fuori", "Roma città aperta", "Aroma di caffè")
    private fun order(text: String): List<String> { val q = SearchRule.Q(text); return films.map { it to SearchRule.rank(SearchRule.fold(it), q) }.filter { it.second >= 0 }.sortedBy { it.second }.map { it.first } }
    private fun near(text: String): List<String> { val q = SearchRule.Q(text); return films.map { it to SearchRule.fuzzy(SearchRule.fold(it), q) }.filter { it.second < SearchRule.NO }.sortedBy { it.second }.map { it.first } }

    @Test
    fun parolaInMezzoEParoleSparse() {
        assertEquals(listOf(films[0]), order("anelli"))
        assertEquals(listOf(films[0]), order("anelli signore"))
        assertEquals(listOf(films[4]), order("spiderman"))
        assertEquals(listOf(films[2]), order("dell acqua"))
        assertTrue(order("signore matrix").isEmpty())
    }

    @Test
    fun accentiEOrdine() {
        assertEquals(listOf(films[3], films[9]), order("citta"))
        assertEquals(listOf(films[3], films[9]), order("CITTÀ"))
        assertEquals(listOf(films[9], films[10]), order("roma")) // prima la parola intera, poi quella dentro un'altra
        assertEquals(listOf(films[2], films[1]), order("avatar"))
    }

    @Test
    fun parolaScrittaMale() {
        assertEquals(listOf(films[0]), near("anellli"))
        assertEquals(listOf(films[0]), near("signroe degli aneli"))
        assertEquals(listOf(films[5]), near("intersellar"))
        assertEquals(listOf(films[5]), near("interstelar"))
        assertEquals(listOf(films[7]), near("matrxi"))
        assertTrue(near("zzzzzz").isEmpty())
        assertTrue(near("marx").none { it == "Mare fuori" && SearchRule.rank(SearchRule.fold(it), SearchRule.Q("marx")) >= 0 })
        assertFalse(SearchRule.canFuzzy(SearchRule.Q("rai"))) // parole corte: nessun errore perdonato
    }

    @Test
    fun titoliSuggeriti() {
        assertEquals("Avatar", SearchRule.title("IT | Avatar (2009) FHD"))
        assertEquals("4K", SearchRule.title("4K")) // se non resta niente, il nome com'è
        assertEquals(listOf("Avatar - La via dell'acqua"), SearchRule.tips(order("avatar"), "avatar")) // quello già scritto non si ripete
        assertEquals(listOf("Avatar - La via dell'acqua", "Avatar"), SearchRule.tips(order("avat"), "avat"))
        assertEquals(5, SearchRule.tips((1..9).map { "Film $it" }, "film").size)
    }
}
