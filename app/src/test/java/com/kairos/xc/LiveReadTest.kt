package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Test

/** 4.1.24: in diretta un server che non manda più niente si lascia dopo 10 secondi (8 dove erano già 8), non dopo 20 */
class LiveReadTest {
    @Test fun direttaDieciSecondiFilmVenti() {
        assertEquals(10_000, Players.liveReadMs(live = true, short = false))
        assertEquals("modalità semplice, tolleranza ai cali, «Come MirkoTeam» con x.vero", 8_000, Players.liveReadMs(live = true, short = true))
        assertEquals("film e serie aspettano come sempre", 20_000, Players.liveReadMs(live = false, short = false))
        assertEquals(20_000, Players.liveReadMs(live = false, short = true))
    }
}
