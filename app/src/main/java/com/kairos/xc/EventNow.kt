package com.kairos.xc

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * «Eventi ora» nella Home (30 novembre 2026, il titolare: «aggiungiamo ad xc eventi ora?» — fra le proposte ha scelto la
 * riga nella Home: le partite in corso, con risultato e minuto, e le prossime, in vista senza entrare; OK = «Dove vederla»).
 *
 * Qui ci sono solo i conti (quali eventi, come scriverli, ogni quanto rileggerli): niente Android, così si provano da soli
 * (EventNowTest). La riga la disegna HomeActivity ed è di solo testo: niente loghi né immagini, perché XC gira anche sulle
 * chiavette con poca memoria. Gli eventi sono gli stessi della schermata Eventi ([Events], al più 30, dal pannello).
 */
object EventNow {
    /** quanti eventi stanno nella riga */
    const val MAX = 3
    /** un evento non «in corso» partito da più di due ore e mezza non si mostra più */
    private const val BEFORE_MS = 150 * 60_000L
    /** come la schermata Eventi: in corso e nelle prossime 36 ore */
    private const val AHEAD_MS = 36 * 3600_000L
    /** con un evento in corso si rilegge ogni 2 minuti (minuto e risultato cambiano), altrimenti ogni 5 */
    const val LIVE_MS = 2 * 60_000L
    const val CALM_MS = 5 * 60_000L
    /** Home lasciata accesa senza toccare il telecomando: dopo 15 minuti non si rilegge più (niente richieste al pannello a vuoto) */
    const val IDLE_MS = 15 * 60_000L

    /** una voce della riga: [lead] è il minuto («67'») o l'orario («21:00»), [text] le squadre o la gara */
    class Chip(val live: Boolean, val lead: String, val text: String) {
        /** la scritta intera, letta ad alta voce da chi usa la lettura dello schermo */
        val full: String get() = (if (live) "In corso, " else "") + lead + ", " + text
    }

    /** gli eventi della riga: prima quelli in corso, poi i prossimi; dentro ogni gruppo resta l'ordine del pannello (per orario) */
    fun pick(all: List<SportEvent>, now: Long, max: Int = MAX): List<SportEvent> =
        all.filter { it.live || (it.start > now - BEFORE_MS && it.start < now + AHEAD_MS) }
            .sortedBy { !it.live } // ordinamento stabile: non rimescola dentro i due gruppi
            .take(max)

    fun chip(e: SportEvent, now: Long, zone: TimeZone = TimeZone.getDefault()): Chip =
        if (e.live) Chip(true, e.clock.trim().take(14).ifEmpty { "LIVE" }, liveText(e))
        else Chip(false, time(e.start, now, zone), names(e))

    /** «21:00» se è oggi; «dom 21:00» se è un altro giorno */
    fun time(start: Long, now: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val a = Calendar.getInstance(zone).apply { timeInMillis = start }
        val b = Calendar.getInstance(zone).apply { timeInMillis = now }
        val today = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
        return SimpleDateFormat(if (today) "HH:mm" else "EEE HH:mm", Locale.ITALY).apply { timeZone = zone }.format(Date(start))
    }

    /** «Inter – Milan», oppure il nome della gara («GP del Qatar · Gara») */
    fun names(e: SportEvent): String = when {
        e.home != null && e.away != null -> "${e.home.name} – ${e.away.name}"
        e.gp.isNotEmpty() -> e.gp + if (e.session.isNotEmpty()) " · ${e.session}" else ""
        else -> e.title.ifEmpty { e.league }
    }

    /** in corso: il risultato sta in mezzo ai nomi («Inter 2-1 Milan»), così resta in vista anche se un nome lungo viene tagliato */
    private fun liveText(e: SportEvent): String {
        val h = e.home
        val a = e.away
        if (h == null || a == null) return names(e)
        if (h.score.isNotEmpty() && a.score.isNotEmpty()) return "${h.name} ${h.score}-${a.score} ${a.name}"
        // tennis: i giochi di ogni set («6-4 3-2»)
        val sets = h.sets.zip(a.sets).joinToString(" ") { "${it.first}-${it.second}" }
        return if (sets.isEmpty()) names(e) else "${h.name} – ${a.name}  $sets"
    }

    /** fra quanto rileggere gli eventi mentre la Home è in vista; 0 = basta, finché non si tocca un tasto */
    fun nextRefreshMs(anyLive: Boolean, idleMs: Long): Long = when {
        idleMs >= IDLE_MS -> 0L
        anyLive -> LIVE_MS
        else -> CALM_MS
    }

    /** eventi letti da più di 20 minuti non si mostrano: un «67'» fermo da un'ora sarebbe sbagliato (0 = mai letti) */
    const val STALE_MS = 20 * 60_000L
    fun stale(fetchedAt: Long, now: Long): Boolean = fetchedAt <= 0L || now - fetchedAt > STALE_MS

    /** la riga ci sta fra i cerchi e i pulsanti in basso? (misure in dp: sui telefoni in orizzontale no, e lì resta l'icona EVENTI)
        [circleBottom] = bordo basso del cerchio che si vede; [rowTop] = dove comincerebbe la riga */
    fun fits(circleBottom: Float, rowTop: Float): Boolean = rowTop - circleBottom >= 12f
}
