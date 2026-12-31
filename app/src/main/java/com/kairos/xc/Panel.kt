package com.kairos.xc

import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

/* ====================================================================== */
/* Dati che arrivano dal pannello Kairos (/api/player/register)            */
/* ====================================================================== */

class Playlist(
    val id: String, val name: String, val type: String, val url: String,
    val host: String, val user: String, val pass: String, val tag: String,
    val alts: List<String> = emptyList(), val altNames: List<String> = emptyList(),
    val mainName: String = "", val mode: String = "auto",
    /** 24 novembre 2026: "ok" / "warn" se la lista passa dal Ponte del fornitore (stato del Ponte), "" altrimenti */
    val ponte: String = "",
) {
    val isXtream: Boolean get() = type == "xtream" && host.isNotEmpty() && user.isNotEmpty()

    /** server Xtream (anche ricavato da un link M3U get.php?username=…&password=…): guida TV e schede */
    val xt: Triple<String, String, String>?
        get() = if (isXtream) Triple(Portals.host(this), user, pass)
        else try {
            val u = URL(fixUrl(url))
            val q = query(u.query ?: "")
            val us = q["username"]
            val pw = q["password"]
            if (!us.isNullOrEmpty() && !pw.isNullOrEmpty() && u.path.endsWith(".php", ignoreCase = true)) Triple(Portals.host(this), us, pw) else null
        } catch (_: Exception) { null }

    /** guida completa del server (XMLTV): la legge Epg in sottofondo */
    fun xmltvUrl(): String? = xt?.let { "${it.first}/xmltv.php?username=${enc(it.second)}&password=${enc(it.third)}" }

    fun api(action: String, extra: String = ""): String? {
        val x = xt ?: return null
        return "${x.first}/player_api.php?username=${enc(x.second)}&password=${enc(x.third)}&action=$action$extra"
    }

    fun liveUrl(sid: String, ext: String): String? = xt?.let { "${it.first}/live/${enc(it.second)}/${enc(it.third)}/$sid.$ext" }
    fun movieUrl(sid: String, ext: String): String? = xt?.let { "${it.first}/movie/${enc(it.second)}/${enc(it.third)}/$sid.${ext.ifEmpty { "mp4" }}" }
    fun episodeUrl(id: String, ext: String): String? = xt?.let { "${it.first}/series/${enc(it.second)}/${enc(it.third)}/$id.${ext.ifEmpty { "mp4" }}" }

    fun origin(): String = Portals.host(this)

    /** firma senza il server: se il pannello cambia DNS la lista non si ricarica da capo */
    fun sig(): String = id + "|" + type + "|" + user + "|" + pass + "|" + (if (isXtream) "" else pathOf(url))

    /** Cassaforte (21 novembre 2026): nel database dei canali al posto del server c'è «kx:», e utente e password, quando
        sono un pezzo del percorso, diventano «@U@» e «@P@». Si rimettono leggendo la riga (Db.row, Db.episodes): il resto
        dell'app vede gli indirizzi come prima. Salvano indirizzi solo le liste M3U: le Xtream li ricostruiscono dal numero */
    fun unpack(u: String): String = Playlist.unpackUrl(u, Store.plOrigin(id).ifEmpty { origin() }, user, pass)

    /** indirizzo salvato con il server vecchio → server attuale della playlist (cambio DNS dal pannello) */
    fun fix(stored: String): String {
        val old = Store.plOrigin(id)
        val now = origin()
        return Playlist.rebaseOrigin(stored, old, now)
    }

    companion object {
        const val PACK = "kx:"
        /** [origin] = server della playlist quando si salva la lista (Store.plOrigin) */
        fun packUrl(u: String, origin: String, user: String, pass: String): String {
            if (u.isEmpty() || origin.isEmpty() || u.startsWith(PACK) || !u.startsWith(origin)) return u
            if (u.length > origin.length && u[origin.length] !in charArrayOf('/', '?', '#')) return u
            return PACK + creds(u.substring(origin.length), user, pass, true)
        }
        fun unpackUrl(u: String, origin: String, user: String, pass: String): String =
            if (!u.startsWith(PACK) || origin.isEmpty()) u else origin + creds(u.substring(PACK.length), user, pass, false)
        private fun creds(path: String, user: String, pass: String, hide: Boolean): String {
            if (user.length < 3 && pass.length < 3) return path
            val q = path.indexOf('?').let { if (it < 0) path.length else it }
            val seg = path.substring(0, q).split('/').map { s ->
                if (hide) when { user.length >= 3 && s == user -> "@U@"; pass.length >= 3 && s == pass -> "@P@"; else -> s }
                else when (s) { "@U@" -> user; "@P@" -> pass; else -> s }
            }
            return seg.joinToString("/") + path.substring(q)
        }

        internal fun rebaseOrigin(stored: String, old: String, now: String): String =
            if (old.isNotEmpty() && now.isNotEmpty() && old != now && stored.startsWith(old) &&
                (stored.length == old.length || stored[old.length] in charArrayOf('/', '?', '#'))) {
                now + stored.substring(old.length)
            } else stored

        fun from(o: JSONObject): Playlist {
            fun strings(key: String): List<String> {
                val a = o.optJSONArray(key) ?: return emptyList()
                return (0 until a.length()).mapNotNull { i -> a.optString(i).takeIf { it.isNotEmpty() && it != "null" } }
            }
            return Playlist(
                o.optString("id"), o.optString("name"), o.optString("type"), o.optString("url"),
                o.optString("host"), o.optString("username"), o.optString("password"), o.optString("tag"),
                strings("alts"), strings("altNames"), o.optString("mainName"), o.optString("mode").takeIf { it in listOf("auto", "main", "alt", "rot") } ?: "auto",
                o.optString("ponte").takeIf { it == "ok" || it == "warn" } ?: "",
            )
        }
        fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        /** 3.5.0: indirizzo di un server delle linee. «auto» (di serie): http resta (Http sceglie https se il server lo ha valido),
            senza schema → http://; «solo https» (`httpsOnly` dal pannello): tutto in https. Vedi [NetPolicy.fix] */
        fun fixUrl(u: String): String = NetPolicy.fix(u)
        fun origin(u: URL): String = u.protocol + "://" + u.host + (if (u.port > 0) ":" + u.port else "")
        fun pathOf(u: String): String = try { val x = URL(fixUrl(u)); x.path + "?" + (x.query ?: "") } catch (_: Exception) { u }
        fun query(q: String): Map<String, String> = q.split('&').mapNotNull {
            val i = it.indexOf('=')
            if (i <= 0) null else try {
                URLDecoder.decode(it.substring(0, i), "UTF-8") to URLDecoder.decode(it.substring(i + 1), "UTF-8")
            } catch (_: Exception) { null }
        }.toMap()
    }
}

class Profile(val id: String, var name: String, var avatar: String, var kids: Boolean, var pl: String) {
    fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("avatar", avatar).put("kids", kids).put("pl", pl)
    companion object {
        fun from(o: JSONObject) = Profile(o.optString("id"), o.optString("name"), o.optString("avatar", "a1").ifEmpty { "a1" }, o.optBoolean("kids"), o.optString("pl", "all").ifEmpty { "all" })
    }
}

class Msg(val id: String, val title: String, val body: String, val level: String)
class Conn(val name: String, val model: String, val me: Boolean)

class Account(
    val primary: Boolean, val owner: String, val maxConn: Int, val conns: List<Conn>,
    val maxProfiles: Int, val profiles: List<Profile>, val canEdit: Boolean,
    val maxStreams: Int, val plMode: String, val plDefault: String,
) {
    companion object {
        fun from(o: JSONObject?): Account? {
            if (o == null) return null
            val cs = o.optJSONArray("conns") ?: JSONArray()
            val ps = o.optJSONArray("profiles") ?: JSONArray()
            return Account(
                o.optBoolean("primary", true), o.optString("owner"), o.optInt("maxConn", 1),
                (0 until cs.length()).mapNotNull { cs.optJSONObject(it) }.map { Conn(it.optString("name"), it.optString("model"), it.optBoolean("me")) },
                o.optInt("maxProfiles", 0), (0 until ps.length()).mapNotNull { ps.optJSONObject(it) }.map { Profile.from(it) },
                o.optBoolean("canEdit", true), o.optInt("maxStreams", 0),
                if (o.optString("plMode") == "split") "split" else "merge", o.optString("plDefault"),
            )
        }
    }
}

class State(
    val status: String, val name: String, val expires: String, val settings: JSONObject,
    val playlists: List<Playlist>, val messages: List<Msg>, val account: Account?,
    val vpnMode: String, val vpnConf: String, val perms: JSONObject?,
    /** messaggio della manutenzione (status «maintenance») */
    val maintMsg: String = "",
    /**
     * Impronta dell'account dal pannello (profili, profili massimi, blocco delle modifiche, intestatario, connessioni):
     * arriva con l'apertura e con ogni battito; se cambia, lo stato si rilegge. Vuota = pannello che non la manda.
     */
    val af: String = "",
    /**
     * Scudo VPN da mostrare comunque (dal pannello, voce «shield»): la VPN la gestisce il fornitore, anche quando è spenta o il
     * cliente non può toccarla. Al tocco l'app dice «VPN gestita dal fornitore». Assente = pannello che non la manda.
     */
    val vpnShield: Boolean = false,
    /**
     * «Blocco totale» dell'aggiornamento (pannello, 19 novembre 2026): versione che va installata per rientrare. Arriva con lo
     * stato «maintenance» quando l'app è più vecchia dell'ultima pubblicata: la schermata mostra «Aggiornamento obbligatorio» e
     * il tasto «Aggiorna ora». Vuota = manutenzione vera, o pannello che non la manda.
     */
    val updLock: String = "",
    /**
     * 3.5.0 (dicembre 2026): campo `allowHttp` del pannello. Dal 6 dicembre 2026 (sera) si legge solo per compatibilità e non decide
     * più niente: di serie l'app è in «auto» (https quando il server lo ha valido, altrimenti http). Vedi [httpsOnly] e [NetPolicy].
     */
    val allowHttp: Boolean = false,
    /**
     * 3.5.0 (6 dicembre 2026, sera): «Solo https» per QUESTO dispositivo (campo `httpsOnly`, facoltativo: assente = false = «auto»).
     * Con true niente http verso le linee: come la 3.5.0 di prima, messaggio chiaro [NetPolicy.CLEAR_MSG]. Vedi [NetPolicy].
     */
    val httpsOnly: Boolean = false,
    /**
     * VPN «Sempre attiva» a prova di caduta (`vpn.strict`). 3.5.2: rigida SOLO con `vpn.strict: true` esplicito dal pannello;
     * assente o false = come prima della 3.5.0 (dopo l'attesa si va avanti anche senza VPN). Vedi [VpnGate].
     */
    val vpnStrict: Boolean = false,
    /**
     * 3.5.0 (6 dicembre 2026): «Aggiornamenti app» decisi dal pannello per QUESTO dispositivo: "auto" (di serie) | "block" | "ask".
     * Vuoto = pannello che non lo manda = auto, come oggi. Vedi [UpdGate] e CONTRATTO-UPD.md.
     */
    val updMode: String = "",
) {
    val active: Boolean get() = status == "active"
    fun perm(k: String): Boolean = perms?.optBoolean(k, true) ?: true
    fun setting(k: String): String = settings.optString(k, "")
    /** permessi spenti dal pannello, in forma confrontabile con quella del battito */
    fun offPerms(): String {
        val p = perms ?: return ""
        val out = ArrayList<String>()
        val it = p.keys()
        while (it.hasNext()) { val k = it.next(); if (!p.optBoolean(k, true)) out.add(k) }
        return out.sorted().joinToString(",")
    }

    companion object {
        fun parse(j: JSONObject): State {
            val pls = j.optJSONArray("playlists") ?: JSONArray()
            val ms = j.optJSONArray("messages") ?: JSONArray()
            val vpn = j.optJSONObject("vpn")
            return State(
                j.optString("status", "pending"), j.optString("name"), j.optString("expires"),
                j.optJSONObject("settings") ?: JSONObject(),
                (0 until pls.length()).mapNotNull { pls.optJSONObject(it) }.map { Playlist.from(it) },
                (0 until ms.length()).mapNotNull { ms.optJSONObject(it) }.map { Msg(it.optString("id"), it.optString("title"), it.optString("body"), it.optString("level")) },
                Account.from(j.optJSONObject("account")),
                vpn?.optString("mode", "off") ?: "off", vpn?.optString("conf", "") ?: "",
                j.optJSONObject("perms"),
                j.optString("maintMsg"),
                j.optString("af"),
                vpnShield = vpn?.optBoolean("shield") == true,
                updLock = j.optJSONObject("updLock")?.optString("version", "").orEmpty(),
                allowHttp = j.optBoolean("allowHttp", false),
                httpsOnly = j.optBoolean("httpsOnly", false),
                vpnStrict = vpn?.optBoolean("strict", false) == true, // 3.5.2: assente = non rigida
                updMode = j.optString("updMode", ""),
            )
        }
        fun locked() = State("locked", "", "", JSONObject(), emptyList(), emptyList(), null, "off", "", null)
    }
}

/* ====================================================================== */
/* API del pannello                                                       */
/* ====================================================================== */

object Panel {
    @Volatile var state: State? = null
    /** l'ultimo battito è stato rifiutato (403): va riletto lo stato */
    @Volatile var hbDenied = false

    class Err(msg: String) : Exception(msg)

    val base: String get() = Store.server.trimEnd('/')
    val model: String get() = (Build.MANUFACTURER + " " + Build.MODEL).trim().take(80)
    /** versione mostrata nel pannello (Utenti online): si distingue da KAIROS TV */
    val ver: String get() = ("xc " + BuildConfig.VERSION_NAME).take(20)

    private fun auth(): JSONObject = JSONObject().put("code", Store.code).put("secret", Store.secret)
    /** 4.1.29: di quale apertura dell'app è la richiesta, e quale numero ha ([Sessione]) */
    private fun JSONObject.segno(s: Sessione.Segno = Sessione.ora.segna()): JSONObject = put("sid", s.sid).put("sq", s.sq)

    /** indirizzi di riserva del pannello, in ordine: quello compilato e quelli precedenti (KAIROS_SERVER_URL_OLD), mai quello in uso */
    internal fun fallbacks(current: String): List<String> =
        (listOf(BuildConfig.SERVER_URL) + BuildConfig.SERVER_URL_OLD.split(',')).map { it.trim().trimEnd('/') }
            .filter { it.startsWith("https://") && it != current }.distinct()

    private fun post(path: String, body: JSONObject, connectMs: Int = 12_000, readMs: Int = 20_000): Pair<Int, JSONObject?> {
        if (base.isEmpty()) throw Err("Server non configurato")
        // verso il pannello l'app si presenta con il suo nome (UA_PANEL): è così che il pannello la riconosce. Mai verso le linee
        fun send(at: String): Http.Resp? = try { Http.text(at + path, "POST", body.toString(), connectMs, readMs, ua = Http.UA_PANEL, strict = true) } catch (_: Exception) { null }
        val r = send(base)
        val j = r?.let { PanelReply.json(it.text) }
        // il pannello non risponde, oppure a questo indirizzo c'è una pagina d'errore (4 dicembre 2026: workers.dev spento dava la
        // pagina 404 di Cloudflare) o un errore del server: si riprova con l'indirizzo dell'app e poi con quelli precedenti.
        // Una riserva si accetta solo se risponde da pannello (PanelReply.usable), mai con un'altra pagina d'errore
        if (r == null || PanelReply.broken(r.code, j)) {
            for (home in fallbacks(base)) {
                val r2 = send(home) ?: continue
                val j2 = PanelReply.json(r2.text)
                if (PanelReply.usable(r2.code, j2)) { Store.server = home; return r2.code to j2 }
            }
            if (r == null) throw Err("Impossibile raggiungere il server")
        }
        return r.code to j
    }

    /** ultimo stato salvato: l'app parte subito anche senza rete */
    fun loadCached(): State? {
        state?.let { return it }
        val t = Store.stateJson
        if (t.isEmpty()) return null
        return try { State.parse(JSONObject(t)).also { state = it; NetPolicy.allowHttp = it.allowHttp; NetPolicy.httpsOnly = it.httpsOnly } } catch (_: Exception) { null }
    }

    /** l'altro segreto ha avuto un «no» vero dal pannello in questa esecuzione: non si insiste (il pannello limita le richieste) */
    @Volatile private var altDone = false
    /** 3.5.2: prove con l'altro segreto cadute per rete o 429, e quando si può riprovare (attesa crescente, Identity.altDelayMs) */
    @Volatile private var altFails = 0
    @Volatile private var altNextAt = 0L

    private fun registerOnce(secret: String): Pair<Int, JSONObject?> =
        // «ver» anche all'apertura (3.5.0): il pannello riconosce l'app anche dal campo, non solo dal nome (User-Agent)
        post("/api/player/register", JSONObject().put("code", Store.code).put("secret", secret).put("model", model).put("ver", ver).put("ram", Line.ramMb()).segno()) // 3.5.5: memoria vera (profilo Piano solo fino a 1,3 GB)

    fun register(): State {
        var (code, j) = registerOnce(Store.secret)
        val now = android.os.SystemClock.elapsedRealtime()
        if (code == 403 && j?.optString("status") == "locked" && !altDone && now >= altNextAt) {
            // 6 dicembre 2026: il pannello conosce la TV con l'altro segreto (vedi Store.altSecret): si prova con quello.
            // 3.5.2: se la prova cade per rete, 429 o 5xx si riprova più tardi con attesa crescente (prima una volta sola per processo)
            val alt = Store.altSecret()
            if (alt.isEmpty()) altDone = true
            else {
                val (c2, j2) = try { registerOnce(alt) } catch (_: Exception) { -1 to null }
                when (Identity.altOutcome(c2, j2 != null)) {
                    "ok" -> { Store.adoptSecret(alt); code = c2; j = j2; altFails = 0; altNextAt = 0L }
                    "retry" -> { altFails++; altNextAt = now + Identity.altDelayMs(altFails) }
                    else -> altDone = true
                }
            }
        }
        if (j == null) throw Err("Il server ha risposto con una pagina non valida (HTTP $code)")
        if (code == 403 && j.optString("status") == "locked") return State.locked().also { state = it; Store.stateJson = "" }
        altDone = false; altFails = 0; altNextAt = 0L
        if (code == 429) throw Err("Troppe richieste: riprovo tra poco")
        if (code >= 400) throw Err(j.optString("error").ifEmpty { "Errore del server (HTTP $code)" })
        val s = State.parse(j)
        NetPolicy.allowHttp = s.allowHttp // letto per compatibilità: non decide più niente (6 dicembre 2026, sera)
        NetPolicy.httpsOnly = s.httpsOnly // «Solo https» per questo dispositivo; assente = «auto» (https quando il server lo ha valido)
        Updater.setMode(UpdGate.fromRegister(s.updMode)) // «Aggiornamenti app» del pannello: campo assente = auto, come oggi
        if (j.has("rc")) Remote.apply(j.optJSONObject("rc"), j.optString("rcv")) // impostazioni imposte dal pannello
        if (j.has("reg")) try { Regole.arrive(j.optJSONObject("reg"), App.viewing(), System.currentTimeMillis()) } catch (_: Throwable) {} // 4.1.31
        if (j.has("debt")) Debt.update(j.optString("debt"), j.optJSONObject("debtMode")) // avviso del debito e come mostrarlo
        // il pannello può indicare un nuovo indirizzo per sé stesso (Impostazioni → server): dalla 3.5.0 solo verso i domini
        // compilati nell'app (BuildConfig.PANEL_HOSTS, vedi PanelHosts): nessuno può portare le TV su un pannello qualunque
        val mv = s.setting("serverUrl").trimEnd('/')
        if (mv.startsWith("https://") && mv != base && PanelHosts.allowed(mv, BuildConfig.PANEL_HOSTS)) {
            // si passa al nuovo indirizzo solo se risponde davvero (un errore di battitura non blocca tutte le TV)
            // e che a rispondere sia proprio il pannello Kairos ({"service":"kairos"}), non una pagina qualunque con «200»
            val ok = try { Http.text("$mv/api/player/ping", connectMs = 8_000, readMs = 8_000, ua = Http.UA_PANEL, strict = true).let { PanelReply.isKairosPing(it.code, it.text) } } catch (_: Exception) { false }
            if (ok) Store.server = mv
        }
        // nella copia salvata resta solo la modalità VPN, mai la configurazione (solo in memoria)
        val cache = JSONObject(j.toString())
        cache.remove("vpn")
        cache.remove("reg")
        // 3.5.2: anche «strict» (prima mancava: la copia salvata si rileggeva sempre come rigida)
        cache.put("vpn", JSONObject().put("mode", s.vpnMode).put("shield", s.vpnShield).put("strict", s.vpnStrict))
        // manutenzione: resta l'ultimo stato buono, l'abbonamento non è cambiato
        if (s.status != "maintenance") Store.stateJson = if (s.active) cache.toString() else ""
        state = s
        return s
    }

    /**
     * Cambio del segreto del dispositivo (3.5.0, vedi [Rekey] e CONTRATTO-REKEY.md): POST /api/player/rekey con il segreto di
     * oggi e quello nuovo; solo con «ok» l'app passa al nuovo. Da chiamare dopo un register riuscito, fuori dal thread principale.
     * Pannello vecchio (rotta assente) o errore: si riprova più tardi, l'app continua col segreto di oggi. Nessuna eccezione.
     */
    fun rekey() {
        val now = System.currentTimeMillis()
        if (!Store.rekeyPending() || !Rekey.due(Store.rekeyNextAt, now)) return
        val fresh = Store.rekeyNewSecret()
        if (!Rekey.validSecret(fresh)) return
        val (code, ok) = try {
            val (c, j) = post("/api/player/rekey", auth().put("newSecret", fresh).put("ver", ver), 8_000, 10_000)
            c to (if (j != null && j.has("ok")) j.optBoolean("ok", false) else null)
        } catch (_: Exception) { 0 to null }
        val o = Rekey.outcome(code, ok)
        if (o == Rekey.Outcome.COMMIT) Store.commitRekey() else Store.rekeyNextAt = Rekey.nextAt(o, now)
    }

    /**
     * Battito. [vis] = app in primo piano (menu o visione); false = «vado in sfondo», con state idle. 4.1.29: [seg] = di quale apertura
     * dell'app è ([Sessione]); [ms] = quanto aspettare il pannello (0 = come sempre).
     * Risposta: codice HTTP (0 = pannello non raggiungibile) e corpo; 429 = troppo presto, nel corpo «wait» in secondi.
     */
    fun heartbeat(w: Pulse.Watch?, kickAck: Long, vpnOn: Boolean, screen: String, stats: JSONObject?, vis: Boolean = true, seg: Sessione.Segno = Sessione.ora.segna(), ms: Int = 0): Pair<Int, JSONObject?> {
        val nt = Net.type() // una volta sola per battito (prima due chiamate al sistema)
        val b = auth()
            .put("state", w?.state ?: "idle").put("title", w?.title ?: "").put("ch", w?.ch ?: "").put("chId", w?.chId ?: "")
            .put("group", w?.group ?: "").put("pl", w?.pl ?: "").put("prof", K.profile()?.name ?: "")
            .put("ver", ver).put("ui", "").put("model", model).put("screen", screen.take(20))
            .put("net", JSONObject().put("type", nt).apply { if (nt == "wifi") Net.rssi().takeIf { it != 0 }?.let { put("rssi", it) }; put("line", Line.line()); if (Line.bw > 0) put("bw", Math.round(Line.bw / 100_000.0) / 10.0); put("dev", Line.device()) })
            .put("vpn", if (vpnOn) "on" else "off")
            .put("sdns", if (Remote.sdns) (if (vpnOn) "vpn" else DnsShield.state) else "") // DNS cifrato: on, asking, denied, error, other, off; vpn = già nel tunnel
            .put("vis", vis) // presenza: in primo piano o appena andata in sfondo (subito non in linea)
            .segno(seg)
        // diagnostica in «Online ora»: codec, decodifica, blocchi, fotogrammi persi, qualità ridotta
        if (stats != null) b.put("stats", stats)
        // 4.1.12: a che punto è l'aggiornamento (UpdState: stato da un elenco chiuso, niente indirizzi)
        UpdState.json()?.let { b.put("upd", it) }
        // ultimo speed test chiesto dal pannello (dl, ul, ping, jitter, t), come Kairos Pro: lo si riscrive solo se cambia «t»
        SpeedTest.beat?.let { b.put("speed", it) }
        if (kickAck > 0) b.put("kickAck", kickAck)
        b.put("cfg", Remote.snapshot()).put("rcv", Store.rcv) // controllo remoto: impostazioni attuali e configurazione applicata
        return try {
            val r = if (ms > 0) post("/api/player/heartbeat", b, ms, ms) else post("/api/player/heartbeat", b)
            // dispositivo eliminato o non più riconosciuto dal pannello: si rilegge subito lo stato
            if (r.first == 401 || r.first == 403) hbDenied = true
            r
        } catch (_: Exception) { 0 to null }
    }

    /** conferma al pannello di un comando del controllo remoto: true = ricevuta */
    fun cmdAck(id: Long, ok: Boolean, info: String): Boolean = try {
        val (c, j) = post("/api/player/cmd", auth().put("id", id).put("ok", ok).put("info", info.take(200)), 8_000, 10_000)
        c in 200..299 && j?.optBoolean("ok", false) == true
    } catch (_: Exception) { false }

    /** «Chiedi al fornitore»: act = list | send. Solleva [Err] con il testo del pannello se non va */
    fun chat(act: String, text: String = ""): List<Chat.Msg> {
        val (c, j) = post("/api/player/chat", auth().put("act", act).put("text", text.take(300)), 8_000, 12_000)
        if (c !in 200..299 || j == null) throw Err(j?.optString("error")?.ifEmpty { null } ?: "Il fornitore non è raggiungibile adesso: riprova tra poco")
        return Chat.parse(j)
    }

    /** temi fra cui può scegliere il cliente, oltre ai sei stili: id, nome, stile, versione, miniatura (indirizzo o data:) */
    class ThemeItem(val id: String, val name: String, val base: String, val v: Long, val mini: String)
    fun themeList(): List<ThemeItem> {
        val (c, j) = post("/api/player/tema", auth().put("act", "list"), 8_000, 12_000)
        val a = if (c in 200..299) j?.optJSONArray("items") else null
        return if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optJSONObject(it) }
            .map { ThemeItem(it.optString("id"), it.optString("n"), it.optString("b"), it.optLong("v"), it.optString("m")) }.filter { it.id.isNotEmpty() && it.v > 0 }
    }
    /** foto di un tema (JPEG, PNG o WebP); null = non c'è o non è per questa TV */
    fun themePhoto(id: String): ByteArray? {
        val (c, j) = post("/api/player/tema", auth().put("act", "img").put("id", id), 10_000, 30_000)
        val s = if (c in 200..299) j?.optString("img").orEmpty() else ""
        return dataImage(s)
    }
    /** «data:image/…;base64,…» → byte; null se non è un'immagine */
    fun dataImage(s: String): ByteArray? {
        val i = s.indexOf(";base64,")
        if (i < 0 || !s.startsWith("data:image/")) return null
        return try { android.util.Base64.decode(s.substring(i + 8), android.util.Base64.DEFAULT).takeIf { it.size > 100 } } catch (_: IllegalArgumentException) { null }
    }

    /** l'abbonamento ha un limite di visioni contemporanee: solo allora [stream] chiede qualcosa al pannello */
    fun streamLimited(): Boolean = (state?.account?.maxStreams ?: 0) > 0

    /** risposta a «posso guardare?»: [no] = la scritta del rifiuto (null = si può), [risposto] = il pannello ha detto davvero qualcosa */
    class Permesso(val no: String?, val risposto: Boolean)

    /** limite di visioni contemporanee: null = si può guardare, altrimenti il messaggio */
    fun stream(state: String, title: String): String? = permesso(state, title).no

    /** 4.1.29: come [stream], ma dice anche se il pannello ha risposto: chi aspetta il posto non prende il silenzio per un sì ([Attesa]) */
    fun permesso(state: String, title: String): Permesso {
        val acc = this.state?.account ?: return Permesso(null, true)
        if (acc.maxStreams <= 0) return Permesso(null, true)
        return try {
            // come KAIROS TV: risposta entro 2,5 s, altrimenti si guarda comunque
            val (c, j) = post("/api/player/stream", auth().put("state", state).put("title", title).segno(), 2_500, 2_500)
            val no = when {
                j == null -> null
                j.has("ok") && !j.optBoolean("ok", true) -> j.optString("error").ifEmpty { Attesa.diSerie(acc.maxStreams) }
                c == 403 -> j.optString("error").ifEmpty { null }
                else -> null
            }
            if (no == null) Limite.segna()
            Permesso(no, no != null || (j != null && c in 200..299))
        } catch (_: Exception) { Limite.segna(); Permesso(null, false) } // nel dubbio non si blocca la visione (e la domanda può essere arrivata)
    }

    /** codice a 6 cifre per collegare un'altra TV a questo abbonamento */
    fun linkCode(): JSONObject {
        val (c, j) = post("/api/player/linkcode", auth())
        if (j == null) throw Err("Risposta non valida (HTTP $c)")
        if (c >= 400 || j.optString("pin").isEmpty()) throw Err(j.optString("error").ifEmpty { "Non è stato possibile creare il codice" })
        return j
    }

    /** collega questa TV a un abbonamento già attivo: null = fatto, altrimenti l'errore */
    fun link(pin: String): String? = try {
        val (c, j) = post("/api/player/link", auth().put("pin", pin))
        if (c in 200..299 && j != null && j.optString("error").isEmpty()) null
        else j?.optString("error")?.ifEmpty { null } ?: "Codice non valido o scaduto"
    } catch (e: Exception) { e.message ?: "Errore di rete" }

    fun saveProfiles(list: List<Profile>): String? = try {
        val a = JSONArray()
        list.forEach { a.put(it.json()) }
        val (c, j) = post("/api/player/profiles", auth().put("profiles", a))
        if (c in 200..299 && j != null && j.optBoolean("ok")) null else j?.optString("error")?.ifEmpty { null } ?: "Salvataggio non riuscito"
    } catch (e: Exception) { e.message ?: "Errore di rete" }

    /** problemi di riproduzione → pannello, «Errori applicazione» */
    /** il pannello raggiunge il server della linea? true o false; null = non si sa (pannello non raggiunto o richiesta rifiutata) */
    fun reach(origin: String): Boolean? = try {
        val (code, json) = post("/api/player/reach", auth().put("origin", origin), 4_000, 6_000)
        if (code !in 200..299) null else json?.opt("ok") as? Boolean
    } catch (_: Exception) { null }

    fun errors(items: JSONArray) { errorsOk(items) }
    /** true = il pannello le ha prese */
    fun errorsOk(items: JSONArray): Boolean {
        if (items.length() == 0) return true
        return try { post("/api/player/errors", auth().put("items", items).put("ver", ver).put("model", model)).first == 200 } catch (_: Exception) { false }
    }

    /**
     * Versione più recente di Kairos XC: xc.json dall'indirizzo dei download (BuildConfig.DL_BASE, store-k.download)
     * e poi dalle riserve ([dlExtra]); niente pannello né GitHub (vedi [UpdFeed]). L'APK si scarica dal campo «url» del file
     * trovato. null = nessun file valido (rete giù): si riprova più tardi.
     */
    fun update(): JSONObject? = UpdFeed.first(UpdFeed.urls(BuildConfig.DL_BASE, "xc", dlExtra())) { updFeed(it) }

    /** basi di riserva dei download: quella compilata (KAIROS_DL_BASE2) e i domini annunciati dal pannello («mirrors») */
    fun dlExtra(): List<String> = listOf(BuildConfig.DL_BASE2) + Store.dlMirrors()

    /**
     * un file degli aggiornamenti: {"apk": {versionCode, version, url, sha256}} solo se la risposta è 200 e un JSON con versione e
     * link in https, altrimenti null (HTML di un dominio parcheggiato, JSON rotto, campi mancanti). Connessione al massimo
     * 5 s: il dominio dei download non ancora attivo fa passare in fretta alla riserva.
     * 3.5.0: «sha256» (impronta dell'APK, vedi CONTRATTO-FEED.md) si porta con sé e l'APK che non la rispetta si rifiuta
     * (Updater); i «mirrors» si ricordano SOLO se il file ha l'impronta (un file senza impronta non può aggiungere domini).
     */
    private fun updFeed(src: String): JSONObject? {
        val r = Http.text(src, connectMs = 5_000, readMs = 10_000, strict = true) // aggiornamenti: solo https, mai giù in http
        if (r.code != 200) return null
        val j = JSONObject(r.text)
        val v = j.optString("version").trim().removePrefix("v")
        val code = UpdFeed.code(v, j.optInt("versionCode", 0))
        val url = j.optString("url")
        if (!UpdFeed.valid(code, url)) return null
        val sha = UpdFeed.sha(j.optString("sha256"))
        // domini dei download annunciati dal pannello: si ricordano per quando store-k.download non risponde (solo da un file con impronta)
        if (UpdFeed.mirrorsOk(sha)) j.optJSONArray("mirrors")?.let { a -> Store.setDlMirrors(UpdFeed.mirrors((0 until a.length()).map { i -> a.optString(i) })) }
        return JSONObject().put("apk", JSONObject().put("versionCode", code).put("version", v).put("url", url).put("sha256", sha))
    }

    /** testo «Privacy e condizioni»: quello del pannello, altrimenti la pagina pubblica /privacy */
    fun privacyText(): String {
        val t = state?.setting("privacy") ?: ""
        if (t.isNotBlank()) return t
        return try {
            val r = Http.text("$base/privacy", connectMs = 10_000, readMs = 15_000, ua = Http.UA_PANEL, strict = true)
            if (r.code != 200) "" else {
                val body = r.text.replace(Regex("(?is)<head.*?</head>|<style.*?</style>|<script.*?</script>"), "")
                @Suppress("DEPRECATION")
                android.text.Html.fromHtml(body).toString().trim()
            }
        } catch (_: Exception) { "" }
    }
}

/* ====================================================================== */
/* Account attuale: profilo, playlist in uso                              */
/* ====================================================================== */

object K {
    fun profile(): Profile? {
        if (!profilesOn()) return null
        val a = Panel.state?.account ?: return null
        val id = Store.profileId
        return a.profiles.find { it.id == id }
    }

    val kids: Boolean get() = profile()?.kids == true

    fun playlists(): List<Playlist> = Panel.state?.playlists ?: emptyList()

    fun pl(id: String): Playlist? = playlists().find { it.id == id }

    /**
     * Portale in uso (come i portali di MirkoTeam): Kairos XC usa sempre UNA playlist alla volta,
     * più leggero che unirle tutte. Ordine: quella del profilo, quella scelta in «Account», la predefinita del pannello, la prima.
     */
    fun active(): List<Playlist> {
        val all = playlists()
        if (all.isEmpty()) return all
        val pr = profile()
        if (pr != null && pr.pl != "all") all.find { it.id == pr.pl }?.let { return listOf(it) }
        val acc = Panel.state?.account
        val c = Store.plChoice.takeIf { ch -> canSwitchPl() && all.any { it.id == ch } }
            ?: acc?.plDefault?.takeIf { d -> all.any { it.id == d } } ?: all[0].id
        return all.filter { it.id == c }
    }

    fun activeIds(): List<String> = active().map { it.id }

    fun canSwitchPl(): Boolean {
        val s = Panel.state ?: return false
        return s.perm("plSwitch") && playlists().size > 1 && (profile()?.pl ?: "all") == "all"
    }

    /**
     * Permesso «lite» del cliente (chiave assente = consentito). Spento dal pannello: la modalità leggera la decide il fornitore
     * (quella imposta, altrimenti automatica). Serve anche all'avvio, prima di ogni schermata: si legge l'ultimo stato salvato.
     */
    fun liteAllowed(): Boolean = (Panel.state ?: Panel.loadCached())?.perm("lite") ?: true

    fun profilesOn(): Boolean {
        val s = Panel.state ?: return false
        val a = s.account ?: return false
        return s.perm("profiles") && a.maxProfiles > 0
    }

    /**
     * Il profilo in uso è stato tolto dal pannello: true = si torna a «Chi guarda?» (ci sono altri profili). Se non ne resta
     * nessuno si continua senza profilo, come all'apertura di un account senza profili.
     */
    fun profileGone(): Boolean {
        if (!profilesOn()) return false
        val id = Store.profileId
        if (id.isEmpty()) return false
        val a = Panel.state?.account ?: return false
        if (a.profiles.any { it.id == id }) return false
        if (a.profiles.isEmpty()) { Store.profileId = ""; return false }
        return true
    }

    /** all'avvio si chiede «Chi guarda?» se l'account ha profili e nessuno è scelto */
    fun needsProfile(): Boolean {
        if (!profilesOn()) return false
        val a = Panel.state?.account ?: return false
        return a.profiles.isNotEmpty() && a.profiles.none { it.id == Store.profileId }
    }

    fun unseenMessages(): List<Msg> {
        val seen = Store.seenMsgs
        return (Panel.state?.messages ?: emptyList()).filter { !seen.contains(it.id) }
    }
}
