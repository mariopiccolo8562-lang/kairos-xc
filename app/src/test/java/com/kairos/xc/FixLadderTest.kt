package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Scala dei rimedi (6 dicembre 2026): sotto un blocco dell'operatore il server di riserva arriva al primo o al secondo posto */
class FixLadderTest {
    private fun live(problem: String, err: String = "x", longStall: Boolean = false, simple: Boolean = false, device: String = "N",
                     netErr: Boolean = false, connect: Boolean = false, started: Boolean = false) =
        FixLadder.ladder(true, simple, problem, err, longStall, device, netErr, connect, started)

    private fun serverPos(l: List<String>) = l.indexOf("server")

    @Test fun codiciDiRete() {
        assertTrue(FixLadder.netCode(2001)); assertTrue(FixLadder.netCode(2002)); assertTrue(FixLadder.netCode(2000)); assertTrue(FixLadder.netCode(2007))
        assertFalse("il server ha risposto (HTTP)", FixLadder.netCode(2004)); assertFalse("non trovato", FixLadder.netCode(2005))
        assertFalse("decoder", FixLadder.netCode(4001)); assertFalse(FixLadder.netCode(1000))
        assertTrue(FixLadder.connectCode(2001)); assertTrue(FixLadder.connectCode(2002)); assertTrue(FixLadder.connectCode(2007))
        assertFalse("connessione caduta a metà: non è un rifiuto", FixLadder.connectCode(2000))
        assertTrue(FixLadder.netName("io_network_connection_failed")); assertTrue(FixLadder.netName("dns · nome non risolto"))
        assertFalse(FixLadder.netName("io_bad_http_status · HTTP 404")); assertFalse(FixLadder.netName("decoding_failed"))
    }

    @Test fun erroreDiReteServerSubito() {
        // connessione rifiutata o timeout: server di riserva al primo posto (prima: ricarica + 8 s di timeout, poi server)
        val l = live("error", "io_network_connection_timeout", netErr = true, connect = true)
        assertEquals(0, serverPos(l))
        assertEquals("ultimo passo: altra versione del canale", "other", l.last())
        // connessione caduta prima che il video sia mai partito: server per primo
        assertEquals(0, serverPos(live("error", netErr = true, connect = false, started = false)))
        // connessione caduta a metà visione dopo 10 s buoni: prima la ricarica, poi il server (secondo posto)
        assertEquals(1, serverPos(live("error", netErr = true, connect = false, started = true)))
    }

    @Test fun rispostaDelServerComePrima() {
        // HTTP 403/404/5xx: non è un blocco, la scala di prima (ricarica, server, formato, software, leggera)
        assertEquals(listOf("reload", "server", "alt", "soft", "lighter", "other"), live("error", "io_bad_http_status · HTTP 404"))
    }

    @Test fun avvioLentoComeNella3459() {
        // 3.5.2: prima l'altro formato, poi il server di riserva (nella 3.5.1 il server era il primo passo)
        assertEquals(listOf("alt", "server", "reload", "lighter", "other"), live("stall", FixLadder.SLOW_START, longStall = true))
        assertEquals(1, serverPos(live("stall", FixLadder.SLOW_START, longStall = true)))
        // rotellina a visione partita: la linea, non il blocco: come prima
        assertEquals(listOf("alt", "lighter", "reload", "server", "other"), live("stall", "rotellina per oltre 10 s", longStall = true))
        assertEquals(listOf("lighter", "alt", "cushion"), live("stall", "3 blocchi in 90 s"))
    }

    @Test fun modalitaSempliceServerEntroIlSecondoPosto() {
        // prima: same, same, same, alt, server (5º posto, oltre un minuto di schermo nero)
        assertEquals(0, serverPos(live("error", simple = true, netErr = true, connect = true)))
        assertEquals(1, serverPos(live("error", simple = true, netErr = true, connect = false)))
        // 3.5.2: avvio lento in modalità semplice come nella 3.4.59, il server in fondo
        assertEquals(listOf("same", "same", "alt", "lighter", "server", "other"), live("stall", FixLadder.SLOW_START, longStall = true, simple = true))
        // risposta del server in modalità semplice: come prima, lo stesso indirizzo tre volte
        assertEquals(listOf("same", "same", "same", "alt", "server", "soft", "lighter", "other"), live("error", simple = true))
        assertEquals(listOf("same", "same", "alt", "lighter", "server", "other"), live("stall", "rotellina", longStall = true, simple = true))
        assertEquals("blocchi brevi in modalità semplice: niente", emptyList<String>(), live("stall", "3 blocchi", simple = true))
    }

    @Test fun immagineFermaComePrima() {
        assertEquals(listOf("reload", "vlc", "server", "soft", "alt", "lighter", "other"), live("freeze", "video nero"))
        assertEquals(listOf("reload", "lighter", "vlc", "alt", "soft", "other"), live("freeze", "immagine a scatti"))
        assertEquals(listOf("reload", "lighter", "vlc", "alt", "soft", "other"), live("freeze", "immagine ferma", device = "D"))
        assertEquals(listOf("reload", "vlc", "soft", "alt", "lighter", "other"), live("freeze", "immagine ferma"))
        // la modalità semplice non cambia l'immagine ferma
        assertEquals(live("freeze", "video nero"), live("freeze", "video nero", simple = true))
    }

    /** dalla 4.1.38 con «altra copia dello stesso film» ([FilmFix]) */
    @Test fun filmEdEpisodi() {
        assertEquals(listOf("server", "reload", "copy", "soft"), FixLadder.ladder(false, false, "error", "x", false, "N", true, true, false))
        assertEquals(listOf("reload", "server", "copy", "soft"), FixLadder.ladder(false, false, "error", "x", false, "N", false, false, true))
        assertEquals(listOf("reload", "server", "copy", "reload"), FixLadder.ladder(false, false, "stall", "x", true, "N", false, false, true))
        assertEquals(listOf("cushion", "cushion"), FixLadder.ladder(false, false, "stall", "x", false, "N", false, false, true))
    }

    @Test fun passoServerEWiFiDebole() {
        // Wi-Fi debole: con un problema di banda niente cambio server (come prima)…
        assertFalse(FixLadder.serverAllowed("auto", 2, false, "wifi", -80, netErr = false))
        // …ma con un errore di rete pura sì: non è la banda, è la rete che non arriva al server
        assertTrue(FixLadder.serverAllowed("auto", 2, false, "wifi", -80, netErr = true))
        assertTrue(FixLadder.serverAllowed("rot", 2, false, "wifi", -60, netErr = false))
        assertFalse("un solo server", FixLadder.serverAllowed("auto", 1, false, "wifi", -60, netErr = true))
        assertFalse("modo main: il pannello non vuole cambi", FixLadder.serverAllowed("main", 3, false, "eth", 0, netErr = true))
        assertFalse("errore del decoder", FixLadder.serverAllowed("auto", 2, true, "eth", 0, netErr = true))
        assertFalse("rete assente", FixLadder.serverAllowed("auto", 2, false, "none", 0, netErr = true))
    }

    @Test fun avvioLentoNonSegnaGiuIlServer() {
        assertFalse("un canale lento non segna giù il server principale", FixLadder.serverMarksBad(FixLadder.SLOW_START))
        assertTrue(FixLadder.serverMarksBad("io_network_connection_failed"))
        assertTrue(FixLadder.serverMarksBad("video nero"))
    }

    @Test fun avvioLentoColWiFiDeboleNienteCambioServer() {
        // 3.5.2, come nella 3.4.59: l'avvio lento non è un errore di rete, il Wi-Fi debole ferma il cambio server
        assertFalse(FixLadder.serverAllowed("auto", 2, false, "wifi", -80, netErr = false))
    }

    @Test fun vlcSempreComeUltimoRimedio() {
        // 6 dicembre 2026, sera: VLC sempre come ultimo rimedio, come nella 3.4.59 (i FHD non partivano)
        assertTrue(FixLadder.vlcAllowed(netErr = true))
        assertTrue(FixLadder.vlcAllowed(netErr = false))
    }

    /** 4.1.29: nelle righe per il pannello non va il nome del server che non si trova (il pannello sa già qual è il DNS del cliente) */
    @Test fun ilNomeDelServerNonVaNeiRegistri() {
        val pa = java.io.File("src/main/java/com/kairos/xc/PlayerActivity.kt").readText()
        assertTrue(pa.contains("name = \"dns · nome non risolto\" //")); assertTrue(pa.contains("event(\"dns\", \"nome non risolto\", \"applicato\", \"dns\")"))
    }
}
