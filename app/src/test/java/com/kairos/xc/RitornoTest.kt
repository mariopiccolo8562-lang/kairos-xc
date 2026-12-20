package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.23: una versione più leggera che non va non deve lasciare il cliente sulla rotellina: si torna a quella che andava */
class RitornoTest {
    @Test fun versioneMortaSiTornaAlPrimoGuasto() {
        val r = Ritorno(); assertFalse(r.trying); assertEquals(0L, r.back(1, 9))
        r.down(1, 1_000); assertTrue(r.trying)
        assertEquals("il cambio non è ancora a video", 0L, r.back(1, 0)); assertEquals(1L, r.back(2, 0))
        r.clear(); assertEquals(0L, r.back(2, 9))
    }
    @Test fun versioneBuonaSiTornaSoloSePoiMuore() {
        val r = Ritorno(); r.down(1, 1_000)
        r.good(1); assertTrue("visione buona ancora sulla versione di prima: non vale", r.trying)
        r.good(2); assertFalse(r.trying); assertEquals("un guasto passeggero", 0L, r.back(2, Modo.TRIES - 1)); assertEquals(1L, r.back(2, Modo.TRIES))
    }
    @Test fun dueDiscese() {
        val r = Ritorno(); r.down(1, 0); r.down(2, 5_000); assertEquals("la seconda parte da una mai confermata", 1L, r.back(3, 0))
        r.clear(); r.down(1, 0); r.good(2); r.down(2, 5_000); assertTrue(r.trying); assertEquals("la seconda era buona", 2L, r.back(3, 0))
    }
    /** FHD → HD che va → SD morta: si torna all'HD, e se poi muore anche lei al FHD (trovato dalla seconda verifica: restava la rotellina) */
    @Test fun ritornoDopoIlRitorno() {
        val r = Ritorno(); r.down(1, 0); r.good(2); r.down(2, 5_000); assertEquals(2L, r.back(3, 0)); r.undo()
        assertFalse("l'HD era andata: non è in prova", r.trying); assertEquals("un guasto passeggero", 0L, r.back(2, Modo.TRIES - 1)); assertEquals(1L, r.back(2, Modo.TRIES))
        r.undo(); assertFalse(r.trying); assertEquals("dalla prima non si torna da nessuna parte", 0L, r.back(1, 9)); r.undo(); assertFalse(r.trying)
    }
    /** un solo collegamento: con «linea occupata» si aspetta di più, perché anche la versione di prima sarebbe occupata */
    @Test fun rifiutiDaAspettare() {
        for (c in listOf(429, 458, 509)) { assertEquals(6, Modo.slotMax(Modo.MIRKO, c)); assertEquals("senza profilo come prima", 3, Modo.slotMax(Modo.OFF, c)) }
        for (c in listOf(403, 503)) assertEquals(3, Modo.slotMax(Modo.MAX, c))
    }
    @Test fun secondiPerPartire() {
        val r = Ritorno(); assertFalse(r.late(99_000, 6_000)); r.down(1, 1_000)
        assertFalse(r.late(6_900, 6_000)); assertTrue(r.late(7_000, 6_000))
        r.opened(6_500); assertFalse("riaperta dopo un «linea occupata»: i secondi ripartono", r.late(12_000, 6_000)); assertTrue(r.late(12_500, 6_000))
        r.good(2); assertFalse(r.late(99_000, 6_000))
        assertEquals(6_000L, Modo.lightMs(1_500)); assertEquals("MirkoTeam", 6_000L, Modo.lightMs(2_500)); assertEquals("Piano: 8 s di scorta prima di partire", 11_500L, Modo.lightMs(8_000))
    }

    /**
     * Un'ora di canale con le classi vere (Modo, Diario, Ritorno) e un controllo al secondo, come PlayerActivity (checkMode, checkDrainStart,
     * checkDiario, modeFail, modeLighter, drainBack). [srv] = cosa fa il server: ok, calo, 404, 403, muta, nera
     */
    private class Sim(val vers: List<String>, val adapt: Boolean = false, val srv: (String, Int) -> String) {
        var t = 100_000L; val t0 = t; val d = Diario(); val r = Ritorno(); var row = 1L
        var play = false; var since = t; var openAt = t; var firstReady = false; var wait = 0L; var played = false; var fails = 0; var good = 0; var froz = 0; var downs = 0; var slot = 0
        var quiet = 0L; var quietTo = 0L
        val eps = ArrayList<Long>(); val bad = HashSet<Long>(); val rows = ArrayList<Diario.Ep>()
        var still = 0; var worst = 0; var run = 0; var opens = 0; var cutWhilePlaying = 0; var paused = false; var seen = 0
        fun name() = vers[(row - 1).toInt()]
        fun open() { wait = 0L; play = false; since = t; openAt = t; firstReady = false; good = 0; froz = 0; opens++; r.opened(t); paused = false }
        fun tune(v: Long) { if (play) cutWhilePlaying++; row = v; slot = 0; d.reopened(""); open() }
        fun lighter(): Boolean {
            eps.removeAll { t - it > Modo.LIGHT_WIN_MS }
            if (!Modo.lighter(Modo.MIRKO, played, fails, eps.size, downs, adapt)) return false
            if (quiet > 0L && t >= quietTo) { bad.remove(quiet); quiet = 0L }
            val v = (row + 1..vers.size.toLong()).firstOrNull { it !in bad } ?: return false
            downs++; fails = 0; eps.clear(); r.down(row, t); tune(v); return true
        }
        fun back(mute: Boolean): Boolean {
            val to = r.back(row, fails); if (to <= 0L) return false
            val tried = r.trying; r.undo(); if (tried) { bad.add(row); if (mute) { quiet = row; quietTo = t + Modo.QUIET_MS } } else downs--
            fails = 0; tune(to); return true
        }
        fun fail(kind: String) { if (wait > 0L || back(kind != "error")) return; fails++; good = 0; froz = 0; d.reopened(kind); if (kind != "error" && lighter()) return; play = false; wait = t + Modo.delayMs(Modo.MIRKO, fails) }
        fun go(sec: Int, pauseAt: Int = -1): Sim {
            d.open(t)
            repeat(sec) {
                t += 1_000; val s = ((t - t0) / 1_000).toInt()
                if (s == pauseAt) paused = true
                if (wait > 0L && t >= wait) open()
                val a = srv(name(), s); val black = a == "nera"
                if (wait == 0L) when (a) {
                    "404" -> fail("error")
                    "403", "458" -> if (!firstReady && r.trying && slot < Modo.slotMax(Modo.MIRKO, a.toInt())) { slot++; wait = t + 1_000L * minOf(slot, 3); r.opened(wait) } else fail("error")
                    "calo", "muta" -> if (play) { play = false; since = t }
                    else -> if (!play && (firstReady || t - openAt >= 3_000)) { play = true; firstReady = true }
                }
                val moving = play && !black && wait == 0L && !paused
                if (wait == 0L && !paused) {
                    if (moving) { froz = 0; if (++good >= Modo.GOOD_SEC) { played = true; fails = 0; r.good(row) } } else good = 0
                    if (play && black) { if (++froz >= Modo.FREEZE_SEC) fail("freeze") }
                    else if (!play && t - since >= (if (a == "muta" && (firstReady || played)) Modo.DEAD_MS else Modo.waitMs("ts"))) fail("stall")
                    if (wait == 0L && !firstReady && r.late(t, Modo.lightMs(2_500))) back(true)
                }
                if (moving) run = 0 else if (!paused) { still++; run++; worst = maxOf(worst, run) }
                d.tick(t, !paused, moving, Diario.SPIN)?.let { rows.add(it) }
                if (d.justSeen(t)) { seen++; if (!(r.trying && !firstReady)) { eps.add(t); lighter() } }
            }
            return this
        }
    }
    private fun dips(s: Int, vararg at: Int) = at.any { s >= it && s < it + 4 }

    @Test fun versioneLeggeraMorta() {
        for (morta in listOf("404", "muta", "nera", "403")) {
            val x = Sim(listOf("FHD", "HD")) { v, s -> if (v == "HD") morta else if (dips(s, 60, 150, 240)) "calo" else "ok" }.go(3_600)
            assertEquals("HD $morta: si torna al FHD", "FHD", x.name()); assertTrue("HD $morta: fermo al massimo ${x.worst} s", x.worst <= 22); assertTrue("HD $morta: ${x.still} s in un'ora", x.still <= 45); assertTrue(x.opens <= 8)
            assertTrue("l'HD non si riprova", 2L in x.bad)
        }
    }
    @Test fun versioneLeggeraBuonaRestaEPoiMuore() {
        val ok = Sim(listOf("FHD", "HD")) { v, s -> if (v == "FHD" && dips(s, 60, 150, 240)) "calo" else "ok" }.go(3_600)
        assertEquals("HD", ok.name()); assertEquals(2, ok.opens + 1)
        val x = Sim(listOf("FHD", "HD")) { v, s -> if (v == "FHD" && dips(s, 60, 150, 240)) "calo" else if (v == "HD" && s > 900) "404" else "ok" }.go(3_600)
        assertEquals("era andata e poi è morta: si torna al FHD", "FHD", x.name()); assertTrue("fermo ${x.worst} s", x.worst <= 12); assertTrue("può essere stato il server: non si scarta", x.bad.isEmpty())
    }
    /** linea con un solo collegamento: per qualche secondo il server conta ancora quello di prima */
    @Test fun unSoloCollegamento() {
        var busy = 0
        val x = Sim(listOf("FHD", "HD")) { v, s -> if (v == "FHD" && dips(s, 60, 150, 240)) "calo" else if (v == "HD" && ++busy <= 3) "403" else "ok" }.go(3_600)
        assertEquals("un rifiuto subito dopo il cambio non vuol dire morta", "HD", x.name()); assertTrue(x.bad.isEmpty())
    }
    /** certi fornitori contano il collegamento di prima per 10-15 secondi: prima l'HD buona si scartava e il canale restava a blocchi */
    @Test fun unSoloCollegamentoLento() {
        var from = 0
        val x = Sim(listOf("FHD", "HD")) { v, s -> if (v == "FHD" && dips(s, 60, 150, 240)) "calo" else if (v == "HD") { if (from == 0) from = s; if (s - from < 12) "458" else "ok" } else "ok" }.go(3_600)
        assertEquals("HD", x.name()); assertTrue(x.bad.isEmpty()); assertTrue("fermo ${x.worst} s", x.worst <= 22)
    }
    /** il server giù per tutte le versioni proprio durante la discesa: l'HD era buona, dopo 10 minuti si può riprovare */
    @Test fun serverGiuNonVuolDireHdMorta() {
        val x = Sim(listOf("FHD", "HD")) { v, s -> if (s in 240..255) "muta" else if (v == "FHD" && dips(s, 60, 150, 900, 1_000, 1_100)) "calo" else "ok" }.go(3_600)
        assertEquals("HD", x.name()); assertTrue(x.bad.isEmpty())
    }
    /** tre versioni, l'ultima morta e poi muore anche quella in mezzo: si torna fino alla prima */
    @Test fun treVersioni() {
        val x = Sim(listOf("FHD", "HD", "SD")) { v, s -> when (v) { "FHD" -> if (dips(s, 60, 150, 240)) "calo" else "ok"; "HD" -> if (s > 1_200) "404" else if (dips(s, 400, 460, 520)) "calo" else "ok"; else -> "404" } }.go(3_600)
        assertEquals("FHD", x.name()); assertTrue("fermo ${x.worst} s", x.worst <= 12)
    }
    @Test fun maiSopraUnImmagineRipartita() {
        val x = Sim(listOf("FHD", "HD", "SD"), adapt = true) { _, s -> if (dips(s, 60, 180)) "calo" else "ok" }.go(1_800)
        assertEquals("la versione leggera si apre a canale fermo", 0, x.cutWhilePlaying); assertEquals("HD", x.name())
        assertEquals("la riapertura resta nel suo blocco", listOf(2, 2), listOf(x.rows.size, x.seen))
    }
    @Test fun inPausaNonRiparteDaSolo() {
        val x = Sim(listOf("FHD", "HD")) { _, s -> if (dips(s, 60, 150, 240)) "calo" else "ok" }.go(600, pauseAt = 243)
        assertTrue("il cliente ha messo in pausa durante il blocco", x.paused); assertEquals("FHD", x.name()); assertEquals(0, x.opens)
    }
}
