package com.kairos.xc

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StallSeenTest {
    @Test fun soloQuelliVisti() {
        assertFalse("attesa di 1 s: non vista", StallSeen.seen(true, false, 10_000, 11_000))
        assertTrue("3 s ferma: vista", StallSeen.seen(true, false, 10_000, 13_000))
        assertFalse("contata una volta sola", StallSeen.seen(true, true, 10_000, 20_000))
        assertFalse("avvio lento: è un errore, non un blocco", StallSeen.seen(false, false, 10_000, 20_000))
        assertFalse("nessuna attesa", StallSeen.seen(true, false, 0, 20_000))
    }

    @Test fun mandareAvantiUnFilmNonEUnBlocco() {
        org.junit.Assert.assertFalse(StallSeen.seen(true, false, 1_000, 9_000, moving = true))
        org.junit.Assert.assertTrue(StallSeen.seen(true, false, 1_000, 9_000, moving = false))
    }
}
