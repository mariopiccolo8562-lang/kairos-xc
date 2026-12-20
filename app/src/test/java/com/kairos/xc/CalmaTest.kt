package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.24: le liste aspettano i menu, senza più il limite di 30 minuti */
class CalmaTest {
    @Test fun nienteInVisioneSiParteSubito() { assertTrue(Calma().go(false)) }

    @Test fun durantePartitaNonSiParteMai() {
        val c = Calma()
        // tre ore di visione, un controllo ogni 3 secondi: prima a mezz'ora le liste partivano lo stesso
        assertEquals(0, (1..3_600).count { c.go(true) })
    }

    @Test fun dopoLaVisioneQuindiciSecondiDiMenu() {
        val c = Calma()
        assertFalse(c.go(true))
        assertEquals(listOf(false, false, false, false, true), (1..5).map { c.go(false) })
    }

    /** seconda verifica: una parte lasciata a metà non si ricomincia ogni 15 secondi di menu */
    @Test fun dopoOgniVoltaAMetaMenuPiuLunghi() {
        assertEquals(listOf(5, 10, 20, 40, 80, 100, 100), (0..6).map { Calma.quietFor(it) })
        assertEquals("mai meno di 15 secondi", 5, Calma.quietFor(-3)); assertEquals("mai più di 5 minuti", 100, Calma.quietFor(99))
        // il cliente guarda un'anteprima 21 s e sta nei menu 21 s, per mezz'ora; una parte delle liste vuole 60 s di fila
        fun starts(grow: Boolean): Int {
            var t = 0L; var n = 0; var halves = 0
            fun viewing(x: Long) = (x % 42_000) < 21_000
            while (t < 30 * 60_000L) {
                val c = Calma(if (grow) Calma.quietFor(halves) else Calma.QUIET)
                while (!c.go(viewing(t)) && t < 30 * 60_000L) t += 3_000
                if (t >= 30 * 60_000L) break
                n++; val from = t
                while (t - from < 60_000 && !viewing(t)) t += 500
                if (t - from >= 60_000) break
                halves++
            }
            return n
        }
        assertTrue("prima: una lista intera richiesta e buttata a ogni giro", starts(false) >= 40)
        assertEquals("ora: una volta sola, poi si aspetta un menu abbastanza lungo", 1, starts(true))
        // parte appena lasciata a metà e il canale è già stato richiuso: si aspetta lo stesso il menu lungo, non si riparte subito
        val c = Calma(Calma.quietFor(1), watched = true)
        assertEquals(listOf(false, false, false, false, false, false, false, false, false, true), (1..10).map { c.go(false) })
    }

    /** seconda verifica: le prove dei DNS aspettano 15 secondi di menu */
    @Test fun proveDeiDnsDopoQuindiciSecondiDiMenu() {
        assertTrue("mai guardato niente: subito", Calma.after(5_000, 0L))
        assertFalse("anteprima spenta un attimo fa (sta partendo lo schermo intero)", Calma.after(100_300, 100_000)); assertFalse(Calma.after(114_999, 100_000))
        assertTrue(Calma.after(115_000, 100_000)); assertTrue("orologio strano: non si resta bloccati", Calma.after(50_000, 100_000))
    }

    /** seconda verifica: le liste ferme ad aspettare i menu non tengono aperta l'app («x.idle»): con l'anteprima accesa aspetterebbero per sempre */
    @Test fun listeInAttesaNonFermanoLaChiusuraDaSola() {
        assertTrue("sta scaricando davvero", Idle.busy(syncRunning = true, syncWaiting = false, updating = false))
        assertFalse("aspetta che finisca la visione", Idle.busy(syncRunning = true, syncWaiting = true, updating = false))
        assertTrue("aggiornamento dell'app in corso", Idle.busy(syncRunning = true, syncWaiting = true, updating = true))
        assertFalse(Idle.busy(syncRunning = false, syncWaiting = false, updating = false))
        // dieci minuti fermi nei menu con l'anteprima accesa e le liste in attesa: prima niente avviso, ora sì
        assertFalse(Idle.due(10, 11 * 60_000L, player = false, busy = true))
        assertTrue(Idle.due(10, 11 * 60_000L, player = false, busy = Idle.busy(syncRunning = true, syncWaiting = true, updating = false)))
    }

    @Test fun cambioCanaleRicominciaAContare() {
        val c = Calma()
        c.go(true); repeat(4) { assertFalse(c.go(false)) }
        assertFalse("anteprima di un altro canale", c.go(true))
        assertEquals(listOf(false, false, false, false, true), (1..5).map { c.go(false) })
    }
}
