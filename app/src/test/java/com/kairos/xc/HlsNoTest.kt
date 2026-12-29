package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.27 ([HlsNo]): «Formato HLS» e il canale che in HLS non si apre: quando si passa al TS. Dal 29 dicembre 2026 la linea «occupata» si aspetta 5
 *  secondi e non più 15: il titolare non vuole 10 secondi di nero prima di provare l'altro formato («meglio 4/5 secondi», [Nero]) */
class HlsNoTest {
    private val http = 2004 // «risposta del server con un codice d'errore» (PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
    private val occupati = listOf(429, 458, 503, 509)
    /** dove il tempo non conta: tutti gli errori nello stesso istante */
    private fun HlsNo.fail(code: Int, http: Int) = fail(code, http, 1_000L)
    private fun HlsNo.now(code: Int, http: Int) = now(code, http, 1_000L)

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

    /** linea occupata: prima dei 5 secondi si aspetta, quante che siano le risposte, e il conto dei rifiuti riparte */
    @Test fun lineaOccupataPrimaSiAspetta() {
        for (h in occupati) { val x = HlsNo(); for (t in 0L..4_999L step 500L) assertFalse("HTTP $h a $t ms", x.fail(http, h, 1_000L + t)); assertEquals(0, x.n) }
        val x = HlsNo()
        assertFalse(x.fail(http, 403)); assertFalse("in mezzo la linea era occupata", x.fail(http, 458)); assertFalse("non è il secondo di fila", x.fail(http, 403)); assertTrue(x.fail(http, 403))
    }

    /** e dopo 5 secondi dalla prima si passa al TS, anche con due risposte sole; una sola non basta mai */
    @Test fun lineaOccupataDa5Secondi() {
        assertEquals(5_000L, HlsNo.BUSY_MS)
        for (h in occupati) {
            val x = HlsNo(); assertFalse("HTTP $h, la prima", x.fail(http, h, 90_000L)); assertFalse("a 4,9 s", x.fail(http, h, 94_999L)); assertTrue("a 5 s", x.fail(http, h, 95_000L))
            val due = HlsNo(); assertFalse("HTTP $h, la prima", due.fail(http, h, 90_000L)); assertTrue("la seconda, dopo mezzo minuto", due.fail(http, h, 120_000L))
        }
    }

    /** 458 senza fine, con le pause vere dei due profili e del riquadro senza profilo: si esce sempre fra 5 e 10 secondi dalla prima risposta */
    @Test fun occupataSenzaFineSiEsceSempre() {
        for ((mode, vero) in listOf(Modo.MIRKO to true, Modo.MIRKO to false, Modo.MAX to true, Modo.MAX to false, Modo.OFF to false)) {
            val x = HlsNo(); var now = 100_000L; var n = 0
            while (true) {
                now += 3_000L // il lettore ci mette tre secondi a dire l'errore
                if (x.fail(http, 458, now)) break
                assertTrue("si aspetta", x.waits(http, now)); n++
                val w = x.pause(Riapri.next(mode, vero, played = false, fails = n, net = true, sinceOpenMs = 3_000L, mine = 0), now)
                assertTrue("mai la scritta mentre si aspetta: $w", w in 0L..8_000L); now += w
                assertTrue("profilo $mode, x.vero $vero: non si esce", n < 20)
            }
            assertTrue("profilo $mode, x.vero $vero: ${now - x.busyAt} ms", now - x.busyAt in 5_000L..10_000L)
            assertFalse("poi non si aspetta più", x.waits(http, now))
        }
    }

    /** 503 e 502 alternati: prima il conto ripartiva a ogni 503, e non si usciva mai */
    @Test fun occupataEGuastaAlternate() {
        for (primo in listOf(502, 503)) {
            val x = HlsNo(); var t = 1_000L; var h = primo; var out = 0L
            while (t < 60_000L) { if (x.fail(http, h, t)) { out = t; break }; h = 1005 - h; t += 3_000L }
            assertTrue("prima $primo: a $out ms", x.busyAt > 0L && out - x.busyAt in 5_000L..8_000L)
        }
    }

    /** l'HLS che è andato resta anche se poi la linea è occupata a lungo, e il canale scelto dopo riparte da zero */
    @Test fun occupataMaLHlsAndava() {
        val x = HlsNo(); x.fail(http, 458, 1_000L); x.good()
        for (t in listOf(20_000L, 40_000L, 90_000L)) { assertFalse("a $t ms", x.fail(http, 458, t)); assertFalse(x.waits(http, t)) }
        x.open(); assertEquals(0L, x.busyAt); assertFalse("canale nuovo", x.fail(http, 458, 100_000L)); assertFalse(x.fail(http, 458, 103_000L)); assertTrue(x.fail(http, 458, 105_000L))
    }

    /** i 40 secondi dopo un collegamento lasciato dall'app ([Fermo.slotHold]): il secondo 403 di fila basta anche lì, l'«occupato» vero aspetta i suoi 5 secondi */
    @Test fun lineaTenutaDallApp() {
        val x = HlsNo(); assertFalse(x.fail(http, 403, 1_000L)); assertTrue("il secondo", x.fail(http, 403, 4_000L))
        val y = HlsNo(); for (t in listOf(1_000L, 2_500L, 4_000L, 5_999L)) assertFalse("a $t ms", y.fail(http, 458, t)); assertTrue(y.fail(http, 458, 6_000L))
    }

    /** la pausa mentre si aspetta: quella di sempre, mai oltre i 5 secondi, mai a zero per colpa del conto */
    @Test fun pausaMentreSiAspetta() {
        val x = HlsNo(); x.fail(http, 458, 10_000L)
        assertEquals(800L, x.pause(800L, 10_000L)); assertEquals(2_000L, x.pause(2_000L, 12_000L)); assertEquals("mancano 3 secondi", 3_000L, x.pause(8_000L, 12_000L))
        assertEquals(Fermo.MIN_WAIT_MS, x.pause(8_000L, 14_990L)); assertEquals("al posto della scritta", HlsNo.STOP_MS, x.pause(Riapri.STOP, 10_000L)); assertEquals(2_000L, x.pause(Riapri.STOP, 13_000L))
        assertFalse("il decoder ha le sue regole", x.waits(4001, 12_000L)); assertFalse("mai occupata", HlsNo().waits(http, 12_000L))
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
        // e anche i secondi della linea occupata
        pv.open(); pv.fail(http, 458, 50_000L); pv.fail(http, 458, 53_000L); full.open(pv.tell(), pv.busyAt)
        assertFalse("a 4 secondi dalla prima, che era nel riquadro", full.fail(http, 458, 54_000L)); assertTrue("a 5", full.fail(http, 458, 55_000L))
    }

    /** «occupato» passato, l'HLS si è aperto e si vede: un errore diverso dopo 5 secondi non basta da solo, il secondo di fila sì; e se torna
     *  a dire «occupato» si esce a 5 secondi dal primo: un HLS che si apre e muore di continuo non tiene il canale nero */
    @Test fun occupatoPassatoNonFaLasciareUnHlsCheVa() {
        val x = HlsNo(); assertFalse(x.fail(http, 458, 1_000L)); x.ready()
        assertFalse("un singhiozzo a 20 secondi", x.fail(2001, 0, 20_000L)); assertTrue("due di fila", x.fail(2001, 0, 22_000L))
        val y = HlsNo(); y.fail(http, 458, 1_000L); y.ready(); assertFalse(y.fail(http, 458, 4_000L)); y.ready(); assertTrue("occupato che torna", y.fail(http, 458, 6_000L))
        val z = HlsNo(); z.fail(http, 458, 1_000L); z.ready(); z.fail(http, 458, 4_000L); assertTrue("dopo l'ultimo occupato non si è più aperto", z.fail(2001, 0, 6_000L))
        z.fail(http, 458, 1_000L); z.ready(); z.open(); z.fail(http, 458, 1_000L); assertTrue("canale nuovo: non resta niente", z.now(2001, 0, 6_000L))
    }

    /** il lettore salta le sue tre richieste in più solo quando quel «no» basta per cambiare: è la stessa risposta di [HlsNo.fail] */
    @Test fun ilLettoreDiceNoSubitoSoloSeBasta() {
        val x = HlsNo()
        assertTrue("404: subito", x.now(0, 404)); assertFalse("403, il primo: i tentativi di sempre", x.now(0, 403)); assertFalse(x.now(0, 0)); assertFalse(x.now(0, 458))
        assertEquals("guardare non conta", 0, x.n)
        x.fail(http, 403); assertTrue("403, il secondo", x.now(0, 403)); assertTrue(x.now(0, 0)); assertFalse("occupata: mai", x.now(0, 458))
        for (n in 0..3) for (h in listOf(0, 401, 403, 404, 410, 429, 458, 500, 503, 509)) { val a = HlsNo().apply { open(n) }; val b = a.now(0, h); assertEquals("n $n HTTP $h", b, a.fail(if (h == 0) 2001 else http, h)) }
        // occupata da 5 secondi: il «no» basta, e arriva subito
        val y = HlsNo(); y.fail(http, 458, 1_000L); assertFalse(y.now(0, 458, 5_999L)); for (h in listOf(0, 403, 458, 502)) assertTrue("HTTP $h", y.now(0, h, 6_000L))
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
        for (code in listOf(404, 403, 500, 458, 503)) {
            val no = HlsNo(); val f = FermoFmt(); var ts = false; val at = ArrayList<Long>()
            var now = 1_000L
            while (now < 1_800_000L) {
                if (ts) { if (f.fail(now, 0, busy = code in SLOT_BUSY, busyMs = Fermo.busyMs(code), passing = code >= 500)) { f.leave(now, 0); ts = false } }
                else if (no.fail(http, code, now) && f.backOk(now)) { f.arrive(now); ts = true; at.add(now) }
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
        // il lettore salta le richieste in più solo dove lo dice [Subito]: prima di tutto la lista di un HLS che lascerebbe il posto al TS
        has(pl, "if (live) sources.setLoadErrorHandlingPolicy(ListPolicy())"); has(pl, "if (Subito.now(i.mediaLoadData.dataType == C.DATA_TYPE_MANIFEST, httpCode(i.exception), android.os.SystemClock.elapsedRealtime())) C.TIME_UNSET"); has(src("Riapri"), "return no?.now(0, http, at) == true || (hls && http >= 400) || (home && http >= 400 && Nero.sureNo(0, http))")
        // tutto sotto «x.fermo»: spenta, l'anteprima non sa nemmeno che l'altro formato c'è, e lo schermo intero non guarda la regola
        has(la, "val fermo = Fermo.now()"); has(la, "val ts = if (fermo) all.firstOrNull { Players.isHls(it) != Players.isHls(url) } ?: \"\" else \"\"")
        has(la, "private fun pvHls(): Boolean = pvTs.isNotEmpty() && Players.isHls(pvHome)")
        has(la, "HlsNo.opening = if (pvHls() && !pvAway() && pvFmt.backOk(pvOpenAt) && !pvNero.lineWait(pvOpenAt)) pvNo else null")
        // (29 dicembre, [Nero]) e dal TS all'HLS solo se è nero da 5 secondi, o con un «no» sicuro del server
        has(la, "val turn = pvTs.isNotEmpty() && !away && !none && !waitMine && (if (black) true else if (!pvHls()) !mute && !busy && !refused && !previewShown && !pvPlayed && pvAnswer != Fermo.NO && Nero.sureNo(code, http)\n            else if (mute) !pvNo.was else pvNo.fail(code, http, now)) && pvFmt.backOk(now) && (black || !pvNero.lineWait(now))")
        // la linea occupata non ferma il riquadro prima dei 5 secondi, e dopo si cambia anche mentre la si aspettava, nelle due schermate
        has(la, "val slot = (hold || waitMine) && !turn && !daCapo"); has(la, "if (waits) pvSlotN++ else if (!held) pvFails++"); has(la, "mine = pvFails).let { if (waits) pvNo.pause(it, now) else it }")
        has(pa, "val slot = hold && !noHls"); has(pa, "App.main.postDelayed(retryR, if (waits) hlsNo.pause(pause, now) else pause)")
        has(pa, "private fun hlsHome(): Boolean = live && fermo && urlIdx == fermoStartIdx && (fermoStartIdx == 0 || fermoStartIdx == imparato) && fermoOther() >= 0 && !fermoOtherHls() && \"hls\" !in fermoPlayed")
        has(pa, "val noHls = kind == \"error\" && !waitMine && hlsHome() && hlsNo.fail(code, http, now) && neroBack(now)")
        has(pa, "HlsNo.opening = if (hlsHome() && neroBack(startAt)) hlsNo else null"); has(pa, "private fun neroBack(now: Long): Boolean = fermoFmt.backOk(now) && !nero.lineWait(now)")
        // il secondo 403 di fila vale anche nei 40 secondi dopo un altro cambio di formato ([Fermo.slotHold]): si guarda prima
        assertTrue(pa.indexOf("        val noHls = ") in 0 until pa.indexOf("        val slot = hold && ")); assertTrue(la.indexOf("        val turn = ") in 0 until la.indexOf("        val slot = (hold || waitMine) && "))
        // un collegamento alla volta: nel riquadro il lettore si ferma prima di mettere l'altro indirizzo
        assertTrue(la.indexOf("try { p.stop() } catch (_: Exception) {} // il collegamento di prima si chiude prima di riaprire") in 0 until la.indexOf("pvWhy = why; pvGo(pvTs); pvFmt.arrive(now);"))
        // allargando si dice allo schermo intero quello che si sa, nelle due strade
        assertEquals(2, la.split(".putExtra(\"hlsWhy\", ").size - 1); assertEquals(2, la.split(".putExtra(\"hlsN\", ").size - 1); assertEquals(2, la.split(".putExtra(\"hlsBusy\", ").size - 1)
        has(pa, "hlsNo.open(pvN, pvBusyAt)")
        has(pa, "if (!variant && id != pvId) pvId = 0L")
        // secondo OK svelto su un canale nuovo: quello che si sa dell'HLS si azzera appena il canale cambia, prima di tutto il resto di [startVideo]
        val reset = "pvNo.open(); pvFmt.open(); pvWhy = \"\"; pvTs = \"\""
        has(la, reset); assertTrue(la.indexOf("previewId = id\n") in 0 until la.indexOf(reset)); assertTrue(la.indexOf(reset) < la.indexOf("pvHome = url; pvTs = ts; pvNo.open()"))
        // schermata ricreata da Android: quello che si sapeva dall'anteprima non si rilegge
        has(pa, "if (savedInstanceState == null) { pvId = curId; pvWhy = ")
        // i secondi dell'HLS muto continuano allargando; «occupato» finisce solo quando si apre l'HLS, non il TS
        has(la, "pvBytes0, pvBufAt) {"); has(pa, "l.bufAt in 1 until bufferingSince) bufferingSince = l.bufAt")
        has(la, "if (pvAway()) pvNo.close() else pvNo.ready()"); has(pa, "if (fmt == \"hls\") hlsNo.ready() else hlsNo.close()")
        has(la, "net || again, now - pvOpenAt")
        // il TS messo al posto dell'HLS: vale anche per una radio e con il video nero; server nuovo e HLS che è andato: si riparte puliti
        has(pa, "if (fermoNoHls && fermoAway && (chanShown || kind == \"freeze\" || fermoMoveSec >= FermoFmt.SEEN_SEC))")
        has(pa, "hlsNo.open(); fermoFmt.open(); slotTries = 0"); has(pa, "{ hlsNo.good(); fermoNoHls = false }")
        has(pa, "Fermo.flip(fmt in fermoPlayed, kind == \"stall\", net, modeFails, fermoCalm() && !hlsHome())")
        // i rifiuti presi dal TS arrivano alla scritta anche se in mezzo l'HLS risponde 404 o tace
        has(pa, "val same = fermo && fermoNoHls && refused && (refuseN > 0 || (fermoAway && !Fermo.slotHold(now, fermoMuteAt)))")
        has(pa, "val keepRef = fermoNoHls && !busy && hlsHome()"); has(pa, "refuseWhy = why } else if (!keepRef) refuseN = 0 }")
        has(pa, "if (busy && urlIdx != was) fermoFmt.busyKeep(since)")
    }

    /**
     * 4.1.29: i 5 secondi di «occupato» si contano dal primo rifiuto che il lettore ha ricevuto ([HlsNo.heard]), non da quando, dopo altre tre richieste,
     * lo dice all'app. Prima erano quasi dieci: un canale con l'HLS sempre «occupato» passava al TS a 10 secondi
     */
    @Test fun iSecondiDalPrimoRifiuto() {
        val x = HlsNo(); x.heard(458, 10_200L); x.heard(458, 10_400L); assertEquals(10_200L, x.busyAt)
        assertFalse("il lettore lo dice a 13,8", x.fail(http, 458, 13_800L)); assertTrue("cinque secondi dal primo", x.now(0, 458, 15_200L)); assertTrue(x.fail(http, 458, 15_200L))
        val y = HlsNo(); y.heard(404, 10_000L); y.heard(0, 10_000L); assertEquals("solo «occupato»", 0L, y.busyAt)
        val z = HlsNo(); z.good(); z.heard(458, 10_000L); assertEquals("l'HLS qui è già andato", 0L, z.busyAt)
    }

    /** 4.1.29 ([Subito]): quali «no» il lettore dice subito, senza richiederli altre tre volte */
    @Test fun iNoCheArrivanoSubito() {
        try {
            HlsNo.opening = null; Subito.close()
            for (l in listOf(true, false)) for (h in listOf(0, 401, 403, 404, 410, 458, 503)) assertFalse("di serie, HTTP $h", Subito.now(l, h, 1_000L))
            Subito.open(hls = true, ts = false)
            for (h in listOf(401, 403, 404, 429, 458, 503, 509)) { assertTrue("HLS messo in fretta, HTTP $h", Subito.now(true, h, 1_000L)); assertFalse("il TS no, HTTP $h", Subito.now(false, h, 1_000L)) }
            assertFalse("rete: di serie", Subito.now(true, 0, 1_000L))
            Subito.open(hls = false, ts = true)
            for (h in listOf(404, 410, 400, 405)) assertTrue("TS che non c'è, HTTP $h", Subito.now(false, h, 1_000L))
            for (h in listOf(0, 401, 403, 429, 458, 500, 502, 503, 509)) assertFalse("TS, HTTP $h", Subito.now(false, h, 1_000L))
            assertFalse("la lista no", Subito.now(true, 404, 1_000L))
            Subito.open(hls = false, ts = false, line = true)
            for (h in listOf(429, 458, 509)) assertTrue("TS chiesto perché l'HLS era occupato, HTTP $h", Subito.now(false, h, 1_000L)); assertFalse(Subito.now(false, 404, 1_000L)); assertFalse(Subito.now(false, 403, 1_000L))
            Subito.close(); assertFalse("canale partito", Subito.now(false, 458, 1_000L))
            // senza profilo: l'HLS del pannello che non c'è si lascia subito, prima il TS partiva dopo 3 secondi (trovato con la TV simulata)
            Subito.open(hls = false, ts = false, home = true)
            for (h in listOf(400, 404, 405, 410)) { assertTrue("HLS di partenza senza profilo, HTTP $h", Subito.now(true, h, 1_000L)); assertFalse(Subito.now(false, h, 1_000L)) }
            for (h in listOf(0, 401, 403, 429, 458, 500, 503, 509)) assertFalse("HLS di partenza senza profilo, HTTP $h: di serie", Subito.now(true, h, 1_000L))
            Subito.close(); assertFalse("canale partito", Subito.now(true, 404, 1_000L))
            // l'HLS di partenza: decide [HlsNo.now], e i secondi si contano da qui
            val x = HlsNo(); HlsNo.opening = x
            assertTrue(Subito.now(true, 404, 1_000L)); assertFalse(Subito.now(true, 458, 2_000L)); assertEquals(2_000L, x.busyAt); assertFalse(Subito.now(true, 458, 6_900L)); assertTrue("dopo 5 secondi", Subito.now(true, 458, 7_000L))
        } finally { HlsNo.opening = null; Subito.close() }
    }

    /** le righe che accendono e spengono [Subito] ci sono ancora, e il lettore lo chiede davvero */
    @Test fun subitoSiAccendeESiSpegne() {
        fun src(n: String) = java.io.File("src/main/java/com/kairos/xc/$n.kt").readText()
        fun has(s: String, w: String) = assertTrue(w, s.contains(w))
        has(src("Players"), "if (Subito.now(i.mediaLoadData.dataType == C.DATA_TYPE_MANIFEST, httpCode(i.exception), android.os.SystemClock.elapsedRealtime())) C.TIME_UNSET")
        val pa = src("PlayerActivity"); val la = src("LiveActivity")
        has(pa, "        neroSubito()\n"); has(pa, "val dark = live && neroOn && !modeShown"); has(pa, "home = dark && fmt == \"hls\" && !fermo && !nero.used && fermoOther() >= 0)"); has(la, "val dark = Fermo.now() && !pvPlayed")
        assertEquals("canale partito, e schermata ferma", 2, pa.split("Subito.close()").size - 1); assertEquals(2, la.split("Subito.close()").size - 1)
    }
}
