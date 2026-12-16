package com.kairos.xc

import org.json.JSONObject

/**
 * «✨ Migliora la visione» (15 dicembre 2026). Il titolare: «un pulsante al cliente dentro l'app che attiva le migliori
 * impostazioni per lui, tenendo conto della rete, della RAM, di tutto», «nella pagina Home», «fallo sempre di prova per me»,
 * e poi: «deve fare ed attivare tutto quello che lo necessita in automatico e fare un controllo completo».
 * Riquadro in Home, solo se il pannello accende la voce «h.tune» (spenta di serie). Al tocco: controllo completo ([TuneCheck]),
 * poi [plan] decide TUTTE le voci del lettore che contano per la fluidità della diretta, più modalità leggera e locandine della
 * Home sulle TV con poca memoria. Le scelte sono quelle del CLIENTE (come nelle Impostazioni): quello che il pannello impone vince
 * sempre. «↩ Come prima» rimette i valori di prima. Le regole sono pure e provate in TuneTest.
 */
object Tune {
    /** voci del lettore che il pulsante decide (scelte del cliente, vedi Remote.playerValues) */
    val KEYS = listOf("p.start", "p.solid", "p.buffer", "p.quality", "o.liveFmt", "o.engLive", "o.hw", "o.adaptQ", "o.drainQ", "o.simple", "o.homeArt", "o.engMovie", "o.engSeries")
    private const val LITE = "liteMode"
    private const val WEEK = 7L * 24 * 3600_000

    /** [set] voci del lettore, [lite] modalità leggera (null = non si tocca), [found] cosa si è visto, [done] cosa si è cambiato */
    class Plan(val set: Map<String, String>, val lite: String?, val found: List<String>, val done: List<String>)

    fun plan(c: TuneCheck.Result): Plan {
        val found = ArrayList<String>(); val done = ArrayList<String>()
        val weak = c.dev == "D" || c.ramMb in 1..1200
        val slow = c.dl in 0.1..6.0
        val wifiWeak = c.wifi && c.rssi in -120..-73
        val jumpy = c.jitter > 30
        val gappy = c.lineOk && c.lineGapMs >= 1500
        val serverBad = (c.lineOk && c.lineGapMs >= 2500) || (c.stalls >= 5 && c.dl >= 20 && !jumpy && !wifiWeak)
        val unstable = jumpy || gappy || wifiWeak || c.stalls >= 5
        val noHw = !c.hw1080

        // --- cosa si è visto (in parole semplici) ---
        found += if (c.dl > 0) "Internet: ${Math.round(c.dl)} Mbit/s" + (if (c.jitter >= 0) ", stabilità ${if (jumpy) "bassa" else "buona"}" else "") else "Internet: non sono riuscito a misurarlo"
        found += when {
            !c.lineOk -> "Server della lista: non sono riuscito a provarlo"
            serverBad -> "Server della lista: a tratti si ferma (fino a ${c.lineGapMs / 1000.0} s)"
            gappy -> "Server della lista: qualche piccola pausa"
            else -> "Server della lista: regolare"
        }
        found += "TV: ${if (weak) "poca memoria" else "memoria sufficiente"}${if (c.ramMb > 0) " (${Math.round(c.ramMb / 100.0) / 10.0} GB)" else ""}${if (noHw) ", decoder non sicuro per l'FHD" else ""}"
        if (c.wifi) found += if (wifiWeak) "Wi-Fi: segnale debole (${c.rssi} dBm)" else "Wi-Fi: segnale buono" else found += "Collegata via cavo"
        if (c.stalls > 0) found += "Fermate negli ultimi 7 giorni: ${c.stalls}"

        // --- decisioni, voce per voce ---
        /* 16 dicembre 2026 (il titolare, regola n. 1: «nessuna rotellina e nessun blocco», poi «invece di 8 facciamo la scorta di 6 così
           si velocizza»): 6 secondi sempre (con la tolleranza la scorta cresce da sola fino a ~10 s durante la visione), 8 solo dove il
           server della lista si è fermato per 3 secondi o più. Memoria «stabile» e «riprova lo stesso canale» sempre.
           Film e serie NON si toccano (16 dicembre 2026, il titolare: con VLC e la modalità semplice i film restavano neri e muti) */
        val gap3 = c.lineOk && c.lineGapMs >= 3000
        val start = if (gap3) "8" else "6"
        val set = linkedMapOf(
            // scorta prima di partire: più la rete o il server sono incerti, più secondi da parte
            "p.start" to start,
            // tolleranza ai cali: sempre (si riattacca senza fermarsi quando il server tace)
            "p.solid" to "on",
            // la tolleranza lavora sul TS: diretta sempre in TS, l'HLS resta di scorta
            "o.liveFmt" to "ts",
            // memoria del lettore: «stabile» se la linea è incerta, altrimenti equilibrata
            "p.buffer" to "stable",
            // qualità: fino a 720p con poca banda o senza decoder sicuro, fino a FHD sulle TV deboli, altrimenti automatica
            "p.quality" to when { slow || (weak && noHw) -> "720"; weak -> "1080"; else -> "auto" },
            // lettore: ExoPlayer sulle TV deboli (meno memoria), altrimenti automatico (VLC di riserva)
            "o.engLive" to if (weak) "exo" else "auto",
            // decodifica: automatica (hardware quando regge)
            "o.hw" to "auto",
            // qualità adattiva: con linea buona spenta (niente cambi di formato = niente rotellina), accesa se la linea non regge
            "o.adaptQ" to if (slow || weak || unstable) "true" else "false",
            // discesa anticipata: solo con poca banda (ogni cambio di formato riapre il canale)
            "o.drainQ" to if (slow) "true" else "false",
            // server che si ferma: prima si riprova lo stesso canale, senza saltare a formati o versioni (come MirkoTeam)
            "o.simple" to "on",
        )
        if (weak) set["o.homeArt"] = "off"

        done += "Scorta prima di partire: $start secondi"
        done += "Riaggancio automatico ai cali del server: acceso"
        done += when (set["p.quality"]) { "720" -> "Qualità: fino a 720p"; "1080" -> "Qualità: fino a Full HD"; else -> "Qualità: automatica" }
        done += if (set["o.adaptQ"] == "false") "Cambi di qualità durante la visione: spenti (niente rotellina)" else "Cambi di qualità: solo se la linea non regge"
        done += "Memoria del lettore: stabile"
        done += "Se il server si ferma: si riprova lo stesso canale"
        done += "Film e serie: come sempre (non cambiano)"
        if (weak) { done += "Modalità leggera e Home senza locandine"; done += "Lettore: ExoPlayer" }
        if (wifiWeak) done += "Consiglio: avvicina il router o usa il cavo, il Wi-Fi è debole"
        return Plan(set, if (weak) "on" else null, found, done)
    }

    /* ---------------- fermate degli ultimi 7 giorni (solo l'ora, sul dispositivo) ---------------- */
    fun stallNote(now: Long = System.currentTimeMillis()) {
        val keep = stallTimes().filter { now - it in 0..WEEK }.takeLast(199) + now
        Store.tuneStalls = keep.joinToString(",")
    }
    fun stalls(now: Long = System.currentTimeMillis()): Int = stallTimes().count { now - it in 0..WEEK }
    /** fermate dopo l'ultimo controllo, nell'ultima ora */
    fun stallsHourSince(since: Long, now: Long = System.currentTimeMillis()): Int = stallTimes().count { it > since && now - it in 0..3600_000L }

    /**
     * Controllo automatico (15 dicembre 2026, il titolare: «fai tutto in modo automatico»), solo con il pulsante acceso dal
     * pannello: la prima volta, poi una volta al giorno, e prima se dall'ultimo controllo ci sono state 3 fermate in un'ora.
     * Se il cliente ha premuto «Come prima» non si rifà da solo finché non lo ripreme lui.
     */
    fun autoDue(now: Long, lastAt: Long, undone: Boolean, stallsHour: Int): Boolean =
        !undone && (lastAt <= 0L || now - lastAt >= 24 * 3600_000L || (stallsHour >= 3 && now - lastAt >= 15 * 60_000L))
    private fun stallTimes(): List<Long> = Store.tuneStalls.split(',').mapNotNull { it.trim().toLongOrNull() }

    /* ---------------- applica / come prima ---------------- */
    val applied: Boolean get() = Store.tunePrev.isNotEmpty()

    fun apply(p: Plan) {
        if (!applied) {
            val prev = JSONObject()
            for (k in KEYS) prev.put(k, Store.playerOption(k, ""))
            prev.put(LITE, Store.liteRaw())
            Store.tunePrev = prev.toString()
        }
        for ((k, v) in p.set) Store.setPlayerOption(k, v)
        p.lite?.let { Store.liteMode = it }
    }

    /** il cliente ha scelto «Come prima»: niente controlli automatici finché non preme di nuovo «Migliora» */
    var undone: Boolean
        get() = Store.tunePrev.isEmpty() && Store.tuneAt < 0
        private set(v) { if (v) Store.tuneAt = -1L }

    fun undo() {
        undone = true
        val prev = try { JSONObject(Store.tunePrev) } catch (_: Exception) { null } ?: return
        for (k in KEYS) Store.setPlayerOption(k, prev.optString(k, ""))
        if (prev.has(LITE)) Store.liteMode = prev.optString(LITE, "auto").ifEmpty { "auto" }
        Store.tunePrev = ""
    }

    /**
     * 3.6.20 (16 dicembre 2026, il titolare: «se tolgo migliora i film vanno»): le versioni 3.6.13-3.6.19 mettevano VLC per film e
     * serie. Una volta sola, all'avvio: dove «Migliora» è attivo, film e serie tornano alla scelta di prima ([vodBackValues]).
     */
    val VOD_KEYS = listOf("o.engMovie", "o.engSeries")
    fun vodBackValues(prevJson: String): Map<String, String>? {
        if (prevJson.isEmpty()) return null
        val prev = try { JSONObject(prevJson) } catch (_: Exception) { JSONObject() }
        return VOD_KEYS.associateWith { prev.optString(it, "") }
    }
    fun vodBack() {
        if (Store.tuneVodBack) return
        try { vodBackValues(Store.tunePrev)?.forEach { (k, v) -> Store.setPlayerOption(k, v) } } catch (_: Throwable) {}
        Store.tuneVodBack = true
    }

    /**
     * 3.6.21 (16 dicembre 2026, il titolare: far ripartire «Velocizza la tua app» dal pannello anche a chi ha scelto «Come prima»).
     * Comando «tune» dal pannello: toglie «Come prima» e fa rifare il controllo alla prossima Home (subito se la Home è aperta).
     * Le scelte di prima restano salvate: «Come prima» le rimette ancora. Niente se il pulsante è spento dal pannello.
     */
    fun rearm(): Boolean {
        if (!shown()) return false
        Store.tuneAt = 0L // 0 = «mai fatto»: autoDue vero, e «Come prima» (tuneAt < 0) non vale più
        return true
    }

    /** il pannello ha acceso il pulsante? (voce «h.tune») */
    fun shown(): Boolean = Remote.flag("h.tune")
}
