package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.27: il formato scelto dall'app va ancora bene, o si torna a quello del pannello? */
class FermoFmtTest {
    private val stay = FermoFmt.STAY
    private val leave = FermoFmt.LEAVE
    private val drop = FermoFmt.DROP
    private fun FermoFmt.freeze(now: Long, sec: Int = 0) = fail(now, sec, busy = false, sure = true, netOnly = false, fresh = false)
    private fun FermoFmt.stall(now: Long, sec: Int = 0) = fail(now, sec, busy = false, sure = false, netOnly = false, fresh = false)
    private fun FermoFmt.http404(now: Long) = fail(now, 0, busy = false, sure = true, netOnly = false, fresh = false)
    private fun FermoFmt.offline(now: Long) = fail(now, 0, busy = false, sure = false, netOnly = true, fresh = false)
    private fun FermoFmt.busy(now: Long, fresh: Boolean = false) = fail(now, 0, busy = true, sure = false, netOnly = false, fresh = fresh)

    @Test fun fermaAllInizioO404AllaSecondaSiLascia() {
        val f = FermoFmt()
        assertEquals(stay, f.freeze(1_000)); assertEquals("due aperture senza immagine: via, e si dimentica subito", drop, f.freeze(12_000))
        val g = FermoFmt()
        assertEquals(stay, g.http404(1_000)); assertEquals(drop, g.http404(3_000))
        val h = FermoFmt()
        assertEquals(stay, h.stall(1_000)); assertEquals("muto due volte: può essere il server, si dimentica solo se l'altro va", leave, h.stall(20_000))
    }

    @Test fun pochiSecondiDiImmagineTreVolteSiLascia() {
        val f = FermoFmt()
        assertEquals(stay, f.stall(20_000, sec = 8)); assertEquals(stay, f.freeze(45_000, sec = 12)); assertEquals("terza in cinque minuti", leave, f.stall(70_000, sec = 5))
        val g = FermoFmt()
        g.stall(0, 8); g.stall(60_000, 8)
        assertEquals("la prima è di oltre un quarto d'ora fa", stay, g.stall(FermoFmt.LONG_MS + 1_000, 8))
        val m = FermoFmt()
        m.stall(0, 0); m.stall(60_000, 8); assertEquals("una senza immagine conta solo per cinque minuti", stay, m.stall(FermoFmt.WIN_MS + 1_000, 8))
        val h = FermoFmt()
        h.stall(0, 8); h.stall(30_000, 8); h.good(10, moved = true)
        assertEquals("dieci secondi buoni non bastano a cancellare il conto", leave, h.stall(60_000, 12))
        val k = FermoFmt()
        k.stall(0, 8); k.good(FermoFmt.SHORT_SEC, moved = true)
        assertEquals("un minuto buono sì", stay, k.stall(120_000, 65)); assertEquals("due in un quarto d'ora", stay, k.stall(FermoFmt.LONG_MS + 10_000, 8))
    }

    /** un HLS che si ferma ogni 70-180 secondi: ogni apertura è «buona», ma un'ora così sono 20-40 riaperture. Al terzo guaio in un quarto d'ora via */
    @Test fun treGuaiInUnQuartoDOraAncheDopoApertureBuone() {
        for (every in listOf(70, 100, 180, 400)) {
            val f = FermoFmt(); var t = 0L; var n = 0
            while (n < 40) { t += every * 1_000L; n++; f.good(10, true); f.good(FermoFmt.SHORT_SEC, true); if (f.stall(t, every - 15) != stay) break }
            assertEquals("ogni $every secondi", 3, n)
        }
        val f = FermoFmt()
        for (i in 1..12) { f.good(FermoFmt.SHORT_SEC, true); assertEquals("un guaio ogni dieci minuti: si resta", stay, f.stall(i * 600_000L, 590)) }
        // il conto lungo riparte solo quando si cambia formato o si sceglie di nuovo il canale
        val g = FermoFmt(); g.stall(0, 100); g.stall(110_000, 100); g.open(); assertEquals(stay, g.stall(220_000, 100))
    }

    @Test fun unaCadutaDiReteNonEColpaDelFormato() {
        val f = FermoFmt()
        for (i in 1..3) assertEquals("tentativo $i", stay, f.offline(i * 5_000L))
        assertEquals("alla quarta si prova l'altro, senza dimenticare", leave, f.offline(20_000))
        val g = FermoFmt()
        g.offline(0); g.offline(2_000); g.good(10, true)
        for (i in 1..3) assertEquals(stay, g.offline(60_000L + i))
        assertEquals("un'ora buona e poi un singhiozzo", stay, FermoFmt().stall(0, 3_600))
    }

    @Test fun occupatoOVietatoSiLasciaPrimaDelMessaggio() {
        val f = FermoFmt()
        assertEquals(stay, f.busy(0)); assertEquals(stay, f.busy(2_000)); assertEquals("tre volte ma in cinque secondi: può liberarsi", stay, f.busy(5_000)); assertEquals(leave, f.busy(9_000))
        val g = FermoFmt()
        g.busy(0, true); g.busy(2_000, true); g.busy(5_000, true)
        assertEquals("canale appena scelto: può essere la linea di quello di prima", stay, g.busy(9_000, true)); assertEquals(leave, g.busy(14_000, true))
        val h = FermoFmt()
        h.busy(0); h.busy(2_000); h.good(10, true)
        assertEquals("in mezzo è andato: il conto riparte", stay, h.busy(60_000)); assertEquals(stay, h.busy(62_000)); assertEquals(leave, h.busy(70_000))
    }

    /** MaxPlayer: 2, 4, 8, 16 secondi fra un tentativo e l'altro. Il formato che dà 403 si lascia prima che i rifiuti diventino «Collegamento
     *  rifiutato», e l'indirizzo di partenza ha i suoi quattro tentativi e i suoi venti secondi */
    @Test fun maxPlayerProvaLIndirizzoDiPartenzaPrimaDelMessaggio() {
        for (mode in listOf(Modo.MAX, Modo.MIRKO)) for (fresh in listOf(true, false)) {
            val f = FermoFmt(); var t = 0L; var n = 0; var refused = 0
            while (true) {
                n++; refused++
                if (f.busy(t, fresh) != stay) break
                assertTrue("modo $mode: nessun messaggio prima di aver lasciato il formato", Riapri.next(mode, true, false, n, true, 500, refused, t) != Riapri.STOP)
                t += maxOf(Riapri.next(mode, true, false, n, true, 500, refused, t), Fermo.slotWait(n)) + 300
                assertTrue("si lascia entro poco", n < 10 && t < 40_000)
            }
            // l'indirizzo di partenza: conti da zero
            assertTrue(Riapri.next(mode, true, false, 1, true, 500, 0, 0) != Riapri.STOP)
            for (i in 1..3) assertTrue(Riapri.next(mode, true, false, i, true, 500, i, 14_000) != Riapri.STOP)
        }
    }

    @Test fun nienteAvantiEIndietro() {
        val f = FermoFmt()
        assertTrue("mai lasciato: si può provare", f.backOk(0)); assertFalse(f.goBack(0))
        for ((n, pause) in listOf(1 to 60_000L, 2 to 60_000L, 3 to 300_000L, 4 to 900_000L)) {
            val t = n * 10_000_000L
            f.leave(t); assertEquals(n, f.left)
            assertFalse("appena lasciato", f.backOk(t + 1_000)); assertFalse(f.backOk(t + pause - 1)); assertTrue("volta $n", f.backOk(t + pause))
            f.back(t + pause)
        }
        assertEquals(FermoFmt.quiet(4), FermoFmt.quiet(30)); assertEquals(FermoFmt.quiet(1), FermoFmt.quiet(0))
        assertEquals(listOf(300_000L, 900_000L, 1_800_000L, 1_800_000L), (1..4).map { FermoFmt.hold(it) })
        f.open(); assertEquals(0, f.left); assertEquals(0, f.gave); assertTrue("canale scelto di nuovo: da capo", f.backOk(50_000_001))
    }

    /** nessun vicolo cieco: se l'indirizzo di partenza non dà niente si torna a quello che almeno qualcosa dava, e ci si resta */
    @Test fun seAncheQuelloDiPartenzaNonVaSiTorna() {
        val f = FermoFmt()
        f.leave(0, 20)
        f.origFail(0); assertFalse("una volta non basta", f.backOk(5_000)); f.origFail(1); assertTrue(f.goBack(6_000)); assertTrue(f.backOk(6_000))
        f.back(6_000)
        assertFalse("tornati", f.goBack(6_000))
        for (i in 1..6) assertEquals("poca immagine: è comunque più dell'altro, non si lascia", stay, f.stall(10_000L + i * 20_000L, 8))
        assertEquals("cinque minuti dopo si può riprovare l'altro", leave, f.stall(6_000 + FermoFmt.hold(1) + 1_000, 8))
        val g = FermoFmt()
        g.leave(0, 20); g.back(6_000); g.freeze(10_000)
        assertEquals("ma se non dà più niente si lascia lo stesso", drop, g.freeze(20_000))
        val h = FermoFmt()
        h.leave(0, 20); h.origFail(0); h.origFail(20); h.origFail(0)
        assertFalse("in mezzo l'immagine si è vista", h.goBack(9_000)); h.origFail(0); assertTrue(h.goBack(9_000)); h.good(10, moved = false); assertFalse(h.goBack(9_000))
        val k = FermoFmt()
        k.leave(0, 40); k.origFail(0, clear = true, frozen = true)
        assertTrue("ferma per tutti i suoi dieci secondi: basta una volta", k.goBack(12_000))
        val p = FermoFmt()
        p.leave(0, 90); p.origFail(6); p.origFail(6); assertTrue("sei secondi contro novanta: va peggio", p.goBack(20_000))
        val q = FermoFmt()
        q.leave(0, 15); q.origFail(6); q.origFail(6); assertFalse("sei contro quindici: non è un motivo per girare", q.goBack(20_000))
    }

    /** la rete e i 5xx passano da soli: non dicono che il formato di partenza è peggio, e non fanno tornare a uno che non mostrava niente */
    @Test fun laReteNonFaTornareAUnFormatoMorto() {
        val f = FermoFmt()
        f.leave(0, 0)
        for (i in 1..10) f.origFail(0, clear = false)
        assertFalse("canale giù da 40 secondi", f.goBack(40_000)); assertFalse(f.backOk(40_000))
        assertTrue("dopo un minuto un tentativo solo", f.goBack(60_000)); f.back(60_000)
        assertEquals("non mostra niente: si lascia al primo guaio", leave, f.offline(61_000)); f.leave(61_000, 0)
        f.origFail(0); f.origFail(0); assertFalse("e la seconda volta si aspetta la pausa anche con guai chiari", f.goBack(70_000)); assertTrue(f.goBack(121_000))
        // guai chiari (404, formato rotto) anche di là: la prima volta un tentativo subito, può essere rimasto solo quello
        val g = FermoFmt(); g.leave(0, 0); g.origFail(0); assertFalse(g.goBack(3_000)); g.origFail(0); assertTrue(g.goBack(6_000))
        // il tentativo solo finisce se l'immagine va
        g.back(6_000); g.good(10, true); assertEquals(stay, g.stall(60_000, 0))
        // un formato che qualcosa mostrava: la rete non basta lo stesso, finché non è passata la pausa
        val h = FermoFmt(); h.leave(0, 30); h.origFail(0, clear = false); h.origFail(0, clear = false); assertFalse(h.goBack(10_000)); assertTrue(h.goBack(60_000))
    }

    /** l'indirizzo di partenza sa solo rifiutare: si torna al formato che dava immagini a pezzi, non a «Collegamento rifiutato» */
    @Test fun seQuelloDiPartenzaRifiutaSoltantoSiTorna() {
        val f = FermoFmt(); f.leave(0, 40)
        f.origBusy(1_000); f.origBusy(5_000); f.origBusy(9_000); assertFalse("può essere ancora la sua apertura di prima", f.goBack(9_000))
        f.origBusy(1_000 + FermoFmt.BUSY_FRESH_MS); assertTrue(f.goBack(16_000))
        val g = FermoFmt(); g.leave(0, 40); g.origBusy(1_000); g.origBusy(5_000); g.origFail(20); g.origBusy(40_000); g.origBusy(42_000)
        assertFalse("in mezzo l'immagine si è vista", g.goBack(42_000))
        val h = FermoFmt(); h.leave(0, 0); for (i in 0..9) h.origBusy(i * 4_000L)
        assertFalse("quello lasciato non mostrava niente: riaprirlo occuperebbe la linea un'altra volta", h.goBack(36_000)); h.origBusy(Fermo.SLOT_MS); assertTrue(h.goBack(Fermo.SLOT_MS))
    }

    /** HLS ricordato che non va più mentre il canale è giù per 10-40 secondi (5xx, server che riparte): l'indirizzo di partenza si riprova finché
     *  torna, e il guaio dato dall'altro formato non fa mai uscire «Canale non disponibile». Stessi conti di PlayerActivity.modeFail */
    private fun downThenGood(mode: Int, down: Long, net: Boolean, http: Int): Long? {
        val f = FermoFmt(); var t = 0L; var hls = true; var fails = 0; var mine = 0
        for (i in 1..200) {
            t += 300
            if (!hls && t >= down) return t
            val away = hls
            if (hls) { f.http404(t); f.leave(t, 0); hls = false; if (f.left <= 1) fails = 0 } else f.origFail(0, clear = !(net && (http == 0 || http >= 500)))
            val turn = !away && f.goBack(t)
            fails++; if (!away) mine++
            val w = Riapri.next(mode, true, false, fails, if (away) false else net, 500, mine = if (away || turn) 0 else mine)
            if (w == Riapri.STOP) return null
            if (turn) { hls = true; f.back(t) }
            t += maxOf(w, 800L)
        }
        return null
    }
    @Test fun ricordatoRottoECanaleGiuPerQualcheSecondo() {
        for (mode in listOf(Modo.MIRKO, Modo.MAX)) for (down in listOf(10_000L, 15_000L, 20_000L, 30_000L, 40_000L)) for (http in listOf(0, 500, 503)) {
            val t = downThenGood(mode, down, true, http)
            assertTrue("modo $mode, giù per $down, errore $http: si è fermato", t != null)
            assertTrue("riparte entro una pausa del profilo ($t)", t!! <= down + 31_000)
        }
        assertEquals("un guaio che non è di rete anche di là, per sempre: allora il messaggio", null, downThenGood(Modo.MAX, 3_600_000, false, 0))
    }

    /** «Come MirkoTeam» senza «x.vero» esce da solo dal formato ricordato: se poi il canale va senza, il ricordo è ancora vero? */
    @Test fun ilProfiloEscoDalFormatoRicordato() {
        assertEquals("404 o formato rotto senza un'immagine: non va più", FermoFmt.OUT_SURE, FermoFmt.out(0, true))
        assertEquals("occupato, rete: è un dubbio", FermoFmt.OUT_DOUBT, FermoFmt.out(0, false))
        assertEquals("andava da venti secondi", FermoFmt.OUT_DOUBT, FermoFmt.out(20, true)); assertEquals(FermoFmt.OUT_DOUBT, FermoFmt.out(59, false))
        assertEquals("un'ora buona e poi un singhiozzo non dice niente", FermoFmt.OUT_NO, FermoFmt.out(3_600, true)); assertEquals(FermoFmt.OUT_NO, FermoFmt.out(60, false))
        // quanto deve andare bene l'indirizzo di partenza per scrivere che l'altro lì non serve
        assertEquals(Modo.GOOD_SEC, FermoFmt.need(0)); assertEquals("dava un po' di immagine: serve un'apertura buona", FermoFmt.SHORT_SEC, FermoFmt.need(20))
    }

    /** «Come MirkoTeam» gira l'indirizzo dopo un errore: se di là è fermo si torna al formato imparato, che andava. Prima si restava lì */
    @Test fun uscitiDalFormatoCheAndavaSiTorna() {
        assertEquals("il profilo gira l'indirizzo al primo errore", 0, Modo.nextIdx(Modo.MIRKO, true, 1, 2, 1))
        assertTrue("HLS andato 100 secondi, poi TS fermo", FermoFmt.home(100, 0))
        assertTrue("anche se ne dava pochi: di là non ce n'è", FermoFmt.home(8, 1))
        assertFalse("l'HLS non aveva mostrato niente: non si rincorre", FermoFmt.home(0, 0))
        assertFalse("il TS si muoveva: si resta", FermoFmt.home(100, 30))
        val f = FermoFmt(); f.open(); f.homeBack(0)
        for (i in 1..6) assertEquals("dà 40 secondi alla volta, ma di là niente: si resta", FermoFmt.STAY, f.stall(i * 45_000L, 40))
        assertEquals(FermoFmt.STAY, f.http404(280_000))
        assertEquals("se non mostra più niente si lascia lo stesso", FermoFmt.DROP, f.http404(282_000))
    }

    /** prima: 24 riaperture in dieci minuti sul formato imparato che dava una ventina di secondi alla volta */
    @Test fun unFormatoPeggioratoSiLasciaInPocheRiaperture() {
        val f = FermoFmt(); var t = 0L; var n = 0
        while (n < 24) { t += 25_000; n++; if (f.stall(t, 20) != stay) break }
        assertEquals(3, n); assertTrue(t <= 90_000)
    }
}
