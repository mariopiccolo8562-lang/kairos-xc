package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 4.1.29: davanti a una scritta il pannello non deve vedere «sta guardando» */
class AnnuncioTest {
    @Test fun siArrendePoiLImmagineTorna() {
        val a = Annuncio<String>()
        assertEquals("canale 1", a.dice("canale 1"))
        assertNull("sta guardando: niente da ridire", a.riparte())
        assertTrue("si arrende: lo si dice", a.basta()); assertFalse("una volta sola", a.basta())
        assertEquals("torna l'immagine", "canale 1", a.riparte())
        assertNull(a.riparte())
    }

    /** la guida TV arriva mentre c'è la scritta: non deve rimettere il cliente «in visione» */
    @Test fun laGuidaDavantiAllaScrittaNonRiannuncia() {
        val a = Annuncio<String>()
        a.dice("canale 1"); a.basta()
        assertNull(a.dice("canale 1 · Telegiornale")); assertTrue(a.zitto)
        assertEquals("con il titolo nuovo", "canale 1 · Telegiornale", a.riparte())
    }

    /** il sì del pannello arriva dopo che il canale si è già arreso */
    @Test fun ilSiArrivaTardi() {
        val a = Annuncio<String>()
        assertNull(a.dice("canale 1", arreso = true))
        assertEquals("canale 1", a.riparte())
    }

    @Test fun canaleNuovoNonRidiceQuelloPrima() {
        val a = Annuncio<String>()
        a.dice("canale 1"); a.basta(); a.nuovo()
        assertNull("il canale nuovo si annuncia da sé", a.riparte())
        assertEquals("canale 2", a.dice("canale 2"))
    }

    /** arreso senza aver mai detto niente (il pannello non aveva ancora risposto) */
    @Test fun maiAnnunciato() { val a = Annuncio<String>(); a.basta(); assertNull(a.riparte()); assertFalse(a.zitto) }

    /** nelle due schermate del lettore si parla al pannello solo passando di qui: niente «sta guardando» detto da un'altra strada */
    @Test fun nessunaStradaSaltaLAnnuncio() {
        for (f in listOf("PlayerActivity", "VlcActivity")) {
            val s = File("src/main/java/com/kairos/xc/$f.kt").readText()
            val dirette = Regex("Pulse\\.watch\\((?!null\\))").findAll(s).count()
            assertEquals("$f: un solo punto dice al pannello che cosa si guarda", 1, dirette)
        }
    }

    /** il messaggio al cliente non porta mai il motivo tecnico (dentro c'era il nome del server) */
    @Test fun nienteMotivoTecnicoNelMessaggio() {
        for (f in listOf("PlayerActivity", "VlcActivity"))
            for (l in File("src/main/java/com/kairos/xc/$f.kt").readLines()) if (l.contains("showMsg(") || l.contains("showInfo("))
                assertFalse(l.trim(), l.contains("(\$err)") || l.contains("\$why\"") && !l.contains("capStop"))
    }
}
