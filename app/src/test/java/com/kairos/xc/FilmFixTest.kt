package com.kairos.xc

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** 4.1.38 «Film e serie si riparano da soli» ([FilmFix]): tutto finto */
class FilmFixTest {
    private fun t(n: String, y: String = "", i: String = "") = FilmFix.T(n, y, i)

    @Test fun ilNoDelServerSiAspettaPoco() {
        assertEquals("linea ancora occupata: passa da sola", listOf(1_000L, 2_000L, 3_000L, 0L), (0..3).map { FilmFix.waitMs(403, it) })
        assertEquals("un «no» vero: una volta sola, poi un'altra copia", listOf(1_000L, 0L), (0..1).map { FilmFix.waitMs(453, it) })
        for (c in listOf(403, 405, 407, 451, 458, 503, 509)) assertTrue("$c", FilmFix.waitMs(c, 0) > 0)
        assertEquals("il file non c'è: aspettare non serve", 0L, FilmFix.waitMs(404, 0))
        assertEquals("non è una risposta del server", 0L, FilmFix.waitMs(0, 0))
    }

    @Test fun lOrdineDeiRimedi() {
        assertEquals("il server rifiuta: subito un'altra copia", listOf("copy", "server", "reload", "soft"), FilmFix.errorSteps(true, false, false, 0))
        assertEquals("il server non risponde: subito quello di riserva", listOf("server", "reload", "copy", "soft"), FilmFix.errorSteps(false, false, true, 0))
        assertEquals("la TV non legge il video: un'altra copia prima del server", listOf("reload", "copy", "server", "soft"), FilmFix.errorSteps(false, true, false, 0))
        assertEquals(listOf("reload", "server", "copy", "soft"), FilmFix.errorSteps(false, false, false, 0))
        assertEquals("lo dice il pannello", listOf("vlc", "copy", "reload"), FilmFix.errorSteps(true, false, false, 531))
        for (n in listOf(0L, 1L, 12345L, 1122L)) assertTrue("$n", FilmFix.stepsOk(n))
        for (n in listOf(6L, 10L, 111L, 987L)) assertFalse("$n", FilmFix.stepsOk(n))
        // le stesse, passando dalla scala del lettore
        assertEquals("copy", FixLadder.ladder(false, false, "error", "x", false, "B", false, false, false, refused = true).first())
        assertEquals("server", FixLadder.ladder(false, false, "error", "x", false, "B", true, true, false).first())
        assertTrue("copy" in FixLadder.ladder(false, false, "stall", "x", true, "B", false, false, false))
        assertFalse("in diretta le copie sono le versioni del canale", "copy" in FixLadder.ladder(true, false, "error", "x", false, "B", false, false, false, refused = true))
    }

    @Test fun lePuoCambiareIlPannello() {
        fun reg(s: String) = Regole.read(JSONObject("{\"v\":9,\"r\":{$s}}"))
        assertNotNull(reg("\"film.steps\":321,\"film.slot\":0,\"film.max\":6,\"film.delay\":10000,\"film.goal\":900000"))
        assertNull("una cifra che non vuol dire niente: si rifiuta tutto", reg("\"film.steps\":391"))
        assertNull("la prima scorta più lunga della più lunga", reg("\"film.first\":30000,\"film.cap\":20000"))
        assertNull(reg("\"film.slot\":50"))
    }

    @Test fun loStessoFilm() {
        assertTrue(FilmFix.same(t("Film Uno (2011)"), t("Film Uno [4K] (2011)")))
        assertTrue(FilmFix.same(t("Film Uno", "2011-10-06"), t("FILM UNO FHD (2011)")))
        assertTrue("con gli accenti", FilmFix.same(t("Città Due (2020)"), t("citta due HEVC", "2020")))
        assertFalse("un rifacimento non è lo stesso film", FilmFix.same(t("Film Uno (1994)"), t("Film Uno (2019)")))
        assertFalse("altra lingua", FilmFix.same(t("Film Uno (2011)"), t("Film Uno SUB ENG (2011)")))
        assertFalse("il seguito", FilmFix.same(t("Film Uno (2011)"), t("Film Uno 2 (2011)")))
        assertFalse("senza anno non si sa", FilmFix.same(t("Film Uno"), t("Film Uno (2011)")))
        assertTrue("senza anno, ma con la stessa locandina", FilmFix.same(t("Film Uno", "", "http://img.esempio/a.jpg"), t("Film Uno FHD", "", "http://img.esempio/a.jpg")))
        assertFalse(FilmFix.same(t("Film Uno", "", "http://img.esempio/a.jpg"), t("Film Uno FHD", "", "http://img.esempio/b.jpg")))
        assertFalse("titolo che è solo un numero", FilmFix.same(t("1917 (2019)"), t("1918 (2019)")))
        assertEquals("il 4K e l'HEVC per ultimi", listOf("A (2011)", "A FHD (2011)", "A HEVC (2011)", "A 4K (2011)"), listOf("A 4K (2011)", "A (2011)", "A HEVC (2011)", "A FHD (2011)").sortedBy { FilmFix.rank(it) })
        assertEquals("Mercante", FilmFix.word("Il Mercante (2004) 4K")); assertEquals("", FilmFix.word("4K (2004)"))
    }

    @Test fun lEpisodioGiustoDellAltraCopia() {
        val a = JSONObject("""{"episodes":{"1":[{"id":"10","episode_num":1,"season":1,"container_extension":"mkv"},{"id":"11","episode_num":2,"season":1,"container_extension":"mp4"}],"2":[{"id":"20","episode_num":1}]}}""")
        assertEquals("11" to "mp4", FilmFix.episode(a, 1, 2)); assertEquals("20" to "", FilmFix.episode(a, 2, 1)); assertNull(FilmFix.episode(a, 2, 5))
        val b = JSONObject("""{"episodes":[[{"id":"31","episode_num":"1"},{"id":"32"}],[{"id":"41","episode_num":"1"}]]}""")
        assertEquals("32" to "", FilmFix.episode(b, 1, 2)); assertEquals("41" to "", FilmFix.episode(b, 2, 1))
        assertNull(FilmFix.episode(null, 1, 1)); assertNull(FilmFix.episode(JSONObject("{}"), 1, 1))
        assertEquals(2 to 5, FilmFix.epOf("S2 E5 · Il titolo")); assertNull(FilmFix.epOf("Il titolo S2 E5"))
    }

    @Test fun laCopiaCheVaSiRicordaFinoAllaChiusura() {
        assertEquals("", FilmFix.known("x")); FilmFix.works("x", "http://server.esempio/b"); assertEquals("http://server.esempio/b", FilmFix.known("x"))
        FilmFix.forget("x"); assertEquals("", FilmFix.known("x"))
        for (i in 0..80) FilmFix.works("f$i", "u"); assertEquals("mai più di 50", "", FilmFix.known("f0")); assertEquals("u", FilmFix.known("f80"))
    }

    @Test fun ilPannelloIntervieneAncheSuiFilm() {
        val f = { m: Map<String, String> -> Intervento.firma(Intervento.VOCI_FILM) { m[it] ?: "" } }
        val prima = f(mapOf("eng" to "auto")); val dopo = f(mapOf("eng" to "vlc", "x.film" to "true"))
        val i = Intervento(Intervento.Freno(), Intervento.VOCI_FILM); i.aperto(prima)
        assertFalse(i.tocca(true, 10_000)); i.arriva(dopo, 11_000)
        assertFalse("il film va: niente", i.tocca(false, 12_000)); assertTrue(i.tocca(true, 13_000)); assertEquals("motore, film stabili", i.cambiate())
        assertFalse("una volta sola", i.tocca(true, 14_000))
    }

    @Test fun ilLettoreLoUsa() {
        val s = java.io.File("src/main/java/com/kairos/xc/PlayerActivity.kt").readText()
        val a = s.indexOf("val wait = if (firstReady) 0L else FilmFix.waitMs(filmHttp, filmSlots)")
        assertTrue("prima l'attesa, poi i rimedi", a in 1 until s.indexOf("recover(\"error\", name, decoderError = code in 4000..4999"))
        assertTrue("dopo «linea occupata»", a > s.indexOf("if (full && !neroTries()) { lineBusy(name); return }"))
        val g = s.indexOf("vodUrl = filmHome; filmHome = \"\"; FilmFix.forget(vodId)")
        assertTrue("finite le copie VLC prova il film scelto", g in 1 until s.indexOf("if (FixLadder.vlcAllowed(netErr) && fallbackToVlc()) return"))
        assertTrue("il battito dice «fermo adesso» anche durante un film", s.contains("\n        guaioSec(now).let { if (it > 0) o.put(\"stuck\", it) }"))
        assertTrue("mai nell'Area riservata", s.contains("if (live || inArea || vodId.isEmpty()) return false"))
    }
}
