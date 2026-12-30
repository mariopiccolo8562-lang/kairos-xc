package com.kairos.xc

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/** 4.1.31: l'operatore risponde con un indirizzo vero, ma suo. Si riconosce solo dopo un'apertura fallita, si aggira da soli e lo si dice al pannello */
class IndirizzoFintoTest {
    private var now = 1_000_000L
    private val sys = SmartDns.system; private val sure = SmartDns.sure; private val shut = SmartDns.shut; private val proof = SmartDns.onProof; private val clk = SmartDns.clock
    private fun ip(s: String) = InetAddress.getByAddress(s.split('.').map { it.toInt().toByte() }.toByteArray())
    private val operatore = HashMap<String, List<String>?>() // null = non lo trova
    private val veri = HashMap<String, List<String>?>()      // null = il DNS cifrato non risponde
    private var domande = 0
    private val prove = ArrayList<String>()

    @Before fun su() {
        SmartDns.clear(); operatore.clear(); veri.clear(); domande = 0; prove.clear(); now = 1_000_000L
        SmartDns.clock = { now }; SmartDns.shut = { false }
        SmartDns.system = { h -> (operatore[h] ?: throw UnknownHostException(h)).map(::ip) }
        SmartDns.sure = { h -> domande++; veri[h]?.map(::ip) }
        SmartDns.onProof = { h, how -> prove.add("$h: $how") }
        operatore["tv.esempio"] = listOf("198.51.100.1"); veri["tv.esempio"] = listOf("203.0.113.10", "203.0.113.11")
        operatore["ok.esempio"] = listOf("203.0.113.20"); veri["ok.esempio"] = listOf("203.0.113.21", "203.0.113.20")
    }
    @After fun giu() { SmartDns.system = sys; SmartDns.sure = sure; SmartDns.shut = shut; SmartDns.onProof = proof; SmartDns.clock = clk; SmartDns.clear() }

    @Test fun finchéTuttoVaNessunaDomandaInPiù() {
        assertFalse(SmartDns.needsDoh("tv.esempio")); assertFalse(SmartDns.needsDoh("ok.esempio")); assertEquals(0, domande)
    }

    @Test fun indirizzoDiverso_siPassaDalDnsCifrato() {
        assertTrue(SmartDns.suspect("TV.esempio.")); assertTrue("subito, senza aspettare i 5 minuti di memoria", SmartDns.needsDoh("tv.esempio"))
        assertTrue(SmartDns.faked("tv.esempio")); assertFalse("già all'indirizzo vero: il guasto è un altro", SmartDns.suspect("tv.esempio"))
        now += SmartDns.KEEP_MS + 1; assertTrue("l'operatore dà ancora quello finto", SmartDns.needsDoh("tv.esempio"))
        operatore["tv.esempio"] = listOf("203.0.113.10"); now += SmartDns.KEEP_MS + 1
        assertFalse("il blocco è finito: si torna alla strada di sempre", SmartDns.needsDoh("tv.esempio"))
        operatore["tv.esempio"] = listOf("198.51.100.1"); now += SmartDns.FAKE_MS
        assertFalse("dopo 6 ore un'altra occasione", SmartDns.needsDoh("tv.esempio"))
    }

    @Test fun stessoIndirizzo_oNonSiSa_nonCambiaNiente() {
        assertFalse("uno in comune: è lo stesso server", SmartDns.suspect("ok.esempio")); assertFalse(SmartDns.needsDoh("ok.esempio"))
        veri["muto.esempio"] = null; operatore["muto.esempio"] = listOf("198.51.100.2")
        assertFalse("il DNS cifrato non risponde", SmartDns.suspect("muto.esempio")); val n = domande
        assertFalse(SmartDns.suspect("muto.esempio")); assertEquals("non si richiede subito", n, domande)
        now += SmartDns.AGAIN_MS + 1; SmartDns.suspect("muto.esempio"); assertEquals(n + 1, domande)
        veri["casa.esempio"] = listOf("192.168.1.9"); operatore["casa.esempio"] = listOf("198.51.100.3")
        assertFalse("il DNS cifrato manda alla rete di casa: non è un indirizzo vero", SmartDns.suspect("casa.esempio"))
        assertFalse(SmartDns.suspect("203.0.113.5")); assertFalse(SmartDns.suspect(null)); assertFalse(SmartDns.suspect("localhost"))
        SmartDns.shut = { true }; assertFalse("VPN sempre attiva non ancora su: niente domande fuori", SmartDns.suspect("tv.esempio"))
    }

    @Test fun sbagliato_siTornaComePrima() {
        assertTrue(SmartDns.suspect("tv.esempio")); SmartDns.wrong("tv.esempio")
        assertFalse(SmartDns.needsDoh("tv.esempio")); assertFalse("per mezz'ora non si richiede", SmartDns.suspect("tv.esempio"))
        now += SmartDns.ASK_EVERY_MS + 1; assertTrue(SmartDns.suspect("tv.esempio"))
    }

    @Test fun qualiRispostePossonoEssereDellOperatore() {
        assertTrue(SmartDns.odd(200, "text/html; charset=utf-8")); assertTrue(SmartDns.odd(404, "Text/HTML")); assertTrue(SmartDns.odd(403, "text/html"))
        for (c in listOf(401, 429, 456, 458, 500, 502, 503, 301, 302)) assertFalse("$c", SmartDns.odd(c, "text/html"))
        assertFalse(SmartDns.odd(200, "video/mp2t")); assertFalse(SmartDns.odd(403, "application/json")); assertFalse(SmartDns.odd(404, null))
        assertEquals(IspWhy.TIMEOUT, SmartDns.netWhy(IOException(SocketTimeoutException("x")))); assertEquals(IspWhy.REFUSED, SmartDns.netWhy(ConnectException("Connection refused")))
        assertEquals("certificato di un altro", SmartDns.netWhy(javax.net.ssl.SSLHandshakeException("x"))); assertNull(SmartDns.netWhy(IOException("boh"))); assertNull(SmartDns.netWhy(UnknownHostException("x")))
        assertTrue(SmartDns.redirectLost("tv.esempio", IOException(UnknownHostException("Unable to resolve host \"altro.esempio\""))))
        assertFalse(SmartDns.redirectLost("tv.esempio", UnknownHostException("tv.esempio"))); assertFalse(SmartDns.redirectLost("tv.esempio", UnknownHostException()))
        assertTrue(SmartDns.redirectLost("tv.esempio", ConnectException("Failed to connect to /127.0.0.1:80"))); assertFalse(SmartDns.redirectLost("tv.esempio", ConnectException("Failed to connect to /203.0.113.10:80")))
    }

    /* ---- il video ---- */
    private class No(val code: Int, val type: String?) : IOException("HTTP $code")
    private inner class W(val esito: () -> String?) : TwoWays.Way { // esito: tipo della risposta, o lancia
        var aperte = 0; var chiuse = 0; private var t: String? = null
        override fun open(): Long { aperte++; t = esito(); return 7L }
        override fun type() = t
        override fun close() { chiuse++ }
    }
    private fun ts() = W { "video/mp2t" }
    private fun ko(e: () -> Exception) = W { throw e() }
    private fun apri(n: W, d: W, host: String = "tv.esempio") = TwoWays(host) { e -> (e as? No)?.let { it.code to it.type } }.open(n) { d }

    @Test fun video_ilServerTace_siAprireAllIndirizzoVero() {
        val n = ko { SocketTimeoutException("connect") }; val d = ts()
        assertEquals(7L, apri(n, d)); assertEquals(listOf(1, 1, 1), listOf(n.aperte, n.chiuse, d.aperte)); assertEquals(listOf("tv.esempio: timeout"), prove)
        apri(n, d); assertEquals("dalla seconda volta si va diritti", 1, n.aperte); assertEquals("una prova sola", 1, prove.size)
    }
    @Test fun video_paginaAlPostoDelCanale() {
        val d = ts(); apri(W { "text/html" }, d); assertEquals(1, d.aperte); assertEquals(listOf("tv.esempio: " + SmartDns.PAGE), prove)
        SmartDns.clear(); prove.clear(); val d2 = ts(); apri(ko { No(404, "text/html") }, d2); assertEquals(1, d2.aperte); assertEquals(1, prove.size)
    }
    @Test fun video_ilServerVeroRisponde_nonSiTocca() {
        for (e in listOf(No(403, "application/json"), No(458, "text/html"), No(502, "text/html"), No(404, null))) {
            val d = ts(); try { apri(ko { e }, d); fail() } catch (x: IOException) { assertSame(e, x) }; assertEquals("${e.code}", 0, d.aperte)
        }
        val d = ts(); try { apri(ko { SocketTimeoutException("x") }, d, "ok.esempio"); fail() } catch (_: SocketTimeoutException) {}; assertEquals("stesso indirizzo", 0, d.aperte)
        assertEquals("la pagina c'è anche con l'indirizzo giusto", 7L, apri(W { "text/html" }, d, "ok.esempio")); assertEquals(0, d.aperte); assertTrue(prove.isEmpty())
    }
    @Test fun video_nemmenoLàVa_restaLErroreDiPrima() {
        val e = SocketTimeoutException("prima"); val d = ko { ConnectException("refused") }
        try { apri(ko { e }, d); fail() } catch (x: IOException) { assertSame(e, x) }
        assertFalse(SmartDns.needsDoh("tv.esempio")); assertTrue(prove.isEmpty()); assertFalse(SmartDns.walled("tv.esempio"))
        SmartDns.clear(); try { apri(ko { No(200 + 204, "text/html") }, d); fail() } catch (_: No) {}
        assertTrue("pagina di là e nessuno di qua: blocca nome e indirizzo", SmartDns.walled("tv.esempio"))
    }
    @Test fun video_ilServerVeroDiceNo_valeLaSuaRisposta() {
        val no = No(458, "text/html"); try { apri(ko { SocketTimeoutException("x") }, ko { no }); fail() } catch (x: IOException) { assertSame(no, x) }
        assertTrue("è lui: si continua da lì", SmartDns.needsDoh("tv.esempio"))
    }
    @Test fun video_paginaAncheLà_èIlServerCheRispondeCosì() {
        val n = W { "text/html" }; val d = W { "text/html" }; assertEquals(7L, apri(n, d)); assertEquals(2, n.aperte); assertEquals(1, d.chiuse)
        assertFalse(SmartDns.needsDoh("tv.esempio")); assertTrue(prove.isEmpty())
    }
    @Test fun video_rimandoAUnNomeBloccato() {
        val d = ts(); apri(ko { IOException(UnknownHostException("Unable to resolve host \"nodo.esempio\"")) }, d, "ok.esempio")
        assertEquals(1, d.aperte); assertEquals(listOf("ok.esempio: " + IspWhy.DNS), prove); assertFalse("il primo server è a posto", SmartDns.faked("ok.esempio"))
    }
    @Test fun video_canaleLasciato_nonSiRiapreNiente() {
        val d = ts(); try { apri(ko { java.io.InterruptedIOException("interrupted") }, d); fail() } catch (_: IOException) {}
        assertEquals(0, d.aperte); assertEquals(0, domande)
    }
    @Test fun video_quelloVeroMuore_siTornaIndietro() {
        apri(ko { SocketTimeoutException("x") }, ts()); try { apri(ts(), ko { ConnectException("refused") }); fail() } catch (_: ConnectException) {}
        val n = ts(); apri(n, ts()); assertEquals(1, n.aperte)
    }

    /* ---- liste, guida, schede ---- */
    private fun via(u: String = "http://tv.esempio:8080/lista", mie: Boolean = true) = TrueWay(URL(u)) { mie }
    @Test fun lista_nonArriva_siRifàUnaVoltaSola() {
        val w = via(); assertTrue(w.failed(SocketTimeoutException("x"), false)); assertFalse("arrivata", w.answered(200, "text/html", true) { fail(); true })
        assertEquals(listOf("tv.esempio: timeout"), prove)
        SmartDns.clear(); prove.clear(); val z = via(); assertTrue(z.failed(SocketTimeoutException("x"), false)); assertFalse(z.failed(ConnectException("refused"), true)); assertFalse(SmartDns.needsDoh("tv.esempio")); assertTrue(prove.isEmpty())
    }
    @Test fun lista_paginaDellOperatore() {
        val w = via(); assertTrue(w.answered(200, "text/html", false) { true }); assertFalse(w.answered(200, "application/json", true) { fail(); true }); assertEquals(listOf("tv.esempio: " + SmartDns.PAGE), prove)
        SmartDns.clear(); prove.clear() // la lista vera è scritta «text/html» anche lei: si guarda dentro e si richiede
        val z = via(); assertTrue(z.answered(200, "text/html", false) { true }); assertTrue(z.answered(200, "text/html", true) { false }); assertFalse(z.answered(200, "text/html", true) { fail(); true }); assertEquals(1, prove.size); assertTrue(SmartDns.needsDoh("tv.esempio"))
    }
    @Test fun lista_buona_anche_se_dice_html() {
        assertFalse("indirizzo giusto: non si legge niente", via("http://ok.esempio/l").answered(200, "text/html", false) { fail(); true })
        val w = via(); assertTrue(w.answered(200, "text/html", false) { false }); assertFalse("era una lista vera: si torna alla strada di sempre", SmartDns.needsDoh("tv.esempio"))
        assertFalse(w.answered(200, "text/html", false) { fail(); true }); assertTrue(prove.isEmpty())
    }
    @Test fun lista_rimandi() {
        val w = via(); assertFalse("302 non è una pagina", w.answered(302, "text/html", false) { fail(); true })
        w.target = URL("http://avviso.esempio/"); w.hops = 1; operatore["avviso.esempio"] = listOf("198.51.100.1"); veri["avviso.esempio"] = listOf("198.51.100.1")
        assertTrue(w.answered(200, "text/html", false) { true }); assertEquals("si riparte dall'inizio", "tv.esempio", w.target.host); assertEquals(0, w.hops)
    }
    @Test fun lista_diUnAltroServer_nessunaNotizia() { val w = via(mie = false); assertTrue(w.failed(SocketTimeoutException("x"), false)); assertFalse(w.answered(200, null, true) { true }); assertTrue(prove.isEmpty()) }
    @Test fun lista_quelloVeroMuore() { SmartDns.mark("tv.esempio"); val w = via(); assertTrue(w.failed(ConnectException("refused"), true)); assertFalse(SmartDns.needsDoh("tv.esempio")); assertFalse(w.failed(ConnectException("refused"), false)) }

    @Test fun comeCominciaUnaPagina() {
        for (t in listOf("<!DOCTYPE html><html>", " \n<html lang=it>", "\u00EF\u00BB\u00BF<!doctype HTML>", "<!-- x --><html>")) assertTrue(t, Http.looksWeb(t))
        for (t in listOf("#EXTM3U\n", "{\"user_info\":1}", "[]", "<?xml version=\"1.0\"?><tv>", "<tv>", "")) assertFalse(t, Http.looksWeb(t))
    }

    /* ---- il controllo dell'operatore ---- */
    private fun strada(host: String, risponde: Set<String?>): String? = IspProbe.road("http://$host:8080") { _, a -> if (a?.hostAddress in risponde) IspWhy.OK else IspWhy.TIMEOUT }
    @Test fun controllo_bussaDaDovePassaIlCanale() {
        assertNull("si raggiunge", strada("ok.esempio", setOf(null)))
        assertEquals("nessuna strada: è bloccato", IspWhy.TIMEOUT, strada("tv.esempio", emptySet())); assertFalse(SmartDns.faked("tv.esempio"))
        assertNull("dal DNS cifrato si arriva: non è un blocco totale", strada("tv.esempio", setOf("203.0.113.10"))); assertTrue("e la prossima apertura passa di lì", SmartDns.needsDoh("tv.esempio"))
        assertNull(strada("tv.esempio", setOf("203.0.113.10"))); assertEquals(IspWhy.TIMEOUT, strada("tv.esempio", emptySet()))
    }
    @Test fun controllo_pagina_eIndirizzoChiuso() {
        assertNull("risponde e nessuno ha visto pagine", strada("tv.esempio", setOf(null)))
        SmartDns.wall("tv.esempio"); assertEquals("una pagina di là, nessuno all'indirizzo vero", IspWhy.TIMEOUT, strada("tv.esempio", setOf(null)))
        assertNull(strada("tv.esempio", setOf(null, "203.0.113.10")))
    }
    @Test fun secondaProva_soloSeÈAncoraFinto() {
        val giu: (String) -> String = { IspWhy.TIMEOUT }; val su: (String) -> String = { IspWhy.OK }; val o = { listOf("http://tv.esempio:8080") }
        assertFalse("non è più da parte", IspProbe.stillFake("tv.esempio", SmartDns.PAGE, o, giu)); SmartDns.mark("tv.esempio")
        assertTrue("una pagina è una pagina", IspProbe.stillFake("tv.esempio", SmartDns.PAGE, o, su))
        assertTrue("nessuno all'indirizzo dell'operatore, ancora", IspProbe.stillFake("tv.esempio", IspWhy.TIMEOUT, o, giu))
        assertFalse("era un nodo fermo per un momento: niente falsi allarmi", IspProbe.stillFake("tv.esempio", IspWhy.TIMEOUT, o, su))
        assertFalse("non si sa a quale porta bussare", IspProbe.stillFake("tv.esempio", IspWhy.TIMEOUT, { emptyList() }, giu))
        operatore["tv.esempio"] = listOf("203.0.113.10"); assertFalse("l'operatore è tornato a dire il vero", IspProbe.stillFake("tv.esempio", SmartDns.PAGE, o, giu))
        assertTrue("nome che l'operatore non trova", IspProbe.stillFake("ok.esempio", IspWhy.DNS, o, su))
    }

    /** VLC non dice perché un canale non parte: si guarda con una domanda piccola allo stesso server ([IspProbe.look]) */
    @Test fun vlc_siGuardaLoStessoServer() {
        val chieste = ArrayList<String>(); val u = "http://tv.esempio:8080/live/u/p/1.ts"; var t = 5_000_000L
        fun guarda(url: String = u, f: () -> Unit = {}) = IspProbe.look(url, t) { chieste.add(it); f() }
        assertFalse("il server risponde: la strada non cambia", guarda()); assertEquals("mai il canale: il posto sulla linea non si occupa", listOf("http://tv.esempio:8080/"), chieste)
        assertFalse("ogni due minuti al massimo", guarda { SmartDns.mark("tv.esempio") }); assertEquals(1, chieste.size)
        t += IspProbe.LOOK_EVERY_MS; assertTrue("l'operatore lo blocca: si riapre dall'altra strada", guarda { SmartDns.mark("tv.esempio") }); assertTrue(SmartDns.needsDoh("tv.esempio"))
        t += IspProbe.LOOK_EVERY_MS; assertFalse("anche un errore: resta com'è", guarda { throw IOException("x") })
        t += IspProbe.LOOK_EVERY_MS; assertTrue("all'indirizzo vero non c'è più nessuno: si torna a quello di sempre", guarda { SmartDns.wrong("tv.esempio") }); assertFalse(SmartDns.needsDoh("tv.esempio"))
        val n = chieste.size; assertFalse(guarda("rtsp://tv.esempio/1")); assertFalse(guarda("")); assertEquals(n, chieste.size)
    }

    /** chi vede bene non fa domande in più: le guide pubbliche di riserva non sono il server della linea */
    @Test fun guidaDiRiserva_nonFaPartireLaDomanda() {
        for (u in listOf("http://www.epgitalia.tv/gzip", "https://www.epgitalia.tv/gzip", "https://epgshare01.online/epgshare01/epg_ripper_IT1.xml.gz")) assertTrue(u, Riserva.e(u))
        for (u in listOf("http://tv.esempio:8080/xmltv.php?username=u&password=p", "http://tv.esempio/lista?x=http://www.epgitalia.tv/", "", "x")) assertFalse(u, Riserva.e(u))
    }
}
