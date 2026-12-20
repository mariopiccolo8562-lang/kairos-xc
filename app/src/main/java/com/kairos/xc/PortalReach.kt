package com.kairos.xc

/**
 * Lista anche dai DNS di riserva (23 novembre 2026, il titolare: «tutte le app devono scaricare e caricare la lista anche con
 * la riserva»). Prima di scaricare le liste Xtream: il server in uso risponde davvero (JSON di player_api)? Se no (rete,
 * tempo scaduto, HTTP d'errore, pagina del gestore di rete) e un altro indirizzo della lista risponde, si segna giù per 30
 * minuti quello di prima e si usa l'altro: le liste (e poi i canali) arrivano da lì. Solo in automatico e rotativo, come il
 * cambio di server del lettore. Una linea scaduta o sbagliata risponde (con auth 0): non fa cambiare server. Se non risponde
 * nessuno (TV senza rete) non si segna niente.
 * 4.1.24: il server in uso si lascia solo se dice «no» due volte di fila; se è solo lento resta (vedi [Ans] e [pick]). Le prove di
 * nascosto partono solo fuori dalla visione (Pulse); dal lettore solo dopo [DENY_REPEAT] rifiuti di fila sullo stesso canale.
 */
object PortalReach {
    private const val BAD_MS = 30 * 60_000L

    /** risposta vera del server (non una pagina d'errore) */
    fun answers(code: Int, text: String): Boolean = code in 200..299 && text.trimStart().let { it.startsWith("{") || it.startsWith("[") }

    /** ordine in cui provare gli altri indirizzi, senza quello in uso */
    fun others(mode: String, cands: List<String>, current: String, code: String): List<String> {
        val order = if (mode == "rot") PortalRotation.order(cands, code) else cands
        return order.filter { !it.equals(current, true) }
    }

    /**
     * 4.1.24: che cosa ha risposto il server alla domanda «fai entrare?». Prima c'erano solo sì e no, e un server lento contava come no:
     * durante le partite player_api può essere lento, o rispondere una volta con una pagina d'errore, mentre i canali vanno benissimo,
     * e la XC lasciava il DNS buono per una riserva per mezz'ora. [SLOW] = il collegamento si è aperto ma la risposta non è arrivata
     * in tempo: il server c'è, non si segna giù.
     */
    enum class Ans { YES, NO, SLOW }

    /** [code] e [text] = la risposta; [err] = l'errore di rete, null se ha risposto */
    fun kind(code: Int, text: String, err: Throwable?): Ans = when {
        err == null -> if (answers(code, text)) Ans.YES else Ans.NO
        slow(err) -> Ans.SLOW
        else -> Ans.NO
    }

    /** tempo scaduto in lettura (collegamento aperto, risposta che non arriva). Il collegamento che non si apre proprio resta un «no» */
    fun slow(e: Throwable): Boolean = e is java.net.SocketTimeoutException && !(e.message ?: "").contains("connect", ignoreCase = true)

    /** pausa fra le due domande al server in uso */
    const val AGAIN_MS = 3_000L
    /** rifiuti di fila su un canale (401, 403, 451 prima dell'immagine) prima di chiedere al server se fa ancora entrare */
    const val DENY_REPEAT = 3
    fun repeated(denials: Int): Boolean = denials >= DENY_REPEAT

    /**
     * La regola, senza rete (PortalReachTest): riserva a cui passare, oppure null = si resta dove si è. Il server in uso [cur] si lascia
     * solo se dice «no» due volte di fila ([pause] fra le due): un «no» solo, o un server lento, non bastano. Poi la prima riserva di
     * [others] non in pausa ([bad]) che risponde «sì». [stop] = nel frattempo è cominciata una visione: si lascia perdere.
     */
    fun pick(cur: String, others: List<String>, probe: (String) -> Ans, pause: () -> Unit, stop: () -> Boolean = { false }, bad: (String) -> Boolean = { false }, slowIsNo: Boolean = false): String? {
        // [slowIsNo]: la TV non ha ancora nessuna lista di questo portale e lo scaricamento è appena fallito. Lì un server che accetta il
        // collegamento e poi resta muto (per esempio dietro un proxy con il server vero spento) conta come «no»: meglio la riserva che zero
        // canali. In tutti gli altri casi un server lento resta dov'è
        fun no(a: Ans) = a == Ans.NO || (slowIsNo && a == Ans.SLOW)
        if (!no(probe(cur)) || stop()) return null
        pause()
        if (stop() || !no(probe(cur))) return null
        for (c in others) {
            if (stop()) return null
            if (bad(c)) continue
            if (probe(c) == Ans.YES) return c
        }
        return null
    }

    /** true se ha cambiato server; [probe] = che cosa risponde il server (nei test si finge); [stop] vedi [pick] */
    fun ensure(p: Playlist, probe: (String) -> Ans = { h -> ask(p, h) }, why: String = "liste", stop: () -> Boolean = { false }, slowIsNo: Boolean = false): Boolean {
        if (p.mode != "auto" && p.mode != "rot") return false
        if (p.xt == null) return false
        val cands = Portals.cands(p)
        if (cands.size < 2) return false
        val cur = Portals.host(p)
        val to = pick(cur, others(p.mode, cands, cur, Store.code), probe, { try { Thread.sleep(AGAIN_MS) } catch (_: InterruptedException) {} }, stop, { Portals.isBad(it) }, slowIsNo) ?: return false
        Portals.markBad(cur, BAD_MS)
        Store.setPortalChoice(p.id, to)
        note(p.id, why)
        return true
    }

    /**
     * 16 dicembre 2026 (il titolare: Betty, «il dns che aveva funziona, ora ho messo un indirizzo nuovo e va: perché?»; poi «lo
     * devi preparare… vedi se serve aggiungere altro»). Il server del DNS in uso può rispondere «vietato» (403) a una sola casa
     * mentre agli altri risponde: le liste restavano quelle in memoria e il controllo qui sopra partiva solo scaricandole, quindi
     * all'apertura nessuno se ne accorgeva e i canali restavano neri. Ora all'apertura dell'app (fuori visione) si chiede al server
     * in uso se fa entrare, al massimo una volta ogni 10 minuti per lista; se no e un DNS di riserva sì, si passa a quello.
     * Una richiesta piccola (player_api), solo in automatico e rotativo, solo con almeno un DNS di riserva.
     */
    private const val OPEN_EVERY_MS = 10 * 60_000L
    private val openAt = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** controllo all'apertura: true se almeno una lista ha cambiato DNS */
    fun onOpen(
        pls: List<Playlist>, now: Long = System.currentTimeMillis(), check: (Playlist) -> Boolean = { ensure(it, why = "apertura") },
        eligible: (Playlist) -> Boolean = { (it.mode == "auto" || it.mode == "rot") && it.xt != null && Portals.cands(it).size >= 2 },
    ): Boolean {
        var any = false
        for (p in pls) {
            if (!eligible(p)) continue
            if (now - (openAt[p.id] ?: 0L) < OPEN_EVERY_MS) continue
            openAt[p.id] = now
            if (try { check(p) } catch (_: Throwable) { false }) any = true
        }
        return any
    }

    /**
     * «ROTAX visibile» (16 dicembre 2026, il titolare: «non puoi fare un qualcosa che io veda dal pannello che i dns girano e sono
     * attivi in rotax?»). Nel battito (Remote.snapshot) l'app dice per ogni lista Xtream quale DNS sta usando: «id:indice/quanti/modo»
     * (indice 0 = il principale, 1 = la prima riserva…; -1 = nessuno dei DNS del pannello) e l'ultimo cambio con il motivo.
     * Nessun indirizzo: il pannello sa già quali sono. Al massimo 60 caratteri ciascuno (il pannello taglia lì).
     */
    fun report(pls: List<Playlist> = K.active(), cands: (Playlist) -> List<String> = { Portals.cands(it) }, host: (Playlist) -> String = { Portals.host(it) }): String =
        pls.filter { it.isXtream }.take(2).joinToString(";") { p ->
            val c = cands(p); val h = host(p)
            val i = c.indexOfFirst { PortalCands.key(it) == PortalCands.key(h) }
            "${p.id.take(14)}:$i/${c.size}/${p.mode.take(4)}"
        }.take(60)

    /** ultimo cambio di DNS: «secondi|motivo|id lista» (motivi: liste, apertura, vietato, canale) */
    fun note(plId: String, why: String, now: Long = System.currentTimeMillis()) {
        try { Store.rotaxLast = "${now / 1000}|${why.take(10)}|${plId.take(14)}" } catch (_: Throwable) {}
    }

    /** il DNS [host] fa entrare questa lista? (usato da [PortalBack]) */
    fun answersFor(p: Playlist, host: String): Boolean = ask(p, host) == Ans.YES

    private fun ask(p: Playlist, host: String): Ans {
        val x = p.xt ?: return Ans.YES
        return try {
            val r = Http.text("$host/player_api.php?username=${Playlist.enc(x.second)}&password=${Playlist.enc(x.third)}", connectMs = 7_000, readMs = 12_000)
            kind(r.code, r.text, null)
        } catch (e: Exception) { kind(0, "", e) }
    }
}

/**
 * «Prova di nascosto prima di tornare» (16 dicembre 2026, il titolare: «Sì, preparala»; regola n. 1: niente rotellina).
 * Un DNS che non andava resta in pausa 30 minuti. Prima della 3.6.17, finita la pausa la XC ci tornava subito: se era ancora
 * fermo, il primo canale aperto partiva in ritardo (il lettore doveva ripassare alla riserva). Ora, finita la pausa, il DNS è
 * «da riprovare»: ad ogni battito (anche durante la visione: una richiesta piccola, player_api) si prova il primo DNS da
 * riprovare che viene PRIMA di quello in uso. Risponde → torna buono e il prossimo canale usa lui; non risponde → altri 30 minuti.
 * Il canale che si sta guardando non si tocca mai. Solo in «Automatico».
 */
object PortalBack {
    private const val BAD_MS = 30 * 60_000L

    /** [until] = fine della pausa salvata (0 = mai in pausa o già riprovato) */
    fun waiting(until: Long, now: Long): Boolean = until in 1..now

    /** DNS da riprovare, nell'ordine del pannello, fino a quello in uso compreso */
    fun due(cands: List<String>, current: String, until: (String) -> Long, now: Long): List<String> {
        val i = cands.indexOfFirst { PortalCands.key(it) == PortalCands.key(current) }
        val upTo = if (i < 0) cands else cands.take(i + 1)
        return upTo.filter { waiting(until(it), now) }
    }

    /** un giro: al massimo una prova per lista. [probe] = il DNS fa entrare? Restituisce quanti DNS sono tornati buoni */
    fun tick(
        pls: List<Playlist> = K.active(), now: Long = System.currentTimeMillis(),
        probe: (Playlist, String) -> Boolean = { p, h -> PortalReach.answersFor(p, h) },
        cands: (Playlist) -> List<String> = { Portals.cands(it) },
        host: (Playlist) -> String = { Portals.host(it) },
        until: (String) -> Long = { Store.portalBadUntil(it) },
        ok: (String) -> Unit = { Portals.clearBad(it) },
        again: (String) -> Unit = { Portals.markBad(it, BAD_MS) },
        eligible: (Playlist) -> Boolean = { it.mode == "auto" && it.xt != null },
    ): Int {
        var back = 0
        for (p in pls) {
            if (!eligible(p)) continue
            val c = cands(p)
            if (c.size < 2) continue
            val first = due(c, host(p), until, now).firstOrNull() ?: continue
            if (try { probe(p, first) } catch (_: Throwable) { false }) { ok(first); back++ } else again(first)
        }
        return back
    }
}
