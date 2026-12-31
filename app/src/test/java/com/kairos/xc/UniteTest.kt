package com.kairos.xc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UniteTest {
    private fun same(vararg n: String) = n.forEach { assertEquals(n[0] + " / " + it, Unite.key(n[0]), Unite.key(it)) }
    private fun diff(a: String, b: String) = assertNotEquals("$a / $b", Unite.key(a), Unite.key(b))
    private fun f(vararg n: String) = Unite.folders(n.mapIndexed { i, s -> Unite.F("c$i", "p", s) })
    private fun p(vararg n: String) = Unite.pick(n.map { Unite.ch(it, Quality.rank(it), Quality.hevc(it)) })

    @Test fun stessiNomi() {
        same("SKY SPORT", "Sky Sport FHD", "SKY SPORT (HD)", "sky-sport 4K", "Sky Sport H.265", "Sky Sport full hd", "SKY SPORT ᶠᴴᴰ", "Sky Sport backup", "Ský Sport ULTRA HD")
        same("IT: Rai 1", "IT | RAI 1 HD", "it - Rai1 FHD")
    }

    @Test fun nomiDiversi() {
        diff("Sky Cinema +1", "Sky Cinema 1"); diff("Sky Cinema +1", "Sky Cinema"); diff("Sky Sport 24", "Sky Sport"); diff("Canale 1 1", "Canale 11")
        diff("Canal+", "Canal"); diff("UK: Eurosport 1", "IT: Eurosport 1"); diff("WWE RAW", "WWE"); diff("Rai 1", "Rai 11"); diff("Canale 720", "Canale 480")
    }

    @Test fun daLasciareCosi() { for (s in listOf("", "4K", "HD", "#### SPORT ####", "---- SKY HD ----", "** FHD **", "2160p", "123", "1080")) assertEquals(s, "", Unite.key(s)) }

    @Test fun cartelle() {
        val g = f("SPORT FHD", "CINEMA", "Sport", "SPORT HD", "4K", "4K UHD", "SPORT +1")
        assertEquals(listOf("c0", "c1", "c4", "c5", "c6"), g.map { it.id })
        assertEquals(listOf("c0", "c2", "c3"), g[0].ids)
        assertEquals("Sport", g[0].name)
        assertEquals("CINEMA", g[1].name)
        assertEquals("DAZN", f("DAZN (FHD)", "DAZN HD")[0].name)
        assertEquals("IT | SKY", f("IT | SKY - FHD", "IT | SKY - HD")[0].name)
    }

    @Test fun cartelleAParte() {
        assertEquals(2, Unite.folders(listOf(Unite.F("a", "p", "Sport"), Unite.F("b", "q", "Sport HD"))).size) // due liste diverse
        assertEquals(2, Unite.folders(listOf(Unite.F("a", "p", "Sport"), Unite.F("b", "p", "Sport HD", solo = true))).size)
    }

    @Test fun unCanaleUnaVolta() {
        val r = p("Uno HD", "Due HD", "Tre SD", "Uno FHD", "Due HEVC FHD", "Uno SD")
        assertArrayEquals(intArrayOf(3, 1, 2), r.map) // al posto della prima copia, il FHD; mai l'HEVC se c'è l'HD normale
        assertArrayEquals(intArrayOf(0, 1, 2, 0, 1, 0), r.at)
    }

    @Test fun il4kResta() { assertArrayEquals(intArrayOf(0, 2), p("Uno FHD", "Uno HD", "Uno 4K").map) }

    @Test fun eventiConLoStessoNome() {
        assertArrayEquals(intArrayOf(0, 1, 2, 3), p("Evento", "Evento", "Evento", "Evento").map)
        assertArrayEquals(intArrayOf(0), p("Evento", "Evento", "Evento").map) // fino a tre sono copie di riserva
        assertArrayEquals(intArrayOf(0, 1), p("### HD ###", "### HD ###").map)
    }

    @Test fun vuoto() { assertEquals(0, p().map.size) }

    @Test fun piuUnoNonEUnAltroCanale() {
        // chiave delle versioni: un «+1» che non va non passa al canale numero 1
        assertNotEquals(Quality.key("Sky Cinema +1 HD"), Quality.key("Sky Cinema 1 HD"))
        assertEquals(Quality.key("Sky Cinema +1 HD"), Quality.key("Sky Cinema +1 FHD"))
        assertEquals("sport1", Quality.key("Sport 1 FHD"))
    }

    @Test fun tantiCanaliInFretta() {
        val n = (0 until 20_000).map { "IT: Canale ${it / 3} " + listOf("FHD", "HD", "SD")[it % 3] }
        val t = System.nanoTime()
        assertEquals(6_667, p(*n.toTypedArray()).map.size)
        assert((System.nanoTime() - t) / 1_000_000 < 3_000)
    }

    /** la copia nascosta fa da riserva: subito se il server dice «non c'è», al secondo guaio negli altri casi; la volta dopo si parte da quella che va */
    @Test fun riserva() {
        assertTrue(Unite.due(1, 404)); assertTrue(Unite.due(1, 410)); assertFalse(Unite.due(1, 502)); assertFalse("il server non risponde: può essere un singhiozzo", Unite.due(1, 0)); assertTrue(Unite.due(2, 0)); assertTrue(Unite.due(2, 502))
        assertEquals("", Unite.known("a", 0)); Unite.works("a", "b", 1_000); assertEquals("b", Unite.known("a", 2_000)); assertEquals("dopo mezz'ora si torna a quella scelta", "", Unite.known("a", 1_001 + Unite.KEEP_MS))
        Unite.works("a", "a", 3_000); assertEquals("quella scelta è tornata a posto", "", Unite.known("a", 3_001)); Unite.works("a", "b", 1_000); Unite.forget("a"); assertEquals("", Unite.known("a", 1_001)); Unite.works("", "b", 0); assertEquals("", Unite.known("", 1))
        for (i in 0..80) Unite.works("k$i", "x", 0); assertEquals("ne tiene poche", "", Unite.known("k0", 1)); assertEquals("x", Unite.known("k80", 1))
    }
    /** nel lettore: solo con la lista ridotta, mai su un canale già visto, mai con la linea rifiutata o occupata */
    @Test fun riservaNelLettore() {
        val p = java.io.File("src/main/java/com/kairos/xc/PlayerActivity.kt").readText()
        val i = p.indexOf("&& modeCopy(kind, why)) return"); assertTrue(i > 0); val c = p.substring(i - 420, i)
        for (x in listOf("Unite.now()", "Unite.due(modeFails, http)", "!modePlayed", "!modeShown", "!refused", "!busy", "urlIdx == was", "!held")) assertTrue(x, c.contains(x))
        assertTrue("canale nuovo: il giro delle copie ricomincia", p.contains("copyRest = 0L; copyFrom = 0L"))
    }
}
