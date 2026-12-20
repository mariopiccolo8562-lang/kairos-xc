package com.kairos.xc

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteStatement
import android.util.JsonReader
import android.util.JsonToken
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/**
 * Caricamento delle playlist nell'archivio locale.
 * Xtream: le risposte JSON vengono lette «a flusso» (JsonReader) e scritte subito su disco;
 * M3U: riga per riga. In memoria non c'è mai la lista intera, anche con 100.000 titoli.
 * Durante l'aggiornamento l'app continua a mostrare i dati di prima (SQLite in modalità WAL).
 */
object Sync {
    @Volatile var running = false
        private set
    @Volatile var pct = 0
        private set
    @Volatile var error = ""
        private set
    /**
     * Aggiornamento chiesto dal pannello (comando «sync»): in silenzio, la Home e le Impostazioni non mostrano né l'avanzamento
     * né un eventuale errore (i controlli a distanza sono invisibili al cliente). Una richiesta del cliente lo rende visibile.
     */
    @Volatile var quiet = false
        private set

    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    fun listen(l: () -> Unit) { listeners.add(l) }
    fun unlisten(l: () -> Unit) { listeners.remove(l) }
    private var lastNotify = 0L
    private fun emit(force: Boolean) {
        val t = System.currentTimeMillis()
        if (!force && t - lastNotify < 400) return
        lastNotify = t
        ui { listeners.forEach { try { it() } catch (_: Throwable) {} } }
    }

    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "kx-sync").apply { isDaemon = true; priority = Thread.MIN_PRIORITY + 1 } }

    private fun sig(pls: List<Playlist>): String = pls.joinToString("§") { it.sig() }

    @Volatile private var failAt = 0L
    /** portale dell'ultimo errore: l'attesa di 30 minuti vale solo per lui, non per gli altri portali */
    @Volatile private var failKey = ""
    /** errori di fila sullo stesso portale, e quanto aspettare prima di riprovare: poco se il dispositivo è senza canali ([EmptyGuard.waitMs]) */
    @Volatile private var failN = 0
    @Volatile private var failWait = 30 * 60_000L
    private val retryR = Runnable { start() }
    /** una risposta vuota può essere un momento del server: la parte si richiede subito un'altra volta */
    private class EmptyOnce : Exception()
    /** 4.1.24: è partito un canale mentre la parte si scaricava: si lascia a metà (restano i dati di prima) e si rifà nei menu */
    private class Viewing : Exception()
    /** la parte in corso si può lasciare a metà (non i canali del primo caricamento, che servono subito) */
    @Volatile private var yieldToPlayer = false
    private fun viewingCheck() { if (yieldToPlayer && App.viewing()) throw Viewing() }

    /**
     * true = da scaricare, false = liste pronte, null = da controllare sul disco (una volta per portale: start() si chiama a ogni
     * schermata). Qui solo le impostazioni: l'archivio non si apre mai sul thread principale.
     */
    private fun needed(pls: List<Playlist>): Boolean? {
        val ids = pls.map { it.id }
        val key = ids.joinToString(",")
        // dopo un errore si riprova al massimo ogni 30 minuti (o subito con «Aggiorna liste»); senza canali si riprova prima
        if (failKey == key && System.currentTimeMillis() - failAt < failWait) return false
        if (!Vault.sameSig(Store.syncSigOf(ids), sig(pls)) || System.currentTimeMillis() - Store.syncAtOf(ids) > 12 * 3600_000L) return true
        // prima volta con la cassaforte: le liste M3U si riscaricano una volta, così nel database non resta l'indirizzo del server
        if (!Store.vaultDb && pls.any { !it.isXtream }) return true
        return if (dataOk == key) false else null
    }
    @Volatile private var dataOk = ""
    @Volatile private var diskCheck = ""

    /** archivio aperto e controllato sul thread delle liste: se mancano i dati di questo portale (es. archivio rifatto) si scaricano */
    private fun checkDisk(pls: List<Playlist>) {
        val ids = pls.map { it.id }
        val key = ids.joinToString(",")
        if (diskCheck == key) return
        diskCheck = key
        exec.execute {
            // 30 novembre 2026: «a posto» vuol dire anche avere i canali. Un portale rimasto senza canali (il server li aveva
            // mandati vuoti) li riscarica, anche se film e serie ci sono; non si insiste solo se la linea è davvero senza canali
            val has = Db.hasData(ids) && (Db.hasLive(ids) || pls.all { Store.emptyRuns(it.id, "live") >= EmptyGuard.LIVE_EMPTY_OK })
            diskCheck = ""
            if (has) { dataOk = key; Epg.schedule(pls) } else ui { if (!running && K.activeIds() == ids) start(force = true) }
        }
    }

    fun start(force: Boolean = false, quiet: Boolean = false) {
        if (running) { if (!quiet && force) this.quiet = false; return } // il cliente chiede le liste: si vede quello in corso
        val pls = K.active()
        if (pls.isEmpty()) return
        if (!force) when (needed(pls)) {
            false -> { Epg.schedule(pls); return } // liste a posto: si controlla solo se la guida XMLTV è da rileggere (ogni 8 ore)
            null -> { checkDisk(pls); return }
            true -> {}
        }
        running = true
        this.quiet = quiet
        dataOk = ""
        pct = 0
        error = ""
        emit(true)
        exec.execute { run(pls) }
    }

    /** sale ogni volta che una parte delle liste è pronta (prima i canali, poi film e serie) */
    @Volatile var phase = 0
        private set
    private val vers = java.util.concurrent.ConcurrentHashMap<String, Int>()
    /** sale quando [kind] (live / vod / series) è stato ricaricato: quella schermata si rilegge subito */
    fun ver(kind: String): Int = vers[kind] ?: 0
    private fun bump(kind: String) { vers[kind] = ver(kind) + 1 }
    /** contenuti per adulti riconosciuti di nuovo (Area): gli elenchi aperti si rileggono, niente da scaricare */
    fun relist() { listOf("live", "vod", "series").forEach { bump(it) }; phase++; emit(true) }

    /**
     * Prima i canali di tutte le playlist, poi i film, poi le serie: la TV in diretta si può usare
     * dopo pochi secondi anche sulle chiavette lente. Una transazione per parte e per playlist:
     * se una non risponde restano i suoi dati di prima e le altre si aggiornano lo stesso.
     */
    private fun run(pls: List<Playlist>) {
        val errors = ArrayList<String>()
        try {
            // VPN «sempre attiva»: le liste passano dalla VPN. 3.5.0: se non è attiva (fail-closed) le liste NON si scaricano,
            // in Home «Connessione protetta non disponibile · riprovo…» e nuovo tentativo tra 20 s
            if (!Vpns.awaitForced()) { vpnBlocked = true; throw Exception(VpnGate.BLOCKED_MSG) }
            val active = K.active()
            // 23 novembre 2026 (il titolare: «all'avvio ci mette una vita per caricare la lista»): tolta la prova di tutti gli
            // indirizzi prima delle liste (una richiesta per indirizzo, una dopo l'altra, fino a 13 s l'una, e sempre allo stesso
            // server). Il DNS di riserva entra solo se il server in uso non risponde (PortalReach qui sotto e il lettore).
            val db = Db.w
            val myIds = pls.map { it.id }
            // primo caricamento di questo portale: i canali servono subito; tutto il resto aspetta la fine della visione
            val firstLoad = !Db.hasData(myIds)
            // 4.1.24: anche la pulizia dei portali non più in uso riscrive l'archivio: mai mentre si guarda
            if (!firstLoad) {
                awaitNoPlayer()
                // l'attesa può durare ore (una partita): se intanto il pannello ha cambiato portale si lascia perdere qui. La pulizia qui
                // sotto terrebbe il portale di prima e toglierebbe dal disco le liste di quello appena scelto (parte subito il suo giro, sotto)
                if (K.activeIds() != myIds) return
            }
            // sul disco restano il portale in uso e quello usato prima (per tornarci al volo); gli altri si tolgono
            val assigned = K.playlists().map { it.id }
            val keep = (pls.map { it.id } + listOf(Store.plPrev).filter { it in assigned }).distinct()
            db.beginTransactionNonExclusive()
            try {
                Db.dropOthers(db, keep)
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
            val parts = listOf("live", "vod", "series")
            // le M3U si leggono in una volta sola (canali, film e serie sono nello stesso file)
            val jobs = ArrayList<Pair<Int, String>>()
            for (part in parts) pls.forEachIndexed { i, p -> if (p.isXtream || part == "live") jobs.add(i to part) }
            // 23 novembre 2026: lista dai DNS di riserva solo se serve: se il download dal server in uso fallisce si prova
            // un indirizzo di riserva (PortalReach) e si rifà quella parte. Prima si controllava ogni volta all'avvio (il titolare:
            // «all'avvio ci mette una vita per caricare la lista»)
            // 14 dicembre 2026 (il titolare: «perché alcune app non vede la lista completa?»): prima, se un pezzo non arrivava, film e
            // serie dopo si saltavano fino al giro successivo (mezz'ora). Ora si va avanti, i pezzi mancati si richiedono una volta alla
            // fine e solo dopo due errori di fila lo stesso server non si insiste (vedi PartPlan)
            val plan = PartPlan()
            val partErr = LinkedHashMap<Pair<Int, String>, String>()
            var aborted = false
            fun one(n: Int, i: Int, part: String, again: Boolean) {
                // portale cambiato durante lo scaricamento: si lascia perdere questo e si passa subito al nuovo
                if (aborted || K.activeIds() != myIds) { aborted = true; return }
                val p = pls[i]
                if (!again && plan.skip(p.id)) { plan.missed(i, part); return } // server che non risponde: non si insiste
                if (part != "live" || !firstLoad) {
                    awaitNoPlayer()
                    if (K.activeIds() != myIds) { aborted = true; return }
                }
                val from = n * 100 / jobs.size
                val span = 100 / jobs.size
                val step = { v: Int -> if (!again) setPct(from + v * span / 100) }
                var tries = 0
                var emptyTries = 0
                var halves = 0 // volte che questa parte è stata lasciata a metà per un canale partito
                val who = if (pls.size > 1) p.name + ": " else ""
                while (true) {
                var retry = false
                var pause = false
                var calm = false
                var soft = ""
                    yieldToPlayer = part != "live" || !firstLoad
                    db.beginTransactionNonExclusive()
                    try {
                        // prima di cancellare le liste vecchie: la linea risponde davvero? (pagina d'errore, linea scaduta…)
                        if (p.isXtream && part == "live") checkLine(p)
                        val had = if (p.isXtream) Db.countKind(db, p.id, part) else 0
                        if (p.isXtream) Db.dropKind(db, p.id, part) else Db.dropPlaylist(db, p.id)
                        val st = Stmts(db, i * 1_000_000L + parts.indexOf(part) * 300_000L)
                        if (p.isXtream) {
                            val got = xtream(p, st, part, step)
                            // 30 novembre 2026: una lista vuota non cancella più quello che c'era (vedi EmptyGuard)
                            if (got == 0 && emptyTries++ == 0) throw EmptyOnce()
                            val runs = if (got > 0) 0 else (Store.emptyRuns(p.id, part) + 1).coerceAtMost(99)
                            Store.setEmptyRuns(p.id, part, runs)
                            when (EmptyGuard.decide(part, had, got, runs)) {
                                EmptyGuard.Act.KEEP_OLD -> throw Exception(EmptyGuard.msg(part, kept = true))
                                EmptyGuard.Act.RETRY_SOON -> soft = EmptyGuard.msg(part, kept = false)
                                EmptyGuard.Act.TAKE -> {}
                            }
                        } else {
                            m3u(p, st, step)
                            // lista M3U senza canali (solo film): è così davvero, non si riscarica a ogni avvio
                            Store.setEmptyRuns(p.id, "live", if (Db.countKind(db, p.id, "live") == 0) EmptyGuard.LIVE_EMPTY_OK else 0)
                        }
                        db.setTransactionSuccessful()
                        plan.ok(p.id); partErr.remove(i to part)
                        if (!p.isXtream) Store.setPlOrigin(p.id, try { Playlist.origin(URL(Playlist.fixUrl(p.url))) } catch (_: Exception) { "" })
                    } catch (t: Throwable) {
                        // 4.1.24: canale partito a metà: niente errore e niente DNS di riserva, la parte si rifà quando si torna nei menu
                        if (t is Viewing) { retry = true; calm = true; halves++ }
                        else if (t is EmptyOnce) { retry = true; pause = true }
                        // il server non risponde: una volta sola si passa a un indirizzo di riserva e si rifà la parte
                        // (seconda verifica: al primo caricamento, se sono i canali a non arrivare, anche un server che resta muto si lascia
                        // per la riserva: senza nessuna lista non c'è un canale buono da proteggere, e la TV resterebbe a zero canali)
                        else if (tries++ == 0 && p.isXtream && (try { PortalReach.ensure(p, slowIsNo = firstLoad && part == "live") } catch (_: Throwable) { false })) retry = true else {
                            plan.failed(p.id, i, part, p.isXtream)
                            partErr[i to part] = who + (t.message ?: t.javaClass.simpleName)
                        }
                    } finally {
                        yieldToPlayer = false
                        db.endTransaction()
                    }
                // senza canali e nessuno da tenere: il resto (film, serie) si scarica lo stesso, ma si riprova presto
                if (soft.isNotEmpty()) errors.add(who + soft)
                if (!retry) break
                if (calm) { awaitNoPlayer(halves); if (K.activeIds() != myIds) { aborted = true; return } }
                if (pause) try { Thread.sleep(4_000) } catch (_: InterruptedException) {}
                }
                if (p.isXtream) bump(part) else parts.forEach { bump(it) }
                phase++
                emit(true)
            }
            jobs.forEachIndexed { n, (i, part) -> one(n, i, part, false) }
            // un altro tentativo, uno solo, per i pezzi mancati: con calma, il server può essere stato in affanno
            val again = plan.retry()
            if (!aborted && again.isNotEmpty()) {
                try { Thread.sleep(PartPlan.PAUSE_MS) } catch (_: InterruptedException) {}
                for ((i, part) in again) { if (aborted) break; one(0, i, part, true) }
            }
            errors.addAll(partErr.values.distinct())
            val ids = pls.map { it.id }
            if (aborted) {
                // niente da segnare: le liste di questo portale si completano quando si torna a usarlo
            } else if (errors.isEmpty()) {
                Store.setSynced(ids, sig(pls), System.currentTimeMillis())
                Store.vaultDb = true
                failAt = 0L
                failN = 0
                // scaricato senza errori (anche se il server ha mandato liste vuote): non si riscarica di continuo
                dataOk = ids.joinToString(",")
                Epg.syncCompleted(pls) // liste nuove: la guida XMLTV si rilegge in sottofondo (parte quando il caricamento è finito)
            } else markFailed(ids)
            // chiesto dal pannello: nessun errore a video (si riprova come sempre)
            error = if (quiet) "" else errors.joinToString(" · ")
        } catch (t: Throwable) {
            error = if (quiet) "" else (t.message ?: t.javaClass.simpleName)
            markFailed(pls.map { it.id })
        } finally {
            // liste nuove: le parole possono essere cambiate nel frattempo e la cronologia non deve tenere titoli per adulti
            try { Area.recheck(force = true) } catch (_: Throwable) {}
            running = false
            pct = 100
            phase++
            emit(true)
            // nel frattempo è stato scelto un altro portale: si scaricano subito le sue liste (mai lo stesso di nuovo)
            val done = pls.map { it.id }
            ui { if (K.activeIds() != done) start() }
        }
    }

    /**
     * Scaricamento non riuscito: quando riprovare. Con i canali di prima ancora al loro posto fra mezz'ora, come sempre;
     * senza canali fra 2, 5, 15 e poi 30 minuti, e da soli: non serve cambiare schermata né premere «Aggiorna liste».
     */
    private fun markFailed(ids: List<String>) {
        val key = ids.joinToString(",")
        failN = if (failKey == key) failN + 1 else 1
        failAt = System.currentTimeMillis()
        failKey = key
        val none = !Db.hasLive(ids)
        failWait = EmptyGuard.waitMs(none, failN)
        // VPN «sempre attiva» non disponibile (3.5.0): non è colpa delle liste, si riprova presto e da soli
        if (vpnBlocked) { vpnBlocked = false; failWait = VPN_RETRY_MS; failN = 0 }
        if (none || failWait == VPN_RETRY_MS) { val w = failWait + 2_000L; ui { App.main.removeCallbacks(retryR); App.main.postDelayed(retryR, w) } }
    }
    /** l'ultimo scaricamento non è partito perché la VPN «sempre attiva» non era su (vedi Vpns.awaitForced) */
    @Volatile private var vpnBlocked = false
    private const val VPN_RETRY_MS = 20_000L
    /** la Home mostra questo al posto di «Liste non aggiornate» quando è la VPN a mancare */
    val vpnWaiting: Boolean get() = error == VpnGate.BLOCKED_MSG

    /**
     * Niente scaricamenti pesanti (decine di MB) mentre un lettore è attivo, a schermo intero o nel riquadro:
     * si aspetta la chiusura della visione (controllo ogni 3 s), poi si riparte.
     * 4.1.24: senza più il limite di 30 minuti (dopo mezz'ora di partita le liste partivano lo stesso), e dopo una visione si
     * aspettano 15 secondi di menu, perché chi chiude un canale spesso ne apre subito un altro (vedi [Calma]).
     * [halves] = volte che la parte in corso è già stata lasciata a metà: ogni volta si aspettano menu più lunghi ([Calma.quietFor]).
     */
    private fun awaitNoPlayer(halves: Int = 0) {
        val c = Calma(Calma.quietFor(halves), watched = halves > 0)
        try {
            while (!c.go(App.viewing())) {
                waiting = true
                try { Thread.sleep(3_000) } catch (_: InterruptedException) { return }
            }
        } finally { waiting = false }
    }
    /** il caricamento è fermo ad aspettare i menu: in questo momento non scarica e non scrive niente. Senza più il limite di 30 minuti può
     *  restare così per ore, con [running] acceso: chi guarda [running] per sapere se l'app sta lavorando (la chiusura da sola dopo N
     *  minuti fermi, [Idle]) guarda anche questo, altrimenti con l'anteprima rimasta accesa non scatterebbe mai */
    @Volatile var waiting = false
        private set

    /** «Aggiorna liste» dalle Impostazioni (o dal pannello, [quiet]): si riprova subito anche dopo un errore */
    fun force(quiet: Boolean = false) {
        failAt = 0L
        failKey = ""
        failN = 0
        start(force = true, quiet = quiet)
    }

    private fun setPct(v: Int) {
        if (v != pct) { pct = v.coerceIn(0, 99); emit(false) }
    }

    /* ---------------- scrittura ---------------- */
    private class Stmts(db: SQLiteDatabase, base: Long) {
        val cat: SQLiteStatement = db.compileStatement("INSERT INTO cat(kind,id,name,ord,pl,adult) VALUES(?,?,?,?,?,?)")
        val live: SQLiteStatement = db.compileStatement("INSERT INTO live(k,pl,cat,num,name,logo,sid,url,epg,adult,qkey,q,hevc,arch) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)")

        /** versione del canale (chiave comune, qualità, HEVC) dopo gli altri campi */
        fun quality(name: String) {
            live.bindString(11, Quality.key(name))
            live.bindLong(12, Quality.rank(name).toLong())
            live.bindLong(13, if (Quality.hevc(name)) 1 else 0)
        }
        val vod: SQLiteStatement = db.compileStatement("INSERT INTO vod(k,pl,cat,name,img,sid,ext,url,rating,year,added,adult) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)")
        val series: SQLiteStatement = db.compileStatement("INSERT INTO series(k,pl,cat,name,img,sid,ext,url,rating,year,added,adult,plot) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)")
        val ep: SQLiteStatement = db.compileStatement("INSERT INTO ep(series,season,num,title,url) VALUES(?,?,?,?,?)")
        var ord = base // categorie nell'ordine delle playlist, anche quando sono unite

        fun addCat(kind: String, id: String, name: String, pl: String, adult: Boolean) {
            cat.clearBindings()
            cat.bindString(1, kind); cat.bindString(2, id); cat.bindString(3, name); cat.bindLong(4, ord++); cat.bindString(5, pl); cat.bindLong(6, if (adult) 1 else 0)
            cat.executeInsert()
        }
    }

    private fun SQLiteStatement.s(i: Int, v: String?) { if (v == null) bindNull(i) else bindString(i, v) }

    /** 4.1.13: solo il porno ([AreaRules.hardCat]) più le parole del pannello; i titoli solo con i nomi inequivocabili */
    private fun adultCat(s: String) = Area.isCat(s)
    private fun adult(s: String, live: Boolean) = AreaRules.hardTitle(s, live)

    /* ---------------- Xtream Codes ---------------- */
    /** una parte ([kind]: live / vod / series) di una playlist Xtream: le sue categorie e i suoi contenuti */
    private fun xtream(p: Playlist, st: Stmts, kind: String, step: (Int) -> Unit): Int {
        var got = 0
        val hs = Remote.hideSep
        val known = HashMap<String, Boolean>() // categoria → per adulti
        val catAction = when (kind) { "live" -> "get_live_categories"; "vod" -> "get_vod_categories"; else -> "get_series_categories" }
        eachObject(p.api(catAction) ?: return 0, K_CAT) { o ->
            val id = o["category_id"] ?: return@eachObject
            val name = (o["category_name"] ?: "").trim().ifEmpty { "Altro" }
            val key = p.id + ":" + kind + ":" + id
            if (known.containsKey(key)) return@eachObject
            val ad = adultCat(name)
            known[key] = ad
            st.addCat(kind, key, name, p.id, ad)
        }
        step(10)
        fun catOf(id: String?): Pair<String, Boolean> {
            val key = p.id + ":" + kind + ":" + (id ?: "")
            val ad = known[key]
            if (ad != null) return key to ad
            known[key] = false
            st.addCat(kind, key, "Altro", p.id, false)
            return key to false
        }
        when (kind) {
            "live" -> {
                var n = 0L
                eachObject(p.api("get_live_streams") ?: return 0, K_LIVE) { o ->
                    val sid = o["stream_id"] ?: return@eachObject
                    val name = (o["name"] ?: "").trim()
                    if (hs && sepName(name)) return@eachObject
                    val (cat, ad) = catOf(o["category_id"])
                    n++
                    val s = st.live
                    s.clearBindings()
                    s.bindString(1, p.id + ":" + sid); s.bindString(2, p.id); s.bindString(3, cat)
                    s.bindLong(4, o["num"]?.toDoubleOrNull()?.toLong() ?: n); s.bindString(5, name); s.s(6, o["stream_icon"])
                    s.bindString(7, sid); s.bindNull(8); s.s(9, o["epg_channel_id"]); s.bindLong(10, if (ad || adult(name, true)) 1 else 0)
                    st.quality(name)
                    // Catchup: il server registra i programmi passati di questo canale per N giorni
                    val arch = if (o["tv_archive"] == "1" || o["tv_archive"] == "true") (o["tv_archive_duration"]?.toDoubleOrNull()?.toLong() ?: 3L).coerceIn(1, 14) else 0L
                    s.bindLong(14, arch)
                    s.executeInsert()
                    got++
                }
            }
            "vod" -> eachObject(p.api("get_vod_streams") ?: return 0, K_VOD) { o ->
                val sid = o["stream_id"] ?: return@eachObject
                val name = (o["name"] ?: "").trim()
                if (hs && sepName(name)) return@eachObject
                val (cat, ad) = catOf(o["category_id"])
                val s = st.vod
                s.clearBindings()
                s.bindString(1, p.id + ":" + sid); s.bindString(2, p.id); s.bindString(3, cat); s.bindString(4, name)
                s.s(5, o["stream_icon"]); s.bindString(6, sid); s.s(7, o["container_extension"]); s.bindNull(8)
                s.s(9, o["rating"]); s.s(10, yearOf(o["year"] ?: o["releasedate"] ?: o["release_date"], name))
                s.bindLong(11, o["added"]?.toDoubleOrNull()?.toLong() ?: 0); s.bindLong(12, if (ad || adult(name, false)) 1 else 0)
                s.executeInsert()
                got++
            }
            // in modalità leggera la trama non si salva: non si legge nemmeno (testi lunghi, migliaia di serie)
            else -> eachObject(p.api("get_series") ?: return 0, if (App.lite) K_SERIES_LITE else K_SERIES) { o ->
                val sid = o["series_id"] ?: return@eachObject
                val name = (o["name"] ?: "").trim()
                if (hs && sepName(name)) return@eachObject
                val (cat, ad) = catOf(o["category_id"])
                val s = st.series
                s.clearBindings()
                s.bindString(1, p.id + ":s" + sid); s.bindString(2, p.id); s.bindString(3, cat); s.bindString(4, name)
                s.s(5, o["cover"]); s.bindString(6, sid); s.bindNull(7); s.bindNull(8)
                s.s(9, o["rating"]); s.s(10, yearOf(o["releaseDate"] ?: o["release_date"] ?: o["year"], name))
                s.bindLong(11, o["last_modified"]?.toDoubleOrNull()?.toLong() ?: 0); s.bindLong(12, if (ad || adult(name, false)) 1 else 0)
                // la trama arriva comunque aprendo la scheda: in modalità leggera non occupa spazio
                if (App.lite) s.bindNull(13) else s.s(13, o["plot"]?.take(600))
                s.executeInsert()
                got++
            }
        }
        step(100)
        return got
    }

    private val RX_YEAR = Regex("(19|20)\\d{2}")
    /** anno tra parentesi nel titolo, es. «Dune (2021)»: compilata una volta sola, non per ognuno dei titoli */
    private val RX_YEAR_NAME = Regex("\\((19|20)\\d{2}\\)")
    private fun yearOf(v: String?, name: String): String? {
        val t = v?.trim().orEmpty()
        RX_YEAR.find(t)?.let { return it.value }
        return RX_YEAR_NAME.find(name)?.value?.trim('(', ')')
    }

    /**
     * Linea Xtream attiva? player_api.php senza azione risponde con user_info: se «auth» è 0
     * (credenziali sbagliate, linea scaduta o disattivata) si segnala l'errore invece di svuotare le liste.
     */
    private fun checkLine(p: Playlist) {
        val x = p.xt ?: return
        val url = "${x.first}/player_api.php?username=${Playlist.enc(x.second)}&password=${Playlist.enc(x.third)}"
        val r = Http.text(url, connectMs = 20_000, readMs = 30_000)
        if (r.code >= 400) throw Exception("il server delle playlist ha risposto HTTP ${r.code}")
        val j = try { org.json.JSONObject(r.text) } catch (_: Exception) { throw Exception("il server delle playlist ha risposto con una pagina non valida") }
        val ui = j.optJSONObject("user_info") ?: return
        val auth = ui.opt("auth")?.toString() ?: "1"
        if (auth == "0" || auth == "false") throw Exception("linea non attiva sul server (utente, password o scadenza)")
        val st = ui.optString("status")
        if (st.isNotEmpty() && !st.equals("Active", true)) throw Exception("linea «$st» sul server")
    }

    /*
     * Campi letti da ogni voce delle risposte Xtream: tutti gli altri (descrizioni, link diretti, valutazioni doppie…) si saltano
     * senza crearne il valore. Con decine di migliaia di voci sono centinaia di migliaia di stringhe in meno per il garbage collector.
     */
    private val K_CAT = hashSetOf("category_id", "category_name")
    private val K_LIVE = hashSetOf("stream_id", "name", "category_id", "num", "stream_icon", "epg_channel_id", "tv_archive", "tv_archive_duration")
    private val K_VOD = hashSetOf("stream_id", "name", "category_id", "stream_icon", "container_extension", "rating", "year", "releasedate", "release_date", "added")
    private val K_SERIES = hashSetOf("series_id", "name", "category_id", "cover", "rating", "releaseDate", "release_date", "year", "last_modified", "plot")
    private val K_SERIES_LITE = K_SERIES - "plot"

    /** ogni oggetto di un array JSON (o dei valori di un oggetto), letto a flusso; di ogni oggetto solo i campi [keys] */
    private fun eachObject(url: String, keys: Set<String>, fn: (HashMap<String, String>) -> Unit) {
        val c = Http.open(url, connectMs = 20_000, readMs = 90_000)
        try {
            if (c.responseCode >= 400) throw Exception("il server delle playlist ha risposto HTTP ${c.responseCode}")
            val r = JsonReader(InputStreamReader(Http.stream(c), Charsets.UTF_8))
            r.isLenient = true
            // una sola mappa per tutta la risposta (la si svuota a ogni voce): [fn] la legge subito e non la conserva
            val m = HashMap<String, String>(32)
            // risposta vuota (alcuni server per le liste senza contenuti) = lista vuota
            val first = try { r.peek() } catch (_: java.io.EOFException) { return }
            when (first) {
                JsonToken.BEGIN_ARRAY -> {
                    r.beginArray()
                    while (r.hasNext()) { viewingCheck(); if (r.peek() == JsonToken.BEGIN_OBJECT) fn(flat(r, m, keys)) else r.skipValue() }
                    r.endArray()
                }
                JsonToken.BEGIN_OBJECT -> {
                    r.beginObject()
                    while (r.hasNext()) { viewingCheck(); r.nextName(); if (r.peek() == JsonToken.BEGIN_OBJECT) fn(flat(r, m, keys)) else r.skipValue() }
                    r.endObject()
                }
                // pagina HTML (blocco, errore del server…) o testo: non è una lista, le liste di prima restano
                else -> throw Exception("il server delle playlist ha risposto con una pagina non valida")
            }
            r.close()
        } finally {
            c.disconnect()
        }
    }

    private fun flat(r: JsonReader, m: HashMap<String, String>, keys: Set<String>): HashMap<String, String> {
        m.clear()
        r.beginObject()
        while (r.hasNext()) {
            val k = r.nextName()
            if (k !in keys) { r.skipValue(); continue } // campo non usato
            when (r.peek()) {
                JsonToken.STRING, JsonToken.NUMBER -> m[k] = r.nextString()
                JsonToken.BOOLEAN -> m[k] = r.nextBoolean().toString()
                JsonToken.NULL -> r.nextNull()
                JsonToken.BEGIN_ARRAY -> {
                    r.beginArray()
                    var first: String? = null
                    while (r.hasNext()) { if (first == null && r.peek() == JsonToken.STRING) first = r.nextString() else r.skipValue() }
                    r.endArray()
                    if (first != null) m[k] = first
                }
                else -> r.skipValue()
            }
        }
        r.endObject()
        return m
    }

    /* ---------------- M3U ---------------- */
    private val RX_SE = Regex("^(.*?)[\\s._-]*[sS](\\d{1,2})\\s?[eE](\\d{1,3})")
    private val RX_SE2 = Regex("[sS]\\d{1,2}\\s?[eE]\\d{1,3}")
    private val RX_VOD = Regex("\\.(mp4|mkv|avi|mov|m4v)(\\?|$)")

    private class Inf(val name: String, val logo: String, val group: String, val num: Long, val arch: Long)

    private fun attr(l: String, key: String): String {
        val i = l.indexOf("$key=\"")
        if (i < 0) return ""
        val s = i + key.length + 2
        val e = l.indexOf('"', s)
        return if (e < 0) "" else l.substring(s, e)
    }

    private fun m3u(p: Playlist, st: Stmts, step: (Int) -> Unit) {
        val hs = Remote.hideSep
        // server della lista quando si salva: nel database al suo posto va «kx:» (Playlist.packUrl)
        val po = try { Playlist.origin(URL(Playlist.fixUrl(p.url))) } catch (_: Exception) { "" } // lo stesso che poi va in Store.setPlOrigin
        val c = Http.open(Playlist.fixUrl(p.url), connectMs = 20_000, readMs = 120_000)
        try {
            if (c.responseCode >= 400) throw Exception("la playlist ha risposto HTTP ${c.responseCode}")
            val total = c.contentLength.toLong()
            var read = 0L
            val cats = HashMap<String, String>()
            val series = HashMap<String, Long>()
            val groups = HashMap<String, Boolean>()
            fun adultGroup(g: String) = groups.getOrPut(g) { adultCat(g) }
            fun cat(kind: String, group: String): String {
                val k = kind + "|" + group
                cats[k]?.let { return it }
                val id = p.id + ":" + kind + ":" + group
                cats[k] = id
                st.addCat(kind, id, group, p.id, adultGroup(group))
                return id
            }
            BufferedReader(InputStreamReader(Http.stream(c), Charsets.UTF_8), 64 * 1024).use { br ->
                var meta: Inf? = null
                var n = 0L
                while (true) {
                    val raw = br.readLine() ?: break
                    viewingCheck()
                    read += raw.length + 1
                    if (total > 0 && (n and 511L) == 0L) step((read * 100 / total).toInt().coerceIn(0, 99))
                    val l = raw.trim()
                    if (l.isEmpty()) continue
                    if (l[0] == '#') {
                        if (l.startsWith("#EXTINF")) {
                            val q = l.lastIndexOf('"')
                            val ci = l.indexOf(',', if (q > 0) q else 0)
                            val name = (if (ci >= 0) l.substring(ci + 1).trim() else "").ifEmpty { attr(l, "tvg-name") }
                            // Catchup nelle M3U: catchup-days="7" oppure tvg-rec="7"
                            val arch = (attr(l, "catchup-days").ifEmpty { attr(l, "tvg-rec") }).toDoubleOrNull()?.toLong()?.coerceIn(0L, 14L) ?: 0L
                            meta = Inf(name, attr(l, "tvg-logo"), attr(l, "group-title").ifEmpty { "Senza categoria" }, attr(l, "tvg-chno").toLongOrNull() ?: 0, arch)
                        }
                        continue
                    }
                    val m = meta ?: continue
                    meta = null
                    if (hs && sepName(m.name)) continue
                    n++
                    val low = l.lowercase()
                    val key = p.id + ":" + Integer.toHexString(Playlist.pathOf(l).hashCode())
                    val film = low.contains("/movie/") || (RX_VOD.containsMatchIn(low) && !low.contains("/series/"))
                    val ad = adultGroup(m.group) || adult(m.name, !film && !low.contains("/series/") && !RX_SE2.containsMatchIn(m.name))
                    if (film) {
                        val s = st.vod
                        s.clearBindings()
                        s.bindString(1, key); s.bindString(2, p.id); s.bindString(3, cat("vod", m.group)); s.bindString(4, m.name)
                        s.bindString(5, m.logo); s.bindNull(6); s.bindNull(7); s.bindString(8, Playlist.packUrl(l, po, p.user, p.pass))
                        s.bindNull(9); s.s(10, yearOf(null, m.name)); s.bindLong(11, n); s.bindLong(12, if (ad) 1 else 0)
                        s.executeInsert()
                    } else if (low.contains("/series/") || RX_SE2.containsMatchIn(m.name)) {
                        val sm = RX_SE.find(m.name)
                        val title = sm?.groupValues?.get(1)?.trim()?.ifEmpty { null } ?: m.name
                        val sk = m.group + "|" + title
                        val row = series[sk] ?: run {
                            val s = st.series
                            s.clearBindings()
                            s.bindString(1, p.id + ":s" + Integer.toHexString(sk.hashCode())); s.bindString(2, p.id); s.bindString(3, cat("series", m.group)); s.bindString(4, title)
                            s.bindString(5, m.logo); s.bindNull(6); s.bindNull(7); s.bindNull(8)
                            s.bindNull(9); s.s(10, yearOf(null, title)); s.bindLong(11, n); s.bindLong(12, if (ad) 1 else 0); s.bindNull(13)
                            s.executeInsert().also { series[sk] = it }
                        }
                        val e = st.ep
                        e.clearBindings()
                        e.bindLong(1, row); e.bindLong(2, sm?.groupValues?.get(2)?.toLongOrNull() ?: 1); e.bindLong(3, sm?.groupValues?.get(3)?.toLongOrNull() ?: n)
                        e.bindString(4, m.name); e.bindString(5, Playlist.packUrl(l, po, p.user, p.pass))
                        e.executeInsert()
                    } else {
                        val s = st.live
                        s.clearBindings()
                        s.bindString(1, key); s.bindString(2, p.id); s.bindString(3, cat("live", m.group))
                        s.bindLong(4, if (m.num > 0) m.num else n); s.bindString(5, m.name); s.bindString(6, m.logo)
                        s.bindNull(7); s.bindString(8, Playlist.packUrl(l, po, p.user, p.pass)); s.bindNull(9); s.bindLong(10, if (ad) 1 else 0)
                        st.quality(m.name)
                        s.bindLong(14, m.arch)
                        s.executeInsert()
                    }
                }
                // nessun contenuto: pagina d'errore o playlist sbagliata, le liste di prima restano
                if (n == 0L) throw Exception("la playlist è vuota o non è una M3U valida")
            }
            step(100)
        } finally {
            c.disconnect()
        }
    }
}

/* titoli «----NOME----», «##### SPORT #####», «★★★ CINEMA ★★★»: separatori del fornitore, non canali né film né serie
   (non si aprono: davano «io_bad_http_status») → non si mostrano. Stessa regola di Kairos Pro; «...E giustizia per tutti» resta */
private val RX_SEP = Regex("""^[\s\-—=#*_~▬═━─•●◆★☆✦|+<>]{3,}|^[\s\-—=#*_~▬═━─•●◆★☆✦|+<>.:]{2,}.*[\-—=#*_~▬═━─•●◆★☆✦|+<>]{2,}\s*$""")
private val RX_SEP4 = Regex("""[\-—=#▬═━─_*~]{4,}""")
internal fun sepName(raw: String): Boolean {
    val n = raw.trim()
    if (n.isEmpty()) return true
    if (RX_SEP4.containsMatchIn(n)) return true
    return RX_SEP.containsMatchIn(n) && n.count { it.isLetterOrDigit() } < n.length * 0.85
}
