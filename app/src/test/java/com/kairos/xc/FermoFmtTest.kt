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

    /* ---- seconda revisione (27 dicembre 2026) ---- */
    /** «MirkoTeam Medio» (5 secondi di scorta prima di partire) e «Piano» (8): il lettore mostra la prima immagine più tardi solo per la scorta.
     *  Quei secondi si aggiungono: se no su quei canali l'appunto «è partito piano» si scriveva per la scorta e basta */
    @Test fun conPiuScortaLHlsHaPiuTempo() {
        assertEquals("scorta di serie, o più piccola: come prima", 7_000L, FermoFmt.lateMs(0)); assertEquals(7_000L, FermoFmt.lateMs(1_500)); assertEquals(7_000L, FermoFmt.lateMs(2_500))
        assertEquals("Medio", 9_500L, FermoFmt.lateMs(5_000)); assertEquals("Piano", 12_500L, FermoFmt.lateMs(8_000))
        assertEquals(4_000L, FermoFmt.unsureMs(2_500)); assertEquals(6_500L, FermoFmt.unsureMs(5_000)); assertEquals(9_500L, FermoFmt.unsureMs(8_000))
        val f = early(1_000); assertFalse("con la scorta di serie qui sarebbe già «piano»", f.late(8_000, 0, startMs = 8_000)); assertFalse(f.late(13_400, 1, 8_000)); assertTrue(f.late(13_500, 1, 8_000))
        val g = early(1_000); assertFalse(g.late(9_000, 0, 5_000)); assertFalse("si muove a 9,5 secondi: con «Medio» è in tempo", g.late(10_400, FermoFmt.MOVE_SEC, 5_000)); assertFalse(g.late(20_000, 0, 5_000))
        val h = early(1_000); assertFalse(h.unsure(5_000, 0, startMs = 5_000)); assertTrue("con «Medio» si guarda a 6,5 secondi", h.unsure(7_500, 0, 5_000))
    }

    /** chi guarda il canale per 9-11 secondi se ne andava prima dei 7 del controllo, e rifaceva lo stesso cambio a ogni apertura: a 4 secondi
     *  dal cambio, se l'HLS non si muove ancora, l'appunto si scrive già */
    @Test fun dopoQuattroSecondiSenzaMuoversiLAppuntoSiScriveGia() {
        assertEquals(4_000L, FermoFmt.UNSURE_MS)
        val f = early(1_000); assertFalse(f.unsure(2_000, 0)); assertFalse("non ancora", f.unsure(4_900, 0)); assertTrue("4 secondi e niente", f.unsure(5_000, 0)); assertFalse("una volta sola", f.unsure(6_000, 0))
        val g = early(1_000); assertTrue("la prima immagine da sola non è un'immagine che va", g.unsure(5_000, 1))
        val h = early(1_000); assertFalse("si muove già da due secondi: un HLS svelto", h.unsure(5_000, FermoFmt.MOVE_SEC)); assertTrue(h.prompt(FermoFmt.MOVE_SEC)); assertFalse("domanda chiusa", h.unsure(9_000, 0))
        val k = away(1_000); assertFalse("messo dalla scala: non riguarda", k.unsure(9_000, 0)); assertFalse(k.prompt(5))
        val m = early(1_000); m.leave(3_000, 0); assertFalse("lasciato prima", m.unsure(9_000, 0))
        val n = early(1_000); assertTrue(n.late(8_000, 0)); assertFalse("il controllo dei 7 secondi ha già detto di scriverlo", n.unsure(8_000, 0)); assertFalse("e non si toglie più", n.prompt(4))
    }

    /** le tre domande in una, come le fa il lettore a ogni secondo ([FermoFmt.note]) */
    @Test fun lAppuntoDopoIlCambioSiScriveSiToglieOResta() {
        fun run(f: FermoFmt, moveFrom: Int?, until: Int, noted: Boolean = false, startMs: Int = 0): List<Int> {
            var has = noted; val out = ArrayList<Int>()
            for (s in 1..until) { val sec = if (moveFrom == null || s < moveFrom) 0 else s - moveFrom + 1
                val a = f.note(1_000L + s * 1000L, sec, startMs, has); out.add(a); if (a == FermoFmt.WRITE || a == FermoFmt.STAYS) has = true; if (a == FermoFmt.DROP) has = false }
            return out
        }
        // (passo 5) W = scritto a 4 secondi, ma non si sa ancora; S = scritto a 7, e adesso si sa: due cose diverse, con due nomi diversi
        val K = FermoFmt.KEEP; val W = FermoFmt.WRITE; val D = FermoFmt.DROP; val S = FermoFmt.STAYS
        assertEquals("quattro risposte diverse", 4, setOf(K, W, D, S).size)
        assertEquals("HLS svelto, si muove dal secondo 2: mai scritto", List(12) { K }, run(early(1_000), moveFrom = 2, until = 12))
        assertEquals("si muove dal secondo 3: a 4 secondi va già da due", List(12) { K }, run(early(1_000), 3, 12))
        assertEquals("si muove dal secondo 4: scritto a 4, tolto a 5", listOf(K, K, K, W, D, K, K, K, K, K), run(early(1_000), 4, 10))
        assertEquals("si muove dal secondo 5: tolto a 6, in tempo", listOf(K, K, K, W, K, D, K, K, K, K), run(early(1_000), 5, 10))
        assertEquals("si muove dal secondo 7: a 7 il tempo è finito, resta scritto e non si toglie più", listOf(K, K, K, W, K, K, S, K, K, K, K, K), run(early(1_000), 7, 12))
        assertEquals("non si muove mai", listOf(K, K, K, W, K, K, S, K, K, K), run(early(1_000), null, 10))
        // chi se ne va a 9-11 secondi dall'apertura (4-6 dal cambio): l'appunto c'è già
        assertTrue(FermoFmt.WRITE in run(early(1_000), null, 4)); assertFalse("prima di 4 secondi non si sa niente", FermoFmt.WRITE in run(early(1_000), null, 3))
        // un appunto che c'era già (la domanda ha fatto chiudere il TS) non si riscrive a 4 secondi e non si toglie se l'HLS poi va
        assertEquals(List(6) { K }, run(early(1_000), 5, 6, noted = true))
        assertEquals("ma se non si muove nei 7 secondi si riscrive: adesso è «partito piano»", listOf(K, K, K, K, K, K, S, K), run(early(1_000), null, 8, noted = true))
        assertEquals("messo dalla scala: niente", List(12) { K }, run(away(1_000), null, 12))
        assertEquals("con «Piano» si guarda a 9,5 secondi e si chiude a 12,5", listOf(10, 13), run(early(1_000), null, 15, startMs = 8_000).withIndex().filter { it.value != K }.map { it.index + 1 })
        // la pausa del cliente salta i controlli: a quello subito dopo, anche oltre i 7 secondi, si scrive «non si sa», e a quello dopo ancora «partito piano»
        val p = early(1_000); assertEquals(K, p.note(3_000, 0, 0, false)); assertEquals(W, p.note(20_000, 0, 0, false)); assertEquals(S, p.note(21_000, 0, 0, true)); assertEquals(K, p.note(22_000, 0, 0, true))
        // l'HLS si è mosso in tempo, poi è caduto ed è stato riaperto (i secondi ripartono da zero): non è «partito piano»
        val f = early(1_000); assertEquals(listOf(K, K, K, W, K, D), run(f, 5, 6)); for (s in 7..15) assertEquals("$s", K, f.note(1_000L + s * 1000L, 0, 0, false))
        // canale nuovo: tutto da capo, e un appunto scritto sul canale di prima non si toglie da quello nuovo
        val g = early(1_000); assertEquals(W, g.note(5_000, 0, 0, false)); g.open(); g.arrive(50_000, early = true); assertEquals(K, g.note(52_000, FermoFmt.MOVE_SEC, 0, true))
    }

    /** TS fermo 5 secondi che poi sarebbe partito, HLS che va 8 secondi e ne fa 3 di rotellina, di continuo: le fermate sotto i 4 secondi non
     *  contavano mai, e ci si restava a ogni apertura con un quarto della visione persa */
    @Test fun leFermateCorteChePassanoDaSoleContano() {
        assertEquals(2, FermoFmt.HOP_SEC); assertEquals(3, FermoFmt.HOP_N); assertEquals(60_000L, FermoFmt.HOP_WIN_MS)
        val f = early(); assertFalse(f.hop(10_000)); assertFalse(f.hop(21_000)); assertTrue("la terza in un minuto", f.hop(32_000))
        assertTrue("e il guaio che ne segue lo fa lasciare, anche senza tre guai lunghi", f.fail(32_000, 20, busy = false, busyMs = 0L, passing = true))
        val g = early(); assertFalse(g.hop(10_000)); assertFalse(g.hop(45_000)); assertFalse("la prima è più vecchia di un minuto", g.hop(80_000)); assertTrue(g.hop(100_000))
        val h = shown(); for (i in 1..9) assertFalse("messo dalla scala: non contano", h.hop(i * 5_000L))
        val k = early(); k.hop(1_000); k.hop(2_000); assertTrue(k.hop(3_000)); k.leave(3_000, 20); k.arrive(20_000); k.good(10, true)
        assertFalse("lasciato e ripreso: il conto è da capo, e un guaio solo non basta", k.fail(30_000, 20, false, 0L, true))
        val m = early(); m.hop(1_000); m.hop(2_000); assertTrue(m.hop(3_000)); m.open(); m.arrive(10_000); m.good(10, true)
        assertFalse("canale nuovo: niente resta dal canale di prima", m.fail(20_000, 20, false, 0L, true))
    }

    /** i secondi fermi li conta [FermoFmt.watch], una volta al secondo, come li vede il lettore */
    @Test fun ilContoDeiSecondiFermi() {
        /** [pat]: un carattere al secondo, «m» si muove, «r» rotellina, «f» immagine ferma con l'audio; torna che cosa ha detto a ogni secondo */
        fun run(f: FermoFmt, pat: String, from: Long = 0L, sec0: Int = 0): List<Int> { var sec = sec0
            return pat.mapIndexed { i, c -> if (c == 'm') sec++; f.watch(from + (i + 1) * 1000L, moving = c == 'm', sec = sec, playing = c != 'r', slow = false, off = false) } }
        val S = FermoFmt.STAY
        // 8 secondi sì e 3 di rotellina: alla terza fermata, nel momento in cui riparte da sola
        val f = early(); val a = run(f, "mmmmmmmm" + "rrr" + "mmmmmmmm" + "rrr" + "mmmmmmmm" + "rrr" + "mm")
        assertEquals("una volta sola, al secondo 34", listOf(34), a.withIndex().filter { it.value != S }.map { it.index + 1 }); assertEquals(FermoFmt.HOP, a[33]); assertEquals(3, f.stopSec); assertFalse("era una rotellina", f.stopFrozen)
        // immagine ferma di 3 secondi con l'audio: lo stesso, e si sa che era ferma
        val g = early(); val b = run(g, "mmmmmmmm" + "fff" + "mmmmmmmm" + "fff" + "mmmmmmmm" + "fff" + "m"); assertEquals(FermoFmt.HOP, b.last()); assertTrue(g.stopFrozen)
        g.open(); assertEquals("canale nuovo: della fermata di prima non resta niente", 0, g.stopSec); assertFalse(g.stopFrozen)
        // fermate di un secondo: non contano
        val h = early(); assertTrue(run(h, "mmmmm" + "rmmmmm".repeat(20)).all { it == S })
        // tre fermate di 3 secondi ma una ogni 40: mai tre in un minuto
        val k = early(); assertTrue(run(k, "mmmmm" + ("rrr" + "m".repeat(37)).repeat(6)).all { it == S })
        // fermate lunghe (6 secondi): alla terza si lascia al quarto secondo, come prima ([spin]); le prime due hanno segnato anche la fermata corta
        val m = early(); val c = run(m, "mmmmmmmm" + "rrrrrr" + "m".repeat(20) + "rrrrrr" + "m".repeat(20) + "rrrr")
        assertEquals(FermoFmt.SPIN, c.last()); assertEquals(1, c.count { it != S }); assertEquals(4, m.stopSec)
        // l'HLS non era ancora partito (meno di 3 secondi in movimento): i secondi fermi dell'avvio non sono fermate
        val n = early(); assertTrue(run(n, "rrrrrrrrmm" + "rrrrrr").all { it == S })
        // fermata finita perché l'app ha riaperto (i secondi in movimento ripartono da zero): non è «passata da sola», non conta
        for (rest in listOf(true, false)) { val p = early(); val all = ArrayList<Int>()
            repeat(4) { all.addAll(run(p, "mmmmmmmm" + "rrr", from = it * 20_000L)); if (rest) p.rest(); all.addAll(run(p, "mmm", from = it * 20_000L + 12_000L)) }
            assertTrue("quattro fermate chiuse da una riapertura" + (if (rest) "" else ", anche se riapre in meno di un secondo"), all.all { it == S }) }
        // messo dalla scala (il TS aveva avuto i suoi 10 secondi): niente
        val q = shown(); assertTrue(run(q, ("mmmmmmmm" + "rrr").repeat(6), sec0 = 10).all { it == S })
        // radio con la copertina, o canale nuovo che si prepara: non si segna niente
        val r = early(); var sec = 0
        val d = ("mmmmmmmm" + "rrr").repeat(5).mapIndexed { i, ch -> if (ch == 'm') sec++; r.watch((i + 1) * 1000L, ch == 'm', sec, true, slow = false, off = true) }
        assertTrue(d.all { it == S })
        val s = early(); sec = 0; assertTrue(("mmmmmmmm" + "rrr").repeat(5).mapIndexed { i, ch -> if (ch == 'm') sec++; s.watch((i + 1) * 1000L, ch == 'm', sec, true, slow = true, off = false) }.all { it == S })
    }

    /** come il lettore vero: [line] ha un carattere ogni 100 ms («m» si muove, «r» rotellina, «f» immagine ferma con l'audio che va); si guarda una
     *  volta al secondo, [phase] ms dopo il secondo pieno, e si confronta con il controllo di prima come fa la schermata (video andato avanti e
     *  fotogrammi nuovi). true = l'altro formato si lascia */
    private fun left(line: String, phase: Int): Boolean {
        val f = early(); var pos = 0L; var frames = 0; var pos0 = -1L; var frames0 = -1; var sec = 0; var out = false
        line.forEachIndexed { i, c ->
            if (c != 'r') pos += 100L
            if (c == 'm') frames++
            val t = (i + 1) * 100L
            if (t % 1000L == phase.toLong()) {
                val moving = c != 'r' && pos != pos0 && frames != frames0
                if (moving) sec++
                if (f.watch(t, moving, sec, playing = c != 'r', slow = false, off = false) != FermoFmt.STAY) out = true
                pos0 = pos; frames0 = frames
            }
        }
        return out
    }

    /**
     * (ritocchi) Le fermate corte si contano a controlli, uno al secondo, non a secondi veri: qui è scritto che cosa vuol dire. Cinque fermate
     * lunghe uguali, una ogni 10 secondi giusti (così cadono sempre nello stesso punto rispetto al controllo), provate in tutti e dieci i punti.
     * Si è provato a contare la durata vera («mai sotto i 2 secondi») e si è tolto: dove il TS sarebbe partito da solo, un HLS con rotelline da
     * 1,2-1,8 secondi non si lasciava più (i numeri sono in [FermoFmt.HOP_SEC])
     */
    @Test fun leFermateCorteSiContanoAControlli() {
        fun phases(off: Int, kind: Char) = (0 until 1000 step 100).count { left(("m".repeat(100 - off) + kind.toString().repeat(off)).repeat(5) + "m".repeat(30), it) }
        for (off in 1..10) assertEquals("rotellina di $off decimi: prende un controllo solo, non conta mai", 0, phases(off, 'r'))
        for (off in 11..19) assertEquals("rotellina di $off decimi: conta solo quando cade a cavallo di due controlli", off - 10, phases(off, 'r'))
        for (off in 20..39) assertEquals("rotellina di $off decimi: conta sempre", 10, phases(off, 'r'))
        // immagine ferma con l'audio che va: un controllo «fermo» vuol dire un secondo intero senza un fotogramma nuovo
        for (off in 1..19) assertEquals("ferma $off decimi: mai", 0, phases(off, 'f'))
        for (off in 20..28) assertEquals("ferma $off decimi: solo se prende due secondi interi", off - 19, phases(off, 'f'))
        for (off in 29..39) assertEquals("ferma $off decimi: sempre", 10, phases(off, 'f'))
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

    /** tutti e due i formati «occupati» e il profilo che gira l'indirizzo a ogni errore: i 40 secondi si contano dal primo, non da ogni giro */
    @Test fun occupatoContaAncheSeIlProfiloGiraIndirizzo() {
        val f = FermoFmt(); var shutAt = 0L
        for (t in 1_000L..60_000L step 3_000L) { f.homeBusy(t); if (f.homeShut(t)) { shutAt = t; break }; val from = f.busyFrom(); f.open(); f.busyKeep(from) }
        assertTrue("$shutAt", shutAt in 41_000L..44_000L)
        val g = FermoFmt(); assertEquals(0L, g.busyFrom()); g.busyKeep(0L); assertFalse("niente da tenere", g.homeShut(100_000L))
    }
}
