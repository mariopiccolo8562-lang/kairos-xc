package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.27 ([HlsNo]): «Formato HLS» e il canale che in HLS non si apre: quando si passa al TS */
class HlsNoTest {
    private val http = 2004 // «risposta del server con un codice d'errore» (PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)

    @Test fun noChiaroSubito() {
        for (h in listOf(404, 410, 400, 405, 451)) { val x = HlsNo(); assertTrue("HTTP $h", x.fail(http, h)) }
        for (c in listOf(HlsBroken.MANIFEST_MALFORMED, HlsBroken.MANIFEST_UNSUPPORTED, 2005)) { val x = HlsNo(); assertTrue("codice $c", x.fail(c, 0)) }
    }

    /** un 403 solo può essere la linea ancora occupata dal canale di prima */
    @Test fun rifiutoAlSecondoDiFila() {
        for (h in listOf(401, 403)) { val x = HlsNo(); assertFalse("HTTP $h, il primo", x.fail(http, h)); assertTrue("HTTP $h, il secondo", x.fail(http, h)) }
    }

    @Test fun serverMutoOGuastoAlSecondo() {
        for ((c, h) in listOf(2001 to 0, 2002 to 0, 2000 to 0, http to 500, http to 502, http to 504, 3001 to 0, 3003 to 0, 0 to 0)) {
            val x = HlsNo(); assertFalse("codice $c HTTP $h, il primo", x.fail(c, h)); assertTrue("codice $c HTTP $h, il secondo", x.fail(c, h))
        }
    }

    /** linea occupata: mai, nemmeno dopo tanti tentativi, e il conto dei rifiuti riparte */
    @Test fun lineaOccupataMai() {
        for (h in listOf(429, 458, 503, 509)) { val x = HlsNo(); repeat(20) { assertFalse("HTTP $h", x.fail(http, h)) }; assertEquals(0, x.n) }
        val x = HlsNo()
        assertFalse(x.fail(http, 403)); assertFalse("in mezzo la linea era occupata", x.fail(http, 458)); assertFalse("non è il secondo di fila", x.fail(http, 403)); assertTrue(x.fail(http, 403))
    }

    /** il decoder non è dell'indirizzo: decidono le regole di prima ([Fermo.flip]) */
    @Test fun decoderNo() { for (c in listOf(4001, 4003, 5001, 6000)) { val x = HlsNo(); repeat(5) { assertFalse("codice $c", x.fail(c, 0)) } } }

    /** un canale che in HLS è andato non cambia formato per un errore, nemmeno per un 404 */
    @Test fun hlsCheAndavaResta() {
        val x = HlsNo(); x.fail(http, 403); x.good()
        for (h in listOf(404, 403, 403, 500, 500)) assertFalse("HTTP $h", x.fail(http, h))
        x.open(); assertTrue("canale nuovo: si riparte da capo", x.fail(http, 404))
    }

    /** dall'anteprima allo schermo intero il conto va avanti */
    @Test fun dalRiquadroAlloSchermoIntero() {
        val pv = HlsNo(); pv.fail(http, 403)
        val full = HlsNo(); full.open(pv.tell()); assertTrue("il secondo rifiuto è già a schermo intero", full.fail(http, 403))
        pv.open(); pv.good(); assertEquals(-1, pv.tell()); full.open(pv.tell())
        assertFalse("nel riquadro l'HLS andava", full.fail(http, 404)); assertFalse(full.fail(http, 404))
        pv.open(); full.open(pv.tell()); assertFalse(full.fail(http, 403)); assertTrue(full.fail(http, 404))
    }

    /** il lettore salta le sue tre richieste in più solo quando quel «no» basta per cambiare: è la stessa risposta di [HlsNo.fail] */
    @Test fun ilLettoreDiceNoSubitoSoloSeBasta() {
        val x = HlsNo()
        assertTrue("404: subito", x.now(0, 404)); assertFalse("403, il primo: i tentativi di sempre", x.now(0, 403)); assertFalse(x.now(0, 0)); assertFalse(x.now(0, 458))
        assertEquals("guardare non conta", 0, x.n)
        x.fail(http, 403); assertTrue("403, il secondo", x.now(0, 403)); assertTrue(x.now(0, 0)); assertFalse("occupata: mai", x.now(0, 458))
        for (n in 0..3) for (h in listOf(0, 401, 403, 404, 410, 429, 458, 500, 503, 509)) { val a = HlsNo().apply { open(n) }; val b = a.now(0, h); assertEquals("n $n HTTP $h", b, a.fail(if (h == 0) 2001 else http, h)) }
    }

    /** quello che si sta aprendo lo chiude solo chi l'ha aperto: l'anteprima che si ferma dopo non toglie quello dello schermo intero */
    @Test fun chiudeSoloIlSuo() {
        val pv = HlsNo(); val full = HlsNo()
        HlsNo.opening = pv; HlsNo.opening = full; pv.close(); assertSame(full, HlsNo.opening); full.close(); assertNull(HlsNo.opening)
    }

    /** le parole per il pannello: un'attesa è «stall», il resto «error» */
    @Test fun paroleDelPannello() {
        assertEquals("non parte in 15 s", HlsNo.mute(false, 15)); assertEquals("fermo da 15 s", HlsNo.mute(true, 15))
        assertEquals("stall", HlsNo.kind(HlsNo.mute(false, 15))); assertEquals("stall", HlsNo.kind(HlsNo.mute(true, 15)))
        for (w in listOf("io_bad_http_status · HTTP 404", "io_network_connection_failed", "il flusso si è chiuso")) assertEquals("error", HlsNo.kind(w))
    }

    /**
     * Il giro intero, come lo fanno le due schermate ([HlsNo] per lasciare l'HLS, [FermoFmt] per lasciare il TS), con un canale spento in tutti
     * e due i formati: in mezz'ora il TS si prova poche volte, sempre più di rado, e in mezzo si sta sull'HLS come prima
     */
    @Test fun tuttiEDueSpentiNienteAvantiEIndietro() {
        for (code in listOf(404, 403, 500)) {
            val no = HlsNo(); val f = FermoFmt(); var ts = false; val at = ArrayList<Long>()
            var now = 1_000L
            while (now < 1_800_000L) {
                if (ts) { if (f.fail(now, 0, busy = code in SLOT_BUSY, busyMs = 15_000L, passing = code >= 500)) { f.leave(now, 0); ts = false } }
                else if (no.fail(http, code) && f.backOk(now)) { f.arrive(now); ts = true; at.add(now) }
                now += 3_000L
            }
            assertTrue("HTTP $code: $at", at.size in 4..6)
            for (i in 1 until at.size) assertTrue("HTTP $code: pausa fra una prova e l'altra $at", at[i] - at[i - 1] >= FermoFmt.quiet(i))
        }
    }

    /** come in FermoTest: le righe che chiamano la regola ci sono ancora, nelle due schermate e nel lettore */
    @Test fun leRigheCheChiamanoLaRegolaCiSonoAncora() {
        fun src(n: String) = java.io.File("src/main/java/com/kairos/xc/$n.kt").readText()
        fun has(s: String, what: String) = assertTrue(what, s.contains(what))
        val pa = src("PlayerActivity"); val la = src("LiveActivity"); val pl = src("Players")
        // il lettore salta le richieste in più solo per la lista, e solo con un HLS che lascerebbe il posto al TS
        has(pl, "if (live) sources.setLoadErrorHandlingPolicy(ListPolicy())"); has(pl, "i.mediaLoadData.dataType == C.DATA_TYPE_MANIFEST && HlsNo.opening?.now(0, httpCode(i.exception)) == true) C.TIME_UNSET")
        // tutto sotto «x.fermo»: spenta, l'anteprima non sa nemmeno che il TS c'è, e lo schermo intero non guarda la regola
        has(la, "val ts = if (Fermo.now() && Players.isHls(url)) all.firstOrNull { !Players.isHls(it) } ?: \"\" else \"\"")
        has(la, "HlsNo.opening = if (pvTs.isNotEmpty() && !pvAway() && pvFmt.backOk(pvOpenAt)) pvNo else null")
        has(la, "val turn = pvTs.isNotEmpty() && !away && !none && (if (mute) !pvNo.was else pvNo.fail(code, http)) && pvFmt.backOk(now)")
        has(pa, "private fun hlsHome(): Boolean = live && fermo && urlIdx == 0 && fermoStartIdx == 0 && fermoOther() >= 0 && !fermoOtherHls() && \"hls\" !in fermoPlayed")
        has(pa, "val noHls = kind == \"error\" && hlsHome() && hlsNo.fail(code, http) && fermoFmt.backOk(now)")
        has(pa, "HlsNo.opening = if (hlsHome() && fermoFmt.backOk(startAt)) hlsNo else null")
        // il secondo 403 di fila vale anche nei 40 secondi dopo un altro cambio di formato ([Fermo.slotHold]): si guarda prima
        has(pa, "val slot = fermo && !away && !early && !same && !noHls && ("); has(la, "val slot = busy && !away && !turn && ")
        assertTrue(pa.indexOf("        val noHls = ") in 0 until pa.indexOf("        val slot = fermo && ")); assertTrue(la.indexOf("        val turn = ") in 0 until la.indexOf("        val slot = busy && "))
        // un collegamento alla volta: nel riquadro il lettore si ferma prima di mettere l'altro indirizzo
        assertTrue(la.indexOf("try { p.stop() } catch (_: Exception) {} // il collegamento di prima si chiude prima di riaprire") in 0 until la.indexOf("if (turn) { pvWhy = why; pvGo(pvTs); pvFmt.arrive(now) }"))
        // allargando si dice allo schermo intero quello che si sa, nelle due strade
        assertEquals(2, la.split(".putExtra(\"hlsWhy\", ").size - 1); assertEquals(2, la.split(".putExtra(\"hlsN\", ").size - 1)
        has(pa, "if (!variant && id != pvId) pvId = 0L")
    }
}
