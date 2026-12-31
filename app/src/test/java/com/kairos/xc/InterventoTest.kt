package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.29: il pannello interviene anche durante la visione, ma solo su un canale che è in difficoltà adesso ([Intervento]) */
class InterventoTest {
    private val s = 1_000L
    private fun f(vararg v: Pair<String, String>): String { val m = v.toMap(); return Intervento.firma { m[it] ?: "" } }
    private val prima = f("p.buffer" to "fast"); private val dopo = f("p.buffer" to "stable")
    private fun nuovo(freno: Intervento.Freno = Intervento.Freno()) = Intervento(freno).also { it.aperto(prima) }

    @Test fun conLaRotellinaSiRiapreUnaVolta() {
        val i = nuovo()
        i.arriva(dopo, 100 * s)
        assertTrue(i.tocca(guaio = true, now = 100 * s))
        assertFalse("una volta sola", i.tocca(true, 101 * s)); assertFalse(i.tocca(true, 500 * s))
    }

    @Test fun ilCanaleCheVaNonSiTocca() {
        val i = nuovo()
        i.arriva(dopo, 100 * s)
        for (t in 100L..400L) assertFalse("a $t s", i.tocca(false, t * s))
        assertFalse("un blocco di dopo non c'entra più: valgono dal canale dopo", i.tocca(true, 401 * s))
    }

    /** il blocco va e viene: la risposta del pannello arriva nell'attimo buono, e poco dopo la rotellina torna */
    @Test fun appenaArrivateServonoAncheAlBloccoSubitoDopo() {
        val i = nuovo()
        i.arriva(dopo, 100 * s)
        assertFalse(i.tocca(false, 101 * s)); assertTrue(i.tocca(true, 130 * s))
        val tardi = nuovo(); tardi.arriva(dopo, 100 * s)
        assertFalse(tardi.tocca(true, 100 * s + Intervento.FRESCHE_MS))
    }

    @Test fun senzaNovitaNonSuccedeNiente() {
        val i = nuovo()
        assertFalse("rotellina, ma il pannello non ha cambiato niente", i.tocca(true, 100 * s))
        i.arriva(prima, 100 * s); assertFalse("una riga diversa (messaggi, scadenza): il lettore è uguale", i.tocca(true, 100 * s))
        i.arriva(dopo, 200 * s); i.arriva(prima, 201 * s); assertFalse("rimesse com'erano", i.tocca(true, 202 * s))
        val mai = Intervento(Intervento.Freno()); mai.arriva(dopo, 100 * s); assertFalse("nessun canale aperto", mai.tocca(true, 100 * s))
    }

    /** il pannello rimanda le stesse impostazioni a ogni battito: contano quando arrivano, non ogni volta */
    @Test fun leStesseRimandateNonRicominciano() {
        val i = nuovo()
        i.arriva(dopo, 100 * s)
        for (t in 101L..300L) i.arriva(dopo, t * s)
        assertFalse(i.tocca(true, 301 * s))
    }

    @Test fun maiPiuDiUnaVoltaOgniDueMinuti() {
        val freno = Intervento.Freno()
        val i = nuovo(freno); i.arriva(dopo, 100 * s); assertTrue(i.tocca(true, 100 * s))
        i.aperto(dopo)
        i.arriva(f("p.buffer" to "mt"), 150 * s)
        assertFalse("nemmeno se ne arrivano altre", i.tocca(true, 150 * s)); assertFalse(i.tocca(true, 219 * s))
        val altro = nuovo(freno); altro.arriva(dopo, 160 * s)
        assertFalse("nemmeno su un altro canale o con l'altro lettore", altro.tocca(true, 160 * s))
        assertTrue("passati i due minuti sì, se il canale è ancora fermo", i.tocca(true, 220 * s))
    }

    @Test fun ilBattitoParteUnaVoltaPerOgniGuaio() {
        val i = nuovo()
        assertEquals(listOf(false, true, false, false, false, true), listOf(false, true, true, true, false, true).map { i.avvisa(it) })
    }

    @Test fun laRigaDiceCheCosaECambiato() {
        assertEquals("scorta", Intervento.cambiate(prima, dopo))
        assertEquals("formato, profilo", Intervento.cambiate(f(), f("o.liveFmt" to "hls", "x.mode" to "1", "x.vero" to "true")))
        assertEquals("", Intervento.cambiate("", dopo)); assertEquals("impostazioni nuove del pannello · riaperto", Intervento.RIGA)
        assertEquals("ogni voce ha un nome", setOf("formato", "scorta", "qualità", "profilo", "motore", "tolleranza"), Intervento.VOCI.map { it.second }.toSet())
    }

    /** canale che non parte: il diario dice da quanto; appena si vede qualcosa non conta più */
    @Test fun ilDiarioDiceDaQuantoNonParte() {
        val d = Diario(); d.open(10 * s)
        assertEquals(0L, d.avvioMs(10 * s))
        for (t in 11L..20L) d.tick(t * s, true, false, Diario.SPIN)
        assertEquals(10 * s, d.avvioMs(20 * s))
        for (t in 21L..26L) d.tick(t * s, true, true, Diario.SPIN)
        assertEquals("partito", 0L, d.avvioMs(26 * s))
        for (t in 27L..32L) d.tick(t * s, true, false, Diario.SPIN)
        assertEquals("un blocco dopo la partenza è l'altro conto", 0L, d.avvioMs(32 * s)); assertTrue(d.nowMs(32 * s) > 0)
        d.leave(33 * s, "uscito"); assertEquals(0L, d.avvioMs(40 * s))
    }

    /** nei lettori: diretta e, dalla 4.1.38, film e serie; quello che conta si guarda nel punto in cui arrivano le impostazioni */
    @Test fun iLettoriLoChiamanoAncheperIFilm() {
        for (n in listOf("PlayerActivity", "VlcActivity")) {
            val t = java.io.File("src/main/java/com/kairos/xc/$n.kt").readText()
            val arr = t.substring(t.indexOf("override fun onStateChanged()"))
            assertTrue(n, arr.substringBefore("\n    }").contains(if (n == "VlcActivity") "intervento.arriva(firma(), mono()); checkIntervento()" else "intervento.arriva(if (live) Play.firma(Intervento.VOCI_LIVE) else Play.firmaFilm(kind), mono()); checkIntervento()"))
            val chk = t.substring(t.indexOf("private fun checkIntervento()")).substringBefore("\n    }")
            assertFalse("$n: non solo la diretta", chk.contains("if (!live")); assertTrue(n, chk.contains("intervento.tocca(guaio"))
        }
    }
}
