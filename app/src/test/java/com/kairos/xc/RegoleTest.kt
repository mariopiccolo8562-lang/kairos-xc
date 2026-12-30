package com.kairos.xc

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 4.1.31: i numeri che il pannello può cambiare senza un'app nuova, e il ritorno da soli a quelli di prima */
class RegoleTest {
    private class C : Regole.Casa { override var now = ""; override var before = ""; override var next = ""; override var at = 0L; override var bad = ""; override var count = "" }
    private lateinit var c: C
    private var t = 1_000_000_000L
    @Before fun su() { c = C(); Regole.start(c, 1, t) }
    @After fun giu() { Regole.reset(C()); Regole.casa = null }
    private fun set(v: Int, vararg r: Pair<String, Any>) = JSONObject().put("v", v).put("r", JSONObject(r.toMap()))

    @Test fun senzaRegole_iNumeriDella4129() {
        assertEquals(listOf(3, 4, 6, 10, 4, 3, 5, 4), listOf(Fermo.ASK_SEC, Fermo.FIRST_SEC, Fermo.SEC, Modo.FREEZE_SEC, FreezeCap.FREEZE_SEC, GiveUp.MAX, Riapri.PLAIN_TRIES, Vero.REFUSED_N))
        assertEquals(listOf(60_000L, 40_000L, 6_000L, 3_000L, 5_000L, 2_000L, 7_000L, 10_000L, 8_000L), listOf(Fermo.REST_MS, Fermo.SLOT_MS, FermoFmt.LATE_MS, Nero.ASK_MS, Nero.GO_MS, Nero.MORE_MS, Nero.DOUBT_MS, Nero.SLOW_MS, Nero.LAST_MS))
        assertEquals(listOf(6_000L, 12_000L, 30_000L, 15_000L, 25_000L, 10_000L, 1_500L, 1_000L, 20_000L, 2_500L), listOf(StartCap.OTHER_MS, StartCap.CAP_MS, GiveUp.DELAY_MS, Modo.waitMs("hls"), Modo.waitMs("ts"), Modo.DEAD_MS, Riapri.PLAIN_STEP_MS, Vero.OPEN_GAP_MS, Vero.REFUSED_MS, SmartDns.WAIT_MS))
        fun b(m: Int, tiny: Boolean) = Modo.buf(m, tiny).let { listOf(it.min, it.max, it.start, it.rebuffer, it.mb, it.back) }
        assertEquals(listOf(10_000, 12_000, 2_500, 5_000, 24, 0), b(Modo.MIRKO, false)); assertEquals(listOf(8_000, 25_000, 1_500, 3_000, 32, 0), b(Modo.MAX, false)); assertEquals(listOf(6_000, 18_000, 1_000, 2_500, 16, 0), b(Modo.MAX, true))
        assertEquals("0", Regole.tell())
    }
    @Test fun iNumeriDellAppStannoNeiLoroLimiti() {
        assertEquals("nomi doppi", Reg.values().size, Reg.values().map { it.id }.toSet().size); for (r in Reg.values()) assertTrue(r.id, r.def in r.min..r.max)
        assertTrue(Regole.ok(LongArray(Reg.values().size) { Reg.values()[it].def }))
    }
    @Test fun arrivano_eValgonoSubitoNeiMenu() {
        Regole.arrive(set(3, "nero.go" to 4000, "fermo.first" to 5), false, t)
        assertEquals(4_000L, Nero.GO_MS); assertEquals(5, Fermo.FIRST_SEC); assertEquals("le altre restano", 7_000L, Nero.DOUBT_MS); assertEquals(3, Regole.ver); assertEquals("3", Regole.tell())
        Regole.start(c, 1, t + 5); assertEquals("anche dopo un riavvio", 4_000L, Nero.GO_MS)
        Regole.arrive(set(0), false, t + 9); assertEquals("versione 0 = quelle dell'app", 5_000L, Nero.GO_MS); assertEquals("", c.now); assertEquals("0", Regole.tell())
    }
    @Test fun maiMentreSiGuarda() {
        Regole.arrive(set(3, "nero.go" to 4000), true, t); assertEquals(5_000L, Nero.GO_MS); assertFalse(Regole.apply(true, t)); assertTrue(Regole.apply(false, t)); assertEquals(4_000L, Nero.GO_MS); assertFalse(Regole.apply(false, t))
        Regole.arrive(set(4, "nero.go" to 6000), true, t); Regole.arrive(set(3, "nero.go" to 4000), true, t); assertFalse("il pannello ha cambiato idea", Regole.apply(false, t)); assertEquals(3, Regole.ver)
    }
    @Test fun numeriSbagliati_siRifiutaTutto() {
        for ((i, r) in listOf(set(5, "nero.go" to 100), set(6, "nero.go" to "4000"), set(7, "nero.go" to 4000.5), set(8, "nero.go" to 8000), set(9, "mt.start" to 6000), set(10, "mt.max" to 7000), set(11, "cap.stop" to 10000, "cap.other" to 11000),
            set(12, "fermo.first" to 7), set(13, "nero.go" to 4000, "fermo.ask" to 99)).withIndex()) { Regole.arrive(r, false, t); assertEquals("$i", 0, Regole.ver); assertEquals("$i", 5_000L, Nero.GO_MS) }
        assertEquals("0|11:non valida,12:non valida,13:non valida", Regole.tell())
        Regole.arrive(null, false, t); Regole.arrive(JSONObject(), false, t); Regole.arrive(JSONObject("{\"v\":20,\"r\":5}"), false, t); assertEquals(0, Regole.ver)
        assertNotNull("un nome di un'app più nuova si salta", Regole.read(set(2, "cosa.nuova" to "x"))); assertNull(Regole.read(null))
    }
    @Test fun dueAvviiAndatiMale_siTornaIndietro() {
        Regole.arrive(set(3, "nero.go" to 4000), false, t); Regole.arrive(set(4, "nero.go" to 6000), false, t + 10)
        assertFalse(Regole.start(c, 1, t + 20)); assertEquals(6_000L, Nero.GO_MS)
        assertFalse(Regole.start(c, 2, t + 25)); assertEquals("un avvio solo non riuscito può essere un caso: chiavetta staccata appena aperta l'app", 6_000L, Nero.GO_MS)
        assertTrue(Regole.start(c, 3, t + 30)); assertEquals("quelle di prima", 4_000L, Nero.GO_MS); assertEquals("3|4:avvio", Regole.tell())
        assertFalse("il conto è ripartito: hanno la loro occasione", Regole.start(c, 2, t + 35)); assertEquals(3, Regole.ver)
        Regole.arrive(set(4, "nero.go" to 6000), false, t + 40); assertEquals("qui non tornano più", 3, Regole.ver)
        assertTrue(Regole.start(c, 3, t + 50)); assertEquals("anche quelle: si resta con i numeri dell'app", 0, Regole.ver); assertEquals(5_000L, Nero.GO_MS)
        Regole.arrive(set(5, "nero.go" to 6000), false, t); Regole.start(c, 3, t + Regole.Prova.NEW_MS + 1); assertEquals("dopo un giorno non è colpa loro", 5, Regole.ver)
        Regole.start(c, 3, t - 5_000); assertEquals("orologio della TV indietro: non si sa", 5, Regole.ver)
    }
    @Test fun blocchiMoltiDiPiù_loDiceAlPannello_eNonTornaDaSola() {
        assertFalse(Regole.viewed(7_200, 2, t)) // prima: 1 all'ora
        Regole.arrive(set(3, "nero.go" to 4000), false, t)
        assertFalse("mezz'ora ancora no", Regole.viewed(1_700, 6, t + 1)); assertFalse("si sta guardando", Regole.viewed(200, 1, t + 2, judge = false)); assertEquals(3, Regole.ver)
        assertTrue(Regole.viewed(1, 0, t + 3)); assertEquals("i numeri restano: decide il pannello", 3, Regole.ver); assertEquals(4_000L, Nero.GO_MS); assertEquals("3|3:blocchi", Regole.tell())
        assertFalse("detto una volta", Regole.viewed(1_800, 20, t + 4)); assertEquals("3|3:blocchi", Regole.tell()); Regole.start(c, 1, t + 5); assertEquals("anche dopo un riavvio", 3, Regole.ver)
        Regole.arrive(set(0), false, t + 6); assertEquals("il pannello le toglie", 5_000L, Nero.GO_MS); assertEquals("0|3:blocchi", Regole.tell()); assertEquals("il metro nuovo: quello che si è visto con la 3", "0,0,3701,27", c.count)
        Regole.arrive(set(3, "nero.go" to 4000), false, t + 7); assertEquals("non è un rifiuto: se il pannello le rimanda valgono", 3, Regole.ver)
        assertTrue("non si apre: qui sì che torna indietro", Regole.start(c, 3, t + 8)); assertEquals(0, Regole.ver); assertEquals("0|3:avvio", Regole.tell()); Regole.arrive(set(3, "nero.go" to 4000), false, t + 9); assertEquals(0, Regole.ver)
    }
    @Test fun blocchiComePrima_restano() {
        val W = Regole.Prova; fun k(vararg a: Long) = a
        assertFalse("pochi blocchi", W.worse(k(1_800, 4, 7_200, 0))); assertFalse("linea che si bloccava già", W.worse(k(3_600, 15, 7_200, 20))); assertTrue(W.worse(k(3_600, 25, 7_200, 20)))
        assertFalse("di prima non si sa: 2 all'ora", W.worse(k(7_200, 8, 100, 0))); assertTrue(W.worse(k(3_600, 5, 100, 0))); assertFalse("poca visione", W.worse(k(1_700, 50, 0, 0)))
        Regole.arrive(set(3), false, t); assertFalse("dopo una settimana non si guarda più", Regole.viewed(3_600, 90, t + W.WATCH_MS + 1)); assertEquals(3, Regole.ver)
        assertArrayEquals(longArrayOf(1, 2, 0, 0), W.parse("1,2,x")); assertArrayEquals(LongArray(4), W.parse(""))
    }
    @Test fun iContiSiScrivonoOgniTanto() {
        repeat(299) { Regole.second(true, false) }; Regole.beat(true, t); assertEquals("", c.count); Regole.second(true, true); Regole.beat(true, t); assertEquals("300,1,0,0", c.count)
        Regole.second(true, false); Regole.second(false, true); Regole.beat(false, t); assertEquals("301,2,0,0", c.count)
    }
    @Test fun roba_vecchia_sulla_TV() {
        c.now = "{rotto"; Regole.start(c, 1, t); assertEquals(0, Regole.ver); assertEquals("", c.now)
        c.now = "{\"v\":3,\"r\":{\"nero.go\":1}}"; Regole.start(c, 1, t); assertEquals("limiti cambiati con un'app nuova", 0, Regole.ver)
        Regole.arrive(set(4, "nero.go" to 4000), false, t); Regole.reset(c); assertEquals("avvio sicuro", 5_000L, Nero.GO_MS); assertEquals("", c.now)
    }
    @Test fun indirizzoFinto_siSpegneDalPannello() {
        val s = SmartDns.system; val u = SmartDns.sure; val h = SmartDns.shut
        try {
            SmartDns.clear(); SmartDns.shut = { false }; SmartDns.system = { listOf(java.net.InetAddress.getByAddress(byteArrayOf(198.toByte(), 51, 100, 1))) }; SmartDns.sure = { listOf(java.net.InetAddress.getByAddress(byteArrayOf(203.toByte(), 0, 113, 1))) }
            assertTrue(SmartDns.suspect("tv.esempio")); assertTrue(SmartDns.needsDoh("tv.esempio"))
            Regole.arrive(set(3, "dns.fake" to 0), false, t); SmartDns.clear(); assertFalse(SmartDns.suspect("tv.esempio")); SmartDns.mark("tv.esempio"); assertFalse(SmartDns.needsDoh("tv.esempio")); assertFalse(SmartDns.faked("tv.esempio"))
        } finally { SmartDns.clear(); SmartDns.system = s; SmartDns.sure = u; SmartDns.shut = h }
    }
}
