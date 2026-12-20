package com.kairos.xc

import org.json.JSONObject
import java.net.URL

object Portals {
    private const val BAD_MS = 30 * 60_000L
    private const val PROBE_MS = 6 * 60 * 60_000L

    private fun origin(value: String): String = try {
        Playlist.origin(URL(Playlist.fixUrl(value)))
    } catch (_: Exception) { "" }

    /** 6 dicembre 2026: schema + host + porta (prima senza schema: http:8080 e il suo gemello https sono due server diversi) */
    private fun hostKey(value: String): String = PortalCands.key(value)

    /**
     * Politica «niente chiaro» (6 dicembre 2026): finché vale true i server http restano e il gemello https:443 si
     * aggiunge in coda a quelli http:8080; se vale false restano SOLO gli https (vedi [PortalCands.complete]).
     * 3.5.0 (6 dicembre 2026, sera): vale false solo con «Solo https» dal pannello ([NetPolicy.httpsOnly]; in quel caso [origin]
     * passa già da [NetPolicy.fix] e i server arrivano qui in https). Di serie («auto») true: gli http restano e a ogni richiesta
     * Http va al gemello https se il server lo ha valido (memoria in [HttpsMemo]).
     */
    @Volatile var cleartextOk: () -> Boolean = { !NetPolicy.httpsOnly }

    /**
     * Server del pannello (host + alts) nel loro ordine. 3.5.2: in «auto» niente gemello https:443 fra le riserve (vedi
     * [PortalCands.complete]); con «Solo https» gli http diventano i loro gemelli https.
     */
    fun cands(p: Playlist): List<String> = PortalCands.complete(given(p), clear())

    private fun clear(): Boolean = try { cleartextOk() } catch (_: Throwable) { true }

    /** 3.5.2: scelta salvata che è un gemello https (da una 3.5.0/3.5.1): si scarta, si torna ai server del pannello */
    private fun choice(p: Playlist): String {
        val chosen = Store.portalChoice(p.id)
        if (PortalCands.staleTwin(given(p), chosen, clear())) { Store.setPortalChoice(p.id, ""); return "" }
        return chosen
    }

    /** solo i server scritti dal pannello */
    fun given(p: Playlist): List<String> {
        val main = p.host.ifBlank { p.url }
        return (listOf(main) + p.alts).mapNotNull { origin(it).takeIf { host -> host.isNotEmpty() } }.distinctBy(::hostKey)
    }

    fun host(p: Playlist): String {
        val candidates = cands(p)
        val main = candidates.firstOrNull().orEmpty()
        return when (p.mode) {
            "main" -> main
            "alt" -> candidates.getOrElse(1) { main }
            "rot" -> {
                val chosen = choice(p)
                if (candidates.any { it == chosen && !isBad(it) }) chosen
                else PortalRotation.firstHealthy(candidates, Store.code, ::isBad) ?: main
            }
            // 16 dicembre 2026: «Automatico» = il primo server che non è segnato giù, nell'ordine del pannello (il principale per primo).
            // Prima restava sulla scelta salvata anche quando il principale era tornato a funzionare (ROTAX giallo senza motivo)
            // 3.6.17: un server tornato dalla pausa di 30 minuti NON si riprende subito: prima PortalBack lo prova di nascosto
            // (player_api); finché non risponde si resta sulla riserva, così cambiando canale non si trova un server ancora fermo
            else -> candidates.firstOrNull { !isBad(it) && !waiting(it) } ?: candidates.firstOrNull { !isBad(it) } ?: main
        }
    }

    fun markBad(origin: String, ms: Long) {
        val normalized = this.origin(origin)
        if (normalized.isNotEmpty()) Store.setPortalBadUntil(normalized, System.currentTimeMillis() + ms)
    }

    fun isBad(origin: String): Boolean {
        val normalized = this.origin(origin)
        return normalized.isNotEmpty() && Store.portalBadUntil(normalized) > System.currentTimeMillis()
    }

    /** pausa di 30 minuti finita ma il server non è ancora stato riprovato (vedi [PortalBack]) */
    fun waiting(origin: String, now: Long = System.currentTimeMillis()): Boolean {
        val normalized = this.origin(origin)
        return normalized.isNotEmpty() && PortalBack.waiting(Store.portalBadUntil(normalized), now)
    }

    /** server riprovato e tornato buono: niente più pausa */
    fun clearBad(origin: String) {
        val normalized = this.origin(origin)
        if (normalized.isNotEmpty()) Store.setPortalBadUntil(normalized, 0L)
    }

    fun playingOrigin(p: Playlist, url: String): String = playingOrigin(cands(p), url)

    internal fun playingOrigin(candidates: List<String>, url: String): String {
        val urlOrigin = origin(url)
        if (urlOrigin.isEmpty()) return ""
        return candidates.firstOrNull { candidate ->
            hostKey(candidate) == hostKey(urlOrigin) &&
                url.startsWith(candidate, true) &&
                (url.length == candidate.length || url[candidate.length] in charArrayOf('/', '?', '#'))
        } ?: ""
    }

    fun rebase(p: Playlist, url: String): String =
        rebaseUrl(url, playingOrigin(p, url), host(p))

    internal fun rebaseUrl(url: String, old: String, current: String): String {
        if (old.isEmpty() || current.isEmpty() || hostKey(old) == hostKey(current) || !url.startsWith(old, true)) return url
        return current + url.substring(old.length)
    }

    /**
     * 3.5.2: server scelto per QUESTO canale dal passo «server» non salvato (avvio lento). Le versioni dello stesso canale
     * (passi «lighter»/«other», tune con variant) escono da Play.liveUrls col server principale: qui si riportano su [to].
     * Indirizzi non di un server candidato, o [to] vuoto, restano come sono.
     */
    fun keepOrigin(p: Playlist, urls: List<String>, to: String): List<String> = if (to.isEmpty()) urls else rebaseAll(urls, cands(p), to)

    internal fun rebaseAll(urls: List<String>, candidates: List<String>, to: String): List<String> {
        if (to.isEmpty()) return urls
        return urls.map { u -> val o = playingOrigin(candidates, u); if (o.isEmpty()) u else rebaseUrl(u, o, to) }
    }

    internal fun nextCandidate(candidates: List<String>, playing: String, bad: (String) -> Boolean): String? {
        if (candidates.size < 2) return null
        val current = candidates.indexOfFirst { hostKey(it) == hostKey(playing) }
        if (current < 0) return null
        return (1..candidates.size).asSequence()
            .map { candidates[(current + it) % candidates.size] }
            .firstOrNull { !bad(it) }
    }

    /**
     * [mark] = segnare giù per 30 minuti il server lasciato E salvare il nuovo come scelta della playlist (Store.setPortalChoice).
     * 3.5.2: per un avvio lento (vedi FixLadder.serverMarksBad) né l'uno né l'altro: il cambio vale solo per QUEL canale (il
     * lettore sposta i suoi indirizzi con [rebaseUrl]); gli altri canali, il pannello e le liste restano sul server di prima.
     */
    fun next(p: Playlist, playing: String = host(p), mark: Boolean = true): Pair<String, String>? {
        if (p.mode != "auto" && p.mode != "rot") return null
        val candidates = if (p.mode == "rot") PortalRotation.order(cands(p), Store.code) else cands(p)
        if (candidates.size < 2) return null
        val old = candidates.firstOrNull { hostKey(it) == hostKey(playing) } ?: return null
        if (mark) markBad(playing, BAD_MS)
        val next = nextCandidate(candidates, playing, ::isBad) ?: return null
        if (mark) Store.setPortalChoice(p.id, next)
        return old to next
    }

    fun name(p: Playlist, origin: String): String {
        val i = cands(p).indexOfFirst { hostKey(it) == hostKey(origin) }
        return when {
            i == 0 -> p.mainName
            i > 0 -> p.altNames.getOrNull(i - 1).orEmpty()
            else -> ""
        }
    }

    fun probe(pls: List<Playlist>) {
        if (App.viewing()) return // 4.1.24: nemmeno con l'anteprima accesa
        for (p in pls) {
            if (App.viewing() || (p.mode != "auto" && p.mode != "rot")) continue
            val candidates = cands(p)
            if (candidates.size < 2) continue
            val now = System.currentTimeMillis()
            if (now - Store.portalProbeAt(p.id) < PROBE_MS) continue
            val credentials = p.xt ?: continue
            val order = if (p.mode == "rot") PortalRotation.order(candidates, Store.code) else candidates
            val elapsedByCandidate = linkedMapOf<String, Long>()
            for (candidate in order) {
                if (App.viewing()) break
                if (isBad(candidate)) continue
                val started = System.nanoTime()
                try {
                    val url = "$candidate/player_api.php?username=${Playlist.enc(credentials.second)}&password=${Playlist.enc(credentials.third)}"
                    val response = Http.text(url, connectMs = 5_000, readMs = 8_000)
                    if (response.code != 200) continue
                    val info = JSONObject(response.text).optJSONObject("user_info") ?: continue
                    val auth = info.opt("auth") ?: continue
                    if (auth == false || auth.toString() == "0" || auth.toString().equals("false", true)) continue
                    val elapsed = (System.nanoTime() - started) / 1_000_000L
                    elapsedByCandidate[candidate] = elapsed
                    if (p.mode == "rot") break
                } catch (_: Exception) {}
            }
            Store.setPortalProbeAt(p.id, System.currentTimeMillis())
            PortalRotation.pickProbed(p.mode, order, elapsedByCandidate)?.let { Store.setPortalChoice(p.id, it) }
        }
    }
}

object PortalRotation {
    fun order(candidates: List<String>, deviceCode: String): List<String> {
        if (candidates.size < 2) return candidates
        var hash = 0x811C9DC5.toInt()
        deviceCode.forEach { hash = (hash xor it.code) * 0x01000193 }
        val offset = Math.floorMod(hash, candidates.size)
        return candidates.drop(offset) + candidates.take(offset)
    }

    fun firstHealthy(candidates: List<String>, deviceCode: String, bad: (String) -> Boolean): String? =
        order(candidates, deviceCode).firstOrNull { !bad(it) }

    /* 16 dicembre 2026 (il titolare: «perché rotax è giallo? il ponte spento, solo con kairos, con le altre app va»): in «Automatico»
       il controllo ogni 6 ore sceglieva il server PIÙ VELOCE, anche con il principale che andava: con una riserva salvata la TV ci
       passava e il ROTAX diventava giallo senza nessun guasto. Ora «Automatico» = il principale finché risponde, la riserva solo se
       il principale non va (in ordine). La rotazione resta com'era */
    fun pickProbed(mode: String, ordered: List<String>, elapsedByCandidate: Map<String, Long>): String? =
        ordered.firstOrNull { it in elapsedByCandidate }
}
