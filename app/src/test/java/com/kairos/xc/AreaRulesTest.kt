package com.kairos.xc

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class AreaRulesTest {
    @Test fun pin() {
        assertTrue(AreaRules.check("0000", "")); assertFalse(AreaRules.check("1111", ""))
        assertTrue(AreaRules.check("4826", "4826")); assertFalse("col PIN scelto 0000 non entra più", AreaRules.check("0000", "4826"))
        for (p in listOf("0000", "1234", "7777", "12", "12345", "12a4", "")) assertNotNull(p, AreaRules.pinError(p))
        assertNull(AreaRules.pinError("4826"))
    }
    @Test fun attesa() {
        assertEquals(0L, AreaRules.waitLeft(0L, 1_000L))
        assertEquals(60_000L, AreaRules.waitLeft(160_000L, 100_000L))
        assertEquals("orologio spostato indietro: mai oltre 5 minuti", AreaRules.WAIT_MS, AreaRules.waitLeft(9_000_000_000L, 0L))
    }
    @Test fun categorie() {
        val w = AreaRules.words(" Notte Rosa, ab;  , HÓT \n notte rosa")
        assertEquals(listOf("notte rosa", "hot"), w)
        assertTrue(AreaRules.isCat("VOD | NOTTE  ROSA", w)); assertFalse(AreaRules.isCat("Film Azione", w))
        assertTrue(AreaRules.isCat("XXX", emptyList())); assertFalse(AreaRules.isCat("Adult Swim", emptyList()))
    }
    @Test fun chiavi() {
        val k = AreaRules.Keys(setOf("p:1"), setOf("p:9"), setOf("p:s5"))
        assertTrue(k.watched("p:9")); assertTrue(k.watched("p:9#d")); assertTrue(k.watched("ep:p:s5:77")); assertTrue(k.watched("ep:p:s5:77#d"))
        assertFalse("il canale 1 per adulti non tocca il film 1", k.watched("p:1")); assertFalse(k.watched("ep:p:s6:77"))
    }
    /** solo il porno: esempi comuni a XC, STB, Pro e pannello */
    @Test fun solo_porno() {
        val v = org.json.JSONObject(File("src/test/resources/hard-vectors.json").readText())
        fun l(k: String) = v.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) } }
        for (s in l("cat_yes")) assertTrue(s, AreaRules.hardCat(s)); for (s in l("cat_no")) assertFalse(s, AreaRules.hardCat(s))
        for (s in l("live_yes")) assertTrue(s, AreaRules.hardTitle(s, true)); for (s in l("live_no")) assertFalse(s, AreaRules.hardTitle(s, true))
        for (s in l("vod_yes")) assertTrue(s, AreaRules.hardTitle(s, false)); for (s in l("vod_no")) assertFalse(s, AreaRules.hardTitle(s, false))
        // ogni titolo riconosciuto deve passare anche dalla scelta veloce dell'archivio (LIKE)
        val like = AdultFilter.HINTS.map { Regex(it.split("%").joinToString(".*") { p -> Regex.escape(p) }, RegexOption.IGNORE_CASE) }
        for (t in l("live_yes") + l("vod_yes")) assertTrue(t, like.any { it.containsMatchIn(t) })
    }
    /** nessuna lettura delle liste salta il filtro degli adulti (tranne quelle che non mostrano niente) */
    @Test fun nessuna_lettura_senza_filtro() {
        val src = File("src/main/java/com/kairos/xc")
        val db = File(src, "Db.kt").readText()
        assertTrue(db.contains("if (area) \" AND adult > 0\" else \" AND adult = 0\""))
        val area = src.listFiles()!!.filter { it.readText().contains("area = true") }.map { it.name }.toSet()
        assertEquals(setOf("Db.kt", "AreaActivity.kt", "DetailActivity.kt"), area)
        for (f in src.listFiles()!!) for (l in f.readLines()) if (Regex("FROM (live|vod|series) ").containsMatchIn(l) && f.name != "Db.kt") assertTrue(f.name + ": " + l.trim(), l.contains("adult = 0"))
    }
}
