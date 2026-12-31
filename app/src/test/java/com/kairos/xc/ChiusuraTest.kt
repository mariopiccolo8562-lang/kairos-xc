package com.kairos.xc

import android.app.ApplicationExitInfo as A
import org.junit.Assert.*
import org.junit.Test

/** Perché l'app si è chiusa (4.1.39). Dati finti. */
class ChiusuraTest {
    private fun v(t: Long = 1_000_000L, davanti: Boolean = true, acceso: Boolean = true, boot: Int = 7, bootAt: Long = 0L, ver: Int = 40139, libera: Long = 90, riserva: Boolean = false, k: String = "live", minuti: Long = 52) =
        Chiusura.Vita(t, 321, davanti, acceso, boot, bootAt, ver, libera, 1_470, riserva, k, "Canale Finto", minuti)

    @Test fun siScriveSoloSeEraInUso() {
        assertTrue(Chiusura.strana(v(), 7, 0L, 40139))
        assertFalse("in sfondo", Chiusura.strana(v(davanti = false), 7, 0L, 40139))
        assertFalse("schermo spento", Chiusura.strana(v(acceso = false), 7, 0L, 40139))
        assertFalse("dispositivo riacceso", Chiusura.strana(v(), 8, 0L, 40139))
        assertFalse("aggiornata", Chiusura.strana(v(), 7, 0L, 40140))
        // senza il numero dell'avvio conta l'ora in cui si è acceso
        assertTrue(Chiusura.strana(v(boot = -1, bootAt = 5_000L), -1, 6_000L, 40139)); assertFalse(Chiusura.strana(v(boot = -1, bootAt = 5_000L), -1, 900_000L, 40139))
    }

    @Test fun laRigaDiAndroidDevEssereLaSua() {
        val l = listOf(Chiusura.Uscita(3, 0, 1_010_000L, 321), Chiusura.Uscita(5, 11, 1_011_000L, 999), Chiusura.Uscita(6, 0, 100L, 321))
        assertEquals(3, Chiusura.sua(v(), l)!!.motivo); assertNull(Chiusura.sua(v(), emptyList()))
    }

    @Test fun motivi() {
        fun m(r: Int, s: Int = 0) = Chiusura.motivo(Chiusura.Uscita(r, s, 0L, 1))
        assertTrue(m(A.REASON_LOW_MEMORY)!!.contains("(memoria)")); assertTrue(m(A.REASON_CRASH_NATIVE, 11)!!.contains("segnale 11 (crash)")); assertTrue(m(A.REASON_ANR)!!.contains("(crash)"))
        assertFalse("segnale 9: non si sa, non si inventa", m(A.REASON_SIGNALED, 9)!!.contains("("))
        for (r in listOf(A.REASON_EXIT_SELF, A.REASON_USER_REQUESTED, A.REASON_USER_STOPPED, A.REASON_PERMISSION_CHANGE)) assertNull(m(r))
        assertEquals("", Chiusura.motivo(null))
        assertNull("il cliente ha dato il permesso", Chiusura.motivo(Chiusura.Uscita(A.REASON_OTHER, 0, 0L, 1, "REQUEST_INSTALL_PACKAGES changed.")))
        assertEquals("chiusa dal sistema, motivo 13: too much cpu", Chiusura.motivo(Chiusura.Uscita(A.REASON_OTHER, 0, 0L, 1, "too much cpu 10.0.0.1")))
        assertEquals("crash", Chiusura.tipo(m(A.REASON_CRASH_NATIVE, 11)!!)); assertEquals("killed", Chiusura.tipo(m(A.REASON_LOW_MEMORY)!!)); assertEquals("killed", Chiusura.tipo(""))
    }

    @Test fun testo() {
        assertEquals("memoria libera: 90 MB su 1470 · guardava da 52 min", Chiusura.testo(v(), ""))
        val t = Chiusura.testo(v(riserva = true), "chiusa da Android (memoria)")
        assertTrue(t, t.length <= 120 && t.contains("(sistema in riserva)") && t.contains("(memoria)")); assertTrue(Chiusura.testo(v(k = ""), "").endsWith("nei menu"))
        // il motivo ci sta sempre tutto, anche il più lungo
        assertTrue(Chiusura.testo(v(libera = 1_234, riserva = true), Chiusura.motivo(Chiusura.Uscita(A.REASON_CRASH_NATIVE, 11, 0L, 1))!!).contains("(crash)"))
    }

    @Test fun maiIlTestoDellErrore() {
        val t = Chiusura.errore(RuntimeException("http://server.esempio:8080/live", IllegalStateException("http://server.esempio:8080/x")))
        assertTrue(t, t.startsWith("errore interno · IllegalStateException @ ")); assertFalse(t.contains("esempio"))
    }
}
