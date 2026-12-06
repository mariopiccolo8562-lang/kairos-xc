package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Test

/** Coda rotante degli eventi per il pannello: niente tetto fisso a 20, pacchetti da 20 (limite del pannello) */
class EventQueueTest {
    @Test fun iPiuVecchiEsconoQuandoLaCodaEPiena() {
        val q = EventQueue<String>(3)
        listOf("a", "b", "c", "d", "e").forEach(q::add)
        assertEquals(3, q.size())
        assertEquals(2, q.dropped)
        assertEquals(listOf("c", "d", "e"), q.drain())
        assertEquals(0, q.size())
    }

    @Test fun siSvuotaAPacchettiDaVenti() {
        val q = EventQueue<Int>(60)
        (1..45).forEach(q::add)
        assertEquals((1..20).toList(), q.drain())
        assertEquals((21..40).toList(), q.drain())
        assertEquals((41..45).toList(), q.drain())
        assertEquals(emptyList<Int>(), q.drain())
    }

    @Test fun invioFallitoGliEventiTornanoInTesta() {
        val q = EventQueue<String>(10)
        listOf("a", "b", "c").forEach(q::add)
        val batch = q.drain(2)
        q.add("d")
        q.putBack(batch)
        assertEquals(listOf("a", "b", "c", "d"), q.drain())
    }

    @Test fun oltreVentiEventiNonSiPerdePiuNiente() {
        // prima: dal 21º evento in poi tutto perso; ora restano gli ultimi 60
        val q = EventQueue<Int>(60)
        (1..100).forEach(q::add)
        assertEquals(60, q.size())
        assertEquals(41, q.drain(1).first())
    }
}
