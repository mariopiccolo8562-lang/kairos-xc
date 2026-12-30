package com.kairos.xc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** 4.1.34: lettura dei canali TS, il separatore fra le immagini messo dove manca */
class TsReadTest {
    private fun b(vararg x: Int) = ByteArray(x.size) { x[it].toByte() }
    private val aud = b(0, 0, 0, 1, 9, 0xF0); private val sps = b(0, 0, 0, 1, 0x67, 0x64, 0, 0x1F, 0xAC); private val pps = b(0, 0, 0, 1, 0x68, 0xEB, 0xE3)
    private val sei = b(0, 0, 1, 6, 5, 4, 1, 2, 3, 4); private val idr = b(0, 0, 1, 0x65, 0x88, 0x84, 0, 0, 3, 1, 0x7A); private val p = b(0, 0, 1, 0x41, 0x9A, 0x22, 0, 0)
    private val seconda = b(0, 0, 1, 0x65, 0x05, 0xA2, 0x33) // seconda fetta della stessa immagine
    private val pRef0 = b(0, 0, 1, 0x01, 0x9E, 0x41) // immagine che nessuno riusa: il tipo del pezzo vale proprio 1

    /** come fa [AudReader]: i pacchetti video spezzati ogni [taglio] byte, il separatore dove dice [AudFill]. Dà i byte che vede il lettore */
    private fun passa(pes: List<ByteArray>, taglio: Int): ByteArray {
        val o = java.io.ByteArrayOutputStream(); val f = AudFill { d, a, b -> o.write(d, a, b - a) }
        for (x in pes) { f.packet(); var i = 0; while (i < x.size) { val to = minOf(i + taglio, x.size); f.feed(x, i, to); i = to } }
        f.end()
        return o.toByteArray()
    }
    /** come il lettore normale: un pacchetto a ogni separatore. Di ognuno, quante immagini (prime fette) e quante fette ha dentro */
    private fun pacchetti(d: ByteArray): List<String> {
        val l = ArrayList<IntArray>()
        for (i in 0 until d.size - 3) if (d[i].toInt() == 0 && d[i + 1].toInt() == 0 && d[i + 2].toInt() == 1) {
            val t = d[i + 3].toInt() and 0x1F
            if (t == 9) l.add(IntArray(2)) else if (t == 1 || t == 5) { if (l.isEmpty()) l.add(intArrayOf(-9, 0)); l.last()[1]++; if (d[i + 4].toInt() and 0x80 != 0) l.last()[0]++ }
        }
        return l.map { "${it[0]}/${it[1]}" }
    }
    private fun unisci(l: List<ByteArray>): ByteArray { val o = java.io.ByteArrayOutputStream(); l.forEach { o.write(it) }; return o.toByteArray() }

    @Test fun canaleConIlSeparatoreNonSiTocca() {
        val pes = listOf(aud + sps + pps + sei + idr + seconda, aud + p, aud + sei + p, aud + pRef0, aud + p + p) // l'ultimo: due campi nello stesso pacchetto
        for (n in 1..60) assertArrayEquals("taglio $n", unisci(pes), passa(pes, n))
    }

    @Test fun canaleSenzaSeparatoreUnPacchettoPerImmagine() {
        val pes = listOf(sps + pps + sei + idr + seconda, p, sei + p, pRef0, p + seconda, sps + pps + idr)
        for (n in 1..60) assertEquals("taglio $n", listOf("1/2", "1/1", "1/1", "1/1", "1/2", "1/1"), pacchetti(passa(pes, n)))
    }

    @Test fun separatoreSoloSulleImmaginiIntere() {
        val pes = listOf(aud + sps + pps + idr, p, p, aud + sps + pps + idr, p)
        for (n in 1..60) assertEquals("taglio $n", List(5) { "1/1" }, pacchetti(passa(pes, n)))
    }

    @Test fun pacchettiSpezzatiMale() {
        // intestazioni in un pacchetto e immagine nel successivo: resta un'immagine sola
        for (n in 1..60) assertEquals(listOf("1/1", "1/1"), pacchetti(passa(listOf(sps + pps + sei, idr, p), n)))
        // seconda fetta in un pacchetto suo: è ancora l'immagine di prima
        for (n in 1..60) assertEquals(listOf("1/2", "1/1"), pacchetti(passa(listOf(idr, seconda, p), n)))
        // il pacchetto comincia in mezzo ai dati, o in mezzo allo 00 00 01
        val tutto = idr + p + pRef0
        for (k in 1 until idr.size + 3) for (n in 1..40) {
            val r = pacchetti(passa(listOf(tutto.copyOfRange(0, k), tutto.copyOfRange(k, idr.size + p.size), pRef0), n))
            assertEquals("spezzato a $k, taglio $n", listOf("1/1", "1/1", "1/1"), r)
        }
    }

    @Test fun piuImmaginiNelloStessoPacchetto() {
        for (n in 1..60) assertEquals("taglio $n", listOf("1/2", "1/1", "1/1", "1/1"), pacchetti(passa(listOf(sps + pps + idr + seconda + p + sei + p, pRef0), n)))
    }

    @Test fun dopoUnSalto() {
        val o = java.io.ByteArrayOutputStream(); val f = AudFill { d, a, b -> o.write(d, a, b - a) }
        f.packet(); f.feed(sps, 0, sps.size); f.feed(b(0, 0, 1, 0x41), 0, 4); o.reset(); f.reset(); f.packet(); f.feed(idr, 0, idr.size); f.end()
        assertArrayEquals("dopo un salto l'immagine lasciata a metà non conta", b(0, 0, 1) + AudFill.SEP + idr.copyOfRange(3, idr.size), o.toByteArray())
    }


    @Test fun ilPannelloLaPuoRimettereComEra() {
        assertEquals("di serie accesa", 1L, Reg.TS_SEP.def); assertEquals("ts.sep", Reg.TS_SEP.id); assertEquals(listOf(0L, 1L), listOf(Reg.TS_SEP.min, Reg.TS_SEP.max))
    }
}
