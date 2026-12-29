package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.29: una sola connessione: la TV rifiutata aspetta il posto, chiedendo solo al pannello */
class AttesaTest {
    private fun inAttesa(now: Long = 1_000L) = Attesa().apply { comincia(now) }

    @Test fun aspettaFinoAlPostoLibero() {
        val a = inAttesa()
        for (i in 0 until 5) { val t = a.chiede(); assertTrue(t > 0); assertEquals("ancora occupato", Attesa.ANCORA, a.esito(t, risposto = true, no = true, mano = false)) }
        val t = a.chiede()
        assertEquals("libero", Attesa.VIA, a.esito(t, risposto = true, no = false, mano = false))
        assertFalse(a.on); assertEquals("non si aspetta più niente", 0, a.chiede())
    }

    @Test fun ogniQuindiciSecondi() {
        val a = inAttesa(1_000L)
        assertEquals(15_000L, a.pausa(1_000L))
        assertEquals("dopo dieci minuti senza un tasto si smette da soli", Attesa.MAI, a.pausa(1_000L + Attesa.AUTO_MS))
        a.tasto(1_000L + Attesa.AUTO_MS)
        assertEquals("un OK e si ricomincia", 15_000L, a.pausa(1_000L + Attesa.AUTO_MS + 60_000L))
        assertEquals("orologio tornato indietro: niente giro stretto", Attesa.MAI, a.pausa(0L))
    }

    @Test fun unaDomandaAllaVolta() {
        val a = inAttesa()
        val t = a.chiede(); assertTrue(t > 0)
        assertEquals("OK premuto due volte: non parte una seconda domanda", 0, a.chiede())
        a.esito(t, risposto = true, no = true, mano = true)
        assertTrue(a.chiede() > 0)
    }

    /** il pannello non risponde una volta: non è un sì, aprire toglierebbe la linea a chi guarda. Se insiste si apre */
    @Test fun ilPannelloMutoNonChiudeFuoriNessuno() {
        val a = inAttesa()
        assertEquals(Attesa.ANCORA, a.esito(a.chiede(), risposto = false, no = false, mano = false))
        assertEquals("due di fila", Attesa.VIA, a.esito(a.chiede(), risposto = false, no = false, mano = false))
        val b = inAttesa()
        b.esito(b.chiede(), risposto = false, no = false, mano = false)
        b.esito(b.chiede(), risposto = true, no = true, mano = false)
        assertEquals("in mezzo ha detto no: il conto riparte", Attesa.ANCORA, b.esito(b.chiede(), risposto = false, no = false, mano = false))
        val c = inAttesa()
        assertEquals("OK del cliente: nel dubbio si guarda", Attesa.VIA, c.esito(c.chiede(), risposto = false, no = false, mano = true))
    }

    @Test fun rispostaArrivataDopo() {
        val a = inAttesa()
        val t = a.chiede(); a.basta()
        assertEquals("canale cambiato intanto", Attesa.VECCHIA, a.esito(t, risposto = true, no = false, mano = false))
        a.comincia(5_000L)
        assertEquals("non vale nemmeno per l'attesa nuova", Attesa.VECCHIA, a.esito(t, risposto = true, no = false, mano = false))
        assertTrue(a.on)
    }

    @Test fun leScritte() {
        val p = "Limite raggiunto. È ammessa una sola connessione: esci dall'altro dispositivo e riprova."
        assertTrue("la scritta del pannello resta com'è", Attesa.testo(p, true).startsWith(p))
        assertTrue(Attesa.testo(p, true).contains("Riprovo da solo")); assertFalse(Attesa.testo(p, false).contains("Riprovo da solo"))
        assertTrue(Attesa.testo(p, false).contains("OK per riprovare"))
        assertTrue(Attesa.diSerie(1).contains("una sola connessione")); assertTrue(Attesa.diSerie(1).contains("altro dispositivo"))
        assertFalse(Attesa.diSerie(3).contains("una sola"))
    }
}
