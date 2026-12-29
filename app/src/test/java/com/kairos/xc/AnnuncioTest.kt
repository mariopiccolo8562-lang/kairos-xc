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

    /** la schermata che si chiude dopo che la nuova è partita non cancella quello che la nuova ha detto */
    @Test fun chiSiChiudeNonZittisceChiHaAperto() {
        val v = Voce(); val lettore = Any(); val vlc = Any()
        v.prende(lettore); v.prende(vlc)
        assertFalse("il lettore normale si chiude: in VLC si guarda ancora", v.lascia(lettore))
        assertTrue("VLC si chiude: non si guarda più niente", v.lascia(vlc))
        assertTrue("due uscite di fila", v.lascia(vlc)); assertTrue("nessuno parlava", v.lascia(lettore))
        v.prende(vlc); v.prende(lettore)
        assertFalse("e tornando indietro lo stesso", v.lascia(vlc)); assertTrue(v.lascia(lettore))
    }

    private fun src(n: String) = File("src/main/java/com/kairos/xc/$n.kt").readText()

    /** uscendo si passa sempre di lì, e VLC prende la parola prima di dire che cosa si guarda */
    @Test fun leSchermateChiedonoLaParola() {
        for (n in listOf("PlayerActivity", "VlcActivity")) {
            assertTrue(n, src(n).substringAfter("private fun chiudi() {").substringBefore("\n    }").contains("Pulse.zitta(this)"))
            assertFalse("$n: le statistiche passano da [Pulse.parla]", src(n).contains("Pulse.stats = "))
        }
        val vlc = src("VlcActivity").substringAfter("override fun onCreate(")
        assertTrue(vlc.indexOf("Pulse.parla(this)") in 1 until vlc.indexOf("announceNow()"))
        val torna = src("PlayerActivity").substringAfter("if (vlcFailed) {").substringBefore("else if (live)")
        assertTrue("VLC non ce l'ha fatta: davanti alla scritta nessuno guarda", torna.contains("Pulse.watch(null)"))
        assertFalse("il riquadro cancella solo il suo", src("LiveActivity").contains("Pulse.watch(null)"))
    }

    /** i tentativi da soli dietro «linea già in uso» non sono «sta guardando»: lo si dice quando il canale va */
    @Test fun dietroLaScrittaDellaLineaOccupataNonSiGuarda() {
        assertTrue(src("PlayerActivity").contains("arreso: Boolean = gaveUp || occupata.scritta ||"))
        val l = src("LiveActivity")
        assertTrue(l.contains("if (pvLinea.scritta) pvSay = w else Pulse.watch(w)"))
        assertEquals("quando la linea si libera, o il guaio è un altro", 2, Regex("seatOff\\(\\); pvDice\\(\\)").findAll(l).count())
        val a = Annuncio<String>()
        a.nuovo(); assertNull("riprova da sola", a.dice("canale 1", arreso = true)); assertTrue("il posto è lasciato: la prossima volta si richiede", a.zitto)
        assertEquals("l'immagine torna", "canale 1", a.riparte())
    }

    /** il riquadro che si ferma lascia il posto, e prima di riprovare da solo lo richiede */
    @Test fun ilRiquadroFermoLasciaIlPosto() {
        val l = src("LiveActivity")
        assertTrue(l.substringAfter("private fun pvEnd(").substringBefore("\n    }").contains("Limite.forget()"))
        assertTrue(l.contains("val first = Limite.wary() || (linea && Panel.streamLimited())"))
        assertFalse("lo schermo intero conta sul sì già avuto", l.substringAfter("private fun stopVideo() {").substringBefore("\n    }").contains("Limite.forget"))
    }
}
