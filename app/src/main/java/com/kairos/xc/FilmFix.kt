package com.kairos.xc

import org.json.JSONArray
import org.json.JSONObject

/**
 * 4.1.38 «Film e serie si riparano da soli» (31 dicembre 2026). Il titolare: «aggiungere tutto quello che serve per combattere gli errori anche sui
 * film», «creare qualcosa che non serva sempre aggiornamento ai clienti», «deve sempre risolvere il pannello».
 *
 * Nel suo rapporto i film che non partivano erano quasi tutti di due tipi: il server che risponde «no» (HTTP 451, 453, 405…) e il formato sbagliato
 * ([HlsBroken.wrongGuess]). Per il primo l'app sapeva solo riaprire lo stesso indirizzo. Adesso:
 *  1. il «no» dei primi secondi può essere il canale appena lasciato, che il fornitore conta ancora (linee con una connessione): si aspetta un
 *     attimo e si riapre, come già per i canali ([waitMs]);
 *  2. se insiste si cerca nella lista un'altra copia dello STESSO film o episodio ([same]) e si continua da lì, dallo stesso minuto;
 *  3. poi i rimedi di sempre (server di riserva, riapertura, VLC).
 * L'ordine e i numeri li può cambiare il pannello senza aggiornare l'app ([Reg], «film.…»). Logica pura (FilmFixTest).
 */
object FilmFix {
    /** il server dice che quel file non c'è: aspettare non serve */
    private val GONE = setOf(404, 410)

    /** risposte che di solito vogliono dire «la linea è già in uso»: passano da sole, si aspetta di più. Alle altre si concede una volta sola,
     *  poi subito un'altra copia: il cliente non deve restare davanti alla rotellina */
    private val BUSY = setOf(403, 407, 429, 458, 503, 509)

    /** quanto si aspetta prima di riaprire lo stesso indirizzo; 0 = non si aspetta. [n] = attese già fatte per questo film */
    fun waitMs(http: Int, n: Int): Long =
        if (http !in 400..599 || http in GONE || n >= (if (http in BUSY) Regole.i(Reg.FILM_SLOT) else minOf(1, Regole.i(Reg.FILM_SLOT)))) 0L else Regole.l(Reg.FILM_SLOT_MS) * (n + 1)

    /* ---------------- quale rimedio, in che ordine ---------------- */
    private val STEP = mapOf('1' to "reload", '2' to "server", '3' to "copy", '4' to "soft", '5' to "vlc")

    /** l'ordine scelto dal pannello: una cifra per rimedio (1 ricarica, 2 server di riserva, 3 altra copia, 4 decodifica software, 5 VLC); 0 = quello dell'app */
    fun steps(n: Long): List<String> = if (n <= 0L) emptyList() else n.toString().mapNotNull { STEP[it] }
    /** sta in piedi? Solo quelle cifre; ogni rimedio al massimo due volte */
    fun stepsOk(n: Long): Boolean = n == 0L || n.toString().let { s -> s.all { it in STEP } && s.all { c -> s.count { it == c } <= 2 } }

    /** i rimedi per un film che dà errore. [refused] = il server ha risposto «no»; [decoder] = la TV non sa leggere il video; [connect] = il server non risponde */
    fun errorSteps(refused: Boolean, decoder: Boolean, connect: Boolean, told: Long = Regole.l(Reg.FILM_STEPS)): List<String> {
        val s = steps(told).ifEmpty { when {
            refused -> listOf("copy", "server", "reload", "soft")
            connect -> listOf("server", "reload", "copy", "soft")
            decoder -> listOf("reload", "copy", "server", "soft")
            else -> listOf("reload", "server", "copy", "soft")
        } }
        return if (Regole.i(Reg.FILM_COPY) == 0) s.filter { it != "copy" } else s
    }
    /** il film resta fermo a lungo senza errori */
    fun stallSteps(): List<String> = if (Regole.i(Reg.FILM_COPY) == 0) listOf("reload", "server", "reload") else listOf("reload", "server", "copy", "reload")

    /* ---------------- altra copia dello stesso film ---------------- */
    private val YEAR = Regex("[(\\[]\\s*((?:19|20)\\d\\d)\\s*[)\\]]")
    const val COPIES = 3

    /** un titolo della lista, quel tanto che serve a dire «è lo stesso» */
    class T(val name: String, val year: String, val img: String) {
        val y: String = YEAR.find(name)?.groupValues?.get(1) ?: Regex("(?:19|20)\\d\\d").find(year)?.value.orEmpty()
        val key: String = Unite.key(name.replace(YEAR, " "))
    }

    /** stesso film? Titolo uguale senza la sigla della qualità, e stesso anno. Se un anno manca serve la stessa locandina: due film diversi con lo
     *  stesso titolo esistono, e aprire quello sbagliato è peggio di un errore */
    fun same(a: T, b: T): Boolean = a.key.isNotEmpty() && a.key == b.key &&
        (if (a.y.isNotEmpty() && b.y.isNotEmpty()) a.y == b.y else a.img.startsWith("http") && a.img == b.img)

    /** la parola più lunga del titolo, per cercare nel database; "" = non si cerca */
    fun word(name: String): String = name.replace(YEAR, " ").split(Regex("[^A-Za-z0-9]+")).filter { it.length >= 2 && Unite.key(it).isNotEmpty() }.maxByOrNull { it.length }.orEmpty()

    /** prima le copie che ogni TV sa leggere, il 4K e l'HEVC per ultimi */
    fun rank(name: String): Int { val n = " " + name.lowercase(java.util.Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ") + " "
        return (if (listOf(" 4k ", " uhd ", " 2160p ").any { it in n }) 2 else 0) + (if (listOf(" hevc ", " h265 ", " x265 ", " h 265 ").any { it in n }) 1 else 0) }

    /** «S2 E5 · …» → stagione e numero dell'episodio */
    fun epOf(sub: String): Pair<Int, Int>? = Regex("^S(\\d+) E(\\d+)").find(sub)?.let { (it.groupValues[1].toIntOrNull() ?: return null) to (it.groupValues[2].toIntOrNull() ?: return null) }

    /** l'episodio [n] della stagione [s] nella scheda del server: numero e tipo di file. Come in DetailActivity, anche con gli episodi in elenco */
    fun episode(j: JSONObject?, s: Int, n: Int): Pair<String, String>? {
        fun hit(o: JSONObject, sk: String, i: Int): Pair<String, String>? {
            val se = o.optString("season", sk).toIntOrNull() ?: sk.toIntOrNull() ?: 1
            val nu = o.optString("episode_num").toIntOrNull() ?: (i + 1)
            return if (se == s && nu == n && o.optString("id").isNotEmpty()) o.optString("id") to o.optString("container_extension") else null
        }
        fun list(a: JSONArray, sk: String): Pair<String, String>? { for (i in 0 until a.length()) a.optJSONObject(i)?.let { o -> hit(o, sk, i)?.let { return it } }; return null }
        j?.optJSONArray("episodes")?.let { a ->
            for (x in 0 until a.length()) when (val v = a.opt(x)) { is JSONArray -> list(v, "${x + 1}")?.let { return it }; is JSONObject -> hit(v, "1", x)?.let { return it } }
            return null
        }
        val e = j?.optJSONObject("episodes") ?: return null
        for (k in e.keys()) e.optJSONArray(k)?.let { a -> list(a, k)?.let { return it } }
        return null
    }

    /** la copia che andava, finché l'app resta aperta: la volta dopo il film parte subito da lì. Mai scritta sulla TV (è un indirizzo) */
    private val good = object : LinkedHashMap<String, String>(16, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>?): Boolean = size > 50 }
    @Synchronized fun known(id: String): String = good[id].orEmpty()
    @Synchronized fun works(id: String, url: String) { if (id.isNotEmpty() && url.isNotEmpty()) good[id] = url }
    @Synchronized fun forget(id: String) { good.remove(id) }
}
