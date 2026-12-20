package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** «Tolleranza ai cali del server» (14 dicembre 2026) */
class SolidTest {
    @Test fun riattaccoSubitoPoiConCalmaEMaiPerSempre() {
        assertEquals(0L, Solid.wait(0, 0, 0)); assertEquals(300L, Solid.wait(1, 100, 1)); assertEquals(3_500L, Solid.wait(40, 5_000, 5))
        assertEquals("oltre 15 s decidono i rimedi di sempre", -1L, Solid.wait(3, 15_000, 3)); assertEquals("canale che cade di continuo", -1L, Solid.wait(0, 0, 25))
    }
    @Test fun riempimentoDolce() {
        assertEquals(10_000L, Solid.target(0)); assertEquals(11_000L, Solid.target(8))
        assertTrue(Solid.slow(false, 3_000, 10_000, 1, 100, true)); assertFalse("piena", Solid.slow(true, 10_000, 10_000, 1, 100, true))
        assertTrue("in mezzo si resta", Solid.slow(true, 9_000, 10_000, 1, 100, true)); assertFalse(Solid.slow(false, 9_000, 10_000, 1, 100, true))
        assertFalse("memoria quasi piena", Solid.slow(true, 3_000, 10_000, 70, 100, true)); assertFalse("non scarica", Solid.slow(false, 3_000, 10_000, 1, 100, false))
        assertTrue(Solid.stuck(499)); assertFalse(Solid.stuck(600))
    }

    // --- 20 dicembre 2026: l'orologio del flusso dopo un riattacco ([TsClock]) ---
    private fun pes(pid: Int, pts: Long): ByteArray = ByteArray(188) { -1 }.also { b ->
        b[0] = 0x47; b[1] = (0x40 or (pid shr 8)).toByte(); b[2] = pid.toByte(); b[3] = 0x10
        byteArrayOf(0, 0, 1, 0xE0.toByte(), 0, 0, 0x80.toByte(), 0x80.toByte(), 5).copyInto(b, 4)
        b[13] = (0x21 or ((pts shr 30).toInt() and 7 shl 1)).toByte(); b[14] = (pts shr 22).toByte(); b[15] = (((pts shr 15).toInt() and 0x7F shl 1) or 1).toByte()
        b[16] = (pts shr 7).toByte(); b[17] = (((pts.toInt() and 0x7F) shl 1) or 1).toByte() }
    private fun pat() = ByteArray(188) { -1 }.also { byteArrayOf(0x47, 0x40, 0, 0x10, 0, 0, 0xB0.toByte(), 13, 0, 1, 0xC1.toByte(), 0, 0, 0, 1, 0xE0.toByte(), 0x64, 0, 0, 0, 0).copyInto(it) }
    private fun pmt(type: Int) = ByteArray(188) { -1 }.also { byteArrayOf(0x47, 0x40, 0x64, 0x10, 0, 2, 0xB0.toByte(), 18, 0, 1, 0xC1.toByte(), 0, 0, 0xE1.toByte(), 0, 0xF0.toByte(), 0, type.toByte(), 0xE1.toByte(), 0, 0xF0.toByte(), 0, 0, 0, 0, 0).copyInto(it) }
    private fun pts(b: ByteArray, at: Int): Long { val u = { i: Int -> b[at + i].toLong() and 0xFF }; return ((u(13) shr 1 and 7) shl 30) or (u(14) shl 22) or ((u(15) shr 1) shl 15) or (u(16) shl 7) or (u(17) shr 1) }
    private fun after(first: Long, then: Long): Long {
        val c = TsClock(); val a = pat() + pmt(0x1B) + pes(256, first); assertTrue(c.feed(a, 0, a.size, null)); c.feed(pes(256, first), 0, 100, null)
        assertEquals("pacchetto rimasto a metà", 88, c.rejoin())
        val o = java.io.ByteArrayOutputStream(); val b = pat() + pmt(0x1B) + pes(256, then); for (i in b.indices) assertTrue(c.feed(b, i, 1, o))
        assertEquals(b.size, o.size()); return pts(o.toByteArray(), 376)
    }
    @Test fun dopoIlRiattaccoIlTempoContinua() {
        assertEquals("il server riparte da zero", 900_000L + 3_600, after(900_000, 1_000)); assertEquals("ripete gli ultimi secondi", 903_600L, after(900_000, 450_000))
        assertEquals("salto in avanti", 903_600L, after(900_000, 8_000_000)); assertEquals("continua da solo: non si tocca", 905_000L, after(900_000, 905_000))
        assertEquals("giro dei 33 bit", 1_600L, after((1L shl 33) - 2_000, 500_000_000))
    }
    @Test fun tracceDiverseNonSiRicuciono() {
        val c = TsClock(); val a = pat() + pmt(0x1B) + pes(256, 900_000); assertTrue(c.feed(a, 0, a.size, null)); assertEquals(0, c.rejoin())
        val b = pat() + pmt(0x24) + pes(256, 1_000); assertFalse(c.feed(b, 0, b.size, java.io.ByteArrayOutputStream()))
    }
    @Test fun byteFuoriPassoPassanoComeSono() {
        val c = TsClock(); val o = java.io.ByteArrayOutputStream(); val b = byteArrayOf(1, 2, 3) + pes(256, 5_000) + pes(256, 8_600); assertTrue(c.feed(b, 0, b.size, o)); assertEquals(b.toList(), o.toByteArray().toList())
    }
}
