package com.kairos.xc

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Archivio locale (SQLite): canali, film e serie stanno su disco, non in memoria.
 * Le liste leggono solo le righe visibili con un Cursor: 50.000 titoli non pesano sulla RAM.
 */
object Db {
    private const val NAME = "lib.db"
    // 2: versioni dei canali · 3: colonna arch · 4: indice per le liste canali grandi · 5: indici per portale (liste già in ordine)
    // 6: guida XMLTV (programmi letti in sottofondo; le liste scaricate restano)
    // 7: contenuti per adulti solo nell'Area riservata (riconosciuti di nuovo, indici con la colonna adult; le liste restano)
    private const val VERSION = 7
    /** il conteggio delle categorie legge solo l'indice anche con il filtro degli adulti */
    private val V7 = listOf(
        "DROP INDEX IF EXISTS vod_pc",
        "DROP INDEX IF EXISTS series_pc",
        "CREATE INDEX IF NOT EXISTS live_pca ON live(pl, cat, adult)",
        "CREATE INDEX IF NOT EXISTS vod_pca ON vod(pl, cat, adult)",
        "CREATE INDEX IF NOT EXISTS series_pca ON series(pl, cat, adult)",
    )
    private val V6 = listOf(
        "CREATE TABLE IF NOT EXISTS prog (ch TEXT, start INTEGER, stop INTEGER, title TEXT, descr TEXT)",
        "CREATE INDEX IF NOT EXISTS prog_ch_stop ON prog(ch, stop)",
        "CREATE TABLE IF NOT EXISTS prog_stage (ch TEXT NOT NULL, start INTEGER NOT NULL, stop INTEGER NOT NULL, title TEXT NOT NULL, descr TEXT NOT NULL, PRIMARY KEY(ch, start))",
    )

    /**
     * Indici della versione 5. Ogni lista legge solo il portale in uso, già nell'ordine in cui si mostra: «Tutti i canali» per
     * numero e «Tutti» / «Aggiunti di recente» dei film e delle serie per data, senza riordinare decine di migliaia di righe
     * (né all'apertura né a ogni nuova finestra del cursore); categorie e conteggi si leggono dall'indice, non dalla tabella;
     * il canale digitato col numero si trova al volo. Sostituiscono gli indici su sola categoria e sola data.
     */
    private val V5 = listOf(
        "DROP INDEX IF EXISTS live_cat",
        "DROP INDEX IF EXISTS vod_cat",
        "DROP INDEX IF EXISTS vod_added",
        "DROP INDEX IF EXISTS series_cat",
        "DROP INDEX IF EXISTS series_added",
        "CREATE INDEX IF NOT EXISTS live_pn ON live(pl, num)",
        "CREATE INDEX IF NOT EXISTS vod_pc ON vod(pl, cat)",
        "CREATE INDEX IF NOT EXISTS vod_pa ON vod(pl, added DESC, _id)",
        "CREATE INDEX IF NOT EXISTS series_pc ON series(pl, cat)",
        "CREATE INDEX IF NOT EXISTS series_pa ON series(pl, added DESC, _id)",
    )

    private val SCHEMA = listOf(
        "CREATE TABLE cat (kind TEXT, id TEXT, name TEXT, ord INTEGER, pl TEXT, adult INTEGER)",
        "CREATE INDEX cat_k ON cat(kind, pl)",
        "CREATE TABLE live (_id INTEGER PRIMARY KEY, k TEXT, pl TEXT, cat TEXT, num INTEGER, name TEXT, logo TEXT, sid TEXT, url TEXT, epg TEXT, adult INTEGER, qkey TEXT, q INTEGER, hevc INTEGER, arch INTEGER DEFAULT 0)",
        "CREATE INDEX live_q ON live(qkey)",
        "CREATE INDEX live_k ON live(k)",
        "CREATE INDEX live_pcn ON live(pl, cat, num)",
        "CREATE TABLE vod (_id INTEGER PRIMARY KEY, k TEXT, pl TEXT, cat TEXT, name TEXT, img TEXT, sid TEXT, ext TEXT, url TEXT, rating TEXT, year TEXT, added INTEGER, adult INTEGER)",
        "CREATE INDEX vod_k ON vod(k)",
        "CREATE TABLE series (_id INTEGER PRIMARY KEY, k TEXT, pl TEXT, cat TEXT, name TEXT, img TEXT, sid TEXT, ext TEXT, url TEXT, rating TEXT, year TEXT, added INTEGER, adult INTEGER, plot TEXT)",
        "CREATE INDEX series_k ON series(k)",
        "CREATE TABLE ep (_id INTEGER PRIMARY KEY, series INTEGER, season INTEGER, num INTEGER, title TEXT, url TEXT)",
        "CREATE INDEX ep_s ON ep(series)",
    ) + V5.filter { it.startsWith("CREATE") } + V6 + V7

    /** l'archivio si apre (e si aggiorna) solo dai thread di lavoro: le liste, il caricamento delle playlist */
    private class H(c: Context) : SQLiteOpenHelper(c, NAME, null, VERSION) {
        init { setWriteAheadLoggingEnabled(true) }
        override fun onCreate(db: SQLiteDatabase) { SCHEMA.forEach { db.execSQL(it) } }
        override fun onUpgrade(db: SQLiteDatabase, oldV: Int, newV: Int) {
            // 3 → 4 → 5: solo indici; 6: tabelle della guida XMLTV. Le liste scaricate restano
            if (oldV in 3..6) {
                if (oldV == 3) db.execSQL("CREATE INDEX IF NOT EXISTS live_pcn ON live(pl, cat, num)")
                if (oldV == 3 || oldV == 4) V5.forEach { db.execSQL(it) }
                if (oldV < 6) V6.forEach { db.execSQL(it) }
                V7.forEach { db.execSQL(it) }
                reflag(db) // prima di qualunque lettura: nessun elenco mostra ancora i vecchi
                return
            }
            rebuild(db)
        }
        // app tornata a una versione più vecchia (installazione manuale): archivio rifatto invece di un errore all'apertura
        override fun onDowngrade(db: SQLiteDatabase, oldV: Int, newV: Int) = rebuild(db)

        private fun rebuild(db: SQLiteDatabase) {
            listOf("cat", "live", "vod", "series", "ep", "prog", "prog_stage").forEach { db.execSQL("DROP TABLE IF EXISTS $it") }
            onCreate(db)
            Store.clearSync() // archivio nuovo: le liste si ricaricano
            Store.clearEpgBuild()
        }
    }

    private lateinit var h: H
    fun init(c: Context) { h = H(c.applicationContext) }
    val r: SQLiteDatabase get() = h.readableDatabase
    val w: SQLiteDatabase get() = h.writableDatabase

    fun clear(db: SQLiteDatabase) {
        listOf("cat", "live", "vod", "series", "ep", "prog", "prog_stage").forEach { db.execSQL("DELETE FROM $it") }
        Store.clearEpgBuild()
    }

    // ---------- guida XMLTV (tabella prog): canali da cercare nel file e programmi salvati ----------
    class EpgChannel(val epg: String, val name: String)
    class StoredProgramme(val channel: String, val start: Long, val stop: Long, val title: String, val description: String)

    /** id della guida e nome di ogni canale dei portali in uso: con questi Epg riconosce i canali dentro il file XMLTV */
    fun epgChannels(pls: List<String>): List<EpgChannel> {
        if (pls.isEmpty()) return emptyList()
        val q = base(pls, kids = false)
        val out = ArrayList<EpgChannel>()
        r.rawQuery("SELECT DISTINCT epg, name FROM live WHERE ${q.where} ORDER BY epg, name", q.args.toTypedArray()).use { c ->
            while (c.moveToNext()) out.add(EpgChannel(c.getString(0) ?: "", c.getString(1) ?: ""))
        }
        return out
    }

    class EventLiveChannel(val id: Long, val k: String, val pl: String, val sid: String, val name: String, val logo: String, val epg: String, val category: String)

    /** canali dei portali in uso con la categoria: per «Dove vederla» degli eventi (22 novembre 2026, come KAIROS Ultimate) */
    fun eventLiveChannels(pls: List<String>, kids: Boolean): List<EventLiveChannel> {
        if (pls.isEmpty()) return emptyList()
        val where = StringBuilder(if (pls.size == 1) "l.pl = ?" else "l.pl IN (${pls.joinToString(",") { "?" }})")
        where.append(" AND l.adult = 0") // mai gli adulti fuori dall'Area riservata
        val out = ArrayList<EventLiveChannel>()
        r.rawQuery(
            "SELECT l._id, l.k, l.pl, l.sid, l.name, l.logo, l.epg, c.name FROM live l LEFT JOIN cat c ON c.id = l.cat AND c.pl = l.pl WHERE $where ORDER BY l.num, l._id",
            pls.toTypedArray(),
        ).use { c ->
            while (c.moveToNext()) out.add(EventLiveChannel(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3) ?: "", c.getString(4) ?: "", c.getString(5) ?: "", c.getString(6) ?: "", c.getString(7) ?: ""))
        }
        return out
    }

    /** programmi salvati dei canali [channels] che toccano l'intervallo (secondi), in ordine di inizio; [visit] false = basta */
    fun scanProgrammes(channels: List<String>, fromSeconds: Long, toSeconds: Long, maxRows: Int, visit: (StoredProgramme) -> Boolean) {
        if (channels.isEmpty() || maxRows <= 0) return
        var scanned = 0
        var keepGoing = true
        for (group in channels.distinct().chunked(300)) {
            if (!keepGoing || scanned >= maxRows) break
            val placeholders = group.joinToString(",") { "?" }
            val args = group.toTypedArray() + arrayOf(fromSeconds.toString(), toSeconds.toString(), (maxRows - scanned).toString())
            r.rawQuery("SELECT ch, start, stop, title, descr FROM prog WHERE ch IN ($placeholders) AND stop > ? AND start < ? ORDER BY start LIMIT ?", args).use { c ->
                while (c.moveToNext()) {
                    scanned++
                    keepGoing = visit(StoredProgramme(c.getString(0) ?: "", c.getLong(1), c.getLong(2), c.getString(3) ?: "", c.getString(4) ?: ""))
                    if (!keepGoing || scanned >= maxRows) break
                }
            }
        }
    }

    /** toglie i contenuti di una playlist (prima di ricaricarla) */
    fun dropPlaylist(db: SQLiteDatabase, pl: String) {
        val a = arrayOf(pl)
        db.execSQL("DELETE FROM ep WHERE series IN (SELECT _id FROM series WHERE pl = ?)", a)
        listOf("cat", "live", "vod", "series").forEach { db.execSQL("DELETE FROM $it WHERE pl = ?", a) }
    }

    /** toglie una parte (live / vod / series) di una playlist prima di ricaricarla */
    fun dropKind(db: SQLiteDatabase, pl: String, kind: String) {
        val a = arrayOf(pl)
        db.execSQL("DELETE FROM cat WHERE pl = ? AND kind = ?", arrayOf(pl, kind))
        when (kind) {
            "live" -> db.execSQL("DELETE FROM live WHERE pl = ?", a)
            "vod" -> db.execSQL("DELETE FROM vod WHERE pl = ?", a)
            else -> {
                db.execSQL("DELETE FROM ep WHERE series IN (SELECT _id FROM series WHERE pl = ?)", a)
                db.execSQL("DELETE FROM series WHERE pl = ?", a)
            }
        }
    }

    /** toglie le playlist che non sono più in uso */
    fun dropOthers(db: SQLiteDatabase, keep: List<String>) {
        if (keep.isEmpty()) { clear(db); return }
        val ph = keep.joinToString(",") { "?" }
        val a = keep.toTypedArray()
        db.execSQL("DELETE FROM ep WHERE series IN (SELECT _id FROM series WHERE pl NOT IN ($ph))", a)
        listOf("cat", "live", "vod", "series").forEach { db.execSQL("DELETE FROM $it WHERE pl NOT IN ($ph)", a) }
    }

    /* ---------------- filtri ---------------- */
    const val ALL = "*all"
    const val FAV = "*fav"
    const val NEW = "*new"
    const val REC = "*rec"

    private class Q(var where: String, val args: ArrayList<String>)

    /**
     * Filtro sul portale (uno solo in Kairos XC: «pl = ?», così anche l'SQLite dei dispositivi vecchi usa gli indici per l'ordine).
     * [byKey]: «+pl» lascia gli indici sul portale a chi cerca per chiave (preferiti, «Continua a guardare») o legge tutto in fila
     * (ricerca nel nome): con l'indice sul portale l'SQLite scorrerebbe l'intero portale riga per riga.
     */
    /**
     * Dalla 4.1.13 gli adulti sono SEMPRE esclusi, con qualunque profilo: solo l'Area riservata li chiede ([area] = true), e vede
     * solo quelli. Chi aggiunge una lettura nuova passa da qui.
     */
    private fun base(pls: List<String>, @Suppress("UNUSED_PARAMETER") kids: Boolean, byKey: Boolean = false, area: Boolean = false): Q {
        val col = if (byKey) "+pl" else "pl"
        val q = Q(if (pls.size == 1) "$col = ?" else "$col IN (" + pls.joinToString(",") { "?" } + ")", ArrayList(pls))
        q.where += if (area) " AND adult > 0" else " AND adult = 0"
        return q
    }

    private fun favIn(q: Q, favs: Set<String>) {
        val list = favs.take(900)
        if (list.isEmpty()) { q.where += " AND 0"; return }
        q.where += " AND k IN (" + list.joinToString(",") { "?" } + ")"
        q.args.addAll(list)
    }

    /* ---------------- categorie ---------------- */
    class Cat(val id: String, val name: String, var count: Int = -1, val adult: Boolean = false)

    fun cats(kind: String, pls: List<String>, kids: Boolean): List<Cat> {
        if (pls.isEmpty()) return emptyList()
        val q = base(pls, kids)
        val out = ArrayList<Cat>()
        val table = if (kind == "live") "live" else kind
        val counts = HashMap<String, Int>()
        r.rawQuery("SELECT cat, COUNT(*) FROM $table WHERE ${q.where} GROUP BY cat", q.args.toTypedArray()).use { c ->
            while (c.moveToNext()) counts[c.getString(0) ?: ""] = c.getInt(1)
        }
        val q2 = base(pls, kids)
        r.rawQuery("SELECT id, name, adult FROM cat WHERE kind = ? AND ${q2.where} ORDER BY ord", arrayOf(kind) + q2.args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val n = counts[id] ?: 0
                if (n > 0) out.add(Cat(id, c.getString(1) ?: "", n, c.getInt(2) == 1))
            }
        }
        return if (kind == "live" && Unite.now()) try { reduced(pls, out) } catch (_: Exception) { out } else out
    }

    /* ---------------- lista ridotta (4.1.38, vedi [Unite]) ---------------- */
    /** cartelle unite di [sig]; [main]: ogni cartella → quella in cui è finita */
    private class Uni(val sig: String, val groups: List<Unite.Group>) {
        val main: Map<String, Unite.Group> = HashMap<String, Unite.Group>().also { m -> groups.forEach { g -> g.ids.forEach { id -> m[id] = g } } }
        /** quanti canali si vedono, cartella per cartella */
        @Volatile var counts: Map<String, Int>? = null
    }
    @Volatile private var uni: Uni? = null

    private fun uni(pls: List<String>): Uni {
        val sig = pls.joinToString(",") + "|" + Sync.ver("live") + "|" + HomeCfg.key()
        uni?.let { if (it.sig == sig) return it }
        val list = ArrayList<Unite.F>()
        val q = base(pls, false)
        r.rawQuery("SELECT id, name, pl FROM cat WHERE kind = 'live' AND ${q.where} AND id IN (SELECT DISTINCT cat FROM live WHERE ${q.where}) ORDER BY ord", (q.args + q.args).toTypedArray()).use { c ->
            while (c.moveToNext()) { val n = c.getString(1) ?: ""; list.add(Unite.F(c.getString(0) ?: continue, c.getString(2) ?: "", n, solo = HomeCfg.hidden(n))) }
        }
        return Uni(sig, Unite.folders(list)).also { uni = it }
    }

    private fun reduced(pls: List<String>, all: List<Cat>): List<Cat> {
        val u = uni(pls)
        val counts = u.counts ?: run {
            val by = HashMap<String, ArrayList<Unite.Ch>>()
            val q = base(pls, false)
            r.rawQuery("SELECT cat, name, q, hevc FROM live WHERE ${q.where} ORDER BY num, _id", q.args.toTypedArray()).use { c ->
                while (c.moveToNext()) { val id = c.getString(0) ?: ""; by.getOrPut(u.main[id]?.id ?: id) { ArrayList() }.add(Unite.ch(c.getString(1) ?: "", c.getInt(2), c.getInt(3) == 1)) }
            }
            by.mapValues { Unite.pick(it.value).map.size }.also { u.counts = it }
        }
        return all.mapNotNull { c ->
            val g = u.main[c.id]
            if (g != null && g.id != c.id) null else Cat(c.id, g?.name ?: c.name, counts[c.id] ?: c.count, c.adult)
        }
    }

    /** la cartella che si vede al posto di [cat] (la stessa, se non è stata unita a un'altra) */
    fun mainCat(cat: String, pls: List<String>): String =
        if (cat.startsWith("*") || pls.isEmpty() || !Unite.now()) cat else try { uni(pls).main[cat]?.id ?: cat } catch (_: Exception) { cat }

    /** cartelle unite, per la riga nelle Impostazioni della prova: nome e nomi di prima */
    fun united(pls: List<String>): List<Pair<String, List<String>>> = if (pls.isEmpty()) emptyList() else uni(pls).groups.filter { it.ids.size > 1 }.map { it.name to it.names }

    /** l'elenco di una cartella con ogni canale una volta sola: stesse righe del database, si saltano le copie */
    private class Reduced(c: Cursor, private val pick: Unite.Pick) : android.database.CursorWrapper(c) {
        private var pos = -1
        override fun getCount() = pick.map.size
        override fun getPosition() = pos
        override fun moveToPosition(position: Int): Boolean {
            if (position < 0) { pos = -1; return false }
            if (position >= pick.map.size) { pos = pick.map.size; return false }
            pos = position
            return super.moveToPosition(pick.map[position])
        }
        override fun move(offset: Int) = moveToPosition(pos + offset)
        override fun moveToFirst() = moveToPosition(0)
        override fun moveToLast() = moveToPosition(pick.map.size - 1)
        override fun moveToNext() = moveToPosition(pos + 1)
        override fun moveToPrevious() = moveToPosition(pos - 1)
        override fun isFirst() = pos == 0 && pick.map.isNotEmpty()
        override fun isLast() = pos == pick.map.size - 1 && pick.map.isNotEmpty()
        override fun isBeforeFirst() = pick.map.isEmpty() || pos < 0
        override fun isAfterLast() = pick.map.isEmpty() || pos >= pick.map.size
        /** riga che si vede per il canale [k], anche se è una copia nascosta; -1 = non è in questa cartella */
        fun find(k: String): Int {
            val c = wrappedCursor
            c.moveToPosition(-1)
            while (c.moveToNext()) if (c.getString(1) == k) return pick.at[c.position]
            return -1
        }
    }

    /** la riga del canale [k] in un elenco di [live]; -1 = non c'è */
    fun posOf(c: Cursor, k: String): Int {
        if (c is Reduced) return c.find(k)
        c.moveToPosition(-1)
        while (c.moveToNext()) if (c.getString(1) == k) return c.position
        return -1
    }

    fun count(table: String, pls: List<String>, kids: Boolean): Int {
        if (pls.isEmpty()) return 0
        val q = base(pls, kids)
        r.rawQuery("SELECT COUNT(*) FROM $table WHERE ${q.where}", q.args.toTypedArray()).use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    /** ci sono già canali, film o serie di queste playlist? */
    /** quante voci ha una parte (live / vod / series) di una playlist: si conta prima di ricaricarla ([EmptyGuard]) */
    fun countKind(db: SQLiteDatabase, pl: String, kind: String): Int {
        val table = if (kind == "live" || kind == "vod") kind else "series"
        return db.rawQuery("SELECT COUNT(*) FROM $table WHERE pl = ?", arrayOf(pl)).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    /** il portale ha almeno un canale? */
    fun hasLive(pls: List<String>): Boolean = try {
        if (pls.isEmpty()) false else r.rawQuery("SELECT EXISTS(SELECT 1 FROM live WHERE pl IN (" + pls.joinToString(",") { "?" } + "))", pls.toTypedArray()).use { c -> c.moveToFirst() && c.getInt(0) == 1 }
    } catch (_: Exception) { false }

    fun hasData(pls: List<String>): Boolean = try {
        if (pls.isEmpty()) false else {
            val ph = pls.joinToString(",") { "?" }
            val a = (pls + pls + pls).toTypedArray()
            r.rawQuery("SELECT EXISTS(SELECT 1 FROM live WHERE pl IN ($ph)) OR EXISTS(SELECT 1 FROM vod WHERE pl IN ($ph)) OR EXISTS(SELECT 1 FROM series WHERE pl IN ($ph))", a).use { c -> c.moveToFirst() && c.getLong(0) != 0L }
        }
    } catch (_: Exception) { false }

    fun isEmpty(): Boolean = try {
        r.rawQuery("SELECT EXISTS(SELECT 1 FROM live) OR EXISTS(SELECT 1 FROM vod) OR EXISTS(SELECT 1 FROM series)", null).use { c -> !c.moveToFirst() || c.getLong(0) == 0L }
    } catch (_: Exception) { true }

    /* ---------------- Area riservata (4.1.13) ---------------- */
    const val AREA_MAX = 3000
    class AreaCat(val kind: String, val id: String, val name: String, val count: Int)

    /** categorie con almeno un contenuto per adulti, anche quando il resto della categoria è normale */
    fun areaCats(pls: List<String>): List<AreaCat> {
        if (pls.isEmpty()) return emptyList()
        val out = ArrayList<AreaCat>()
        for (kind in listOf("live", "vod", "series")) {
            val q = base(pls, false, area = true)
            val counts = HashMap<String, Int>()
            r.rawQuery("SELECT cat, COUNT(*) FROM $kind WHERE ${q.where} GROUP BY cat", q.args.toTypedArray()).use { c -> while (c.moveToNext()) counts[c.getString(0) ?: ""] = c.getInt(1) }
            if (counts.isEmpty()) continue
            r.rawQuery("SELECT id, name FROM cat WHERE kind = ? AND pl IN (" + pls.joinToString(",") { "?" } + ") ORDER BY ord", arrayOf(kind) + pls.toTypedArray()).use { c ->
                while (c.moveToNext()) { val id = c.getString(0) ?: continue; counts[id]?.let { out.add(AreaCat(kind, id, c.getString(1) ?: "", it)) } }
            }
        }
        return out
    }

    fun areaItems(c: AreaCat, pls: List<String>, cancel: android.os.CancellationSignal? = null): List<Hit> {
        if (pls.isEmpty()) return emptyList()
        val live = c.kind == "live"
        val q = base(pls, false, area = true)
        val out = ArrayList<Hit>()
        r.rawQuery("SELECT _id, name, ${if (live) "logo" else "img"}, cat, k FROM ${c.kind} WHERE ${q.where} AND cat = ? ORDER BY ${if (live) "num, _id" else "added DESC, _id"} LIMIT $AREA_MAX", (q.args + c.id).toTypedArray(), cancel).use { x ->
            while (x.moveToNext()) out.add(Hit(c.kind, x.getLong(0), x.getString(1) ?: "", x.getString(2) ?: "", x.getString(3) ?: "", x.getString(4) ?: ""))
        }
        return out
    }

    /** chiavi di tutti i contenuti per adulti: servono a toglierli dalla cronologia ([Store.forgetAdult]) */
    fun adultKeys(): AreaRules.Keys {
        fun of(t: String): Set<String> = HashSet<String>().also { out -> r.rawQuery("SELECT k FROM $t WHERE adult > 0", null).use { c -> while (c.moveToNext()) c.getString(0)?.let { out.add(it) } } }
        return AreaRules.Keys(of("live"), of("vod"), of("series"))
    }

    /** riconosce di nuovo gli adulti nelle liste già scaricate ([Area.isCat] per le categorie, [AreaRules.hardTitle] per i titoli) */
    fun reflag(db: SQLiteDatabase) {
        val on = ArrayList<Long>(); val off = ArrayList<Long>()
        db.rawQuery("SELECT rowid, name, adult FROM cat", null).use { c ->
            while (c.moveToNext()) { val ad = Area.isCat(c.getString(1) ?: ""); if (ad != (c.getInt(2) > 0)) (if (ad) on else off).add(c.getLong(0)) }
        }
        for (g in on.chunked(400)) db.execSQL("UPDATE cat SET adult = 1 WHERE rowid IN (${g.joinToString(",")})")
        for (g in off.chunked(400)) db.execSQL("UPDATE cat SET adult = 0 WHERE rowid IN (${g.joinToString(",")})")
        for (t in listOf("live", "vod", "series")) {
            val cats = "(SELECT id FROM cat WHERE adult > 0)"
            db.execSQL("UPDATE $t SET adult = 1 WHERE adult = 0 AND cat IN $cats")
            val ids = ArrayList<Long>(); val keep = HashSet<Long>()
            val like = AdultFilter.HINTS.joinToString(" OR ") { "name LIKE '%$it%'" }
            db.rawQuery("SELECT _id, name FROM $t WHERE $like", null).use { c -> while (c.moveToNext()) if (AreaRules.hardTitle(c.getString(1), t == "live")) { ids.add(c.getLong(0)); keep.add(c.getLong(0)) } }
            val drop = ArrayList<Long>()
            db.rawQuery("SELECT _id FROM $t WHERE adult > 0 AND (cat IS NULL OR cat NOT IN $cats)", null).use { c -> while (c.moveToNext()) c.getLong(0).let { if (it !in keep) drop.add(it) } }
            for (g in ids.chunked(400)) db.execSQL("UPDATE $t SET adult = 1 WHERE _id IN (${g.joinToString(",")})")
            for (g in drop.chunked(400)) db.execSQL("UPDATE $t SET adult = 0 WHERE _id IN (${g.joinToString(",")})")
        }
    }

    /* ---------------- canali ---------------- */
    private const val LIVE_COLS = "_id, k, pl, cat, num, name, logo, sid, url, epg, qkey, q, hevc"

    /** [recent] = chiavi di «Ultimi visti» ([Store.recentLive]), dalla più recente: servono solo alla cartella [REC] */
    fun live(cat: String, pls: List<String>, kids: Boolean, favs: Set<String>, recent: List<String> = emptyList()): Cursor {
        val q = base(pls, kids, byKey = cat == FAV || cat == REC)
        var order = "num, _id"
        val orderArgs = ArrayList<String>()
        when (cat) {
            ALL -> {}
            FAV -> favIn(q, favs)
            REC -> {
                // «Ultimi visti» (30 novembre 2026): nell'ordine in cui sono stati guardati. Mai i canali per adulti: la cartella
                // è in cima alla lista, davanti a tutti, e non deve essere una strada per saltare il controllo genitori.
                val keys = recent.take(RecentLive.MAX)
                if (keys.isEmpty()) q.where += " AND 0" else {
                    q.where += " AND adult = 0 AND k IN (" + keys.joinToString(",") { "?" } + ")"
                    q.args.addAll(keys)
                    val sb = StringBuilder("CASE k")
                    keys.forEachIndexed { i, key -> sb.append(" WHEN ? THEN ").append(i); orderArgs.add(key) }
                    order = sb.append(" ELSE 999 END").toString()
                }
            }
            else -> {
                val ids = if (Unite.now() && pls.isNotEmpty()) try { uni(pls).main[cat]?.ids } catch (_: Exception) { null } else null
                if (ids == null || ids.size == 1) { q.where += " AND cat = ?"; q.args.add(cat) }
                else { q.where += " AND cat IN (" + ids.joinToString(",") { "?" } + ")"; q.args.addAll(ids) }
            }
        }
        val c = r.rawQuery("SELECT $LIVE_COLS FROM live WHERE ${q.where} ORDER BY $order", (q.args + orderArgs).toTypedArray())
        c.count // riempie la prima finestra qui, fuori dal thread dell'interfaccia
        if (cat.startsWith("*") || !Unite.now()) return c
        val rows = ArrayList<Unite.Ch>(c.count)
        while (c.moveToNext()) rows.add(Unite.ch(c.getString(5) ?: "", c.getInt(11), c.getInt(12) == 1))
        c.moveToPosition(-1)
        val p = Unite.pick(rows)
        return if (p.map.size == rows.size) c else Reduced(c, p)
    }

    /** quanti canali ha la cartella «Ultimi visti»: quelli che la lista ha ancora, senza i canali per adulti */
    fun recentCount(pls: List<String>, kids: Boolean, recent: List<String>): Int =
        if (pls.isEmpty() || recent.isEmpty()) 0 else live(REC, pls, kids, emptySet(), recent).use { it.count }

    /** [cur] = il canale in onda: se è una copia nascosta (aperta dalla ricerca o dai preferiti) nell'elenco c'è lui al posto di quella che si vede */
    fun liveIds(cat: String, pls: List<String>, kids: Boolean, favs: Set<String>, recent: List<String> = emptyList(), cur: Long = 0L): LongArray {
        live(cat, pls, kids, favs, recent).use { c ->
            val out = LongArray(c.count)
            var i = 0
            while (c.moveToNext()) out[i++] = c.getLong(0)
            if (c is Reduced && cur > 0L && cur !in out) one("live", cur)?.s("k")?.let { c.find(it) }?.let { if (it in out.indices) out[it] = cur }
            return out
        }
    }

    /* ---------------- film e serie ---------------- */
    /** [recent] = chiavi di «Continua a guardare», dalla più recente */
    fun vod(table: String, cat: String, pls: List<String>, kids: Boolean, text: String, favs: Set<String>, recent: List<String> = emptyList()): Cursor {
        val q = base(pls, kids, byKey = cat == FAV || cat == REC)
        var order = "_id"
        val orderArgs = ArrayList<String>()
        when (cat) {
            REC -> {
                val keys = recent.take(60)
                if (keys.isEmpty()) q.where += " AND 0" else {
                    q.where += " AND k IN (" + keys.joinToString(",") { "?" } + ")"
                    q.args.addAll(keys)
                    val sb = StringBuilder("CASE k")
                    keys.forEachIndexed { i, key -> sb.append(" WHEN ? THEN ").append(i); orderArgs.add(key) }
                    order = sb.append(" ELSE 999 END").toString()
                }
            }
            ALL -> order = "added DESC, _id"
            FAV -> favIn(q, favs)
            NEW -> order = "added DESC, _id"
            else -> { q.where += " AND cat = ?"; q.args.add(cat) }
        }
        val t = text.trim()
        if (t.isNotEmpty()) wordsIn(q, t)
        val limit = if (cat == NEW) " LIMIT 200" else ""
        val c = r.rawQuery("SELECT _id, k, pl, cat, name, img, sid, ext, url, rating, year FROM $table WHERE ${q.where} ORDER BY $order$limit", (q.args + orderArgs).toTypedArray())
        c.count
        return c
    }

    /* ---------------- righe stile Netflix (Home, Film, Serie) ---------------- */
    class Card(val table: String, val id: Long, val k: String, val name: String, val img: String, val year: String, val rating: String, val plot: String)

    /** i primi [limit] titoli di una riga: categoria, preferiti o aggiunti di recente */
    fun cards(table: String, cat: String, pls: List<String>, kids: Boolean, favs: Set<String>, limit: Int): List<Card> {
        if (pls.isEmpty()) return emptyList()
        val q = base(pls, kids)
        var order = "_id"
        when (cat) {
            ALL, NEW -> order = "added DESC, _id"
            FAV -> favIn(q, favs)
            else -> { q.where += " AND cat = ?"; q.args.add(cat) }
        }
        val plot = if (table == "series") "plot" else "''"
        val out = ArrayList<Card>(limit)
        r.rawQuery("SELECT _id, k, name, img, year, rating, $plot FROM $table WHERE ${q.where} ORDER BY $order LIMIT $limit", q.args.toTypedArray()).use { c ->
            while (c.moveToNext()) out.add(Card(table, c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3) ?: "", c.getString(4) ?: "", c.getString(5) ?: "", c.getString(6) ?: ""))
        }
        return out
    }

    /** titolo in evidenza: il più recente con un'immagine */
    fun featured(table: String, pls: List<String>, kids: Boolean): Card? {
        if (pls.isEmpty()) return null
        val q = base(pls, kids)
        val plot = if (table == "series") "plot" else "''"
        r.rawQuery("SELECT _id, k, name, img, year, rating, $plot FROM $table WHERE ${q.where} AND img LIKE 'http%' ORDER BY added DESC, _id LIMIT 1", q.args.toTypedArray()).use { c ->
            return if (c.moveToFirst()) Card(table, c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3) ?: "", c.getString(4) ?: "", c.getString(5) ?: "", c.getString(6) ?: "") else null
        }
    }

    /* ---------------- una riga ---------------- */
    class Row(private val m: Map<String, String?>) {
        fun s(k: String): String = m[k] ?: ""
        fun l(k: String): Long = m[k]?.toLongOrNull() ?: 0L
    }

    private fun row(c: Cursor): Row {
        val m = HashMap<String, String?>()
        for (i in 0 until c.columnCount) m[c.getColumnName(i)] = if (c.isNull(i)) null else c.getString(i)
        // indirizzo della lista M3U salvato senza server, utente e password (Playlist.packUrl)
        m["url"]?.let { u -> if (u.startsWith(Playlist.PACK)) m["url"] = K.pl(m["pl"] ?: "")?.unpack(u) ?: u }
        return Row(m)
    }

    fun one(table: String, id: Long): Row? =
        r.rawQuery("SELECT * FROM $table WHERE _id = ?", arrayOf(id.toString())).use { c -> if (c.moveToFirst()) row(c) else null }

    fun current(c: Cursor): Row = row(c)

    /** altre versioni dello stesso canale nella stessa playlist (4K/FHD/HD/SD) */
    class Variant(val id: Long, val name: String, val q: Int, val hevc: Boolean)

    fun variants(r: Row): List<Variant> {
        val key = r.s("qkey")
        if (key.isEmpty()) return emptyList()
        val out = ArrayList<Variant>()
        this.r.rawQuery("SELECT _id, name, q, hevc FROM live WHERE qkey = ? AND pl = ? AND _id != ? AND adult = ? ORDER BY q DESC, _id LIMIT 8", arrayOf(key, r.s("pl"), r.s("_id"), r.l("adult").toString())).use { c ->
            while (c.moveToNext()) out.add(Variant(c.getLong(0), c.getString(1) ?: "", c.getInt(2), c.getInt(3) == 1))
        }
        return out
    }

    /** 4.1.38 ([FilmFix]): le altre copie dello stesso film o della stessa serie nella stessa lista, prima quelle che ogni TV sa leggere. Si chiede solo
     *  quando il titolo non parte, mai sul thread principale */
    fun copies(table: String, k: String): List<Row> {
        if (table != "vod" && table != "series") return emptyList()
        val me = r.rawQuery("SELECT * FROM $table WHERE k = ? LIMIT 1", arrayOf(k)).use { c -> if (c.moveToFirst()) row(c) else null } ?: return emptyList()
        val t = FilmFix.T(me.s("name"), me.s("year"), me.s("img"))
        val w = FilmFix.word(me.s("name"))
        if (t.key.isEmpty() || w.isEmpty()) return emptyList()
        val out = ArrayList<Row>()
        r.rawQuery("SELECT * FROM $table WHERE pl = ? AND adult = ? AND k <> ? AND name LIKE ? ESCAPE '\\' LIMIT 400", arrayOf(me.s("pl"), me.l("adult").toString(), k, "%" + like(w) + "%")).use { c ->
            while (c.moveToNext()) { val o = row(c); if (FilmFix.same(t, FilmFix.T(o.s("name"), o.s("year"), o.s("img")))) out.add(o) }
        }
        return out.distinctBy { it.s("k") }.sortedBy { FilmFix.rank(it.s("name")) }.take(FilmFix.COPIES)
    }

    class Ep(val season: Int, val num: Int, val title: String, val url: String)

    fun episodes(seriesRow: Long): List<Ep> {
        val out = ArrayList<Ep>()
        // playlist della serie: per rimettere server, utente e password negli indirizzi (Playlist.packUrl)
        val pl = try { r.rawQuery("SELECT pl FROM series WHERE _id = ?", arrayOf(seriesRow.toString())).use { c -> if (c.moveToFirst()) K.pl(c.getString(0) ?: "") else null } } catch (_: Exception) { null }
        r.rawQuery("SELECT season, num, title, url FROM ep WHERE series = ? ORDER BY season, num, _id", arrayOf(seriesRow.toString())).use { c ->
            while (c.moveToNext()) {
                val u = c.getString(3) ?: ""
                out.add(Ep(c.getInt(0), c.getInt(1), c.getString(2) ?: "", if (u.startsWith(Playlist.PACK)) pl?.unpack(u) ?: u else u))
            }
        }
        return out
    }

    /* ---------------- ricerca ---------------- */
    /** [sub]: per i canali, il nome della cartella (due canali con lo stesso nome si distinguono così) */
    /** [score] = quanto è giusto il nome (0 = il migliore); [near] = nome solo simile: la parola cercata era scritta male */
    class Hit(val table: String, val id: Long, val name: String, val img: String, val cat: String, val k: String, val sub: String = "", val score: Float = 0f, val near: Boolean = false)

    /** testo cercato così com'è: % e _ sono lettere normali (es. «UK_BBC», «100%») */
    /** titoli di una classifica (titolo, anno) che la linea ha davvero, nell'ordine della classifica (vedi [Trend]) */
    fun findByTitles(table: String, titles: List<Pair<String, Int?>>, pls: List<String>, kids: Boolean, limit: Int = 10): List<Card> {
        val max = limit.coerceIn(0, 20)
        if (table != "vod" && table != "series" || pls.isEmpty() || max == 0) return emptyList()
        val plot = if (table == "series") "plot" else "''"
        val out = ArrayList<Card>()
        val seen = HashSet<String>()
        for ((title, year) in titles) {
            if (out.size >= max || title.isBlank()) break
            val q = base(pls, kids)
            q.where += " AND name LIKE ? ESCAPE '\\'"
            q.args.add("%${like(title)}%")
            r.rawQuery("SELECT _id, k, name, img, year, rating, $plot FROM $table WHERE ${q.where} ORDER BY added DESC, _id LIMIT 8", q.args.toTypedArray()).use { c ->
                while (c.moveToNext()) {
                    val card = Card(table, c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3) ?: "",
                        c.getString(4) ?: "", c.getString(5) ?: "", c.getString(6) ?: "")
                    if (TitleMatch.matches(card.name, card.year.toIntOrNull(), title, year) && seen.add(card.k)) {
                        out.add(card)
                        if (out.size >= max) break
                    }
                }
            }
        }
        return out
    }

    /**
     * 1 gennaio 2027: casella dentro Film e Serie, tutte le parole in qualunque ordine e senza badare agli accenti. Qui l'elenco lo
     * legge l'archivio riga per riga: nei nomi con lettere accentate ogni vocale cercata vale una lettera qualunque.
     */
    private fun wordsIn(q: Q, text: String) {
        for (w in SearchRule.words(text)) {
            q.where += " AND (name LIKE ? ESCAPE '\\' OR (${SearchRule.SQL_ACCENT} AND name LIKE ? ESCAPE '\\'))"
            q.args.add("%" + like(w) + "%")
            q.args.add("%" + like(w).replace(VOWELS, "_") + "%")
        }
    }
    private val VOWELS = Regex("[aeiou]")

    private fun like(t: String) = t.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    /** titolo cercato per chiave stabile (portale:numero), non cambia quando le liste si aggiornano */
    /** 4.1.29: il canale [id], che prima aveva la chiave [k]: quando le liste si aggiornano i numeri cambiano, la chiave no. null = non c'è più */
    fun liveOf(id: Long, k: String?): Row? {
        val r = one("live", id)
        return if (k.isNullOrEmpty() || r?.s("k") == k) r else oneByK("live", k)
    }

    fun oneByK(table: String, k: String): Row? =
        if (k.isEmpty()) null else r.rawQuery("SELECT * FROM $table WHERE k = ? LIMIT 1", arrayOf(k)).use { c -> if (c.moveToFirst()) row(c) else null }

    /** [cancel]: la ricerca si ferma a metà se il testo è già cambiato (OperationCanceledException) */
    /**
     * Ricerca per nome: la regola è in [SearchRule] (parole in qualunque ordine; spazi, trattini e accenti non contano).
     * L'archivio sceglie in fretta le righe possibili, poi [SearchRule.rank] tiene quelle giuste e le mette in ordine.
     * [near]: se con le parole giuste non c'è niente si provano i nomi simili (parola scritta male).
     */
    fun search(text: String, pls: List<String>, kids: Boolean, cancel: android.os.CancellationSignal? = null, area: Boolean = false, near: Boolean = false): List<Hit> {
        if (!SearchRule.ok(text) || pls.isEmpty()) return emptyList()
        val t = SearchRule.Q(text)
        if (t.words.isEmpty()) return emptyList()
        // i nomi delle cartelle dei canali: finiscono accanto a ogni canale trovato
        val catName = HashMap<String, String>()
        val qc = Q(if (pls.size == 1) "pl = ?" else "pl IN (" + pls.joinToString(",") { "?" } + ")", ArrayList(pls))
        r.rawQuery("SELECT id, name FROM cat WHERE kind = 'live' AND ${qc.where}", qc.args.toTypedArray(), cancel).use { c ->
            while (c.moveToNext()) catName[c.getString(0) ?: ""] = c.getString(1) ?: ""
        }
        val allWords = t.words.joinToString(" AND ") { "name LIKE ? ESCAPE '\\'" }
        val out = ArrayList<Hit>()
        for (table in listOf("live", "vod", "series")) {
            val live = table == "live"
            fun look(where: String, args: List<String>): List<Found> {
                val q = base(pls, kids, byKey = true, area = area) // nome «contiene»: lettura in fila della tabella, come prima
                q.where += " AND ($where)"
                q.args.addAll(args)
                return best(table, q, if (live) SearchRule.MAX_LIVE else SearchRule.MAX_VOD, cancel) { n ->
                    val x = SearchRule.rank(n, t); if (x < 0) SearchRule.NO else x.toFloat()
                }
            }
            val plain = "($allWords) OR ${SearchRule.SQL_ACCENT}"
            val args = t.words.map { "%" + like(it) + "%" }
            val joined = "${SearchRule.SQL_SQUASH} LIKE ? ESCAPE '\\'"
            val joinedArg = "%" + like(t.sq) + "%"
            // il confronto senza spazi è il più lento: sui canali sempre («motogp» e «moto gp» insieme, come prima), su film e serie,
            // che sono decine di migliaia, solo se con le parole non esce niente («spiderman»)
            var top = if (live && t.sq.isNotEmpty()) look("$plain OR $joined", args + joinedArg) else look(plain, args)
            if (top.isEmpty() && !live && t.sq.isNotEmpty()) top = look(joined, listOf(joinedArg))
            out.addAll(hits(table, top, catName, false, cancel))
        }
        if (out.isNotEmpty() || !near || !SearchRule.canFuzzy(t)) return out
        for (table in listOf("live", "vod", "series"))
            out.addAll(hits(table, best(table, base(pls, kids, byKey = true, area = area), SearchRule.MAX_NEAR, cancel) { SearchRule.fuzzy(it, t) }, catName, true, cancel))
        return out
    }

    private class Found(val id: Long, val name: String, val score: Float)

    /** i migliori [limit] nomi di [table] tra le righe di [q]; in memoria ne restano al più [limit], anche con 50.000 titoli */
    private fun best(table: String, q: Q, limit: Int, cancel: android.os.CancellationSignal?, score: (String) -> Float): List<Found> {
        val order = compareBy<Found>({ it.score }, { it.name })
        val top = java.util.PriorityQueue<Found>(limit + 1, java.util.Collections.reverseOrder(order)) // in testa il peggiore
        var n = 0
        r.rawQuery("SELECT _id, name FROM $table WHERE ${q.where}", q.args.toTypedArray(), cancel).use { c ->
            while (c.moveToNext()) {
                if (++n and 255 == 0) cancel?.throwIfCanceled()
                val name = c.getString(1) ?: continue
                val s = score(SearchRule.fold(name))
                if (s >= SearchRule.NO) continue
                top.add(Found(c.getLong(0), name, s))
                if (top.size > limit) top.poll()
            }
        }
        return top.sortedWith(order)
    }

    /** le righe intere dei nomi scelti, nello stesso ordine */
    private fun hits(table: String, top: List<Found>, catName: Map<String, String>, near: Boolean, cancel: android.os.CancellationSignal?): List<Hit> {
        if (top.isEmpty()) return emptyList()
        val img = if (table == "live") "logo" else "img"
        val byId = HashMap<Long, Hit>()
        val score = top.associate { it.id to it.score }
        r.rawQuery("SELECT _id, name, $img, cat, k FROM $table WHERE _id IN (${top.joinToString(",") { it.id.toString() }})", null, cancel).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val cat = c.getString(3) ?: ""
                byId[id] = Hit(table, id, c.getString(1) ?: "", c.getString(2) ?: "", cat, c.getString(4) ?: "", if (table == "live") catName[cat].orEmpty() else "", score[id] ?: 0f, near)
            }
        }
        return top.mapNotNull { byId[it.id] }
    }
}
