package com.kairos.xc

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.0.6: il canale che ha fatto piantare l'app resta «non disponibile» per 30 minuti su quella TV */
class UnavailTest {
    private val now = 50_000_000L

    @Test fun ricordato30Minuti() {
        assertTrue(Unavail.bad("c1", now - 60_000L, "c1", now))
        assertFalse("altro canale", Unavail.bad("c1", now - 60_000L, "c2", now))
        assertFalse("dopo 30 minuti si riprova", Unavail.bad("c1", now - 31 * 60_000L, "c1", now))
        assertFalse("niente segnato", Unavail.bad("", 0L, "", now))
    }

    @Test fun messaggioDopoLaRipartenza() {
        assertTrue(Unavail.pending(true, now - 10_000L, now))
        assertFalse("già mostrato", Unavail.pending(false, now - 10_000L, now))
        assertFalse("ripartenza vecchia", Unavail.pending(true, now - 4 * 60_000L, now))
    }

    @Test fun testoChiaro() {
        assertTrue(Unavail.MSG.contains("non disponibile") && Unavail.MSG.contains("Prova un altro canale"))
    }
}
