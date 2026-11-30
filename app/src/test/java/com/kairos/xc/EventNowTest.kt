package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** «Eventi ora» nella Home: quali eventi entrano nella riga, come sono scritti e ogni quanto si rileggono ([EventNow]). Dati finti. */
class EventNowTest {
    private val rome = TimeZone.getTimeZone("Europe/Rome")
    // lunedì 30 novembre 2026, 20:00 a Roma
    private val now = 1_796_065_200_000L
    private val min = 60_000L
    private val hour = 3_600_000L

    private fun match(id: String, start: Long, live: Boolean = false, clock: String = "", h: String = "Squadra A", a: String = "Squadra B", hs: String = "", sa: String = "") =
        SportEvent(id = id, sport = "calcio", league = "Campionato di prova", start = start, live = live, clock = clock, home = EventTeam(h, score = hs), away = EventTeam(a, score = sa))

    @Test
    fun oraDiProva() {
        // l'ora scritta sopra è davvero quella: se cambia, le prove sotto non hanno senso
        assertEquals("20:00", EventNow.time(now, now, rome))
    }

    @Test
    fun primaQuelliInCorsoPoiIProssimiAlPiuTre() {
        val all = listOf(
            match("dopo1", now + 1 * hour),
            match("live1", now - 50 * min, live = true),
            match("dopo2", now + 2 * hour),
            match("live2", now - 20 * min, live = true),
            match("dopo3", now + 3 * hour),
        )
        assertEquals(listOf("live1", "live2", "dopo1"), EventNow.pick(all, now).map { it.id })
        // l'ordine del pannello dentro i due gruppi non viene rimescolato
        assertEquals(listOf("live1", "live2", "dopo1", "dopo2", "dopo3"), EventNow.pick(all, now, 10).map { it.id })
    }

    @Test
    fun fuoriQuelliVecchiEQuelliTroppoLontani() {
        val all = listOf(
            match("finita", now - 3 * hour),                 // partita da tre ore e non più in corso
            match("in ritardo", now - 2 * hour),             // partita da due ore, il pannello non la dà in corso: resta
            match("domani", now + 20 * hour),
            match("fra tre giorni", now + 72 * hour),
            match("lunga", now - 5 * hour, live = true),     // in corso da cinque ore (tennis): resta
        )
        assertEquals(listOf("lunga", "in ritardo", "domani"), EventNow.pick(all, now, 10).map { it.id })
        assertTrue(EventNow.pick(emptyList(), now).isEmpty())
        assertTrue(EventNow.pick(listOf(match("fra tre giorni", now + 72 * hour)), now).isEmpty())
    }

    @Test
    fun inCorsoMinutoERisultatoInMezzoAiNomi() {
        val c = EventNow.chip(match("x", now - 70 * min, live = true, clock = "67'", h = "Inter", a = "Milan", hs = "2", sa = "1"), now, rome)
        assertTrue(c.live)
        assertEquals("67'", c.lead)
        assertEquals("Inter 2-1 Milan", c.text)
        assertEquals("In corso, 67', Inter 2-1 Milan", c.full)
        // senza minuto dal pannello: «LIVE»; senza risultato: solo i nomi
        val d = EventNow.chip(match("y", now - 5 * min, live = true, h = "Roma", a = "Lazio"), now, rome)
        assertEquals("LIVE", d.lead)
        assertEquals("Roma – Lazio", d.text)
        // una scritta lunga del pannello non allarga la riga
        assertEquals(14, EventNow.chip(match("z", now, live = true, clock = "3° quarto · 11:59 e altro"), now, rome).lead.length)
    }

    @Test
    fun tennisConISet() {
        val e = SportEvent(id = "t", sport = "tennis", league = "Torneo di prova", start = now - hour, live = true, clock = "2° set",
            home = EventTeam("Giocatore Uno", sets = listOf(6, 3)), away = EventTeam("Giocatore Due", sets = listOf(4, 2)))
        val c = EventNow.chip(e, now, rome)
        assertEquals("2° set", c.lead)
        assertEquals("Giocatore Uno – Giocatore Due  6-4 3-2", c.text)
    }

    @Test
    fun prossimiOrarioOggiEGiornoSeNonEOggi() {
        val oggi = EventNow.chip(match("o", now + 45 * min, h = "Juventus", a = "Roma"), now, rome)
        assertFalse(oggi.live)
        assertEquals("20:45", oggi.lead)
        assertEquals("Juventus – Roma", oggi.text)
        // domani alle 18:30: davanti c'è il giorno
        val domani = EventNow.chip(match("d", now + 22 * hour + 30 * min), now, rome)
        assertTrue(domani.lead, Regex("^mar\\.? 18:30$").matches(domani.lead))
        // a cavallo della mezzanotte: fra cinque ore è già domani
        assertTrue(Regex("^mar\\.? 01:00$").matches(EventNow.time(now + 5 * hour, now, rome)))
    }

    @Test
    fun gareSenzaSquadre() {
        val gp = SportEvent(id = "g", sport = "f1", league = "Formula 1", start = now + 2 * hour, live = false, gp = "GP di prova", session = "Gara")
        assertEquals("GP di prova · Gara", EventNow.chip(gp, now, rome).text)
        val solo = SportEvent(id = "s", sport = "ufc", league = "Lega di prova", start = now, live = true, title = "Serata di prova")
        assertEquals("Serata di prova", EventNow.chip(solo, now, rome).text)
        assertEquals("Lega di prova", EventNow.names(solo.copy(title = "")))
    }

    @Test
    fun ogniQuantoSiRilegge() {
        // con un evento in corso ogni 2 minuti, altrimenti ogni 5
        assertEquals(2 * min, EventNow.nextRefreshMs(anyLive = true, idleMs = 0))
        assertEquals(5 * min, EventNow.nextRefreshMs(anyLive = false, idleMs = 14 * min))
        // Home lasciata accesa: dopo 15 minuti senza tasti basta, anche con una partita in corso
        assertEquals(0L, EventNow.nextRefreshMs(anyLive = true, idleMs = 15 * min))
        assertEquals(0L, EventNow.nextRefreshMs(anyLive = false, idleMs = 3 * hour))
    }

    @Test
    fun datiVecchiNonSiMostrano() {
        assertTrue(EventNow.stale(0L, now))                 // mai letti
        assertFalse(EventNow.stale(now - 5 * min, now))
        assertFalse(EventNow.stale(now - 20 * min, now))
        assertTrue(EventNow.stale(now - 21 * min, now))     // un minuto fermo da più di 20 minuti sarebbe sbagliato
    }

    @Test
    fun laRigaSoloDoveCiSta() {
        // TV 960×540 dp: cerchio fino a 366, riga da 420 → ci sta
        assertTrue(EventNow.fits(366f, 420f))
        // telefono in orizzontale 800×360 dp: cerchio fino a 248, riga da 240 → no (resta l'icona EVENTI)
        assertFalse(EventNow.fits(248f, 240f))
        assertFalse(EventNow.fits(300f, 305f))
    }
}
