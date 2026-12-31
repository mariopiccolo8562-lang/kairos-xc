package com.kairos.xc

/**
 * 4.1.29 (il titolare: «se il pannello capisce che anche durante la visione il cliente ha blocchi rotella che gira o altro può intervenire
 * anche durante la visione»). Prima le impostazioni nuove del lettore valevano sempre dal canale dopo: chi stava davanti alla rotellina doveva
 * cambiare canale per averle. Adesso, se arrivano mentre il canale in diretta è in difficoltà PROPRIO ADESSO, l'app lo riapre da sola una volta
 * con quelle nuove.
 *
 * Il canale che va non si tocca mai: lì valgono dal canale dopo, come prima. Unica aggiunta: un blocco va e viene, e la risposta del pannello
 * può arrivare nell'attimo buono; per questo le impostazioni appena arrivate restano pronte per [FRESCHE_MS], e servono solo se in quel tempo il
 * canale si ferma di nuovo. Dalla 4.1.38 anche film e serie ([VOCI_FILM]), dal punto in cui erano. Mai più di una volta ogni [OGNI_MS], anche cambiando canale o lettore ([Freno]).
 *
 * Quando comincia la difficoltà il battito parte subito, una volta per ogni guaio ([avvisa]), così il pannello può rispondere.
 *
 * Logica pura (InterventoTest). Che cosa è «difficoltà» lo dice il diario dei blocchi ([Diario.nowMs], [Diario.avvioMs]).
 */
class Intervento(private val freno: Freno = comune, private val voci: List<Pair<String, String>> = VOCI) {
    /** quando si è riaperto l'ultima volta: uno solo per tutta l'app */
    class Freno { var ultimo = 0L }

    private var aperto = ""
    private var vista = ""
    private var arrivate = 0L
    private var detto = false

    /** il canale si apre adesso, con le impostazioni [f] ([firma]) */
    fun aperto(f: String) { aperto = f; vista = f; arrivate = 0L }

    /** il pannello ha cambiato qualcosa: se sono voci del lettore diverse da quelle con cui il canale è aperto si tengono pronte */
    fun arriva(f: String, now: Long) {
        if (aperto.isEmpty() || f == vista) return
        vista = f
        arrivate = if (f == aperto) 0L else now
    }

    /** si riapre adesso? [guaio] = il canale in diretta è in difficoltà in questo momento */
    fun tocca(guaio: Boolean, now: Long): Boolean {
        if (arrivate == 0L) return false
        if (now - arrivate >= FRESCHE_MS) { arrivate = 0L; return false } // valgono dal canale dopo
        if (!guaio || (freno.ultimo > 0L && now - freno.ultimo < OGNI_MS)) return false
        arrivate = 0L; freno.ultimo = now
        return true
    }

    /** che cosa è cambiato rispetto a com'è aperto il canale, per la riga al pannello */
    fun cambiate(): String = cambiate(aperto, vista, voci)

    /** da chiamare ogni secondo: vero una volta sola, quando il guaio comincia */
    fun avvisa(guaio: Boolean): Boolean {
        val nuovo = guaio && !detto
        detto = guaio
        return nuovo
    }

    companion object {
        val comune = Freno()
        const val OGNI_MS = 2 * 60_000L
        const val FRESCHE_MS = 2 * 60_000L
        /** un canale che non parte da così tanto è in difficoltà (i canali sani partono in 1,5-4 secondi) */
        const val AVVIO_MS = 8_000L
        /** arresi da più di così: forse davanti alla TV non c'è più nessuno, il canale non si riapre da solo */
        const val ARRESO_MS = 3 * 60_000L
        const val RIGA = "impostazioni nuove del pannello · riaperto"

        /** le voci del pannello che contano per il lettore della diretta, con il nome per la riga */
        val VOCI = listOf("o.liveFmt" to "formato", "p.buffer" to "scorta", "p.start" to "scorta", "x.stab" to "scorta", "p.quality" to "qualità", "o.adaptQ" to "qualità",
            "x.mode" to "profilo", "o.simple" to "profilo", "x.vero" to "profilo", "x.fermo" to "profilo", "o.engLive" to "motore", "o.hw" to "motore", "p.solid" to "tolleranza")
        /** 4.1.38: a schermo intero anche il nome con cui l'app si presenta al server (lì il lettore si può rifare) */
        val VOCI_LIVE = VOCI + ("o.ua" to "nome")
        /** 4.1.38: quelle che contano per un film o una serie */
        val VOCI_FILM = listOf("eng" to "motore", "o.hw" to "motore", "x.film" to "film stabili", "p.quality" to "qualità", "o.ua" to "nome")

        /** le voci di adesso in una riga sola, da confrontare; [valore] = com'è adesso la voce */
        fun firma(voci: List<Pair<String, String>> = VOCI, valore: (String) -> String): String = voci.joinToString("|") { valore(it.first) }

        fun cambiate(prima: String, dopo: String, voci: List<Pair<String, String>> = VOCI): String {
            val a = prima.split("|"); val b = dopo.split("|")
            if (a.size != voci.size || b.size != voci.size) return ""
            return voci.indices.filter { a[it] != b[it] }.map { voci[it].second }.distinct().joinToString(", ")
        }
    }
}
