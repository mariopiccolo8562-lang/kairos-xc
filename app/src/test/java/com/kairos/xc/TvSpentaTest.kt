package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.29: TV spenta con la chiavetta accesa: la visione si ferma dopo 3 minuti veri e riparte da sola ([TvSpenta]) */
class TvSpentaTest {
    /** l'orologio della TV, che è accesa da un pezzo */
    private fun ms(secondi: Int): Long = (10_000L + secondi) * 1_000L
    private val N = TvSpenta.NIENTE; private val F = TvSpenta.FERMA; private val R = TvSpenta.RIPARTE

    /** un giro ogni 15 secondi da [a] a [b] (secondi): che cosa succede e quando */
    private fun TvSpenta.giri(a: Int, b: Int, visione: Boolean = true, altrove: Boolean = false, soloAudio: Boolean = false): List<Pair<Int, Int>> =
        (a..b step 15).mapNotNull { t -> passo(ms(t), visione, altrove, soloAudio).takeIf { it != N }?.let { t to it } }
    private fun acceso(credibile: Boolean = true) = TvSpenta(credibile).apply { hdmi(true); schermo(true) }

    @Test fun hdmiStaccatoTreMinutiFermaEAlRitornoRiparte() {
        val t = acceso(); assertEquals(emptyList<Any>(), t.giri(0, 600))
        t.hdmi(false)
        assertEquals("tre minuti di fila, una volta sola", listOf(780 to F), t.giri(600, 3_600)); assertTrue(t.ferma)
        t.hdmi(true); assertEquals(R, t.passo(ms(3_700), true)); assertFalse(t.ferma)
        assertEquals("poi va e basta", emptyList<Any>(), t.giri(3_700, 5_000))
    }

    @Test fun schermoSpentoTreMinuti() {
        val t = TvSpenta(false).apply { schermo(true) }
        t.schermo(false); assertEquals(listOf(180 to F), t.giri(0, 900)); assertEquals("schermo spento da 3 minuti", t.perche())
        t.schermo(true); assertEquals(R, t.passo(ms(901), true))
    }

    @Test fun unBucoBreveNonFermaNiente() {
        val t = acceso()
        for (i in 0..20) { // amplificatore che si riaggancia, cambio di uscita: via per due minuti e mezzo, poi torna
            val a = i * 300
            t.hdmi(false); assertEquals(emptyList<Any>(), t.giri(a, a + 150)); t.hdmi(true); assertEquals(N, t.passo(ms(a + 160), true))
        }
    }

    /** telefono, TV con l'app dentro, box che non lo segnala: l'HDMI risulta staccato da sempre, o non risulta proprio */
    @Test fun chiNonLoSegnalaNonVieneMaiFermato() {
        val t = TvSpenta(true)
        assertEquals(emptyList<Any>(), t.giri(0, 7_200))
        t.hdmi(false); t.schermo(false); assertEquals("staccato da prima: non è un passaggio", emptyList<Any>(), t.giri(7_200, 14_400))
        assertEquals("un segnale non vero non conta", emptyList<Any>(), acceso(credibile = false).apply { hdmi(false) }.giri(0, 7_200))
    }

    @Test fun unTastoDopoLoStaccoDiceCheCeQualcuno() {
        val t = acceso(); t.hdmi(false)
        assertEquals(emptyList<Any>(), t.giri(0, 120)); t.tasto(ms(121))
        assertEquals(emptyList<Any>(), t.giri(135, 7_200))
        t.hdmi(true); t.hdmi(false)
        assertEquals("lo stacco dopo è un altro", 1, t.giri(7_215, 7_500).size)
    }

    /** la TV era accesa: il cliente preme un tasto, si riparte, e quel segnale su questo dispositivo non si usa più */
    @Test fun seLHdmiMentivaNonSuccedePiu() {
        val t = acceso(); t.hdmi(false); assertEquals(1, t.giri(0, 180).size)
        t.tasto(ms(200)); assertEquals("subito", R, t.passo(ms(200), true))
        assertTrue(t.credibile); t.passo(ms(261), true); assertFalse(t.credibile)
        t.hdmi(true); t.hdmi(false); assertEquals(emptyList<Any>(), t.giri(300, 7_200))
    }

    /** il tasto del telecomando accende anche la TV: l'HDMI torna qualche secondo dopo, il segnale era vero */
    @Test fun ilTastoCheAccendeLaTvNonESmentita() {
        val t = acceso(); t.hdmi(false); t.giri(0, 180)
        t.tasto(ms(200)); assertEquals(R, t.passo(ms(200), true)); t.hdmi(true)
        t.passo(ms(300), true); assertTrue(t.credibile)
        t.hdmi(false); assertEquals("la sera dopo funziona ancora", 1, t.giri(400, 700).size)
    }

    @Test fun cuffieRadioEMenu() {
        val c = acceso(); c.hdmi(false); assertEquals("audio nelle cuffie", emptyList<Any>(), c.giri(0, 3_600, altrove = true))
        val r = acceso(); r.schermo(false); assertEquals("radio a schermo spento", emptyList<Any>(), r.giri(0, 3_600, soloAudio = true))
        val m = acceso(); m.hdmi(false); assertEquals("nei menu non c'è niente da fermare", emptyList<Any>(), m.giri(0, 3_600, visione = false))
    }

    @Test fun rientrandoNellAppSiRicominciaDaCapo() {
        val t = acceso(); t.hdmi(false); t.giri(0, 180); assertTrue(t.ferma)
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
        assertTrue(src("App").contains("TvGuardia.foreground(true)")); assertTrue(src("App").contains("TvGuardia.foreground(false); Pulse.foreground(false)"))
        assertTrue(src("Pulse").contains("if (era && !left) gone()"))
    }
}
