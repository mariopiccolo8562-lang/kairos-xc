package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** tema e foto decisi dal pannello (4.1.18) */
class Novita4118Test {
    private val neon = Temi.mine("neon", "")
    @Test fun voceDelPannello() {
        val p = Temi.parse("tema-natale|fuoco|1763850600000|ab12|0")!!
        assertEquals("tema-natale", p.id); assertEquals("fuoco", p.base.id); assertTrue(p.photo); assertFalse(p.lock); assertEquals("tema-natale-1763850600000", p.key)
        assertFalse("uno stile non ha foto", Temi.parse("neon|neon|0|x|1")!!.photo); assertTrue(Temi.parse("neon|neon|0|x|1")!!.lock)
        for (s in listOf(null, "", "neon", "neon|neon|0|x", "../etc|neon|1|x|0", "tema-natale|boh|1|x|0", "tema-natale|fuoco|abc|x|0", "a/b|neon|5|x|0", "tema-natale|fuoco|-3|x|0")) assertNull("$s", Temi.parse(s))
    }
    @Test fun chiDecide() {
        val libero = Temi.parse("tema-natale|fuoco|5|aa|0"); val fisso = Temi.parse("tema-estate|fuoco|5|bb|1")
        assertEquals("senza pannello: il cliente", "neon", Temi.decide(null, true, neon, "").id)
        assertEquals("spenti: classico", "classico", Temi.decide(null, false, neon, "").id)
        assertEquals("arriva il tema del titolare", "tema-natale", Temi.decide(libero, true, neon, "").id)
        assertEquals("il cliente lo cambia: vale il suo", "neon", Temi.decide(libero, true, neon, "aa").id)
        assertEquals("cambio dopo: torna quello del titolare", "tema-natale", Temi.decide(Temi.parse("tema-natale|fuoco|5|cc|0"), true, neon, "aa").id)
        assertEquals("bloccato: sempre il suo", "tema-estate", Temi.decide(fisso, false, neon, "bb").id)
        assertEquals("tolto dal pannello: torna la scelta del cliente", "neon", Temi.decide(null, true, neon, "aa").id)
    }
    @Test fun sceltaDelCliente() {
        val m = Temi.mine("mia-1", "titanio|77"); assertEquals("mia-1", m.id); assertEquals("titanio", m.base.id); assertTrue(m.photo)
        assertEquals("classico", Temi.mine("mia-1", "").id); assertEquals("classico", Temi.mine("../x", "neon|4").id); assertEquals("orbita", Temi.mine("orbita", "").id)
    }
    @Test fun memoria() {
        assertEquals(1, Foto.sample(1600, 1280)); assertEquals(1, Foto.sample(1600, 960)); assertEquals(2, Foto.sample(3840, 1280)); assertEquals(4, Foto.sample(3840, 960)); assertEquals(1, Foto.sample(480, 960))
    }
}
