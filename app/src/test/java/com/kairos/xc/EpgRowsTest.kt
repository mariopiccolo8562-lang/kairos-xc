package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.27: i titoli della guida nella lista dei canali: solo quello in onda, e mai cancellati prima di avere quelli nuovi */
class EpgRowsTest {
    /** le ore del giorno in millisecondi: h(20, 45) */
    private fun h(hour: Int, min: Int = 0): Long = (hour * 60L + min) * 60_000L
    private fun p(title: String, from: Long, to: Long) = Prog(title, "", from, to)

    @Test fun bucoNellaGuidaNienteTitolo() {
        val guida = listOf(p("Rassegna", h(16), h(17)), p("Partita", h(20, 45), h(22, 45)))
        assertNull("alle 18 non c'è niente in onda: la partita delle 20:45 non si mostra", EpgRows.onAir(h(18), guida))
        assertNull("un minuto prima", EpgRows.onAir(h(20, 44), guida))
        assertEquals("alle 20:45 comincia", "Partita", EpgRows.onAir(h(20, 45), guida)?.title)
        assertNull("finita la partita", EpgRows.onAir(h(22, 45), guida))
    }

    @Test fun programmiAttaccati() {
        val guida = listOf(p("Film", h(18), h(20)), p("Telegiornale", h(20), h(20, 30)))
        assertEquals("Film", EpgRows.onAir(h(19, 59), guida)?.title)
        assertEquals("alle 20 in punto è già l'altro", "Telegiornale", EpgRows.onAir(h(20), guida)?.title)
    }

    @Test fun valeLaPrimaGuidaCheHaQualcosaInOnda() {
        val breve = listOf(p("Partita", h(20, 45), h(22, 45)))
        val lista = listOf(p("Studio", h(17), h(19)))
        assertEquals("buco nella risposta breve: vale quella letta dal database", "Studio", EpgRows.onAir(h(18), breve, lista)?.title)
        assertEquals("la risposta breve viene prima", "Partita", EpgRows.onAir(h(21), breve, listOf(p("Altro", h(20), h(23))))?.title)
        assertNull(EpgRows.onAir(h(18), null, emptyList(), breve))
        assertNull(EpgRows.onAir(h(18)))
    }

    @Test fun siRaccolgonoIProgrammiDelleProssimeOre() {
        val now = h(18) / 1000
        val f = EpgRows.Found(now, 0L, 2)
        f.add(listOf("a", "b"), "Dopo", h(19) / 1000, h(20) / 1000)
        f.add(listOf("a"), "Adesso", h(17) / 1000, h(19) / 1000)
        f.add(listOf("a"), "Di troppo", h(20) / 1000, h(21) / 1000)
        f.add(listOf("a", "c"), "Finito", h(16) / 1000, h(18) / 1000)
        val all = f.all()
        assertEquals("in ordine d'orario, al massimo due", listOf("Adesso", "Dopo"), all["a"]!!.map { it.title })
        assertEquals(listOf("Dopo"), all["b"]!!.map { it.title })
        assertFalse("un programma finito non conta", all.containsKey("c"))
        assertEquals("Adesso", EpgRows.onAir(h(18), all["a"])?.title)
        assertNull("comincia alle 19", EpgRows.onAir(h(18), all["b"]))
    }

    @Test fun conLaGuidaSpostataDiUnOra() {
        val f = EpgRows.Found(h(18) / 1000, EpgShift.seconds("1"), 4)
        f.add(listOf("a"), "Film", h(17) / 1000, h(18) / 1000) // nel database finisce alle 18, in realtà alle 19
        assertEquals("Film", EpgRows.onAir(h(18, 30), f.all()["a"])?.title)
        assertNull("alle 17:30 non era ancora cominciato", EpgRows.onAir(h(17, 30), f.all()["a"]))
    }

    @Test fun primaSiLeggePoiSiScrive() {
        val memoria = hashMapOf("a" to listOf(p("Vecchio", h(17), h(19))), "b" to listOf(p("Tolto", h(17), h(19))))
        val ok = EpgRows.refill(listOf("a", "b"), read = {
            assertEquals("durante la lettura i titoli di prima ci sono ancora", "Vecchio", memoria["a"]!!.first().title)
            mapOf("a" to listOf(p("Nuovo", h(18), h(20))))
        }) { k, l -> memoria[k] = l }
        assertTrue(ok)
        assertEquals("Nuovo", memoria["a"]!!.first().title)
        assertTrue("chi non ha più programmi resta senza titolo", memoria["b"]!!.isEmpty())
    }

    @Test fun conUnaListaEnormeITitoliNonSparisconoDallaMemoria() {
        // come la memoria vera: al massimo 6.000 voci, e quando è piena se ne va quella scritta per prima
        val memoria = object : LinkedHashMap<String, List<Prog>>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Prog>>) = size > 6_000
        }
        val canali = (0 until 12_000).map { "n:$it" }
        val conTitolo = canali.take(500) + canali.subList(6_000, 6_400) // in cima e in mezzo alla lista
        assertTrue(EpgRows.refill(canali, read = { conTitolo.associateWith { listOf(p("In onda", h(18), h(20))) } }) { k, l -> memoria[k] = l })
        assertEquals("tutti i canali con la guida hanno ancora il titolo", conTitolo.size, conTitolo.count { memoria[it]?.firstOrNull()?.title == "In onda" })
    }

    @Test fun letturaFallitaRestanoITitoliDiPrima() {
        val memoria = hashMapOf("a" to listOf(p("Vecchio", h(17), h(19))))
        assertFalse(EpgRows.refill(listOf("a"), read = { throw OutOfMemoryError("prova") }) { k, l -> memoria[k] = l })
        assertFalse(EpgRows.refill(listOf("a"), read = { throw IllegalStateException("prova") }) { k, l -> memoria[k] = l })
        assertEquals("Vecchio", memoria["a"]!!.first().title)
    }
}
