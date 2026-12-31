package com.kairos.xc

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 4.1.29 «cinque secondi di nero» ([Nero], [Ricordo]). Il titolare, 29 dicembre 2026: «se il cliente apre un canale non aspetta 10 secondi, cambia
 * prima il canale… meglio 4/5 secondi e poi se il canale va bene tiene il nuovo ts o hls». Tempo finto: la tabella dei casi, uno per uno.
 */
class NeroTest {
    @Before @After fun pulito() { Ricordo.clear(); Nero.take(0L, 0L) }

    /**
     * Com'è fatto un formato di un canale finto. [parte] = dopo quanti millesimi dall'apertura si vede (-1 = mai); [scorta] = secondi di video nel
     * lettore dopo tot millesimi (0 = non arriva niente); [byte] = byte al secondo; [no] = il server risponde subito con questo codice
     */
    private class Formato(val parte: Long = -1L, val byte: Long = 0L, val no: Int = 0, val scorta: (Long) -> Long = { 0L })
    private class Esito(val vistoA: Long, val cambi: List<Long>, val hls: Boolean, val chiesto: Long)
    private val morto = Formato()
    private fun buono(ms: Long = 1_500L) = Formato(parte = ms, byte = 500_000L) { it }

    /**
     * Il giro delle due schermate, ridotto all'osso: un controllo al secondo, più quello al momento giusto ([Nero.next]). [risposta] e [dopo] = che cosa
     * dice il server della domanda sull'HLS, e dopo quanto; [un] = linea con un solo collegamento: finché il TS è aperto l'HLS è «occupato»
     */
    private fun giro(ts: Formato, hls: Formato, daHls: Boolean = false, risposta: Int = Fermo.YES, sicura: Boolean = true, dopo: Long = 300L, startMs: Int = 2_500,
                     doubt: Boolean = false, slow: Boolean = false, tried: Boolean = false, lineNo: Boolean = false, fino: Long = 60_000L, nero: Nero = Nero(), da: Long = 100_000L): Esito {
        var now = da; var suHls = daHls; var open = now; var answer = Fermo.NONE; var askedAt = 0L; var chiesto = -1L
        val cambi = ArrayList<Long>(); var net = 0L; var ultimo = now; var prossimo = now + 1_000L
        nero.opened(now)
        while (now - da < fino) {
            now = prossimo
            val f = if (suHls) hls else ts
            if (now >= open) net += f.byte * (now - maxOf(ultimo, open)).coerceAtLeast(0L) / 1_000L
            ultimo = now
            if (f.parte >= 0 && now - open >= f.parte) { nero.shown(); return Esito(open + f.parte - da, cambi, suHls, chiesto) }
            if (answer == Fermo.ASKING && now - askedAt >= dopo) answer = risposta
            nero.feed(now, f.scorta((now - open).coerceAtLeast(0L)), net)
            val che = nero.tick(now, suHls, true, answer, sicura, startMs, -1, doubt, slow, tried, lineNo)
            if (che == Nero.ASK) { answer = Fermo.ASKING; askedAt = now; if (chiesto < 0L) chiesto = now - da }
            if (che == Nero.GO) { cambi.add(now - da); suHls = !suHls; nero.swap(now, fast = true); open = now + Fermo.MIN_WAIT_MS; nero.opened(open) }
            val n = nero.next(now, suHls); prossimo = now + (if (n > 0L) n else 1_000L)
            // la risposta arriva quando arriva, e si guarda subito
            if (answer == Fermo.ASKING && dopo >= 0L && askedAt + dopo in now + 1 until prossimo) prossimo = askedAt + dopo
        }
        return Esito(-1L, cambi, suHls, chiesto)
    }

    /* ---- la tabella dei casi ---- */

    @Test fun tsNeroHlsBuono() {
        val e = giro(morto, buono())
        assertEquals("si chiede a 3 secondi", 3_000L, e.chiesto); assertEquals("e a 5 si cambia, una volta", listOf(5_000L), e.cambi)
        assertTrue(e.hls); assertEquals("5 secondi, la pausa per chiudere il TS e l'apertura dell'HLS", 5_000L + Fermo.MIN_WAIT_MS + 1_500L, e.vistoA)
    }

    /** dall'HLS al TS non si chiede: sarebbe un collegamento vero in più, e su una linea da uno il server chiude quello che c'è */
    @Test fun hlsNeroTsBuono() {
        val e = giro(buono(), morto, daHls = true)
        assertEquals("nessuna domanda", -1L, e.chiesto); assertEquals(listOf(5_000L), e.cambi); assertFalse(e.hls)
        assertTrue("erano 15 secondi prima di cambiare", e.vistoA < 15_000L)
    }

    /** HLS che non c'è: il TS non si tocca, nemmeno se parte tardi */
    @Test fun hls404() {
        val e = giro(Formato(parte = 9_000L), morto, risposta = Fermo.NO)
        assertEquals(emptyList<Long>(), e.cambi); assertEquals("il TS parte quando partiva", 9_000L, e.vistoA)
        assertEquals("tutti e due morti, il «no» è sicuro: niente cambio", emptyList<Long>(), giro(morto, morto, risposta = Fermo.NO).cambi)
    }

    /** il server dice subito che il formato aperto non c'è: si cambia senza i 5 secondi. Occupato, rifiutato, guasto: no */
    @Test fun noSicuroSubito() {
        val http = 2004
        for (h in listOf(404, 410, 400, 405)) assertTrue("HTTP $h", Nero.sureNo(http, h))
        assertTrue("lista rotta", Nero.sureNo(HlsBroken.MANIFEST_MALFORMED, 0)); assertTrue("indirizzo che non c'è", Nero.sureNo(2005, 0))
        for (h in listOf(401, 403, 429, 458, 500, 502, 503, 509)) assertFalse("HTTP $h", Nero.sureNo(http, h))
        assertFalse("rete", Nero.sureNo(2001, 0)); assertFalse("decoder", Nero.sureNo(4001, 0))
    }

    /** un collegamento solo: alla domanda il server dice «occupato», perché lo tiene il nostro TS nero. Si cambia lo stesso: non c'è niente da perdere */
    @Test fun lineaConUnCollegamento() {
        val e = giro(morto, buono(), risposta = Fermo.MAYBE, sicura = false)
        assertEquals(listOf(5_000L), e.cambi); assertTrue(e.hls)
        // ma dove l'HLS ha già detto «occupato» anche a TS chiuso non era il nostro collegamento: lì non si cambia più a vuoto
        assertEquals(emptyList<Long>(), giro(morto, buono(), risposta = Fermo.MAYBE, sicura = false, lineNo = true).cambi)
        assertEquals("con un «c'è» sì", listOf(5_000L), giro(morto, buono(), lineNo = true).cambi)
    }

    /** la risposta non arriva: non si cambia alla cieca. Prima a 6,5 secondi si lasciava il TS lo stesso, e un TS che partiva da solo a 9 si vedeva a 22 */
    @Test fun rispostaCheNonArriva() {
        assertEquals(emptyList<Long>(), giro(morto, buono(), dopo = 60_000L).cambi)
        val e = giro(Formato(parte = 9_000L), morto, dopo = 60_000L); assertEquals("il TS lento non si tocca", emptyList<Long>(), e.cambi); assertEquals(9_000L, e.vistoA)
        assertEquals("risposta a 5,8 secondi: subito", listOf(5_800L), giro(morto, buono(), dopo = 2_800L).cambi)
        assertEquals("risposta dopo 8 secondi: appena arriva", listOf(11_000L), giro(morto, buono(), dopo = 8_000L).cambi)
    }

    /** «vietato» (403) e «non ce la faccio» (503) alla domanda sull'HLS: non sono «occupato». Prima si lasciava un TS lento per un HLS vietato */
    @Test fun comeSiLeggeLaRisposta() {
        fun r(h: Int, ok: Boolean = false) = Nero.read(Fermo.answer(h), h, ok)
        for (h in listOf(429, 458, 509)) for (ok in listOf(false, true)) assertEquals("HTTP $h: lo tiene il nostro TS", Fermo.MAYBE, r(h, ok))
        for (h in listOf(401, 403, 503)) assertEquals("HTTP $h", Fermo.NO, r(h))
        assertEquals("403 dove un HLS era già andato: la linea è piena", Fermo.MAYBE, r(403, ok = true)); assertEquals("503 mai", Fermo.NO, r(503, ok = true)); assertEquals(Fermo.NO, r(404, ok = true))
        assertEquals("nessun codice: resta com'è", Fermo.YES, Nero.read(Fermo.YES, 0, false)); assertEquals(Fermo.MAYBE, Nero.read(Fermo.MAYBE, 0, false))
        val e = giro(Formato(parte = 9_000L), morto, risposta = r(403), sicura = false); assertEquals("il TS parte quando partiva", 9_000L, e.vistoA); assertEquals(emptyList<Long>(), e.cambi)
        assertFalse(Ricordo.wasOk(sigA)); Ricordo.lineOk(sigA); assertTrue(Ricordo.wasOk(sigA)); assertFalse(Ricordo.wasOk("altra")); Ricordo.lineOk(""); assertFalse("Area riservata", Ricordo.wasOk(""))
    }

    /** «no» che può passare (server in difficoltà): si richiede una volta, e se resta «no» si sta sul TS */
    @Test fun noCheNonESicuroSiRichiedeUnaVolta() {
        val n = Nero(); n.opened(1_000L); var domande = 0
        for (t in 1..40) { val now = 1_000L + t * 1_000L; n.feed(now, 0L, 0L); val c = n.tick(now, false, true, if (domande == 0) Fermo.NONE else Fermo.NO, false, 2_500); if (c == Nero.ASK) domande++; assertNotEquals(Nero.GO, c) }
        assertEquals(2, domande)
        val s = Nero(); s.opened(1_000L); assertEquals(Nero.ASK, s.tick(4_000L, false, true, Fermo.NONE, false, 2_500))
        for (t in 5..40) assertEquals("sicuro: mai più", Nero.STAY, s.tick(t * 1_000L, false, true, Fermo.NO, true, 2_500))
    }

    /** TS che parte da solo a 6-9 secondi, con i dati che arrivano: prima dei 7 non si tocca, e oltre solo se la scorta è quasi piena */
    @Test fun tsLentoConIDatiCheArrivano() {
        for (parte in listOf(6_000L, 6_900L, 7_500L, 8_500L)) {
            val e = giro(Formato(parte = parte, byte = 300_000L) { it * 2_500L / parte }, buono())
            assertEquals("parte a $parte", emptyList<Long>(), e.cambi); assertEquals(parte, e.vistoA)
        }
        // la scorta cresce, ma di questo passo servirebbero 20 secondi: non parte bene comunque
        val piano = giro(Formato(parte = 20_000L, byte = 60_000L) { it / 8L }, buono())
        assertEquals("a 7 si cambia", 1, piano.cambi.size); assertTrue("${piano.cambi}", piano.cambi[0] in 7_000L..8_000L)
        // arrivano solo i byte, il lettore non ha ancora trovato un fotogramma intero: due secondi in più, poi basta
        val soli = giro(Formato(parte = 6_500L, byte = 300_000L), buono()); assertEquals(emptyList<Long>(), soli.cambi)
        assertEquals(listOf(7_000L), giro(Formato(parte = 30_000L, byte = 300_000L), buono()).cambi)
    }

    /** lo stesso senza segni prima: è il caso delicato. A 5 secondi non si può distinguere da un canale morto, e si cambia. Costa poco se l'HLS va; se
     *  l'HLS non va costa una volta sola, perché lì si impara che il TS è lento ([Ricordo.slow]) */
    @Test fun tsLentoSenzaDati() {
        val e = giro(Formato(parte = 8_000L), buono())
        assertEquals(listOf(5_000L), e.cambi); assertTrue("con l'HLS buono si vede prima: ${e.vistoA}", e.vistoA < 8_000L)
        val poi = giro(Formato(parte = 8_000L), morto, slow = true)
        assertEquals("la volta dopo il TS ha i suoi 10 secondi", emptyList<Long>(), poi.cambi); assertEquals(8_000L, poi.vistoA)
        assertEquals("e se quel giorno è morto davvero si cambia a 10", listOf(10_000L), giro(morto, buono(), slow = true).cambi)
    }

    /** l'altro formato appena provato non andava, e del primo non si sa niente: due secondi in più, non dieci. Un guasto passa, e se intanto l'altro va
     *  chi guarda non deve rifare i 10 secondi di nero */
    @Test fun altroFormatoAppenaProvato() {
        assertEquals(listOf(Nero.DOUBT_MS), giro(morto, buono(), tried = true).cambi)
        assertEquals("anche con la linea da un collegamento", listOf(Nero.DOUBT_MS), giro(morto, buono(), risposta = Fermo.MAYBE, tried = true).cambi)
        assertEquals("un TS che parte a 6,5 secondi non si tocca più", emptyList<Long>(), giro(Formato(parte = 6_500L), morto, tried = true).cambi)
        assertEquals("se poi il TS è partito da solo ne sa di più", listOf(Nero.SLOW_MS), giro(morto, buono(), slow = true, tried = true).cambi)
        Ricordo.tried("pl:1", sigA); assertTrue(Ricordo.wasTried("pl:1", sigA)); assertFalse(Ricordo.isSlow("pl:1", sigA)); assertEquals(0, Ricordo.start("pl:1", sigA, lista))
        Ricordo.slow("pl:1", sigA); assertTrue(Ricordo.isSlow("pl:1", sigA)); Ricordo.tried("pl:1", sigA); assertTrue("non lo cancella", Ricordo.isSlow("pl:1", sigA))
        Ricordo.learn("pl:1", sigA, hls = true, home = false); assertFalse("l'altro va: non è più vero", Ricordo.wasTried("pl:1", sigA)); Ricordo.tried("", sigA); assertFalse("Area riservata", Ricordo.wasTried("", sigA))
    }

    /**
     * L'HLS messo in fretta dice «occupato», a TS già chiuso. Si aspetta lì quanto si è sempre aspettato: c'è chi conta il collegamento chiuso per molti
     * secondi, e tornando al TS dopo 5 il canale partiva a 55-99 secondi al posto di 37. Si richiede più spesso, però. Con «vietato» invece si torna al 2°
     */
    @Test fun occupatoDopoIlCambio() {
        val n = Nero(); n.opened(1_000L); n.swap(6_000L, fast = true, busy = false); n.opened(6_800L)
        assertFalse(n.refuse(7_100L, 458, sigA)); assertFalse("ancora il nostro TS", Ricordo.lineNo(sigA))
        assertFalse(n.refuse(11_000L, 458, sigA)); assertTrue("dopo 5 secondi non era il nostro TS: la prossima volta l'«occupato» da solo non basta", Ricordo.lineNo(sigA))
        assertEquals(listOf(1_000L, 1_000L, 1_000L, 2_000L), listOf(n.slotWait(1, 2_000L), n.slotWait(2, 3_000L), n.slotWait(8, 5_000L), n.slotWait(9, 5_000L)))
        assertEquals("mai più della pausa di sempre", 800L, n.slotWait(9, 800L))
        val r = Nero(); r.opened(1_000L); r.swap(6_000L, fast = true); Ricordo.clear()
        assertFalse(r.refuse(6_300L, 403, sigA)); assertTrue("il secondo «vietato» di fila", r.refuse(7_600L, 403, sigA)); assertTrue(Ricordo.lineNo(sigA))
        val m = Nero(); m.opened(1_000L); m.swap(6_000L, fast = true); m.refuse(6_300L, 403, sigA); m.refuse(7_000L, 458, sigA); assertFalse("non di fila", m.refuse(7_600L, 403, sigA))
        assertEquals("cambio fatto dalle regole di prima: le pause di prima", 5_000L, Nero().apply { opened(1_000L); swap(20_000L, fast = false) }.slotWait(4, 5_000L))
    }

    /** «Come MirkoTeam» senza «x.vero» gira l'indirizzo da solo a ogni errore: i 5 secondi ripartono sull'indirizzo nuovo, e se va è lui da ricordare */
    @Test fun ilProfiloGiraDaSolo() {
        val n = Nero(); n.opened(1_000L); n.turn(2_000L); assertTrue(n.swapped); assertFalse(n.used); n.opened(2_800L)
        assertEquals("ancora nero anche l'HLS: si torna al TS a 5 secondi dalla sua apertura", Nero.STAY, n.tick(7_700L, true, true, Fermo.NONE, false, 2_500)); assertEquals(Nero.GO, n.tick(7_800L, true, true, Fermo.NONE, false, 2_500))
        n.turn(8_000L); assertFalse("tornato a quello di partenza", n.swapped)
        // girato dopo un errore di un secondo: il primo non ha avuto la sua occasione, e non si impara. Dopo 5 secondi di nero, o con un 404, sì
        val x = Nero(); x.opened(1_000L); x.turn(2_000L); assertFalse(x.fair); val y = Nero(); y.opened(1_000L); y.turn(6_000L); assertTrue(y.fair); val z = Nero(); z.opened(1_000L); z.turn(1_200L, no = true); assertTrue(z.fair)
    }

    /** la scorta che si ferma a metà non è «sta per partire»: due secondi senza crescere e si cambia */
    @Test fun scortaFerma() {
        val e = giro(Formato(byte = 0L) { minOf(it, 1_200L) }, buono())
        assertEquals(listOf(5_000L), e.cambi)
    }

    /** «MirkoTeam Medio» (5 secondi di scorta) e «Piano» (8): il tempo in più segue la scorta, solo finché cresce davvero */
    @Test fun medioEPiano() {
        for ((start, parte) in listOf(5_000 to 8_500L, 8_000 to 11_500L)) {
            val e = giro(Formato(parte = parte, byte = 400_000L) { it * start / parte }, buono(), startMs = start)
            assertEquals("scorta $start: si riempie, non si tocca", emptyList<Long>(), e.cambi); assertEquals(parte, e.vistoA)
            assertEquals("scorta $start, ma non arriva niente: 5 secondi come tutti", listOf(5_000L), giro(morto, buono(), startMs = start).cambi)
            val meta = giro(Formato(byte = 0L) { minOf(it, 3_000L) }, buono(), startMs = start)
            assertTrue("scorta $start che smette di crescere a 3 secondi: ${meta.cambi}", meta.cambi.size == 1 && meta.cambi[0] in 5_000L..6_000L)
        }
        assertEquals(0L, Nero.extra(2_500)); assertEquals(0L, Nero.extra(1_500)); assertEquals(2_500L, Nero.extra(5_000)); assertEquals(5_500L, Nero.extra(8_000))
    }

    /** non va nessuno dei due: un cambio solo, poi si torna e si riprova come sempre. Mai avanti e indietro ogni 5 secondi */
    @Test fun tuttiEDueMorti() {
        val n = Nero(); val e = giro(morto, morto, nero = n, fino = 300_000L)
        assertEquals(1, e.cambi.size)
        n.back(); assertTrue("provato e lasciato", n.failed); assertTrue(n.used); n.opened(400_000L)
        for (t in 1..60) assertEquals(Nero.STAY, n.tick(400_000L + t * 1_000L, false, true, Fermo.YES, true, 2_500))
        n.open(); n.opened(500_000L); n.tick(503_000L, false, true, Fermo.NONE, false, 2_500)
        assertEquals("canale scelto di nuovo: la regola ricomincia", Nero.GO, n.tick(505_000L, false, true, Fermo.YES, true, 2_500))
    }

    /** quanto ha l'altro formato per far vedere qualcosa */
    @Test fun tempoDellAltroFormato() {
        val n = Nero(); n.opened(1_000L); n.swap(6_000L, fast = true); n.opened(7_000L)
        n.feed(8_000L, 0L, 0L)
        assertEquals("HLS senza un pezzo: una decina di secondi, non cinque", Fermo.tryMs(2_500), n.waitMs(8_000L, true, 2_500, 15_000L)); assertTrue(Fermo.tryMs(2_500) in 9_000L..11_000L)
        n.feed(9_000L, 0L, 400_000L); assertEquals("i pezzi arrivano: quelli di sempre", 15_000L, n.waitMs(9_000L, true, 2_500, 15_000L))
        assertEquals("Piano: segue la scorta, mai oltre i secondi di sempre", 15_000L, n.waitMs(9_000L, true, 8_000, 15_000L))
        assertEquals("il TS ha i suoi: si viene da un HLS che non parte", 25_000L, n.waitMs(9_000L, false, 2_500, 25_000L))
        val s = Nero(); s.opened(1_000L); s.swap(11_000L, fast = false); assertEquals("messo dalle regole di prima", 15_000L, s.waitMs(12_000L, true, 2_500, 15_000L))
        val g = Nero(); g.opened(1_000L); g.swap(1_200L, fast = true, no = true); g.opened(2_000L); assertEquals("il TS non c'è: non c'è niente a cui tornare", 15_000L, g.waitMs(3_000L, true, 2_500, 15_000L))
    }

    /** l'HLS messo in fretta dice sempre «occupato»: 20 secondi, non 40, se da quando l'app è aperta un HLS su quella linea non è mai andato */
    @Test fun occupatoSenzaFine() {
        val n = Nero(); n.opened(1_000L); n.swap(6_000L, fast = true)
        assertEquals(Nero.NEW_MS, n.busyMs(true, false, 40_000L)); assertEquals(20_000L, Nero.NEW_MS); assertEquals("lì un HLS è già andato", 40_000L, n.busyMs(true, true, 40_000L))
        assertEquals("mai di più di sempre", 5_000L, n.busyMs(true, false, 5_000L)); assertEquals("il TS no", 40_000L, n.busyMs(false, false, 40_000L))
        assertEquals("cambio di prima", 40_000L, Nero().apply { opened(1_000L); swap(20_000L, fast = false) }.busyMs(true, false, 40_000L))
        assertEquals("il TS non c'è", 40_000L, Nero().apply { opened(1_000L); swap(1_200L, fast = true, no = true) }.busyMs(true, false, 40_000L))
    }

    /** si impara solo se quello di partenza ha avuto la sua occasione. Prima bastava una linea occupata per 6 secondi, e il «Formato» del pannello non valeva più */
    @Test fun siImparaSoloSeIlPrimoHaAvutoLaSuaOccasione() {
        fun dopo(ms: Long, busy: Boolean = false, no: Boolean = false) = Nero().apply { opened(1_000L); swap(1_000L + ms, fast = true, busy = busy, no = no) }.fair
        assertTrue("nero da 5 secondi", dopo(5_000L)); assertTrue("il server dice che non c'è", dopo(200L, no = true)); assertFalse("cambiato prima, per un guasto", dopo(3_000L)); assertFalse("linea occupata", dopo(6_000L, busy = true))
        val n = Nero(); n.opened(1_000L); n.again(); n.swap(9_000L, fast = true); assertFalse("rifiutato fino a un attimo fa: i secondi non contavano", n.fair)
        val t = Nero().apply { opened(1_000L); swap(6_000L, fast = true) }.tell(7L, 7_000L, Fermo.YES, true); assertTrue("lo sa anche lo schermo intero", Nero().apply { open(t) }.fair)
    }

    /** nell'anteprima l'altro formato è già andato: a schermo intero è lui quello del canale. Prima restava «in prova», e dopo tre inciampi tornava il nero */
    @Test fun giaBuonoNellAnteprima() {
        val pv = Nero(); pv.opened(1_000L); pv.swap(6_000L, fast = true); assertFalse(pv.tell(7L, 9_000L, Fermo.YES, true).kept)
        pv.shown(); pv.keep(); assertTrue(pv.kept); val t = pv.tell(7L, 30_000L, Fermo.YES, true); assertTrue(t.kept); assertFalse(t.swapped); assertTrue(Nero().apply { open(t) }.kept)
        val mai = Nero(); mai.opened(1_000L); mai.keep(); assertFalse("quello di partenza: niente da tenere", mai.kept); pv.open(); assertFalse("canale nuovo", pv.kept)
    }

    /** dall'HLS «occupato» al TS, e lo è anche il TS: è la linea. Non conta come «già cambiato», e il TS si richiede dopo 10 secondi, non subito */
    @Test fun occupataAncheConIlTs() {
        val n = Nero(); n.opened(1_000L); n.swap(6_000L, fast = true, busy = true); assertTrue(n.line); n.back(7_000L, busy = true)
        assertFalse("il cambio dopo 5 secondi resta possibile", n.used); assertTrue(n.lineWait(16_900L)); assertFalse(n.lineWait(17_000L)); assertEquals(10_000L, Nero.LINE_MS)
        n.opened(8_000L); assertEquals(Nero.GO, n.tick(13_000L, true, true, Fermo.NONE, false, 2_500))
        val m = Nero(); m.opened(1_000L); m.swap(6_000L, fast = true, busy = true); m.back(20_000L); assertTrue("il TS era muto: provato davvero", m.used); assertFalse(m.lineWait(20_100L))
    }

    /** anteprima allargata dopo 3 secondi e canale riaperto da capo («x.unico» spento): il TS sano a schermo intero ha avuto 2 secondi. Si cambia, perché per il
     *  cliente è nero da 5, ma non si impara: prima quel canale partiva poi sempre in HLS */
    @Test fun allargataSenzaIlLettore() {
        fun t() = Nero().apply { opened(1_000L) }.tell(7L, 4_000L, Fermo.NONE, false)
        val n = Nero(); n.open(t()); n.opened(4_200L); assertEquals(Nero.GO, n.tick(6_000L, false, true, Fermo.YES, true, 2_500)); n.swap(6_000L, fast = true); assertFalse(n.fair)
        val p = Nero(); p.open(t()); p.swap(6_000L, fast = true); assertTrue("lettore prestato: è sempre la stessa apertura", p.fair)
        val l = Nero(); l.open(t()); l.opened(4_200L); l.swap(9_200L, fast = true); assertTrue("cinque secondi anche qui", l.fair)
    }

    /** TS muto e HLS buono ma lento (6-9 secondi): imparato, alla riapertura non lo si lascia a 5 secondi, un attimo prima che parta. Prima la seconda
     *  apertura era più lenta della prima: 21 secondi contro 15 */
    @Test fun imparatoMaLento() {
        fun dopo(ms: Long) = Nero().apply { opened(1_000L); swap(6_000L, fast = true); opened(7_000L); shown(7_000L + ms) }
        assertTrue(dopo(6_000L).late); assertTrue(dopo(Nero.LATE_MS).late); assertFalse("parte in fretta", dopo(1_300L).late)
        val s = Nero(); s.opened(1_000L); s.shown(8_000L); assertFalse("quello di partenza no: c'è già [Ricordo.slow]", s.late)
        val x = dopo(6_000L); x.shown(90_000L); assertTrue(x.late); assertTrue("lo sa anche lo schermo intero", Nero().apply { open(x.tell(7L, 14_000L, Fermo.YES, true)) }.late); x.open(); assertFalse("canale nuovo", x.late)
        Ricordo.learn("pl:1", sigA, hls = true, home = false, late = true); assertTrue(Ricordo.isSlow("pl:1", sigA)); assertEquals("si parte sempre da lui", 1, Ricordo.start("pl:1", sigA, listOf(false, true)))
        val n = Nero(); n.opened(1_000L)
        assertEquals(Nero.STAY, n.tick(10_900L, true, true, Fermo.NONE, false, 2_500, slow = true)); assertEquals("a 10 secondi sì: può essersi rotto", Nero.GO, n.tick(11_000L, true, true, Fermo.NONE, false, 2_500, slow = true))
        Ricordo.learn("pl:1", sigA, hls = true, home = false); assertFalse("adesso parte in fretta", Ricordo.isSlow("pl:1", sigA)); Ricordo.learn("pl:1", "altra", hls = true, home = false, late = true); assertFalse(Ricordo.isSlow("pl:1", sigA))
    }

    /** la scritta non esce dopo di prima: l'ora a cui usciva già, contata dall'apertura */
    @Test fun lOraDellaScritta() {
        fun n(no: Boolean = false) = Nero().apply { opened(1_000L); swap(if (no) 1_200L else 6_000L, fast = true, no = no); back() }
        val m = n(); assertFalse(m.due(88_900L, max = false)); assertTrue(m.due(89_000L, max = false)); assertFalse("Come MaxPlayer aspettava di più", m.due(154_900L, max = true)); assertTrue(m.due(155_000L, max = true)); assertEquals(88L, m.sec(89_000L))
        val g = Nero().apply { opened(1_000L); swap(1_200L, fast = true, no = true) }; assertFalse(g.due(18_900L, max = false)); assertTrue(g.due(19_000L, max = false)); assertTrue(g.due(30_000L, max = true)); assertFalse(g.due(29_900L, max = true))
        m.shown(); assertFalse("il canale si è visto", m.due(900_000L, max = false)); assertFalse("mai aperto", Nero().due(900_000L, max = false))
        // «linea già in uso»: solo se l'HLS messo in fretta diceva «occupato» e il TS è ancora nero
        val b = Nero(); b.opened(1_000L); b.swap(6_000L, fast = true); b.back(26_000L, busy = true); assertFalse(b.busyDue(65_900L)); assertTrue(b.busyDue(66_000L)); b.feed(66_000L, 500L, 0L); assertFalse("sta arrivando", b.busyDue(66_500L))
        assertFalse("l'HLS era muto, non occupato", n().busyDue(300_000L))
    }

    /** si aspetta sul formato imparato: una richiesta al secondo, come dopo il cambio. E lo schermo intero tiene il passo dell'anteprima */
    @Test fun pauseCorteAncheSulFormatoImparato() {
        val n = Nero(); n.opened(1_000L); assertEquals(5_000L, n.slotWait(4, 5_000L)); assertEquals(1_000L, n.slotWait(4, 5_000L, mine = true)); assertEquals(10_000L, Nero.MINE_MS)
        val t = Nero().apply { opened(1_000L); swap(6_000L, fast = true) }.tell(7L, 7_000L, Fermo.YES, true); assertEquals(1_000L, Nero().apply { open(t) }.slotWait(4, 5_000L))
    }

    /** radio: l'audio va e di immagini non ce ne sono. Non è nero */
    @Test fun radio() {
        val n = Nero(); n.opened(1_000L); n.shown() // chi chiama lo dice appena il lettore sa che il video non c'è
        for (t in 1..60) for (hls in listOf(false, true)) assertEquals(Nero.STAY, n.tick(1_000L + t * 1_000L, hls, true, Fermo.YES, true, 2_500, dark = t))
        assertEquals(0L, n.ms(30_000L)); assertEquals(0L, n.next(5_500L, false))
    }

    /** l'audio va, il video c'è e l'immagine no: è nero anche quello. Tre secondi così, e mai prima dei 5 */
    @Test fun audioSenzaImmagine() {
        val n = Nero(); n.opened(1_000L); assertEquals(Nero.ASK, n.tick(4_000L, false, true, Fermo.NONE, false, 2_500, dark = 2))
        assertEquals("prima dei 5", Nero.STAY, n.tick(5_000L, false, true, Fermo.YES, true, 2_500, dark = 3))
        assertEquals("appena partito", Nero.STAY, n.tick(6_000L, false, true, Fermo.YES, true, 2_500, dark = 1))
        assertEquals(Nero.GO, n.tick(6_000L, false, true, Fermo.YES, true, 2_500, dark = 3))
    }

    /** l'immagine che si è vista e poi si ferma non è cosa di questa regola: resta la domanda a 3 secondi e il cambio a 4 */
    @Test fun immagineVistaPoiFerma() {
        val n = Nero(); n.opened(1_000L); n.shown()
        for (t in 1..30) assertEquals(Nero.STAY, n.tick(1_000L + t * 1_000L, false, true, Fermo.YES, true, 2_500, dark = 10))
        assertEquals(3, Fermo.ASK_SEC); assertEquals(4, Fermo.FIRST_SEC)
    }

    /** un appunto dice che qui l'HLS non andava: non si cambia per niente, ma se il server adesso dice «c'è» non si aspettano 10 secondi */
    @Test fun appunti() {
        for (a in listOf("no-hls", "slow-hls", Fermo.DENIED)) assertTrue(a, FermoMemo.doubt(a, true))
        for (a in listOf("", "busy-hls", "no-ts")) assertFalse(a, FermoMemo.doubt(a, true))
        assertEquals("con il «c'è» del server", listOf(Nero.DOUBT_MS), giro(morto, buono(), doubt = true).cambi); assertTrue(Nero.DOUBT_MS < 10_000L)
        assertEquals("con un «occupato» no", emptyList<Long>(), giro(morto, buono(), risposta = Fermo.MAYBE, doubt = true).cambi)
        assertEquals("e senza risposta no", emptyList<Long>(), giro(morto, buono(), dopo = 90_000L, doubt = true).cambi)
        assertEquals("dall'HLS al TS l'appunto sull'HLS non c'entra", listOf(5_000L), giro(buono(), morto, daHls = true, doubt = true).cambi)
    }

    /** linea occupata, rifiuto, internet assente, VPN caduta: i secondi non si contano */
    @Test fun nonEUnProblemaDiFormato() {
        val n = Nero(); n.opened(1_000L); n.again(); assertEquals("in attesa della linea", Nero.STAY, n.tick(60_000L, false, true, Fermo.YES, true, 2_500))
        n.opened(61_000L); assertEquals("ripartono dalla riapertura", Nero.STAY, n.tick(65_000L, false, true, Fermo.YES, true, 2_500)); assertEquals(Nero.GO, n.tick(66_000L, false, true, Fermo.YES, true, 2_500))
        val r = Nero(); r.opened(1_000L); for (t in 2..30) r.shift(t * 1_000L)
        assertEquals("internet torna adesso", Nero.STAY, r.tick(34_000L, false, true, Fermo.NO, true, 2_500)); assertEquals(Nero.GO, r.tick(35_000L, false, true, Fermo.YES, true, 2_500))
        val e = Nero(); e.opened(1_000L); e.opened(3_500L); assertEquals("una riapertura per un errore di rete non li azzera", Nero.GO, e.tick(6_000L, false, true, Fermo.YES, true, 2_500))
        assertEquals("canale con un formato solo", Nero.STAY, Nero().apply { opened(1_000L) }.tick(60_000L, false, false, Fermo.YES, true, 2_500))
        assertEquals("canale non ancora aperto (si vede ancora quello di prima)", Nero.STAY, Nero().tick(60_000L, false, true, Fermo.YES, true, 2_500))
    }

    /** al secondo giusto, non al controllo dopo: con un controllo al secondo i 5 secondi diventavano 5-6 */
    @Test fun alMomentoGiusto() {
        val n = Nero(); n.opened(1_000L)
        assertEquals(400L, n.next(3_600L, false)); assertEquals(100L, n.next(5_900L, false)); assertEquals(100L, n.next(5_900L, true)); assertEquals(400L, n.next(7_600L, false)); assertEquals("a 6,5 non si decide più niente", 0L, n.next(7_000L, false))
        assertEquals("l'HLS non fa domande", 0L, n.next(3_600L, true)); assertEquals("manca più di un secondo", 0L, n.next(1_500L, false)); assertEquals("i due secondi in più", 200L, n.next(7_800L, true)); assertEquals(0L, n.next(20_000L, false))
        for (sfasa in listOf(1L, 250L, 600L, 990L)) { val x = Nero(); val e = giro(morto, buono(), nero = x.apply { opened(100_000L - sfasa) }); assertEquals("anteprima partita $sfasa ms prima", listOf(5_000L - sfasa), e.cambi) }
    }

    /* ---- dall'anteprima allo schermo intero ---- */

    @Test fun anteprimaAllargata() {
        val pv = Nero(); pv.opened(10_000L); pv.tick(13_000L, false, true, Fermo.NONE, false, 2_500)
        Nero.pass(pv.tell(7L, 14_000L, Fermo.YES, true))
        val t = Nero.take(7L, 14_300L)!!; val full = Nero(); full.open(t); full.opened(14_300L)
        assertEquals(Fermo.YES, t.answer); assertEquals("mancano 700 ms, non cinque secondi", 700L, full.next(14_300L, false)); assertEquals(Nero.GO, full.tick(15_000L, false, true, t.answer, t.sure, 2_500))
        assertNull("una volta sola", Nero.take(7L, 14_400L))
        // domanda ancora in viaggio: la risposta arriverebbe all'anteprima, e si rifà a schermo intero
        Nero.pass(pv.tell(7L, 14_000L, Fermo.ASKING, false)); val a = Nero.take(7L, 14_100L)!!; assertEquals(Fermo.NONE, a.answer)
        assertEquals(Nero.ASK, Nero().apply { open(a); opened(14_100L) }.tick(14_100L, false, true, a.answer, a.sure, 2_500))
        // già cambiato nell'anteprima: a schermo intero non si ricambia, e se va lo si impara
        pv.swap(15_000L, fast = true); Nero.pass(pv.tell(7L, 16_000L, Fermo.YES, true)); val s = Nero().apply { open(Nero.take(7L, 16_100L)); opened(16_100L) }
        assertTrue(s.used); assertTrue(s.swapped); assertTrue(s.quick); assertEquals(Nero.STAY, s.tick(40_000L, true, true, Fermo.YES, true, 2_500))
        // un altro canale, o troppo tardi: niente
        Nero.pass(pv.tell(7L, 16_000L, Fermo.YES, true)); assertNull(Nero.take(8L, 16_100L)); Nero.pass(pv.tell(7L, 16_000L, Fermo.YES, true)); assertNull(Nero.take(7L, 16_001L + Nero.TOLD_MS))
        // l'anteprima si vedeva: i secondi di nero sono quelli dello schermo intero
        val v = Nero(); v.opened(1_000L); v.shown(); assertEquals(0L, v.tell(7L, 60_000L, Fermo.NONE, false).at)
    }

    /* ---- senza profilo ---- */

    /** il canale ha 12 secondi in tutto: non si cambia se non resta tempo, l'altro formato ha i suoi secondi, e la visione buona si conta qui */
    @Test fun senzaProfilo() {
        assertEquals(StartCap.CAP_MS - 4_000L, Nero.LAST_MS); assertTrue(Nero.GO_MS < Nero.LAST_MS)
        val n = Nero(); n.opened(1_000L); assertFalse(n.holds(5_000L)); n.swap(6_000L, fast = true); assertTrue(n.holds(9_900L)); n.feed(9_900L, 0L, 0L); assertFalse("quattro secondi senza niente", n.holds(10_000L))
        n.feed(10_500L, 800L, 100_000L); assertTrue("sta caricando", n.holds(11_000L)); n.shown(); assertFalse(n.holds(11_000L))
        val lento = Nero(); lento.opened(1_000L); lento.swap(6_000L, fast = true); lento.opened(9_000L); assertTrue("i secondi sono dalla sua apertura, non dal cambio", lento.holds(12_900L)); assertFalse(lento.holds(13_000L))
        assertFalse(n.good(20_000L, true)); assertFalse(n.good(25_000L, false)); assertFalse(n.good(26_000L, true)); assertFalse(n.good(35_900L, true)); assertTrue("dieci secondi di fila", n.good(26_000L + Modo.GOOD_SEC * 1000L, true))
    }

    /* ---- che cosa legge il pannello ---- */

    @Test fun paroleDelPannello() {
        assertEquals("non parte in 5 s · speciale", Nero.why(5_020L, hls = false, plain = false)); assertEquals("non parte in 7 s · semplice", Nero.why(7_000L, hls = false, plain = true))
        assertEquals("non parte in 5 s · fotogrammi 0", Nero.why(5_000L, hls = true, plain = false))
        assertEquals("è un'attesa, non un errore", "stall", HlsNo.kind(Nero.why(5_000L, hls = false, plain = false)))
    }

    /* ---- la memoria, finché l'app resta aperta ---- */

    private val lista = listOf(false, true) // TS, HLS
    private val sigA = Ricordo.sig("auto", "http://server.esempio:8080/live/u/p/1.ts")

    @Test fun ritornoSulCanale() {
        assertEquals("mai visto", 0, Ricordo.start("pl:1", sigA, lista))
        Ricordo.learn("pl:1", sigA, hls = true, home = false)
        assertEquals("si riparte dall'HLS", 1, Ricordo.start("pl:1", sigA, lista)); assertEquals("un altro canale no", 0, Ricordo.start("pl:2", sigA, lista))
        assertEquals("e se il pannello mette prima l'HLS conta il formato, non il posto", 0, Ricordo.start("pl:1", sigA, listOf(true, false)))
        assertEquals("canale senza HLS", 0, Ricordo.start("pl:1", sigA, listOf(false)))
        // formato di partenza HLS, e andava il TS
        val h = Ricordo.sig("hls", "http://server.esempio:8080/live/u/p/3.m3u8"); Ricordo.learn("pl:3", h, hls = false, home = true); assertEquals(1, Ricordo.start("pl:3", h, listOf(true, false)))
    }

    /** la stessa linea con il suffisso del canale diverso è la stessa firma (HD e FHD dello stesso canale); formato, linea o server diversi no */
    @Test fun firma() {
        assertEquals(sigA, Ricordo.sig("auto", "http://server.esempio:8080/live/u/p/99.ts"))
        assertNotEquals("il pannello cambia formato", sigA, Ricordo.sig("hls", "http://server.esempio:8080/live/u/p/1.ts"))
        assertNotEquals("cambia linea", sigA, Ricordo.sig("auto", "http://server.esempio:8080/live/altro/p/1.ts")); assertNotEquals("cambia server", sigA, Ricordo.sig("auto", "http://nuovo.server.test/live/u/p/1.ts"))
        assertFalse("nella firma l'indirizzo non c'è", sigA.contains("esempio"))
        Ricordo.learn("pl:1", sigA, hls = true, home = false); assertEquals(0, Ricordo.start("pl:1", Ricordo.sig("ts", "http://server.esempio:8080/live/u/p/1.ts"), lista))
    }

    @Test fun formatoImparatoChePoiMuore() {
        Ricordo.learn("pl:1", sigA, hls = true, home = false)
        // si parte dall'HLS, che oggi è nero: a 5 secondi si passa al TS senza chiedere, e l'appunto si toglie
        val e = giro(buono(), morto, daHls = Ricordo.start("pl:1", sigA, lista) == 1); assertEquals(listOf(5_000L), e.cambi); assertFalse(e.hls)
        Ricordo.forget("pl:1"); assertEquals(0, Ricordo.start("pl:1", sigA, lista))
        // il TS (quello di partenza) va: non c'è niente da ricordare
        Ricordo.learn("pl:1", sigA, hls = false, home = false); assertEquals(0, Ricordo.start("pl:1", sigA, lista)); assertFalse(Ricordo.isSlow("pl:1", sigA))
    }

    @Test fun lentoELineaCheRifiuta() {
        Ricordo.learn("pl:1", sigA, hls = true, home = false); Ricordo.slow("pl:1", sigA)
        assertTrue(Ricordo.isSlow("pl:1", sigA)); assertEquals("prende il posto del formato imparato", 0, Ricordo.start("pl:1", sigA, lista)); assertFalse(Ricordo.isSlow("pl:1", "altra"))
        assertFalse(Ricordo.lineNo(sigA)); Ricordo.refused(sigA); assertTrue(Ricordo.lineNo(sigA)); Ricordo.lineOk(sigA); assertFalse(Ricordo.lineNo(sigA))
    }

    /** su una linea dove l'HLS si è già visto, un canale con l'HLS vietato non toglie il cambio agli altri: prima il canale dopo, nero su una linea da un collegamento,
     *  restava nero per sempre (trovato con la TV simulata) */
    @Test fun unCanaleVietatoNonFermaLaLinea() {
        Ricordo.clear(); Ricordo.lineOk(sigA)
        val r = Nero(); r.opened(1_000L); r.swap(6_000L, fast = true)
        assertFalse(r.refuse(6_800L, 403, sigA)); assertTrue("qui si torna al TS", r.refuse(7_900L, 403, sigA)); assertFalse("ma la linea va", Ricordo.lineNo(sigA))
        assertEquals("il canale dopo cambia a 5 secondi, con «occupato»", listOf(5_000L), giro(morto, buono(), risposta = Fermo.MAYBE, sicura = false, lineNo = Ricordo.lineNo(sigA)).cambi)
        Ricordo.clear(); assertTrue(r.refuse(9_000L, 403, sigA)); assertTrue("dove un HLS non si è mai visto vale come prima", Ricordo.lineNo(sigA))
    }

    /** il formato imparato oggi non va: si dimentica sempre. Se il server ha detto che quell'HLS non c'è il canale è come mai visto, con i suoi 5 secondi; se no l'altro
     *  formato si riprova dopo 7. Trovato con la TV simulata: con un 404 il cambio dopo arrivava a 7,7 secondi */
    @Test fun formatoImparatoCheNonCePiu() {
        fun cambia(no: Boolean): Long {
            Ricordo.clear(); Ricordo.learn("pl:1", sigA, hls = true, home = false); Ricordo.gone("pl:1", sigA, no); assertEquals(0, Ricordo.start("pl:1", sigA, lista))
            val n = Nero(); n.opened(1_000L)
            return (1_000L..12_000L step 100L).first { n.tick(it, false, true, if (it < 4_100L) Fermo.NONE else Fermo.YES, true, 2_500, tried = Ricordo.wasTried("pl:1", sigA)) == Nero.GO } - 1_000L
        }
        assertEquals(5_000L, cambia(no = true)); assertEquals(7_000L, cambia(no = false))
        Ricordo.clear(); Ricordo.gone("", sigA, false); assertFalse("Area riservata", Ricordo.wasTried("", sigA))
    }

    /** Area riservata: chiave vuota, e non resta traccia. E la memoria non cresce senza fine */
    /** senza profilo, 404 su tutti e due i formati: i rimedi finiscono prima dei 12 secondi, e la scritta deve restare quella che ferma il canale */
    @Test fun senzaProfiloMortiTuttiEDue() {
        val n = Nero(); n.open(); n.opened(1_000L)
        assertFalse("un formato solo provato: i rimedi di sempre", n.ends(false))
        n.swap(1_500L, fast = false, no = true); n.opened(1_500L)
        assertTrue("il primo non c'è, l'altro nemmeno", n.ends(false))
        n.back(); n.opened(8_800L)
        assertTrue("anche tornati al primo", n.ends(false))
        assertFalse("un canale che si era visto riprova da solo, come sempre", n.ends(true))
        n.shown(9_000L); assertFalse("si è vista un'immagine", n.ends(false))
        n.open(); n.opened(20_000L); assertFalse("canale nuovo, da capo", n.ends(false))
    }

    /** senza profilo: le regole vecchie (6 e 10 secondi) aspettano finché decide questa, finché i dati arrivano, e quando l'immagine è appena comparsa */
    @Test fun senzaProfiloNienteCambioAllaCieca() {
        val n = Nero(); assertFalse("canale non ancora aperto", n.waits(500L, 500L, false))
        n.open(); n.opened(1_000L)
        assertTrue("a 6 secondi decide ancora questa regola", n.waits(7_000L, 6_000L, false)); assertTrue(n.waits(7_000L, 6_000L, true))
        assertFalse("a 8 secondi, e non arriva niente: si prova l'altro come sempre", n.waits(9_000L, 8_000L, false))
        n.feed(7_500L, 0L, 0L); n.feed(8_500L, 0L, 400_000L)
        assertTrue("a 8 secondi i dati arrivano e dell'altro non si sa niente: il primo sta per partire", n.waits(9_000L, 8_000L, false))
        assertFalse("i dati arrivano ma l'altro c'è: con 12 secondi in tutto si passa adesso, o non si vede più niente", n.waits(9_000L, 8_000L, true))
        assertFalse("poi si sono fermati", n.waits(11_500L, 10_500L, false))
        n.swap(9_000L, fast = true); assertFalse("cambio già fatto", n.waits(9_100L, 6_000L, false))
        n.open(); n.opened(1_000L); n.shown(8_900L); n.shown(9_900L)
        assertTrue("immagine comparsa adesso: due secondi per mettersi in moto", n.waits(9_900L, 8_900L, true))
        assertFalse("ed è rimasta ferma", n.waits(10_900L, 9_900L, false))
        n.open(); n.opened(1_000L); n.feed(8_000L, 0L, 0L); n.shown(8_900L); n.feed(10_500L, 3_000L, 900_000L)
        assertTrue("comparsa tardi, e la scorta cresce", n.waits(11_000L, 10_000L, true)); n.feed(12_800L, 5_000L, 1_500_000L)
        assertFalse("ma non per sempre", n.waits(12_900L, 11_900L, true))
        n.open(); n.opened(1_000L); n.shown(3_000L); n.feed(6_000L, 200L, 0L); n.feed(6_900L, 400L, 90_000L)
        assertFalse("immagine comparsa presto e ferma, i dati arrivano a gocce: si cambia quando si cambiava prima", n.waits(7_000L, 6_000L, false))
        n.open(); assertEquals(0L, n.last(7_500L)); n.opened(1_000L)
        assertEquals("manca ancora più di un secondo", 0L, n.last(7_000L)); assertEquals(1L, n.last(7_999L)); assertEquals(400L, n.last(7_600L)); assertEquals("già passati", 0L, n.last(8_000L))
        n.shown(8_700L); assertEquals("si vede", 0L, n.last(7_800L))
        n.open(); n.opened(1_000L); n.shown(3_000L); assertFalse("immagine ferma da un pezzo: le regole di sempre", n.waits(7_000L, 6_000L, false))
    }

    @Test fun areaRiservataNienteTracce() {
        Ricordo.learn("", sigA, hls = true, home = false); Ricordo.slow("", sigA); assertEquals(0, Ricordo.start("", sigA, lista)); assertFalse(Ricordo.isSlow("", sigA))
        for (i in 0..Ricordo.MAX) Ricordo.learn("c$i", sigA, hls = true, home = false)
        assertEquals("il più vecchio è uscito", 0, Ricordo.start("c0", sigA, lista)); assertEquals(1, Ricordo.start("c${Ricordo.MAX}", sigA, lista))
    }

    /** mai sul disco: il titolare ha fatto togliere la memoria di 14 giorni («non è fedele a Mirko Team») */
    @Test fun soloInMemoria() {
        val f = java.io.File("src/main/java/com/kairos/xc/Nero.kt").readText()
        for (w in listOf("SharedPreferences", "Store.", "Prefs", "java.io", "openFile", "Db.", "Telemetry", "android.")) assertFalse(w, f.contains(w))
    }

    /** come in FermoTest: le righe che chiamano la regola ci sono ancora, a schermo intero e nell'anteprima, e tutto sta sotto «x.fermo» */
    @Test fun leRigheCheChiamanoLaRegolaCiSonoAncora() {
        fun src(n: String) = java.io.File("src/main/java/com/kairos/xc/$n.kt").readText()
        fun has(s: String, w: String) = assertTrue(w, s.contains(w))
        val pa = src("PlayerActivity"); val la = src("LiveActivity"); val pl = src("Players")
        has(pa, "neroOn = live && Fermo.now()"); has(pa, "if (!live || !neroOn || blocked || kicked || gaveUp || isFinishing || startAt == 0L || diaWait || !p.playWhenReady) return false")
        has(pa, "if (m != Modo.OFF) { checkMode(); neroTick();"); has(pa, "                neroTick()\n                checkStall()")
        has(pa, "if (Net.type() == \"none\" || Vpns.gateClosed()) { nero.shift(now); return false }"); has(pa, "if (busy || refused) nero.again()")
        has(pa, "val other = fermoOther() >= 0 && !(fermo && fermoDead && fermoOtherHls()) && fermoFmt.backOk(now)")
        has(pa, "wait = if (fermoAway && nero.quick) nero.waitMs(now, fmt == \"hls\", neroStart(), Modo.waitMs(fmt))")
        has(pa, "spinR, noticeR, resR, neroR))"); has(pa, "if (imparato >= 0 && urlIdx != imparato) { if (mioAt == 0L) Ricordo.forget(fermoKey()); imparato = -1 }")
        has(pa, "private fun fermoKey(): String = if (inArea) \"\" else stallKey()")
        assertEquals("si impara in un punto solo per schermata", 1, pa.split("Ricordo.learn(").size - 1); assertEquals(1, la.split("Ricordo.learn(").size - 1)
        // il cambio in fretta che non serve conta come un tentativo: la scritta non esce dopo di prima
        has(pa, "if (!fermo || (quick && left && !busy) || !(away || slot ||"); has(pa, "if (!modeShown) nero.turn(now, no = kind == \"error\" && Nero.sureNo(code, http))")
        has(pa, "if (nero.quick && fmt == \"hls\" && !busy) Ricordo.tried(fermoKey(), neroSig)"); has(la, "if (left && !busy && pvNero.quick && Players.isHls(previewUrl)) Ricordo.tried(previewK, pvFirma)")
        // senza profilo il formato lo cambiano anche i rimedi di sempre: il conto lo sa, se no si tornava subito indietro
        has(pa, "pickOther || (neroOn && nero.holds(now))"); has(pa, "if (neroOn && mode == Modo.OFF && !modeShown && neroIdx >= 0 && urlIdx != neroIdx) {")
        has(la, "if (previewId == 0L || grown || handoff || isFinishing || pvTs.isEmpty()) return false"); has(la, "if (pvMove >= Modo.GOOD_SEC) pvBuono()")
        assertEquals("le due strade verso lo schermo intero", 2, la.split("Nero.pass(").size - 1)
        has(pl, "if (live && Fermo.now()) FilmMeter(meter) else meter")
        // si impara solo se il primo ha avuto la sua occasione, e la risposta si legge con [Nero.read]
        has(pa, "if (nero.fair) Ricordo.learn("); has(la, "if (pvNero.fair) Ricordo.learn("); has(pa, "late = nero.late)"); has(la, "late = pvNero.late)"); has(pa, "nero.shown(now)"); has(la, "pvNero.shown(now)"); has(pa, "Nero.read(said, http, Ricordo.wasOk(neroSig))"); has(la, "Nero.read(a, http, Ricordo.wasOk(pvFirma))")
        // «già buono nell'anteprima» arriva allo schermo intero; il formato imparato e rifiutato si aspetta; il passaggio si scrive prima di chiudere la domanda
        has(pa, "if (kept) neroKept(pvWhy) else if (pass) fermoPassed(pvWhy)"); has(pa, "if (mine && !waitMine && (shut || go || noHls)) { neroRestart("); has(la, "if (daCapo) pvRestart(line = shut, no = Players.isHls(previewUrl) && Nero.sureNo(code, http))")
        has(pa, "refused = refused, no = fmt == \"hls\" && Nero.sureNo(code, http)); return }"); has(pa, "if (line) mioVia = true else Ricordo.gone(fermoKey(), neroSig, no)"); has(la, "if (line) pvMemVia = true else Ricordo.gone(previewK, pvFirma, no)")
        val g = la.substring(la.indexOf("private fun growFull(")); assertTrue("prima il passaggio, poi si chiude", g.indexOf("Nero.pass(") in 0 until g.indexOf("pvQuiet()"))
        // senza profilo: a 5 secondi si è già cambiato, a 6 non si rifà. Ma su un canale che andava il cambio di sempre resta
        has(pa, "else if ((pickShown || !nero.used) && !(fermoAnswer == Fermo.NO && neroSure)")
        has(pa, "else if (neroWaits(now, now - maxOf(pickAt, capFrom))) pickOther = false"); has(pa, "if (what.isEmpty() || neroWaits(now, now - chanStartAt)) return")
        has(pa, "neroOn && mode == Modo.OFF && fmt == \"ts\" && !firstReady &&")
        has(pa, "if (mode == Modo.OFF && !firstReady) nero.feed("); has(pa, "private val neroR = Runnable { if (!neroTick() && mode == Modo.OFF) checkCap() }")
        has(pa, "val last = if (mode == Modo.OFF && pickAt > 0L) nero.last(now - maxOf(pickAt, capFrom)) else 0L")
        // l'altro formato non lascia in programma una seconda apertura
        assertTrue("alt", pa.substring(pa.indexOf("\"alt\" -> if (!live || urls.size < 2")).substringBefore("startUrl()").contains("for (r in arrayOf(retryR, slotR)) App.main.removeCallbacks(r)"))
        // senza profilo, provati tutti e due: la scritta che ferma il canale viene prima di «Riprovo da solo»
        val fine = pa.indexOf("nero.ends(pickShown)) { capStop("); assertTrue("la scritta di sempre", fine >= 0 && fine < pa.indexOf("if (GiveUp.more(giveUps, live)) {\n            showMsg("))
        // la domanda in viaggio si chiude dovunque il canale smette
        val chiusa = "askBasta()"
        for (f in listOf("private fun stopTimers()", "private fun lineBusy(", "private fun capStop(", "private fun neroRestart(", "private fun fermoGo(")) { val i = pa.indexOf(f); assertTrue(f, i >= 0 && pa.substring(i).substringBefore("\n    }\n").contains(chiusa)) }
        has(la, "pvNo.close(); Subito.close(); pvAskBasta()")
        // la domanda rifiutata non ha aperto nessun collegamento: non vale come «HLS appena usato», se no per 40 secondi ogni 403 passava per linea
        // occupata e la scritta usciva anche 100 secondi dopo di prima
        has(pa, "if (black && http >= 400 && FermoFmt.hlsAt == fermoAskAt) FermoFmt.hlsAt = before"); has(la, "if (http >= 400 && FermoFmt.hlsAt == at) FermoFmt.hlsAt = before")
        // senza profilo: con la scritta fuori non resta in programma nessuna riapertura (la riga al pannello arrivava due volte)
        assertTrue("capStop", pa.substring(pa.indexOf("private fun capStop(")).substringBefore("\n    }\n").contains("for (r in arrayOf(retryR, slotR, giveUpR)) App.main.removeCallbacks(r)"))
    }
}
