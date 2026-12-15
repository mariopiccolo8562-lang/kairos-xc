package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** «ROTAX DNS» e lista dalla riserva (23 novembre 2026). Indirizzi inventati. */
class RotaxTest {
    @Test fun statoDelPulsante() {
        assertEquals("x", RotBadge.state("auto", 1, true)) // senza riserva: niente pulsante
        assertEquals("on", RotBadge.state("rot", 2, true))
        assertEquals("on", RotBadge.state("auto", 3, true)) // principale in uso: verde
        assertEquals("warn", RotBadge.state("auto", 2, false)) // principale giù: in uso la riserva
        assertEquals("on", RotBadge.state("main", 2, true))
        assertEquals("warn", RotBadge.state("alt", 2, false)) // fissato sulla riserva: giallo
        assertEquals("I DNS sono gestiti dal fornitore", RotBadge.text("on", "rot", 2))
        assertFalse(RotBadge.text("warn", "auto", 3).contains("riserva"))
        assertFalse(RotBadge.text("warn", "auto", 2).contains("server.esempio"))
        assertEquals(0xFF2EE59D.toInt(), RotBadge.color("on"))
    }

    @Test fun rispostaVeraDelServer() {
        assertTrue(PortalReach.answers(200, " {\"user_info\":{\"auth\":1}}"))
        assertTrue(PortalReach.answers(200, "{\"user_info\":{\"auth\":0}}")) // linea scaduta: risponde, il server non si cambia
        assertFalse(PortalReach.answers(200, "<html>pagina del gestore</html>"))
        assertFalse(PortalReach.answers(503, "{}"))
    }

    @Test fun ordineDelleRiserve() {
        val c = listOf("http://server.esempio:8080", "http://nuovo.server.tv:8080", "http://altro.server.test:8080")
        assertEquals(listOf("http://nuovo.server.tv:8080", "http://altro.server.test:8080"), PortalReach.others("auto", c, c[0], "KXRT-0001"))
        val rot = PortalReach.others("rot", c, c[1], "KXRT-0001")
        assertEquals(2, rot.size)
        assertFalse(rot.contains(c[1]))
    }

    @Test fun rotaxFissoEPonte() {
        // 24 novembre 2026: ROTAX DNS sempre in vista; con il Ponte segue lo stato del Ponte
        assertEquals("on", RotBadge.fixed("", 1, "auto", true, false)) // senza riserva: c'è lo stesso, verde
        assertEquals("warn", RotBadge.fixed("", 1, "auto", true, true)) // senza riserva e server giù: giallo
        assertEquals("on", RotBadge.fixed("ok", 1, "auto", true, false)) // Ponte che va: verde
        assertEquals("warn", RotBadge.fixed("warn", 1, "auto", true, false)) // Ponte su una riserva: giallo
        assertEquals("warn", RotBadge.fixed("", 2, "auto", false, true)) // con le riserve: come prima
        assertEquals(null, RotBadge.fixed("", 0, "auto", false, false)) // nessuna lista: niente pulsante
        assertFalse(RotBadge.ponteText("warn").contains("http"))
        assertFalse(RotBadge.ponteText("on").contains("."))
    }

    @Test fun vietatoFaCambiareDns() {
        // 16 dicembre 2026: «vietato» (403) all'accesso = il server non fa entrare questa casa: conta come «non risponde»
        assertFalse(PortalReach.answers(403, "{}"))
        assertFalse(PortalReach.answers(451, "<html>bloccato</html>"))
        assertTrue(403 in DENIED && 401 in DENIED && 451 in DENIED)
        assertFalse(404 in DENIED) // canale che non esiste: non cambia DNS
    }

    @Test fun controlloAllAperturaOgni10Minuti() {
        val a = Playlist("pl-a", "A", "xtream", "", "http://server.esempio:8080", "u", "p", "")
        val b = Playlist("pl-b", "B", "xtream", "", "http://nuovo.server.tv:8080", "u", "p", "")
        var asked = 0
        val t0 = 1_000_000_000L
        assertTrue(PortalReach.onOpen(listOf(a, b), t0, { asked++; it.id == "pl-b" }, { true }))
        assertEquals(2, asked)
        assertFalse(PortalReach.onOpen(listOf(a, b), t0 + 5 * 60_000L, { asked++; true }, { true })) // prima di 10 minuti: niente
        assertEquals(2, asked)
        PortalReach.onOpen(listOf(a), t0 + 11 * 60_000L, { asked++; false }, { true })
        assertEquals(3, asked)
        assertFalse(PortalReach.onOpen(listOf(Playlist("pl-c", "C", "xtream", "", "http://altro.server.test", "u", "p", "")), t0, { asked++; true }, { false }))
        assertEquals(3, asked) // senza DNS di riserva o non in automatico: mai
    }

    @Test fun rotaxVisibileNelBattito() {
        val a = Playlist("pl-a", "A", "xtream", "", "http://server.esempio:8080", "u", "p", "", mode = "auto")
        val b = Playlist("pl-b", "B", "xtream", "", "http://nuovo.server.tv:8080", "u", "p", "", mode = "rot")
        val m3u = Playlist("pl-m", "M", "m3u", "http://x.test/lista.m3u", "", "", "", "")
        val c = mapOf("pl-a" to listOf("http://server.esempio:8080", "http://nuovo.server.tv:8080"), "pl-b" to listOf("http://nuovo.server.tv:8080"))
        val h = mapOf("pl-a" to "http://nuovo.server.tv:8080", "pl-b" to "http://nuovo.server.tv:8080")
        val r = PortalReach.report(listOf(a, m3u, b), { c[it.id] ?: emptyList() }, { h[it.id] ?: "" })
        assertEquals("pl-a:1/2/auto;pl-b:0/1/rot", r) // pl-a sulla riserva, pl-b senza riserva; le M3U non contano
        assertFalse(r.contains("server") || r.contains("http"))
        assertTrue(r.length <= 60)
    }
}
