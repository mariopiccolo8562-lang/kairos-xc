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
        // 4.1.27: subito dopo l'altro formato c'è il ritorno all'indirizzo di partenza («same»), prima di ogni altro rimedio
        assertEquals(listOf("fmt", "same", "ts", "soft", "vlc"), Fermo.steps(atStart = true, ts = true, soft = true, altFmt = true, vlc = true))
        assertEquals("canale già visto: niente VLC", listOf("fmt", "same", "ts", "soft"), Fermo.steps(true, true, true, true, false))
        assertEquals("si parte dall'HLS: l'altro formato è il TS, la lettura del TS non c'entra", listOf("fmt", "same", "soft"), Fermo.steps(true, false, true, true, false))
        assertEquals("un indirizzo solo: resta la lettura del TS", listOf("ts", "soft"), Fermo.steps(true, true, true, false, false))
        assertEquals("niente da cambiare: resta la riapertura di prima, mai una scala vuota", listOf("same"), Fermo.steps(true, false, false, false, false))
    }

    @Test fun fermaDopoUnPoDiVisionePrimaIlControllo() {
        assertEquals(listOf("same", "fmt", "ts", "soft", "vlc"), Fermo.steps(atStart = false, ts = true, soft = true, altFmt = true, vlc = true))
        assertEquals(listOf("same", "fmt", "soft"), Fermo.steps(false, false, true, true, false))
        assertEquals("decoder scelto dal pannello", listOf("same", "fmt", "ts"), Fermo.steps(false, true, false, true, false))
        assertEquals(listOf("same"), Fermo.steps(false, false, false, false, false))
        assertEquals("ferma appena aperto ma per tutti i dieci secondi: quello di partenza li ha già avuti", listOf("fmt", "ts", "soft"), Fermo.steps(true, true, true, true, false, quick = false))
        for (st in listOf(true, false)) for (a in listOf(true, false)) for (b in listOf(true, false)) for (c in listOf(true, false)) for (d in listOf(true, false)) for (last in listOf(true, false)) for (skip in listOf("", "ts", "soft", "fmt")) {
            val s = Fermo.steps(st, a, b, c, d, skip, last)
            assertTrue("mai vuota", s.isNotEmpty()); assertEquals("nessun doppione", s.size, s.toSet().size)
            val order = if (last) listOf("same", "ts", "soft", "fmt", "vlc") else if (st) listOf("fmt", "same", "ts", "soft", "vlc") else listOf("same", "fmt", "ts", "soft", "vlc")
            assertEquals("sempre nello stesso ordine", s, order.filter { it in s })
            if (!st) assertEquals("dopo un po' di visione il primo gradino è il controllo", "same", s.first())
            if (st && c && skip != "fmt" && !last) {
                assertEquals("appena aperto: per primo l'altro formato", "fmt", s.first())
                assertEquals("e subito dopo l'indirizzo di partenza", "same", s[1])
            }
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
        // 4.1.27: dove l'altro formato non era servito si richiede prima un'altra volta quello in uso
        assertFalse(Fermo.flip(false, true, true, false, 1, useless = true)); assertTrue(Fermo.flip(false, true, true, false, 2, useless = true))
        assertTrue(Fermo.flip(false, false, false, false, 2, useless = true)); assertFalse(Fermo.flip(true, true, true, false, 2, useless = true))
    }

    /* ---- 4.1.27 ---- */
    @Test fun lAltroFormatoEUnaProvaPoiSiTornaAllIndirizzoDiPartenza() {
        val s = Fermo.steps(atStart = true, ts = true, soft = true, altFmt = true, vlc = false)
        assertEquals("fmt", Fermo.next(0, s))
        assertTrue("in prova dopo 4 secondi: al primo guaio si torna indietro", Fermo.quickTry("fmt-hls", 1, s)); assertTrue(Fermo.quickTry("fmt-ts", 1, s))
        assertEquals("il gradino dopo è l'indirizzo di partenza", "same", Fermo.next(1, s))
        // e lì valgono i 10 secondi: un canale che parte da solo dopo 5-9 secondi si vede
        assertEquals(Modo.FREEZE_SEC, Fermo.sec(again = false, dropping = false))
        assertFalse("sull'indirizzo di partenza non è più una prova", Fermo.quickTry("same", 2, s)); assertFalse(Fermo.quickTry("ts-plain", 3, s)); assertFalse(Fermo.quickTry("", 0, emptyList()))
        val seen = Fermo.steps(atStart = false, ts = true, soft = true, altFmt = true, vlc = false)
        assertFalse("ferma dopo un po' di visione: il controllo si è già fatto, l'altro formato ha i suoi tentativi", Fermo.quickTry("fmt-hls", 2, seen))
        // tempo per far vedere qualcosa: più corto dei 15-25 secondi di sempre, più lungo per chi vuole più scorta
        assertEquals(8_000L, Fermo.tryMs(2_500)); assertEquals(13_000L, Fermo.tryMs(7_500)); assertTrue(Fermo.tryMs(2_500) < Modo.waitMs("hls"))
    }

    /** la prova dopo 4 secondi ha trovato la linea occupata, o l'HLS ci mette più di 8 secondi: non è una bocciatura */
    @Test fun unaProvaCheNonDiceNienteSiRifaPrimaDegliAltriRimedi() {
        assertTrue("immagine ferma", Fermo.proven(freeze = true, net = false, busy = false, http = 0)); assertTrue("404", Fermo.proven(false, true, false, 404)); assertTrue("formato rotto", Fermo.proven(false, false, false, 0))
        for (h in listOf(403, 429, 458, 503, 509)) assertFalse("occupato $h", Fermo.proven(false, true, true, h))
        assertFalse("rete", Fermo.proven(false, true, false, 0)); assertFalse("server in difficoltà", Fermo.proven(false, true, false, 500)); assertFalse("muto: può essere solo lento", Fermo.proven(false, true, false, 0))
        val s = Fermo.steps(true, true, true, true, true)
        val a = Fermo.again(s, 1)
        assertEquals(listOf("fmt", "same", "fmt", "ts", "soft", "vlc"), a)
        assertEquals("prima l'indirizzo di partenza", "same", Fermo.next(1, a)); assertEquals("se resta fermo, subito l'altro formato", "fmt", Fermo.next(2, a)); assertEquals("ts", Fermo.next(3, a))
        assertFalse("la seconda volta ha tutto il suo tempo, e la linea occupata si aspetta", Fermo.quickTry("fmt-hls", 3, a))
        assertEquals("un solo ritorno", listOf("fmt", "same", "fmt"), Fermo.again(Fermo.steps(true, false, false, true, false), 1))
        // quanto si aspetta la linea: chi dice «troppi collegamenti» può contarne uno chiuso per mezzo minuto
        for (h in listOf(429, 458, 509)) assertEquals(Fermo.SLOT_MS, Fermo.busyMs(h)); assertEquals(15_000L, Fermo.busyMs(403)); assertEquals(15_000L, Fermo.busyMs(503))
        // e con quelle pause una linea che si libera dopo 8, 15 o 30 secondi viene presa
        for (free in listOf(8_000L, 15_000L, 30_000L)) { var t = 0L; var n = 0; while (t < free) { assertTrue(t < Fermo.busyMs(458)); t += Fermo.slotWait(++n) }; assertTrue("$free: $n richieste", n <= 9) }
    }

    /** 4.1.27: prima del riposo si lascia tutto com'è solo se in onda c'è davvero l'indirizzo di partenza, non l'ultimo rimedio provato */
    @Test fun ilRiposoSiFaSullIndirizzoGiusto() {
        assertTrue(Fermo.restAsIs(freeze = true, same = true, built = true, playing = true))
        assertFalse("in onda c'è ancora l'altro formato: si riapre", Fermo.restAsIs(true, same = false, built = true, playing = true))
        assertFalse(Fermo.restAsIs(true, true, built = false, playing = true)); assertFalse(Fermo.restAsIs(true, true, true, playing = false)); assertFalse(Fermo.restAsIs(false, true, true, true))
    }

    @Test fun doveLAltroFormatoNonServeSiProvaPerUltimo() {
        assertEquals(listOf("ts", "soft", "fmt", "vlc"), Fermo.steps(true, true, true, true, true, fmtLast = true))
        assertEquals(listOf("same", "ts", "soft", "fmt"), Fermo.steps(false, true, true, true, false, fmtLast = true))
        assertEquals("niente altro da provare", listOf("fmt"), Fermo.steps(true, false, false, true, false, fmtLast = true))
        assertFalse("da ultimo non è la prova di pochi secondi", Fermo.quickTry("fmt-hls", 3, Fermo.steps(true, true, true, true, false, fmtLast = true)))
    }

    @Test fun cheCosaSiScriveQuandoLAltroFormatoNonVa() {
        assertEquals("404, immagine ferma: lì non serve", "no-hls", Fermo.note(hls = true, proven = true)); assertEquals("no-ts", Fermo.note(false, true))
        assertEquals("occupato, rete, lento: vale un giorno", "busy-hls", Fermo.note(true, proven = false)); assertEquals("busy-ts", Fermo.note(false, false))
        for (n in listOf("no-hls", "no-ts", "busy-hls", "busy-ts")) assertTrue(n, FermoMemo.life(n) > 0L)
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
        assertEquals(Modo.FREEZE_SEC, Fermo.first(dropping = false, slow = true)); assertEquals(Modo.FREEZE_SEC, Fermo.sec(again = true, dropping = false, slow = true))
        assertEquals(4, Fermo.first(false, false)); assertEquals(6, Fermo.sec(true, false, false))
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

    /* ---- 4.1.27: gli appunti ---- */
    private val hour = 3_600_000L
    private fun none() = emptyMap<String, Pair<String, Long>>()

    @Test fun appuntoLAltroFormatoNonServe() {
        val n = FermoMemo.write(none(), "k", "no-hls", 1_000L)
        assertEquals("no-hls", FermoMemo.noted(n, "k", 1_000L + 2 * day)); assertNull("dopo tre giorni si riprova", FermoMemo.noted(n, "k", 1_000L + 3 * day)); assertNull(FermoMemo.noted(n, "altro", 2_000L))
        val b = FermoMemo.write(none(), "k", "busy-hls", 1_000L)
        assertEquals("busy-hls", FermoMemo.noted(b, "k", 1_000L + 5 * hour)); assertNull("occupato vale un giorno", FermoMemo.noted(b, "k", 1_000L + 24 * hour)); assertNull(FermoMemo.noted(b, "k", 0L))
        assertTrue(FermoMemo.useless("no-hls", hls = true)); assertFalse("occupato non è una bocciatura: nella scala resta al suo posto", FermoMemo.useless("busy-hls", true)); assertTrue(FermoMemo.useless("no-ts", false))
        // seconda apertura: con uno qualunque dei due appunti non si cambia più dopo 4 secondi, e basta un'apertura sola
        assertTrue(FermoMemo.calm("no-hls", true)); assertTrue(FermoMemo.calm("busy-hls", true)); assertTrue(FermoMemo.calm("busy-ts", false)); assertFalse(FermoMemo.calm("busy-hls", false))
        for (n1 in listOf("once-hls", "bad-hls", null)) assertFalse("$n1", FermoMemo.calm(n1, true))
        for (hls in listOf(true, false)) for (sec in listOf(0, 20, 45)) for (p in listOf(true, false)) assertTrue("formato lasciato, poi quello di partenza va", FermoMemo.calm(Fermo.note(hls, p || sec >= FermoFmt.SEEN_SEC), hls))
        assertFalse("il pannello ha cambiato formato: l'altro adesso è il TS", FermoMemo.useless("no-hls", false)); assertFalse(FermoMemo.useless("once-hls", true)); assertFalse(FermoMemo.useless(null, true))
        // un appunto non è un rimedio e un rimedio non è un appunto
        assertNull(FermoMemo.get(n, "k", 1_000L)); assertEquals(none(), FermoMemo.write(none(), "k", "fmt-hls", 1L)); assertEquals(none(), FermoMemo.write(none(), "k", "", 1L)); assertEquals(none(), FermoMemo.write(none(), "", "no-hls", 1L))
        var big = none()
        for (i in 1..200) big = FermoMemo.write(big, "c$i", "no-hls", 1_000L + i)
        assertEquals(FermoMemo.MAX, big.size); assertEquals("no-hls", FermoMemo.noted(big, "c200", 2_000L))
        assertEquals("scrivendone uno le voci scadute se ne vanno", setOf("k", "nuovo"), FermoMemo.write(FermoMemo.write(b, "vecchio", "busy-ts", 0L).plus("k" to ("no-hls" to 1_000L)), "nuovo", "no-ts", 30 * hour).keys)
    }

    /** il formato ricordato ha dato un guaio e il canale è andato senza: una volta può essere un caso, la seconda il ricordo si toglie */
    @Test fun dueGuaiInDueMomentiDiversiToglionoIlRicordo() {
        assertFalse("mai successo", FermoMemo.wrong(none(), "k", "fmt-hls", 5_000L))
        val n = FermoMemo.write(none(), "k", "bad-hls", 1_000L)
        assertFalse("riaperto subito: è lo stesso guaio", FermoMemo.wrong(n, "k", "fmt-hls", 1_000L + 9 * 60_000L)); assertTrue(FermoMemo.wrong(n, "k", "fmt-hls", 1_000L + 10 * 60_000L))
        assertTrue(FermoMemo.wrong(n, "k", "fmt-hls", 1_000L + 2 * day)); assertFalse("dopo tre giorni si riparte da capo", FermoMemo.wrong(n, "k", "fmt-hls", 1_000L + 3 * day))
        assertFalse(FermoMemo.wrong(n, "k", "fmt-ts", 1_000L + day)); assertFalse(FermoMemo.wrong(n, "k", "soft", 1_000L + day)); assertFalse(FermoMemo.sure(n, "k", "fmt-hls", 1_000L + day))
        assertEquals("bad-ts", FermoMemo.noted(FermoMemo.write(none(), "k", "bad-ts", 1_000L), "k", 2_000L))
    }

    @Test fun unoStalloSoloNonInsegnaNiente() {
        assertFalse("mai visto", FermoMemo.sure(none(), "k", "fmt-hls", 5_000L))
        val n = FermoMemo.write(none(), "k", "once-hls", 1_000L)
        assertFalse("pochi minuti dopo è lo stesso guaio del server", FermoMemo.sure(n, "k", "fmt-hls", 1_000L + 9 * 60_000L))
        assertTrue("un'altra volta, più tardi: confermato", FermoMemo.sure(n, "k", "fmt-hls", 1_000L + 10 * 60_000L)); assertTrue(FermoMemo.sure(n, "k", "fmt-hls", 1_000L + 13 * day))
        assertFalse("troppo tempo fa", FermoMemo.sure(n, "k", "fmt-hls", 1_000L + 14 * day)); assertFalse("l'altro formato", FermoMemo.sure(n, "k", "fmt-ts", 1_000L + day)); assertFalse("altro canale", FermoMemo.sure(n, "z", "fmt-hls", 1_000L + day))
        assertFalse("vale solo per i formati", FermoMemo.sure(n, "k", "soft", 1_000L + day))
        assertFalse("intanto l'altro formato si è mostrato inutile", FermoMemo.sure(FermoMemo.write(n, "k", "no-hls", 2_000L), "k", "fmt-hls", 1_000L + day))
        assertTrue(FermoMemo.life("once-hls") == FermoMemo.KEEP_MS && FermoMemo.life("once-ts") == FermoMemo.KEEP_MS && FermoMemo.life("fmt-hls") == 0L)
    }
}
