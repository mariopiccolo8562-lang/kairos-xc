package com.kairos.xc

import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.25: i titoli della guida nella lista dei canali (il titolare: «non escono subito… a tanti non si vedono proprio») */
class EpgWarmTest {
    private val epg = java.io.File("src/main/java/com/kairos/xc/Epg.kt").readText()
    private val live = java.io.File("src/main/java/com/kairos/xc/LiveActivity.kt").readText()

    @Test fun inMemoriaLeProssimeOreNonSoloIlProgrammaInOnda() {
        assertTrue(epg.contains("nowSeconds - shift + WARM_AHEAD_S")); assertTrue(epg.contains("private const val WARM_AHEAD_S = 3 * 60 * 60L"))
        assertTrue("non più i 5 minuti di prima", epg.contains("now - it.t <= ROW_MS") && !epg.contains("now - it.t <= 5 * 60_000L"))
        assertTrue("al massimo qualche programma per canale", epg.contains("EpgRows.Found(nowSeconds, shift, WARM_PER_CH)")) // il resto in EpgRowsTest
    }

    @Test fun listaEHomeMostranoSoloIlProgrammaInOnda() {
        assertTrue(live.contains("val now = Epg.now(p, "))
        val now = epg.substring(epg.indexOf("fun now("), epg.indexOf("fun ready("))
        assertTrue("la regola è in EpgRows.onAir (EpgRowsTest)", now.contains("EpgRows.onAir(") && !now.contains("firstOrNull"))
        val fill = epg.substring(epg.indexOf("private fun prefetchCurrent"))
        assertTrue("in memoria si scrive solo da EpgRows.refill", fill.contains("EpgRows.refill(cacheKeys") && fill.split("rowCache.put(").size == 2)
    }

    @Test fun laMemoriaContieneTuttaLaLista() {
        assertTrue(epg.contains("rowCache.resize(minOf(cacheKeys.size + 500, if (App.lite) 6_000 else 20_000))"))
    }

    @Test fun siRileggeAprendoLaListaSenzaChiedereAlFornitore() {
        assertTrue("tutta la lista: anche le righe appena uscite dallo schermo, che la lista tiene pronte", live.contains("Epg.warm { if (!isFinishing) chAdapter.notifyItemRangeChanged(0, chAdapter.itemCount) }"))
        val warm = epg.substring(epg.indexOf("fun warm("), epg.indexOf("private fun prefetchCurrent"))
        assertTrue("le righe si ridisegnano sempre, anche se la lettura l'ha appena fatta il giro dell'avvio", !warm.contains("prefetchAt"))
        assertTrue("solo il database dell'app", warm.contains("prefetchCurrent(K.active())") && !warm.contains("Http.") && !warm.contains(".api("))
    }
}
