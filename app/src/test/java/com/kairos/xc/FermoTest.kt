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

    @Test fun laPrimaVoltaDieciSecondiPoiSei() {
        assertEquals(6, Fermo.SEC)
        assertEquals("prima immagine ferma dell'episodio: come sempre", Modo.FREEZE_SEC, Fermo.sec(again = false, dropping = false))
        assertEquals("si è già fermata: ci si accorge prima", 6, Fermo.sec(again = true, dropping = false))
        assertEquals("il decoder butta fotogrammi: è vivo, restano i 10 secondi", Modo.FREEZE_SEC, Fermo.sec(again = true, dropping = true))
        assertEquals(Modo.FREEZE_SEC, Fermo.sec(again = false, dropping = true))
    }

    @Test fun canaleAppenaApertoFermoBastanoQuattroSecondi() {
        assertEquals(4, Fermo.FIRST_SEC); assertEquals(4, Fermo.first(dropping = false))
        assertEquals("il decoder butta fotogrammi: è vivo, restano i 10 secondi", Modo.FREEZE_SEC, Fermo.first(dropping = true))
        assertTrue(Fermo.first(false) < Fermo.sec(again = true, dropping = false))
    }

    @Test fun fermaAppenaApertoSiPassaSubitoAllAltroFormato() {
        assertEquals(listOf("fmt", "ts", "soft", "vlc"), Fermo.steps(atStart = true, ts = true, soft = true, altFmt = true, vlc = true))
        assertEquals("canale già visto: niente VLC", listOf("fmt", "ts", "soft"), Fermo.steps(true, true, true, true, false))
        assertEquals("si parte dall'HLS: l'altro formato è il TS, la lettura del TS non c'entra", listOf("fmt", "soft"), Fermo.steps(true, false, true, true, false))
        assertEquals("un indirizzo solo: resta la lettura del TS", listOf("ts", "soft"), Fermo.steps(true, true, true, false, false))
        assertEquals("niente da cambiare: resta la riapertura di prima, mai una scala vuota", listOf("same"), Fermo.steps(true, false, false, false, false))
    }

    @Test fun fermaDopoUnPoDiVisionePrimaIlControllo() {
        assertEquals(listOf("same", "fmt", "ts", "soft", "vlc"), Fermo.steps(atStart = false, ts = true, soft = true, altFmt = true, vlc = true))
        assertEquals(listOf("same", "fmt", "soft"), Fermo.steps(false, false, true, true, false))
        assertEquals("decoder scelto dal pannello", listOf("same", "fmt", "ts"), Fermo.steps(false, true, false, true, false))
        assertEquals(listOf("same"), Fermo.steps(false, false, false, false, false))
        for (st in listOf(true, false)) for (a in listOf(true, false)) for (b in listOf(true, false)) for (c in listOf(true, false)) for (d in listOf(true, false)) for (skip in listOf("", "ts", "soft", "fmt")) {
            val s = Fermo.steps(st, a, b, c, d, skip)
            assertTrue("mai vuota", s.isNotEmpty()); assertEquals("nessun doppione", s.size, s.toSet().size)
            assertEquals("sempre nello stesso ordine", s, listOf("same", "fmt", "ts", "soft", "vlc").filter { it in s })
            if (!st) assertEquals("dopo un po' di visione il primo gradino è il controllo", "same", s.first())
            if (st && c && skip != "fmt") assertEquals("appena aperto: per primo l'altro formato", "fmt", s.first())
            if (skip.isNotEmpty()) assertFalse("il gradino da saltare non c'è", skip in s)
        }
    }

    @Test fun ilRimedioInUsoOQuelloCheNonEServitoNonSiRifa() {
        assertEquals(listOf("same", "fmt", "soft"), Fermo.steps(false, true, true, true, false, skip = "ts"))
        assertEquals(listOf("same", "fmt", "ts"), Fermo.steps(false, true, true, true, false, skip = "soft"))
        assertEquals("va già con il formato ricordato: non si torna a quello che si fermava", listOf("ts", "soft"), Fermo.steps(true, true, true, true, false, skip = "fmt"))
        assertEquals("ts", Fermo.base("ts-plain")); assertEquals("ts", Fermo.base("ts-special"))
        assertEquals("fmt", Fermo.base("fmt-hls")); assertEquals("fmt", Fermo.base("fmt-ts")); assertEquals("soft", Fermo.base("soft")); assertEquals("", Fermo.base(""))
    }

    @Test fun unGradinoAllaVoltaPoiFiniti() {
        val s = Fermo.steps(false, true, true, true, true)
        assertEquals(listOf("same", "fmt", "ts", "soft", "vlc"), (0..4).map { Fermo.next(it, s) })
        assertNull("finiti", Fermo.next(5, s)); assertNull(Fermo.next(40, s)); assertNull("conto strano", Fermo.next(-1, s))
        assertEquals("same", Fermo.next(0, Fermo.steps(false, false, false, false, false))); assertNull(Fermo.next(1, Fermo.steps(false, false, false, false, false)))
        for (i in 1 until s.size) assertTrue("ogni gradino è diverso da quello di prima", Fermo.next(i, s) != Fermo.next(i - 1, s))
    }

    @Test fun canaleCheNonParteProvaLAltroFormato() {
        assertTrue("si apre ma non arriva niente: ha già aspettato, subito l'altro formato", Fermo.flip(shown = false, stall = true, net = true, refused = false, fails = 1))
        assertTrue("e se neanche quello va si torna al primo", Fermo.flip(false, true, true, false, 2)); assertTrue(Fermo.flip(false, true, true, false, 3))
        assertFalse("errore che non è di rete (formato, decoder): al primo si riprova", Fermo.flip(false, false, false, false, 1))
        assertTrue("al secondo l'altro formato", Fermo.flip(false, false, false, false, 2)); assertFalse(Fermo.flip(false, false, false, false, 3)); assertTrue(Fermo.flip(false, false, false, false, 4))
        assertFalse("server occupato o che rifiuta: cambiare formato non libera la linea", Fermo.flip(false, false, true, false, 2)); assertFalse(Fermo.flip(false, false, true, false, 1))
        assertFalse("rifiuto chiaro o linea occupata", Fermo.flip(false, true, false, true, 2)); assertFalse(Fermo.flip(false, false, false, true, 4)); assertFalse(Fermo.flip(false, true, true, true, 1))
        assertFalse("canale già visto: per l'immagine ferma c'è la scala, per il resto lo stesso indirizzo", Fermo.flip(true, true, true, false, 2)); assertFalse(Fermo.flip(true, false, false, false, 2))
        assertFalse(Fermo.flip(false, true, true, false, 0))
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
        // il lettore si rifà solo se la lettura cambia davvero
        assertTrue(Fermo.same(null, null, "N")); assertTrue(Fermo.same(null, false, "N")); assertFalse(Fermo.same(null, true, "N"))
        assertTrue("chiavetta da 1 GB: di serie è già semplice", Fermo.same(null, true, "D")); assertFalse(Fermo.same(null, false, "D"))
        assertTrue(Fermo.same(true, true, "N")); assertFalse(Fermo.same(true, false, "D"))
    }

    @Test fun iRimediSiRicordanoConIlLoroNome() {
        assertEquals("ts-plain", Fermo.memo("ts", plain = true)); assertEquals("ts-special", Fermo.memo("ts", plain = false))
        assertEquals("il formato con il suo nome, non «l'altro»", "fmt-hls", Fermo.memo("fmt", hls = true)); assertEquals("fmt-ts", Fermo.memo("fmt", hls = false))
        assertEquals("soft", Fermo.memo("soft"))
        assertEquals("il controllo non è un rimedio", "", Fermo.memo("same")); assertEquals("VLC non si ricorda", "", Fermo.memo("vlc"))
        for (m in listOf(Fermo.memo("ts", plain = true), Fermo.memo("ts"), Fermo.memo("fmt", hls = true), Fermo.memo("fmt"), Fermo.memo("soft"))) assertTrue(m, m in FermoMemo.STEPS)
        assertEquals("lettura semplice del video", Fermo.label("ts-plain")); assertEquals("lettura speciale del video", Fermo.label("ts-special"))
        assertEquals("decodifica software", Fermo.label("soft")); assertEquals("altro formato (HLS)", Fermo.label("fmt-hls")); assertEquals("altro formato (TS)", Fermo.label("fmt-ts"))
        assertEquals("passato a VLC", Fermo.label("vlc")); assertEquals("riaperto lo stesso canale", Fermo.label("same")); assertEquals("riaperto lo stesso canale", Fermo.label(""))
    }

    @Test fun decodificaSoftwareSoloDoveIlDispositivoCeLaFa() {
        assertTrue(Fermo.softOk(1080, "video/avc", "N")); assertTrue(Fermo.softOk(720, "video/avc", "O")); assertTrue(Fermo.softOk(576, "video/avc", "D"))
        assertFalse("4K", Fermo.softOk(2160, "video/avc", "N")); assertFalse("HEVC", Fermo.softOk(1080, "video/hevc", "N"))
        assertFalse("chiavetta da 1 GB sopra la SD", Fermo.softOk(720, "video/avc", "D"))
        assertFalse("misura non ancora nota", Fermo.softOk(0, "video/avc", "N")); assertFalse(Fermo.softOk(-1, "video/avc", "N")); assertFalse("formato non noto", Fermo.softOk(720, null, "N"))
    }

    @Test fun decodificaSoftwareValeSoloSeLImmagineEFluida() {
        assertTrue("25 al secondo su un canale da 25", Fermo.healthy(250, 0, 10_000, 25f))
        assertFalse("10 al secondo su un canale da 25", Fermo.healthy(100, 0, 10_000, 25f))
        assertTrue("fotogrammi del canale non noti: ne bastano 12 al secondo", Fermo.healthy(130, 0, 10_000, 0f)); assertTrue(Fermo.healthy(130, 0, 10_000, -1f))
        assertFalse(Fermo.healthy(110, 0, 10_000, -1f))
        assertTrue("canale da 50: servono 30", Fermo.healthy(300, 100, 10_000, 50f)); assertFalse(Fermo.healthy(290, 0, 10_000, 50f))
        assertFalse("troppi fotogrammi buttati", Fermo.healthy(300, 150, 10_000, 50f))
        assertFalse("un fotogramma al secondo non è un rimedio", Fermo.healthy(10, 0, 10_000, 25f))
        assertFalse("tempo troppo corto per dirlo", Fermo.healthy(20, 0, 500, 25f)); assertFalse(Fermo.healthy(0, 0, 10_000, 0f))
        assertEquals(30_000L, Fermo.SOFT_MS)
    }

    @Test fun unGradinoRiapreSempreInFretta() {
        for (fails in 1..12) for (freeze in listOf(true, false)) for (slow in listOf(true, false)) {
            assertEquals("MirkoTeam con x.vero: mai zero", 800L, Fermo.waitMs(0L, freeze, stepped = true, slow = slow, fails = fails))
            assertEquals(800L, Fermo.waitMs(800L, freeze, true, slow, fails))
            assertEquals("MaxPlayer: mai più di due secondi, a qualunque tentativo", 2_000L, Fermo.waitMs(2_000L, freeze, true, slow, fails))
            assertEquals(2_000L, Fermo.waitMs(30_000L, freeze, true, slow, fails))
        }
    }

    @Test fun dopoUnImmagineFermaMaiZero() {
        assertEquals(800L, Fermo.waitMs(0L, freeze = true, stepped = false, slow = false, fails = 1))
        assertEquals("attesa del profilo più lunga: resta", 4_000L, Fermo.waitMs(4_000L, true, false, false, 2))
        assertEquals("un errore che non è un'immagine ferma resta com'era", 0L, Fermo.waitMs(0L, false, false, false, 1))
    }

    @Test fun canaleGiaVistoCheContinuaAFermarsiNonMartella() {
        assertEquals(listOf(0L, 0L, 0L, 0L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L), (1..10).map { Fermo.backoff(it) })
        // fino al quarto tentativo le attese del profilo, poi 2, 4, 8, 16, 30 secondi
        assertEquals(listOf(0L, 0L, 0L, 0L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L), (1..9).map { Fermo.waitMs(0L, false, false, slow = true, fails = it) })
        assertEquals("mai meno di quanto aspettava già il profilo", 30_000L, Fermo.waitMs(30_000L, false, false, true, 5))
        assertEquals("guaio per cui non ci si fermava nemmeno prima: attese del profilo", 0L, Fermo.waitMs(0L, false, false, slow = false, fails = 9))
        assertEquals(2_000L, Fermo.waitMs(2_000L, false, false, false, 9))
        assertEquals("immagine ferma fuori scala su un canale visto", 4_000L, Fermo.waitMs(0L, true, false, true, 6))
    }

    @Test fun unaRigaNonRisoltoAlQuartoTentativo() {
        assertFalse(Fermo.unsolved(false, 3, false)); assertTrue(Fermo.unsolved(false, 4, false)); assertTrue(Fermo.unsolved(false, 9, false))
        assertFalse("già mandata", Fermo.unsolved(true, 4, false))
        assertFalse("guaio di rete con x.vero: resta il silenzio della 4.1.24", Fermo.unsolved(false, 4, true))
        assertTrue(Fermo.UNSOLVED.isNotEmpty())
    }

    @Test fun letturaSempliceSenzaImmagineSiTornaIndietro() {
        assertEquals(6, Fermo.blindSec(0)); assertEquals(6, Fermo.blindSec(2_500)); assertEquals(8, Fermo.blindSec(4_500)); assertEquals(11, Fermo.blindSec(7_500))
    }

    @Test fun rimedioRicordatoCheNonFaPartireIlCanaleSiDimentica() {
        assertTrue(Fermo.atStart(0)); assertTrue(Fermo.atStart(1)); assertTrue(Fermo.atStart(50))
        assertFalse("ferma dopo minuti di visione: guaio nuovo, il rimedio resta", Fermo.atStart(51)); assertFalse(Fermo.atStart(9_000)); assertFalse(Fermo.atStart(-1))
    }

    @Test fun leProveVannoInCodaAlMotivo() {
        assertEquals(" · fotogrammi 1, coda 30, saltati 0, riattacchi 0 · speciale · hw", Fermo.proof(1, 30, 0, 0, -1, false, false))
        assertEquals(" · fotogrammi 0, coda 0, saltati 0, riattacchi 2 (7 s fa)", Fermo.proof(0, 0, 0, 2, 7, null, null))
        assertEquals(" · fotogrammi 400, coda 5, saltati 90, riattacchi 1 · semplice · sw", Fermo.proof(400, 5, 90, 1, -1, true, true))
        // il pannello tiene 120 caratteri del motivo: anche con numeri grandi le prove ci stanno tutte
        for (head in listOf("immagine ferma da 10 s", "video nero da 10 s", "video nero da 11 s", "immagine ferma: a scatti da 30 s", "immagine ferma: video pesante"))
            assertTrue(head, (head + Fermo.proof(99_999, 999, 9_999, 99, 999, false, true)).length <= Fermo.WHY_MAX)
        // il motivo resta riconoscibile dal pannello: comincia sempre con «immagine ferma» o «video nero»
        assertTrue(("immagine ferma da 6 s" + Fermo.proof(1, 30, 0, 0, -1, false, false)).startsWith("immagine ferma"))
    }

    /* ---- la memoria ---- */
    private val day = 24 * 3_600_000L

    @Test fun memoriaRicordaPerQuattordiciGiorni() {
        val m = FermoMemo.mark(emptyMap(), "pl:7", "ts-plain", 1_000L)
        assertEquals("ts-plain", FermoMemo.get(m, "pl:7", 1_000L)); assertEquals("ts-plain", FermoMemo.get(m, "pl:7", 1_000L + FermoMemo.KEEP_MS - 1))
        assertNull("scaduto", FermoMemo.get(m, "pl:7", 1_000L + FermoMemo.KEEP_MS)); assertNull("orologio tornato indietro", FermoMemo.get(m, "pl:7", 0L))
        assertNull("altro canale", FermoMemo.get(m, "pl:8", 2_000L)); assertNull(FermoMemo.get(m, "", 2_000L))
        assertEquals(14 * day, FermoMemo.KEEP_MS)
    }

    @Test fun memoriaSoloRimediVeri() {
        assertEquals("VLC non si ricorda", emptyMap<String, Pair<String, Long>>(), FermoMemo.mark(emptyMap(), "k", "vlc", 5L))
        assertEquals(emptyMap<String, Pair<String, Long>>(), FermoMemo.mark(emptyMap(), "k", "same", 5L)); assertEquals(emptyMap<String, Pair<String, Long>>(), FermoMemo.mark(emptyMap(), "", "soft", 5L))
        assertNull("nome che non c'è più", FermoMemo.get(mapOf("k" to ("fmt" to 5L)), "k", 6L))
        for (s in listOf("ts-plain", "ts-special", "soft", "fmt-hls", "fmt-ts")) assertEquals(s, FermoMemo.get(FermoMemo.mark(emptyMap(), "k", s, 5L), "k", 6L))
    }

    @Test fun memoriaUnRimedioPerCanaleEAlMassimoCentocinquanta() {
        var m = FermoMemo.mark(emptyMap(), "k", "ts-plain", 10L)
        m = FermoMemo.mark(m, "k", "soft", 20L)
        assertEquals(1, m.size); assertEquals("vale l'ultimo", "soft", FermoMemo.get(m, "k", 30L))
        var big: Map<String, Pair<String, Long>> = emptyMap()
        for (i in 1..200) big = FermoMemo.mark(big, "c$i", "ts-plain", 1_000L + i)
        assertEquals(FermoMemo.MAX, big.size); assertEquals(150, FermoMemo.MAX)
        assertEquals("restano i più recenti", "ts-plain", FermoMemo.get(big, "c200", 2_000L)); assertNull(FermoMemo.get(big, "c50", 2_000L)); assertEquals("ts-plain", FermoMemo.get(big, "c51", 2_000L))
        // segnandone uno nuovo le voci scadute se ne vanno
        val old = FermoMemo.mark(mapOf("vecchio" to ("soft" to 0L)), "nuovo", "soft", FermoMemo.KEEP_MS + 5)
        assertEquals(setOf("nuovo"), old.keys)
        assertEquals(emptyMap<String, Pair<String, Long>>(), FermoMemo.drop(FermoMemo.mark(emptyMap(), "k", "soft", 1L), "k"))
    }

    @Test fun memoriaUnRimedioInUsoNonScade() {
        val m = FermoMemo.mark(emptyMap(), "k", "ts-plain", 1_000L)
        assertFalse("segnato da poco: niente scritture", FermoMemo.stale(m, "k", "ts-plain", 1_000L + day - 1))
        assertTrue("dopo un giorno si segna di nuovo", FermoMemo.stale(m, "k", "ts-plain", 1_000L + day))
        assertFalse("rimedio diverso da quello ricordato", FermoMemo.stale(m, "k", "soft", 1_000L + 2 * day)); assertFalse(FermoMemo.stale(m, "altro", "ts-plain", 1_000L + 2 * day))
        val again = FermoMemo.mark(m, "k", "ts-plain", 1_000L + 13 * day)
        assertEquals("usato al tredicesimo giorno: vale altri quattordici", "ts-plain", FermoMemo.get(again, "k", 1_000L + 26 * day))
    }
}
