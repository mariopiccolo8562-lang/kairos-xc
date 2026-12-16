package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** «✨ Migliora la visione» (15 dicembre 2026): tutte le voci decise dal controllo completo */
class TuneTest {
    private fun r(dl: Double = 80.0, jitter: Double = 5.0, lineOk: Boolean = true, gap: Long = 300, dev: String = "O", ram: Int = 2000,
                  hw: Boolean = true, wifi: Boolean = false, rssi: Int = 0, stalls: Int = 0) =
        TuneCheck.Result(dl = dl, jitter = jitter, lineOk = lineOk, lineKbps = 6000, lineGapMs = gap, dev = dev, ramMb = ram, hw1080 = hw, wifi = wifi, rssi = rssi, stalls = stalls)

    @Test fun tutteLeVociSempreDecise() {
        for (x in listOf(r(), r(dl = 3.0), r(dev = "D", ram = 900), r(gap = 3000), r(jitter = 50.0), r(wifi = true, rssi = -80), r(lineOk = false, dl = -1.0))) {
            val p = Tune.plan(x)
            for (k in listOf("p.start", "p.solid", "o.liveFmt", "p.buffer", "p.quality", "o.engLive", "o.hw", "o.adaptQ", "o.drainQ", "o.simple")) assertTrue(k, p.set.containsKey(k))
            assertEquals("on", p.set["p.solid"]); assertEquals("ts", p.set["o.liveFmt"])
            assertTrue(p.found.isNotEmpty() && p.done.isNotEmpty())
        }
    }
    @Test fun lineaBuona_niente_cambi_di_qualita() {
        val p = Tune.plan(r())
        assertEquals("6", p.set["p.start"]); assertEquals("false", p.set["o.adaptQ"]); assertEquals("false", p.set["o.drainQ"])
        assertEquals("auto", p.set["p.quality"]); assertEquals("on", p.set["o.simple"]); assertEquals("stable", p.set["p.buffer"]); assertNull(p.lite)
        // 3.6.20: film e serie non si toccano
        for (x in listOf(r(), r(dl = 3.0), r(dev = "D", ram = 900), r(gap = 3000))) { val q = Tune.plan(x); assertNull(q.set["o.engMovie"]); assertNull(q.set["o.engSeries"]) }
    }
    @Test fun serverCheSiFerma() {
        val p = Tune.plan(r(gap = 3000))
        assertEquals("8", p.set["p.start"]); assertEquals("6", Tune.plan(r(gap = 2900)).set["p.start"]); assertEquals("on", p.set["o.simple"]); assertEquals("stable", p.set["p.buffer"])
        // rete buona ma tante fermate: è il server
        assertEquals("on", Tune.plan(r(stalls = 8)).set["o.simple"])
    }
    @Test fun reteLenta() {
        val p = Tune.plan(r(dl = 4.0))
        assertEquals("6", p.set["p.start"]); assertEquals("720", p.set["p.quality"]); assertEquals("true", p.set["o.drainQ"])
    }
    @Test fun tvDebole() {
        val p = Tune.plan(r(dev = "D", ram = 900))
        assertEquals("on", p.lite); assertEquals("exo", p.set["o.engLive"]); assertEquals("1080", p.set["p.quality"]); assertEquals("off", p.set["o.homeArt"])
        assertEquals("720", Tune.plan(r(dev = "D", ram = 900, hw = false)).set["p.quality"])
    }
    @Test fun wifiDebole() {
        val p = Tune.plan(r(wifi = true, rssi = -80))
        assertEquals("6", p.set["p.start"]); assertTrue(p.done.any { it.contains("router") })
        // 16/12: «riprova lo stesso canale» sempre acceso
        assertEquals("on", Tune.plan(r(wifi = true, rssi = -80, stalls = 8)).set["o.simple"])
    }
    @Test fun valoriAmmessi() {
        val ok = mapOf("p.start" to listOf("3", "5", "6", "7", "8"), "p.buffer" to listOf("fast", "balanced", "stable", "mt"), "p.quality" to listOf("auto", "max", "1080", "720", "480"),
            "o.engLive" to listOf("auto", "exo", "vlc"), "o.hw" to listOf("auto", "on", "off"), "o.adaptQ" to listOf("true", "false"), "o.drainQ" to listOf("true", "false"),
            "o.simple" to listOf("off", "on"), "o.liveFmt" to listOf("ts", "hls", "auto"), "p.solid" to listOf("off", "on"), "o.homeArt" to listOf("on", "off"), "o.engMovie" to listOf("auto", "exo", "vlc"), "o.engSeries" to listOf("auto", "exo", "vlc"))
        for (x in listOf(r(), r(dl = 3.0), r(dev = "D"), r(gap = 3000), r(jitter = 50.0), r(lineOk = false, dl = -1.0)))
            for ((k, v) in Tune.plan(x).set) assertTrue("$k=$v", v in ok.getValue(k))
    }
}

class TuneAutoTest {
    private val H = 3600_000L
    @Test fun primaVolta() = assertTrue(Tune.autoDue(10 * H, 0L, false, 0))
    @Test fun unaVoltaAlGiorno() {
        assertEquals(false, Tune.autoDue(10 * H, 5 * H, false, 0))
        assertTrue(Tune.autoDue(30 * H, 5 * H, false, 0))
    }
    @Test fun primaSeSiFerma() {
        assertTrue(Tune.autoDue(5 * H + 20 * 60_000L, 5 * H, false, 3))
        assertEquals("non subito dopo un controllo", false, Tune.autoDue(5 * H + 5 * 60_000L, 5 * H, false, 3))
    }
    @Test fun dopoComePrimaMai() = assertEquals(false, Tune.autoDue(99 * H, -1L, true, 9))

    /** 3.6.20: dopo le prove 3.6.13-3.6.19 film e serie tornano alla scelta di prima (vuoto = quella di serie) */
    @Test fun filmESerieTornanoComePrima() {
        assertNull(Tune.vodBackValues(""))
        assertEquals(mapOf("o.engMovie" to "exo", "o.engSeries" to ""), Tune.vodBackValues("{\"o.engMovie\":\"exo\",\"p.start\":\"6\"}"))
        assertEquals(mapOf("o.engMovie" to "", "o.engSeries" to ""), Tune.vodBackValues("non json"))
    }
}
