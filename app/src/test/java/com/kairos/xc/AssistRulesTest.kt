package com.kairos.xc

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Comandi «ask» e «diag» del pannello: argomenti della domanda ripuliti e riga della diagnostica sempre corta e valida */
class AssistRulesTest {
    @Test
    fun domandaSenzaArgomentiUsaQuelliDiSerie() {
        val a = AskArgs.parse(null)
        assertEquals("L'app funziona bene?", a.q)
        assertEquals(listOf("Sì", "No", "Pochi"), a.o)
        val b = AskArgs.parse(JSONObject())
        assertEquals(AskArgs.DEF_Q, b.q)
        assertEquals(AskArgs.DEF_O, b.o)
        // tipi sbagliati: quelli di serie, nessuna eccezione
        val c = AskArgs.parse(JSONObject().put("q", 12).put("o", "Sì"))
        assertEquals(AskArgs.DEF_Q, c.q)
        assertEquals(AskArgs.DEF_O, c.o)
    }

    @Test
    fun domandaERisposteDelPannello() {
        val a = AskArgs.parse(JSONObject().put("q", "  Come va il\ncanale?  ").put("o", JSONArray().put("Bene").put("Male")))
        assertEquals("Come va il canale?", a.q)
        assertEquals(listOf("Bene", "Male"), a.o)
        val b = AskArgs.parse(JSONObject().put("q", "Ti piace?").put("o", JSONArray().put("Sì").put("No").put("Così così")))
        assertEquals(listOf("Sì", "No", "Così così"), b.o)
    }

    @Test
    fun risposteDaDueATre() {
        // una sola risposta valida: quelle di serie
        assertEquals(AskArgs.DEF_O, AskArgs.options(listOf("Sì")))
        assertEquals(AskArgs.DEF_O, AskArgs.options(listOf("Sì", "", "   ", null)))
        assertEquals(AskArgs.DEF_O, AskArgs.options(listOf("Sì", "Sì")))
        assertEquals(AskArgs.DEF_O, AskArgs.options(emptyList()))
        assertEquals(AskArgs.DEF_O, AskArgs.options(null))
        // oltre la terza si lasciano
        assertEquals(listOf("A", "B", "C"), AskArgs.options(listOf("A", "B", "C", "D")))
        // non testi (numeri, null del JSON): non contano
        val o = AskArgs.parse(JSONObject().put("o", JSONArray().put(1).put(JSONObject.NULL).put("X").put("Y")))
        assertEquals(listOf("X", "Y"), o.o)
    }

    @Test
    fun lunghezzeMassimeECaratteriDiControllo() {
        val lunga = "a".repeat(500)
        assertEquals(200, AskArgs.question(lunga).length)
        val opt = AskArgs.options(listOf("b".repeat(50), "c"))
        assertEquals(20, opt[0].length)
        assertEquals("c", opt[1])
        // a capo, tabulazioni e caratteri invisibili: via
        assertEquals("Uno due tre", AskArgs.question("Uno\t\tdue\r\n\u0000tre‮"))
        assertEquals(AskArgs.DEF_Q, AskArgs.question("\n\t \u0007 "))
        // un'emoji non si taglia a metà
        val e = AskArgs.clean("x".repeat(19) + "😀", 20)
        assertEquals("x".repeat(19), e)
    }

    @Test
    fun rigaDiagnosticaValida() {
        val st = JSONObject().put("engine", "exo").put("res", "1920x1080").put("fps", 50.0).put("bitrate", 6_543_210)
            .put("codec", "H.264").put("dec", "hw").put("dropped", 3).put("stallsH", 2).put("fmt", "ts").put("line", "normal")
        val m = DiagLine.fields(812L * 1024 * 1024, 1907L * 1024 * 1024, false, st, "wifi", -61, "normal", "D")
        val s = DiagLine.build(m)
        assertTrue(s.length <= DiagLine.MAX)
        val j = JSONObject(s)
        assertEquals(812, j.getInt("fm"))
        assertEquals(1907, j.getInt("tm"))
        assertEquals(0, j.getInt("lo"))
        assertEquals("1920x1080", j.getString("res"))
        assertEquals(50, j.getInt("fps"))
        assertEquals(6543, j.getInt("br"))
        assertEquals("H.264", j.getString("c"))
        assertEquals("hw", j.getString("d"))
        assertEquals(3, j.getInt("dr"))
        assertEquals(2, j.getInt("st"))
        assertEquals("ts", j.getString("f"))
        assertEquals("exo", j.getString("e"))
        assertEquals("wifi", j.getString("n"))
        assertEquals(-61, j.getInt("r"))
        assertEquals("normal", j.getString("l"))
        assertEquals("D", j.getString("v"))
        // l'ordine resta quello delle voci
        assertTrue(s.startsWith("{\"fm\":812,\"tm\":1907,\"lo\":0,\"res\":"))
    }

    @Test
    fun senzaVideoSoloDispositivoERete() {
        val s = DiagLine.build(DiagLine.fields(0, -1, null, null, "eth", 0, "good", "O"))
        val j = JSONObject(s)
        assertFalse(j.has("fm"))
        assertFalse(j.has("tm"))
        assertFalse(j.has("lo"))
        assertFalse(j.has("res"))
        assertFalse(j.has("r")) // 0 = potenza del Wi-Fi sconosciuta
        assertEquals("eth", j.getString("n"))
        assertEquals("good", j.getString("l"))
        assertEquals("O", j.getString("v"))
        assertEquals("{}", DiagLine.build(emptyMap()))
        assertEquals("{}", DiagLine.build(DiagLine.fields(0, 0, null, null, null, 0, null, null)))
    }

    @Test
    fun rigaTroppoLungaPerdeLeUltimeVoci() {
        val m = LinkedHashMap<String, Any?>()
        for (i in 0 until 40) m["k$i"] = "valore-$i"
        val s = DiagLine.build(m)
        assertTrue(s.length <= DiagLine.MAX)
        val j = JSONObject(s)
        assertTrue(j.has("k0"))
        assertTrue(j.has("k1"))
        assertFalse(j.has("k39"))
        // le voci rimaste sono le prime, di fila
        val keys = j.keys().asSequence().toList()
        for (i in keys.indices) assertTrue(j.has("k$i"))
    }

    @Test
    fun valoriStraniNonRomponoIlJson() {
        val m = LinkedHashMap<String, Any?>()
        m["a"] = "un \"nome\" e \\ via"
        m["b"] = Double.NaN
        m["c"] = Double.POSITIVE_INFINITY
        m["d"] = 12.345
        m["e"] = true
        m["f"] = listOf(1, 2) // tipo non ammesso: si lascia
        m["g"] = "x".repeat(300)
        m["h"] = "\u0001\u0002"
        val s = DiagLine.build(m)
        assertTrue(s.length <= DiagLine.MAX)
        val j = JSONObject(s)
        assertEquals("un \"nome\" e \\ via", j.getString("a"))
        assertFalse(j.has("b"))
        assertFalse(j.has("c"))
        assertEquals(12.3, j.getDouble("d"), 0.0001)
        assertEquals(1, j.getInt("e"))
        assertFalse(j.has("f"))
        assertEquals(24, j.getString("g").length)
        assertFalse(j.has("h"))
    }

    @Test
    fun statisticheLungheRestanoSotto195() {
        val st = JSONObject().put("engine", "e".repeat(80)).put("res", "r".repeat(80)).put("fps", 59.94).put("bitrate", Long.MAX_VALUE / 4)
            .put("codec", "c".repeat(80)).put("dec", "d".repeat(80)).put("dropped", Int.MAX_VALUE).put("stallsH", 99999).put("fmt", "f".repeat(80))
        for (avail in listOf(0L, 1L, Long.MAX_VALUE)) {
            val s = DiagLine.build(DiagLine.fields(avail, Long.MAX_VALUE, true, st, "n".repeat(80), -120, "l".repeat(80), "v".repeat(80)))
            assertTrue(s, s.length <= DiagLine.MAX)
            JSONObject(s)
        }
    }

    @Test fun siPuoScrivere() {
        assertEquals(false, AskArgs.parse(null).w)
        assertEquals(true, AskArgs.parse(JSONObject("{\"q\":\"a\",\"o\":[\"Sì\",\"No\"],\"w\":1}")).w)
        assertEquals("a b", AskArgs.written(" a\n b "))
        assertEquals(AskArgs.MAX_W, AskArgs.written("x".repeat(400)).length)
    }
}
