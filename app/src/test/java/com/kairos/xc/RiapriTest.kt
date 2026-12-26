package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.1.24: una regola sola per riaprire un canale, a schermo intero e nel riquadro dell'anteprima */
class RiapriTest {
    private fun n(mode: Int, vero: Boolean, played: Boolean, fails: Int, net: Boolean = true, since: Long = 30_000, ref: Int = 0, refMs: Long = 0) =
        Riapri.next(mode, vero, played, fails, net, since, ref, refMs)

    /** con la voce spenta è la regola della 4.1.23, pari pari */
    @Test fun voceSpentaComeLa4123() {
        for (m in listOf(Modo.MIRKO, Modo.MAX)) for (played in listOf(true, false)) for (fails in 1..40) for (net in listOf(true, false)) {
            val was = if (Modo.stop(played, fails)) Riapri.STOP else Modo.delayMs(m, fails)
            assertEquals("modo $m, partito $played, tentativo $fails", was, n(m, false, played, fails, net, ref = 9, refMs = 90_000))
        }
        assertEquals("al quarto tentativo senza video: messaggio", Riapri.STOP, n(Modo.MIRKO, false, false, 4))
        assertEquals(800L, n(Modo.MIRKO, false, false, 3)); assertEquals(8_000L, n(Modo.MAX, false, true, 3))
    }

    @Test fun conLaVoceLaReteNonFermaMai() {
        for (fails in listOf(1, 4, 5, 50, 5_000)) {
            assertEquals("MirkoTeam: subito", 0L, n(Modo.MIRKO, true, false, fails))
            assertTrue("MaxPlayer: al massimo 30 secondi", n(Modo.MAX, true, false, fails) in 2_000L..30_000L)
        }
        assertEquals(listOf(2_000L, 4_000L, 8_000L, 16_000L, 30_000L), (1..5).map { n(Modo.MAX, true, true, it) })
        assertEquals("appena aperto: si aspetta il resto del secondo", 800L, n(Modo.MIRKO, true, true, 2, since = 200))
    }

    @Test fun conLaVoceIlMessaggioSoloPerRifiutiRipetutiODecoder() {
        assertEquals(0L, n(Modo.MIRKO, true, false, 3, ref = 3, refMs = 25_000)); assertEquals("403 da pochi secondi: linea ancora occupata", 0L, n(Modo.MIRKO, true, false, 6, ref = 6, refMs = 12_000))
        assertEquals(Riapri.STOP, n(Modo.MIRKO, true, false, 6, ref = 6, refMs = 21_000)); assertEquals(Riapri.STOP, n(Modo.MAX, true, true, 4, ref = 4, refMs = 23_000))
        assertEquals("decoder, video mai visto: come prima", Riapri.STOP, n(Modo.MIRKO, true, false, 4, net = false)); assertEquals(0L, n(Modo.MIRKO, true, true, 40, net = false))
    }

    /** 4.1.26: un canale di cui si è già vista un'immagine non finisce più in «Canale non disponibile», con o senza «x.vero» */
    @Test fun canaleGiaVistoNonSiFermaPiu() {
        for (m in listOf(Modo.MIRKO, Modo.MAX)) for (vero in listOf(true, false)) for (net in listOf(true, false)) for (played in listOf(true, false)) for (fails in listOf(1, 4, 5, 40)) {
            val w = Riapri.next(m, vero, played, fails, net, 30_000, shown = true)
            assertTrue("modo $m, voce $vero, rete $net, partito $played, tentativo $fails: si riapre", w != Riapri.STOP && w >= 0L)
            // l'attesa è quella del profilo, la stessa di un canale partito davvero
            assertEquals(Riapri.next(m, vero, true, fails, net, 30_000), w)
        }
        assertEquals("decoder al quarto tentativo, canale visto: MirkoTeam riapre", 0L, Riapri.next(Modo.MIRKO, true, false, 4, false, 30_000, shown = true))
        assertEquals(800L, Riapri.next(Modo.MIRKO, false, false, 4, false, 30_000, shown = true)); assertEquals(16_000L, Riapri.next(Modo.MAX, false, false, 4, true, 30_000, shown = true))
    }

    @Test fun canaleGiaVistoIlRifiutoContinuoFermaAncora() {
        for (m in listOf(Modo.MIRKO, Modo.MAX)) for (fails in listOf(4, 6, 40)) {
            assertEquals("401/403 di continuo da 20 secondi: resta il messaggio", Riapri.STOP, Riapri.next(m, true, true, fails, true, 30_000, 4, 21_000, shown = true))
            assertEquals(Riapri.STOP, Riapri.next(m, true, false, fails, true, 30_000, 6, 60_000, shown = true))
        }
        assertEquals("rifiuti da pochi secondi: linea ancora occupata, si riprova", 0L, Riapri.next(Modo.MIRKO, true, false, 6, true, 30_000, 6, 12_000, shown = true))
    }

    /** senza «shown» (canale mai visto, e chi chiama come prima) non cambia niente; senza profilo (il riquadro) non cambia niente comunque */
    @Test fun canaleMaiVistoEAnteprimaComePrima() {
        for (m in listOf(Modo.MIRKO, Modo.MAX)) for (vero in listOf(true, false)) for (net in listOf(true, false)) for (played in listOf(true, false)) for (fails in listOf(1, 3, 4, 5, 40)) for (ref in listOf(0 to 0L, 4 to 21_000L)) {
            val was = when {
                !vero -> if (Modo.stop(played, fails)) Riapri.STOP else Modo.delayMs(m, fails)
                Vero.refusedForGood(ref.first, ref.second) || Vero.stop(played, fails, net) -> Riapri.STOP
                else -> Vero.delayMs(m, fails, 30_000)
            }
            assertEquals("modo $m, voce $vero, rete $net, partito $played, tentativo $fails", was, Riapri.next(m, vero, played, fails, net, 30_000, ref.first, ref.second))
            assertEquals(was, Riapri.next(m, vero, played, fails, net, 30_000, ref.first, ref.second, shown = false))
        }
        assertEquals("mai visto, decoder: al quarto tentativo il messaggio", Riapri.STOP, Riapri.next(Modo.MIRKO, true, false, 4, false, 30_000))
        assertEquals(Riapri.STOP, Riapri.next(Modo.MAX, false, false, 4, true, 30_000))
        for (vero in listOf(true, false)) for (net in listOf(true, false)) for (played in listOf(true, false)) for (fails in 1..8)
            assertEquals("riquadro senza profilo, rete $net, partito $played, tentativo $fails", Riapri.next(Modo.OFF, vero, played, fails, net, 30_000), Riapri.next(Modo.OFF, vero, played, fails, net, 30_000, shown = true))
        assertEquals(Riapri.STOP, Riapri.next(Modo.OFF, false, true, 1, false, 30_000, shown = true)); assertEquals(Riapri.STOP, Riapri.next(Modo.OFF, false, false, 3, true, 30_000, shown = true))
    }

    /** seconda verifica: il riquadro lasciato acceso su un canale spento non riapre per sempre */
    @Test fun ilRiquadroNonInsistePerSempre() {
        assertEquals(false, Riapri.previewOver(0)); assertEquals("un server pieno per venti secondi si aspetta", false, Riapri.previewOver(20_000))
        assertEquals(false, Riapri.previewOver(Riapri.PREVIEW_MAX_MS - 1)); assertEquals(true, Riapri.previewOver(Riapri.PREVIEW_MAX_MS)); assertEquals(true, Riapri.previewOver(3_600_000))
        // quante riaperture al massimo prima di fermarsi: MirkoTeam con la voce (una ogni 3,3 s con i tentativi della libreria) e senza (dopo che era partito)
        assertTrue(Riapri.PREVIEW_MAX_MS / 3_300 <= 40); assertTrue(Riapri.PREVIEW_MAX_MS >= 60_000)
    }

    /** senza profilo la regola vale solo per il riquadro dell'anteprima */
    @Test fun riquadroSenzaProfilo() {
        assertEquals(listOf(1_500L, 3_000L, 4_500L, 6_000L, 7_500L, Riapri.STOP), (1..6).map { n(Modo.OFF, false, true, it) })
        assertEquals("mai partito: due tentativi, poi «Anteprima non disponibile»", listOf(1_500L, 3_000L, Riapri.STOP), (1..3).map { n(Modo.OFF, false, false, it) })
        assertEquals("decoder o formato: subito, con OK lo schermo intero ha i suoi rimedi", Riapri.STOP, n(Modo.OFF, false, true, 1, net = false))
        assertEquals("la voce senza profilo non cambia niente", n(Modo.OFF, false, false, 2), n(Modo.OFF, true, false, 2))
    }

    /** 4.1.27: il messaggio finale dipende solo dai tentativi dell'indirizzo di partenza ([mine]); le pause invece da tutti */
    @Test fun unGuaioDellAltroFormatoNonFaUscireIlMessaggio() {
        for (m in listOf(Modo.MIRKO, Modo.MAX)) for (vero in listOf(true, false)) for (fails in 4..12) {
            assertTrue("formato rotto dell'HLS messo dall'app", Riapri.next(m, vero, false, fails, false, 500, mine = 0) != Riapri.STOP)
            assertTrue("tre dell'indirizzo di partenza", Riapri.next(m, vero, false, fails, false, 500, mine = 3) != Riapri.STOP)
            assertEquals("quattro: come sempre", Riapri.STOP, Riapri.next(m, vero, false, fails, false, 500, mine = 4))
            assertEquals("senza dire niente vale la regola di prima", Riapri.STOP, Riapri.next(m, vero, false, fails, false, 500))
            assertEquals("le pause restano quelle", Riapri.next(m, vero, true, fails, false, 500), Riapri.next(m, vero, false, fails, false, 500, mine = 0))
        }
    }
}
