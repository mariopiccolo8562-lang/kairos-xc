package com.kairos.xc

import android.util.Base64
import android.util.LruCache
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

class Prog(val title: String, val desc: String, val start: Long, val end: Long) {
    fun progress(now: Long = System.currentTimeMillis()): Int =
        if (end <= start) 0 else (((now - start) * 100) / (end - start)).toInt().coerceIn(0, 100)
}

/**
 * Guida TV a tre livelli (da Kairos XC 3.4.11, come in KAIROS Ultimate):
 *  1. la risposta breve del server per il canale che stai guardando o selezionando (get_short_epg), in memoria 10 minuti;
 *  2. la guida XMLTV del server (xmltv.php), letta in sottofondo e tenuta nell'archivio: copre i canali senza risposta breve;
 *  3. una guida XMLTV esterna, se il cliente ne ha messa una in Impostazioni: riempie i buchi rimasti.
 * La lettura XMLTV non parte mai durante la visione, un caricamento delle liste o con poca memoria, e ha un tetto di programmi.
 */
object Epg {
    private class Entry(val t: Long, val list: List<Prog>)
    private val shortCache = LruCache<String, Entry>(if (App.lite) 120 else 400)
    private val storeCache = LruCache<String, Entry>(if (App.lite) 96 else 256)
    private val rowCache = LruCache<String, Entry>(if (App.lite) 1_500 else 4_000)
    private val scheduleLock = Any()
    private val worker = ScheduledThreadPoolExecutor(1) { r ->
        Thread(r, "kx-epg").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    }
    @Volatile private var pending: List<Playlist>? = null
    private var queued = false
    private var failedSignature = ""
    private var retryAt = 0L
    @Volatile private var prefetchAt = 0L

    private const val CACHE_MS = 10 * 60_000L
    private const val BUILD_MS = 8 * 60 * 60_000L
    /* 4.1.25 (22 dicembre 2026; il titolare: «i titoli degli EPG non escono subito ma devi andare sul canale e a tanti non si vedono proprio»).
       La lista dei canali mostra solo i titoli già in memoria ([rowCache]). Prima in memoria c'era il solo programma in onda nel momento
       della lettura, buono per 5 minuti: dopo spariva, e tornava solo andando sul canale (che lo chiede al fornitore). E la memoria teneva
       al massimo 4.000 canali: con liste più grandi gli altri restavano senza titolo. Ora si leggono dal database dell'app (nessuna richiesta
       al fornitore) i programmi delle prossime [WARM_AHEAD_S] ore, fino a [WARM_PER_CH] per canale, restano buoni [ROW_MS] e la memoria
       si allarga quanto la lista; la lettura si rifà quando si apre la lista dei canali ([warm]) */
    private const val ROW_MS = 3 * 60 * 60_000L
    private const val WARM_AHEAD_S = 3 * 60 * 60L
    private const val WARM_PER_CH = 4
    private const val BATCH = 500

    /* ---- Guida TV di riserva (dalla KAIROS HEAVY, 21 novembre 2026: il titolare, «gli epg non vanno a tutti i canali… puoi
       prenderli altrove oltre che alla sorgente del fornitore?») ----
       Due guide pubbliche italiane in formato XMLTV. Servono solo ai canali rimasti SENZA programmi dopo le guide del
       fornitore (si riconoscono dal nome del canale); la seconda si scarica solo se la prima non risponde. Parte anche quando
       la guida del fornitore non si scarica. Dal pannello: voce «Guida TV di riserva» («epg2»), accesa di serie. */
    private fun backupUrls(): List<String> =
        // saltata solo con «Leggerissima»: la lettura è a flusso, con un tetto di programmi, e si ferma da sola quando Android
        // chiede memoria (con «!App.lite» molte Fire Stick sarebbero rimaste senza)
        if (!App.max && Remote.player("epg2", "on") != "off") Riserva.GUIDE.map { NetPolicy.fix(it) } else emptyList()

    private var backupQueued = false
    private var backupTries = 0

    /** la guida di riserva è un lavoro a parte, DOPO quella del fornitore: se viene interrotta non rovina niente */
    private fun scheduleBackup(pls: List<Playlist>, delayMs: Long) {
        if (pls.isEmpty() || backupUrls().isEmpty()) return
        synchronized(scheduleLock) { if (backupQueued) return; backupQueued = true }
        try { worker.schedule({ runBackup(pls) }, delayMs, TimeUnit.MILLISECONDS) } catch (_: Throwable) { synchronized(scheduleLock) { backupQueued = false } }
    }

    private fun runBackup(pls: List<Playlist>) {
        synchronized(scheduleLock) { backupQueued = false }
        val urls = backupUrls()
        if (urls.isEmpty()) return
        val ids = pls.map { it.id }
        if (K.activeIds().toSet() != ids.toSet()) return
        // una volta per ogni guida del fornitore costruita (o ogni 8 ore se il fornitore non ne ha)
        // 4.1.27: «:r» = nel database c'è solo la riserva; appena succede (e la prima volta dopo l'aggiornamento) si rilegge senza aspettare le 8 ore
        val key = Store.epgSourceSig + ":" + Store.epgBuiltAt + if (EpgRows.onlyReserve(System.currentTimeMillis() / 1000L, Store.epgBuiltAt / 1000L)) ":r" else ""
        val sp = App.I.getSharedPreferences("epg2", android.content.Context.MODE_PRIVATE)
        if (sp.getString("epg2Key", "") == key && System.currentTimeMillis() - sp.getLong("epg2At", 0L) in 0 until BUILD_MS) return
        if (deferMs() > 0L) { scheduleBackup(pls, 120_000L); return }
        when (try { buildBackup(ids, urls) } catch (_: Throwable) { BuildResult.FAILED }) {
            BuildResult.DONE -> {
                backupTries = 0
                sp.edit().putString("epg2Key", key).putLong("epg2At", System.currentTimeMillis()).apply()
                storeCache.evictAll()
                // 4.1.27: i titoli della lista si rileggono subito, con dentro i canali appena coperti (prima si cancellavano e basta)
                prefetchAt = 0L
                prefetchCurrent(pls)
            }
            // visione iniziata nel frattempo: si riprova più tardi, la guida del fornitore resta com'è
            BuildResult.ABORTED -> scheduleBackup(pls, 120_000L)
            // nessuna delle due guide di riserva ha risposto: tre nuovi tentativi, uno ogni mezz'ora
            BuildResult.FAILED -> if (++backupTries <= 3) scheduleBackup(pls, 30 * 60_000L)
        }
    }

    /**
     * Legge la prima guida di riserva che risponde e aggiunge i programmi SOLO ai canali che non ne hanno (riconosciuti
     * dall'ID o dal nome). Passa da «prog_stage»: nella guida vera entra tutto insieme alla fine, o niente.
     * 4.1.27: «non ne hanno» = non ne hanno più da vedere ([EpgRows.coveredAfter]). Prima contavano anche quelli già finiti.
     */
    private fun buildBackup(ids: List<String>, urls: List<String>): BuildResult {
        fun busy() = App.memTight || App.isPlayer(App.top) || Players.previewing || Sync.running
        if (busy()) return BuildResult.ABORTED
        if (Net.type() == "none") return BuildResult.FAILED
        val channels = Db.epgChannels(ids)
        if (channels.isEmpty()) return BuildResult.DONE
        val idMap = HashMap<String, MutableSet<String>>()
        val nameMap = HashMap<String, MutableSet<String>>()
        for (channel in channels) {
            val epgId = channel.epg.trim().lowercase(java.util.Locale.ROOT)
            val nameKey = EpgName.key(channel.name)
            val key = when {
                epgId.isNotEmpty() -> "id:$epgId"
                nameKey.isNotEmpty() -> "n:$nameKey"
                else -> ""
            }
            if (epgId.isNotEmpty()) idMap.getOrPut(epgId) { LinkedHashSet() }.add(key)
            if (nameKey.isNotEmpty()) nameMap.getOrPut(nameKey) { LinkedHashSet() }.add(key)
        }
        val index = XmltvIndex(idMap, nameMap)
        val db = Db.w
        val now = System.currentTimeMillis() / 1000L
        // canali che hanno già la guida del fornitore (o la riserva letta da poco): non si toccano
        val covered = HashSet<String>()
        db.rawQuery("SELECT DISTINCT ch FROM prog WHERE stop > ?", arrayOf(EpgRows.coveredAfter(now, Store.epgBuiltAt / 1000L).toString()))
            .use { c -> while (c.moveToNext()) covered.add(c.getString(0) ?: "") }
        var inserted = 0
        var loaded = false
        fun clearStage() { try { db.delete("prog_stage", null, null) } catch (_: Throwable) {} }
        clearStage()
        val insert = db.compileStatement("INSERT OR IGNORE INTO prog_stage(ch, start, stop, title, descr) VALUES(?,?,?,?,?)")
        try {
            for (url in urls) {
                if (busy() || K.activeIds().toSet() != ids.toSet()) { clearStage(); return BuildResult.ABORTED }
                // uno nuovo per ogni guida: se la prima si rompe a metà quello che aveva dato si butta, e la seconda deve poterlo ridare tutto
                val limiter = XmltvLimiter(perChannel = 60, total = 16_000, nearUntil = now + EpgRows.NEAR_S, nearTotal = EpgRows.nearTotal(App.lite || App.memTight))
                limiter.seal(covered)
                var inTransaction = false
                var batch = 0
                val connection = try { Http.open(url, connectMs = 12_000, readMs = 20_000) } catch (_: Throwable) { continue }
                try {
                    if (connection.responseCode != 200) continue
                    var checks = 0
                    XmltvParser.parse(
                        Http.stream(connection),
                        android.util.Xml.newPullParser(),
                        index,
                        now - 2 * 3600L,
                        now + 24 * 3600L,
                        stopAtLimit = { limiter.full },
                        shouldAbort = { checks++; busy() || (checks % 128 == 0 && K.activeIds().toSet() != ids.toSet()) },
                    ) { programme ->
                        if (!limiter.accept(programme.channel, programme.start)) return@parse
                        if (!inTransaction) { db.beginTransactionNonExclusive(); inTransaction = true }
                        insert.clearBindings()
                        insert.bindString(1, programme.channel)
                        insert.bindLong(2, programme.start)
                        insert.bindLong(3, programme.stop)
                        insert.bindString(4, programme.title)
                        insert.bindString(5, programme.description)
                        if (insert.executeInsert() >= 0L) { inserted++; batch++ }
                        if (batch >= BATCH) { db.setTransactionSuccessful(); db.endTransaction(); inTransaction = false; batch = 0 }
                    }
                    if (inTransaction) { db.setTransactionSuccessful(); db.endTransaction(); inTransaction = false }
                    loaded = true
                } catch (_: XmltvAborted) {
                    if (inTransaction) { try { db.endTransaction() } catch (_: Throwable) {}; inTransaction = false }
                    clearStage()
                    return BuildResult.ABORTED
                } catch (_: Throwable) {
                    // questa guida si è rotta a metà: si butta quello che aveva dato e si prova l'altra
                    if (inTransaction) { try { db.endTransaction() } catch (_: Throwable) {}; inTransaction = false }
                    clearStage()
                    inserted = 0
                } finally { try { connection.disconnect() } catch (_: Throwable) {} }
                if (loaded) break
            }
        } finally { try { insert.close() } catch (_: Throwable) {} }
        if (!loaded) { clearStage(); return BuildResult.FAILED }
        if (busy()) { clearStage(); return BuildResult.ABORTED }
        if (inserted > 0) {
            db.beginTransactionNonExclusive()
            try {
                // i programmi vecchi dei canali appena letti si sostituiscono (la tabella non ha una chiave: se no uscirebbero doppi)
                db.execSQL("DELETE FROM prog WHERE ch IN (SELECT ch FROM prog_stage)")
                db.execSQL("INSERT OR IGNORE INTO prog(ch, start, stop, title, descr) SELECT ch, start, stop, title, descr FROM prog_stage")
                db.delete("prog_stage", null, null)
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
        }
        return BuildResult.DONE
    }


    fun channelKeys(epg: String, name: String): List<String> = buildList(2) {
        epg.trim().lowercase(java.util.Locale.ROOT).takeIf { it.isNotEmpty() }?.let { add("id:$it") }
        EpgName.key(name).takeIf { it.isNotEmpty() }?.let { add("n:$it") }
    }

    private fun shortKey(p: Playlist, sid: String) = p.id + ":" + sid
    private fun storeKey(epg: String, name: String): String = channelKeys(epg, name).joinToString("|")
    private fun liveAfterNow(list: List<Prog>, limit: Int): List<Prog> {
        val now = System.currentTimeMillis()
        return list.asSequence().filter { it.end > now }.take(limit.coerceIn(1, 60)).toList()
    }

    fun shortCached(p: Playlist?, sid: String, limit: Int = 4): List<Prog>? {
        if (p == null || sid.isEmpty()) return null
        val e = shortCache.get(shortKey(p, sid)) ?: return null
        if (System.currentTimeMillis() - e.t > CACHE_MS) return null
        return liveAfterNow(e.list, limit)
    }

    /** il programma in onda adesso, da quello che è già in memoria (niente rete né database): la risposta breve del fornitore, poi i titoli
     *  della lista ([rowCache]), poi la guida letta da poco per quel canale. Per le righe della lista e per il cerchio LIVE della Home.
     *  4.1.27: solo un programma già cominciato ([EpgRows.onAir]); prima, con un buco nella guida, usciva quello dopo come se fosse in onda */
    fun now(p: Playlist?, sid: String, epg: String, name: String): Prog? {
        val now = System.currentTimeMillis()
        val key = storeKey(epg, name)
        return EpgRows.onAir(
            now,
            shortCached(p, sid),
            if (key.isEmpty()) null else rowCache.get(key)?.takeIf { now - it.t <= ROW_MS }?.list,
            if (key.isEmpty()) null else storeCache.get(key)?.takeIf { now - it.t <= 60_000L }?.list,
        )
    }

    /** c'è una guida nel database dell'app: quella del fornitore o quella di riserva. 4.1.27: prima contava solo la prima, e chi ha un
     *  fornitore senza guida non vedeva i titoli della riserva, anche se erano già stati letti */
    fun ready(): Boolean = Store.epgBuiltAt > 0L ||
        App.I.getSharedPreferences("epg2", android.content.Context.MODE_PRIVATE).getLong("epg2At", 0L) > 0L

    fun clearCaches() {
        shortCache.evictAll()
        storeCache.evictAll()
        rowCache.evictAll()
    }

    /** programmi da adesso in poi: la risposta breve resta prioritaria, XMLTV copre la guida mancante */
    fun get(p: Playlist?, sid: String, limit: Int = 4, epg: String = "", name: String = ""): List<Prog> {
        if (p != null && sid.isNotEmpty()) {
            val cached = shortCached(p, sid, limit)
            if (!cached.isNullOrEmpty()) return cached
            val entry = shortCache.get(shortKey(p, sid))
            if (entry == null || System.currentTimeMillis() - entry.t > CACHE_MS) {
                val url = p.api("get_short_epg", "&stream_id=$sid&limit=${limit.coerceIn(1, 60)}")
                if (url != null) {
                    val items = try {
                        val response = Http.text(url, connectMs = 10_000, readMs = 15_000)
                        if (response.code == 200) parse(response.text) else emptyList()
                    } catch (_: Exception) { emptyList() }
                    shortCache.put(shortKey(p, sid), Entry(System.currentTimeMillis(), items))
                    liveAfterNow(items, limit).takeIf { it.isNotEmpty() }?.let { return it }
                }
            }
        }
        return xmltvCached(epg, name, limit)
    }

    /* ---- 4.1.24: la guida del canale selezionato, una richiesta alla volta ----
       Prima ogni canale toccato dal cursore chiedeva la sua guida al fornitore (get_short_epg, fino a 10 + 15 secondi) sui due thread
       di [net], gli stessi da cui partiva l'anteprima. Ora: un thread suo; una richiesta alla volta e solo l'ultima ([Turno]); quella
       in viaggio si lascia se il cursore si sposta; al massimo [ASK_MS] per collegarsi e altrettanti per leggere; nessuna richiesta
       parte mentre un canale si sta aprendo ([Players.isOpening]). Quello che c'è già in memoria o nell'archivio arriva subito. */
    private class Ask(val p: Playlist?, val sid: String, val limit: Int, val epg: String, val name: String, val done: (List<Prog>) -> Unit)
    private val asks = Turno<Ask>()
    private val asker = ScheduledThreadPoolExecutor(1) { r ->
        Thread(r, "kx-guida").apply { isDaemon = true; priority = Thread.MIN_PRIORITY + 1 }
    }
    private val asking = java.util.concurrent.atomic.AtomicBoolean(false)
    /** la richiesta in viaggio: il suo numero ([Turno]) e il collegamento, tenuto da quando viene creato (seconda verifica: prima solo da
     *  quando la risposta cominciava ad arrivare, e una richiesta ferma ad aspettare un server lento non si poteva lasciare) */
    @Volatile private var flying: Pair<Int, java.net.HttpURLConnection>? = null
    private const val ASK_MS = 4_000
    /** una richiesta fallita (server lento) si riprova dopo due minuti, non dieci */
    private const val FAIL_MS = 2 * 60_000L
    private const val HOLD_MS = 400L

    /** guida del canale su cui sta il cursore (o che si sta guardando): [done] arriva sul thread principale, e solo se nel frattempo
     *  non è stata chiesta un'altra guida */
    fun ask(p: Playlist?, sid: String, limit: Int, epg: String, name: String, done: (List<Prog>) -> Unit) {
        asks.ask(Ask(p, sid, limit, epg, name, done))
        cut()
        wake()
    }

    /** il cursore si è spostato: la richiesta in attesa e quella in viaggio non servono più */
    fun drop() { asks.drop(); cut() }

    /** chiude il collegamento della richiesta in viaggio, se non serve più (mai dal thread principale). Vale anche mentre si sta ancora
     *  collegando o aspetta la risposta: lì un fornitore lento tiene la richiesta più a lungo */
    private fun cut() {
        val f = flying ?: return
        if (asks.fresh(f.first)) return // è già quella del canale nuovo
        flying = null
        bg { try { f.second.disconnect() } catch (_: Throwable) {} }
    }

    private fun wake() {
        if (asking.compareAndSet(false, true)) try { asker.execute { pump() } } catch (_: Throwable) { asking.set(false) }
    }

    private fun pump() {
        while (true) {
            val next = asks.peek()
            if (next == null) {
                asking.set(false)
                if (asks.peek() != null && asking.compareAndSet(false, true)) continue // arrivata proprio adesso
                return
            }
            // un canale si sta aprendo: al fornitore adesso non si chiede niente, si riguarda fra poco
            if (needsNet(next) && Players.isOpening()) {
                try { asker.schedule({ pump() }, HOLD_MS, TimeUnit.MILLISECONDS) } catch (_: Throwable) { asking.set(false) }
                return
            }
            val job = asks.take() ?: continue
            val list = try { answer(job.first, job.second) } catch (_: Throwable) { null }
            if (list != null) ui { if (asks.fresh(job.first)) job.second.done(list) }
        }
    }

    private fun shortFresh(p: Playlist, sid: String): Boolean {
        val e = shortCache.get(shortKey(p, sid)) ?: return false
        return System.currentTimeMillis() - e.t <= CACHE_MS
    }

    private fun needsNet(a: Ask): Boolean = a.p != null && a.sid.isNotEmpty() && !shortFresh(a.p, a.sid)

    /** quello che c'è già, senza rete: la risposta breve in memoria, altrimenti la guida XMLTV dell'archivio */
    private fun local(p: Playlist?, sid: String, limit: Int, epg: String, name: String): List<Prog> {
        val short = shortCached(p, sid, limit)
        return if (!short.isNullOrEmpty()) short else xmltvCached(epg, name, limit)
    }

    /** null = richiesta lasciata a metà (il cursore si è spostato): niente in memoria, la prossima volta si richiede */
    private fun answer(n: Int, a: Ask): List<Prog>? {
        val p = a.p
        if (p != null && a.sid.isNotEmpty() && !shortFresh(p, a.sid)) {
            val url = p.api("get_short_epg", "&stream_id=${a.sid}&limit=${a.limit.coerceIn(1, 60)}")
            if (url != null) {
                var items: List<Prog> = emptyList()
                var failed = false
                try {
                    // ogni collegamento di questa richiesta si tiene da quando nasce; se intanto il cursore si è spostato non parte nemmeno
                    val c = Http.open(url, connectMs = ASK_MS, readMs = ASK_MS, seen = { x -> if (!asks.fresh(n)) throw java.io.IOException("guida non più richiesta"); flying = n to x })
                    try {
                        if (!asks.fresh(n)) return null
                        val body = Capped(Http.stream(c), 2L * 1024 * 1024).bufferedReader(Charsets.UTF_8).use { it.readText() }
                        if (c.responseCode == 200) items = parse(body)
                    } finally {
                        flying = null
                        try { c.disconnect() } catch (_: Throwable) {}
                    }
                } catch (_: Exception) { failed = true; flying = null }
                if (!asks.fresh(n)) return null
                val now = System.currentTimeMillis()
                shortCache.put(shortKey(p, a.sid), Entry(if (failed) now - CACHE_MS + FAIL_MS else now, items))
            }
        }
        return local(p, a.sid, a.limit, a.epg, a.name)
    }

    fun fromXmltv(epg: String, name: String, fromSeconds: Long, toSeconds: Long, limit: Int = 120): List<Prog> {
        val keys = channelKeys(epg, name)
        if (keys.isEmpty()) return emptyList()
        val shift = EpgShift.seconds(Remote.player("o.epgShift", "0"))
        val out = LinkedHashMap<Long, Prog>()
        Db.scanProgrammes(keys, fromSeconds - shift, toSeconds - shift, limit.coerceIn(1, 240)) { row ->
            val item = Prog(row.title, row.description, (row.start + shift) * 1000L, (row.stop + shift) * 1000L)
            if (!out.containsKey(item.start)) out[item.start] = item
            out.size < limit
        }
        return out.values.sortedBy { it.start }
    }

    private fun xmltvCached(epg: String, name: String, limit: Int): List<Prog> {
        val keys = channelKeys(epg, name)
        if (keys.isEmpty()) return emptyList()
        val cacheKey = keys.joinToString("|")
        val now = System.currentTimeMillis()
        storeCache.get(cacheKey)?.takeIf { now - it.t <= 60_000L }?.let { return liveAfterNow(it.list, limit) }
        val nowSeconds = now / 1000L
        val ahead = if (App.lite || App.memTight) 12L else 24L
        val list = fromXmltv(epg, name, nowSeconds - 2 * 3600L, nowSeconds + ahead * 3600L, 120)
        storeCache.put(cacheKey, Entry(now, list))
        return liveAfterNow(list, limit)
    }

    private fun parse(t: String): List<Prog> {
        val a = try { JSONObject(t).optJSONArray("epg_listings") } catch (_: Exception) { null } ?: return emptyList()
        val out = ArrayList<Prog>()
        val shift = EpgShift.millis(Remote.player("o.epgShift", "0"))
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val s = o.optString("start_timestamp").toLongOrNull()?.times(1000) ?: continue
            val e = (o.optString("stop_timestamp").ifEmpty { o.optString("end_timestamp") }).toLongOrNull()?.times(1000) ?: continue
            out.add(Prog(b64(o.optString("title")), b64(o.optString("description")), s + shift, e + shift))
        }
        return out.sortedBy { it.start }
    }

    private fun b64(s: String): String = try {
        String(Base64.decode(s, Base64.DEFAULT), Charsets.UTF_8).trim()
    } catch (_: Exception) { s }

    private enum class BuildResult { DONE, ABORTED, FAILED }

    // ultimo controllo andato a buon fine: con le stesse liste e le stesse fonti non si ripete prima di 10 minuti
    // (schedule arriva a ogni battito del pannello e a ogni ritorno in Home: non deve rileggere ogni volta l'elenco dei canali)
    private var checkedKey = ""
    private var checkedAt = 0L

    fun schedule(pls: List<Playlist> = K.active()) {
        if (pls.isEmpty()) return
        synchronized(scheduleLock) {
            if (!queued && requestKey(pls) == checkedKey && System.currentTimeMillis() - checkedAt < 10 * 60_000L) return
            val changed = pending?.let(::requestKey) != requestKey(pls)
            if (changed) { failedSignature = ""; retryAt = 0L }
            pending = pls.toList()
            if (queued) {
                if (changed) worker.execute { runPending() }
                return
            }
            queued = true
            worker.execute { runPending() }
        }
    }

    fun syncCompleted(pls: List<Playlist>) {
        shortCache.evictAll()
        storeCache.evictAll()
        rowCache.evictAll()
        prefetchAt = 0L
        schedule(pls)
    }

    private fun requestKey(pls: List<Playlist>): String =
        pls.joinToString("|") { it.id + ":" + it.sig() } + ":" + Store.syncAtOf(pls.map { it.id }) + ":" + Store.externalEpgUrl

    private fun sourceUrls(pls: List<Playlist>): List<String> {
        val external = Store.externalEpgUrl.trim().takeIf {
            (Panel.state ?: Panel.loadCached())?.perm("epgUrl") != false &&
                (it.startsWith("http://", true) || it.startsWith("https://", true))
        }
        // prima la guida del server, poi quella esterna: a parità di canale e orario resta il programma letto per primo
        // 3.5.0: anche la guida esterna scritta dal cliente passa da NetPolicy.fix («Solo https»: http → https; «auto»: com'è)
        return (pls.asSequence().mapNotNull { it.xmltvUrl() }.toList() + listOfNotNull(external?.let { NetPolicy.fix(it) })).distinct().take(4)
    }

    private fun deferMs(): Long = when {
        // VPN «sempre attiva» rigida non su: la guida (xmltv.php con utente e password del server della linea) aspetta la VPN come le liste
        Vpns.gateClosed() -> 20_000L
        App.memTight -> 60_000L
        App.isPlayer(App.top) || Players.previewing || Sync.running -> 15_000L
        Net.type() == "none" -> 5 * 60_000L
        else -> 0L
    }

    private fun runPending() {
        val pls = synchronized(scheduleLock) { pending.orEmpty() }
        if (pls.isEmpty()) { finish(pls); return }
        val delay = deferMs()
        if (delay > 0) {
            worker.schedule({ runPending() }, delay, TimeUnit.MILLISECONDS)
            return
        }
        val sources = sourceUrls(pls)
        // nessuna guida del fornitore (lista M3U): resta la guida di riserva
        if (sources.isEmpty()) { scheduleBackup(pls, 4_000L); finish(pls); return }
        val now = System.currentTimeMillis()
        if (failedSignature == "unavailable" && now < retryAt) {
            worker.schedule({ runPending() }, retryAt - now, TimeUnit.MILLISECONDS)
            return
        }
        val ids = pls.map { it.id }
        val channels = try { Db.epgChannels(ids) } catch (_: Throwable) {
            failedSignature = "unavailable"
            retryAt = System.currentTimeMillis() + 30 * 60_000L
            worker.schedule({ runPending() }, 30, TimeUnit.MINUTES)
            return
        }
        val sourceSignature = try { sourceSignature(pls, channels) } catch (_: Throwable) {
            failedSignature = "unavailable"
            retryAt = System.currentTimeMillis() + 30 * 60_000L
            worker.schedule({ runPending() }, 30, TimeUnit.MINUTES)
            return
        }
        val signatureNow = System.currentTimeMillis()
        if (Store.epgSourceSig == sourceSignature && Store.epgBuiltAt > 0L && signatureNow - Store.epgBuiltAt < BUILD_MS) {
            prefetchCurrent(pls)
            scheduleBackup(pls, 4_000L)
            finish(pls)
            return
        }
        if (failedSignature == sourceSignature && signatureNow < retryAt) {
            worker.schedule({ runPending() }, retryAt - signatureNow, TimeUnit.MILLISECONDS)
            return
        }
        prefetchCurrent(pls)
        when (build(pls, sourceSignature, channels)) {
            BuildResult.DONE -> { failedSignature = ""; retryAt = 0L; scheduleBackup(pls, 4_000L); finish(pls) }
            BuildResult.ABORTED -> worker.schedule({ runPending() }, 30, TimeUnit.SECONDS)
            BuildResult.FAILED -> {
                failedSignature = sourceSignature
                retryAt = System.currentTimeMillis() + 30 * 60_000L
                worker.schedule({ runPending() }, 30, TimeUnit.MINUTES)
                scheduleBackup(pls, 4_000L) // la guida del fornitore non si è scaricata: la riserva copre i canali senza programmi
            }
        }
    }

    private fun finish(pls: List<Playlist>) {
        var rerun = false
        synchronized(scheduleLock) {
            val latest = pending
            if (latest != null && requestKey(latest) != requestKey(pls)) {
                rerun = true
            } else {
                pending = null
                queued = false
                checkedKey = requestKey(pls)
                checkedAt = System.currentTimeMillis()
            }
        }
        if (rerun) worker.execute { runPending() }
    }

    private fun sourceSignature(pls: List<Playlist>, channels: List<Db.EpgChannel>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun add(value: String) {
            digest.update(value.toByteArray(Charsets.UTF_8))
            digest.update(0.toByte())
        }
        pls.take(4).forEach { p ->
            add(p.id)
            add(p.sig())
        }
        sourceUrls(pls).forEach(::add)
        channels.forEach { channel -> add(channel.epg.lowercase(java.util.Locale.ROOT)); add(EpgName.key(channel.name)) }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun build(pls: List<Playlist>, signature: String, channels: List<Db.EpgChannel>): BuildResult {
        val ids = pls.map { it.id }
        val sources = sourceUrls(pls)
        if (sources.isEmpty() || K.activeIds().toSet() != ids.toSet()) return BuildResult.DONE
        if (App.memTight || App.isPlayer(App.top) || Players.previewing || Sync.running) return BuildResult.ABORTED
        if (channels.isEmpty()) return BuildResult.FAILED
        val idMap = HashMap<String, MutableSet<String>>()
        val nameMap = HashMap<String, MutableSet<String>>()
        for (channel in channels) {
            val epgId = channel.epg.trim().lowercase(java.util.Locale.ROOT)
            val nameKey = EpgName.key(channel.name)
            val key = when {
                epgId.isNotEmpty() -> "id:$epgId"
                nameKey.isNotEmpty() -> "n:$nameKey"
                else -> ""
            }
            if (epgId.isNotEmpty()) idMap.getOrPut(epgId) { LinkedHashSet() }.add(key)
            if (nameKey.isNotEmpty()) nameMap.getOrPut(nameKey) { LinkedHashSet() }.add(key)
        }
        val index = XmltvIndex(idMap, nameMap)
        val now = System.currentTimeMillis() / 1000L
        val ahead = if (App.lite || App.memTight) 12L else 24L
        val limiter = XmltvLimiter(perChannel = 60, total = if (App.lite || App.memTight) 16_000 else 40_000,
            nearUntil = now + EpgRows.NEAR_S, nearTotal = EpgRows.nearTotal(App.lite || App.memTight))
        val db = try { Db.w } catch (_: Throwable) { return BuildResult.FAILED }
        var statement: android.database.sqlite.SQLiteStatement? = null
        var inTransaction = false
        var batch = 0
        var inserted = 0
        fun flush() {
            if (!inTransaction) return
            db.setTransactionSuccessful()
            db.endTransaction()
            inTransaction = false
            batch = 0
        }
        fun clearStage() {
            var opened = false
            try {
                if (inTransaction) { db.endTransaction(); inTransaction = false }
                db.beginTransactionNonExclusive()
                opened = true
                db.delete("prog_stage", null, null)
                db.setTransactionSuccessful()
            } catch (_: Throwable) {
            } finally {
                if (opened) try { db.endTransaction() } catch (_: Throwable) {}
            }
        }
        return try {
            db.beginTransactionNonExclusive()
            try {
                db.delete("prog_stage", null, null)
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
            val insertStatement = db.compileStatement("INSERT OR IGNORE INTO prog_stage(ch, start, stop, title, descr) VALUES(?,?,?,?,?)")
            statement = insertStatement
            for (url in sources) {
                if (App.memTight || App.isPlayer(App.top) || Players.previewing || Sync.running || K.activeIds().toSet() != ids.toSet()) throw XmltvAborted()
                if (Net.type() == "none") throw java.io.IOException()
                val connection = Http.open(url, connectMs = 15_000, readMs = 20_000)
                try {
                    if (connection.responseCode != 200) throw java.io.IOException()
                    val parser = android.util.Xml.newPullParser()
                    var checks = 0
                    XmltvParser.parse(
                        Http.stream(connection),
                        parser,
                        index,
                        now - 2 * 3600L,
                        now + ahead * 3600L,
                        stopAtLimit = { limiter.full },
                        shouldAbort = {
                            checks++
                            App.memTight || App.isPlayer(App.top) || Players.previewing || Sync.running ||
                                (checks % 128 == 0 && K.activeIds().toSet() != ids.toSet())
                        },
                    ) { programme ->
                        if (!limiter.accept(programme.channel, programme.start)) return@parse
                        if (!inTransaction) {
                            db.beginTransactionNonExclusive()
                            inTransaction = true
                        }
                        insertStatement.clearBindings()
                        insertStatement.bindString(1, programme.channel)
                        insertStatement.bindLong(2, programme.start)
                        insertStatement.bindLong(3, programme.stop)
                        insertStatement.bindString(4, programme.title)
                        insertStatement.bindString(5, programme.description)
                        if (insertStatement.executeInsert() >= 0L) { inserted++; batch++ }
                        if (batch >= BATCH) flush()
                    }
                    flush()
                } finally { connection.disconnect() }
                if (limiter.full) break
            }
            insertStatement.close()
            statement = null
            val aborted = App.memTight || App.isPlayer(App.top) || Players.previewing || Sync.running
            val activeChanged = K.activeIds().toSet() != ids.toSet()
            val sourcesChanged = !aborted && !activeChanged && sourceSignature(pls, Db.epgChannels(ids)) != signature
            if (inserted == 0 || aborted || activeChanged || sourcesChanged) {
                clearStage()
                return when {
                    aborted -> BuildResult.ABORTED
                    activeChanged -> BuildResult.DONE
                    sourcesChanged -> BuildResult.ABORTED
                    else -> BuildResult.FAILED
                }
            }
            db.beginTransactionNonExclusive()
            try {
                db.delete("prog", null, null)
                db.execSQL("INSERT INTO prog(ch, start, stop, title, descr) SELECT ch, start, stop, title, descr FROM prog_stage")
                db.delete("prog_stage", null, null)
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
            Store.saveEpgBuild(signature, System.currentTimeMillis())
            shortCache.evictAll()
            storeCache.evictAll()
            // 4.1.27: i titoli della lista non si cancellano prima: li sostituisce la lettura qui sotto, tutti insieme ([EpgRows.refill])
            prefetchAt = 0L
            prefetchCurrent(pls)
            BuildResult.DONE
        } catch (_: XmltvAborted) {
            clearStage()
            BuildResult.ABORTED
        } catch (_: Throwable) {
            clearStage()
            BuildResult.FAILED
        } finally {
            try { statement?.close() } catch (_: Throwable) {}
            if (inTransaction) try { db.endTransaction() } catch (_: Throwable) {}
        }
    }

    /** 4.1.25: si apre la lista dei canali: i titoli in memoria si rileggono dal database dell'app, su un thread suo e senza chiedere
     *  niente al fornitore. [done] (sul thread dell'interfaccia): la lista ridisegna le righe a video.
     *  4.1.27: [done] arriva sempre, anche se la lettura è appena stata fatta da un altro giro (quello dell'avvio): le righe possono essere
     *  state disegnate prima che finisse, e restavano senza titolo finché non si scorreva */
    fun warm(done: (() -> Unit)? = null) {
        try {
            worker.execute {
                try { prefetchCurrent(K.active()) } catch (_: Throwable) {}
                if (done != null) ui { try { done() } catch (_: Throwable) {} }
            }
        } catch (_: Throwable) {}
    }

    private fun prefetchCurrent(pls: List<Playlist>) {
        val now = System.currentTimeMillis()
        if (now - prefetchAt < 60_000L || !ready()) return
        val ids = pls.map { it.id }
        if (K.activeIds().toSet() != ids.toSet()) return // qui non si è letto niente: la prossima lettura non deve aspettare
        prefetchAt = now
        try {
            val channels = Db.epgChannels(ids)
            val channelCacheKeys = HashMap<String, MutableSet<String>>()
            val cacheKeys = LinkedHashSet<String>()
            for (channel in channels) {
                val keys = channelKeys(channel.epg, channel.name)
                val cacheKey = keys.joinToString("|")
                if (cacheKey.isEmpty()) continue
                cacheKeys.add(cacheKey)
                keys.forEach { key -> channelCacheKeys.getOrPut(key) { LinkedHashSet() }.add(cacheKey) }
            }
            // la memoria deve contenere tutta la lista (prima 4.000 canali al massimo: gli altri restavano senza titolo)
            if (cacheKeys.size + 200 > rowCache.maxSize()) try { rowCache.resize(minOf(cacheKeys.size + 500, if (App.lite) 6_000 else 20_000)) } catch (_: Throwable) {}
            if (channelCacheKeys.isEmpty()) return
            val nowSeconds = now / 1000L
            val shift = EpgShift.seconds(Remote.player("o.epgShift", "0")) // la stessa correzione d'orario di [fromXmltv]
            // 4.1.27: prima si legge, poi si scrive: durante la lettura (o se fallisce) restano i titoli di prima
            val ok = EpgRows.refill(cacheKeys, read = {
                val found = EpgRows.Found(nowSeconds, shift, WARM_PER_CH)
                Db.scanProgrammes(channelCacheKeys.keys.toList(), nowSeconds - shift, nowSeconds - shift + WARM_AHEAD_S, if (App.lite) 15_000 else 40_000) { row ->
                    found.add(channelCacheKeys[row.channel].orEmpty(), row.title, row.start, row.stop)
                    true
                }
                found.all()
            }) { key, list -> rowCache.put(key, Entry(now, list)) }
            if (!ok) prefetchAt = 0L // lettura fallita: si riprova alla prossima apertura della lista
        } catch (_: Throwable) {
            prefetchAt = 0L
        }
    }
}

/** le due guide pubbliche di riserva ([Epg]). [e] = [url] è di una di queste: non è il server della linea ([Http], indirizzo finto dell'operatore) */
object Riserva {
    val GUIDE = listOf(
        "https://epgshare01.online/epgshare01/epg_ripper_IT1.xml.gz",
        // 6 dicembre 2026 (sera): di nuovo com'era (http). In «auto» Http.open prova prima il gemello https e lo usa se è valido;
        // con «Solo https» NetPolicy.fix (in backupUrls) la porta a https
        "http://www.epgitalia.tv/gzip",
    )
    fun e(url: String): Boolean = host(url).let { h -> GUIDE.any { host(it) == h } }
    private fun host(u: String) = u.substringAfter("://").substringBefore('/').lowercase()
}
