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

    /** 4.1.25: il PIN è di 4 cifre e il campo non ne accetta di più (prima se ne potevano scrivere quante si voleva) */
    @Test fun pinDiQuattroCifre() {
        assertEquals(4, AreaRules.PIN_LEN); assertEquals(AreaRules.PIN_LEN, AreaRules.DEFAULT.length)
        assertNotNull(AreaRules.pinError("12345")); assertNotNull(AreaRules.pinError("123")); assertNull(AreaRules.pinError("2580"))
        val src = java.io.File("src/main/java/com/kairos/xc")
        assertEquals("i tre campi del PIN hanno il limite", 3, Regex("max = AreaRules\\.PIN_LEN").findAll(java.io.File(src, "Area.kt").readText()).count())
        assertTrue(java.io.File(src, "Ui.kt").readText().contains("InputFilter.LengthFilter(max)"))
        // l'icona nella Home apre la stessa strada delle Impostazioni (con il PIN) e c'è solo se l'area è accesa
        val home = java.io.File(src, "HomeActivity.kt").readText()
        assertTrue(home.contains("R.id.area).setOnClickListener { Area.enter(this) }")); assertTrue(home.contains("R.id.area).visibility = if (Area.on()) View.VISIBLE else View.GONE"))
        val lay = java.io.File("src/main/res/layout/activity_home.xml").readText()
        assertTrue("a destra di SETTINGS, e nasce nascosta", lay.indexOf("@+id/area\"") > lay.indexOf("@+id/settings\"") && lay.indexOf("@+id/settings\"") > 0); assertTrue(lay.contains("android:contentDescription=\"AREA RISERVATA\" android:visibility=\"gone\""))
    }
}
