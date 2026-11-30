package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** «Cuscinetto d'avvio» (3.4.49): chi ha avuto blocchi alla partenza su più canali parte con qualche secondo di video da parte */
class StartCushionTest {
    private val m = 60_000L

    @Before fun reset() { StartCushion.clear() }

    @Test
    fun senzaBlocchiSiParteVelociComeSempre() {
        assertEquals(0L, StartCushion.want(10 * m))
    }

    @Test
    fun unSoloCanaleCheSiBloccaNonBasta() {
        // tre blocchi sullo stesso canale: è quel canale, non la linea; ci pensa il cuscinetto crescente
        StartCushion.mark(1 * m, "sport1", 8_000); StartCushion.mark(2 * m, "sport1", 20_000); StartCushion.mark(3 * m, "sport1", 40_000)
        assertEquals(0L, StartCushion.want(4 * m))
    }

    @Test
    fun dueCanaliBloccatiAllaPartenzaTreSecondiDaParte() {
        StartCushion.mark(1 * m, "sport1", 8_000); StartCushion.mark(2 * m, "cinema1", 12_000)
        assertEquals(3_000L, StartCushion.want(3 * m))
    }

    @Test
    fun quattroCanaliCinqueSecondi() {
        listOf("a", "b", "c", "d").forEachIndexed { i, k -> StartCushion.mark((i + 1) * m, k, 10_000) }
        assertEquals(5_000L, StartCushion.want(5 * m))
    }

    @Test
    fun unBloccoAMetaVisioneNonConta() {
        // dopo un minuto buono di visione non è la partenza: è un'esitazione del flusso
        StartCushion.mark(1 * m, "sport1", 8_000); StartCushion.mark(2 * m, "cinema1", 5 * m)
        assertEquals(0L, StartCushion.want(3 * m))
    }

    @Test
    fun dopoMezzOraSenzaBlocchiSiTornaVeloci() {
        StartCushion.mark(1 * m, "sport1", 8_000); StartCushion.mark(2 * m, "cinema1", 12_000)
        assertEquals(3_000L, StartCushion.want(20 * m))
        assertEquals(0L, StartCushion.want(33 * m))
    }

    @Test
    fun orologioRipartitoNessunBloccoFantasma() {
        StartCushion.mark(50 * m, "sport1", 8_000); StartCushion.mark(51 * m, "cinema1", 12_000)
        assertEquals(0L, StartCushion.want(1 * m)) // dispositivo riavviato: l'orologio riparte da zero
    }

    @Test
    fun canaleSenzaNomeIgnorato() {
        StartCushion.mark(1 * m, "", 8_000); StartCushion.mark(2 * m, "cinema1", 12_000)
        assertEquals(0L, StartCushion.want(3 * m))
    }
}
