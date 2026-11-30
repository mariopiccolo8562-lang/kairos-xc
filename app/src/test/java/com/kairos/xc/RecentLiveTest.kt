package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** «Ultimi visti» dei canali ([RecentLive]): ordine, doppioni, canali di passaggio. Chiavi inventate (portale:numero). */
class RecentLiveTest {
    private val sec = 1000L
    private val t0 = 1_000_000L

    /** come fa Store.setLastLive: tiene l'elenco, quello di prima e l'ora dell'ultimo canale partito */
    private class Mem {
        var list = emptyList<String>()
        var before = emptyList<String>()
        var at = 0L
        fun play(k: String, now: Long): Boolean {
            val n = RecentLive.push(list, before, k, now, at) ?: return false
            list = n.list; before = n.before; at = now
            return true
        }
    }

    @Test
    fun ilCanaleNuovoVaInTestaSenzaDoppioni() {
        val m = Mem()
        m.play("p1:10", t0); m.play("p1:20", t0 + 60 * sec); m.play("p1:30", t0 + 120 * sec)
        assertEquals(listOf("p1:30", "p1:20", "p1:10"), m.list)
        // rivisto un canale già in elenco: sale in testa, non si ripete
        m.play("p1:10", t0 + 300 * sec)
        assertEquals(listOf("p1:10", "p1:30", "p1:20"), m.list)
    }

    @Test
    fun loStessoCanaleCheRiparteNonCambiaNiente() {
        val m = Mem()
        m.play("p1:10", t0); m.play("p1:20", t0 + 60 * sec)
        assertFalse(m.play("p1:20", t0 + 65 * sec))
        assertFalse(m.play("", t0 + 70 * sec))
        assertEquals(listOf("p1:20", "p1:10"), m.list)
    }

    @Test
    fun iCanaliDiPassaggioNonRestano() {
        // guardato a lungo il 10; poi su e giù col telecomando: 20, 30, 40 a due secondi l'uno; ci si ferma sul 40
        val m = Mem()
        m.play("p1:10", t0)
        var now = t0 + 600 * sec
        for (k in listOf("p1:20", "p1:30", "p1:40")) { m.play(k, now); now += 2 * sec }
        // il 20 e il 30 sono durati due secondi: fuori. Restano il 40 (dove ci si è fermati) e il 10
        assertEquals(listOf("p1:40", "p1:10"), m.list)
        // dopo un minuto sul 40 si passa al 50: il 40 resta
        m.play("p1:50", now + 60 * sec)
        assertEquals(listOf("p1:50", "p1:40", "p1:10"), m.list)
    }

    @Test
    fun passareSopraUnCanaleGiaInElencoNonLoToglieENonLoSposta() {
        // elenco: 10, 20, 30. Dalla cartella «Ultimi visti» si apre il 20 e dopo due secondi si passa al 30
        val m = Mem()
        m.play("p1:30", t0); m.play("p1:20", t0 + 60 * sec); m.play("p1:10", t0 + 120 * sec)
        m.play("p1:20", t0 + 600 * sec)
        assertEquals(listOf("p1:20", "p1:10", "p1:30"), m.list)
        m.play("p1:30", t0 + 602 * sec)
        // il 20 era di passaggio: torna dov'era (non sparisce), il 30 va in testa
        assertEquals(listOf("p1:30", "p1:10", "p1:20"), m.list)
    }

    @Test
    fun alPiuVenti() {
        val m = Mem()
        for (i in 1..30) m.play("p1:$i", t0 + i * 60 * sec)
        assertEquals(RecentLive.MAX, m.list.size)
        assertEquals("p1:30", m.list.first())
        assertEquals("p1:11", m.list.last())
    }

    @Test
    fun soloIlPortaleInUso() {
        val l = listOf("p1:10", "p2:7", "p1:3", "p10:1")
        assertEquals(listOf("p1:10", "p1:3"), RecentLive.of(l, listOf("p1")))
        assertEquals(listOf("p2:7", "p10:1"), RecentLive.of(l, listOf("p2", "p10")))
        assertEquals(emptyList<String>(), RecentLive.of(l, emptyList()))
    }
}
