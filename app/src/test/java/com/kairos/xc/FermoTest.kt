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

    /** (28 dicembre, trovato sulla TV simulata) il decoder «butta fotogrammi» solo se continua a farlo. [grew] = secondo fermo per secondo
     *  fermo, il contatore dei fotogrammi buttati è cresciuto? Torna i secondi contati dopo ogni controllo */
    private fun dropSecs(vararg grew: Boolean): List<Int> { var n = 7; return grew.mapIndexed { i, g -> n = Fermo.dropSec(n, i + 1, g); n } }
    @Test fun ilDecoderButtaFotogrammiSoloSeContinua() {
        assertEquals(2, Fermo.DROP_SEC)
        // uno o due fotogrammi persi mentre l'immagine si ferma stanno in un secondo solo: non è un decoder vivo e in ritardo
        val one = dropSecs(true, false, false, false, false, false, false, false, false, false)
        assertEquals("conta un secondo solo, per tutta la fermata", List(10) { 1 }, one); assertFalse(one.any { Fermo.dropping(it) })
        assertEquals("anche se il fotogramma si perde più tardi", listOf(0, 0, 1, 1), dropSecs(false, false, true, false)); assertFalse(Fermo.dropping(1)); assertFalse(Fermo.dropping(0))
        // quindi a 3 secondi si chiede e a 4 si cambia, come senza quel fotogramma (prima: niente domanda, e l'HLS arrivava dopo i 10 secondi)
        assertTrue(Fermo.askNow(fresh = !Fermo.dropping(one[2]), frozen = 3, changing = false)); assertTrue(Fermo.earlyNow(fresh = !Fermo.dropping(one[3]), frozen = 4, answer = Fermo.YES, changing = false))
        assertEquals("e se si era già fermata ci si accorge dopo 6 secondi, non 10", Fermo.SEC, Fermo.sec(again = true, dropping = Fermo.dropping(one[5])))
        // un decoder vivo e in ritardo ne butta a ogni secondo: lo si sa dal secondo secondo fermo, prima della domanda, e resta detto
        val late = dropSecs(true, true, true, true)
        assertEquals(listOf(1, 2, 3, 4), late); assertFalse(Fermo.dropping(late[0])); assertTrue(Fermo.dropping(late[1])); assertTrue(Fermo.dropping(late[2]))
        assertFalse("niente domanda", Fermo.askNow(fresh = !Fermo.dropping(late[2]), frozen = 3, changing = false))
        assertEquals("ha i suoi 10 secondi", Modo.FREEZE_SEC, Fermo.sec(again = true, dropping = Fermo.dropping(late[2])))
        assertEquals("un secondo senza buttarne non lo fa dimenticare", listOf(1, 2, 2, 2), dropSecs(true, true, false, false))
        assertTrue("anche a secondi alterni", Fermo.dropping(dropSecs(true, false, true)[2])); assertTrue(Fermo.dropping(dropSecs(false, true, false, true)[3]))
        // il limite che resta: due fotogrammi persi a cavallo di due controlli contano come due secondi
        assertTrue(Fermo.dropping(dropSecs(true, true, false)[2]))
        // un'immagine che si ferma di nuovo riparte da zero; se si muove non si conta niente
        assertEquals("fermata nuova", 0, Fermo.dropSec(5, frozen = 1, grew = false)); assertEquals(1, Fermo.dropSec(5, frozen = 1, grew = true))
        assertEquals("l'immagine si muove", 0, Fermo.dropSec(5, frozen = 0, grew = true)); assertEquals(0, Fermo.dropSec(5, 0, false)); assertEquals(0, Fermo.dropSec(5, -1, true))
        assertEquals(6, Fermo.dropSec(5, frozen = 9, grew = true)); assertEquals(5, Fermo.dropSec(5, 9, false))
    }

    /* ---- la scala ---- */
    @Test fun fermaAiPrimiFotogrammiPrimaLAltroFormato() {
        assertEquals(listOf("fmt", "ts", "soft", "vlc"), Fermo.steps(atStart = true, ts = true, soft = true, altFmt = true, vlc = true))
        assertEquals("canale già visto: niente VLC", listOf("fmt", "ts", "soft"), Fermo.steps(true, true, true, true, false))
        assertEquals("si parte dall'HLS: l'altro formato è il TS, la lettura del TS non c'entra", listOf("fmt", "soft"), Fermo.steps(true, false, true, true, false))
        assertEquals("un indirizzo solo: resta la lettura del TS", listOf("ts", "soft"), Fermo.steps(true, true, true, false, false))
        assertEquals("niente da cambiare: resta la riapertura di prima, mai una scala vuota", listOf("same"), Fermo.steps(true, false, false, false, false))
    }

    @Test fun doveLAltroFormatoNonServeSiProvaPerUltimo() {
        assertEquals(listOf("ts", "soft", "fmt", "vlc"), Fermo.steps(true, true, true, true, true, fmtLast = true))
        assertEquals(listOf("same", "ts", "soft", "fmt"), Fermo.steps(false, true, true, true, false, fmtLast = true))
        assertEquals("niente altro da provare", listOf("fmt"), Fermo.steps(true, false, false, true, false, fmtLast = true))
    }

    @Test fun fermaDopoUnPoDiVisionePrimaIlControllo() {
        assertEquals(listOf("same", "fmt", "ts", "soft", "vlc"), Fermo.steps(atStart = false, ts = true, soft = true, altFmt = true, vlc = true))
        assertEquals("la lettura in uso è già il rimedio", listOf("same", "fmt", "soft"), Fermo.steps(false, true, true, true, false, skip = "ts"))
        assertEquals("decoder scelto dal pannello", listOf("same", "fmt", "ts"), Fermo.steps(false, true, false, true, false)); assertEquals(listOf("same", "fmt", "ts"), Fermo.steps(false, true, true, true, false, skip = "soft"))
        for (st in listOf(true, false)) for (a in listOf(true, false)) for (b in listOf(true, false)) for (c in listOf(true, false)) for (d in listOf(true, false)) for (last in listOf(true, false)) for (skip in listOf("", "ts", "soft")) {
            val s = Fermo.steps(st, a, b, c, d, skip, last)
            assertTrue("mai vuota", s.isNotEmpty()); assertEquals("nessun doppione", s.size, s.toSet().size)
            assertEquals("sempre nello stesso ordine", s, (if (last) listOf("same", "ts", "soft", "fmt", "vlc") else listOf("same", "fmt", "ts", "soft", "vlc")).filter { it in s })
            if (!st) assertEquals("dopo un po' di visione il primo gradino è il controllo", "same", s.first())
            assertEquals("l'altro formato, se c'è, è sempre nella scala", c, "fmt" in s)
            if (skip.isNotEmpty()) assertFalse("il gradino da saltare non c'è", skip in s)
        }
    }

    @Test fun unGradinoAllaVoltaPoiFiniti() {
        val s = Fermo.steps(false, true, true, true, true)
        assertEquals(listOf("same", "fmt", "ts", "soft", "vlc"), (0..4).map { Fermo.next(it, s) })
        assertNull("finiti", Fermo.next(5, s)); assertNull(Fermo.next(40, s)); assertNull("conto strano", Fermo.next(-1, s))
        assertEquals("same", Fermo.next(0, Fermo.steps(false, false, false, false, false))); assertNull(Fermo.next(1, Fermo.steps(false, false, false, false, false)))
        for (i in 1 until s.size) assertTrue("ogni gradino è diverso da quello di prima", Fermo.next(i, s) != Fermo.next(i - 1, s))
    }

    /* ---- 4.1.27 ---- */
    /** 4.1.27: prima del riposo si lascia tutto com'è solo se in onda c'è davvero l'indirizzo di partenza, non l'ultimo rimedio provato */
    @Test fun canaleCheNonParteProvaLAltroFormato() {
        assertTrue("si apre ma non arriva niente: ha già aspettato, subito l'altro formato", Fermo.flip(played = false, stall = true, net = true, fails = 1))
        assertFalse("errore che non è di rete (formato, decoder): al primo si riprova", Fermo.flip(false, false, false, 1)); assertTrue("al secondo l'altro formato", Fermo.flip(false, false, false, 2)); assertFalse(Fermo.flip(false, false, false, 3))
        for (n in 0..4) { assertFalse("rete: cambiare formato non serve", Fermo.flip(false, false, true, n)); assertFalse("con questo formato è già andato", Fermo.flip(true, true, false, n)) }
        assertFalse(Fermo.flip(false, true, true, 0))
        assertFalse("lì l'altro formato non era servito: prima si riprova quello in uso", Fermo.flip(false, true, true, 1, calm = true)); assertTrue(Fermo.flip(false, true, true, 2, calm = true))
    }

    /* ---- 4.1.27: si chiede se l'HLS c'è, prima di lasciare il TS ---- */
    @Test fun siChiedeATreSecondiESiCambiaAQuattro() {
        assertEquals(3, Fermo.ASK_SEC); assertEquals(4, Fermo.FIRST_SEC); assertTrue("chi non ha un «sì» aspetta i 10 di sempre", Fermo.FIRST_SEC < Fermo.sec(again = false, dropping = false))
    }

    @Test fun laRispostaDelServer() {
        assertEquals(Fermo.YES, Fermo.answer(200)); assertEquals(Fermo.YES, Fermo.answer(206))
        for (h in listOf(0, 401, 404, 451, 500, 502)) assertEquals("$h, o nessuna risposta: l'HLS non c'è, il TS ha il suo tempo", Fermo.NO, Fermo.answer(h))
        for (h in listOf(403, 429, 458, 503, 509)) assertEquals("$h: la linea ha un posto solo e lo tiene il TS, non si sa", Fermo.MAYBE, Fermo.answer(h))
    }

    @Test fun laListaHls() {
        assertTrue(Fermo.listed("#EXTM3U\n#EXT-X-VERSION:3")); assertTrue("con il segno iniziale di certi server", Fermo.listed("\uFEFF#EXTM3U")); assertTrue(Fermo.listed("\r\n#EXTM3U"))
        assertFalse("una pagina al posto della lista", Fermo.listed("<html>canale non trovato</html>")); assertFalse(Fermo.listed(""))
        assertEquals("il pezzo più nuovo", "b.ts", Fermo.lastIn("#EXTM3U\n#EXTINF:4,\na.ts\n#EXTINF:4,\r\nb.ts\r\n")); assertEquals("un'altra lista", "hd/x.m3u8", Fermo.lastIn("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nhd/x.m3u8"))
        assertEquals("lista ancora vuota: non si sa", "", Fermo.lastIn("#EXTM3U\n#EXT-X-TARGETDURATION:4\n"))
    }

    /** certi server, per rispondere alla domanda, chiudono il TS: quella caduta è colpa dell'app e non conta */
    @Test fun ilTsCadutoPerLaDomandaNonConta() {
        assertFalse("mai chiesto", Fermo.cut(5_000, 0)); assertTrue(Fermo.cut(5_000, 5_000)); assertTrue("il video già in memoria si vede ancora un po'", Fermo.cut(14_999, 5_000))
        assertFalse("dopo dieci secondi non c'entra più", Fermo.cut(15_000, 5_000)); assertFalse(Fermo.cut(4_000, 5_000))
    }

    @Test fun lAltroFormatoHaCircaDieciSecondi() {
        assertEquals("un HLS che parte in 6,5-9,5 secondi ce la fa", 10_000L, Fermo.tryMs(2_500)); assertEquals("chi vuole più scorta aspetta di più", 15_000L, Fermo.tryMs(7_500))
        assertTrue(Fermo.tryMs(2_500) < Modo.waitMs("hls"))
    }

    /** un TS lento si giudica con il suo tempo: che l'HLS prima andasse non c'entra */
    @Test fun unTsLentoHaIlSuoTempo() {
        assertFalse("il TS non è ancora andato: 25 secondi", Modo.dead("ts", started = false, stuckMs = 14_000, noDataMs = 14_000)); assertTrue("era già andato e non arriva più niente: 10", Modo.dead("ts", true, 14_000, 14_000))
        assertEquals(25_000L, Modo.waitMs("ts"))
    }

    @Test fun cheCosaDiceDavveroUnaProva() {
        assertTrue("immagine ferma", Fermo.proven(freeze = true, net = false, busy = false, http = 0)); assertTrue("404", Fermo.proven(false, true, false, 404)); assertTrue("formato rotto", Fermo.proven(false, false, false, 0))
        for (h in listOf(403, 429, 458, 503, 509)) assertFalse("occupato $h", Fermo.proven(false, true, true, h))
        assertFalse("muto: può essere solo lento", Fermo.proven(false, true, false, 0)); assertFalse("server in difficoltà", Fermo.proven(false, true, false, 500))
        for (h in listOf(429, 458, 509)) assertEquals(Fermo.SLOT_MS, Fermo.busyMs(h)); assertEquals(15_000L, Fermo.busyMs(403)); assertEquals(15_000L, Fermo.busyMs(503))
    }

    @Test fun ilRiposoSiFaSullIndirizzoGiusto() {
        assertTrue(Fermo.restAsIs(freeze = true, same = true, built = true, playing = true))
        assertFalse("in onda c'è ancora l'altro formato: si riapre", Fermo.restAsIs(true, same = false, built = true, playing = true))
        assertFalse(Fermo.restAsIs(true, true, built = false, playing = true)); assertFalse(Fermo.restAsIs(true, true, true, playing = false)); assertFalse(Fermo.restAsIs(false, true, true, true))
    }

    @Test fun laRadioConLaCopertinaNonEFerma() {
        // 256 kbit/s e una copertina ogni tanto: 4 secondi
        assertTrue(Fermo.lean(bytes = 140_000, ms = 4_000, total = 500_000))
        assertFalse("TV da 2 Mbit/s", Fermo.lean(1_000_000, 4_000, 1_800_000)); assertFalse("il TS arriva a pezzi: ne è già arrivato tanto", Fermo.lean(0, 4_000, 1_200_000))
        assertFalse("troppo presto per dirlo", Fermo.lean(10_000, 2_900, 10_000)); assertFalse(Fermo.lean(0, 0, 0))
        // radio da 700 e 1500 kbit/s: il conto dei dati non basta, ma al decoder non è arrivato quasi niente
        for (kb in listOf(700L, 1_500L)) { val b = kb * 1000 / 8 * 5; assertFalse(Fermo.lean(b, 5_000, b)); assertTrue("$kb kbit/s", Fermo.lean(b, 5_000, b, few = Fermo.few(1))) }
        assertTrue(Fermo.few(0)); assertFalse("al decoder arrivano dati: è una TV ferma", Fermo.few(30)); assertFalse("TV da 4 Mbit/s", Fermo.lean(2_500_000, 5_000, 2_500_000, few = true))
        assertTrue("un fotogramma dopo 8 secondi", Fermo.tick(8, 1)); assertFalse("è ripartito: ne arrivano tanti", Fermo.tick(8, 25)); assertFalse(Fermo.tick(1, 1)); assertFalse(Fermo.tick(8, 0))
        assertFalse(Fermo.slow(0)); assertFalse("una volta può essere un caso", Fermo.slow(1)); assertTrue(Fermo.slow(2))
        // allora valgono sempre i 10 secondi della 4.1.24
        assertEquals(Modo.FREEZE_SEC, Fermo.sec(again = true, dropping = false, slow = true)); assertEquals(6, Fermo.sec(true, false, false))
    }

    @Test fun lineaOccupataDallHlsDiPrimaSiAspetta() {
        assertFalse("nessun HLS scelto dall'app", Fermo.slotHold(1_000_000, 0))
        assertTrue(Fermo.slotHold(1_000_000, 999_000)); assertTrue(Fermo.slotHold(1_000_000, 1_000_000 - Fermo.SLOT_MS + 1))
        assertFalse("dopo quel tempo valgono le regole di sempre", Fermo.slotHold(1_000_000, 1_000_000 - Fermo.SLOT_MS)); assertFalse(Fermo.slotHold(1_000, 2_000))
        assertEquals(listOf(2_000L, 3_000L, 4_000L, 5_000L, 5_000L), (1..5).map { Fermo.slotWait(it) }); assertEquals(2_000L, Fermo.slotWait(0))
        // quante richieste al massimo mentre si aspetta
        var t = 0L; var n = 0
        while (Fermo.slotHold(1_000 + t, 1_000)) { n++; t += Fermo.slotWait(n) }
        assertTrue("$n", n in 5..10)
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

    /** i nomi che il pannello conosce: da «altro formato (HLS) · risolto» propone il «Formato HLS» per tutti */
    @Test fun iRimediHannoIlLoroNome() {
        assertEquals("ts-plain", Fermo.tsName(plain = true)); assertEquals("ts-special", Fermo.tsName(plain = false)); assertEquals("fmt-hls", Fermo.fmtName(hls = true)); assertEquals("fmt-ts", Fermo.fmtName(hls = false))
        assertEquals("ts", Fermo.base("ts-plain")); assertEquals("ts", Fermo.base("ts-special")); assertEquals("fmt", Fermo.base("fmt-hls")); assertEquals("fmt", Fermo.base("fmt-ts")); assertEquals("soft", Fermo.base("soft")); assertEquals("", Fermo.base(""))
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

    @Test fun fermaAiPrimiFotogrammiODopo() {
        assertTrue(Fermo.atStart(0)); assertTrue(Fermo.atStart(1)); assertTrue(Fermo.atStart(50))
        assertFalse("ferma dopo minuti di visione: può essere un singhiozzo", Fermo.atStart(51)); assertFalse(Fermo.atStart(9_000)); assertFalse(Fermo.atStart(-1))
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

    /* ---- 4.1.27, dopo la revisione del 27 dicembre: il cambio a 4 secondi resta dove serve e si toglie dove fa danno ---- */
    /** resta per l'immagine che si vede ed è ferma; un canale che non ha ancora mostrato niente si sta aprendo, e ha i tempi della 4.1.24 */
    @Test fun ilCambioDopoPochiSecondiSoloConLaPrimaImmagine() {
        assertTrue("la prima immagine si vede ed è ferma: si chiede e si cambia", Fermo.first(shown = true, frames = 1)); assertTrue(Fermo.first(true, Fermo.START_FRAMES))
        assertFalse("schermo nero, nessuna immagine ancora: può partire da solo, 10 secondi come sempre", Fermo.first(shown = false, frames = 0))
        assertFalse("senza la prima immagine i contatori non bastano", Fermo.first(false, 1)); assertFalse(Fermo.first(false, 30))
        assertFalse("un'anteprima che andava già (fotogrammi contati da lì) non è un canale appena aperto", Fermo.first(true, 500)); assertFalse(Fermo.first(true, Fermo.START_FRAMES + 1))
    }

    /** server giù per 12-20 secondi e poi il canale va: mentre si passa all'HLS che il server ha appena detto di avere niente «Canale non disponibile» */
    @Test fun mentreSiPassaAllAltroFormatoNienteMessaggio() {
        assertFalse(Fermo.stopNow(early = true, ladder = false, more = false)); assertFalse(Fermo.stopNow(true, true, false))
        assertFalse("la scala ha ancora rimedi", Fermo.stopNow(early = false, ladder = true, more = true))
        assertTrue("rimedi finiti: come prima", Fermo.stopNow(false, true, false)); assertTrue("nessuna scala: come nella 4.1.24", Fermo.stopNow(false, false, false)); assertTrue(Fermo.stopNow(false, false, true))
    }

    /** i 6 secondi solo dove non fanno danno: mai su un canale mai visto (il messaggio non deve arrivare prima che nella 4.1.24), mai ai primi
     *  fotogrammi della riapertura di controllo o dell'altro formato messo dall'app (prima l'HLS in prova fermo si lasciava dopo 6) */
    @Test fun iSeiSecondiSoloDoveNonFannoDanno() {
        assertTrue("si è già fermata, il canale si è visto, il rimedio in prova non è il controllo", Fermo.again(hit = true, seen = true, start = true, unsure = false))
        assertTrue("non più ai primi fotogrammi", Fermo.again(true, true, start = false, unsure = true))
        assertFalse("prima immagine ferma dell'episodio", Fermo.again(hit = false, seen = true, start = false, unsure = false))
        assertFalse("canale mai visto: sempre 10", Fermo.again(true, seen = false, start = true, unsure = false)); assertFalse(Fermo.again(true, false, false, false))
        assertFalse("controllo o altro formato ai primi fotogrammi: 10", Fermo.again(true, true, start = true, unsure = true))
        // canale mai visto, un indirizzo solo: quattro tentativi da 10 secondi, come nella 4.1.24, non 10 + 6 + 6 + 6
        assertEquals(4 * Modo.FREEZE_SEC, (0 until Modo.TRIES).sumOf { Fermo.sec(Fermo.again(hit = it > 0, seen = false, start = true, unsure = false), dropping = false) })
        assertEquals("l'HLS in prova, fermo ai primi fotogrammi, ha i suoi 10 secondi", Modo.FREEZE_SEC, Fermo.sec(Fermo.again(true, true, true, unsure = true), false))
    }

    /** un TS che cade ogni 5-9 secondi con l'HLS dal formato rotto («Come MirkoTeam» senza x.vero): fra un guaio e l'altro il canale si vede, le
     *  pause restano quelle del profilo. Prima crescevano fino a 30 secondi */
    @Test fun lePauseLungheSoloSeNonSiVedeNiente() {
        assertEquals(0, Fermo.dry(7, sec = FermoFmt.SEEN_SEC, held = false)); assertEquals(8, Fermo.dry(7, sec = 0, held = false)); assertEquals(8, Fermo.dry(7, FermoFmt.SEEN_SEC - 1, false))
        assertEquals("aspettare la linea occupata non è un tentativo", 7, Fermo.dry(7, 0, held = true))
        var dry = 0; val waits = ArrayList<Long>()
        repeat(40) { i -> dry = Fermo.dry(dry, if (i % 2 == 0) 7 else 0, false); waits.add(Fermo.waitMs(800L, freeze = false, stepped = false, slow = true, fails = dry)) }
        assertEquals("TS che dà 7 secondi, HLS che dà errore, a turno: sempre le pause del profilo", setOf(800L), waits.toSet())
        dry = 0; val none = (1..9).map { dry = Fermo.dry(dry, 0, false); Fermo.waitMs(800L, false, false, true, dry) }
        assertEquals("se non si vede mai niente le pause si allungano come prima", listOf(800L, 800L, 800L, 800L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L), none)
    }

    /** con «Come MirkoTeam» senza x.vero il profilo passava già all'altro formato al secondo guaio: l'appunto non lo deve far arrivare più tardi,
     *  e nemmeno prima del TS. È il secondo gradino, dopo uno sull'indirizzo di partenza. Per primo (com'era) un HLS che si sa guasto si
     *  riprovava a ogni apertura prima del TS, che magari al secondo collegamento andava: 25,8 secondi ogni volta al posto di 12,8 */
    @Test fun conMirkoTeamSenzaVeroLAltroFormatoVaPerSecondo() {
        assertTrue(Fermo.fmtLast(no = true, useless = false, turns = false)); assertTrue(Fermo.fmtLast(false, true, false)); assertFalse(Fermo.fmtLast(false, false, false))
        assertFalse(Fermo.fmtLast(no = false, useless = true, turns = true)); assertFalse(Fermo.fmtLast(true, false, true))
        assertTrue(Fermo.fmtSecond(no = false, useless = true, turns = true)); assertTrue(Fermo.fmtSecond(true, false, true))
        assertFalse("senza appunto e senza un «no» resta al suo posto", Fermo.fmtSecond(false, false, true)); assertFalse("gli altri profili: per ultimo", Fermo.fmtSecond(true, true, false))
        fun st(atStart: Boolean, ts: Boolean, soft: Boolean, vlc: Boolean, turns: Boolean, skip: String = "") =
            Fermo.steps(atStart, ts, soft, true, vlc, skip, fmtLast = Fermo.fmtLast(false, true, turns), fmtSecond = Fermo.fmtSecond(false, true, turns))
        assertEquals(listOf("ts", "fmt", "soft"), st(true, true, true, false, turns = true)); assertEquals(listOf("ts", "soft", "fmt"), st(true, true, true, false, turns = false))
        assertEquals("dopo un po' di visione: il controllo, poi l'altro formato", listOf("same", "fmt", "ts", "soft"), st(false, true, true, false, true))
        assertEquals("VLC resta sempre l'ultimo", listOf("ts", "fmt", "soft", "vlc"), st(true, true, true, true, true)); assertEquals(listOf("soft", "fmt", "vlc"), st(true, false, true, true, true))
        assertEquals("niente altro da provare: resta lui", listOf("fmt"), st(true, false, false, false, true)); assertEquals(listOf("fmt", "vlc"), st(true, false, false, true, true))
        assertEquals(listOf("ts", "fmt"), st(true, true, false, false, true)); assertEquals(listOf("same", "fmt", "soft"), st(false, true, true, false, true, skip = "ts"))
        for (a in listOf(true, false)) for (b in listOf(true, false)) for (c in listOf(true, false)) for (d in listOf(true, false)) for (skip in listOf("", "ts", "soft")) {
            val s = st(a, b, c, d, true, skip); val plain = st(a, b, c, d, false, skip)
            assertEquals("gli stessi gradini di quando va per ultimo, in un altro ordine", plain.toSet(), s.toSet()); assertEquals(s.size, s.toSet().size)
            assertTrue("mai dopo il secondo posto", s.indexOf("fmt") <= 1); if (d) assertEquals("vlc", s.last())
            if (s.size > 1 && s[1] != "vlc") assertEquals("se c'è un gradino sull'indirizzo di partenza viene prima", 1, s.indexOf("fmt"))
        }
    }

    /* ---- seconda revisione (27 dicembre 2026) ---- */
    /** il cambio dopo 4 secondi riapre dopo 0,8 secondi con tutti e due i profili: con «Come MaxPlayer» erano 2, l'HLS arrivava 1,2 secondi dopo */
    @Test fun ilCambioDopoPochiSecondiRiapreSubito() {
        for (wait in listOf(0L, 800L, 2_000L, 4_000L, 30_000L)) for (freeze in listOf(true, false)) for (stepped in listOf(true, false)) for (slow in listOf(true, false)) for (fails in 1..9)
            assertEquals(Fermo.MIN_WAIT_MS, Fermo.waitMs(wait, freeze, stepped, slow, fails, early = true))
        assertEquals("senza il cambio resta com'era: MaxPlayer 2 secondi", 2_000L, Fermo.waitMs(2_000L, true, true, false, 1)); assertEquals(2_000L, Fermo.waitMs(2_000L, true, true, false, 1, early = false))
    }

    /** canale mai visto con un indirizzo solo: fra un gradino e l'altro restano le pause del profilo. Con quelle corte «Come MaxPlayer» arrivava
     *  al messaggio in 53 secondi, la 4.1.24 in 55, e un canale che si riprendeva in quei due secondi lo trovava già fermo */
    @Test fun unIndirizzoSoloMaiVistoTieneLePauseDelProfilo() {
        assertFalse(Fermo.stepFast(seen = false, addresses = 1)); assertTrue(Fermo.stepFast(true, 1)); assertTrue(Fermo.stepFast(false, 2)); assertTrue(Fermo.stepFast(true, 2))
        fun pauses(mode: Int, fast: Boolean) = (1 until Modo.TRIES).map { Fermo.waitMs(Modo.delayMs(mode, it), freeze = true, stepped = fast, slow = false, fails = it) }
        assertEquals("MaxPlayer, come nella 4.1.24: 2, 4, 8 secondi", listOf(2_000L, 4_000L, 8_000L), pauses(Modo.MAX, Fermo.stepFast(false, 1)))
        assertEquals("prima: 2, 2, 2", listOf(2_000L, 2_000L, 2_000L), pauses(Modo.MAX, true))
        assertEquals("MirkoTeam: uguale in tutti e due i modi", pauses(Modo.MIRKO, true), pauses(Modo.MIRKO, Fermo.stepFast(false, 1)))
        // quattro tentativi da 10 secondi più le pause: il messaggio non arriva prima che nella 4.1.24
        for (mode in listOf(Modo.MIRKO, Modo.MAX)) assertEquals(Modo.TRIES * Modo.FREEZE_SEC * 1000L + (1 until Modo.TRIES).sumOf { Modo.delayMs(mode, it) },
            Modo.TRIES * Fermo.sec(Fermo.again(true, seen = false, start = true, unsure = false), false) * 1000L + pauses(mode, Fermo.stepFast(false, 1)).sum())
    }

    /** l'appunto «la domanda ha fatto chiudere il TS» solo sul canale a cui la domanda è stata fatta */
    @Test fun lAppuntoDellaDomandaSoloSulSuoCanale() {
        for (a in listOf(Fermo.ASKING, Fermo.YES, Fermo.NO, Fermo.MAYBE)) assertTrue("$a", Fermo.cutNote(cut = true, answer = a, noted = ""))
        assertFalse("il cliente ha cambiato canale subito dopo la domanda: su quello nuovo nessuno ha chiesto niente", Fermo.cutNote(true, Fermo.NONE, ""))
        assertFalse("un appunto c'è già", Fermo.cutNote(true, Fermo.YES, "no-hls")); assertFalse("il collegamento non è caduto per la domanda", Fermo.cutNote(false, Fermo.YES, ""))
    }

    /** lasciando l'altro formato l'appunto si scrive subito, tranne quando quello di partenza non ha mai mostrato niente e l'altro sì */
    /** (ritocchi) mentre il canale nuovo si prepara i guai di quello di prima non contano, e su di lui non si chiede e non si cambia niente. Ma se
     *  il canale nuovo non si può aprire (tolto dall'elenco, per adulti) ed esce la scritta, dietro resta quello di prima: da lì torna a essere
     *  curato, come nella 4.1.24 */
    @Test fun mentreIlCanaleNuovoSiPreparaQuelloDiPrimaNonSiTocca() {
        assertFalse("nessun cambio canale in corso", Fermo.changing(wait = false, lost = false)); assertTrue(Fermo.changing(wait = true, lost = false))
        assertFalse("il canale scelto non si apre: non si prepara più niente", Fermo.changing(wait = true, lost = true)); assertFalse(Fermo.changing(wait = false, lost = true))
        assertEquals(3, Fermo.ASK_SEC); assertEquals(4, Fermo.FIRST_SEC)
        assertFalse(Fermo.askNow(fresh = true, frozen = 2, changing = false)); assertTrue(Fermo.askNow(fresh = true, frozen = 3, changing = false))
        assertFalse("la domanda sarebbe sul canale di prima", Fermo.askNow(fresh = true, frozen = 9, changing = true)); assertFalse(Fermo.askNow(fresh = false, frozen = 9, changing = false))
        assertTrue(Fermo.earlyNow(fresh = true, frozen = 4, answer = Fermo.YES, changing = false)); assertFalse(Fermo.earlyNow(fresh = true, frozen = 3, answer = Fermo.YES, changing = false))
        for (a in listOf(Fermo.NONE, Fermo.ASKING, Fermo.NO, Fermo.MAYBE)) assertFalse("senza il sì del server: $a", Fermo.earlyNow(fresh = true, frozen = 9, answer = a, changing = false))
        assertFalse("il cambio sarebbe sul canale di prima", Fermo.earlyNow(fresh = true, frozen = 9, answer = Fermo.YES, changing = true))
        assertFalse(Fermo.earlyNow(fresh = false, frozen = 9, answer = Fermo.YES, changing = false))
    }

    /** (ritocchi) una risposta lenta, partita per il canale di prima o per un'altra domanda, non passa per quella che si aspetta adesso */
    @Test fun laRispostaValeSoloPerLaSuaDomanda() {
        assertTrue(Fermo.answerMine(asked = 5, last = 5, chosen = 2, now = 2, state = Fermo.ASKING))
        assertFalse("dopo è partita un'altra domanda (canale nuovo, o indirizzo di partenza cambiato)", Fermo.answerMine(asked = 5, last = 6, chosen = 2, now = 2, state = Fermo.ASKING))
        assertFalse("il cliente ha scelto un altro canale", Fermo.answerMine(asked = 5, last = 5, chosen = 2, now = 3, state = Fermo.ASKING))
        for (st in listOf(Fermo.NONE, Fermo.YES, Fermo.NO, Fermo.MAYBE)) assertFalse("non si aspetta più niente: $st", Fermo.answerMine(5, 5, 2, 2, st))
        // (passo 2) l'indirizzo di partenza è girato: lo stato è tornato «nessuna», e la risposta in viaggio è fuori anche con lo stesso numero.
        // Se poi parte una domanda nuova prende il numero dopo: quella vecchia resta fuori, quella nuova vale
        assertFalse(Fermo.answerMine(asked = 5, last = 5, chosen = 2, now = 2, state = Fermo.NONE))
        assertFalse(Fermo.answerMine(asked = 5, last = 6, chosen = 2, now = 2, state = Fermo.ASKING)); assertTrue(Fermo.answerMine(asked = 6, last = 6, chosen = 2, now = 2, state = Fermo.ASKING))
    }

    /** (passo 2) mentre il canale nuovo si prepara un errore del lettore o un flusso chiuso si tengono da parte: arrivano una volta sola */
    @Test fun ilGuaioDiUnaVoltaSolaSiTieneDaParte() {
        assertTrue(Fermo.lateKeep("error"))
        assertFalse("l'immagine ferma la ritrova il controllo dopo", Fermo.lateKeep("freeze")); assertFalse("e anche i dati che non arrivano", Fermo.lateKeep("stall"))
    }

    @Test fun lasciandoLAltroFormatoLAppuntoSiScriveSeSiSaQualcosa() {
        assertTrue("il TS aveva mostrato la sua immagine: subito", Fermo.noteNow(homeSeen = true, otherSeen = true)); assertTrue(Fermo.noteNow(true, false))
        assertTrue("nessuno dei due ha mostrato niente: che l'altro non è servito è vero comunque", Fermo.noteNow(false, false))
        assertFalse("il TS mai, l'HLS sì: è l'unico che ogni tanto va, si aspetta di vedere se il canale va senza", Fermo.noteNow(homeSeen = false, otherSeen = true))
    }

    /** il motivo quando si lascia l'HLS perché si ferma troppo: comincia come gli altri, e con le prove sta nei 120 caratteri del pannello */
    @Test fun ilMotivoDelleFermate() {
        assertEquals("immagine ferma da 4 s (la terza volta)", Fermo.stopWhy(frozen = true, sec = 4, hops = false)); assertEquals("fermo da 4 s (la terza volta)", Fermo.stopWhy(false, 4, false))
        assertEquals("immagine ferma da 3 s (3 fermate in un minuto)", Fermo.stopWhy(true, 3, hops = true)); assertEquals("fermo da 2 s (3 fermate in un minuto)", Fermo.stopWhy(false, 2, true))
        // sull'HLS le prove non hanno la lettura del TS né i riattacchi: anche con numeri grandi ci sta tutto
        for (frozen in listOf(true, false)) for (hops in listOf(true, false))
            assertTrue((Fermo.stopWhy(frozen, 59, hops) + Fermo.proof(999_999, 999, 99_999, 0, -1, null, true)).length <= Fermo.WHY_MAX)
    }

    /**
     * Qui non si prova il lettore: si guarda solo che le righe che chiamano le regole ci siano ancora nel suo sorgente, così chi le toglie se
     * ne accorge. Che le regole facciano la cosa giusta lo dicono le prove qui sopra e in FermoFmtTest; che il lettore, messo insieme, si
     * comporti bene lo dice solo la simulazione fatta a parte (non sta nel progetto) e, alla fine, una TV vera
     */
    @Test fun leRigheDelLettoreCheChiamanoLeRegoleCiSonoAncora() {
        val pa = java.io.File("src/main/java/com/kairos/xc/PlayerActivity.kt").readText()
        fun body(name: String): String { val i = pa.indexOf("    private fun $name("); assertTrue(name, i >= 0); val one = pa.substring(i, pa.indexOf('\n', i)); return if (one.trimEnd().endsWith("}")) one else pa.substring(i, pa.indexOf("\n    }\n", i)) }
        assertTrue("l'appunto va sul disco subito", body("fermoWrite").contains("FermoMemo.note(fermoKey(), n)"))
        assertTrue("quando si lascia l'altro formato, se si sa qualcosa", body("fermoLeave").contains("if (Fermo.noteNow(fermoHomeSeen, otherSeen = !fermoFmt.trial)) fermoWrite(note) else { fermoNoted = note; fermoPending = note }"))
        assertTrue(body("fermoFirstImage").contains("if (fermo && fermoOpenIdx == fermoStartIdx) fermoHomeSeen = true")); assertTrue("chiamata alla prima immagine", pa.contains("            if (live) modeShown = true // 4.1.26: da qui il canale «si è visto»\n            fermoFirstImage()\n"))
        assertTrue("quando il server dice di no, o che la linea è occupata", body("fermoAsk").contains("if (a != Fermo.YES && fermo && (!black || sure)) fermoWrite("))
        assertTrue("l'appunto tenuto da parte si scrive quando il canale va senza", body("fermoGood").contains("else if (!fermoAway && fermoPending.isNotEmpty()) fermoWrite(fermoPending)"))
        assertTrue("messo dopo pochi secondi e partito bene, l'appunto «è partito piano» resta", body("fermoGood").contains("if (fermoAway && !fermoFmt.early && fermoNoted.isNotEmpty())"))
        val check = body("checkMode")
        assertTrue(check.contains("val first = fermo && Fermo.first(chanShown, if (loan != null) n else (n - fermoN0).coerceAtLeast(0))"))
        assertTrue(check.contains("val fresh = first && !fermoAway && fermoHits == 0 && fermoRestUntil == 0L && !modePlayed && !dropping && !slow"))
        // (28 dicembre) «butta fotogrammi» = lo fa in più secondi fermi: si conta a ogni controllo, prima di segnare il contatore di adesso
        assertTrue(check.contains("        frzDrops = Fermo.dropSec(frzDrops, modeFrozen, dr > modeD)\n")); assertTrue(check.contains("        val dropping = Fermo.dropping(frzDrops)\n"))
        assertTrue("prima si conta, poi si segna", check.indexOf("frzDrops = Fermo.dropSec(") in 0 until check.indexOf("        modeQ = q; modeD = dr\n"))
        assertTrue("e dopo aver contato i secondi fermi", check.indexOf("        modeFrozen = if (p.isPlaying && pos != modePos && n == modeN && !still && !radio) modeFrozen + 1 else 0\n") in 0 until check.indexOf("frzDrops = Fermo.dropSec("))
        assertEquals("i secondi da aspettare si decidono con quel conto, in un posto solo", 2, check.split("dropping, slow)").size); assertFalse(check.contains("dr > frzD0"))
        assertTrue(check.contains("Fermo.again(fermoHits > 0 || fermoRestUntil != 0L, modeShown, start, fermoTry == Fermo.SAME || fermoAway)"))
        assertTrue(check.contains("if (fermoAway) when (fermoFmt.note(now, fermoMoveSec, modeStartMs(), fermoNoted.isNotEmpty())) {"))
        assertTrue(check.contains("FermoFmt.WRITE -> fermoWrite(Fermo.note(fmt == \"hls\", proven = false))")); assertTrue(check.contains("FermoFmt.STAYS -> fermoWrite(Fermo.late(fmt == \"hls\"))")); assertTrue(check.contains("FermoFmt.DROP -> { FermoMemo.forget(fermoKey()); fermoNoted = \"\" }"))
        assertTrue(check.contains("val stop = if (fermoAway) fermoFmt.watch(now, moving, fermoMoveSec, p.isPlaying, slow, off = changing) else { fermoFmt.rest(); FermoFmt.STAY }"))
        // (ritocchi) mentre il canale nuovo si prepara: niente domanda, niente cambio, niente riapertura per il canale di prima
        assertTrue(check.contains("val changing = Fermo.changing(diaWait, fermoGone)")); assertTrue(check.contains("if (Fermo.askNow(fresh, modeFrozen, changing)) fermoAsk()"))
        assertTrue(check.contains("fermoEarly = Fermo.earlyNow(fresh, modeFrozen, fermoAnswer, changing)")); assertTrue(check.contains("else if (!Fermo.resting(now, fermoRestUntil) && !changing) {"))
        assertTrue("ogni domanda con il suo numero", body("fermoAsk").contains("val my = tuneSeq; val asked = ++fermoAskN")); assertTrue(body("fermoAsk").contains("if (Fermo.answerMine(asked, fermoAskN, my, tuneSeq, fermoAnswer)) {"))
        assertTrue("canale scelto: le risposte ancora in viaggio non valgono più", body("fermoOpen").contains("fermoAnswer = Fermo.NONE; fermoAskN++;"))
        val tune = body("tune")
        assertTrue(tune.contains("if (!variant && !retry) { diaWait = lent == null; fermoGone = false; fermoLate = null }"))
        assertEquals("le due uscite con la scritta: tolto dall'elenco, per adulti", 2, tune.split("if (my == tuneSeq && !isFinishing) { fermoGone = true; hideSpin(); showMsg(\"Canale non più disponibile").size - 1)
        // (passo 2) e in tutte e due il guaio di una volta sola tenuto da parte si rifà, dopo la scritta
        assertEquals(2, tune.split("fermoRedo() } }").size - 1); assertTrue(tune.contains("showMsg(\"Canale non più disponibile: elenco aggiornato, scegline un altro.\"); loadIds(); fermoRedo() } }"))
        assertTrue(tune.contains("showMsg(\"Canale non più disponibile: scegline un altro.\"); fermoRedo() } }")); assertFalse("con la VPN obbligatoria spenta no", tune.contains("showMsg(VpnGate.BLOCKED_MSG); fermoRedo()"))
        assertTrue(body("fermoRedo").contains("val f = fermoLate; fermoLate = null; f?.invoke()"))
        assertTrue("ogni riapertura lo butta via", body("startUrl").contains("        fermoLate = null "))
        assertTrue("con la VPN obbligatoria spenta il canale di prima non si riapre", tune.contains("if (my == tuneSeq && !isFinishing) { hideSpin(); showMsg(VpnGate.BLOCKED_MSG);")); assertEquals(2, tune.split("fermoGone = true").size - 1)
        assertTrue(check.contains("stop != FermoFmt.STAY -> {")); assertTrue(check.contains("Fermo.stopWhy(fermoFmt.stopFrozen, fermoFmt.stopSec, hops = stop == FermoFmt.HOP)"))
        assertTrue("il video dell'indirizzo di partenza si tiene a mente", check.contains("if (fermoOpenIdx == fermoStartIdx) p.videoFormat?.let { fermoVidH = it.height; fermoVidMime = it.sampleMimeType }"))
        assertTrue(body("fermoSoftOk").contains("Fermo.softOk(f?.height ?: fermoVidH, f?.sampleMimeType ?: fermoVidMime, Line.device())"))
        val fail = body("modeFail")
        assertTrue("mentre il canale nuovo si prepara i guai di quello di prima non contano; quello di una volta sola si tiene da parte",
            fail.contains("        if (fermo && Fermo.changing(diaWait, fermoGone)) { if (Fermo.lateKeep(kind)) fermoLate = { modeFail(kind, why, net, refused, busy, http, code) }; return }\n"))
        // (passo 2) quando gira l'indirizzo di partenza la risposta in viaggio non vale più perché non si sta più aspettando: il numero non serve
        assertTrue(fail.contains("if (urlIdx != was) { fermoStartIdx = urlIdx; fermoFmt.open(); fermoAnswer = Fermo.NONE; fermoVidH = 0;"))
        assertTrue(fail.contains("if (Fermo.stopNow(early, ladder, fermoMore()))")); assertTrue(fail.contains("fermoGo(cause, early = true)"))
        assertTrue("la domanda ha fatto chiudere un TS che intanto era partito: non lo si lascia", fail.contains("(cut && modeShown && !moved && !modePlayed && fermoFmt.left == 0 && fermoAnswer == Fermo.YES)"))
        assertTrue(fail.contains("val moved = fermoMoveSec >= FermoFmt.MOVE_SEC")); assertTrue("e non si chiede più per un giorno", fail.contains("if (Fermo.cutNote(cut, fermoAnswer, fermoNoted)) fermoWrite("))
        assertTrue(fail.contains("modeDry = Fermo.dry(modeDry, fermoMoveSec, held)"))
        assertTrue(fail.contains("Fermo.waitMs(wait, kind == \"freeze\", (rung != null || rested || left || turn) && Fermo.stepFast(modeShown, urls.size), shown && (!net || (!vero && !modePlayed)), modeDry, early || ((noHls || go) && urlIdx != was))"))
        assertTrue(body("fermoStep").contains("fmtLast = Fermo.fmtLast(no, useless, turns), fmtSecond = Fermo.fmtSecond(no, useless, turns))"))
        assertTrue(body("fermoStep").contains("val no = fermoAnswer == Fermo.NO; val useless = !neroFast && FermoMemo.useless(fermoNoted, fermoOtherHls()); val turns = !vero && mode == Modo.MIRKO"))
        assertTrue(body("fermoGo").contains("fermoFmt.arrive(mono(), early)"))
    }

    /* ---- sul disco solo gli appunti di che cosa NON serve ---- */
    private val hour = 3_600_000L
    private val day = 24 * hour
    private fun none() = emptyMap<String, Pair<String, Long>>()

    /** 4.1.27 (il titolare: «Togli la memoria»): nessun rimedio si può più scrivere, e quelli della prova 4.1.26 non valgono niente */
    @Test fun nessunRimedioSiRicorda() {
        for (old in listOf("fmt-hls", "fmt-ts", "ts-plain", "ts-special", "soft", "vlc", "same", "once-hls", "once-ts", "bad-hls", "bad-ts", "")) {
            assertEquals(old, 0L, FermoMemo.life(old)); assertEquals("non si scrive: $old", none(), FermoMemo.write(none(), "k", old, 1_000L))
            assertEquals("se c'è già non si legge: $old", "", FermoMemo.noted(mapOf("k" to (old to 1_000L)), "k", 1_001L)); assertFalse(FermoMemo.calm(old, true)); assertFalse(FermoMemo.calm(old, false))
        }
        val m = mapOf("a" to ("once-hls" to 1_000L), "b" to ("bad-ts" to 1_000L), "c" to ("no-hls" to 1_000L))
        assertEquals("alla pulizia restano solo gli appunti veri", setOf("c"), FermoMemo.live(m, 2_000L).keys)
    }

    @Test fun lAppuntoValeTreGiorniOUno() {
        val n = FermoMemo.write(none(), "k", Fermo.note(hls = true, proven = true), 1_000L)
        assertEquals("no-hls", FermoMemo.noted(n, "k", 1_000L + 3 * day - 1)); assertEquals("dopo tre giorni si riprova", "", FermoMemo.noted(n, "k", 1_000L + 3 * day)); assertEquals("", FermoMemo.noted(n, "altro", 2_000L)); assertEquals("orologio tornato indietro", "", FermoMemo.noted(n, "k", 0L))
        val b = FermoMemo.write(none(), "k", Fermo.note(hls = true, proven = false), 1_000L)
        assertEquals("busy-hls", FermoMemo.noted(b, "k", 1_000L + 24 * hour - 1)); assertEquals("nessuna risposta: un giorno", "", FermoMemo.noted(b, "k", 1_000L + 24 * hour))
        assertEquals("no-ts", Fermo.note(false, true)); assertEquals("busy-ts", Fermo.note(false, false))
        assertEquals("uno per canale, vale l'ultimo", mapOf("k" to ("no-ts" to 5_000L)), FermoMemo.write(n, "k", "no-ts", 5_000L)); assertEquals(none(), FermoMemo.write(none(), "", "no-hls", 1L))
        var big = none(); for (i in 1..200) big = FermoMemo.write(big, "c$i", "no-hls", 1_000L + i)
        assertEquals(FermoMemo.MAX, big.size); assertEquals("restano i più recenti", "no-hls", FermoMemo.noted(big, "c200", 2_000L)); assertEquals("", FermoMemo.noted(big, "c50", 2_000L))
        assertEquals("scrivendone uno gli scaduti se ne vanno", setOf("nuovo"), FermoMemo.write(b, "nuovo", "no-ts", 30 * hour).keys)
    }

    @Test fun conUnAppuntoNonSiCambiaInFretta() {
        assertTrue(FermoMemo.calm("no-hls", hls = true)); assertTrue(FermoMemo.calm("busy-hls", true)); assertTrue(FermoMemo.calm("busy-ts", false)); assertFalse("il pannello ha cambiato formato: l'altro adesso è il TS", FermoMemo.calm("busy-hls", false))
        assertTrue("non serve: nella scala è l'ultimo", FermoMemo.useless("no-hls", true)); assertFalse("nessuna risposta non è una bocciatura: resta al suo posto", FermoMemo.useless("busy-hls", true)); assertFalse(FermoMemo.useless("no-hls", false))
    }
}
