package com.kairos.xc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToLong

/**
 * 4.1.27 «L'app lo dice» ([Visti], [Fila]): i blocchi visti dal cliente contati per quello che sono (veri, curati dall'HLS dell'app,
 * lasciati a metà), le attese tenute da parte, le code delle righe.
 *
 * Le prime prove rifanno uno per uno i vettori del protocollo (src/test/resources/vettori-blocchi.json, copia identica di quelli dati
 * a chi fa il pannello): una TV finta ([Tv]) fa passare il tempo un secondo alla volta, con il diario vero ([Diario]) e le regole vere
 * ([Visti]); dal vettore prende che cosa fa il mondo (il TS va, si ferma, l'HLS parte…) e che cosa decide il lettore (chiede l'HLS,
 * cambia formato, lo lascia), e controlla quello che il vettore si aspetta: i numeri a ogni battito, se il blocco è tenuto, le righe.
 * Poi le regole una per una, e le righe del lettore che le chiamano. Dati finti.
 * (passo 4) I casi nuovi stanno in un secondo file, con la stessa forma (src/test/resources/vettori-blocchi-2.json): il primo non si
 * tocca, perché chi fa il pannello ne tiene una copia identica. Per rifarli la TV finta sa in più: gli appunti del canale, che restano
 * da un'apertura all'altra come sul disco ([FermoMemo]); il «no» sicuro o che può passare; la pausa del cliente.
 * (passo 5) E in un terzo (src/test/resources/vettori-blocchi-3.json): quando si sa che l'HLS oggi non ce l'ha fatta, quale «no» è
 * sicuro, e da quando i blocchi si contano subito. Nel secondo file sono cambiati i cinque vettori che quelle regole toccano.
 */
class VistiTest {
    /* ---------------- lettore minimo del file dei vettori: nessuna libreria in più per le prove ---------------- */
    private class Json(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Any? {
            ws()
            return when (val c = s[i]) {
                '{' -> { i++; val m = LinkedHashMap<String, Any?>(); ws(); if (s[i] == '}') { i++; return m }
                    while (true) { ws(); val k = text(); ws(); check(s[i] == ':'); i++; m[k] = value(); ws(); if (s[i] == ',') { i++; continue }; check(s[i] == '}'); i++; return m } }
                '[' -> { i++; val l = ArrayList<Any?>(); ws(); if (s[i] == ']') { i++; return l }
                    while (true) { l.add(value()); ws(); if (s[i] == ',') { i++; continue }; check(s[i] == ']'); i++; return l } }
                '"' -> text()
                't' -> { i += 4; true }
                'f' -> { i += 5; false }
                'n' -> { i += 4; null }
                else -> { val a = i; while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++; check(i > a) { "carattere inatteso $c a $i" }; s.substring(a, i).toDouble() }
            }
        }
        fun text(): String {
            check(s[i] == '"'); i++
            val b = StringBuilder()
            while (s[i] != '"') {
                val c = s[i++]
                if (c != '\\') { b.append(c); continue }
                when (val e = s[i++]) { 'n' -> b.append('\n'); 't' -> b.append('\t'); 'r' -> b.append('\r'); 'u' -> { b.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }; else -> b.append(e) }
            }
            i++
            return b.toString()
        }
    }
    @Suppress("UNCHECKED_CAST") private fun Any?.obj(): Map<String, Any?> = this as Map<String, Any?>
    @Suppress("UNCHECKED_CAST") private fun Any?.arr(): List<Any?> = this as List<Any?>
    private fun Any?.ms(): Long = ((this as Double) * 1000).roundToLong()
    private val file: Map<String, Any?> by lazy {
        val t = (VistiTest::class.java.getResourceAsStream("/vettori-blocchi.json") ?: java.io.File("src/test/resources/vettori-blocchi.json").inputStream()).use { String(it.readBytes(), Charsets.UTF_8) }
        Json(t).value().obj()
    }
    private val vectors: List<Map<String, Any?>> by lazy { file["vectors"].arr().map { it.obj() } }
    /** (passo 4) il secondo file dei vettori: i casi aggiunti dopo, stessa forma */
    private val file2: Map<String, Any?> by lazy {
        val t = (VistiTest::class.java.getResourceAsStream("/vettori-blocchi-2.json") ?: java.io.File("src/test/resources/vettori-blocchi-2.json").inputStream()).use { String(it.readBytes(), Charsets.UTF_8) }
        Json(t).value().obj()
    }
    private val vectors2: List<Map<String, Any?>> by lazy { file2["vectors"].arr().map { it.obj() } }
    /** (passo 5) il terzo: le regole decise dopo il sesto controllo */
    private val file3: Map<String, Any?> by lazy {
        val t = (VistiTest::class.java.getResourceAsStream("/vettori-blocchi-3.json") ?: java.io.File("src/test/resources/vettori-blocchi-3.json").inputStream()).use { String(it.readBytes(), Charsets.UTF_8) }
        Json(t).value().obj()
    }
    private val vectors3: List<Map<String, Any?>> by lazy { file3["vectors"].arr().map { it.obj() } }

    /* ---------------- la TV finta ---------------- */
    private companion object {
        const val MOVES = 1; const val FROZEN = 2; const val LOAD = 3
        const val LATE = 7_000L // FermoFmt.lateMs con la scorta di serie
        /** «Canale A FHD», «Canale A HD» e «Canale A» sono lo stesso canale: una chiave sola, come lista + «qkey» */
        fun family(ch: String): String = "pl1|" + ch.removeSuffix(" FHD").removeSuffix(" HD").removeSuffix(" SD")
    }

    /** una schermata del lettore a schermo intero: il mondo ([pic], [frames]…), quello che il lettore sa ([home], [hits], [answer]…) e le regole vere */
    private inner class Tv(val on: Boolean, val fila: Fila, var title: String, val pv: Int, val rows: ArrayList<Map<String, Any?>>, val log: ArrayList<Pair<Long, String>>,
        /** (passo 4) gli appunti sul disco, canale per canale: restano fra un'apertura e l'altra, e fra una schermata e l'altra */
        val notes: HashMap<String, String> = HashMap()) {
        val hour = ArrayList<Long>(); val v = Visti(hour, fila); val d = Diario()
        val seenAt = ArrayList<Long>(); val heldAt = ArrayList<Long>()
        var pic = LOAD; var frames = 0; var shown = false; var fmt = "ts"
        var home = true; var hits = 0; var done = 0; var left = 0; var played = false; var answer = Fermo.NONE; var note = ""; var frozen = 0; var good = 0; var wait = false
        var why = ""; var noTold = false
        /** per l'attesa di un caricamento a metà visione ([PlayerActivity.stalled]): da quando carica, da quando questa apertura va */
        var bufAt = 0L; var playAt = 0L
        /** la fila subito dopo che il cliente è andato via (prima che scelga il canale dopo) */
        val streakAt = HashMap<Long, Pair<String, Int>>()
        val pending = ArrayList<Map<String, Any?>>()
        var next = 0L; var sleepUntil = 0L
        /** (passo 4) il cliente ha messo in pausa: il lettore non conta e non decide niente, il diario chiude il blocco in corso */
        var paused = false
        private var was = intArrayOf(0, 0, 0)
        /** (passo 4) l'appunto si scrive come fa il lettore ([PlayerActivity.fermoWrite]): uno che sa di più non si cambia con uno che sa di meno */
        private fun write(n: String) { note = Fermo.keep(note, n); notes[family(title)] = note }

        fun state(): Boolean = on && Visti.state(home, home, true, hits, 0L, left, played, pv + frames, answer, note)
        /** dopo ogni cosa che può spostare un blocco: che cosa è cambiato nelle tre liste */
        private fun mark(t: Long) { val c = v.counts(t); if (c[0] > was[0]) log.add(t to "real"); if (c[1] > was[1]) log.add(t to "cured"); if (c[2] > was[2]) log.add(t to "left"); was = c }
        private fun row(t: Long, e: Diario.Ep, r: Visti.Row?) {
            rows.add(mapOf("t" to t, "title" to title, "problem" to "block", "outcome" to e.end, "action" to (r?.action ?: e.kind), "err" to (r?.err ?: e.why),
                "dur" to Math.round(e.ms / 1000.0), "tries" to e.tries.toLong(), "fmt" to fmt))
        }
        fun open(t: Long) { d.open(t); v.chosen(if (on) family(title) else ""); v.opened(); next = t + 1000; note = if (on) notes[family(title)] ?: "" else ""; paused = false }
        /** il cliente sceglie un altro canale nella stessa schermata: come [PlayerActivity.tune] */
        fun retune(t: Long, ch: String) {
            leave(t, "cambiato canale")
            title = ch; pic = LOAD; frames = 0; shown = false; fmt = "ts"; home = true; hits = 0; done = 0; left = 0; played = false; answer = Fermo.NONE; note = ""
            frozen = 0; good = 0; wait = false; why = ""; noTold = false; bufAt = 0L; playAt = 0L; pending.clear()
            open(t)
        }

        /** quello che [PlayerActivity.checkMode] e [PlayerActivity.modeFail] decidono in questo controllo: lo dice il vettore */
        private fun app(t: Long, e: Map<String, Any?>) {
            when (val a = e["app"] as String) {
                "own_switch_early", "own_switch_ladder_first_rung" -> {
                    val early = a == "own_switch_early"
                    val w = "immagine ferma da $frozen s" + Fermo.proof(frames, 0, 0, 0, -1, false, false)
                    v.trouble(t, true); d.reopened(w)
                    hits++; if (!early) done = 1
                    val own = Visti.own(on, early, hits, done, home, true, left, 0L, played)
                    home = false; why = w
                    if (own) v.ownStart(t, if (early) w else ""); v.ownWhy(why)
                    rows.add(mapOf("t" to t, "title" to title, "problem" to "freeze", "action" to "altro formato (HLS) (come MirkoTeam)", "outcome" to "applicato", "err" to w))
                    wait = true; frozen = 0
                }
                "leaves_own_hls" -> {
                    // (passo 4) il vettore può dire il guaio («kind»: un errore non fa un'attesa), il motivo e se è una prova contro l'HLS
                    val kind = e["kind"] as String? ?: "stall"; val reason = e["reason"] as String? ?: "non parte in 10 s"
                    if (Visti.leftDue(!home, why, noTold)) { noTold = true; rows.add(mapOf("t" to t, "title" to title, "problem" to kind, "action" to "riaperto lo stesso canale (come MirkoTeam)", "outcome" to "applicato", "err" to Visti.leftRow(why, reason), "new" to true)) }
                    v.ownLeft(); left++; home = true
                    write(Fermo.gone(hls = true, proven = e["proven"] == true))
                    v.trouble(t, kind != "error"); d.reopened(reason)
                    wait = true; frozen = 0
                }
                // (passo 5) l'HLS messo dopo pochi secondi non si muove ancora: a 4 secondi dal cambio «non si sa» ([FermoFmt.WRITE]), a 7
                // «oggi qui non ce l'ha fatta» ([FermoFmt.STAYS])
                "notes_own_hls_not_yet" -> write(Fermo.note(hls = true, proven = false))
                "notes_own_hls_slow" -> write(Fermo.late(hls = true))
                // l'HLS messo dalla scala è andato bene per 10 secondi: l'appunto non è più vero e si toglie ([PlayerActivity.fermoGood])
                "note_removed" -> { note = ""; notes.remove(family(title)) }
                "reopen_same_channel", "ladder_first_rung_same", "ladder_first_rung_is_not_the_other_format" -> { v.trouble(t, true); d.reopened("immagine ferma da $frozen s"); hits++; done = 1; wait = true; frozen = 0 }
                "hls_opens" -> { wait = false; pic = LOAD; fmt = "hls"; frames = 0; shown = false; bufAt = 0L; playAt = 0L }
                "row_risolto" -> noTold = false
            }
            mark(t)
        }
        fun input(t: Long, e: Map<String, Any?>) { if (t == next && (e["app"] as String).let { it != "hls_opens" }) pending.add(e) else app(t, e) }

        fun world(t: Long, e: Map<String, Any?>) {
            val w = e["world"] as String
            // un caricamento di almeno un secondo, a visione partita da almeno 4, che finisce: un'attesa in più, come sempre
            if ((w == "ts_moves" || w == "hls_moves") && pic == LOAD && bufAt > 0L && t - bufAt >= 1_000 && playAt > 0L && bufAt - playAt >= 4_000) v.waited(t)
            if (w == "ts_moves" || w == "hls_moves") { bufAt = 0L; if (playAt == 0L) playAt = t }
            if (w == "buffering") bufAt = t
            when (w) {
                "ts_moves" -> { wait = false; pic = MOVES; if (home) fmt = "ts"; frames = (e["framesShown"] as Double?)?.toInt() ?: 9_999; shown = true }
                "ts_frozen_audio_on" -> { wait = false; pic = FROZEN }
                "ts_first_frame_then_frozen_audio_on" -> { wait = false; pic = FROZEN; frames = (e["framesShown"] as Double).toInt(); shown = true }
                "ts_reopened_frozen_at_first_frames" -> { wait = false; pic = FROZEN; fmt = "ts"; frames = 30; shown = true }
                "buffering", "hls_shows_nothing", "hls_answers_busy" -> pic = LOAD
                "hls_moves" -> { wait = false; pic = MOVES; frames = 9_999; shown = true }
                // (passo 4) il «no» è sicuro se il vettore non dice il contrario («sure»: false = può passare da solo). (passo 5) Se il vettore
                // dà il codice del server («http»), che cos'è lo decidono le regole vere, e devono dire quello che dice il vettore
                "answer" -> { val a = e["is"] as String; answer = if (a.startsWith("yes")) Fermo.YES else if (a.startsWith("no")) Fermo.NO else Fermo.MAYBE
                    val http = (e["http"] as Double?)?.toInt(); var sure = e["sure"] != false
                    if (http != null) { check(Fermo.answer(http) == answer) { "codice $http: risposta ${Fermo.answer(http)}, il vettore dice $a" }
                        if (answer == Fermo.NO) { val r = Fermo.sureAt(0, 0, false, http); check(r == sure) { "codice $http: sicuro $r, il vettore dice $sure" }; sure = r } }
                    if (answer != Fermo.YES) write(Fermo.asked(answer, sure)) }
                "ticks_stop" -> sleepUntil = e["until"].ms()
            }
        }

        /** un controllo, come [PlayerActivity.tickR]: prima il lettore (secondi fermi, quello che decide), poi il diario e i blocchi */
        fun tick(t: Long) {
            // (passo 4) in pausa il lettore non va: nessun secondo fermo, nessun secondo buono, e per il diario non si sta guardando
            val frz = !wait && pic == FROZEN && !paused
            frozen = if (frz) frozen + 1 else 0
            if (!wait && pic == MOVES && !paused) { if (++good >= Modo.GOOD_SEC) { played = true; hits = 0; done = 0 } } else good = 0
            for (e in pending) app(t, e); pending.clear()
            if (on && played) v.played()
            val how = if (wait || pic == LOAD || paused) Diario.SPIN else if (frames <= 0 || !shown) Diario.BLACK else Diario.STILL
            val s = v.tick(d, t, !paused, !wait && pic == MOVES && !paused, how, on, on && frz, state(), frozen, shown, frames, false, LATE)
            s.ep?.let { row(t, it, s.row) }
            if (s.seen) { seenAt.add(t); if (v.held) heldAt.add(t) }
            mark(t)
        }
        fun runTo(t: Long, inclusive: Boolean) { while (if (inclusive) next <= t else next < t) { if (next > sleepUntil) tick(next); next += 1000 } }
        fun leave(t: Long, how: String) { val s = v.leave(d, t, how, state(), false, LATE); s.ep?.let { row(t, it, s.row) }; mark(t); streakAt[t] = fila.key to fila.n }
    }

    /** rifà un vettore: torna quello che non corrisponde (vuoto = il vettore passa) */
    private fun replay(x: Map<String, Any?>): List<String> {
        val bad = ArrayList<String>()
        val on = x["given"].obj()["x.fermo"] == "on"
        val rows = ArrayList<Map<String, Any?>>(); val log = ArrayList<Pair<Long, String>>()
        var fila = Fila(); var tv: Tv? = null; var pvFrames = 0; var preview = false
        val notes = HashMap<String, String>() // (passo 4) il disco: resta anche se il processo muore
        fun want(ok: Boolean, what: String) { if (!ok) bad.add(what) }
        val tl = x["timeline"].arr().map { it.obj() }
        val times = tl.map { it["t"].ms() }.distinct().sorted()
        for (t in times) {
            val at = tl.filter { it["t"].ms() == t }
            tv?.runTo(t, false)
            var gone: Pair<String, Int>? = null
            // 1. il mondo
            for (e in at) if ("world" in e) when (e["world"]) {
                "process_killed" -> { tv = null; fila = Fila() }
                "app_started_again", "list_preview_runs", "vlc_plays" -> {}
                else -> { if (preview && e["world"] == "ts_moves") pvFrames = (e["framesShown"] as Double?)?.toInt() ?: 0; tv?.world(t, e) }
            }
            // 2. il cliente: quello che lascia si giudica adesso; poi il canale nuovo
            for (e in at) if ("customer" in e) when (e["customer"]) {
                "choose" -> {
                    val ch = e["ch"] as String
                    val old = tv
                    if ((e["screen"] as String).startsWith("same") && old != null) { old.retune(t, ch); gone = old.streakAt[t] }
                    else tv = Tv(on, fila, ch, 0, rows, log, notes).also { it.open(t) }
                }
                "exit_to_list" -> { tv?.let { it.leave(t, "uscito"); gone = it.streakAt[t] }; tv = null }
                "list_preview" -> preview = true
                "ok_full_screen" -> { preview = false; tv = Tv(on, fila, e["ch"] as String, pvFrames, rows, log, notes).also { it.open(t); it.pic = MOVES; it.shown = true; it.frames = 0 } }
                "pause" -> tv?.paused = true
                "resume" -> tv?.paused = false
            }
            // 3. quello che decide il lettore (nel controllo di questo istante, se c'è)
            for (e in at) if ("app" in e && e["app"] in INPUTS) tv?.input(t, e)
            tv?.runTo(t, true)
            // 4. quello che il vettore si aspetta
            for (e in at) {
                val n = x["name"].toString() + " @" + t / 1000.0
                val cur = tv
                if ("hb" in e) {
                    if (cur == null) { bad.add("$n: battito senza schermata"); continue }
                    val hb = e["hb"].obj(); val c = cur.v.counts(t); val h = cur.hour.count { t - it <= 3_600_000L }
                    val got = mapOf("stallsVis" to c[0], "stallsOwn" to c[1], "stallsLeft" to c[2], "stallsH" to h)
                    for ((k, w) in hb) want(got[k] == (w as Double).toInt(), "$n: $k = ${got[k]}, atteso $w")
                    want(cur.v.held == ((e["held"] as Double).toInt() == 1), "$n: tenuto = ${cur.v.held}")
                    want(cur.seenAt.count { t - it <= 3_600_000L } == c[0] + c[1] + c[2] + (if (cur.v.held) 1 else 0), "$n: visti ≠ veri + curati + lasciati + tenuto")
                }
                if ("hbNoStats" in e) want(cur == null, "$n: l'anteprima non manda statistiche")
                if ("app" in e) when (e["app"]) {
                    "seen_and_held" -> want(cur != null && t in cur.seenAt && t in cur.heldAt, "$n: visto e tenuto")
                    "seen_not_held" -> want(cur != null && t in cur.seenAt && t !in cur.heldAt && (t to "real") in log, "$n: visto e contato subito")
                    "cured" -> want((t to "cured") in log, "$n: curato")
                    "left" -> want((t to "left") in log, "$n: lasciato a metà")
                    "real" -> want((t to "real") in log, "$n: vero")
                    "attempt_cured_no_block" -> want(cur != null && !cur.v.trying && log.none { it.first == t }, "$n: tentativo finito senza blocco")
                    "left_unseen" -> want(log.none { it.first == t }, "$n: nessun numero si muove")
                    "streak_reset" -> want(fila.n == 0, "$n: fila azzerata")
                    "attempt_still_running" -> want(cur != null && cur.v.trying, "$n: il tentativo dell'app è ancora in corso")
                    "attempt_over" -> want(cur != null && !cur.v.trying, "$n: il tentativo dell'app è finito")
                }
                (e["streak"] as? Map<*, *>)?.let { s -> val k = (s["n"] as Double).toInt(); val g = gone ?: (fila.key to fila.n); want(g.second == k && (k == 0 || g.first == family(s["key"] as String)), "$n: fila $g, attesa $s") }
                val hour = cur?.hour ?: lastHour
                (e["waitsAdded"] as? List<*>)?.forEach { w -> want(w.ms() in hour, "$n: attesa $w contata") }
                (e["waitsSetAside"] as? List<*>)?.forEach { w -> want(w.ms() !in hour, "$n: attesa $w da parte") }
                (e["waitsDropped"] as? List<*>)?.forEach { w -> want(w.ms() !in hour, "$n: attesa $w non contata") }
                (e["real"] as? Map<*, *>)?.let { r -> want(cur == null || r["seenTime"].ms() in cur.seenAt, "$n: visto a ${r["seenTime"]}") }
                (e["noteIs"] as String?)?.let { w -> want(cur != null && cur.note == w, "$n: appunto «${cur?.note}», atteso «$w»") }
            }
            lastHour = tv?.hour ?: lastHour
        }
        // le righe: quelle dei blocchi e quella nuova («HLS dell'app lasciato»), nell'ordine
        val exp = x["rows"].arr().map { it.obj() }.filter { it["problem"] == "block" || it["new"] == true }
        val got = rows.filter { it["problem"] == "block" || it["new"] == true }
        if (exp.size != got.size) bad.add("${x["name"]}: righe ${got.size}, attese ${exp.size}: " + got.map { "${it["t"]} ${it["outcome"]} ${it["err"]}" })
        else for ((i, w) in exp.withIndex()) {
            val g = got[i]; val n = "${x["name"]} riga ${i + 1}"
            for (k in listOf("title", "problem", "action", "outcome", "fmt", "err")) if (k in w) want(g[k] == w[k], "$n: $k = «${g[k]}», atteso «${w[k]}»")
            (w["errStartsWith"] as String?)?.let { want((g["err"] as String).startsWith(it), "$n: motivo «${g["err"]}»") }
            if ("tries" in w) want(g["tries"] == (w["tries"] as Double).toLong(), "$n: riaperture ${g["tries"]}, attese ${w["tries"]}")
            if ("dur" in w) want(Math.abs((g["dur"] as Long) - (w["dur"] as Double).toLong()) <= 1, "$n: durata ${g["dur"]}, attesa ${w["dur"]}")
            want(Math.abs((g["t"] as Long) - w["t"].ms()) <= 1_000, "$n: scritta a ${g["t"]}, attesa a ${w["t"]}")
            val err = g["err"] as String
            when (w["tag"]) {
                "ok" -> want(err.endsWith(" · " + Visti.TAIL_OK) && TAIL.matches(err), "$n: coda «ripartita»: $err")
                "via" -> want(err.endsWith(" · " + Visti.TAIL_GONE) && TAIL.matches(err), "$n: coda «cliente andato via»: $err")
                "" -> want("HLS dell'app" !in err, "$n: nessuna coda: $err")
            }
        }
        return bad
    }
    private var lastHour: List<Long> = emptyList()
    private val INPUTS = setOf("own_switch_early", "own_switch_ladder_first_rung", "leaves_own_hls", "reopen_same_channel", "ladder_first_rung_same", "ladder_first_rung_is_not_the_other_format", "hls_opens", "row_risolto",
        "notes_own_hls_not_yet", "notes_own_hls_slow", "note_removed")
    private val TAIL = Regex(file["constants"].obj()["tailRegex"] as String)

    @Test fun iVettoriDelProtocolloCiSonoTutti() {
        assertEquals("vettori", 25, vectors.size)
        val c = file["constants"].obj()
        assertEquals(Diario.MIN_MS, c["MIN_MS"].msRaw()); assertEquals(Visti.HOLD_MAX_MS, c["HOLD_MAX_MS"].msRaw()); assertEquals(Fila.N.toLong(), c["STREAK_N"].msRaw())
        assertEquals(Fila.GAP_MS, c["STREAK_GAP_MS"].msRaw()); assertEquals(Visti.WINDOW_MS, c["WINDOW_MS"].msRaw()); assertEquals(Fermo.START_FRAMES.toLong(), c["START_FRAMES"].msRaw())
        assertEquals(Modo.GOOD_SEC.toLong(), c["GOOD_SEC"].msRaw()); assertEquals(Visti.TAIL_OK, c["tailCured"]); assertEquals(Visti.TAIL_GONE, c["tailLeft"]); assertEquals(Visti.LEFT, c["ownHlsLeft"])
        assertEquals(FermoFmt.lateMs(2_500), c["OWN_LEFT_MS"].msRaw()); assertEquals(Diario.GAP_MS, c["GAP_MS"].msRaw())
    }
    private fun Any?.msRaw(): Long = (this as Double).toLong()

    /** ogni vettore che riguarda il lettore a schermo intero, rifatto dall'inizio alla fine. «vlc_engine» riguarda VlcActivity, che non si tocca: [vlcNonSiTocca] */
    @Test fun iVettoriDelProtocolloPassanoTutti() {
        val bad = ArrayList<String>(); var ok = 0
        for (x in vectors) { if (x["name"] == "vlc_engine") continue; val b = replay(x); if (b.isEmpty()) ok++ else bad.addAll(b) }
        assertTrue("vettori che non passano:\n" + bad.joinToString("\n"), bad.isEmpty())
        assertEquals("vettori rifatti con la TV finta", 24, ok)
    }

    /** VlcActivity non cambia: «stallsVis» come sempre, i due numeri nuovi non ci sono (vettore «vlc_engine»); e l'anteprima non manda statistiche */
    @Test fun vlcNonSiTocca() {
        val x = vectors.first { it["name"] == "vlc_engine" }
        val absent = x["timeline"].arr().map { it.obj() }.first { "absentKeys" in it }["absentKeys"].arr()
        val vlc = java.io.File("src/main/java/com/kairos/xc/VlcActivity.kt").readText()
        for (k in absent) if (k != "stallsH") assertFalse("VlcActivity non manda $k", vlc.contains("\"$k\""))
        assertTrue(vlc.contains("\"stallsVis\"")); assertFalse(vlc.contains("Visti"))
        assertFalse("l'anteprima non manda statistiche", java.io.File("src/main/java/com/kairos/xc/LiveActivity.kt").readText().contains("Pulse.stats"))
    }

    /* ---------------- le regole, una per una ---------------- */
    private var t = 1_000_000L
    private val hour = ArrayList<Long>()
    private val fila = Fila()
    private val v = Visti(hour, fila)
    private val d = Diario()
    private val rows = ArrayList<Visti.Row?>()
    private val eps = ArrayList<Diario.Ep>()
    /** [n] controlli: [moving] = il video va; [frozen] = secondo fermo contato dal lettore; [state] = il cambio sarebbe il primo rimedio */
    private fun go(n: Int, moving: Boolean, frozen: Boolean = false, state: Boolean = false, hold: Boolean = true, on: Boolean = true, panel: Boolean = false, open: Boolean = true) {
        repeat(n) { t += 1_000; val s = v.tick(d, t, on, moving, if (frozen) Diario.STILL else Diario.SPIN, hold, frozen, state, if (frozen) 3 else 0, true, 30, panel, 7_000L); s.ep?.let { eps.add(it); rows.add(s.row) } }
    }
    /** canale scelto, due secondi buoni, poi l'immagine si ferma ai primi fotogrammi e il blocco viene visto: tenuto perché il cambio è la prossima cosa */
    private fun heldByState(k: String = "pl|a") { d.open(t); v.chosen(k); v.opened(); go(2, true); go(4, false, frozen = true, state = true); assertTrue(v.held) }
    /** lo stesso, e il lettore passa all'HLS (dopo 4 secondi fermi) nel controllo in cui il blocco viene visto */
    private fun heldBySwitch(k: String = "pl|a") {
        d.open(t); v.chosen(k); v.opened(); go(2, true); go(3, false, frozen = true, state = true)
        v.trouble(t + 1_000, true); v.ownStart(t + 1_000, "immagine ferma da 4 s · fotogrammi 30, coda 0"); d.reopened("x")
        go(1, false, frozen = true, state = false); assertTrue(v.held); assertTrue(v.trying)
    }
    private fun leave(how: String, state: Boolean = false, panel: Boolean = false): Visti.Row? { val s = v.leave(d, t, how, state, panel, 7_000L); s.ep?.let { eps.add(it) }; return s.row }
    private fun counts() = v.counts(t).toList()

    @Test fun ilBloccoSiTieneSoloSeIlCambioEInCorsoOLaProssimaCosa() {
        // (b) secondo fermo e stato giusto: tenuto, e in nessun numero
        heldByState(); assertEquals(listOf(0, 0, 0), counts())
    }
    @Test fun senzaSecondoFermoOSenzaStatoSiContaSubito() {
        // rotellina ai primi fotogrammi: lo stato dice «cambio», ma il lettore sta caricando: non segue nessun cambio
        d.open(t); v.chosen("k"); v.opened(); go(2, true); go(4, false, frozen = false, state = true)
        assertFalse(v.held); assertEquals(listOf(1, 0, 0), counts())
    }
    @Test fun secondoFermoMaIlPrimoRimedioNonEIlCambio() {
        d.open(t); v.chosen("k"); v.opened(); go(2, true); go(4, false, frozen = true, state = false)
        assertFalse(v.held); assertEquals(listOf(1, 0, 0), counts())
    }
    @Test fun conLaVoceSpentaNonSiTieneMaiNiente() {
        d.open(t); v.chosen(""); v.opened(); go(2, true); go(4, false, frozen = true, state = true, hold = false)
        assertFalse(v.held); assertEquals(listOf(1, 0, 0), counts())
        v.trouble(t, true); assertEquals(listOf(t), hour) // l'attesa si conta subito, come nella 4.1.24
    }
    @Test fun colTentativoInCorsoSiTieneAncheSenzaStato() { heldBySwitch(); assertEquals(listOf(0, 0, 0), counts()) }

    @Test fun curatoDallHlsDellApp() {
        heldBySwitch(); go(3, false); go(2, true)
        assertFalse(v.held); assertFalse(v.trying); assertEquals(listOf(0, 1, 0), counts())
        assertEquals("ripartito", eps[0].end)
        assertEquals("immagine ferma da 4 s · fotogrammi 30 · HLS dell'app: ripartita", rows[0]!!.err); assertEquals(Diario.STILL, rows[0]!!.action)
        assertTrue("l'attesa del cambio non conta", hour.isEmpty())
    }
    @Test fun lHlsLasciatoRendeIlBloccoVero() {
        heldBySwitch(); val seenAt = t; go(9, false)
        v.ownLeft(); v.trouble(t, true)
        assertFalse(v.held); assertFalse(v.trying); assertEquals(listOf(1, 0, 0), counts())
        assertEquals("le due attese contano, con il loro momento", listOf(seenAt, t), hour)
        // da qui è un blocco come gli altri: se poi riparte la riga è quella di sempre, e non diventa «curato»
        go(2, true); assertNull(rows[0]); assertEquals(listOf(1, 0, 0), counts())
    }
    @Test fun seIlCambioNonEPiuLaProssimaCosaIlBloccoEVero() {
        heldByState(); go(1, false, frozen = false, state = true) // il lettore si è messo a caricare
        assertFalse(v.held); assertEquals(listOf(1, 0, 0), counts())
    }
    @Test fun seIlServerDiceDiNoIlBloccoEVero() {
        heldByState(); go(1, false, frozen = true, state = false) // risposta «no»: lo stato cade
        assertFalse(v.held); assertEquals(listOf(1, 0, 0), counts())
    }
    @Test fun ripartitoDaSoloEVero() {
        heldByState(); go(2, true)
        assertEquals(listOf(1, 0, 0), counts()); assertNull("riga di sempre", rows[0]); assertEquals("ripartito", eps[0].end)
    }
    @Test fun dopoTrentaSecondiEVero() {
        heldBySwitch(); val seenAt = t; go(29, false); assertTrue(v.held); go(1, false)
        assertFalse(v.held); assertFalse("il tentativo è finito", v.trying); assertEquals(listOf(1, 0, 0), counts()); assertEquals(listOf(seenAt), hour)
        // e resta vero anche se poi l'HLS riparte
        go(2, true); assertEquals(listOf(1, 0, 0), counts()); assertNull(rows[0])
    }
    @Test fun seIlDiarioPerdeIlBloccoEVero() {
        heldBySwitch(); t += 9_000; go(1, false) // la TV dormiva: il diario riparte senza blocco
        assertTrue(eps.isEmpty()); assertFalse(v.held); assertEquals(listOf(1, 0, 0), counts()); assertEquals(1, hour.size)
    }
    @Test fun seIlClienteEsceEIlDiarioNonHaPiuIlBloccoEVero() {
        heldBySwitch(); t += 9_000; assertNull(leave("uscito"))
        assertFalse(v.held); assertEquals(listOf(1, 0, 0), counts())
    }
    @Test fun altraVersioneONuovaAperturaRendonoVero() {
        heldBySwitch(); v.variant(); assertEquals(listOf(1, 0, 0), counts()); assertEquals(1, hour.size)
        val w = Visti(ArrayList(), Fila()); val e = Diario(); e.open(t); w.opened()
        repeat(2) { t += 1_000; w.tick(e, t, true, true, Diario.SPIN, true, false, false, 0, true, 30, false, 7_000L) }
        repeat(4) { t += 1_000; w.tick(e, t, true, false, Diario.STILL, true, true, true, 3, true, 30, false, 7_000L) }
        assertTrue(w.held); w.opened(); assertFalse(w.held); assertEquals(1, w.counts(t)[0])
    }
    @Test fun nonDisponibileEVlcSonoVeri() {
        heldBySwitch(); assertNull(leave("non disponibile")); assertEquals(listOf(1, 0, 0), counts())
        val f = Fila(); val w = Visti(ArrayList(), f); val e = Diario(); e.open(t); w.opened()
        repeat(2) { t += 1_000; w.tick(e, t, true, true, Diario.SPIN, true, false, false, 0, true, 30, false, 7_000L) }
        repeat(4) { t += 1_000; w.tick(e, t, true, false, Diario.STILL, true, true, true, 3, true, 30, false, 7_000L) }
        assertNull(w.leave(e, t, "passato a VLC", true, false, 7_000L).row); assertEquals(1, w.counts(t)[0])
    }

    @Test fun chiVaViaPrestoLasciaAMeta() {
        heldBySwitch(); go(3, false); t += 500
        val r = leave("cambiato canale")!!
        assertEquals(listOf(0, 0, 1), counts()); assertEquals("immagine ferma da 4 s · fotogrammi 30 · HLS dell'app: cliente andato via", r.err)
        assertTrue("l'attesa non conta", hour.isEmpty()); assertFalse(v.trying); assertEquals(1, fila.n)
    }
    @Test fun dopoSetteSecondiDiHlsSenzaImmagineEVero() {
        // 6,999 secondi dal cambio: ancora «a metà»
        heldBySwitch(); val a = t; go(6, false); t = a + 6_999
        assertTrue(leave("cambiato canale") != null); assertEquals(listOf(0, 0, 1), counts()); assertTrue(hour.isEmpty())
        // 7 secondi: l'HLS dell'app ha avuto il suo tempo e non ha mostrato niente. Vero, con l'attesa, e la fila si azzera
        heldBySwitch(); val b = t; go(6, false); t = b + 7_000
        assertNull(leave("cambiato canale")); assertEquals(listOf(1, 0, 1), counts()); assertEquals(listOf(b), hour); assertEquals(0, fila.n)
    }
    @Test fun chiVaViaPrimaDelCambioLasciaAMetaSoloSeIlCambioEraLaProssimaCosa() {
        heldByState(); val r = leave("uscito", state = true)!!
        assertEquals("immagine ferma da 3 s · fotogrammi 30 · HLS dell'app: cliente andato via", r.err); assertEquals(listOf(0, 0, 1), counts())
        // lo stato si guarda anche nell'istante in cui va via: una risposta «no» arrivata dopo l'ultimo controllo conta
        heldByState(); assertNull(leave("uscito", state = false)); assertEquals(listOf(1, 0, 1), counts())
    }
    @Test fun laPausaEComeAndareVia() {
        heldBySwitch(); go(1, false, on = false)
        assertEquals("fermato dal cliente", eps[0].end); assertEquals(listOf(0, 0, 1), counts()); assertTrue(rows[0]!!.err.endsWith(Visti.TAIL_GONE))
        // e come per chi va via, prima del cambio: tenuto perché il cambio era la prossima cosa, in pausa è lasciato a metà
        heldByState(); go(1, false, on = false, state = true); assertEquals(listOf(0, 0, 2), counts()); assertTrue(rows[1]!!.err.endsWith(Visti.TAIL_GONE))
    }
    @Test fun laTerzaVoltaDiFilaEVero() {
        repeat(2) { heldBySwitch(); go(2, false); assertTrue(leave("cambiato canale") != null) }
        assertEquals(listOf(0, 0, 2), counts()); assertEquals(2, fila.n)
        heldBySwitch(); go(2, false); val at = t - 2_000
        assertNull("riga di sempre", leave("cambiato canale")); assertEquals(listOf(1, 0, 2), counts()); assertEquals(3, fila.n); assertEquals(listOf(at), hour)
        // la fila resta: anche la quarta
        heldBySwitch(); go(2, false); assertNull(leave("uscito")); assertEquals(listOf(2, 0, 2), counts())
    }
    @Test fun unAltroCanaleInMezzoAzzeraLaFila() {
        repeat(2) { heldBySwitch("pl|a"); go(2, false); leave("cambiato canale") }
        heldBySwitch("pl|b"); go(2, false); assertTrue(leave("cambiato canale") != null); assertEquals(1, fila.n)
        heldBySwitch("pl|a"); go(2, false); assertTrue(leave("cambiato canale") != null); assertEquals(listOf(0, 0, 4), counts())
    }
    @Test fun fermataDalPannelloNonContaPerLaFila() {
        repeat(2) { heldBySwitch(); go(2, false); leave("cambiato canale") }
        heldBySwitch(); go(2, false); assertTrue(leave("uscito", panel = true) != null); assertEquals(2, fila.n); assertEquals(listOf(0, 0, 3), counts())
    }
    @Test fun laFila() {
        val f = Fila()
        assertFalse(f.leave("a", 1_000)); assertFalse(f.leave("a", 2_000)); assertTrue(f.leave("a", 3_000)); assertTrue(f.leave("a", 4_000))
        f.clear("b"); assertEquals(4, f.n); f.clear("a"); assertEquals(0, f.n)
        assertFalse(f.leave("a", 5_000)); assertFalse(f.leave("a", 6_000)); f.chosen("a"); assertEquals(2, f.n); f.chosen("b"); assertEquals(0, f.n)
        assertFalse(f.leave("a", 10_000)); assertFalse(f.leave("a", 10_000 + Fila.GAP_MS)); assertEquals(2, f.n)
        assertFalse("dieci minuti passati: da capo", f.leave("a", 10_000 + 2 * Fila.GAP_MS + 1)); assertEquals(1, f.n)
        assertFalse("senza chiave non si conta", f.leave("", 1)); assertFalse(f.leave("", 2)); assertFalse(f.leave("", 3))
        assertEquals("pl1|sport", Fila.key("pl1", "sport", "k9")); assertEquals("k9", Fila.key("pl1", "", "k9"))
    }
    @Test fun curatoOVeroAzzeranoLaFila() {
        repeat(2) { heldBySwitch(); go(2, false); leave("cambiato canale") }
        heldBySwitch(); go(2, false); go(2, true); assertEquals(0, fila.n)
        repeat(2) { heldBySwitch(); go(2, false); leave("cambiato canale") }
        heldBySwitch(); v.ownLeft(); assertEquals(0, fila.n)
        repeat(2) { heldBySwitch(); go(2, false); leave("cambiato canale") }
        v.played(); assertEquals(0, fila.n)
    }

    @Test fun leAtteseDaParte() {
        // un'attesa di prima del cambio resta contata; quella del guaio che fa partire il cambio passa da parte, e le successive anche
        d.open(t); v.chosen("k"); v.opened(); v.trouble(t, true); val before = t
        go(2, true); go(3, false, frozen = true, state = true)
        v.trouble(t + 1_000, true); assertEquals(listOf(before, t + 1_000), hour)
        v.ownStart(t + 1_000, "immagine ferma da 4 s"); assertEquals(listOf(before), hour)
        go(1, false, frozen = true); v.waited(t); v.trouble(t, true); assertEquals(listOf(before), hour)
        // un errore non è un'attesa, e non sposta niente
        v.trouble(t, false); assertEquals(listOf(before), hour)
        go(2, true); assertEquals("curato: non contano mai", listOf(before), hour)
        v.waited(t); assertEquals("finito il tentativo si conta di nuovo subito", listOf(before, t), hour)
    }
    @Test fun ilGuaioDiPrimaNonSiSpostaSeIlCambioParteDaUnErrore() {
        d.open(t); v.chosen("k"); v.opened(); v.trouble(t, true); val before = t
        v.trouble(t + 5_000, false); v.ownStart(t + 5_000, "immagine ferma da 3 s · poi: x")
        assertEquals(listOf(before), hour)
    }
    @Test fun tentativoSenzaBloccoCuratoOLasciato() {
        // un fotogramma e poi ferma: il diario non era «partito», non c'è blocco. Il cambio cura: l'attesa non conta
        d.open(t); v.chosen("k"); v.opened(); go(4, false, frozen = true, state = true)
        v.trouble(t, true); v.ownStart(t, "immagine ferma da 4 s"); assertTrue(hour.isEmpty())
        go(3, false); go(2, true); assertFalse(v.trying); assertTrue(hour.isEmpty()); assertEquals(listOf(0, 0, 0), counts())
        // lo stesso, ma l'app lascia l'HLS: l'attesa conta, come nella 4.1.24
        d.open(t); v.opened(); go(4, false, frozen = true, state = true)
        v.trouble(t, true); v.ownStart(t, "immagine ferma da 4 s"); val at = t; go(9, false); v.ownLeft(); assertEquals(listOf(at), hour)
        // e se il cliente va via senza blocco visto: non conta. La riga «avvio» del diario resta quella di sempre
        d.open(t); v.opened(); go(4, false, frozen = true, state = true)
        v.trouble(t, true); v.ownStart(t, "immagine ferma da 4 s"); go(5, false)
        assertNull(leave("cambiato canale")); assertEquals(Diario.START, eps.last().kind); assertEquals(listOf(at), hour); assertFalse(v.trying)
    }
    @Test fun lasciatoPrimaDiEssereVisto() {
        // 3,3 secondi: il diario scrive la riga, nessun numero si muove, la fila non si tocca
        d.open(t); v.chosen("k"); v.opened(); go(2, true); go(3, false, frozen = true, state = true); t += 800
        val r = leave("cambiato canale", state = true)!!
        assertEquals("immagine ferma da 3 s · fotogrammi 30 · HLS dell'app: cliente andato via", r.err); assertEquals(listOf(0, 0, 0), counts()); assertEquals(0, fila.n)
        // senza lo stato giusto, o se l'ultimo controllo non era un secondo fermo: riga di sempre
        d.open(t); v.opened(); go(2, true); go(3, false, frozen = true, state = true); t += 800; assertNull(leave("cambiato canale", state = false))
        d.open(t); v.opened(); go(2, true); go(3, false, frozen = false, state = true); t += 800; assertNull(leave("cambiato canale", state = true))
    }
    @Test fun videoNeroPrimaDelCambio() {
        d.open(t); v.chosen("k"); v.opened(); go(2, true)
        repeat(4) { t += 1_000; v.tick(d, t, true, false, Diario.BLACK, true, true, true, it + 1, false, 0, false, 7_000L) }
        val r = leave("uscito", state = true)!!
        assertEquals("video nero da 4 s · fotogrammi 0 · HLS dell'app: cliente andato via", r.err); assertEquals(Diario.BLACK, r.action)
    }
    @Test fun laCodaRispettaSempreLaForma() {
        val re = Regex("^(immagine ferma|video nero) da \\d{1,2} s · fotogrammi \\d{1,3} · HLS dell'app: (ripartita|cliente andato via)$")
        for (why in listOf("immagine ferma da 10 s · fotogrammi 30, coda 2", "video nero da 10 s · fotogrammi 0", "immagine ferma da 3 s · poi: errore", "", "fermo da 12 s (la terza volta)", "immagine ferma: a scatti da 30 s")) {
            val x = Visti(ArrayList(), Fila()); val e = Diario(); e.open(t); x.opened()
            repeat(2) { t += 1_000; x.tick(e, t, true, true, Diario.SPIN, true, false, false, 0, true, 5_000, false, 7_000L) }
            repeat(3) { t += 1_000; x.tick(e, t, true, false, Diario.STILL, true, true, true, 250, true, 5_000, false, 7_000L) }
            x.ownStart(t, why); t += 1_000; x.tick(e, t, true, false, Diario.STILL, true, true, false, 0, true, 5_000, false, 7_000L)
            val r = x.leave(e, t + 500, "uscito", false, false, 7_000L).row!!
            assertTrue(r.err, re.matches(r.err)); assertTrue(r.err.length <= 80)
        }
    }
    @Test fun laRigaHlsDellAppLasciato() {
        assertEquals("immagine ferma da 4 s · poi: HLS dell'app lasciato: non parte in 10 s", Visti.leftRow("immagine ferma da 4 s · fotogrammi 30, coda 0", "non parte in 10 s"))
        assertEquals(Fermo.WHY_MAX, Visti.leftRow("video nero da 10 s · fotogrammi 0", "x".repeat(300)).length)
        assertTrue(Visti.leftDue(true, "immagine ferma da 10 s", false))
        assertFalse("già detto, e l'HLS non è più risultato risolto", Visti.leftDue(true, "immagine ferma da 10 s", true))
        assertFalse("HLS messo perché il canale non partiva", Visti.leftDue(true, "", false))
        assertFalse("si lascia un TS usato come altro formato", Visti.leftDue(false, "immagine ferma da 10 s", false))
    }
    @Test fun loStatoCheDiceIlCambioELaProssimaCosa() {
        fun s(home: Boolean = true, ts: Boolean = true, other: Boolean = true, hits: Int = 0, rest: Long = 0L, left: Int = 0, played: Boolean = false, frames: Int = 30, answer: Int = Fermo.NONE, note: String = "") =
            Visti.state(home, ts, other, hits, rest, left, played, frames, answer, note)
        assertTrue(s()); assertTrue(s(answer = Fermo.YES)); assertTrue(s(answer = Fermo.MAYBE, note = "busy-hls")); assertTrue(s(answer = Fermo.ASKING)); assertTrue(s(frames = 50)); assertTrue(s(frames = 0))
        assertFalse(s(home = false)); assertFalse(s(ts = false)); assertFalse(s(other = false)); assertFalse(s(hits = 1)); assertFalse(s(rest = 5L)); assertFalse(s(left = 1))
        assertFalse(s(played = true)); assertFalse(s(frames = 51)); assertFalse(s(answer = Fermo.NO)); assertFalse(s(note = "no-hls"))
        // lo stato dice sì solo dove la scala metterebbe davvero l'altro formato per primo
        assertEquals(Fermo.FMT, Fermo.steps(atStart = true, ts = true, soft = true, altFmt = true, vlc = false, fmtLast = Fermo.fmtLast(false, false, true), fmtSecond = Fermo.fmtSecond(false, false, true))[0])
        assertTrue(Fermo.steps(true, true, true, true, false, fmtLast = Fermo.fmtLast(true, false, false), fmtSecond = false)[0] != Fermo.FMT)
        assertTrue(Fermo.steps(true, true, true, true, false, fmtLast = false, fmtSecond = Fermo.fmtSecond(false, true, true))[0] != Fermo.FMT)
        assertTrue(Fermo.steps(false, true, true, true, false)[0] != Fermo.FMT)
    }
    @Test fun qualeCambioEIlTentativoDellApp() {
        fun o(on: Boolean = true, early: Boolean = false, hits: Int = 1, done: Int = 1, fromTs: Boolean = true, toHls: Boolean = true, left: Int = 0, rest: Long = 0L, played: Boolean = false) =
            Visti.own(on, early, hits, done, fromTs, toHls, left, rest, played)
        assertTrue("primo gradino della scala", o()); assertTrue("dopo pochi secondi", o(early = true, done = 0))
        assertFalse(o(on = false)); assertFalse("gradino successivo", o(hits = 2, done = 2)); assertFalse(o(hits = 1, done = 2)); assertFalse("il canale non partiva", o(hits = 0, done = 0))
        assertFalse(o(fromTs = false)); assertFalse(o(toHls = false)); assertFalse(o(left = 1)); assertFalse(o(rest = 9L)); assertFalse(o(played = true)); assertFalse(o(early = true, left = 1))
    }
    @Test fun dopoUnOraEsconoDalConto() {
        heldBySwitch(); val seenAt = t; go(3, false); go(2, true)
        t = seenAt + 3_600_000L; assertEquals("conta il momento in cui è stato visto", listOf(0, 1, 0), counts())
        t += 1; assertEquals(listOf(0, 0, 0), counts())
    }
    @Test fun unBloccoGiaContatoNonCambiaListaSeIlCambioArrivaDopo() {
        // visto senza stato (per esempio anteprima con più di 50 fotogrammi), poi la scala mette l'HLS e cura: resta vero, riga di sempre
        d.open(t); v.chosen("k"); v.opened(); go(2, true); go(4, false, frozen = true, state = false); assertEquals(listOf(1, 0, 0), counts())
        v.trouble(t, true); v.ownStart(t, "immagine ferma da 10 s"); go(3, false); go(2, true)
        assertEquals(listOf(1, 0, 0), counts()); assertNull(rows[0]); assertFalse(v.trying)
    }

    /* ---------------- passo 3: i punti lasciati dal quarto controllo e dal banco ---------------- */
    /** blocco visto e contato fra i veri (lo stato non c'era), poi l'app cambia versione dello stesso canale: il diario continua, [Visti.opened]
     *  riparte, e la versione nuova si ferma ai primi fotogrammi (adesso lo stato c'è) */
    private fun realThenVariant() {
        val n = counts()[0]
        d.open(t); v.chosen("pl|a"); v.opened(); go(2, true); go(5, false, frozen = true, state = false); assertEquals("visto e contato subito", n + 1, counts()[0])
        d.reopened(""); v.variant(); v.opened(); assertTrue("per il diario è lo stesso blocco, già visto", d.seen)
    }
    @Test fun unBloccoGiaVeroNonPrendeLaCodaDopoUnAltraVersione() {
        // il cliente cambia canale mentre la versione nuova è ferma: è lo stesso blocco, già vero. Riga di sempre, nessun numero si muove
        realThenVariant(); go(3, false, frozen = true, state = true); t += 500
        assertNull("niente coda su un blocco già contato fra i veri", leave("cambiato canale", state = true))
        assertEquals("cambiato canale", eps[0].end); assertEquals(8_000L, eps[0].ms); assertEquals(listOf(1, 0, 0), counts()); assertEquals(0, fila.n)
        // anche in pausa, e anche se a chiuderlo è un controllo
        realThenVariant(); go(3, false, frozen = true, state = true); go(1, false, frozen = true, state = true, on = false)
        assertEquals("fermato dal cliente", eps[1].end); assertNull(rows[0]); assertEquals(listOf(2, 0, 0), counts()); assertFalse(d.seen)
    }
    @Test fun leAtteseDelCambioFattoDopoUnAltraVersioneContano() {
        // lo stesso, ma sulla versione nuova l'app passa all'HLS e il cliente va via 3 secondi dopo: il blocco era vero, le attese contano
        realThenVariant(); go(4, false, frozen = true, state = true)
        v.trouble(t, true); v.ownStart(t, "immagine ferma da 4 s · fotogrammi 1, coda 0"); val at = t; assertTrue(hour.isEmpty()); go(3, false)
        assertNull("niente coda", leave("cambiato canale")); assertEquals(listOf(at), hour); assertEquals(listOf(1, 0, 0), counts()); assertFalse(v.trying)
        // se invece l'HLS cura, le attese non contano e la riga resta quella di sempre: il blocco era già vero
        realThenVariant(); go(4, false, frozen = true, state = true)
        v.trouble(t, true); v.ownStart(t, "immagine ferma da 4 s · fotogrammi 1, coda 0"); go(3, false); go(2, true)
        assertNull(rows[0]); assertEquals("ripartito", eps[1].end); assertEquals(listOf(at), hour); assertEquals(listOf(2, 0, 0), counts())
    }
    @Test fun bloccoGiaVeroEClienteViaLeAtteseContano() {
        // senza cambio di versione: blocco visto senza stato (vero), poi la scala mette l'HLS per primo e il cliente va via. Attese contate
        d.open(t); v.chosen("k"); v.opened(); go(2, true); go(4, false, frozen = true, state = false); assertEquals(listOf(1, 0, 0), counts())
        v.trouble(t, true); v.ownStart(t, "immagine ferma da 10 s"); val at = t; assertTrue(hour.isEmpty()); go(3, false)
        assertNull(leave("uscito")); assertEquals(listOf(at), hour); assertEquals(listOf(1, 0, 0), counts())
    }
    @Test fun dopoIlSonnoDellaTvIlBloccoNuovoNonEGiaVisto() {
        // blocco visto, poi i controlli si fermano per più di 5 secondi: il diario riparte da capo e non dà nessun blocco. Quello dopo,
        // lasciato a 3,3 secondi mentre il cambio era la prossima cosa, ha la sua coda: non è «già visto»
        d.open(t); v.chosen("k"); v.opened(); go(2, true); go(4, false, frozen = true, state = false); assertEquals(listOf(1, 0, 0), counts())
        t += 9_000; go(2, true); assertTrue(eps.isEmpty()); assertFalse(d.seen)
        go(3, false, frozen = true, state = true); t += 800
        val r = leave("cambiato canale", state = true)!!
        assertTrue(r.err.endsWith(Visti.TAIL_GONE)); assertEquals(3_300L, eps[0].ms); assertEquals(listOf(1, 0, 0), counts())
    }
    @Test fun ilDiarioDiceSeIlBloccoInCorsoEStatoVisto() {
        val x = Diario(); var n = 1_000_000L; x.open(n); assertFalse(x.seen)
        repeat(2) { n += 1_000; x.tick(n, true, true, Diario.SPIN) }
        repeat(3) { n += 1_000; x.tick(n, true, false, Diario.STILL); assertFalse("sotto i 3 secondi non è visto", x.justSeen(n)); assertFalse(x.seen) }
        n += 1_000; x.tick(n, true, false, Diario.STILL); assertTrue(x.justSeen(n)); assertTrue(x.seen)
        x.reopened(""); assertTrue("un'altra versione, o una riapertura, non lo cambia", x.seen)
        n += 1_000; x.tick(n, true, true, Diario.SPIN); assertTrue("un secondo buono non lo chiude", x.seen)
        n += 1_000; assertTrue(x.tick(n, true, true, Diario.SPIN) != null); assertFalse("chiuso: non c'è più", x.seen)
        // un canale che non è ancora partito non ha blocchi visti
        val y = Diario(); y.open(n); repeat(9) { n += 1_000; y.tick(n, true, false, Diario.SPIN); assertFalse(y.justSeen(n)) }; assertFalse(y.seen)
    }

    @Test fun conXFermoSpentaIDueNumeriNonPartono() {
        assertFalse("x.fermo spenta, senza profilo, film: il battito della 4.1.24", Visti.wire(on = false, own = 0, left = 0))
        assertTrue("accesa: ci sono, anche a zero", Visti.wire(true, 0, 0))
        assertTrue("spenta dal pannello a schermata aperta: restano finché non tornano a zero", Visti.wire(false, 1, 0)); assertTrue(Visti.wire(false, 0, 1))
        // con la voce spenta le regole non mettono mai niente nei due numeri: curato e lasciato restano veri
        d.open(t); v.chosen(""); v.opened(); go(2, true); go(4, false, frozen = true, state = false, hold = false)
        v.trouble(t, true); go(3, false, hold = false); go(2, true, hold = false)
        assertEquals(listOf(1, 0, 0), counts()); assertNull(rows[0]); assertFalse(counts().let { Visti.wire(false, it[1], it[2]) })
    }

    @Test fun ilNoAllaDomandaValeAncheAlleApertureDopo() {
        // la domanda «c'è l'HLS?»: il «no» lascia un appunto suo, «non si sa» quello di sempre
        assertEquals("deny-hls", Fermo.asked(Fermo.NO, sure = true)); assertEquals("busy-hls", Fermo.asked(Fermo.MAYBE, sure = true)); assertEquals(Fermo.DENIED, Fermo.asked(Fermo.NO, true))
        // per il lettore è lo stesso appunto: un giorno, niente domanda e niente cambio dopo pochi secondi, e nella scala l'HLS resta primo
        assertEquals(FermoMemo.BUSY_MS, FermoMemo.life(Fermo.DENIED)); assertTrue(FermoMemo.calm(Fermo.DENIED, hls = true)); assertFalse(FermoMemo.useless(Fermo.DENIED, true))
        assertFalse("il pannello ha cambiato formato: l'altro adesso è il TS", FermoMemo.calm(Fermo.DENIED, false)); assertFalse(FermoMemo.denied(Fermo.DENIED, false))
        assertTrue(FermoMemo.denied(Fermo.DENIED, true)); assertFalse(FermoMemo.denied("busy-hls", true)); assertFalse(FermoMemo.denied("no-hls", true)); assertFalse(FermoMemo.denied("", true))
        val useless = FermoMemo.useless(Fermo.DENIED, true)
        assertEquals(Fermo.FMT, Fermo.steps(atStart = true, ts = true, soft = true, altFmt = true, vlc = false, fmtLast = Fermo.fmtLast(false, useless, false), fmtSecond = Fermo.fmtSecond(false, useless, true))[0])
        val m = FermoMemo.write(emptyMap(), "k", Fermo.DENIED, 1_000L)
        assertEquals(Fermo.DENIED, FermoMemo.noted(m, "k", 1_000L + FermoMemo.BUSY_MS - 1)); assertEquals("dopo un giorno si richiede", "", FermoMemo.noted(m, "k", 1_000L + FermoMemo.BUSY_MS))
        // per i blocchi no: con «non si sa» il cambio può ancora curare (linea con un posto solo), dopo un «no» non è una cura in arrivo
        fun st(note: String) = Visti.state(true, true, true, 0, 0L, 0, false, 30, Fermo.NONE, note)
        assertTrue(st("")); assertTrue(st("busy-hls")); assertFalse(st(Fermo.DENIED)); assertFalse(st("no-hls"))
        // apertura dopo, con l'appunto del «no»: il blocco si conta a 3 secondi, come nella 4.1.24, e chi va via lascia la riga di sempre
        d.open(t); v.chosen("pl|a"); v.opened(); go(2, true); go(4, false, frozen = true, state = st(Fermo.DENIED))
        assertFalse(v.held); assertEquals(listOf(1, 0, 0), counts()); t += 500
        assertNull(leave("cambiato canale", state = st(Fermo.DENIED))); assertEquals(listOf(1, 0, 0), counts()); assertEquals(0, fila.n)
        // con «non si sa» lo stesso blocco si tiene, e chi va via lo lascia a metà
        d.open(t); v.opened(); go(2, true); go(4, false, frozen = true, state = st("busy-hls")); assertTrue(v.held); t += 500
        assertTrue(leave("cambiato canale", state = st("busy-hls")) != null); assertEquals(listOf(1, 0, 1), counts())
    }

    /* ---------------- passo 4: i punti del quinto controllo ---------------- */
    /** vettori del secondo file: stessi nomi, stessa forma, e ci sono tutti */
    @Test fun iVettoriDelPasso4CiSonoTutti() {
        assertEquals(listOf("definite_no_survives_an_own_hls_left_without_proof", "passing_no_then_the_ladder_hls_cures", "own_hls_slow_today_then_left_during_the_ladder_switch",
            "own_hls_left_without_proof_then_left_during_the_ladder_switch", "pause_during_the_own_switch_then_cured", "pause_during_the_own_switch_then_the_app_leaves_its_hls",
            "pause_during_the_own_switch_then_the_customer_leaves"), vectors2.map { it["name"] })
        assertEquals("le costanti sono quelle del primo file", file["constants"], file2["constants"])
        assertTrue("nessun nome usato due volte", vectors.map { it["name"] }.intersect(vectors2.map { it["name"] }.toSet()).isEmpty())
    }
    @Test fun iVettoriDelPasso4PassanoTutti() {
        val bad = ArrayList<String>(); var ok = 0
        for (x in vectors2) { val b = replay(x); if (b.isEmpty()) ok++ else bad.addAll(b) }
        assertTrue("vettori del passo 4 che non passano:\n" + bad.joinToString("\n"), bad.isEmpty())
        assertEquals("vettori del passo 4 rifatti con la TV finta", 7, ok)
    }
    @Test fun iVettoriDelPasso5CiSonoTutti() {
        assertEquals(listOf("good_hls_left_before_7_s_is_not_a_slow_one", "slow_note_counts_at_3_s_until_the_ladder_hls_plays", "own_hls_left_without_proof_then_short_visits_are_real",
            "a_refused_question_is_a_definite_no", "a_passing_no_until_the_app_tries_the_hls", "a_busy_4xx_is_not_a_no"), vectors3.map { it["name"] })
        assertEquals("le costanti sono quelle del primo file", file["constants"], file3["constants"])
        assertTrue("nessun nome usato due volte", (vectors + vectors2).map { it["name"] }.intersect(vectors3.map { it["name"] }.toSet()).isEmpty())
    }
    @Test fun iVettoriDelPasso5PassanoTutti() {
        val bad = ArrayList<String>(); var ok = 0
        for (x in vectors3) { val b = replay(x); if (b.isEmpty()) ok++ else bad.addAll(b) }
        assertTrue("vettori del passo 5 che non passano:\n" + bad.joinToString("\n"), bad.isEmpty())
        assertEquals("vettori del passo 5 rifatti con la TV finta", 6, ok)
    }

    /** punto 1: il «no» sicuro del server non si perde quando poi l'HLS provato dall'app non parte senza una prova */
    @Test fun ilNoSicuroRestaAncheSeLHlsPoiNonParteSenzaProva() {
        val gone = Fermo.gone(hls = true, proven = false)
        assertEquals("deny-hls", Fermo.keep(Fermo.DENIED, gone)); assertEquals(Fermo.DENIED, Fermo.keep(Fermo.DENIED, "busy-hls")); assertEquals(Fermo.DENIED, Fermo.keep(Fermo.DENIED, Fermo.DENIED))
        assertEquals("«oggi non ce l'ha fatta» resta dopo un «non si sa»", Fermo.SLOW, Fermo.keep(Fermo.SLOW, "busy-hls")); assertEquals(Fermo.SLOW, Fermo.keep("busy-hls", Fermo.SLOW))
        assertEquals("un no sicuro arrivato dopo vale di più", Fermo.DENIED, Fermo.keep(Fermo.SLOW, Fermo.DENIED)); assertEquals(Fermo.DENIED, Fermo.keep("busy-hls", Fermo.DENIED))
        // «qui non serve», con la prova, si scrive e si cambia come prima: per il lettore non deve cambiare niente
        assertEquals("no-hls", Fermo.keep(Fermo.DENIED, "no-hls")); assertEquals("no-hls", Fermo.keep(Fermo.SLOW, "no-hls")); assertEquals("no-hls", Fermo.keep("", "no-hls"))
        assertEquals(Fermo.SLOW, Fermo.keep("no-hls", Fermo.SLOW)); assertEquals("busy-hls", Fermo.keep("no-hls", "busy-hls"))
        // senza appunto, o con quelli del TS, si scrive quello nuovo
        for (n in listOf("busy-hls", Fermo.SLOW, Fermo.DENIED, "busy-ts", "no-ts")) assertEquals(n, Fermo.keep("", n))
        assertEquals("busy-ts", Fermo.keep(Fermo.DENIED, "busy-ts")); assertEquals("no-ts", Fermo.keep(Fermo.DENIED, "no-ts")); assertEquals("busy-hls", Fermo.keep("busy-ts", "busy-hls"))
        // per il lettore l'appunto tenuto vale come quello che avrebbe scritto: un giorno, niente domanda, l'HLS resta primo nella scala
        for (n in listOf(Fermo.DENIED, Fermo.SLOW, "busy-hls")) { assertEquals(FermoMemo.BUSY_MS, FermoMemo.life(n)); assertTrue(FermoMemo.calm(n, true)); assertFalse(FermoMemo.useless(n, true)) }
        // e i blocchi di chi ripassa restano veri a 3 secondi, per tutto il giorno: lo stato è falso con l'appunto tenuto, vero con quello di prima
        fun st(note: String) = Visti.state(true, true, true, 0, 0L, 0, false, 30, Fermo.NONE, note)
        assertFalse(st(Fermo.keep(Fermo.DENIED, gone))); assertTrue("prima l'appunto diventava «busy-hls», e il blocco si teneva", st("busy-hls"))
        d.open(t); v.chosen("pl|a"); v.opened(); go(2, true); go(4, false, frozen = true, state = st(Fermo.keep(Fermo.DENIED, gone)))
        assertFalse(v.held); assertEquals(listOf(1, 0, 0), counts()); t += 500; assertNull(leave("cambiato canale", state = false)); assertEquals(listOf(1, 0, 0), counts())
    }

    /** 4.1.29: immagine ferma, il server tace alla domanda e intanto la scala passa all'HLS: la domanda si chiude, ma l'appunto «non si sa» resta quello di
     *  prima. Senza, la visita dopo cambiava a 4 secondi al posto di 10 (trovato con la TV simulata, «Cinque tace») */
    @Test fun domandaChiusaDallaScala() {
        assertTrue(Fermo.mute(Fermo.ASKING, black = false, ms = 7_000L)); assertEquals("busy-hls", Fermo.asked(Fermo.MAYBE, false))
        assertFalse("appena partita: il server poteva ancora dire «c'è»", Fermo.mute(Fermo.ASKING, false, 1_500L))
        assertFalse("schermo nero: per un giorno toglierebbe la domanda all'immagine ferma", Fermo.mute(Fermo.ASKING, true, 7_000L))
        for (a in listOf(Fermo.NONE, Fermo.YES, Fermo.NO, Fermo.MAYBE)) assertFalse("la risposta c'era già, o non si era chiesto niente", Fermo.mute(a, false, 7_000L))
        val pa = java.io.File("src/main/java/com/kairos/xc/PlayerActivity.kt").readText(); val go = pa.substring(pa.indexOf("    private fun fermoGo("), pa.indexOf("\n    }\n", pa.indexOf("    private fun fermoGo(")))
        assertTrue("prima l'appunto, poi si chiude", go.indexOf("if (Fermo.mute(fermoAnswer, fermoDomBlack, mono() - fermoAskAt)) fermoWrite(") in 0 until go.indexOf("askBasta()"))
    }

    /** punto 2: solo un no sicuro lascia l'appunto del «no»; uno che può passare lascia quello di sempre, e l'HLS che poi cura conta curato */
    @Test fun soloIlNoSicuroLasciaLAppuntoDelNo() {
        assertTrue(Fermo.sure(404, page = false)); assertTrue(Fermo.sure(410, false)); assertTrue("una pagina al posto della lista", Fermo.sure(0, page = true)); assertTrue(Fermo.sure(200, true))
        for (h in listOf(0, 200, 302, 403, 429, 458, 500, 502, 503, 504, 509, 520)) assertFalse("codice $h: può passare, o non dice che l'HLS non esiste", Fermo.sure(h, page = false))
        assertEquals(Fermo.DENIED, Fermo.asked(Fermo.NO, sure = true)); assertEquals("busy-hls", Fermo.asked(Fermo.NO, sure = false))
        assertEquals("busy-hls", Fermo.asked(Fermo.MAYBE, true)); assertEquals("busy-hls", Fermo.asked(Fermo.MAYBE, false)); assertEquals("un sì non scrive niente: chi chiama non lo chiede", "busy-hls", Fermo.asked(Fermo.YES, true))
        // le risposte che [Players.askHls] può dare: quale appunto lasciano
        fun note(http: Int, page: Boolean = false) = Fermo.asked(if (page) Fermo.NO else Fermo.answer(http), Fermo.sure(http, page))
        assertEquals(Fermo.DENIED, note(404)); assertEquals(Fermo.DENIED, note(410)); assertEquals(Fermo.DENIED, note(0, page = true))
        for (h in listOf(0, 500, 502, 504)) assertEquals("codice $h", "busy-hls", note(h))
        for (h in listOf(400, 401, 402, 405, 406, 408, 451)) assertEquals("codice $h (passo 5): un rifiuto", Fermo.DENIED, note(h))
        for (h in listOf(403, 429, 458, 503, 509)) { assertEquals(Fermo.MAYBE, Fermo.answer(h)); assertEquals("busy-hls", note(h)) }
        // nell'apertura in cui arriva, un «no» è un «no» comunque: la scala non comincia dall'HLS, e il blocco si conta subito
        assertFalse(Visti.state(true, true, true, 0, 0L, 0, false, 30, Fermo.NO, Fermo.asked(Fermo.NO, false))); assertFalse(Visti.state(true, true, true, 0, 0L, 0, false, 30, Fermo.NO, Fermo.asked(Fermo.NO, true)))
        // all'apertura dopo (nessuna domanda): con il no che può passare il blocco si tiene, la scala mette l'HLS, e se cura è CURATO
        fun st(note: String) = Visti.state(true, true, true, 0, 0L, 0, false, 30, Fermo.NONE, note)
        d.open(t); v.chosen("pl|a"); v.opened(); go(2, true); go(4, false, frozen = true, state = st(Fermo.asked(Fermo.NO, false))); assertTrue(v.held)
        go(6, false, frozen = true, state = true); v.trouble(t, true); v.ownStart(t, "immagine ferma da 10 s · fotogrammi 30")
        go(3, false); go(2, true)
        assertEquals(listOf(0, 1, 0), counts()); assertTrue(rows[0]!!.err.endsWith(Visti.TAIL_OK)); assertTrue("l'attesa del cambio non conta", hour.isEmpty())
        // con il no sicuro lo stesso blocco è vero a 3 secondi, anche se poi l'HLS della scala lo cura
        d.open(t); v.opened(); go(2, true); go(4, false, frozen = true, state = st(Fermo.asked(Fermo.NO, true))); assertFalse(v.held); assertEquals(listOf(1, 1, 0), counts())
    }

    /* ---------------- passo 5: le tre regole decise dopo il sesto controllo ---------------- */
    /** R-A: «oggi qui non ce l'ha fatta» si scrive solo quando lo si sa: a 7 secondi dal cambio, o quando l'app lascia il suo HLS senza una prova */
    @Test fun lHlsBuonoLasciatoDalClientePrimaDei7SecondiNonDiventaUnoPiano() {
        // l'appunto: un nome suo, diverso da «non si sa» e dal «no»; lo lasciano l'HLS fermo a 7 secondi e l'HLS lasciato senza prova
        assertEquals("slow-hls", Fermo.SLOW); assertEquals(Fermo.SLOW, Fermo.late(hls = true)); assertEquals("busy-ts", Fermo.late(hls = false))
        assertEquals(Fermo.SLOW, Fermo.gone(hls = true, proven = false)); assertEquals("no-hls", Fermo.gone(true, true)); assertEquals("busy-ts", Fermo.gone(false, false)); assertEquals("no-ts", Fermo.gone(false, true))
        assertTrue(FermoMemo.slow(Fermo.SLOW, true)); assertFalse(FermoMemo.slow(Fermo.SLOW, false)); assertFalse(FermoMemo.slow("busy-hls", true)); assertFalse(FermoMemo.slow(Fermo.DENIED, true)); assertFalse(FermoMemo.slow("", true))
        assertEquals(FermoMemo.BUSY_MS, FermoMemo.life(Fermo.SLOW)); assertTrue(FermoMemo.calm(Fermo.SLOW, true)); assertFalse(FermoMemo.calm(Fermo.SLOW, false)); assertFalse(FermoMemo.useless(Fermo.SLOW, true)); assertFalse(FermoMemo.denied(Fermo.SLOW, true))
        // come lo scrive il lettore a ogni controllo ([FermoFmt.note]; la riga di checkMode è bloccata più sotto): [moves] = secondi dal cambio in cui
        // l'HLS comincia a muoversi, [stay] = secondi dal cambio in cui il cliente va via. Torna l'appunto che resta sul disco
        fun left(moves: Int?, stay: Int): String { val f = FermoFmt(); f.arrive(1_000L, early = true); var note = ""
            for (s in 1..stay) when (f.note(1_000L + s * 1_000L, if (moves == null || s < moves) 0 else s - moves + 1, 2_500, note.isNotEmpty())) {
                FermoFmt.WRITE -> note = Fermo.keep(note, Fermo.note(hls = true, proven = false)); FermoFmt.STAYS -> note = Fermo.keep(note, Fermo.late(hls = true)); FermoFmt.DROP -> note = "" }
            return note }
        assertEquals("prima dei 4 secondi non si scrive niente", "", left(null, 3))
        for (s in 4..6) assertEquals("andato via a $s secondi dal cambio: non si sa", "busy-hls", left(null, s))
        assertEquals("a 7 secondi si sa", Fermo.SLOW, left(null, 7)); assertEquals(Fermo.SLOW, left(null, 20))
        for (m in 4..5) { assertEquals("parte a $m secondi, il cliente va via prima di vederlo", "busy-hls", left(m, 4)); assertEquals("parte a $m secondi, in tempo: niente", "", left(m, 12)) }
        assertEquals("parte a 8 secondi: tardi, l'appunto resta anche se poi va", Fermo.SLOW, left(8, 30))
        // e all'apertura dopo: con «non si sa» il blocco si tiene e chi va via durante il cambio della scala lo lascia a metà
        fun st(note: String) = Visti.state(true, true, true, 0, 0L, 0, false, 30, Fermo.NONE, note)
        fun ladder(note: String) { d.open(t); v.chosen("pl|a"); v.opened(); go(2, true); go(10, false, frozen = true, state = st(note)); v.trouble(t, true); v.ownStart(t, "immagine ferma da 10 s · fotogrammi 30") }
        ladder(left(null, 5)); assertTrue(v.held); go(2, false); assertTrue(leave("cambiato canale")!!.err.endsWith(Visti.TAIL_GONE)); assertEquals(listOf(0, 0, 1), counts()); assertTrue(hour.isEmpty())
        // se l'HLS cura è curato
        ladder(left(null, 5)); go(3, false); go(2, true); assertEquals(listOf(0, 1, 1), counts()); assertTrue(rows.last()!!.err.endsWith(Visti.TAIL_OK))
    }

    /** R-B: alla domanda è sicuro ogni rifiuto 4xx che non vuol dire «occupato»: lo stesso insieme che per la scala è una prova contro l'HLS */
    @Test fun unRifiutoAllaDomandaEUnNoSicuroComePerLaScala() {
        for (h in 0..599) {
            assertEquals("codice $h: alla domanda come alla scala", Fermo.proven(freeze = false, net = true, busy = h in SLOT_BUSY, http = h), Fermo.sure(h, page = false))
            assertEquals("codice $h", h in 400..499 && h !in SLOT_BUSY, Fermo.sure(h, page = false))
            assertTrue("codice $h: un no sicuro è sempre un no", !Fermo.sure(h, page = false) || Fermo.answer(h) == Fermo.NO)
        }
        fun st(http: Int) = Visti.state(true, true, true, 0, 0L, 0, false, 30, Fermo.NONE, Fermo.asked(Fermo.answer(http), Fermo.sure(http, false)))
        for (h in listOf(400, 401, 404, 405, 410, 451)) assertFalse("all'apertura dopo un $h il blocco si conta subito", st(h))
        for (h in listOf(0, 403, 429, 458, 500, 502, 503, 504, 509)) assertTrue("all'apertura dopo un $h il blocco si tiene", st(h))
    }

    /** R-C: dove oggi l'HLS dell'app non ce l'ha già fatta i blocchi si contano a 3 secondi, come con il «no» sicuro */
    @Test fun doveLHlsOggiNonCeLHaFattaIBlocchiSiContanoSubito() {
        fun st(note: String) = Visti.state(true, true, true, 0, 0L, 0, false, 30, Fermo.NONE, note)
        assertFalse(st(Fermo.SLOW)); assertTrue(st("busy-hls")); assertTrue(st("")); assertEquals("come con il «no» sicuro", st(Fermo.DENIED), st(Fermo.SLOW))
        // vale un giorno, poi il blocco si tiene di nuovo
        val m = FermoMemo.write(emptyMap(), "k", Fermo.SLOW, 1_000L)
        assertFalse(st(FermoMemo.noted(m, "k", 1_000L + FermoMemo.BUSY_MS - 1))); assertTrue(st(FermoMemo.noted(m, "k", 1_000L + FermoMemo.BUSY_MS)))
        fun open(state: Boolean, sec: Int) { d.open(t); v.chosen("pl|a"); v.opened(); go(2, true); go(sec, false, frozen = true, state = state) }
        // due uscite a metà su questo canale prima che si sapesse: la fila è a due
        repeat(2) { open(st("busy-hls"), 5); assertTrue(v.held); assertTrue(leave("cambiato canale", state = st("busy-hls")) != null) }; assertEquals(listOf(0, 0, 2), counts()); assertEquals(2, fila.n)
        // chi va via PRIMA del cambio della scala: vero a 3 secondi, riga di sempre; la fila non si tocca (il blocco non è mai stato tenuto)
        open(st(Fermo.SLOW), 5); assertFalse(v.held); assertEquals(listOf(1, 0, 2), counts()); assertNull(leave("cambiato canale", state = st(Fermo.SLOW))); assertEquals(listOf(1, 0, 2), counts()); assertEquals(2, fila.n)
        // chi va via durante il cambio: il blocco è già vero, non cambia lista; l'attesa del cambio conta; nessuna coda
        open(st(Fermo.SLOW), 10); v.trouble(t, true); v.ownStart(t, "immagine ferma da 10 s · fotogrammi 30"); val at = t; go(2, false); assertFalse(v.held)
        assertNull("nessuna coda: l'app non lo stava curando", leave("cambiato canale")); assertEquals(listOf(2, 0, 2), counts()); assertEquals(listOf(at), hour); assertFalse(v.trying)
        // anche se questa volta l'HLS della scala lo cura resta vero, con la riga di sempre; l'attesa del cambio non conta
        open(st(Fermo.SLOW), 10); v.trouble(t, true); v.ownStart(t, "immagine ferma da 10 s · fotogrammi 30"); go(3, false); go(2, true)
        assertEquals(listOf(3, 0, 2), counts()); assertNull(rows.last()); assertEquals("ripartito", eps.last().end); assertEquals(listOf(at), hour); assertFalse(v.trying)
        // un blocco lasciato prima di essere visto, senza tentativo in corso, ha la riga di sempre e non muove nessun numero
        open(st(Fermo.SLOW), 3); t += 800; assertNull(leave("cambiato canale", state = st(Fermo.SLOW))); assertEquals(3_300L, eps.last().ms); assertEquals(listOf(3, 0, 2), counts())
        // l'appunto che scrive il tentativo IN CORSO non fa contare il suo blocco: la regola guarda lo stato, non il tentativo
        open(st(""), 4); v.trouble(t, true); v.ownStart(t, "immagine ferma da 4 s · fotogrammi 30"); assertTrue(v.held); go(8, false, state = st(Fermo.SLOW)); assertTrue("a 8 secondi dal cambio l'appunto c'è già, e il blocco è ancora tenuto", v.held)
        go(2, true); assertEquals(listOf(3, 1, 2), counts()); assertTrue(rows.last()!!.err.endsWith(Visti.TAIL_OK))
    }

    /** la domanda, riga per riga: ogni punto in cui [Players.askHls] si ferma, con i fatti che ha in mano, e se il suo «no» è sicuro ([Fermo.sureAt]) */
    @Test fun seIlNoAllaDomandaESicuroRigaPerRiga() {
        // il server risponde bene (200), ma non è una lista
        assertTrue("una pagina al posto della lista chiesta", Fermo.sureAt(hop = 1, bytes = 700, listed = false, http = 200)); assertTrue("basta un byte", Fermo.sureAt(1, 1, false, 200))
        assertFalse("una risposta vuota può passare", Fermo.sureAt(1, 0, false, 200))
        for (h in 2..3) { assertFalse("passo $h: l'ultimo pezzo ancora vuoto può passare", Fermo.sureAt(h, 0, false, 200)); assertFalse("passo $h: dati veri, cioè un sì", Fermo.sureAt(h, 65_536, false, 200)) }
        for (h in 1..3) assertFalse("passo $h: è una lista (ancora in preparazione, o si va avanti)", Fermo.sureAt(h, 300, true, 200))
        // il server rifiuta, o non risponde: conta solo il codice, a qualunque passo
        for (h in 0..3) {
            for (c in listOf(400, 401, 404, 405, 410, 451)) assertTrue("codice $c al passo $h", Fermo.sureAt(h, 0, false, c))
            for (c in listOf(403, 429, 458, 503, 509)) assertFalse("codice $c al passo $h: occupato", Fermo.sureAt(h, 0, false, c))
            for (c in listOf(500, 502, 504, 520)) assertFalse("codice $c al passo $h: guasto che può passare", Fermo.sureAt(h, 0, false, c))
            assertFalse("nessuna risposta (tempo scaduto, collegamento rifiutato o caduto)", Fermo.sureAt(h, 0, false, 0))
        }
        // una pagina d'errore con un codice di guasto non è «una pagina al posto della lista»
        assertFalse(Fermo.sureAt(1, 700, false, 502)); assertFalse(Fermo.sureAt(1, 700, false, 0)); assertFalse(Fermo.sureAt(1, 700, false, 458)); assertFalse(Fermo.sureAt(1, 700, false, 302))
    }

    /** punto 4: la pausa del cliente non chiude più il tentativo dell'app; un blocco visto non si nasconde */
    @Test fun laPausaNonChiudeIlTentativoDellApp() {
        // cambio a 4 secondi, blocco tenuto, pausa: quel blocco è lasciato a metà (come prima), ma il tentativo resta in corso con la sua attesa da parte
        heldBySwitch(); val sw = t; go(1, false); go(1, false, on = false)
        assertEquals("fermato dal cliente", eps[0].end); assertEquals(listOf(0, 0, 1), counts()); assertTrue(rows[0]!!.err.endsWith(Visti.TAIL_GONE))
        assertTrue("il tentativo va avanti", v.trying); assertFalse(v.held); assertTrue("l'attesa del cambio resta da parte", hour.isEmpty())
        // via la pausa, l'immagine è ancora ferma: blocco nuovo, tenuto perché l'HLS dell'app è ancora in gioco; l'HLS lo cura: CURATO
        go(2, false, on = false); go(3, false); assertFalse(v.held); go(1, false); assertTrue("visto dopo la pausa: tenuto", v.held); assertEquals(listOf(0, 0, 1), counts())
        go(2, true); assertEquals(listOf(0, 1, 1), counts()); assertEquals("ripartito", eps[1].end); assertEquals("immagine ferma da 4 s · fotogrammi 30 · HLS dell'app: ripartita", rows[1]!!.err)
        assertFalse(v.trying); assertTrue("curato: l'attesa non conta", hour.isEmpty())
        // se invece l'app lascia il suo HLS, il blocco tenuto dopo la pausa è vero e le attese messe da parte dal cambio contano
        heldBySwitch("pl|b"); val sw2 = t; go(1, false, on = false); assertTrue(v.trying); go(1, false, on = false); go(4, false); assertTrue(v.held); val seen2 = t
        v.ownLeft(); assertEquals(listOf(1, 1, 2), counts()); assertEquals(listOf(sw2), hour); assertFalse(v.trying)
        // il tempo dell'HLS si conta sempre dal cambio, pausa compresa: chi va via 7 secondi dopo il cambio lascia un blocco vero
        hour.clear(); heldBySwitch("pl|c"); val sw3 = t; go(1, false, on = false); go(2, false, on = false); go(4, false); assertTrue(v.held); assertEquals(7_000L, t - sw3)
        assertNull(leave("cambiato canale")); assertEquals(listOf(2, 1, 3), counts()); assertEquals(listOf(sw3), hour)
        // e non si tiene più di 30 secondi da quando è stato visto
        hour.clear(); heldBySwitch("pl|d"); go(1, false, on = false); go(1, false, on = false); go(4, false); assertTrue(v.held); val s4 = t
        go(29, false); assertTrue(v.held); go(1, false); assertFalse(v.held); assertEquals(Visti.HOLD_MAX_MS, t - s4); assertEquals(listOf(3, 1, 4), counts())
        // pausa quando l'HLS ha già avuto i suoi 7 secondi: il blocco è vero (come prima) e il tentativo finisce
        hour.clear(); heldBySwitch("pl|e"); go(6, false); go(1, false, on = false); assertEquals(listOf(4, 1, 4), counts()); assertFalse(v.trying); assertNull(rows.last())
        // schermata fermata dal pannello: non è una pausa del cliente, il tentativo finisce come prima
        heldBySwitch("pl|f"); go(1, false, on = false, panel = true); assertEquals(listOf(4, 1, 5), counts()); assertFalse(v.trying)
        // pausa con un blocco non ancora visto (3 secondi): nessun numero si muove, la riga ha la coda, il tentativo va avanti
        d.open(t); v.chosen("pl|g"); v.opened(); go(2, true); go(2, false, frozen = true, state = true); v.trouble(t, true); v.ownStart(t, "immagine ferma da 4 s · fotogrammi 30"); go(1, false); go(1, false, on = false)
        assertEquals(listOf(4, 1, 5), counts()); assertTrue(rows.last()!!.err.endsWith(Visti.TAIL_GONE)); assertTrue(v.trying)
        // pausa con un blocco già contato fra i veri: il tentativo finisce e le attese contano, come prima
        d.open(t); v.chosen("pl|h"); v.opened(); hour.clear(); go(2, true); go(4, false, frozen = true, state = false); assertEquals(listOf(5, 1, 5), counts())
        v.trouble(t, true); v.ownStart(t, "immagine ferma da 10 s"); val sw5 = t; go(1, false); go(1, false, on = false)
        assertFalse(v.trying); assertEquals(listOf(sw5), hour); assertNull(rows.last()); assertEquals(listOf(5, 1, 5), counts())
        assertTrue(sw > 0 && seen2 > 0)
    }

    /** punto 7: il controllo subito dopo «il canale continua a fermarsi», a lettore non riaperto, è un secondo fermo anche se il conto è ripartito */
    @Test fun ilSecondoFermoDopoIlRiposoSenzaRiapertura() {
        // il conto del lettore decide, come sempre
        assertTrue(Visti.frozen(counted = 1, held = -1, playing = true, advanced = true, frames = 48, plain = false)); assertTrue(Visti.frozen(7, -1, false, false, 0, true))
        assertFalse(Visti.frozen(0, -1, true, true, 48, false))
        // il conto è a zero perché è appena ripartito, ma a video ci sono ancora i 48 fotogrammi di quando il canale è rimasto com'era: fermo
        assertTrue(Visti.frozen(0, held = 48, playing = true, advanced = true, frames = 48, plain = false)); assertTrue("anche con zero fotogrammi (video nero)", Visti.frozen(0, 0, true, true, 0, false))
        // non se è arrivato un fotogramma, se il lettore non va, se il tempo non avanza, o se è una radio o un canale a immagini fisse
        assertFalse(Visti.frozen(0, 48, true, true, frames = 49, plain = false)); assertFalse(Visti.frozen(0, 48, playing = false, advanced = true, frames = 48, plain = false))
        assertFalse(Visti.frozen(0, 48, true, advanced = false, frames = 48, plain = false)); assertFalse(Visti.frozen(0, 48, true, true, 48, plain = true))
        // e lì nessun conto cambia: il canale sta riposando, lo stato è falso; un blocco visto in quel controllo è vero subito, come prima
        assertFalse(Visti.state(true, true, true, 0, restUntil = 60_000L, left = 0, played = false, frames = 48, answer = Fermo.NONE, note = ""))
        d.open(t); v.chosen("pl|a"); v.opened(); go(2, true); go(3, false, frozen = false, state = false); go(1, false, frozen = true, state = false)
        assertFalse(v.held); assertEquals(listOf(1, 0, 0), counts()); t += 500; assertNull(leave("cambiato canale", state = false))
    }

    /** punto 5 (a): tentativo dell'app in corso, blocco non ancora visto, e l'app si arrende o passa a VLC: le attese messe da parte contano */
    @Test fun appCheSiArrendeConUnBloccoNonAncoraVistoLeAtteseContano() {
        for (how in listOf("passato a VLC", "non disponibile")) {
            hour.clear(); eps.clear()
            d.open(t); v.chosen("pl|a"); v.opened(); go(2, true); go(2, false, frozen = true, state = true)
            v.trouble(t, true); v.ownStart(t, "immagine ferma da 4 s · fotogrammi 30"); val at = t; go(1, false); t += 500
            assertFalse("il blocco ha 3 secondi e non è stato visto: il controllo che lo vede non c'è ancora stato", d.seen)
            assertNull(leave(how)); assertEquals(how, eps[0].end); assertEquals(3_000L, eps[0].ms)
            assertEquals("$how: non è il cliente che va via, l'attesa conta come nella 4.1.24", listOf(at), hour); assertFalse(v.trying)
        }
        // se è il cliente che va via, con lo stesso blocco non visto, l'attesa non conta
        hour.clear(); d.open(t); v.opened(); go(2, true); go(2, false, frozen = true, state = true)
        v.trouble(t, true); v.ownStart(t, "immagine ferma da 4 s · fotogrammi 30"); go(1, false); t += 500
        assertTrue(leave("cambiato canale") != null); assertTrue(hour.isEmpty())
    }
    /** punto 5 (b): un canale aperto da capo non si porta dietro «l'ultimo controllo era un secondo fermo» dell'apertura di prima */
    @Test fun ilCanaleApertoDaCapoNonRicordaIlSecondoFermoDiPrima() {
        // secondo fermo con lo stato giusto, blocco di 2 secondi e mezzo; poi l'app apre un'altra versione (il blocco del diario continua)
        d.open(t); v.chosen("pl|a"); v.opened(); go(2, true); go(3, false, frozen = true, state = true); assertFalse(d.seen)
        d.reopened(""); v.variant(); v.opened()
        // il cliente va via prima del controllo dopo, con il blocco a 3 secondi e passa: sulla versione nuova nessun secondo fermo è stato contato
        t += 800; val r = leave("cambiato canale", state = true)
        assertEquals(1, eps.size); assertEquals("cambiato canale", eps[0].end); assertNull("riga di sempre, senza coda", r); assertEquals(listOf(0, 0, 0), counts())
        // senza la riapertura lo stesso blocco, lasciato nello stesso momento, prende la coda
        d.open(t); v.opened(); go(2, true); go(3, false, frozen = true, state = true); t += 800
        assertTrue(leave("cambiato canale", state = true)!!.err.endsWith(Visti.TAIL_GONE))
    }

    /* ---- le sei regole che nessuna prova prendeva (mutazioni del quarto controllo) ---- */
    @Test fun laRotellinaContataSubitoNonAzzeraLaFila() {
        // due volte lasciato a metà sullo stesso canale; poi una rotellina ai primi fotogrammi (lo stato c'è, il secondo fermo no): è vera
        // subito e NON è un blocco tenuto e poi rilasciato, quindi la fila resta com'è. La volta dopo è la terza di fila
        repeat(2) { heldBySwitch(); go(2, false); assertTrue(leave("cambiato canale") != null) }
        assertEquals(2, fila.n)
        d.open(t); v.opened(); go(2, true); go(4, false, frozen = false, state = true)
        assertFalse(v.held); assertEquals(listOf(1, 0, 2), counts()); assertEquals("un blocco contato subito non tocca la fila", 2, fila.n)
        leave("cambiato canale", state = true)
        heldBySwitch(); go(2, false); assertNull("la terza di fila è vera", leave("cambiato canale")); assertEquals(listOf(2, 0, 2), counts())
    }
    @Test fun clienteViaSenzaBloccoLeAtteseNonContano() {
        // l'app sta provando il suo HLS, il diario non ha nessun blocco e nessun avvio lungo (6 secondi): il cliente va via, l'attesa non conta
        d.open(t); v.chosen("k"); v.opened(); go(4, false, frozen = true, state = true)
        v.trouble(t, true); v.ownStart(t, "immagine ferma da 4 s"); go(2, false)
        assertNull(leave("cambiato canale")); assertTrue("nessuna riga dal diario", eps.isEmpty()); assertTrue(hour.isEmpty()); assertFalse(v.trying)
        // se invece è l'app che passa a VLC, senza blocco dal diario, l'attesa conta come nella 4.1.24
        d.open(t); v.opened(); go(4, false, frozen = true, state = true)
        v.trouble(t, true); v.ownStart(t, "immagine ferma da 4 s"); val at = t; go(2, false)
        assertNull(leave("passato a VLC")); assertTrue(eps.isEmpty()); assertEquals(listOf(at), hour); assertFalse(v.trying)
    }
    @Test fun unSecondoBuonoSoloNonChiudeIlTentativo() {
        // tentativo senza blocco: un secondo di immagine e poi di nuovo ferma non è «curato». Se poi l'app lascia l'HLS, l'attesa conta
        d.open(t); v.chosen("k"); v.opened(); go(4, false, frozen = true, state = true)
        v.trouble(t, true); v.ownStart(t, "immagine ferma da 4 s"); val at = t
        go(3, false); go(1, true); assertTrue("un secondo solo: il tentativo è ancora in corso", v.trying)
        go(1, false); go(1, true); assertTrue("due secondi non di fila non bastano", v.trying)
        v.ownLeft(); assertEquals(listOf(at), hour)
        // due di fila sì: finito bene, e da lì le attese si contano di nuovo subito
        d.open(t); v.opened(); go(4, false, frozen = true, state = true)
        v.trouble(t, true); v.ownStart(t, "immagine ferma da 4 s"); go(3, false); go(2, true); assertFalse(v.trying); assertEquals(listOf(at), hour)
    }
    @Test fun unOraEsattaContaAncoraInTutteETreLeListe() {
        // un vero, un curato, un lasciato, visti in tre momenti diversi: ognuno esce un millisecondo DOPO l'ora, non all'ora esatta
        d.open(t); v.chosen("pl|a"); v.opened(); go(2, true); go(4, false, frozen = true, state = false); val real = t; go(2, true)
        heldBySwitch("pl|b"); val cured = t; go(3, false); go(2, true)
        heldBySwitch("pl|c"); val gone = t; go(2, false); assertTrue(leave("cambiato canale") != null)
        assertEquals(listOf(1, 1, 1), counts())
        t = real + Visti.WINDOW_MS; assertEquals(listOf(1, 1, 1), counts()); t += 1; assertEquals(listOf(0, 1, 1), counts())
        t = cured + Visti.WINDOW_MS; assertEquals(listOf(0, 1, 1), counts()); t += 1; assertEquals(listOf(0, 0, 1), counts())
        t = gone + Visti.WINDOW_MS; assertEquals(listOf(0, 0, 1), counts()); t += 1; assertEquals(listOf(0, 0, 0), counts())
    }
    @Test fun ripartitoSenzaTentativoEVeroAncheSeIlLettoreContaAncoraFermo() {
        // il caso che nel lettore non capita (un secondo non può essere insieme fermo e in movimento), ma la regola c'è e deve reggere: il
        // diario chiude «ripartito» un blocco tenuto mentre nessun tentativo dell'app è in corso. È ripartito da solo: vero, riga di sempre
        heldByState(); go(2, true, frozen = true, state = true)
        assertEquals("ripartito", eps[0].end); assertNull("mai «HLS dell'app: ripartita» senza un HLS dell'app", rows[0])
        assertFalse(v.held); assertEquals(listOf(1, 0, 0), counts())
    }

    /* ---------------- le righe del lettore che chiamano le regole ---------------- */
    @Test fun leRigheDelLettoreCheChiamanoVistiCiSonoAncora() {
        val pa = java.io.File("src/main/java/com/kairos/xc/PlayerActivity.kt").readText()
        fun body(name: String): String { val i = pa.indexOf("    private fun $name("); assertTrue(name, i >= 0); val one = pa.substring(i, pa.indexOf('\n', i)); return if (one.trimEnd().endsWith("}")) one else pa.substring(i, pa.indexOf("\n    }\n", i)) }
        assertTrue(pa.contains("    private val visti = Visti(stallsHour)\n"))
        val check = body("checkMode")
        assertTrue("il secondo fermo si azzera a ogni controllo, prima di ogni uscita", check.indexOf("        frzTick = false\n") in 0 until check.indexOf("val p = player ?: return"))
        // (passo 4) il secondo fermo è quello contato dal lettore, più il controllo subito dopo il riposo senza riapertura ([Visti.frozen])
        assertTrue(check.contains("        frzTick = Visti.frozen(modeFrozen, hold, p.isPlaying, pos != modePos, n, still || radio)\n"))
        assertTrue("il numero vale per un controllo solo, e si legge prima di ogni uscita", check.indexOf("        val hold = frzHold; frzHold = -1 ") in check.indexOf("        frzTick = false\n") until check.indexOf("val p = player ?: return"))
        assertTrue("si guarda prima di segnare i fotogrammi di adesso", check.indexOf("frzTick = Visti.frozen(") in 0 until check.indexOf("        modeN = n; modePos = pos\n"))
        assertEquals("il lettore non lo legge mai: si scrive in tre punti e si legge in uno", 4, Regex("frzHold").findAll(pa.replace(Regex("(?m)^\\s*(//|/?\\*).*$"), "")).count())
        val fail = body("modeFail")
        assertTrue(fail.contains("        visti.trouble(mono(), kind != \"error\"); if (kind != \"error\") lastStallAt = mono()\n"))
        assertTrue("prima l'attesa, poi il cambio che la mette da parte", fail.indexOf("visti.trouble(") in 0 until fail.indexOf("fermoGo(cause, early = true)"))
        assertTrue(fail.contains("        val onScreen = modeN ")); assertTrue("i fotogrammi si prendono prima di azzerare il conto", fail.indexOf("val onScreen = modeN") in 0 until fail.indexOf("        modeFrozen = 0; modeGood = 0; modeN = -1\n"))
        assertTrue(fail.contains("                if (Fermo.restAsIs(kind == \"freeze\", fermoOpenIdx == urlIdx, builtRight(), player?.isPlaying == true)) { frzHold = onScreen; return }\n"))
        assertTrue(fail.contains("        val goneRow = fermoGoneRow; fermoGoneRow = false\n        if (goneRow) event(kind, \"riaperto lo stesso canale (\${Modo.label(mode)})\", \"applicato\", Visti.leftRow(fermoWhy, why))\n"))
        assertTrue("la riga si scrive prima del gradino dopo", fail.indexOf("Visti.leftRow(") in 0 until fail.indexOf("fermoStep(cause)"))
        assertTrue("dopo il cambio a pochi secondi prende il posto della riga di prima", fail.contains("        else if (!(goneRow && !ladder) && !rested && (if (held) fermoSlotN == 0 else modeFails <= 3)) event("))
        val go = body("fermoGo")
        assertTrue(go.contains("        val own = Visti.own(fermo, early, fermoHits, fermoDone, fermoTs(), fermoOtherHls(), fermoFmt.left, fermoRestUntil, modePlayed)\n"))
        assertTrue("si guarda prima di spostare l'indirizzo", go.indexOf("val own = ") in 0 until go.indexOf("urlIdx = fermoOther()"))
        assertTrue(go.trimEnd().endsWith("        if (own) visti.ownStart(mono(), why)"))
        assertTrue(body("fermoApply").contains("        if (fermoHits <= 1 || fermoWhy.isEmpty()) fermoWhy = why\n        visti.ownWhy(fermoWhy)\n"))
        val lv = body("fermoLeave")
        assertTrue(lv.contains("if (Visti.leftDue(urls.getOrNull(urlIdx)?.let { Players.isHls(it, forceHls) } == true, fermoWhy, fermoNoTold)) { fermoNoTold = true; fermoGoneRow = true }\n        visti.ownLeft()\n"))
        assertTrue("si guarda prima di tornare all'indirizzo di partenza", lv.indexOf("Visti.leftDue(") in 0 until lv.indexOf("urlIdx = fermoStartIdx"))
        assertTrue(body("fermoGood").contains("            if (fermoTry == Fermo.FMT_HLS) fermoNoTold = false "))
        assertTrue(body("fermoOpen").contains("        fermoNoTold = false; fermoGoneRow = false\n        visti.opened() "))
        assertTrue(body("stalled").contains("        stalls.add(now); visti.waited(now); lastStallAt = now "))
        val dia = body("checkDiario")
        assertTrue(dia.contains("        if (gaveUp && !diaWait) { diaLeave(\"non disponibile\", now); return }\n"))
        assertTrue(dia.contains("        if (fermo && modePlayed) visti.played()\n        val s = visti.tick(diario, now, on, moving, how, fermo, fermo && frzTick, vistiState(n), modeFrozen, chanShown,\n            (n - fermoN0.coerceAtLeast(0)).coerceAtLeast(0), blocked || kicked, vistiLate())\n        s.ep?.let { seen(it, s.row) }\n        if (!s.seen) return\n"))
        assertFalse("il diario si muove solo da Visti", dia.contains("diario.tick(") || dia.contains("diario.justSeen("))
        assertTrue(body("vistiState").contains("fermo && Visti.state(urlIdx == fermoStartIdx, fermoTs(), fermoOtherHls(), fermoHits, fermoRestUntil, fermoFmt.left,\n        modePlayed, if (loan != null) n else (n - fermoN0.coerceAtLeast(0)).coerceAtLeast(0), fermoAnswer, fermoNoted)"))
        assertTrue(body("vistiLate").contains("if (fermo) FermoFmt.lateMs(modeStartMs()) else 0L"))
        assertTrue(body("diaLeave").contains("        val s = visti.leave(diario, now, how, vistiState(c?.renderedOutputBufferCount ?: 0), blocked || kicked, vistiLate())\n        s.ep?.let { seen(it, s.row) }"))
        assertTrue(body("seen").contains(".put(\"action\", row?.action ?: e.kind).put(\"err\", row?.err ?: e.why)"))
        val st = body("stats")
        assertTrue(st.contains("        val vis = visti.counts(now)\n        o.put(\"stallsVis\", vis[0])\n")); assertTrue(st.contains("        if (Visti.wire(fermo, vis[1], vis[2])) o.put(\"stallsOwn\", vis[1]).put(\"stallsLeft\", vis[2])\n        return o"))
        assertEquals("i due numeri nuovi si mettono in un punto solo, per ultimi", 1, Regex("stallsOwn").findAll(st).count())
        val tune = body("tune")
        assertTrue(tune.contains("        if (variant) { diario.reopened(\"\"); visti.variant() } else if (!retry) { diaLeave(\"cambiato canale\"); diario.open(mono()) }\n"))
        assertTrue(tune.contains("                    visti.chosen(if (fermo) Fila.key(r0.s(\"pl\"), r0.s(\"qkey\"), r0.s(\"k\")) else \"\")\n"))
        assertTrue("prima si giudica il canale lasciato, poi si sa quello nuovo", tune.indexOf("diaLeave(\"cambiato canale\")") in 0 until tune.indexOf("visti.chosen("))
        // (passo 3) e prima di azzerare i suoi conti: «è già andato bene per 10 secondi» (modePlayed) serve a giudicarlo
        assertTrue("il canale lasciato si giudica prima di azzerare modePlayed", tune.indexOf("diaLeave(\"cambiato canale\")") in 0 until tune.indexOf("modePlayed = false; modeShown = false; modeGood = 0; modeWait = false; modeDowns = 0"))
        assertEquals("in tune() i conti si azzerano in un punto solo", 1, Regex("modePlayed = false").findAll(tune).count())
        // (passo 4) il «no» lascia il suo appunto solo se è sicuro; gli appunti passano tutti da [Fermo.keep]; l'HLS partito piano o lasciato senza prova ha il suo nome
        val ask = body("fermoAsk")
        assertTrue(ask.contains("        fermoDom = Players.askHls(this, urls[fermoOther()]) { said, sure, http -> App.main.post {\n")); assertTrue(ask.contains("                if (a != Fermo.YES && fermo && (!black || sure)) fermoWrite(Fermo.asked(a, sure))\n"))
        assertTrue(body("fermoWrite").contains("        val n = Fermo.keep(fermoNoted, note)\n        fermoNoted = n; fermoPending = \"\"; FermoMemo.note(fermoKey(), n)"))
        assertTrue(lv.contains("        val note = Fermo.keep(fermoNoted, Fermo.gone(fmt == \"hls\", proven))\n        if (Fermo.noteNow(fermoHomeSeen, otherSeen = !fermoFmt.trial)) fermoWrite(note) else { fermoNoted = note; fermoPending = note }\n"))
        assertTrue("(passo 5) a 4 secondi «non si sa», a 7 «oggi non ce l'ha fatta»", check.contains("            FermoFmt.WRITE -> fermoWrite(Fermo.note(fmt == \"hls\", proven = false)) ") && check.contains("            FermoFmt.STAYS -> fermoWrite(Fermo.late(fmt == \"hls\")) "))
        assertTrue("la domanda che fa cadere il TS resta «non si sa»", fail.contains("        if (Fermo.cutNote(cut, fermoAnswer, fermoNoted)) fermoWrite(Fermo.note(hls = true, proven = false))\n"))
        assertEquals("sul disco si scrive in un punto solo", 1, Regex("FermoMemo\\.note\\(").findAll(pa).count())
        // e [Players.askHls] passa i fatti a [Fermo.sureAt], che dice se il «no» è sicuro: a ogni risposta buona, prima di fermarsi, e quando il server rifiuta
        val pl = java.io.File("src/main/java/com/kairos/xc/Players.kt").readText(); val q = pl.substring(pl.indexOf("    fun askHls("), pl.indexOf("\n    }\n", pl.indexOf("    fun askHls(")))
        assertTrue(q.contains("    fun askHls(ctx: Context, url: String, done: (Int, Boolean, Int) -> Unit): Domanda {\n"))
        assertTrue(q.contains("                    val list = Fermo.listed(String(b, 0, n))\n                    sure = Fermo.sureAt(hop, n, list, 200) "))
        assertTrue(q.contains("                    if (!list) { a = if (hop > 1 && n > 0) Fermo.YES else Fermo.NO; break } "))
        assertTrue(q.contains("            } catch (e: Throwable) { http = httpCode(e); a = Fermo.answer(http); sure = Fermo.sureAt(0, 0, false, http) } finally {"))
        assertEquals("se è sicuro lo dice solo [Fermo.sureAt]", 2, Regex("Fermo\\.sure").findAll(q.substring(q.indexOf("{\n"))).count())
        assertTrue(q.contains("            if (!d.basta) done(a, sure, http)\n")); assertTrue(q.contains("            var a = Fermo.MAYBE; var sure = false; var http = 0; var u = url"))
        assertTrue(pa.contains("        diaLeave(if (vlcHandoff) \"passato a VLC\" else \"uscito\")\n"))
        assertEquals("il diario si chiude solo passando da Visti", 0, Regex("diario\\.leave\\(").findAll(pa).count())
    }

    /* ---------------- il battito più lungo ---------------- */
    /**
     * Il pannello rifiuta un battito più lungo di 4096 byte, e la TV risulta spenta. Qui si costruisce il battito più lungo che l'app può
     * mandare: tutti i campi facoltativi, ogni valore alla lunghezza massima che il codice gli dà. Dove il codice non mette un limite (titolo
     * del programma, nome del canale e del profilo, chiavi) si prendono lunghezze larghe: [FREE]. I nomi dei campi si rileggono dai
     * sorgenti: se se ne aggiunge uno, questa prova lo deve sapere
     */
    private val FREE = mapOf("title" to 120, "ch" to 80, "chId" to 64, "pl" to 40, "prof" to 30, "code" to 16, "secret" to 64, "theme" to 24, "rcv" to 24)
    @Test fun ilBattitoPiuLungoStaNelLimiteDelPannello() {
        fun src(f: String) = java.io.File("src/main/java/com/kairos/xc/$f").readText()
        fun keys(text: String) = Regex("put\\(\"([^\"]+)\"").findAll(text).map { it.groupValues[1] }.toList()
        fun cut(text: String, from: String, to: String): String { val i = text.indexOf(from); assertTrue(from, i >= 0); return text.substring(i, text.indexOf(to, i)) }
        val q = "\""
        fun s(n: Int) = q + "W".repeat(n) + q
        val stats = linkedMapOf("engine" to s(3), "res" to s(9), "fps" to "59.94005994005994", "bitrate" to "2147483647", "codec" to s(16), "dec" to s(2), "stallsVis" to "9999", "stallsH" to "9999",
            "stalls10" to "9999", "buffers" to "9999", "dropped" to "2147483647", "reduced" to s(4), "bw" to "9999.9", "line" to s(7), "dev" to s(1), "cls" to s(7), "fill" to "99.99", "ttff" to "9999999",
            "stallMs" to "999999999", "fmt" to s(3), "var" to s(4), "wait" to "9999999", "stuck" to "99999", "stallsOwn" to "9999", "stallsLeft" to "9999")
        val net = linkedMapOf("type" to s(8), "rssi" to "-100", "line" to s(7), "bw" to "9999.9", "dev" to s(1))
        val upd = linkedMapOf("st" to s(7), "v" to s(20), "n" to "9999", "why" to s(7), "t" to "1799999999999", "free" to "99999999")
        val speed = linkedMapOf("dl" to "9999.9", "ul" to "9999.9", "ping" to "99999", "jitter" to "99999", "t" to "1799999999999")
        val cfg = linkedMapOf("lite" to s(4), "liteOn" to s(3), "preview" to s(5), "bgupd" to s(3), "o.engLive" to s(4), "o.engMovie" to s(4), "o.engSeries" to s(4), "o.hw" to s(4), "o.adaptQ" to s(5),
            "o.drainQ" to s(5), "p.quality" to s(4), "p.buffer" to s(6), "x.stab" to s(3), "x.area" to s(3), "_pin" to s(1), "p.start" to s(4), "x.mode" to s(3), "x.vero" to s(3), "x.film" to s(3),
            "x.fluid" to s(3), "x.fermo" to s(3), "x.unisci" to s(3), "_hz" to s(5), "p.solid" to s(3), "o.liveFmt" to s(4), "theme" to s(FREE.getValue("theme")), "x.temi" to s(3), "x.chiedi" to s(3), "x.idle" to s(4),
            "inst" to s(3), "_rx" to s(60), "_rxl" to s(60), "_tu" to s(4), "_sb" to "1799999999999", "_rg" to s(60)) // _rg: regole dal pannello ([Regole.tell])
        fun obj(m: Map<String, String>) = m.entries.joinToString(",", "{", "}") { q + it.key + q + ":" + it.value }
        val body = linkedMapOf("code" to s(FREE.getValue("code")), "secret" to s(FREE.getValue("secret")), "state" to s(6), "title" to s(FREE.getValue("title")), "ch" to s(FREE.getValue("ch")),
            "chId" to s(FREE.getValue("chId")), "group" to s(0), "pl" to s(FREE.getValue("pl")), "prof" to s(FREE.getValue("prof")), "ver" to s(20), "ui" to s(0), "model" to s(80), "screen" to s(20),
            "net" to obj(net), "vpn" to s(3), "sdns" to s(6), "vis" to "false", "stats" to obj(stats), "upd" to obj(upd), "speed" to obj(speed), "kickAck" to "1799999999999", "cfg" to obj(cfg),
            "rcv" to s(FREE.getValue("rcv")), "sid" to s(16), "sq" to "9999999") // 4.1.29: quale apertura dell'app ([Sessione])
        // i nomi dei campi sono quelli dei sorgenti
        val pa = src("PlayerActivity.kt")
        assertEquals(stats.keys.sorted(), keys(cut(pa, "    private fun stats(): JSONObject? {", "\n    }\n")).sorted())
        val pn = src("Panel.kt"); val hb = cut(pn, "    fun heartbeat(", "\n    }\n")
        assertEquals((body.keys + net.keys).sorted(), (keys(hb) + keys(cut(pn, "    private fun JSONObject.segno(", "\n")) + listOf("code", "secret")).sorted())
        assertTrue(pn.contains("private fun auth(): JSONObject = JSONObject().put(\"code\", Store.code).put(\"secret\", Store.secret)"))
        val rm = src("Remote.kt")
        assertEquals(cfg.keys.sorted(), keys(cut(rm, "    fun snapshot(): JSONObject", "    /* ---------------- comandi")).sorted())
        assertEquals(upd.keys.sorted(), keys(cut(src("UpdState.kt"), "    fun json(): JSONObject?", "\n}")).sorted())
        assertEquals(speed.keys.sorted(), keys(cut(src("SpeedTest.kt"), "    fun publish(r: Result) {", "\n    }\n")).sorted())
        val all = obj(body).toByteArray(Charsets.UTF_8).size
        val without = obj(body.toMutableMap().also { it["stats"] = obj(stats.filterKeys { k -> k != "stallsOwn" && k != "stallsLeft" }) }).toByteArray(Charsets.UTF_8).size
        println("battito più lungo: $all byte (senza i due numeri nuovi $without); limite del pannello 4096")
        assertTrue("i due numeri nuovi pesano al massimo 40 byte", all - without in 1..40)
        assertTrue("battito di $all byte: oltre il limite del pannello", all <= 4096)
    }
}
