package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.0.6: il canale che ha fatto piantare l'app resta «non disponibile» per 30 minuti su quella TV */
class UnavailTest {
    private val now = 50_000_000L

    @Test fun ricordato30Minuti() {
        assertTrue(Unavail.bad("c1", now - 60_000L, "c1", now))
        assertFalse("altro canale", Unavail.bad("c1", now - 60_000L, "c2", now))
        assertFalse("dopo 30 minuti si riprova", Unavail.bad("c1", now - 31 * 60_000L, "c1", now))
        assertFalse("niente segnato", Unavail.bad("", 0L, "", now))
    }

    @Test fun messaggioDopoLaRipartenza() {
        assertTrue(Unavail.pending(true, now - 10_000L, now))
        assertFalse("già mostrato", Unavail.pending(false, now - 10_000L, now))
        assertFalse("ripartenza vecchia", Unavail.pending(true, now - 4 * 60_000L, now))
    }

    /** 4.1.24: la prima volta il canale non si incolpa */
    @Test fun soloLaSecondaVoltaSulloStessoCanale() {
        assertFalse("prima volta in assoluto", Unavail.twice("", 0L, "c1", now))
        assertTrue("di nuovo dopo dieci minuti", Unavail.twice("c1", now - 10 * 60_000L, "c1", now))
        assertFalse("era un altro canale", Unavail.twice("c2", now - 10 * 60_000L, "c1", now))
        assertFalse("la volta prima era ieri", Unavail.twice("c1", now - 24 * 3_600_000L, "c1", now))
        assertFalse("orologio tornato indietro", Unavail.twice("c1", now + 60_000L, "c1", now)); assertFalse("Area riservata: niente chiave", Unavail.twice("", now - 1_000L, "", now))
        assertTrue(Unavail.TWICE_MS > Unavail.KEEP_MS); assertFalse("la riga non chiede OK", Unavail.RESTARTED.contains("OK"))
    }

    @Test fun testoChiaro() {
        assertTrue(Unavail.MSG.contains("non disponibile") && Unavail.MSG.contains("Prova un altro canale"))
    }

    /** 4.1.25: la schermata «CANALE NON DISPONIBILE» c'è solo in diretta e solo per i messaggi che dicono che il canale non va */
    @Test fun schermataSoloPerIlCanaleCheNonVa() {
        for (t in listOf(Unavail.MSG, Unavail.MSG + "\n(OK per riprovare)", GiveUp.FINAL_LIVE))
            { assertTrue(t, Unavail.screen(true, t)); assertFalse("film e serie: resta il testo", Unavail.screen(false, t)) }
        for (t in listOf(GiveUp.FINAL_VOD, "Connessione assente.\nLa visione riprende da sola appena torna la rete.", "Indirizzo del canale non valido.", VpnGate.BLOCKED_MSG, NetPolicy.CLEAR_MSG, Film.text(40), "Canale non più disponibile: scegline un altro.", ""))
            assertFalse(t, Unavail.screen(true, t))
    }

    /** 4.1.27: finché l'app riprova da sola resta il riquadro di testo della 4.1.24; la schermata rossa solo quando si è fermata */
    @Test fun mentreRiprovaDaSoloNienteSchermataRossa() {
        assertFalse(Unavail.screen(true, "Il canale non risponde in questo momento.\nRiprovo da solo tra poco, oppure scegli un altro canale."))
        assertFalse(Unavail.screen(true, "Canale non disponibile in questo momento.\nRiprovo da solo tra poco.")); assertFalse("la riga piccola", Unavail.screen(true, Vero.NOTE))
        for (t in listOf(Unavail.MSG, GiveUp.FINAL_LIVE)) assertFalse("un messaggio finale non promette di riprovare", t.contains(Unavail.RETRYING, ignoreCase = true))
    }

    @Test fun consiglioInPiccoloSenzaRipetereIlTitolo() {
        assertEquals(listOf("Prova un altro canale.", "(OK per riprovare)"), Unavail.hint(Unavail.MSG + "\n(OK per riprovare)"))
        assertEquals(listOf("Scegli un altro canale, oppure premi OK per riprovare."), Unavail.hint(GiveUp.FINAL_LIVE))
        assertEquals(listOf("Scegline un altro."), Unavail.hint("Canale non più disponibile: scegline un altro."))
        assertEquals(emptyList<String>(), Unavail.hint("Canale non disponibile")); assertEquals(emptyList<String>(), Unavail.hint(""))
        assertEquals("mai più di tre righe", 3, Unavail.hint("a\nb\nc\nd\ne").size)
        assertEquals("CANALE NON DISPONIBILE", UnavailView.TITLE)
    }
}
