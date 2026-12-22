package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.26 «Immagine ferma: rimedi veri» (voce «x.fermo» del pannello) */
class FermoTest {
    @Test fun accesaDiSerieSiSpegneSoloConOff() {
        assertTrue(Fermo.on(null)); assertTrue(Fermo.on("on")); assertTrue("valore strano: resta accesa", Fermo.on("boh"))
        assertFalse(Fermo.on("off"))
    }

    @Test fun ciSiAccorgePrima() {
        assertEquals(6, Fermo.SEC); assertEquals(6, Fermo.sec(dropping = false))
        assertEquals("il decoder butta fotogrammi: è vivo, restano i 10 secondi di prima", Modo.FREEZE_SEC, Fermo.sec(dropping = true))
        assertTrue(Fermo.sec(false) < Fermo.sec(true))
    }

    @Test fun scalaInOrdineESenzaIGradiniCheNonSiPossonoFare() {
        assertEquals(listOf("ts", "soft", "fmt", "vlc"), Fermo.steps(ts = true, softOk = true, altFmt = true, vlcOk = true))
        assertEquals("HLS: niente lettura del TS", listOf("soft", "fmt", "vlc"), Fermo.steps(false, true, true, true))
        assertEquals("decoder scelto dal pannello", listOf("ts", "fmt", "vlc"), Fermo.steps(true, false, true, true))
        assertEquals("un indirizzo solo", listOf("ts", "soft", "vlc"), Fermo.steps(true, true, false, true))
        assertEquals("chiavetta da 1 GB: niente VLC", listOf("ts", "soft", "fmt"), Fermo.steps(true, true, true, false))
        assertEquals(listOf("vlc"), Fermo.steps(false, false, false, true))
        assertEquals("niente da cambiare: resta la riapertura di prima, mai una scala vuota", listOf("same"), Fermo.steps(false, false, false, false))
        for (a in listOf(true, false)) for (b in listOf(true, false)) for (c in listOf(true, false)) for (d in listOf(true, false)) {
            val s = Fermo.steps(a, b, c, d)
            assertTrue("almeno un gradino", s.isNotEmpty()); assertEquals("nessun doppione", s.size, s.toSet().size)
            assertEquals("sempre nello stesso ordine", s, listOf("ts", "soft", "fmt", "vlc", "same").filter { it in s })
        }
    }

    @Test fun unGradinoAllaVoltaPoiFiniti() {
        val s = Fermo.steps(true, true, true, true)
        assertEquals(listOf("ts", "soft", "fmt", "vlc"), (0..3).map { Fermo.next(it, s) })
        assertNull("finiti", Fermo.next(4, s)); assertNull(Fermo.next(40, s)); assertNull("conto strano", Fermo.next(-1, s))
        assertEquals("same", Fermo.next(0, Fermo.steps(false, false, false, false))); assertNull(Fermo.next(1, Fermo.steps(false, false, false, false)))
        // ogni gradino è diverso da quello di prima
        for (i in 1 until s.size) assertTrue(Fermo.next(i, s) != Fermo.next(i - 1, s))
    }

    @Test fun finitaLaScalaSiRiposaUnMinuto() {
        assertEquals(60_000L, Fermo.REST_MS)
        val until = 1_000_000L + Fermo.REST_MS
        assertTrue(Fermo.resting(1_000_000L, until)); assertTrue(Fermo.resting(until - 1, until))
        assertFalse("passato il minuto la scala ricomincia", Fermo.resting(until, until)); assertFalse("mai riposato", Fermo.resting(5_000L, 0L))
        assertFalse("la riga piccola non chiede OK", Fermo.REST_NOTE.contains("OK"))
    }

    @Test fun letturaSempliceESpeciale() {
        assertFalse("di serie: speciale", Fermo.plain(null, "N")); assertFalse(Fermo.plain(null, "O")); assertFalse(Fermo.plain(null, null))
        assertTrue("di serie sulle chiavette da 1 GB: senza le opzioni, come dalla 3.6.2", Fermo.plain(null, "D"))
        assertTrue(Fermo.plain(true, "N")); assertFalse("speciale chiesta: anche sulla chiavetta da 1 GB", Fermo.plain(false, "D"))
        assertTrue("dalla speciale alla semplice", Fermo.toggle(null, "N")); assertTrue(Fermo.toggle(false, "D"))
        assertFalse("dalla semplice alla speciale", Fermo.toggle(true, "N")); assertFalse(Fermo.toggle(null, "D"))
        // il lettore si rifà solo se cambia davvero qualcosa: opzioni o riattacco
        assertTrue(Fermo.same(null, null, "N")); assertTrue("stesse opzioni e stesso riattacco", Fermo.same(null, false, "N"))
        assertFalse(Fermo.same(null, true, "N")); assertFalse(Fermo.same(true, false, "N"))
        assertFalse("chiavetta da 1 GB: di serie niente opzioni ma il riattacco c'è", Fermo.same(null, true, "D")); assertFalse(Fermo.same(null, false, "D"))
    }

    @Test fun scritteENomi() {
        assertEquals("lettura semplice del video", Fermo.label("ts")); assertEquals("lettura speciale del video", Fermo.label("ts", plain = false))
        assertEquals("decodifica software", Fermo.label("soft")); assertEquals("altro formato", Fermo.label("fmt"))
        assertEquals("passato a VLC", Fermo.label("vlc")); assertEquals("riaperto lo stesso canale", Fermo.label("same"))
        assertEquals("lettura semplice del video", Fermo.label(Fermo.TS_PLAIN)); assertEquals("lettura speciale del video", Fermo.label(Fermo.TS_SPECIAL))
        assertEquals("ts-plain", Fermo.memo("ts", true)); assertEquals("ts-special", Fermo.memo("ts", false))
        assertEquals("soft", Fermo.memo("soft", true)); assertEquals("fmt", Fermo.memo("fmt", false)); assertEquals("VLC non si ricorda", "", Fermo.memo("vlc", true))
        assertEquals("ts", Fermo.base("ts-plain")); assertEquals("ts", Fermo.base("ts-special")); assertEquals("soft", Fermo.base("soft")); assertEquals("fmt", Fermo.base("fmt"))
    }

    /** dopo un'immagine ferma mai una riapertura «subito», anche con MirkoTeam e «x.vero» (che di suo riaprirebbe dopo 0 ms) */
    @Test fun dopoUnImmagineFermaMaiSubito() {
        assertEquals(800L, Fermo.MIN_WAIT_MS)
        val mirkoVero = Riapri.next(Modo.MIRKO, true, false, 1, net = false, sinceOpenMs = 30_000, shown = true)
        assertEquals(0L, mirkoVero)
        assertEquals(800L, Fermo.waitMs(mirkoVero, freeze = true, stepped = true, shown = true, net = false, fails = 1))
        assertEquals("anche senza un gradino nuovo", 800L, Fermo.waitMs(0L, freeze = true, stepped = false, shown = false, net = false, fails = 2))
        assertEquals("MaxPlayer aspetta già di più: resta", 4_000L, Fermo.waitMs(4_000L, true, true, true, false, 2))
        assertEquals("un guaio di rete non cambia", 0L, Fermo.waitMs(0L, freeze = false, stepped = false, shown = true, net = true, fails = 1))
        // i gradini della scala non allungano l'attesa: finiti quelli c'è il riposo
        for (f in 1..12) assertEquals(800L, Fermo.waitMs(0L, true, true, true, false, f))
    }

    /** canale già visto che non si ferma più con il messaggio: un errore che non è di rete non diventa un martello sul server */
    @Test fun attesaCheCresceSulCanaleGiaVisto() {
        assertEquals(listOf(0L, 0L, 0L, 0L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L), (1..10).map { Fermo.backoff(it) })
        fun w(wait: Long, fails: Int, shown: Boolean = true, net: Boolean = false) = Fermo.waitMs(wait, freeze = false, stepped = false, shown = shown, net = net, fails = fails)
        assertEquals("MirkoTeam con «x.vero»: fino al quarto tentativo come prima", listOf(0L, 0L, 0L, 0L), (1..Modo.TRIES).map { w(0L, it) })
        assertEquals(listOf(2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L), (5..10).map { w(0L, it) })
        assertEquals("MirkoTeam senza «x.vero» (2 secondi fissi dal quinto)", listOf(2_000L, 4_000L, 8_000L, 16_000L, 30_000L), (5..9).map { w(Modo.delayMs(Modo.MIRKO, it), it) })
        for (f in 1..12) assertTrue("MaxPlayer: mai meno di quanto aspettava già", w(Modo.delayMs(Modo.MAX, f), f) >= Modo.delayMs(Modo.MAX, f))
        for (f in 1..12) assertEquals("la rete resta com'è", 0L, w(0L, f, net = true))
        for (f in 1..12) assertEquals("canale mai visto: lì c'è ancora il messaggio, niente attese in più", 0L, w(0L, f, shown = false))
        assertEquals("immagine che non arriva con i rimedi finiti: stessa calma", 8_000L, Fermo.waitMs(0L, freeze = true, stepped = false, shown = true, net = false, fails = 7))
    }

    @Test fun laRigaNonRisoltoUnaVoltaSola() {
        assertFalse(Fermo.unsolved(told = false, fails = Modo.TRIES - 1, quietNet = false))
        assertTrue(Fermo.unsolved(false, Modo.TRIES, false)); assertTrue("anche se il conto è già oltre", Fermo.unsolved(false, 9, false))
        assertFalse("già detta per questo canale", Fermo.unsolved(true, Modo.TRIES, false)); assertFalse(Fermo.unsolved(true, 40, false))
        assertFalse("guaio di rete con «x.vero»: silenzio, come nella 4.1.24", Fermo.unsolved(false, Modo.TRIES, quietNet = true))
        assertTrue(Fermo.UNSOLVED.startsWith("il canale continua a fermarsi"))
    }

    @Test fun laLetturaSempliceCheNonMostraNiente() {
        assertEquals("scorta del profilo MirkoTeam", 6, Fermo.blindSec(2_500)); assertEquals(6, Fermo.blindSec(1_500))
        assertEquals("MirkoTeam Medio: 5 secondi di scorta, si aspetta di più", 8, Fermo.blindSec(5_000)); assertEquals(11, Fermo.blindSec(8_000))
    }

    /** la TV impara solo da tre canali DIVERSI in sette giorni */
    @Test fun laTvImparaDaTreCanaliDiversi() {
        val day = 24 * 3_600_000L; val now = 1_000 * day
        var m = emptyMap<String, Long>()
        assertFalse(Fermo.enough(m, now))
        m = Fermo.note(m, "c1", now); assertFalse(Fermo.enough(m, now))
        m = Fermo.note(m, "c1", now + 1_000); m = Fermo.note(m, "c1", now + 2_000)
        assertEquals("lo stesso canale conta una volta", 1, m.size); assertFalse(Fermo.enough(m, now + 2_000))
        m = Fermo.note(m, "c2", now + day); assertFalse(Fermo.enough(m, now + day))
        m = Fermo.note(m, "c3", now + 2 * day); assertTrue("tre canali diversi in tre giorni", Fermo.enough(m, now + 2 * day))
        // troppo lontani fra loro: non bastano
        var far = Fermo.note(emptyMap(), "c1", now); far = Fermo.note(far, "c2", now + 4 * day); far = Fermo.note(far, "c3", now + 8 * day)
        assertEquals("il primo è scaduto", setOf("c2", "c3"), far.keys); assertFalse(Fermo.enough(far, now + 8 * day))
        assertFalse("anche senza passare da note i vecchi non contano", Fermo.enough(mapOf("a" to now, "b" to now, "c" to now), now + Fermo.DEV_MS))
        assertTrue(Fermo.enough(mapOf("a" to now, "b" to now, "c" to now), now + Fermo.DEV_MS - 1))
        assertFalse("orologio tornato indietro: un tempo nel futuro non vale", Fermo.enough(mapOf("a" to now + day, "b" to now, "c" to now), now))
        assertEquals("senza chiave non si segna niente", 0, Fermo.note(emptyMap(), "", now).size)
        assertEquals(3, Fermo.DEV_N); assertEquals(7 * day, Fermo.DEV_MS)
        // conta solo l'immagine ferma dai primi fotogrammi dell'apertura
        assertTrue(Fermo.atStart(0)); assertTrue(Fermo.atStart(1)); assertTrue(Fermo.atStart(Fermo.START_FRAMES))
        assertFalse("ferma dopo minuti di visione: può essere il server", Fermo.atStart(Fermo.START_FRAMES + 1)); assertFalse(Fermo.atStart(90_000))
    }

    @Test fun memoriaDelCanale() {
        val day = 24 * 3_600_000L; val now = 1_000 * day
        var m = FermoMemo.mark(emptyMap(), "c5", Fermo.TS_PLAIN, now)
        assertEquals(Fermo.TS_PLAIN, FermoMemo.get(m, "c5", now)); assertEquals(Fermo.TS_PLAIN, FermoMemo.get(m, "c5", now + 13 * day))
        assertNull("dopo 14 giorni si riprova il canale com'è di serie", FermoMemo.get(m, "c5", now + 14 * day))
        assertNull("orologio tornato indietro", FermoMemo.get(m, "c5", now - 1)); assertNull(FermoMemo.get(m, "altro", now)); assertNull(FermoMemo.get(m, "", now))
        m = FermoMemo.mark(m, "c5", Fermo.SOFT, now + day)
        assertEquals("vale l'ultimo rimedio che ha funzionato", Fermo.SOFT, FermoMemo.get(m, "c5", now + day)); assertEquals(1, m.size)
        assertEquals("VLC non si ricorda", m, FermoMemo.mark(m, "c5", "vlc", now + day)); assertEquals(m, FermoMemo.mark(m, "c5", "same", now + day))
        assertEquals(m, FermoMemo.mark(m, "", Fermo.FMT, now + day))
        assertNull(FermoMemo.get(FermoMemo.drop(m, "c5"), "c5", now + day)); assertEquals(m, FermoMemo.drop(m, "mai visto"))
        assertEquals(setOf(Fermo.TS_PLAIN, Fermo.TS_SPECIAL, Fermo.SOFT, Fermo.FMT), FermoMemo.STEPS)
        assertNull("un nome che non è un rimedio non vale", FermoMemo.get(mapOf("x" to ("boh" to now)), "x", now))
        // segnando si tolgono gli scaduti e restano al massimo 150 canali, i più recenti
        val old = mapOf("vecchio" to (Fermo.FMT to now - 15 * day), "ieri" to (Fermo.SOFT to now - day))
        assertEquals(setOf("ieri", "nuovo"), FermoMemo.mark(old, "nuovo", Fermo.TS_SPECIAL, now).keys)
        var big = emptyMap<String, Pair<String, Long>>()
        for (i in 1..200) big = FermoMemo.mark(big, "c$i", Fermo.TS_PLAIN, now + i)
        assertEquals(FermoMemo.MAX, big.size); assertEquals(150, FermoMemo.MAX)
        assertEquals(Fermo.TS_PLAIN, FermoMemo.get(big, "c200", now + 200)); assertNull("i più vecchi escono", FermoMemo.get(big, "c50", now + 200))
        assertEquals(14 * day, FermoMemo.KEEP_MS)
    }

    @Test fun leProveNelMotivo() {
        assertEquals(" · fotogrammi 1, in coda 150, saltati 0, riattacchi 0 · lettura speciale · decoder hw",
            Fermo.proof(frames = 1, queued = 150, dropped = 0, joins = 0, joinAgoSec = -1, plain = false, sw = false))
        assertEquals(" · fotogrammi 900, in coda 40, saltati 12, riattacchi 2 (ultimo 7 s fa) · lettura semplice · decoder sw", Fermo.proof(900, 40, 12, 2, 7, true, true))
        assertEquals("HLS e decoder non noto: quelle due voci non ci sono", " · fotogrammi 3, in coda 0, saltati 0, riattacchi 0", Fermo.proof(3, 0, 0, 0, -1, null, null))
        assertEquals("senza riattacchi niente «ultimo»", " · fotogrammi 3, in coda 0, saltati 0, riattacchi 0", Fermo.proof(3, 0, 0, 0, 12, null, null))
        // il pannello riconosce la riga dall'inizio: le prove stanno in coda
        val why = "immagine ferma da ${Fermo.SEC} s" + Fermo.proof(1, 150, 0, 0, -1, false, false)
        assertTrue(why.startsWith("immagine ferma da 6 s · fotogrammi")); assertTrue(("video nero da 6 s" + Fermo.proof(0, 0, 0, 0, -1, true, null)).startsWith("video nero"))
        // niente parole che il controllo dell'operatore scambia per un guaio di rete
        assertFalse(IspProbe.looksNetwork(why)); assertFalse(IspProbe.looksNetwork("video nero: con la lettura semplice l'immagine non arriva da 6 s" + Fermo.proof(0, 0, 0, 2, 3, true, true)))
    }
}
