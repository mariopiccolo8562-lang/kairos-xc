package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.0.0 «Wi-Fi debole»: soglie, pazienza prima di scendere e di risalire, tetto che fa scendere l'ABR di un gradino */
class WifiWatchTest {
    @Test fun soglie() {
        assertTrue(WifiWatch.weak("wifi", -73)); assertTrue(WifiWatch.weak("wifi", -85))
        assertFalse(WifiWatch.weak("wifi", -72)); assertFalse(WifiWatch.weak("wifi", 0)); assertFalse(WifiWatch.weak("eth", -90))
        assertTrue(WifiWatch.good("wifi", -60)); assertTrue(WifiWatch.good("eth", 0)); assertFalse(WifiWatch.good("wifi", -70))
    }

    @Test fun scendeDopoUnMinutoRisaleDopoTre() {
        repeat(WifiWatch.GOOD_N) { WifiWatch.sample("wifi", -50) }
        assertFalse(WifiWatch.weakNow)
        assertFalse(WifiWatch.sample("wifi", -80)) // un controllo solo: ancora niente
        assertTrue(WifiWatch.sample("wifi", -80)); assertTrue(WifiWatch.weakNow)
        WifiWatch.sample("wifi", -70) // zona di mezzo: resta debole e ricomincia il conto
        repeat(WifiWatch.GOOD_N - 1) { assertFalse(WifiWatch.sample("wifi", -60)) }
        assertTrue(WifiWatch.weakNow)
        assertTrue(WifiWatch.sample("wifi", -60)); assertFalse(WifiWatch.weakNow)
    }

    @Test fun tettoUnGradinoSotto() {
        val f = 0.7f
        val cap = WifiWatch.capFor(6_000_000, 3_000_000, f)
        assertTrue("l'ABR non regge più la qualità in uso", cap * f < 6_000_000)
        assertTrue("ma regge quella sotto", cap * f > 3_000_000)
        assertEquals(0L, WifiWatch.capFor(3_000_000, 3_000_000, f)) // niente qualità più bassa: niente tetto
        assertEquals(0L, WifiWatch.capFor(0, 1_000_000, f))
        // qualità sotto molto vicina: il tetto resta sopra a quella sotto
        val c2 = WifiWatch.capFor(5_000_000, 4_800_000, f)
        assertTrue(c2 * f > 4_800_000)
    }
}
