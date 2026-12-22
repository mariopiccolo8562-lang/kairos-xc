package com.kairos.xc

import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.25: i titoli della guida nella lista dei canali (il titolare: «non escono subito… a tanti non si vedono proprio») */
class EpgWarmTest {
    private val epg = java.io.File("src/main/java/com/kairos/xc/Epg.kt").readText()
    private val live = java.io.File("src/main/java/com/kairos/xc/LiveActivity.kt").readText()

    @Test fun inMemoriaLeProssimeOreNonSoloIlProgrammaInOnda() {
        assertTrue(epg.contains("nowSeconds + WARM_AHEAD_S")); assertTrue(epg.contains("private const val WARM_AHEAD_S = 3 * 60 * 60L"))
        assertTrue("non più i 5 minuti di prima", epg.contains("now - it.t <= ROW_MS") && !epg.contains("now - it.t <= 5 * 60_000L"))
        assertTrue("al massimo qualche programma per canale", epg.contains("if (list.size < WARM_PER_CH) list.add(programme)"))
    }

    @Test fun laMemoriaContieneTuttaLaLista() {
        assertTrue(epg.contains("rowCache.resize(minOf(cacheKeys.size + 500, if (App.lite) 6_000 else 20_000))"))
    }

    @Test fun siRileggeAprendoLaListaSenzaChiedereAlFornitore() {
        assertTrue(live.contains("Epg.warm {")); assertTrue(live.contains("chAdapter.notifyItemRangeChanged(a, b - a + 1)"))
        val warm = epg.substring(epg.indexOf("fun warm("), epg.indexOf("private fun prefetchCurrent"))
        assertTrue("solo il database dell'app", warm.contains("prefetchCurrent(K.active())") && !warm.contains("Http.") && !warm.contains(".api("))
    }
}
