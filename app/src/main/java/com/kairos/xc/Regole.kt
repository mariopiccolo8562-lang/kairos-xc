package com.kairos.xc

import org.json.JSONObject

/**
 * 4.1.31 «Regole dal pannello» (30 dicembre 2026; il titolare: «devi trovare il modo di modificare le app senza fare sempre gli aggiornamenti», «che
 * arrivi al cliente senza che faccia nulla»). I tempi e le soglie che fino alla 4.1.29 si potevano cambiare solo con un'app nuova stanno in questo
 * elenco: il pannello ne manda altri e la TV li usa, senza installare niente.
 *
 * Che cosa può arrivare: SOLO numeri, solo per i nomi di questo elenco, ognuno dentro i suoi limiti. Mai indirizzi, mai testi, mai codice. Un nome
 * che non c'è si salta (l'ha un'app più nuova); un numero fuori dai limiti, o numeri che insieme non stanno in piedi ([ok]), fanno rifiutare TUTTO:
 * mezza regola è peggio di nessuna.
 *
 * Quando valgono: mai mentre si guarda, nemmeno nel riquadro. Senza regole i valori sono quelli della 4.1.29, uno per uno (RegoleTest).
 *
 * Ritorno da sola: solo se con le regole nuove l'app non arriva ad aprirsi due volte di seguito. Allora si rimettono quelle di prima (se no il cliente
 * resta fuori), quella versione su questa TV non torna più, e al pannello si dice quale. Se invece i blocchi visti dal cliente sono molti di più di
 * prima ([Prova]) la TV NON torna indietro: lo dice al pannello, che prova un rimedio alla volta (il titolare, 30 dicembre 2026: «non mi piace che
 * dopo due blocchi passa alla 29, trova altra soluzione»).
 *
 * Logica pura, senza Android: quello che si salva passa da [Regole.Casa].
 */
enum class Reg(val id: String, val def: Long, val min: Long, val max: Long) {
    /* immagine ferma con l'audio che va ([Fermo], [Modo], [FreezeCap]) */
    FERMO_ASK("fermo.ask", 3, 2, 8), FERMO_FIRST("fermo.first", 4, 3, 10), FERMO_SEC("fermo.sec", 6, 4, 15), MODO_FREEZE("modo.freeze", 10, 6, 20),
    FERMO_REST("fermo.rest", 60_000, 15_000, 300_000), FERMO_SLOT("fermo.slot", 40_000, 10_000, 90_000), CAP_FREEZE("cap.freeze", 4, 3, 12),
    /* canale nero ([Nero]) e canale che non parte ([StartCap], [GiveUp]) */
    NERO_ASK("nero.ask", 3_000, 1_500, 6_000), NERO_GO("nero.go", 5_000, 3_000, 9_000), NERO_MORE("nero.more", 2_000, 0, 5_000),
    NERO_DOUBT("nero.doubt", 7_000, 4_000, 12_000), NERO_SLOW("nero.slow", 10_000, 5_000, 20_000),
    CAP_OTHER("cap.other", 6_000, 4_000, 15_000), CAP_STOP("cap.stop", 12_000, 10_000, 40_000), GIVE_MAX("give.max", 3, 1, 10), GIVE_DELAY("give.delay", 30_000, 10_000, 120_000),
    /* quanto si aspetta un canale che tace, e ogni quanto si riapre ([Modo], [Riapri], [Vero]) */
    WAIT_HLS("wait.hls", 15_000, 6_000, 40_000), WAIT_TS("wait.ts", 25_000, 8_000, 60_000), WAIT_DEAD("wait.dead", 10_000, 5_000, 30_000),
    PLAIN_TRIES("plain.tries", 5, 2, 12), PLAIN_STEP("plain.step", 1_500, 800, 6_000),
    VERO_GAP("vero.gap", 1_000, 500, 5_000), VERO_REFUSED_N("vero.refused.n", 4, 2, 12), VERO_REFUSED_MS("vero.refused.ms", 20_000, 8_000, 120_000),
    /* scorta dei due profili, in millisecondi ([Modo.buf]; la chiavetta da 1 GB con MaxPlayer ha la sua e resta com'è) */
    MT_MIN("mt.min", 10_000, 4_000, 20_000), MT_MAX("mt.max", 12_000, 6_000, 30_000), MT_START("mt.start", 2_500, 500, 6_000), MT_BACK("mt.back", 5_000, 1_000, 10_000),
    MX_MIN("mx.min", 8_000, 4_000, 20_000), MX_MAX("mx.max", 25_000, 8_000, 40_000), MX_START("mx.start", 1_500, 500, 6_000), MX_BACK("mx.back", 3_000, 1_000, 10_000),
    /* indirizzo finto dell'operatore ([SmartDns]): 0 = come la 4.1.29; quanto si aspetta il DNS cifrato */
    DNS_FAKE("dns.fake", 1, 0, 1), DNS_WAIT("dns.wait", 2_500, 1_000, 6_000),
    /* 4.1.34, lettura dei canali TS ([TsReaders]): 1 = un pacchetto per immagine, il separatore dove manca lo mette l'app; 0 = come la 4.1.31 */
    TS_SEP("ts.sep", 1, 0, 1),
    /* 4.1.38, film e serie ([FilmFix], [GiveUp], [Film]): quante attese e di quanto se il server dice «no», se si cerca un'altra copia, l'ordine dei rimedi
     * (una cifra ciascuno, 0 = quello dell'app), le riprove da sole; e la scorta di «Film stabili»: quanto si vuole guardare di fila, la prima, la più lunga */
    FILM_SLOT("film.slot", 3, 0, 8), FILM_SLOT_MS("film.slot.ms", 1_000, 500, 5_000), FILM_COPY("film.copy", 1, 0, 1), FILM_STEPS("film.steps", 0, 0, 9_999_999_999),
    FILM_MAX("film.max", 3, 1, 10), FILM_DELAY("film.delay", 30_000, 5_000, 120_000),
    FILM_GOAL("film.goal", 600_000, 120_000, 1_800_000), FILM_FIRST("film.first", 10_000, 5_000, 30_000), FILM_CAP("film.cap", 60_000, 20_000, 120_000);

    companion object { private val byId = values().associateBy { it.id }; fun of(id: String): Reg? = byId[id] }
}

object Regole {
    /** quello che resta salvato sulla TV; nei test è finto */
    interface Casa {
        /** regole in uso e quelle di prima: «{v, r:{nome: numero}}», vuoto = quelle dell'app */
        var now: String
        var before: String
        /** arrivate mentre si guardava: valgono appena si torna ai menu */
        var next: String
        /** da quando valgono (ms dell'orologio) */
        var at: Long
        /** versioni che qui sono andate male, con il motivo: «3:avvio,5:non valida». «7:blocchi» = in uso, ma i blocchi sono di più: lo si è detto al pannello */
        var bad: String
        /** conti della visione: secondi guardati e blocchi visti, con le regole in uso e con quelle di prima: «sec,blocchi,sec,blocchi» */
        var count: String
    }
    @Volatile var casa: Casa? = null

    private val base = LongArray(Reg.values().size) { Reg.values()[it].def }
    @Volatile private var use = base
    /** il numero della regola [r] adesso */
    fun l(r: Reg): Long = use[r.ordinal]
    fun i(r: Reg): Int = use[r.ordinal].toInt()
    /** versione delle regole in uso (0 = quelle dell'app) */
    @Volatile var ver = 0
        private set

    /** i numeri di [j] («r») sopra a quelli dell'app; null = non va bene, non si prende niente */
    fun read(j: JSONObject?): LongArray? {
        val out = base.copyOf()
        val o = j?.optJSONObject("r") ?: return if (j != null && !j.has("r")) out else null
        for (k in o.keys()) {
            val r = Reg.of(k) ?: continue
            val n = o.opt(k) as? Number ?: return null
            val v = n.toLong()
            if (n.toDouble() != v.toDouble() || v !in r.min..r.max) return null
            out[r.ordinal] = v
        }
        return out.takeIf { ok(it) }
    }

    /** i numeri stanno in piedi insieme? L'ordine dei controlli nel lettore, e le scorte come le vuole ExoPlayer (se no si chiude) */
    fun ok(a: LongArray): Boolean {
        fun g(r: Reg) = a[r.ordinal]
        return g(Reg.FERMO_ASK) < g(Reg.FERMO_FIRST) && g(Reg.FERMO_FIRST) <= g(Reg.FERMO_SEC) && g(Reg.FERMO_SEC) <= g(Reg.MODO_FREEZE) &&
            g(Reg.NERO_ASK) < g(Reg.NERO_GO) && g(Reg.NERO_GO) < g(Reg.NERO_DOUBT) && g(Reg.NERO_DOUBT) < g(Reg.NERO_SLOW) &&
            g(Reg.CAP_OTHER) < g(Reg.CAP_STOP) && g(Reg.NERO_GO) < g(Reg.CAP_STOP) - 4_000 &&
            FilmFix.stepsOk(g(Reg.FILM_STEPS)) && g(Reg.FILM_FIRST) <= g(Reg.FILM_CAP) &&
            buf(g(Reg.MT_START), g(Reg.MT_BACK), g(Reg.MT_MIN), g(Reg.MT_MAX)) && buf(g(Reg.MX_START), g(Reg.MX_BACK), g(Reg.MX_MIN), g(Reg.MX_MAX))
    }
    private fun buf(start: Long, back: Long, min: Long, max: Long): Boolean = start <= back && back <= min && min <= max

    private fun json(s: String): JSONObject? = if (s.isEmpty()) null else try { JSONObject(s) } catch (_: Exception) { null }
    private fun verOf(s: String): Int = json(s)?.optInt("v", 0) ?: 0
    /** rifiutata da questa TV: non torna più. «blocchi» non è un rifiuto: decide il pannello */
    fun isBad(c: Casa, v: Int): Boolean = c.bad.split(',').any { it.substringBefore(':') == "$v" && !it.endsWith(":$WORSE") }
    private const val WORSE = "blocchi"
    private fun note(c: Casa, v: Int, why: String) { c.bad = (c.bad.split(',').filter { it.isNotEmpty() && it.substringBefore(':') != "$v" } + "$v:$why").takeLast(20).joinToString(",") }

    /** all'avvio, prima di tutto il resto. [n] = avvii di seguito non arrivati in fondo, più questo ([App]). Vero = quelle nuove non andavano, si è
     *  tornati a quelle di prima */
    @Synchronized fun start(c: Casa, n: Int, now: Long): Boolean {
        casa = c
        val back = c.now.isNotEmpty() && n > Prova.STARTS && now - c.at in 0..Prova.NEW_MS
        if (back) back(c, "avvio", now)
        val a = json(c.now)?.let { read(it) }
        if (a == null) { if (c.now.isNotEmpty()) c.now = ""; use = base; ver = 0 } else { use = a; ver = verOf(c.now) }
        return back
    }
    /** «avvio sicuro»: via tutto, si riparte dai numeri dell'app */
    @Synchronized fun reset(c: Casa) { c.now = ""; c.before = ""; c.next = ""; c.count = ""; use = base; ver = 0 }

    /** le regole [raw] arrivate dal pannello. [viewing] = si sta guardando: restano da parte. Versione 0 = tornare a quelle dell'app */
    @Synchronized fun arrive(raw: JSONObject?, viewing: Boolean, now: Long) {
        val c = casa ?: return
        val v = raw?.optInt("v", -1) ?: -1
        if (raw == null || v < 0) return
        if (v == ver) { c.next = ""; return } // sono già in uso: se ne aspettava un'altra, il pannello ha cambiato idea
        if (isBad(c, v)) return
        if (read(raw) == null) { reject(c, v, "non valida"); return }
        c.next = JSONObject().put("v", v).apply { raw.optJSONObject("r")?.let { put("r", it) } }.toString()
        apply(viewing, now)
    }
    /** quelle da parte valgono da adesso, se non si sta guardando. Vero = cambiate */
    @Synchronized fun apply(viewing: Boolean, now: Long): Boolean {
        val c = casa ?: return false
        if (viewing || c.next.isEmpty()) return false
        val s = c.next; c.next = ""
        val a = json(s)?.let { read(it) } ?: return false
        val v = verOf(s)
        val k = Prova.parse(c.count)
        c.before = c.now
        c.now = if (v == 0) "" else s
        c.at = now
        // i conti di prima restano come metro solo se sono abbastanza: se no si tiene il metro vecchio
        c.count = Prova.text(if (k[0] >= Prova.MIN_SEC) longArrayOf(0, 0, k[0], k[1]) else longArrayOf(0, 0, k[2], k[3]))
        use = a; ver = v
        return true
    }

    /** questa versione qui non va: si rimettono quelle di prima. [why] va al pannello, accanto al numero */
    private fun back(c: Casa, why: String, now: Long) {
        val v = verOf(c.now)
        reject(c, v, why)
        val p = c.before.takeIf { it.isNotEmpty() && !isBad(c, verOf(it)) && json(it)?.let { j -> read(j) } != null }.orEmpty()
        c.now = p; c.before = ""; c.next = ""; c.at = now
        val k = Prova.parse(c.count); c.count = Prova.text(longArrayOf(0, 0, k[2], k[3]))
        use = json(p)?.let { read(it) } ?: base; ver = verOf(p)
    }
    private fun reject(c: Casa, v: Int, why: String) { if (v > 0 && !isBad(c, v)) note(c, v, why) }

    /** [sec] secondi di diretta guardati e [stalls] blocchi visti in più. Vero = con le regole nuove va peggio: i numeri restano, e da adesso il
     *  pannello lo sa ([tell]), una volta per versione ([judge] = si può: non si sta guardando) */
    @Synchronized fun viewed(sec: Long, stalls: Long, now: Long, judge: Boolean = true): Boolean {
        val c = casa ?: return false
        val k = Prova.parse(c.count)
        k[0] += sec.coerceAtLeast(0); k[1] += stalls.coerceAtLeast(0)
        if (k[0] > Prova.FULL_SEC) { k[0] /= 2; k[1] /= 2 } // contano di più gli ultimi giorni
        c.count = Prova.text(k)
        if (!judge || ver == 0 || now - c.at !in 0..Prova.WATCH_MS || !Prova.worse(k) || "$ver:$WORSE" in c.bad.split(',')) return false
        note(c, ver, WORSE)
        return true
    }

    /* conti della visione in corso, dal lettore (una volta al secondo): si scrivono ogni tanto, non a ogni secondo */
    private val sec = java.util.concurrent.atomic.AtomicLong()
    private val seen = java.util.concurrent.atomic.AtomicLong()
    /** un secondo di diretta guardato ([on]), con un blocco appena visto dal cliente ([stall]) */
    fun second(on: Boolean, stall: Boolean) { if (on) sec.incrementAndGet(); if (stall) seen.incrementAndGet() }
    /** a ogni battito: si scrivono i conti (guardando, ogni 5 minuti), si giudicano le regole nuove e si mettono quelle rimaste da parte */
    fun beat(viewing: Boolean, now: Long) {
        if (sec.get() + seen.get() > 0 && (!viewing || sec.get() >= 300)) viewed(sec.getAndSet(0), seen.getAndSet(0), now, judge = !viewing)
        apply(viewing, now)
    }

    /** per il battito: versione in uso, e le ultime rifiutate con il motivo */
    fun tell(): String = ("$ver" + (casa?.bad?.split(',')?.filter { it.isNotEmpty() }?.takeLast(3)?.joinToString(",")?.let { if (it.isEmpty()) "" else "|$it" } ?: "")).take(60)

    /** quando le regole nuove si dicono «peggio di prima»: due avvii non riusciti (si torna indietro), o più blocchi (lo si dice al pannello) */
    object Prova {
        /** avvii di seguito non riusciti, entro il primo giorno. Uno solo non basta: basta staccare la chiavetta appena aperta l'app */
        const val STARTS = 2
        const val NEW_MS = 24 * 3600_000L
        /** per quanto si tengono d'occhio i blocchi */
        const val WATCH_MS = 7 * 24 * 3600_000L
        /** sotto mezz'ora di visione non si può dire niente */
        const val MIN_SEC = 1_800L
        const val FULL_SEC = 10 * 3_600L
        /** quanti blocchi almeno, e quanti all'ora si mettono in conto se di prima non si sa niente */
        const val MIN_STALLS = 5L
        const val USUAL = 2.0

        fun parse(s: String): LongArray { val p = s.split(','); return LongArray(4) { (p.getOrNull(it)?.toLongOrNull() ?: 0L).coerceAtLeast(0) } }
        fun text(a: LongArray): String = a.joinToString(",")
        /** [k] = secondi e blocchi con le regole in uso, secondi e blocchi con quelle di prima. Peggio = almeno [MIN_STALLS] blocchi, e all'ora più
         *  del doppio di prima e almeno due in più: una serata storta da sola non basta */
        fun worse(k: LongArray): Boolean {
            if (k[0] < MIN_SEC || k[1] < MIN_STALLS) return false
            val new = k[1] * 3600.0 / k[0]
            val old = if (k[2] >= MIN_SEC) k[3] * 3600.0 / k[2] else USUAL
            return new > old * 2 && new >= old + 2
        }
    }
}
