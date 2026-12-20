package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VariantPickTest {
    private val fhd = VariantPick.V(1, 3, false)
    private val fhdCopia = VariantPick.V(2, 3, false)
    private val hd = VariantPick.V(3, 2, false)
    private val sd = VariantPick.V(4, 1, false)
    private val uhd = VariantPick.V(5, 4, false)
    private val hevc = VariantPick.V(6, 3, true)
    private val all = listOf(fhd, fhdCopia, hd, sd, uhd, hevc)

    /** 4.1.23: liste aggiornate mentre si guarda: lo stesso numero dell'elenco può essere diventato un altro canale */
    @Test fun numeroRiusatoDopoUnAggiornamento() {
        assertTrue("versione mai aperta dello stesso canale", VariantPick.still("c3hd", "canale 3", "p1", null, "canale 3", "p1"))
        assertFalse("un altro canale", VariantPick.still("c2sd", "canale 2", "p1", null, "canale 3", "p1")); assertFalse("un'altra playlist", VariantPick.still("c3hd", "canale 3", "p2", null, "canale 3", "p1"))
        assertTrue(VariantPick.still("c3fhd", "canale 3", "p1", "c3fhd", "canale 3", "p1")); assertFalse("si tornava all'HD morta invece che al FHD", VariantPick.still("c3hd", "canale 3", "p1", "c3fhd", "canale 3", "p1"))
    }

    @Test fun primaLaCopiaDellaStessaQualita() {
        assertEquals(2L, VariantPick.other(all, curId = 1, curQ = 3, curHevc = false, bad = setOf(1L)))
    }

    @Test fun poiLePiuVicineEAParitaLaPiuLeggera() {
        assertEquals(3L, VariantPick.other(all, 1, 3, false, setOf(1L, 2L)))
        assertEquals(5L, VariantPick.other(all, 1, 3, false, setOf(1L, 2L, 3L)))
        assertEquals(4L, VariantPick.other(all, 1, 3, false, setOf(1L, 2L, 3L, 5L)))
    }

    @Test fun ancheVersoLAltoQuandoLaLeggeraENonVa() {
        assertEquals(3L, VariantPick.other(listOf(sd, hd, fhd), curId = 4, curQ = 1, curHevc = false, bad = setOf(4L)))
    }

    @Test fun maiUnaHevcAlPostoDiUnCanaleCheNonLoE() {
        assertNull(VariantPick.other(listOf(fhd, hevc), 1, 3, false, setOf(1L)))
        assertEquals(6L, VariantPick.other(listOf(fhd, hevc), 1, 3, true, setOf(1L)))
    }

    @Test fun finiteLeVersioniNonRestaNiente() {
        assertNull(VariantPick.other(all, 1, 3, false, setOf(1L, 2L, 3L, 4L, 5L)))
        assertNull(VariantPick.other(listOf(fhd), 1, 3, false, emptySet()))
        assertNull(VariantPick.other(emptyList(), 1, 3, false, emptySet()))
    }
}
