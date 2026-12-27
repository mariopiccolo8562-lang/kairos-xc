package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.27: l'app è passata da sola all'altro formato: va bene, o si torna a quello di partenza? */
class FermoFmtTest {
    private val min = 60_000L
    /** appena passati all'altro formato */
    private fun away(now: Long = 0L) = FermoFmt().apply { open(); arrive(now) }
    /** l'altro formato è andato davvero per dieci secondi */
    private fun shown(now: Long = 0L) = away(now).apply { good(10, away = true) }
    private fun FermoFmt.bad(now: Long, sec: Int = 0) = fail(now, sec, busy = false, busyMs = 0L, passing = false)
    private fun FermoFmt.net(now: Long) = fail(now, 0, busy = false, busyMs = 0L, passing = true)
    private fun FermoFmt.busy(now: Long, ms: Long = Fermo.SLOT_MS) = fail(now, 0, busy = true, busyMs = ms, passing = false)

    /* ---- l'altro formato in prova ---- */
    @Test fun inProvaSiLasciaAlPrimoGuaioChiaro() {
        assertTrue("fermo, 404, muto: subito indietro", away().bad(7_000))
        val f = away(); assertTrue(f.trial); assertFalse("un errore di collegamento può essere un caso", f.net(1_000)); assertTrue("due no", f.net(4_000))
        val g = away(); g.good(10, away = true); assertFalse("è andato davvero: non è più una prova", g.trial)
    }

    @Test fun inProvaLaLineaOccupataSiAspetta() {
        // il server conta ancora il TS appena chiuso: 2, 3, 4, 5, 5… secondi di pausa ([Fermo.slotWait])
        val f = away(); var t = 0L; var n = 0
        while (!f.busy(t)) { assertTrue("non si molla prima di ${Fermo.SLOT_MS / 1000} s", t < Fermo.SLOT_MS); t += Fermo.slotWait(++n) }
        assertTrue("dopo $t ms", t in Fermo.SLOT_MS..Fermo.SLOT_MS + 5_000L)
        // chi conta il collegamento chiuso per mezzo minuto viene preso
        val g = away(); for (s in listOf(0L, 5L, 10L, 15L, 20L, 25L, 30L)) assertFalse("$s", g.busy(s * 1000))
        val h = away(); assertFalse(h.busy(0, 15_000)); assertFalse(h.busy(14_000, 15_000)); assertTrue("403 e 503: 15 secondi", h.busy(16_000, 15_000))
        val k = away(); assertFalse("mai con meno di tre risposte", k.busy(0, 0)); assertFalse(k.busy(1, 0)); assertTrue(k.busy(2, 0))
    }

    @Test fun seHaMostratoQualcosaHaPiuTentativi() {
        val f = shown(); assertFalse("una apertura senza immagine", f.bad(100_000)); assertTrue("due di fila", f.bad(110_000))
        val g = shown(); g.bad(100_000); g.good(10, away = true); assertFalse("in mezzo è andato", g.bad(200_000))
        val h = shown(); for (i in 1..3) assertFalse("rete, $i", h.net(100_000L + i)); assertTrue("quattro di fila", h.net(100_010))
    }

    @Test fun treGuaiInUnQuartoDOraSiLascia() {
        val f = shown() // un HLS che si ferma ogni 90 secondi
        assertFalse(f.bad(90_000, 80)); assertFalse(f.bad(180_000, 80)); assertTrue(f.bad(270_000, 80))
        val g = shown() // un singhiozzo ogni dieci minuti: si resta
        for (i in 1..12) assertFalse("$i", g.bad(i * 10 * min, 590))
    }

    /* ---- tornati all'indirizzo di partenza ---- */
    /** l'altro formato lasciato dopo [sec] secondi di immagine */
    private fun back(sec: Int, now: Long = 10_000L) = away().apply { leave(now, sec) }

    @Test fun unFormatoCheNonHaMostratoNienteRestaLasciatoPerUnPo() {
        val f = back(0); assertEquals(1, f.left); assertFalse(f.trial)
        f.homeFail(0, passing = false, frozen = true); f.homeFail(0, passing = false, frozen = true)
        assertFalse("niente avanti e indietro", f.goBack(20_000)); assertFalse(f.backOk(20_000))
        assertTrue("dopo un minuto si può riprovare", f.backOk(10_000 + min)); assertTrue(f.goBack(10_000 + min))
        // ogni volta che non serve la pausa si allunga
        assertEquals(listOf(1L, 4L, 9L, 15L, 15L), (1..5).map { FermoFmt.quiet(it) / min })
        assertTrue("mai lasciato: si può provare", FermoFmt().backOk(0))
    }

    @Test fun seQuelloDiPartenzaVaPeggioSiTornaSubito() {
        val f = back(80); assertFalse("ancora nessun guaio", f.goBack(11_000))
        f.homeFail(0, passing = false, frozen = true); assertTrue("fermo per tutti i suoi 10 secondi: basta una volta", f.goBack(22_000))
        val g = back(80); g.homeFail(0, passing = false, frozen = false); assertFalse("muto una volta", g.goBack(40_000)); g.homeFail(0, false, false); assertTrue("due", g.goBack(65_000 - 1))
        val h = back(80); h.homeFail(5, passing = true, frozen = false); h.homeFail(5, true, false); assertTrue("cade ogni 5 secondi, l'altro ne dava 80", h.goBack(30_000))
        val k = back(20); k.homeFail(40, false, true); k.homeFail(40, false, true); assertFalse("quello di partenza ne dà di più: si resta", k.goBack(100_000))
    }

    @Test fun gliErroriDiReteDiPartenzaNonRiportanoIndietro() {
        val f = back(80); for (i in 1..5) f.homeFail(0, passing = true, frozen = false)
        assertFalse("la rete non c'entra con il formato", f.goBack(30_000)); assertTrue("dopo la pausa si può", f.goBack(10_000 + min))
        val g = back(80); g.homeFail(0, false, false); g.good(10, away = false); assertFalse("dieci secondi non sono ancora meglio di 80", g.trial)
        g.good(40, away = false); g.homeFail(0, false, false); assertFalse("è andato bene: il conto riparte", g.goBack(60_000))
    }

    /** tornati a un formato già lasciato: i cinque minuti di prima erano troppi, 90 secondi bastano a non rimbalzare */
    @Test fun tornatiLiNonLoSiLasciaPerNovantaSecondi() {
        assertEquals(90_000L, FermoFmt.HOLD_MS)
        val f = back(80); f.arrive(100_000); f.good(10, away = true)
        assertFalse(f.bad(120_000, 5)); assertFalse(f.bad(140_000, 5)); assertFalse("terzo guaio, ma ci si è appena tornati", f.bad(160_000, 5))
        assertTrue("passati i 90 secondi si lascia", f.bad(191_000, 5))
        val g = back(80); g.arrive(100_000); assertTrue("se non mostra niente non c'è pausa che tenga", g.bad(107_000))
        val h = shown(); h.bad(1_000, 5); h.bad(2_000, 5); assertTrue("la prima volta nessuna pausa", h.bad(3_000, 5))
    }

    /** nessun ping-pong: due formati rotti tutti e due non fanno cambiare di continuo */
    @Test fun dueFormatiRottiNonRimbalzano() {
        val f = FermoFmt(); f.open(); var t = 0L; var home = true; var moves = 0
        while (t < 30 * min) {
            if (home) { t += 11_000; f.homeFail(0, false, true); if (f.left == 0 || f.goBack(t)) { f.arrive(t); home = false; moves++ } }
            else { t += 10_000; if (f.bad(t)) { f.leave(t, 0); home = true } }
        }
        assertTrue("$moves cambi in mezz'ora", moves in 2..6)
    }

    /* ---- 4.1.27: l'altro formato messo dopo pochi secondi, senza aver dato a quello di partenza i suoi 10 ---- */
    private fun early(now: Long = 0L) = FermoFmt().apply { open(); arrive(now, early = true) }

    /** TS fermo 5 secondi che poi sarebbe partito, HLS che va 20 secondi e poi fa 6 secondi di rotellina, di continuo: prima ci si restava per sempre */
    @Test fun messoDopoPochiSecondiLeFermateCorteContano() {
        assertEquals(4, FermoFmt.SPIN_SEC)
        val f = early(); assertTrue(f.early); f.good(10, away = true)
        assertFalse("una rotellina può capitare", f.spin(30_000)); assertFalse(f.spin(56_000)); assertTrue("la terza in un quarto d'ora: si torna al TS", f.spin(82_000))
        assertTrue("e il guaio che ne segue lo fa lasciare", f.fail(82_000, 20, busy = false, busyMs = 0L, passing = true))
        val g = early(); g.good(10, true); assertFalse(g.spin(1 * min)); assertFalse(g.spin(20 * min)); assertFalse("fermate lontane fra loro non si sommano", g.spin(40 * min))
        val h = early(); h.good(10, true); assertFalse(h.spin(30_000)); assertFalse("insieme ai guai che fanno riaprire", h.bad(60_000, 20)); assertTrue(h.bad(90_000, 20))
        val k = shown(); assertFalse("messo dalla scala, dopo i 10 secondi: quello di partenza era fermo davvero", k.early)
        for (i in 1..9) assertFalse("$i", k.spin(i * 20_000L))
    }

    /** niente avanti e indietro: tornati al TS, se va peggio si torna all'HLS e da lì le fermate corte non contano più */
    @Test fun unSoloRitornoPerApertura() {
        val f = early(); f.good(10, true); f.spin(30_000); f.spin(56_000); assertTrue(f.spin(82_000)); f.leave(82_000, 20)
        assertFalse("lasciato: non è più «messo dopo pochi secondi»", f.early); assertEquals(1, f.left)
        f.homeFail(0, passing = false, frozen = true); assertTrue("il TS è fermo davvero: si torna all'HLS", f.goBack(93_000))
        f.arrive(93_000); assertFalse(f.early); f.good(10, true)
        for (i in 1..9) assertFalse("rotellina $i: adesso si sa che il TS va peggio", f.spin(100_000L + i * 26_000L))
        val g = early(); g.open(); assertFalse("canale nuovo", g.early)
    }

    /** stesso ritardo nei due formati: se l'HLS messo dopo 4 secondi non si muove nei 6 che al TS restavano, il cambio non ha fatto guadagnare niente */
    @Test fun messoDopoPochiSecondiSePartePianoLoSiScrive() {
        assertEquals(6_000L, FermoFmt.LATE_MS)
        val f = early(1_000); assertFalse(f.late(4_000, 0)); assertFalse("il primo fotogramma da solo non è un'immagine che va", f.late(7_900, 1))
        assertTrue("sette secondi e ancora ferma", f.late(8_000, 1)); assertFalse("una volta sola", f.late(9_000, 1)); assertFalse(f.late(30_000, 0))
        val g = early(1_000); assertFalse(g.late(3_000, 0)); assertFalse("si muove dopo tre secondi: il cambio è servito", g.late(4_000, FermoFmt.MOVE_SEC)); assertFalse("domanda chiusa", g.late(20_000, 0))
        val h = away(1_000); assertFalse("messo dalla scala: il TS aveva avuto i suoi 10 secondi", h.late(30_000, 0))
        val k = early(1_000); k.leave(5_000, 0); assertFalse("lasciato prima", k.late(9_000, 0))
    }

    /* ---- la linea occupata sull'indirizzo di partenza ---- */
    @Test fun occupatoContaPerIlMessaggioSoloSeInsiste() {
        val f = back(0); assertFalse(f.homeShut(10_000)); f.homeBusy(10_000)
        assertFalse(f.homeShut(12_000)); assertFalse("il canale di prima può risultare in uso per mezzo minuto", f.homeShut(45_000)); assertTrue(f.homeShut(10_000 + Fermo.SLOT_MS))
        f.homeFail(0, passing = true, frozen = false); assertFalse("un altro guaio: il conto dell'occupato riparte", f.homeShut(10_000 + Fermo.SLOT_MS))
        val g = back(80); g.homeBusy(20_000); g.homeBusy(25_000); assertFalse(g.goBack(25_000)); g.homeBusy(36_000)
        assertTrue("sa solo rifiutare da 15 secondi: si torna a quello che mostrava", g.goBack(36_000))
    }

    @Test fun canaleNuovoTuttoDaCapo() {
        val f = back(80); f.homeFail(0, false, true); f.homeBusy(20_000); f.open()
        assertEquals(0, f.left); assertFalse(f.trial); assertFalse(f.goBack(10 * min)); assertTrue(f.backOk(21_000)); assertFalse(f.homeShut(10 * min))
    }
}
