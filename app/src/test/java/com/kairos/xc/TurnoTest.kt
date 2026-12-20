package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.24: richieste della guida TV una alla volta, e solo l'ultima */
class TurnoTest {
    @Test fun valeSoloLUltima() {
        val t = Turno<String>()
        assertNull(t.peek()); assertNull(t.take())
        t.ask("canale 1"); t.ask("canale 2"); val n = t.ask("canale 3")
        assertEquals("canale 3", t.peek())
        assertEquals(n to "canale 3", t.take())
        assertNull("una sola in attesa: le due di prima sono state sostituite", t.take())
        assertTrue(t.fresh(n))
    }

    @Test fun ilCursoreSiSpostaMentreSiLavora() {
        val t = Turno<String>()
        val a = t.ask("canale 1"); assertEquals(a to "canale 1", t.take())
        val b = t.ask("canale 2")
        assertFalse("la risposta del canale 1 non serve più", t.fresh(a)); assertTrue(t.fresh(b))
        assertEquals("quella nuova aspetta il suo turno", "canale 2", t.peek())
    }

    /** seconda verifica: la richiesta in viaggio si lascia (collegamento chiuso) solo se non serve più; mai quella del canale nuovo */
    @Test fun siChiudeSoloIlCollegamentoCheNonServePiu() {
        val t = Turno<String>()
        val a = t.ask("canale 1"); t.take()
        assertTrue("nessuno ha chiesto altro: il collegamento resta", t.fresh(a))
        t.ask("canale 2")
        assertFalse("cursore spostato: quello del canale 1 si chiude, anche se sta ancora aspettando il server", t.fresh(a))
        val b = t.take()!!.first
        assertTrue("quello del canale 2, appena partito, non si tocca", t.fresh(b))
        t.drop(); assertFalse(t.fresh(b))
    }

    @Test fun lasciaStare() {
        val t = Turno<String>()
        val a = t.ask("canale 1"); t.drop()
        assertNull(t.take()); assertFalse(t.fresh(a))
        val b = t.ask("canale 2"); assertEquals(b to "canale 2", t.take()); t.drop()
        assertFalse("anche quella già in viaggio", t.fresh(b))
    }
}
