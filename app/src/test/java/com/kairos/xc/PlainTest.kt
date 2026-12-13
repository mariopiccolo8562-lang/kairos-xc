package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.6.5 (13 dicembre 2026): «modalità pulita» (voce o.plain), regole di Plain.kt. A visione partita si aspetta sulla stessa connessione */
class PlainTest {
    private fun decide(kind: String, err: String = "x", decoder: Boolean = false, now: Long = 1_000_000L, lastSame: Long = 0L,
                       freezes: List<Long> = emptyList(), dead: Int = 0, rounds: Int = 0) = Plain.decide(kind, err, decoder, now, lastSame, freezes, dead, rounds)

    @Test fun quandoComanda() {
        assertTrue(Plain.active(on = true, live = true, started = true, yielded = false))
        assertFalse("spenta dal pannello (o voce assente): tutto come nella 3.6.4", Plain.active(false, true, true, false))
        assertFalse("film e serie: mai", Plain.active(true, false, true, false))
        assertFalse("prima della prima immagine non cambia niente (StartGuard)", Plain.active(true, true, false, false))
        assertFalse("troppi errori di fila: scala di sempre", Plain.active(true, true, true, true))
    }

    @Test fun rotellinaTrentaSecondiENonContaSeLaScortaCresce() {
        assertEquals(30, Plain.WAIT_SEC)
        // 29 secondi fermi: ancora niente; al 30º si interviene
        var sec = 0
        repeat(29) { sec = Plain.waitTick(sec, growing = false) }
        assertFalse(Plain.waitOver(sec, 29))
        sec = Plain.waitTick(sec, growing = false)
        assertTrue(Plain.waitOver(sec, 30))
        // la scorta cresce (stanno arrivando dati): quei secondi non contano
        sec = 0
        repeat(60) { sec = Plain.waitTick(sec, growing = true) }
        assertEquals(0, sec)
        assertFalse(Plain.waitOver(sec, 60))
        // ma in ogni caso non oltre 90 s
        assertTrue(Plain.waitOver(sec, Plain.HARD_SEC))
    }

    @Test fun scortaInCrescita() {
        assertFalse("prima lettura: non si sa", Plain.growing(-1L, 5_000L))
        assertTrue(Plain.growing(1_000L, 2_000L))
        assertTrue(Plain.growing(1_000L, 1_200L))
        assertFalse("ferma", Plain.growing(1_000L, 1_000L))
        assertFalse("quasi ferma", Plain.growing(1_000L, 1_100L))
        assertFalse("in calo", Plain.growing(3_000L, 2_000L))
    }

    @Test fun rotellinaSoloLoStessoIndirizzoUnaVoltaAlMinuto() {
        assertEquals("same", decide("stall", "rotellina per oltre 30 s"))
        assertEquals("riaperto 59 s fa: si aspetta", "wait", decide("stall", now = 100_000L, lastSame = 41_000L))
        assertEquals("same", decide("stall", now = 100_000L, lastSame = 40_000L))
        // mai gli altri passi della scala, qualunque sia il caso
        val forbidden = setOf("alt", "server", "other", "lighter", "vlc", "soft", "cushion")
        for (kind in listOf("stall", "freeze", "error")) for (err in listOf("x", "immagine ferma", "immagine a scatti", "video nero", FixLadder.SLOW_START))
            for (dead in 0..6) for (last in listOf(0L, 999_000L)) for (dec in listOf(false, true))
                assertFalse(decide(kind, err, dec, lastSame = last, dead = dead) in forbidden)
    }

    /** un canale che non riparte più non resta a girare per sempre: alla quarta attesa di fila (circa 2 minuti) la scala di sempre */
    @Test fun rotellinaSenzaFineTornaAllaScala() {
        assertEquals(4, Plain.STALL_ROUNDS_MAX)
        assertEquals("same", decide("stall", rounds = 1))
        assertEquals("same", decide("stall", rounds = 3))
        assertEquals("wait", decide("stall", now = 100_000L, lastSame = 70_000L, rounds = 3))
        assertEquals("ladder", decide("stall", rounds = 4))
        assertEquals("anche se si potrebbe riaprire: basta", "ladder", decide("stall", now = 100_000L, lastSame = 70_000L, rounds = 4))
        assertEquals("ladder", decide("stall", rounds = 9))
        // il conto vale solo per la rotellina: errori e immagine ferma hanno i loro limiti
        assertEquals("reconnect", decide("error", rounds = 9))
        assertEquals("reload", decide("freeze", "immagine ferma", rounds = 9))
        assertEquals("report", decide("freeze", "immagine a scatti", rounds = 9))
    }

    @Test fun connessioneCadutaStessoIndirizzoSubitoPoiPause() {
        assertEquals("reconnect", decide("error", "io_network_connection_failed"))
        assertEquals("anche una risposta 404 a visione partita: stesso indirizzo, non l'altro formato", "reconnect", decide("error", "io_bad_http_status · HTTP 404"))
        assertEquals(0L, Plain.deadDelayMs(0))
        assertEquals(1_500L, Plain.deadDelayMs(1)); assertEquals(3_000L, Plain.deadDelayMs(2)); assertEquals(6_000L, Plain.deadDelayMs(4))
        assertEquals("mai oltre 6 s", 6_000L, Plain.deadDelayMs(50)); assertEquals(0L, Plain.deadDelayMs(-3))
        // flusso chiuso dal server: il primo ricollegamento subito (prima 1,5 s), poi come sempre
        assertEquals(0L, Plain.endedDelayMs(1)); assertEquals(1_500L, Plain.endedDelayMs(2)); assertEquals(6_000L, Plain.endedDelayMs(5))
        // al massimo 5 riaperture di fila, poi la scala di sempre
        assertEquals("reconnect", decide("error", dead = Plain.DEAD_MAX - 1))
        assertEquals("ladder", decide("error", dead = Plain.DEAD_MAX))
    }

    @Test fun decoderEVideoNeroAllaScalaDiSempre() {
        assertEquals("ladder", decide("error", "decoding_failed", decoder = true))
        assertEquals("ladder", decide("freeze", "immagine ferma", decoder = true))
        assertEquals("nessuna immagine mai mostrata: non è la rete", "ladder", decide("freeze", "video nero"))
    }

    @Test fun immagineFermaDueRicaricheInDieciMinuti() {
        val now = 2_000_000L
        assertEquals("reload", decide("freeze", "immagine ferma", now = now))
        assertEquals("reload", decide("freeze", "immagine ferma", now = now, freezes = listOf(now - 60_000L)))
        assertEquals("due già fatte: si aspetta, niente altro formato né server", "wait", decide("freeze", "immagine ferma", now = now, freezes = listOf(now - 120_000L, now - 60_000L)))
        assertEquals("quelle di oltre 10 minuti fa non contano", "reload", decide("freeze", "immagine ferma", now = now, freezes = listOf(now - 700_000L, now - 60_000L)))
        assertEquals(2, Plain.FREEZE_MAX); assertEquals(600_000L, Plain.FREEZE_WINDOW_MS)
    }

    @Test fun immagineAScattiSoloSegnalata() {
        assertEquals("report", decide("freeze", "immagine a scatti"))
        assertEquals("report", decide("freeze", "immagine a scatti", freezes = listOf(999_000L, 999_500L)))
    }

    @Test fun scortaDopoUnBlocco() {
        assertEquals(4_000, Plain.REBUFFER_MS)
        assertEquals("diretta con la modalità pulita: 4 s", 4_000, Plain.rebufferMs(true, true, 8_000, 40_000))
        assertEquals("spenta: come prima", 8_000, Plain.rebufferMs(false, true, 8_000, 40_000))
        assertEquals("film: come prima", 6_000, Plain.rebufferMs(true, false, 6_000, 50_000))
        assertEquals("mai più della scorta massima", 3_000, Plain.rebufferMs(true, true, 8_000, 3_000))
        // la scorta prima di partire non cambia: resta quella di «Come MirkoTeam»
        assertEquals(8_000, Players.mtBuf(true, Line.NORMAL).start)
    }

    @Test fun tentativiAzzeratiSoloDopo45SecondiBuoni() {
        assertTrue("di serie: a ogni «pronto», come nella 3.6.4", Plain.readyResetsGiveUp(on = false, live = true))
        assertTrue("film: come sempre", Plain.readyResetsGiveUp(on = true, live = false))
        assertFalse(Plain.readyResetsGiveUp(on = true, live = true))
        var sec = 0
        repeat(44) { sec = Plain.goodTick(sec, playing = true) }
        assertEquals(44, sec)
        sec = Plain.goodTick(sec, playing = false)
        assertEquals("un blocco e si ricomincia a contare", 0, sec)
        repeat(45) { sec = Plain.goodTick(sec, playing = true) }
        assertEquals(Plain.GOOD_SEC, sec)
        // oltre i 45 il conto si ferma un passo più in là: l'azzeramento scatta una volta sola
        repeat(100) { sec = Plain.goodTick(sec, playing = true) }
        assertEquals(Plain.GOOD_SEC + 1, sec)
    }

    @Test fun rigaInAttesaAlMassimoUnaAlMinuto() {
        assertTrue(Plain.noteAllowed(5_000L, 0L))
        assertFalse(Plain.noteAllowed(65_000L, 6_000L))
        assertTrue(Plain.noteAllowed(66_000L, 6_000L))
        // mai «risolto» finto: le righe dicono che cosa si è fatto davvero
        for (a in listOf(Plain.WAIT_ACTION, Plain.REPORT_ACTION, Plain.SAME_ACTION, Plain.RELOAD_ACTION)) assertFalse(a.contains("risolto"))
    }
}
