package com.kairos.xc

import org.junit.Assert.*
import org.junit.Test

class DiarioTest {
    private var t = 100_000L
    private val d = Diario()
    private val out = ArrayList<Diario.Ep>()
    private fun go(sec: Int, moving: Boolean, on: Boolean = true, how: String = Diario.SPIN) { repeat(sec) { t += 1_000; d.tick(t, on, moving, how)?.let { out.add(it) } } }
    private fun opened() { d.open(t); go(5, true) }

    @Test fun visioneBuona() { opened(); go(600, true); assertTrue(out.isEmpty()); assertNull(d.leave(t, "uscito")) }
    @Test fun attesaBreveNonSiVede() { opened(); go(2, false); go(10, true); assertTrue(out.isEmpty()) }
    @Test fun rotellinaConDurata() {
        opened(); go(18, false); go(5, true)
        assertEquals(1, out.size); assertEquals("ripartito", out[0].end); assertEquals(Diario.SPIN, out[0].kind); assertEquals(18_000.0, out[0].ms.toDouble(), 1_100.0)
    }
    @Test fun riapertureNelloStessoBlocco() {
        opened(); go(10, false); d.reopened("http 502"); go(1, true); go(10, false); d.reopened("fermo"); go(5, true)
        assertEquals(1, out.size); assertEquals(2, out[0].tries); assertEquals("fermo", out[0].why); assertTrue(out[0].ms >= 20_000)
    }
    @Test fun cambioCanaleSenzaBlocco() { opened(); go(60, true); assertNull(d.leave(t, "cambiato canale")) }
    @Test fun cambioCanaleDuranteIlBlocco() { opened(); go(12, false); val e = d.leave(t, "cambiato canale")!!; assertEquals("cambiato canale", e.end); assertTrue(e.ms in 11_000..13_000) }
    @Test fun filmMandatoAvanti() { opened(); go(9, false, on = false); go(10, true); assertTrue(out.isEmpty()) }
    @Test fun pausaLunga() { opened(); go(600, false, on = false); go(10, true); assertTrue(out.isEmpty()) }
    @Test fun tvCheDormiva() { opened(); t += 3_600_000; go(1, false); go(1, false); go(10, true); assertTrue(out.isEmpty()) }
    @Test fun dormivaDuranteIlBlocco() { opened(); go(2, false); t += 3_600_000; assertNull(d.leave(t, "uscito")) }
    @Test fun avvioLento() {
        d.open(t); go(5, false); assertNull(d.leave(t, "cambiato canale")) // zapping
        d.open(t); go(12, false); val e = d.leave(t, "cambiato canale")!!; assertEquals(Diario.START, e.kind)
        d.open(t); go(12, false); go(60, true); assertTrue(out.isEmpty()) // partito piano ma partito
        d.open(t); go(3, false); assertEquals("non disponibile", d.leave(t, "non disponibile")!!.end)
    }
    @Test fun bloccoContinuo() { opened(); repeat(4) { go(5, false); go(20, true) }; assertEquals(4, out.size) }
    @Test fun immagineNera() { opened(); go(15, false, how = Diario.BLACK); go(3, true); assertEquals(Diario.BLACK, out[0].kind) }
    @Test fun contoVisti() {
        opened(); go(2, false); assertFalse(d.justSeen(t)); go(2, false); assertTrue(d.justSeen(t)); assertFalse(d.justSeen(t)); assertTrue(d.nowMs(t) >= 3_000)
        go(5, true); assertEquals(0L, d.nowMs(t)); go(5, false); assertTrue(d.justSeen(t))
    }
}
