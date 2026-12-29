package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.29: il server dei canali dice che la linea è già in uso: la scritta giusta invece della rotellina senza fine ([Occupata]) */
class OccupataTest {
    private val s = 1_000L

    /** un «occupato» ogni 5 secondi, come fanno i profili: a che secondo esce la scritta (-1 = mai entro due minuti) */
    private fun quando(http: Int, ogni: Long = 5 * s): Long {
        val o = Occupata(); var t = 100 * s
        while (t <= 220 * s) { if (o.risposta(http, t)) return (t - 100 * s) / s; t += ogni }
        return -1
    }

    @Test fun dopoQuarantaSecondiEsceLaScritta() {
        for (h in listOf(429, 458, 509)) assertEquals("$h", 40L, quando(h))
        assertEquals("con le pause lunghe di MaxPlayer servono almeno tre risposte", 60L, quando(458, 30 * s))
    }

    @Test fun ilServerCheNonCeLaFaNonELaLinea() {
        for (h in listOf(503, 500, 502, 401, 403, 404, 0)) assertEquals("$h", -1L, quando(h))
    }

    @Test fun ilCollegamentoDiPrimaCheSiLiberaNonFaUscireNiente() {
        val o = Occupata()
        for (t in 0..15) assertFalse("il fornitore conta ancora quello di prima, a $t s", o.risposta(458, 100 * s + t * s))
        assertFalse("partito: nessuna scritta c'era", o.basta())
        assertFalse("più tardi si ricomincia da zero", o.risposta(458, 150 * s))
    }

    @Test fun reteCadutaO503FannoRipartireIlConto() {
        for (h in listOf(0, 503)) {
            val o = Occupata()
            for (t in 0..7) o.risposta(458, (100 + 5L * t) * s)
            assertFalse(o.risposta(h, 138 * s))
            assertFalse("il conto è da capo ($h)", o.risposta(458, 141 * s))
        }
    }

    /** il TS dice «occupato», l'HLS dello stesso canale non esiste (404): l'app prova prima l'uno e poi l'altro, e la linea è occupata lo stesso */
    @Test fun lAltroFormatoCheNonCeNonAzzeraIlConto() {
        val o = Occupata(); var out = -1L
        for (i in 0..30) { val t = 100L + 2 * i; if (o.risposta(if (i % 2 == 0) 458 else 404, t * s) && out < 0) out = t - 100 }
        assertEquals(40L, out)
    }

    @Test fun conLaScrittaOgniOccupatoLaTiene() {
        val o = Occupata()
        for (t in 0..8) o.risposta(458, (100 + 5L * t) * s)
        assertTrue("la prima volta parte la riga al pannello", o.mostra(140 * s)); assertFalse("poi no", o.mostra(155 * s))
        assertTrue("al tentativo dopo resta", o.risposta(458, 155 * s))
        assertFalse("adesso il guaio è un altro: la scritta non vale più", o.risposta(503, 170 * s))
        assertTrue("chi la toglie sa che c'era", o.basta()); assertFalse(o.scritta); assertFalse(o.risposta(458, 171 * s))
    }

    @Test fun lAppCheSiArrendePerLaLineaOccupataLoDice() {
        val o = Occupata()
        assertFalse(o.colpa(100 * s))
        o.risposta(458, 100 * s); o.risposta(458, 101 * s)
        assertFalse("due volte può essere il collegamento di prima", o.colpa(102 * s))
        o.risposta(458, 103 * s)
        assertTrue(o.colpa(104 * s)); assertFalse("dieci secondi dopo il motivo può essere un altro", o.colpa(114 * s))
        o.risposta(404, 105 * s); assertTrue("l'altro formato non c'è: della linea non dice niente", o.colpa(106 * s))
        o.risposta(403, 105 * s); assertFalse("vietato: ha la sua scritta", o.colpa(106 * s))
        o.risposta(458, 106 * s); assertTrue(o.colpa(107 * s))
        o.risposta(0, 108 * s); assertFalse("è caduta la rete", o.colpa(109 * s))
    }

    @Test fun riprovaDaSolaPerDieciMinuti() {
        val o = Occupata(); o.mostra(100 * s)
        assertEquals(Occupata.PAUSA_MS, o.pausa(100 * s)); assertEquals(Occupata.PAUSA_MS, o.pausa(100 * s + Occupata.AUTO_MS - 1))
        assertEquals("una TV dimenticata non si prende la linea di chi guarda", Occupata.MAI, o.pausa(100 * s + Occupata.AUTO_MS))
    }

    @Test fun laScrittaDelTitolareParolaPerParola() {
        assertEquals("Collegamento rifiutato. La linea può essere già in uso su un altro dispositivo: esci da lì e riprova.", Occupata.TESTO)
        assertFalse("non è la schermata «Canale non disponibile»", Unavail.screen(true, Occupata.TESTO))
        assertFalse(Occupata.TESTO.contains("http")); assertFalse(Occupata.TESTO.contains("fornitore"))
    }

    /** nel lettore: si guarda prima delle regole dei profili, e la rotellina non copre la scritta */
    @Test fun ilLettoreLaChiamaDoveServe() {
        val pa = java.io.File("src/main/java/com/kairos/xc/PlayerActivity.kt").readText()
        val err = pa.substring(pa.indexOf("override fun onPlayerError("))
        assertTrue(err.indexOf("occupata.risposta(") in 0 until err.indexOf("modeFail(\"error\""))
        assertTrue(err.indexOf("occupata.risposta(") in 0 until err.indexOf("slotTries++"))
        assertTrue(pa.contains("if (occupata.scritta || spin.visibility == View.VISIBLE) return"))
        assertTrue("ferma con gli altri timer", pa.substring(pa.indexOf("private fun stopTimers()")).substringBefore("}").contains("lineaR"))
    }
}
