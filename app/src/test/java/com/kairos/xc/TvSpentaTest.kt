package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.29: TV spenta con la chiavetta accesa: la visione si ferma solo quando è sicuro, dopo 3 minuti veri; altrimenti solo la riga ([TvSpenta]) */
class TvSpentaTest {
    /** l'orologio della TV, che è accesa da un pezzo */
    private fun ms(secondi: Int): Long = (10_000L + secondi) * 1_000L
    private val N = TvSpenta.NIENTE; private val F = TvSpenta.FERMA; private val R = TvSpenta.RIPARTE; private val D = TvSpenta.DUBBIO

    /** un giro ogni 15 secondi da [a] a [b] (secondi): che cosa succede e quando */
    private fun TvSpenta.giri(a: Int, b: Int, visione: Boolean = true, altrove: Boolean = false, soloAudio: Boolean = false): List<Pair<Int, Int>> =
        (a..b step 15).mapNotNull { t -> passo(ms(t), visione, altrove, soloAudio).takeIf { it != N }?.let { t to it } }
    private fun acceso(credibile: Boolean = true) = TvSpenta(credibile).apply { hdmi(true); schermo(true) }

    /** la regola che viene prima di tutto: con un segnale solo il canale non si ferma, nemmeno dopo ore. Parte una riga, una volta */
    @Test fun unSegnaleSoloNonFermaMai() {
        val h = acceso(); h.hdmi(false)
        assertEquals("HDMI staccato, immagine forse a video", listOf(180 to D), h.giri(0, 6 * 3_600)); assertFalse(h.ferma)
        assertEquals("HDMI staccato da 3 minuti, lo schermo non risulta spento", h.perche())
        val s = acceso(); s.schermo(false)
        assertEquals("schermo spento a dispositivo sveglio", listOf(180 to D), s.giri(0, 6 * 3_600)); assertFalse(s.ferma)
        assertEquals("schermo spento da 3 minuti, dispositivo sveglio", s.perche())
        h.hdmi(true); assertEquals("tornato: niente da far ripartire", N, h.passo(ms(30_000), true))
        h.hdmi(false); assertEquals("la volta dopo un'altra riga", listOf(30_195 to D), h.giri(30_015, 40_000))
    }

    @Test fun schermoSpentoEInStandbyFermaEAlRitornoRiparte() {
        val t = acceso(); assertEquals(emptyList<Any>(), t.giri(0, 600))
        t.schermo(false, standby = true)
        assertEquals("tre minuti di fila, una volta sola", listOf(780 to F), t.giri(600, 3_600)); assertTrue(t.ferma)
        assertEquals("schermo spento da 3 minuti, dispositivo in standby", t.perche())
        t.schermo(true); assertEquals(R, t.passo(ms(3_700), true)); assertFalse(t.ferma)
        assertEquals("poi va e basta", emptyList<Any>(), t.giri(3_700, 5_000))
    }

    @Test fun schermoSpentoEHdmiStaccatoFerma() {
        val t = acceso(); t.hdmi(false); t.schermo(false)
        assertEquals(listOf(180 to F), t.giri(0, 900)); assertEquals("schermo spento e HDMI staccato da 3 minuti", t.perche())
        t.hdmi(true); assertEquals("un segnale dei due è tornato: non è più sicuro", R, t.passo(ms(901), true))
    }

    /** i tre minuti sono tutti di segnale sicuro: quelli passati nel dubbio non valgono */
    @Test fun ilContoParteQuandoDiventaSicuro() {
        val t = acceso(); t.hdmi(false); assertEquals(listOf(180 to D), t.giri(0, 600))
        t.schermo(false); assertEquals(listOf(795 to F), t.giri(615, 1_200))
        val u = acceso(); u.schermo(false, standby = true); u.giri(0, 170); u.schermo(false, standby = false)
        assertEquals("sveglio un attimo: il conto riparte", listOf(190 to D), u.giri(175, 190))
        u.schermo(false, standby = true); assertEquals(listOf(375 to F), u.giri(195, 900))
    }

    @Test fun seAndroidNonLoDiceNonConta() {
        val t = acceso(); t.schermo(false, standby = true); t.giri(0, 170)
        t.schermo(null); assertEquals(emptyList<Any>(), t.giri(175, 3_600))
        val u = TvSpenta(false); u.schermo(null); u.schermo(false, standby = true)
        assertEquals("mai visto acceso", emptyList<Any>(), u.giri(0, 3_600))
    }

    @Test fun unBucoBreveNonFermaNiente() {
        val t = acceso()
        for (i in 0..20) { // amplificatore che si riaggancia, cambio di uscita: via per due minuti e mezzo, poi torna
            val a = i * 300
            t.hdmi(false); t.schermo(false, standby = true); assertEquals(emptyList<Any>(), t.giri(a, a + 150))
            t.hdmi(true); t.schermo(true); assertEquals(N, t.passo(ms(a + 160), true))
        }
    }

    /** telefono, TV con l'app dentro, box che non lo segnala: l'HDMI risulta staccato da sempre, o non risulta proprio */
    @Test fun chiNonLoSegnalaNonVieneMaiFermato() {
        val t = TvSpenta(true)
        assertEquals(emptyList<Any>(), t.giri(0, 7_200))
        t.hdmi(false); t.schermo(false, standby = true); assertEquals("staccato da prima: non è un passaggio", emptyList<Any>(), t.giri(7_200, 14_400))
        assertEquals("un segnale non vero non conta", emptyList<Any>(), acceso(credibile = false).apply { hdmi(false) }.giri(0, 7_200))
        assertEquals("e non rende sicuro l'altro", listOf(180 to D), acceso(credibile = false).apply { hdmi(false); schermo(false) }.giri(0, 7_200))
    }

    @Test fun unTastoDopoLoStaccoDiceCheCeQualcuno() {
        val t = acceso(); t.hdmi(false)
        assertEquals(emptyList<Any>(), t.giri(0, 120)); t.tasto(ms(121))
        assertEquals("nemmeno la riga", emptyList<Any>(), t.giri(135, 7_200)); assertTrue("prima della riga non è una smentita", t.credibile)
        t.hdmi(true); t.hdmi(false)
        assertEquals("lo stacco dopo è un altro", 1, t.giri(7_215, 7_500).size)
        val s = acceso(); s.schermo(false, standby = true); s.giri(0, 120); s.tasto(ms(121)); assertEquals(emptyList<Any>(), s.giri(135, 7_200))
    }

    /** ferma per errore: un tasto basta a riprendere, e per quello stacco non ci si ferma più */
    @Test fun unTastoAVisioneFermaFaRipartire() {
        val t = acceso(); t.schermo(false, standby = true); t.giri(0, 180); assertTrue(t.ferma)
        t.tasto(ms(200)); assertEquals("subito", R, t.passo(ms(200), true)); assertEquals(emptyList<Any>(), t.giri(201, 7_200))
    }

    /** la TV era accesa: dopo la riga il cliente usa il telecomando e l'HDMI non torna. Su questo dispositivo quel segnale non si usa più */
    @Test fun seLHdmiMentivaLaRigaNonPartePiu() {
        val t = acceso(); t.hdmi(false); assertEquals(listOf(180 to D), t.giri(0, 180))
        t.tasto(ms(200)); assertEquals(N, t.passo(ms(200), true))
        t.tasto(ms(250)); assertTrue(t.credibile); t.passo(ms(261), true); assertFalse("un secondo tasto non allunga la prova", t.credibile)
        t.hdmi(true); t.hdmi(false); assertEquals(emptyList<Any>(), t.giri(300, 7_200))
    }

    /** il tasto del telecomando accende anche la TV: l'HDMI torna qualche secondo dopo, il segnale era vero */
    @Test fun ilTastoCheAccendeLaTvNonESmentita() {
        val t = acceso(); t.hdmi(false); t.giri(0, 180)
        t.tasto(ms(200)); t.passo(ms(200), true); t.hdmi(true)
        t.passo(ms(300), true); assertTrue(t.credibile)
        t.hdmi(false); assertEquals("la sera dopo funziona ancora", listOf(580 to D), t.giri(400, 700))
    }

    @Test fun cuffieRadioEMenu() {
        fun spento() = acceso().apply { hdmi(false); schermo(false, standby = true) }
        assertEquals("audio nelle cuffie", emptyList<Any>(), spento().giri(0, 3_600, altrove = true))
        assertEquals("radio a schermo spento", emptyList<Any>(), spento().giri(0, 3_600, soloAudio = true))
        assertEquals("nei menu non c'è niente da fermare", emptyList<Any>(), spento().giri(0, 3_600, visione = false))
    }

    @Test fun rientrandoNellAppSiRicominciaDaCapo() {
        val t = acceso(); t.schermo(false, standby = true); t.giri(0, 180); assertTrue(t.ferma)
        t.riapri(); t.hdmi(false); t.schermo(true); assertFalse(t.ferma)
        assertEquals(emptyList<Any>(), t.giri(200, 3_600))
    }

    @Test fun diChiCiSiFida() {
        assertTrue("chiavetta", TvSpenta.fidati("4", altoparlante = true)); assertTrue(TvSpenta.fidati("playback_device", true)); assertTrue(TvSpenta.fidati("4,5", false))
        assertFalse("TV: quell'HDMI è la soundbar", TvSpenta.fidati("0", false)); assertFalse(TvSpenta.fidati("tv", false)); assertFalse(TvSpenta.fidati("0,5", false))
        assertFalse("non dice che cos'è e ha un altoparlante", TvSpenta.fidati("", true)); assertTrue(TvSpenta.fidati(" ", false))
    }

    @Test fun laScrittaDiceCheCosaFare() { assertTrue(TvSpenta.TESTO.contains("Premi un tasto")); assertFalse(Unavail.screen(true, TvSpenta.TESTO)) }

    /** le schermate: ogni tasto arriva alla regola (il lettore normale ne gestisce alcuni per conto suo), e uscendo il «vado via» parte una volta */
    @Test fun leSchermateLoChiamano() {
        fun src(n: String) = java.io.File("src/main/java/com/kairos/xc/$n.kt").readText()
        for ((n, k) in listOf("BaseActivity" to "android.view.KeyEvent", "PlayerActivity" to "KeyEvent"))
            assertTrue(n, src(n).substringAfter("override fun dispatchKeyEvent(event: $k): Boolean {\n").trimStart().startsWith("if (TvGuardia.tasto(event)) return true"))
        for (n in listOf("PlayerActivity", "VlcActivity", "LiveActivity")) assertTrue(n, src(n).contains("override fun onTv(spenta: Boolean)"))
        for (n in listOf("PlayerActivity", "VlcActivity", "LiveActivity")) assertTrue("$n: le radio non si fermano", src(n).contains("override fun soloAudio(): Boolean"))
        assertTrue(src("App").contains("TvGuardia.foreground(true)")); assertTrue(src("App").contains("TvGuardia.foreground(false); Pulse.foreground(false)"))
        assertTrue(src("Pulse").contains("if (era && !left) gone()"))
        assertTrue("anche a schermata in pausa", src("TvGuardia").contains("App.viewing() || Pulse.watching != null"))
        // un segnale non sicuro scrive la riga e basta: niente [BaseActivity.onTv], niente «vado via»
        val dubbio = src("TvGuardia").lines().single { it.trim().startsWith("TvSpenta.DUBBIO ->") }
        assertTrue(dubbio.contains("riga(TvSpenta.RIGA_DUBBIO, r.perche(), Pulse.watching)")); assertFalse(dubbio.contains("onTv")); assertFalse(dubbio.contains("Pulse.tv"))
    }
}
