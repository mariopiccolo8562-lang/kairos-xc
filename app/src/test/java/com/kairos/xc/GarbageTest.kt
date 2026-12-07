package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class GarbageTest {
    private val w = 160
    private val h = 90
    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    private fun img(f: (x: Int, y: Int, rnd: Random) -> Int): IntArray { val rnd = Random(7); return IntArray(w * h) { f(it % w, it / w, rnd) } }

    /** come nel video del 7 dicembre: quadretti verdi con macchie colorate, che cambiano a ogni blocco ([bs] pixel di lato) */
    private fun mosaic(bs: Int) = img { x, y, _ ->
        val r = Random(((x / bs) * 7919L + (y / bs) * 104729L))
        if (r.nextInt(10) < 7) rgb(r.nextInt(80), 120 + r.nextInt(135), r.nextInt(80)) else rgb(r.nextInt(255), r.nextInt(255), r.nextInt(255))
    }

    @Test fun mosaicoVerde_eGuasto_daDueASeiPixel() {
        for (bs in listOf(2, 3, 4, 6)) {
            val s = Garbage.score(mosaic(bs), w, h)
            assertTrue("quadretti da $bs: verde ${s.green} salti ${s.edges}", Garbage.isGarbage(s))
        }
    }

    @Test fun campoDiCalcio_nonEGuasto() {
        // prato con le righe del taglio e la grana del video
        val pitch = img { x, _, rnd -> val band = if ((x / 20) % 2 == 0) 0 else 18; rgb(40 + rnd.nextInt(20), 130 + band + rnd.nextInt(30), 45 + rnd.nextInt(20)) }
        assertFalse(Garbage.isGarbage(Garbage.score(pitch, w, h)))
        // con una riga bianca del campo e quattro giocatori (maglie rosse e blu, pantaloncini bianchi)
        val players = listOf(20 to 30, 60 to 40, 100 to 25, 130 to 50)
        val match = img { x, y, rnd ->
            val p = players.firstOrNull { (px, py) -> x in px until px + 8 && y in py until py + 22 }
            when {
                p != null -> if (y - p.second < 12) (if (players.indexOf(p) % 2 == 0) rgb(200, 20, 30) else rgb(20, 40, 190)) else rgb(240, 240, 240)
                y in 70..72 -> rgb(235, 240, 235)
                else -> rgb(40 + rnd.nextInt(20), 140 + rnd.nextInt(30), 45 + rnd.nextInt(20))
            }
        }
        val s = Garbage.score(match, w, h)
        assertTrue(s.green > 0.8f)
        assertFalse("salti ${s.edges}", Garbage.isGarbage(s))
    }

    @Test fun follaPienaDiDettagli_nonEGuasto() {
        val crowd = img { _, _, rnd -> rgb(rnd.nextInt(256), rnd.nextInt(256), rnd.nextInt(256)) }
        val s = Garbage.score(crowd, w, h)
        assertTrue(s.edges > Garbage.EDGES_MIN)
        assertFalse("verde ${s.green}", Garbage.isGarbage(s))
    }

    @Test fun neroEImmaginiPiccole() {
        assertFalse(Garbage.isGarbage(Garbage.score(IntArray(w * h) { rgb(0, 0, 0) }, w, h)))
        val s = Garbage.score(IntArray(1), 1, 1)
        assertEquals(0f, s.green, 0f)
    }

    @Test fun scala_quadrettiVerdi() {
        assertEquals(listOf("other", "alt", "reload", "other"),
            FixLadder.ladder(true, false, "freeze", FixLadder.GREEN, false, "D", false, false, true))
        assertEquals(listOf("soft", "other", "alt", "reload", "other"),
            FixLadder.ladder(true, false, "freeze", FixLadder.GREEN, false, "N", false, false, true))
        // modalità semplice: i quadretti verdi seguono la stessa scala (freeze non passa dalla scala semplice)
        assertEquals(listOf("other", "alt", "reload", "other"),
            FixLadder.ladder(true, true, "freeze", FixLadder.GREEN, false, "D", false, false, true))
        assertEquals(listOf("soft", "reload"), FixLadder.ladder(false, false, "freeze", FixLadder.GREEN, false, "D", false, false, true))
    }
}
