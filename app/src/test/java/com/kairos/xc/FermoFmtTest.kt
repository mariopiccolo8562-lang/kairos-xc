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
        assertEquals("la prima è di oltre cinque minuti fa", stay, g.stall(FermoFmt.WIN_MS + 1_000, 8))
        val h = FermoFmt()
        h.stall(0, 8); h.stall(30_000, 8); h.good(10, moved = true)
        assertEquals("dieci secondi buoni non bastano a cancellare il conto", leave, h.stall(60_000, 12))
        val k = FermoFmt()
        k.stall(0, 8); k.stall(30_000, 8); k.good(FermoFmt.SHORT_SEC, moved = true)
        assertEquals("un minuto buono sì", stay, k.stall(120_000, 65)); assertEquals(stay, k.stall(140_000, 8))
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
        assertTrue("mai lasciato: si può provare", f.backOk(0)); assertFalse(f.goBack())
        f.leave(100_000)
        assertFalse("appena lasciato", f.backOk(101_000)); assertFalse(f.backOk(100_000 + 59_000)); assertTrue("dopo un minuto", f.backOk(100_000 + 60_000))
        f.back(200_000); f.leave(300_000)
        assertFalse(f.backOk(300_000 + 200_000)); assertTrue("la seconda volta cinque minuti", f.backOk(300_000 + 300_000))
        f.back(700_000); f.leave(800_000); assertFalse(f.backOk(800_000 + 800_000)); assertTrue("poi un quarto d'ora", f.backOk(800_000 + 900_000))
        assertEquals(3, f.left); assertEquals(FermoFmt.quiet(3), FermoFmt.quiet(30)); assertEquals(FermoFmt.quiet(1), FermoFmt.quiet(0))
        f.open(); assertEquals(0, f.left); assertTrue("canale scelto di nuovo: da capo", f.backOk(800_001))
    }

    /** nessun vicolo cieco: se l'indirizzo di partenza non dà niente si torna a quello che almeno qualcosa dava, e ci si resta */
    @Test fun seAncheQuelloDiPartenzaNonVaSiTorna() {
        val f = FermoFmt()
        f.leave(0)
        f.origFail(0); assertFalse("una volta non basta", f.backOk(5_000)); f.origFail(1); assertTrue(f.goBack()); assertTrue(f.backOk(6_000))
        f.back(6_000)
        assertFalse("tornati", f.goBack())
        for (i in 1..6) assertEquals("poca immagine: è comunque più dell'altro, non si lascia", stay, f.stall(10_000L + i * 20_000L, 8))
        assertEquals("cinque minuti dopo si può riprovare l'altro", leave, f.stall(6_000 + FermoFmt.HOLD_MS + 1_000, 8))
        val g = FermoFmt()
        g.leave(0); g.back(6_000); g.freeze(10_000)
        assertEquals("ma se non dà più niente si lascia lo stesso", drop, g.freeze(20_000))
        val h = FermoFmt()
        h.leave(0); h.origFail(0); h.origFail(20); h.origFail(0)
        assertFalse("in mezzo l'immagine si è vista", h.goBack()); h.origFail(0); assertTrue(h.goBack()); h.good(10, moved = false); assertFalse(h.goBack())
    }

    /** prima: 24 riaperture in dieci minuti sul formato imparato che dava una ventina di secondi alla volta */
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

    @Test fun unFormatoPeggioratoSiLasciaInPocheRiaperture() {
        val f = FermoFmt(); var t = 0L; var n = 0
        while (n < 24) { t += 25_000; n++; if (f.stall(t, 20) != stay) break }
        assertEquals(3, n); assertTrue(t <= 90_000)
    }
}
