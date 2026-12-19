package com.kairos.xc

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Novita4117Test {
    @Test fun temiSpentiDiSerieNelleUfficiali() {
        assertFalse(Temi.on(null, false)); assertTrue(Temi.on(null, true))
        assertTrue(Temi.on("on", false)); assertFalse(Temi.on("off", true))
        assertEquals(7, Temi.ALL.size); assertEquals(906, Temi.of("horror").mcc); assertEquals(7, Temi.ALL.map { it.mcc }.toSet().size)
        assertEquals("classico", Temi.of("sconosciuto").id); assertEquals(902, Temi.of("neon").mcc)
    }
    @Test fun chiusuraDaSola() {
        assertEquals(0, Idle.minutes(null, false)); assertEquals(10, Idle.minutes(null, true)); assertEquals(0, Idle.minutes("off", true))
        assertEquals(20, Idle.minutes("20", false)); assertEquals(0, Idle.minutes("7", false))
        assertTrue(Idle.due(10, 600_000, false, false)); assertFalse(Idle.due(10, 599_000, false, false))
        assertFalse("mai mentre guarda", Idle.due(10, 9_000_000, true, false)); assertFalse("mai mentre scarica", Idle.due(10, 9_000_000, false, true))
        assertFalse("spenta", Idle.due(0, 9_000_000, false, false))
    }
    @Test fun frasiPronte() {
        val p = Chat.PHRASES[0]
        assertEquals("Un canale non va: Canale Prova 1", Chat.compose(p, " Canale Prova 1 ")); assertEquals("Un canale non va", Chat.compose(p, ""))
        assertEquals("Voglio rinnovare", Chat.compose(Chat.PHRASES[1], "Canale Prova 1"))
        val m = Chat.parse(JSONObject("""{"msgs":[{"id":3,"me":1,"text":"Ciao","t":5},{"id":4,"me":0,"text":"Eccomi","t":6}]}"""))
        assertEquals(2, m.size); assertTrue(m[0].mine); assertFalse(m[1].mine); assertEquals(0, Chat.parse(null).size)
    }
}
