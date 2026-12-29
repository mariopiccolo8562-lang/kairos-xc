package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.24: il limite di visioni del pannello si chiede una volta per canale */
class StreamOnceTest {
    @Test fun anteprimaPoiSchermoInteroUnaDomandaSola() {
        val s = StreamOnce()
        assertTrue("primo OK", s.need("pl:101", 1_000))
        s.ok("pl:101", 1_300)
        assertFalse("secondo OK, stesso canale", s.need("pl:101", 6_000))
        assertTrue("altro canale", s.need("pl:102", 6_000))
    }

    @Test fun ilSiScade() {
        val s = StreamOnce(); s.ok("pl:101", 1_000)
        assertFalse(s.need("pl:101", 1_000 + StreamOnce.KEEP_MS - 1)); assertTrue(s.need("pl:101", 1_000 + StreamOnce.KEEP_MS))
        assertTrue("orologio tornato indietro: si richiede", s.need("pl:101", 500))
    }

    @Test fun ilNoNonSiRicorda() {
        val s = StreamOnce(); s.ok("pl:101", 1_000); s.no("pl:101", 1_500)
        assertTrue(s.need("pl:101", 2_000))
        s.ok("pl:101", 3_000); s.no("pl:999", 3_500)
        assertFalse("il no di un altro canale non tocca questo", s.need("pl:101", 4_000))
    }

    /** seconda verifica: dopo un «no» l'abbonamento è al limite: il canale dopo aspetta la risposta prima di partire, finché non arriva un «sì» */
    @Test fun dopoUnNoIlCanaleDopoAspettaLaRisposta() {
        val s = StreamOnce()
        assertFalse("mai chiesto niente: il canale parte subito", s.wary(1_000))
        s.ok("pl:101", 1_000); assertFalse("dopo un sì: subito", s.wary(2_000))
        s.no("pl:102", 5_000)
        assertTrue("un altro canale subito dopo il no", s.wary(5_400)); assertTrue(s.wary(5_000 + StreamOnce.WARY_MS - 1))
        assertFalse("dopo dieci minuti senza riprovare si torna a partire subito", s.wary(5_000 + StreamOnce.WARY_MS))
        assertFalse("orologio tornato indietro: non si resta fermi", s.wary(4_000))
        // chi continua a provare continua ad aspettare la risposta: ogni «no» ricomincia il conto
        s.no("pl:103", 5_000 + StreamOnce.WARY_MS - 1); assertTrue(s.wary(5_000 + StreamOnce.WARY_MS + 60_000))
        // l'altra TV ha smesso di guardare: il pannello dice sì e da lì si riparte subito, e per quel canale non si richiede
        s.ok("pl:104", 700_000); assertFalse(s.wary(700_100)); assertFalse(s.need("pl:104", 700_100))
        // quante volte una TV oltre il limite tocca il fornitore premendo OK su dieci canali, uno ogni 5 secondi: una, non dieci
        val t = StreamOnce(); var touched = 0
        for (i in 0 until 10) { val now = 10_000L + i * 5_000; if (!t.wary(now)) touched++; t.no("pl:$i", now + 300) }
        assertTrue(touched == 1)
    }

    /** 4.1.29: uscito con Home, o lettore che si è arreso: intanto un'altra TV può aver preso il posto, quindi si richiede */
    @Test fun lasciatoIlPostoSiRichiede() {
        val s = StreamOnce(); s.ok("pl:101", 1_000); s.forget()
        assertTrue(s.need("pl:101", 1_100)); assertFalse("non è un no: il canale parte subito", s.wary(1_100))
        s.no("pl:101", 2_000); s.forget(); assertTrue("il no resta", s.wary(2_100))
    }

    /**
     * 29 dicembre 2026: il «sì» vale solo mentre la visione continua. Prima chi tornava ai menu e riapriva lo stesso canale entro due minuti non
     * chiedeva più, anche se intanto un'altra TV aveva preso il posto: in due con un abbonamento da uno. Lo stesso giro di [Pulse.zitta]
     */
    @Test fun ilSiFinisceConLaVisione() {
        val s = StreamOnce(); val v = Voce(); val elenco = Any(); val pieno = Any(); val vlc = Any()
        fun zitta(chi: Any, continua: Boolean = false) { if (v.lascia(chi) && !continua) s.forget() }
        v.prende(elenco); s.ok("pl:101", 1_000)
        zitta(elenco, continua = true); assertFalse("anteprima chiusa per aprire lo stesso canale a schermo intero", s.need("pl:101", 1_200))
        v.prende(pieno); v.prende(vlc); zitta(pieno); assertFalse("passaggio a VLC: si guarda ancora", s.need("pl:101", 9_000))
        v.prende(pieno); zitta(vlc); assertFalse("e ritorno", s.need("pl:101", 20_000))
        zitta(pieno); assertTrue("tornato ai menu: si richiede, anche subito", s.need("pl:101", 20_100)); assertFalse("ma il canale parte subito", s.wary(20_100))
        // l'anteprima che si allarga con lo stesso lettore: lo schermo intero prende la parola prima che l'elenco la lasci
        s.ok("pl:101", 30_000); v.prende(elenco); v.prende(pieno); zitta(elenco); assertFalse(s.need("pl:101", 30_100))
        // e le righe vere fanno così
        fun src(n: String) = java.io.File("src/main/java/com/kairos/xc/$n.kt").readText()
        assertTrue(src("Pulse").contains("        if (!voce.lascia(chi)) return\n        if (!continua) Limite.forget()\n"))
        assertEquals("solo l'anteprima che si apre a schermo intero", 1, src("LiveActivity").split("stopVideo(continua = fromPv)").size - 1)
        for (n in listOf("PlayerActivity", "VlcActivity")) assertFalse(n, src(n).contains("continua = "))
    }

    /** il pannello, quando dice sì, segna subito la TV in visione: chi non ne ha fatto niente glielo dice, e una volta sola */
    @Test fun unSiNonUsatoSiRestituisce() {
        val s = StreamOnce(); assertFalse("mai chiesto", s.forget())
        s.segna(); assertTrue(s.forget()); assertFalse("già detto", s.forget())
        // dietro «linea già in uso»: ogni tentativo chiede, ha un sì e il fornitore rifiuta
        for (i in 0 until 3) { s.segna(); s.ok("pl:101", i * 15_000L); assertTrue(s.forget()) }
        val p = java.io.File("src/main/java/com/kairos/xc/Panel.kt").readText().substringAfter("fun permesso(").substringBefore("\n    }\n")
        assertTrue("vale per ogni domanda, anche dei film", p.contains("if (no == null) Limite.segna()")); assertTrue("e se la risposta si è persa", p.contains("catch (_: Exception) { Limite.segna();"))
        for (f in listOf("PlayerActivity", "VlcActivity")) assertTrue(f, java.io.File("src/main/java/com/kairos/xc/$f.kt").readText().substringAfter("private fun standDown() {").substringBefore("\n    }\n")
            .contains("if (annuncio.basta()) Pulse.watch(null) else if (preso) Pulse.libera()"))
    }

    @Test fun areaRiservataSempre() {
        val s = StreamOnce(); s.ok("", 1_000)
        assertTrue(s.need("", 1_001))
    }
}
