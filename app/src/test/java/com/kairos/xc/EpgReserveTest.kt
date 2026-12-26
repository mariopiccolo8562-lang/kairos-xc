package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** «Guida TV di riserva» (21 novembre 2026): i canali che hanno già i programmi del fornitore non ricevono quelli della riserva */
class EpgReserveTest {
    @Test fun sealedChannelsKeepTheProviderGuide() {
        val limiter = XmltvLimiter(perChannel = 60, total = 100)
        limiter.seal(listOf("id:rai1.it"))
        assertFalse(limiter.accept("id:rai1.it", 1_000L))
        assertTrue(limiter.accept("n:canaleesempio", 1_000L))
    }

    @Test fun sealAfterFirstSourceLocksOnlyChannelsAlreadyFilled() {
        val limiter = XmltvLimiter(perChannel = 60, total = 100)
        assertTrue(limiter.accept("id:a", 1_000L))
        limiter.seal()
        assertFalse(limiter.accept("id:a", 2_000L))
        assertTrue(limiter.accept("id:b", 2_000L))
    }

    /* ---- 4.1.27: la riserva si rinnova ---- */
    private val ora = 3600L
    private val t0 = 1_900_000_000L - 1_900_000_000L % 3600L

    /** la tabella «prog» del telefono finta; il giro è quello di Epg.buildBackup, con le stesse regole (EpgRows, XmltvLimiter) */
    private inner class Tv(var builtAt: Long = 0L) {
        val prog = ArrayList<XmltvProgramme>()
        fun riserva(now: Long, guida: List<XmltvProgramme>) {
            val dopo = EpgRows.coveredAfter(now, builtAt)
            val limiter = XmltvLimiter(perChannel = 60, total = 16_000, nearUntil = now + EpgRows.NEAR_S)
            limiter.seal(prog.filter { it.stop > dopo }.map { it.channel }.toSet())
            val stage = guida.filter { it.stop > now - 2 * ora && it.start < now + 24 * ora && limiter.accept(it.channel, it.start) }
            val canali = stage.map { it.channel }.toSet()
            prog.removeAll { it.channel in canali }
            prog.addAll(stage)
        }
        fun inOnda(ch: String, now: Long) = prog.filter { it.channel == ch && it.start <= now && it.stop > now }
        fun senzaDoppi(quando: String) = assertEquals("$quando: nessun programma doppio", prog.size, prog.map { it.channel to it.start }.toSet().size)
    }
    /** un programma ogni [passo] secondi, da ieri per cinque giorni */
    private fun guida(ch: String, da: String, passo: Long = 1800L, from: Long = t0 - 24 * ora, to: Long = t0 + 120 * ora) =
        (from until to step passo).map { XmltvProgramme(ch, it, it + passo, "$da ${(it - t0) / 60}", "") }

    @Test fun senzaGuidaDelFornitoreIlGiornoDopoITitoliCiSonoAncora() {
        val tv = Tv(); val g = guida("n:uno", "Riserva") + guida("n:due", "Riserva", 5400L)
        tv.riserva(t0, g)
        val primi = tv.prog.size
        for (ch in listOf("n:uno", "n:due")) assertEquals("il primo giorno", 1, tv.inOnda(ch, t0 + 60).size)
        val domani = t0 + 24 * ora + 600
        tv.riserva(domani, g)
        for (ch in listOf("n:uno", "n:due")) for (h in 0..23) assertEquals("$ch, $h ore dopo il secondo giro", 1, tv.inOnda(ch, domani + h * ora).size)
        tv.senzaDoppi("dopo il secondo giro")
        assertTrue("i programmi di ieri non restano ad accumularsi", tv.prog.size <= primi + 4)
    }

    @Test fun conUnGiroOgniOttoOreNonCEMaiUnBuco() {
        val tv = Tv(); val g = guida("n:uno", "Riserva")
        for (h in 0L until 96L) {
            if (h % 8 == 0L) { tv.riserva(t0 + h * ora + 300, g); tv.senzaDoppi("ora $h") }
            assertEquals("ora $h", 1, tv.inOnda("n:uno", t0 + h * ora + 900).size)
            assertTrue("almeno qualche ora di margine", tv.prog.maxOf { it.stop } > t0 + h * ora + 4 * ora)
        }
    }

    @Test fun iCanaliConProgrammiCortissimiNonRestanoSenzaTitolo() {
        for (minuti in listOf(5L, 6L, 7L, 8L, 9L, 10L, 12L)) {
            val tv = Tv(); val g = guida("n:cartoni", "Riserva", minuti * 60)
            for (q in 0L until 96L * 4) {
                val now = t0 + q * 900
                if (q % 32 == 0L) { tv.riserva(now + 60, g); tv.senzaDoppi("quarto $q") }
                assertEquals("programmi da $minuti minuti, quarto d'ora $q", 1, tv.inOnda("n:cartoni", now + 120).size)
            }
        }
    }

    @Test fun unaSecondaGuidaConOrariSpostatiNonSiMescolaAllaPrima() {
        for (minuti in listOf(6L, 15L, 20L, 25L)) {
            val now = t0; val prima = guida("id:uno", "Fornitore", minuti * 60, now - 2 * ora, now + 24 * ora)
            val seconda = guida("id:uno", "Esterna", minuti * 60, now - 2 * ora + 300, now + 24 * ora)
            fun presi(vararg g: List<XmltvProgramme>) = XmltvLimiter(60, 40_000, now + EpgRows.NEAR_S).let { l -> g.flatMap { x -> x.filter { l.accept(it.channel, it.start) } } }
            val fino = presi(prima).last().stop
            val tutti = presi(prima, seconda)
            // l'ultimo programma della prima può avere accanto l'inizio della seconda: si guarda fino a lì
            for (m in 0L until (fino - now) / 60 - minuti) {
                val t = now + m * 60
                assertEquals("programmi da $minuti minuti, minuto $m", listOf("Fornitore"), tutti.filter { it.start <= t && it.stop > t }.map { it.title.substringBefore(' ') })
            }
        }
    }

    @Test fun seLaPrimaRiservaSiRompeLaSecondaDaTutto() {
        // come in Epg.buildBackup: quello della prima si butta, e il contatore riparte da capo
        val g = (0 until 40).flatMap { guida("n:$it", "Riserva", 1800L, t0 - 2 * ora, t0 + 24 * ora) }
        XmltvLimiter(60, 16_000, t0 + EpgRows.NEAR_S).let { l -> g.take(g.size / 2).forEach { l.accept(it.channel, it.start) } }
        assertEquals(g.size, XmltvLimiter(60, 16_000, t0 + EpgRows.NEAR_S).let { l -> g.count { l.accept(it.channel, it.start) } })
        val epg = java.io.File("src/main/java/com/kairos/xc/Epg.kt").readText()
        val giro = epg.substring(epg.indexOf("private fun buildBackup("), epg.indexOf("fun channelKeys("))
        assertTrue("un contatore nuovo per ogni guida", giro.indexOf("XmltvLimiter(") > giro.indexOf("for (url in urls)"))
    }

    @Test fun iProgrammiCortiNonTolgonoPostoAgliAltriCanali() {
        val vicino = 100_000L
        val l = XmltvLimiter(perChannel = 60, total = 120, nearUntil = vicino, nearMax = 100, nearTotal = 50)
        val presi = (0L until 200L).count { l.accept("corto", it * 360) }
        assertEquals("60 più quelli vicini, col tetto per canale", 100, presi); assertEquals("gli altri non perdono niente", 60, l.size)
        assertEquals("tetto degli extra per tutti i canali: 10 rimasti", 60, (0L until 60L).count { l.accept("normale", it * 1800) }); assertTrue(l.full)
        val m = XmltvLimiter(perChannel = 60, total = 1_000, nearUntil = vicino, nearMax = 100, nearTotal = 50)
        assertEquals(listOf(100, 70, 60), listOf("a", "b", "c").map { ch -> (0L until 200L).count { m.accept(ch, it * 360) } })
        assertEquals("quelli lontani restano 60, come prima", 60, XmltvLimiter(perChannel = 60, total = 1_000, nearUntil = 10L).let { x -> (0L until 200L).count { x.accept("a", 20 + it) } })
        assertEquals("senza la regola nuova non cambia niente", 60, XmltvLimiter(perChannel = 60, total = 1_000).let { x -> (0L until 200L).count { x.accept("a", it) } })
    }

    @Test fun laGuidaDelFornitoreNonSiTocca() {
        val now = t0 + 300
        val tv = Tv(builtAt = t0)
        // «uno» ha la guida del fornitore solo per le prossime tre ore, «due» ha solo un programma di stasera, «tre» niente
        val sua = guida("id:uno", "Fornitore", to = t0 + 3 * ora) + XmltvProgramme("id:due", t0 + 9 * ora, t0 + 11 * ora, "Fornitore partita", "")
        tv.prog.addAll(sua)
        val g = guida("id:uno", "Riserva") + guida("id:due", "Riserva") + guida("id:tre", "Riserva")
        tv.riserva(now, g)
        assertEquals("i suoi programmi sono gli stessi di prima", sua, tv.prog.filter { it.channel != "id:tre" })
        assertTrue("la riserva riempie solo il canale vuoto", tv.inOnda("id:tre", now).single().title.startsWith("Riserva"))
        // otto ore dopo la guida del fornitore non si è riscaricata: quello che ha ancora programmi resta, quello finito si riempie
        tv.riserva(now + 8 * ora, g)
        assertEquals("Fornitore partita", tv.prog.single { it.channel == "id:due" }.title)
        assertTrue(tv.inOnda("id:uno", now + 8 * ora).single().title.startsWith("Riserva"))
        tv.senzaDoppi("fornitore e riserva insieme")
    }

    @Test fun fornitoreCheHaSmessoDiDareLaGuida() {
        assertTrue("mai avuta", EpgRows.onlyReserve(t0, 0L)); assertTrue("di ieri: è finita", EpgRows.onlyReserve(t0, t0 - 24 * ora))
        assertFalse("di stamattina", EpgRows.onlyReserve(t0, t0 - 9 * ora)); assertFalse("orologio della TV indietro", EpgRows.onlyReserve(t0 - 48 * ora, t0))
        val tv = Tv(builtAt = t0); tv.prog.addAll(guida("id:uno", "Fornitore", to = t0 + 24 * ora)); val g = guida("id:uno", "Riserva")
        for (h in 0L until 96L) {
            if (h % 8 == 0L) { tv.riserva(t0 + h * ora + 300, g); tv.senzaDoppi("ora $h") }
            val p = tv.inOnda("id:uno", t0 + h * ora + 900).single()
            assertEquals("ora $h", if (h < 24) "Fornitore" else "Riserva", p.title.substringBefore(' '))
        }
    }

    @Test fun laGuidaVeraUsaQuesteRegole() {
        val epg = java.io.File("src/main/java/com/kairos/xc/Epg.kt").readText()
        val giro = epg.substring(epg.indexOf("private fun buildBackup("), epg.indexOf("fun channelKeys("))
        assertTrue(giro.contains("\"SELECT DISTINCT ch FROM prog WHERE stop > ?\", arrayOf(EpgRows.coveredAfter(now, Store.epgBuiltAt / 1000L).toString())"))
        assertEquals("i programmi corti: riserva e fornitore", 2, Regex("nearUntil = now \\+ EpgRows\\.NEAR_S").findAll(epg).count())
        assertTrue("prima si tolgono i vecchi, poi si mettono i nuovi, tutto insieme", giro.substringAfterLast("beginTransactionNonExclusive()")
            .let { it.indexOf("DELETE FROM prog WHERE ch IN (SELECT ch FROM prog_stage)") in 0 until it.indexOf("INSERT OR IGNORE INTO prog(") })
        assertTrue("chi resta con la sola riserva la rilegge subito", epg.contains("EpgRows.onlyReserve(System.currentTimeMillis() / 1000L, Store.epgBuiltAt / 1000L)) \":r\""))
    }
}
