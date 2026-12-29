package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.29: ogni apertura dell'app ha il suo nome, ogni richiesta il suo numero, e il «vado via» si ripete se non arriva risposta */
class SessioneTest {
    @Test fun ilNomeEDiLettereECifre() {
        val seen = HashSet<String>()
        for (i in 0 until 200) { val s = Sessione.casuale(); assertTrue(s, Regex("[a-z0-9]{8,16}").matches(s)); seen.add(s) }
        assertEquals("a caso: mai due uguali", 200, seen.size)
    }

    @Test fun ilNumeroCresceSempre() {
        val s = Sessione()
        val a = s.segna(); val b = s.segna()
        assertEquals(a.sid, b.sid); assertTrue(b.sq > a.sq)
        s.nuova()
        val c = s.segna()
        assertNotEquals("tornati davanti: nome nuovo", b.sid, c.sid); assertTrue(c.sq > b.sq)
    }

    /** il cliente esce e rientra subito: il saluto ha il nome di prima, il rientro quello nuovo. Se no il pannello scarterebbe il rientro */
    @Test fun ilSalutoTieneIlNomeDiPrima() {
        val s = Sessione()
        val prima = s.sid()
        s.nuova() // è già tornato quando il saluto parte
        val saluto = s.segna(prima); val rientro = s.segna()
        assertEquals(prima, saluto.sid); assertNotEquals(prima, rientro.sid)
        assertTrue(rientro.sq > saluto.sq)
    }

    /** in sfondo il nome non cambia: chi arriva in ritardo (stato riletto, «posso guardare?») si riconosce */
    @Test fun inSfondoResta() {
        val s = Sessione(); val prima = s.sid()
        assertEquals(prima, s.segna().sid); assertEquals(prima, s.segna().sid)
    }

    @Test fun dueNomiUgualiDiFilaMai() {
        val nomi = arrayListOf("aaaaaaaa", "aaaaaaaa", "aaaaaaaa", "bbbbbbbb")
        val s = Sessione { nomi.removeAt(0) }
        s.nuova(); assertEquals("bbbbbbbb", s.sid())
    }

    @Test fun ilSalutoSiRipeteSoloSenzaRisposta() {
        assertTrue("non è arrivata", Saluto.again(0, 1)); assertTrue(Saluto.again(0, 2))
        assertTrue("il pannello ha avuto un guaio", Saluto.again(503, 1)); assertTrue("troppe richieste", Saluto.again(429, 1))
        assertFalse("un pannello in difficoltà non si tempesta: tre volte in tutto", Saluto.again(503, 3)); assertFalse(Saluto.again(429, 3))
        assertFalse("arrivato", Saluto.again(200, 1))
        assertFalse("dispositivo tolto: è una risposta", Saluto.again(403, 1)); assertFalse(Saluto.again(401, 1))
    }

    /** la rete manca più dei primi tre tentativi (TV simulata: 40 secondi): il saluto arriva appena torna, ma non il giorno dopo */
    @Test fun ilSalutoAspettaLaRete() {
        assertTrue("dopo i primi tre si continua", Saluto.again(0, 3, 7_000)); assertTrue(Saluto.again(0, 12, Saluto.FINO_MS - 1))
        assertFalse("il pannello non la conta già più da sé", Saluto.again(0, 12, Saluto.FINO_MS)); assertFalse(Saluto.vale(12 * 3_600_000L)); assertTrue(Saluto.vale(0))
        assertFalse("il primo parte comunque", Saluto.aspetta(0, "none")); assertFalse(Saluto.aspetta(2, "none"))
        assertTrue("poi senza rete non si chiede niente", Saluto.aspetta(3, "none")); assertFalse("rete tornata", Saluto.aspetta(3, "wifi")); assertFalse("non si sa", Saluto.aspetta(3, ""))
        // quante domande in tutto, se il pannello non si raggiunge mai (e ogni volta lo si sa subito)
        var ms = 0L; var n = 0; do { n++; ms += Saluto.waitMs(n) } while (Saluto.again(0, n, ms)); assertTrue("$n in quattro minuti", n in 10..25)
        // il giro vero: si esce, si riprova per quell'apertura e non oltre il ritorno
        val p = java.io.File("src/main/java/com/kairos/xc/Pulse.kt").readText().substringAfter("private fun bye(").substringBefore("\n    }\n")
        assertTrue(p.indexOf("gen != fgSeq || !Saluto.vale(ms())") in 1 until p.indexOf("Panel.heartbeat(")); assertTrue(p.contains("if (gen == fgSeq) bye(sid, gen,"))
        assertTrue("chi chiude l'app fa solo i primi tre di fila", p.contains("while (quit && n < Saluto.TRIES && Saluto.again(code, n))"))
    }

    @Test fun leAttese() {
        assertEquals(2_000L, Saluto.waitMs(1)); assertEquals(5_000L, Saluto.waitMs(2)); assertEquals(15_000L, Saluto.waitMs(7))
        assertTrue("la chiusura dell'app non aspetta più di prima", Saluto.QUIT_NET_MS <= 1_500)
    }
}
