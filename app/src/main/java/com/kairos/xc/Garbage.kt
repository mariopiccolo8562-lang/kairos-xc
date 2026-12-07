package com.kairos.xc

/**
 * «Quadretti verdi» (7 dicembre 2026). Il titolare, con il video di una TV piena di quadretti verdi e colorati: «fai un'app
 * intelligente che fa tutto da sola». È il decoder del dispositivo che sbaglia (chiavette MediaTek da 1 GB come le Fire TV Stick
 * Lite, con certi canali): il video «va» (i fotogrammi avanzano) ma l'immagine è un mosaico, quindi né il controllo del video
 * nero né quello dell'immagine ferma se ne accorgono.
 *
 * Qui solo la regola, senza Android (GarbageTest): su un ritaglio dell'immagine a grandezza vera (pixel ARGB) si misurano
 * - [Score.green]: quota di pixel nettamente verdi (verde molto più forte di rosso e blu);
 * - [Score.edges]: quota di coppie di pixel vicini con un salto netto di luminosità (oltre [STEP]). Un prato vero, anche a righe
 *   e con i giocatori, ha salti netti solo sui bordi delle cose (pochi); il mosaico del decoder rotto ne ha dappertutto.
 * È mosaico solo con tutte e due le cose insieme: tanto verde E tanti salti. Una folla o un'immagine piena di dettagli ha
 * salti ma non è verde; un campo di calcio è verde ma liscio.
 * Le soglie sono stimate su immagini di prova (mosaici da 2 a 8 pixel, prati, folle): per questo il controllo gira solo sulle
 * chiavette deboli e solo nel primo minuto di ogni canale (PlayerActivity.checkGarbage), e servono due ritagli di fila.
 */
object Garbage {
    class Score(val green: Float, val edges: Float)

    /** soglie: almeno il 40% di pixel nettamente verdi e almeno il 6% di coppie vicine con un salto di luminosità oltre 25 */
    const val GREEN_MIN = 0.40f
    const val EDGES_MIN = 0.06f
    const val STEP = 25

    private fun luma(c: Int): Int = (((c shr 16) and 0xFF) * 2 + ((c shr 8) and 0xFF) * 5 + (c and 0xFF)) / 8

    fun score(px: IntArray, w: Int, h: Int): Score {
        if (w < 2 || h < 2 || px.size < w * h) return Score(0f, 0f)
        var green = 0
        var jumps = 0L
        var pairs = 0L
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val c = px[row + x]
                val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
                if (g >= 90 && g >= r + 30 && g >= b + 30) green++
                val l = luma(c)
                if (x + 1 < w) { if (kotlin.math.abs(l - luma(px[row + x + 1])) > STEP) jumps++; pairs++ }
                if (y + 1 < h) { if (kotlin.math.abs(l - luma(px[row + w + x])) > STEP) jumps++; pairs++ }
            }
        }
        return Score(green.toFloat() / (w * h), if (pairs > 0) jumps.toFloat() / pairs else 0f)
    }

    fun isGarbage(s: Score): Boolean = s.green >= GREEN_MIN && s.edges >= EDGES_MIN
}
