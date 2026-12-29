package com.kairos.xc

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom

/** Impostazioni e dati locali (SharedPreferences, nessuna libreria in più) */
object Store {
    private lateinit var p: SharedPreferences
    private lateinit var pos: SharedPreferences

    fun init(c: Context) {
        Vault.init(c)
        p = c.getSharedPreferences("lite", Context.MODE_PRIVATE)
        pos = c.getSharedPreferences("lite_pos", Context.MODE_PRIVATE)
        // Installazione nuova (nessun codice): identità subito. TV già collegata con il segreto nella cassaforte che non si apre: si
        // rigenera SOLO se la cassaforte funziona (chiave diversa = portachiavi azzerato davvero); se in questo avvio la cassaforte
        // è guasta (eccezione del portachiavi, può passare al riavvio) non si tocca niente, altrimenti un guasto passeggero
        // scollegherebbe la TV per sempre (segreto nuovo → il pannello risponde «locked»)
        val vaultOk = Vault.usable()
        legacy = legacySecretOf(c)
        if ((p.getString("code", "") ?: "").isEmpty() || (p.getString("secret", "") ?: "").isEmpty() && s(SECRET2).isEmpty() && vaultOk) newIdentity(c)
        migrateVault()
        if (!rekeyPending() && s(SECRET2).isEmpty() && vaultOk) prepareRekey() // app aggiornata dalla 3.4: segreto nuovo pronto, lo manda Panel.rekey
    }

    /**
     * Codice di attivazione (formato KXAB-7Q2M) + segreto del dispositivo.
     * Il CODICE si ricava dall'identificativo Android (ANDROID_ID, che da Android 8 vale solo per le app firmate con la nostra
     * chiave): anche disinstallando e reinstallando l'app resta lo STESSO, così il cliente non va ricollegato dal pannello. Se
     * l'identificativo manca il codice è casuale.
     * Il SEGRETO (3.5.0, dicembre 2026) è SEMPRE casuale (32 byte, SecureRandom) e sta nella cassaforte (Vault, AndroidKeyStore):
     * prima si ricavava anche lui dall'identificativo con costanti scritte nel codice, e su Android 5-7 qualunque app lo
     * ricalcolava. Le app già installate passano al segreto nuovo con [prepareRekey] + Panel.rekey, senza perdere il collegamento;
     * quelle installate da zero su una TV già collegata si presentano prima con il segreto di una volta ([Identity.legacySecret]).
     */
    private fun newIdentity(c: Context) {
        val aid = try { android.provider.Settings.Secure.getString(c.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "" } catch (_: Exception) { "" }
        val stable = Identity.stable(aid)
        val code = if (stable) Identity.code(c.packageName, aid) else {
            val a = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            val r = SecureRandom()
            fun ch() = a[r.nextInt(a.length)]
            "KX" + ch() + ch() + "-" + ch() + ch() + ch() + ch()
        }
        // Installazione da zero di una TV che il pannello può già conoscere (reinstallazione, «Svuota dati»): ci si presenta con il
        // segreto «di una volta» (Identity.legacySecret, quello che il pannello ha salvato per le TV della 3.4) e il segreto casuale
        // nuovo è già pronto: Panel.rekey lo manda al primo battito. Se la TV è davvero nuova il pannello la crea con quello vecchio
        // e il cambio avviene subito dopo. Senza questo passo la TV reinstallata riceveva «locked» (6 dicembre 2026).
        // Senza identificativo buono (codice a caso) non c'è niente da riconoscere: subito e solo il segreto casuale.
        p.edit().putString("code", code).putString("secret", if (stable) legacy else "").remove(REKEY_AT).apply()
        put(SECRET2, randomSecret())
    }

    /** segreto «di una volta» di questa TV (vuoto se l'identificativo Android non è buono), vedi [Identity.legacySecret] */
    private fun legacySecretOf(c: Context): String {
        val aid = try { android.provider.Settings.Secure.getString(c.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "" } catch (_: Exception) { "" }
        return if (Identity.stable(aid)) Identity.legacySecret(c.packageName, aid, BuildConfig.APPLICATION_ID) else ""
    }
    private var legacy = ""

    /**
     * Il pannello ha risposto «locked» al segreto in uso: l'altro segreto con cui provare (Panel.register), vuoto se non c'è.
     * 3.5.2: si prova dopo «locked»; se la prova cade per rete, 429 o 5xx si riprova con attesa crescente (Identity.altDelayMs).
     * - stiamo mandando quello vecchio (cambio in sospeso) → il nuovo della cassaforte: il pannello conosceva già quello (TV creata
     *   da una 3.5 senza il passo del segreto vecchio, o cambio già fatto e risposta mai arrivata);
     * - stiamo mandando quello nuovo e non c'è un vecchio → quello di una volta: TV collegata con la 3.4 e app reinstallata da una
     *   3.5 che non lo mandava.
     */
    fun altSecret(): String = when {
        rekeyPending() -> s(SECRET2)
        (p.getString("secret", "") ?: "").isEmpty() && legacy.isNotEmpty() && legacy != s(SECRET2) -> legacy
        else -> ""
    }

    /** il pannello ha accettato [alt] (da [altSecret]): da ora si usa quello */
    fun adoptSecret(alt: String) {
        if (alt.isEmpty()) return
        if (alt == s(SECRET2)) commitRekey()                                   // il nuovo era già quello giusto: il vecchio sparisce
        else if (alt == legacy) p.edit().putString("secret", legacy).remove(REKEY_AT).commit() // vecchio riconosciuto: il cambio al nuovo lo fa Panel.rekey
    }

    private fun randomSecret(): String = Base64.encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) }, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

    val code: String get() = p.getString("code", "") ?: ""
    /** segreto in uso col pannello: quello nuovo (cassaforte) se il cambio è fatto o l'installazione è nuova, altrimenti quello vecchio */
    val secret: String get() = p.getString("secret", "")?.takeIf { it.isNotEmpty() } ?: s(SECRET2)

    /* ---------------- cambio del segreto (3.5.0), vedi Rekey e Panel.rekey ---------------- */
    private const val SECRET2 = "secret2"
    private const val REKEY_AT = "rekeyAt"
    /** c'è un segreto vecchio da sostituire (app aggiornata dalla 3.4) */
    fun rekeyPending(): Boolean = (p.getString("secret", "") ?: "").isNotEmpty() && s(SECRET2).isNotEmpty()
    /** segreto nuovo già generato e salvato (lo stesso a ogni tentativo), vuoto se non c'è */
    fun rekeyNewSecret(): String = if (rekeyPending()) s(SECRET2) else ""
    /** prossimo tentativo di cambio (0 = subito) */
    var rekeyNextAt: Long
        get() = p.getLong(REKEY_AT, 0L)
        set(v) = p.edit().putLong(REKEY_AT, v).apply()
    private fun prepareRekey() { if ((p.getString("secret", "") ?: "").isNotEmpty()) put(SECRET2, randomSecret()) }
    /** il pannello ha accettato il segreto nuovo: da ora si usa solo quello, il vecchio sparisce dal disco */
    fun commitRekey() { p.edit().remove("secret").remove(REKEY_AT).commit() }

    /** chiavi con DNS, utente o password delle linee (o la loro lista) e il segreto del dispositivo: sul disco cifrate, vedi Vault */
    private fun vaulted(k: String) = k == "state" || k == "rc" || k == SECRET2 || k.startsWith("plo_") || k.startsWith("ptl_") || k.startsWith("recent_")
    // valori della cassaforte già aperti: si legge spesso lo stesso (server delle playlist, stato del pannello)
    private val opened = java.util.concurrent.ConcurrentHashMap<String, String>()
    private fun s(k: String, d: String = ""): String {
        val v = p.getString(k, null) ?: return d
        if (!Vault.isSealed(v)) return v
        opened[v]?.let { return it }
        return Vault.open(v)?.also { if (opened.size > 64) opened.clear(); opened[v] = it } ?: d
    }
    private fun put(k: String, v: String) = p.edit().putString(k, if (vaulted(k)) Vault.seal(v) ?: v else v).apply()

    /** liste M3U già riscaricate con la cassaforte (indirizzi nel database senza server, utente e password) */
    var vaultDb: Boolean
        get() = p.getBoolean("vaultDb", false)
        set(v) = p.edit().putBoolean("vaultDb", v).apply()

    /** dalla versione con la cassaforte: i valori vecchi in chiaro si cifrano; le chiavi col nome del server e le firme con
        utente e password diventano impronte */
    private fun migrateVault() {
        try {
            val e = p.edit()
            var n = 0
            for ((k, v) in p.all) {
                if (v !is String) continue
                if (vaulted(k) && v.isNotEmpty() && !Vault.isSealed(v)) { Vault.seal(v)?.let { e.putString(k, it); n++ } }
                // 4.1.27, Android 5.1 ([VaultBox]): quello che si apre si riscrive nel formato di sempre; il resto (chiave già persa) vale «vuoto», come prima
                else if (Vault.oldFormat && vaulted(k)) Vault.open(v)?.takeIf { it.isNotEmpty() }?.let { Vault.seal(it) }?.let { e.putString(k, it); n++ }
                else if (k.startsWith("ptlbad_") && k.contains('.')) { e.remove(k); n++ }
                else if (k.startsWith("syncSig") && v.contains('|')) { e.putString(k, Vault.hash(v)); n++ }
            }
            if (n > 0) e.apply()
        } catch (_: Exception) {}
    }
    fun playerOption(k: String, default: String): String = s("player_$k", default)
    fun setPlayerOption(k: String, value: String) = put("player_$k", value)
    // impronta del server (non il suo nome) nella chiave «server in pausa»
    private fun portalKey(origin: String) = Vault.hash(origin.trim().replace(Regex("^https?://", RegexOption.IGNORE_CASE), "").trimEnd('/').lowercase())

    fun portalChoice(id: String): String = s("ptl_$id")
    fun setPortalChoice(id: String, origin: String) = put("ptl_$id", origin)
    fun portalProbeAt(id: String): Long = s("ptlt_$id").toLongOrNull() ?: 0L
    fun setPortalProbeAt(id: String, at: Long) = put("ptlt_$id", at.toString())
    fun portalBadUntil(origin: String): Long = s("ptlbad_${portalKey(origin)}").toLongOrNull() ?: 0L
    fun setPortalBadUntil(origin: String, until: Long) = put("ptlbad_${portalKey(origin)}", until.toString())
    /** esito ricordato della prova https di un server delle linee (6 dicembre 2026, vedi [HttpsMemo]); nome del server in impronta */
    fun httpsMemo(key: String): String = s("hs_${Vault.hash(key)}")
    fun setHttpsMemo(key: String, v: String) = put("hs_${Vault.hash(key)}", v)

    /** indirizzo del pannello: quello della build, oppure quello nuovo indicato dal pannello stesso */
    var server: String
        get() = s("server").takeIf { it.startsWith("https://") } ?: BuildConfig.SERVER_URL
        set(v) = put("server", v)

    var stateJson: String
        get() = s("state")
        set(v) = put("state", v)
    var profileId: String
        get() = s("profile")
        set(v) = put("profile", v)
    /** auto | on | off */
    /** configurazione imposta dal pannello (controllo remoto) e sua versione */
    var rcJson: String
        get() = s("rc")
        set(v) = put("rc", v)
    var rcv: String
        get() = s("rcv")
        set(v) = put("rcv", v)
    /** ultimo speed test (16 dicembre 2026, partenza veloce solo con internet buono): Mbps in download, jitter in ms, quando */
    var speedDl: Float
        get() = s("speedDl").toFloatOrNull() ?: 0f
        set(v) = put("speedDl", v.toString())
    var speedJit: Float
        get() = s("speedJit").toFloatOrNull() ?: 0f
        set(v) = put("speedJit", v.toString())
    var speedAt: Long
        get() = s("speedAt").toLongOrNull() ?: 0L
        set(v) = put("speedAt", v.toString())
    /** ROTAX visibile (16 dicembre 2026): ultimo cambio di DNS «secondi|motivo|id lista» (vedi PortalReach.note) */
    var rotaxLast: String
        get() = s("rotaxLast")
        set(v) = put("rotaxLast", v)
    /** auto | on | max | off (quella imposta dal pannello vince) */
    /** Area riservata: PIN scelto dal cliente (vuoto = 0000), PIN sbagliati di fila, attesa fino a, regola già applicata alle liste */
    var pin: String
        get() = s("pin", "")
        set(v) = put("pin", v)
    var areaFails: Int
        get() = p.getInt("areaFails", 0)
        set(v) = p.edit().putInt("areaFails", v).apply()
    var areaUntil: Long
        get() = p.getLong("areaUntil", 0L)
        set(v) = p.edit().putLong("areaUntil", v).apply()
    var areaSig: String
        get() = s("areaSig")
        set(v) = put("areaSig", v)

    /**
     * Area riservata: via da «Continua a guardare», «Ultimi visti», preferiti, «già visto», posizioni e ultimo canale tutto quello che è
     * per adulti, in tutti i profili. [adult] = le loro chiavi, per tipo; per i titoli non più in lista decide il nome.
     */
    fun forgetAdult(adult: AreaRules.Keys) {
        val e = p.edit()
        for ((key, v) in p.all) when {
            key.startsWith("recent_") && v is String -> try {
                val a = JSONArray(s(key)); val keep = JSONArray() // cifrato sul disco (vaulted): si apre con s(), mai il testo di p.all
                for (i in 0 until a.length()) a.optJSONObject(i)?.let { if (!adult.watched(it.optString("id")) && it.optString("group") !in adult.series && !AreaRules.hardTitle(it.optString("title"), false)) keep.put(it) }
                if (keep.length() != a.length()) keep.toString().let { e.putString(key, Vault.seal(it) ?: it) }
            } catch (_: Exception) {}
            (key.startsWith("recentLive_") || key.startsWith("recentLiveB_") || key.startsWith("seen_")) && v is String -> {
                val seen = key.startsWith("seen_")
                val l = v.split('\n'); val keep = l.filter { if (seen) !adult.watched(it) else it !in adult.live }
                if (keep.size != l.size) e.putString(key, keep.joinToString("\n"))
            }
            key.startsWith("fav_") && v is Set<*> -> {
                val bad = adult.of(key.removePrefix("fav_").substringBefore('_'))
                val keep = v.filterIsInstance<String>().filter { it !in bad }.toSet()
                if (keep.size != v.size) e.putStringSet(key, keep)
            }
        }
        if (lastLiveK in adult.live) e.remove("liveK").remove("liveId").remove("liveCat")
        if (AreaRules.hardTitle(unavName, true) || unavKey in adult.live) e.remove("unavS").remove("unavN")
        e.apply()
        seenCache = null
        val pe = pos.edit()
        pos.all.keys.filter { adult.watched(it) }.forEach { pe.remove(it) }
        pe.apply()
    }
    /** senza il permesso «lite» del cliente vale quella imposta dal pannello, altrimenti «auto» (la scelta salvata resta per dopo) */
    /** «✨ Migliora la visione» (Tune): valori di prima (JSON, vuoto = non applicato) e ore delle fermate degli ultimi 7 giorni */
    var tunePrev: String
        get() = s("tunePrev", "")
        set(v) = put("tunePrev", v)
    /** ultimo controllo di «Migliora la visione» (ms, 0 = mai) */
    /** 4.0.0 «Wi-Fi debole»: ultimo blocco visto con il Wi-Fi debole e ultimo avviso mostrato alla Home (vedi WifiWatch) */
    var wifiStallAt: Long
        get() = p.getLong("wifiStallAt", 0L)
        set(v) = p.edit().putLong("wifiStallAt", v).apply()
    var wifiWarnAt: Long
        get() = p.getLong("wifiWarnAt", 0L)
        set(v) = p.edit().putLong("wifiWarnAt", v).apply()
    var tuneAt: Long
        get() = s("tuneAt", "0").toLongOrNull() ?: 0L
        set(v) = put("tuneAt", v.toString())
    /** 3.6.20: film e serie già rimessi come prima dopo le prove 3.6.13-3.6.19 (vedi Tune.vodBack) */
    var tuneVodBack: Boolean
        get() = s("tuneVodBack", "") == "1"
        set(v) = put("tuneVodBack", if (v) "1" else "")
    /** 3.6.21 «avvio sicuro»: avvii di seguito che non sono arrivati a 20 secondi (vedi App.onCreate) e quando è scattato l'ultima volta */
    var bootFails: Int
        get() = p.getInt("bootFails", 0)
        set(v) = p.edit().putInt("bootFails", v).commit().let { }
    var safeBootAt: Long
        get() = p.getLong("safeBootAt", 0L)
        set(v) = p.edit().putLong("safeBootAt", v).apply()
    /** 4.1.31: regole arrivate dal pannello ([Regole]). Come [bootFails] si scrivono subito: se l'app si chiude devono esserci al prossimo avvio */
    val regole = object : Regole.Casa {
        override var now: String get() = s("rgNow", ""); set(v) = hard("rgNow", v)
        override var before: String get() = s("rgBefore", ""); set(v) = hard("rgBefore", v)
        override var next: String get() = s("rgNext", ""); set(v) = put("rgNext", v)
        override var at: Long get() = p.getLong("rgAt", 0L); set(v) = p.edit().putLong("rgAt", v).commit().let { }
        override var bad: String get() = s("rgBad", ""); set(v) = hard("rgBad", v)
        override var count: String get() = s("rgCount", ""); set(v) = put("rgCount", v)
    }
    private fun hard(k: String, v: String) = p.edit().putString(k, v).commit().let { }
    var tuneStalls: String
        get() = s("tuneStalls", "")
        set(v) = put("tuneStalls", v)
    /** 4.1.29: su questo dispositivo «HDMI staccato» non vuol dire TV spenta (visto una volta, [TvSpenta]) */
    var tvHdmiNo: Boolean
        get() = p.getBoolean("tvHdmiNo", false)
        set(v) = p.edit().putBoolean("tvHdmiNo", v).apply()
    /** scelta del cliente sulla modalità leggera, senza quella del pannello (per «Come prima») */
    fun liteRaw(): String = s("liteMode", "auto")
    var liteMode: String
        get() = Remote.lite ?: (if (K.liteAllowed()) s("liteMode", "auto") else "auto")
        set(v) = put("liteMode", v)
    /** aggiornamento in background: la versione nuova si scarica da sola (quella imposta dal pannello vince) */
    var bgUpdate: Boolean
        get() = Remote.bgUpdate ?: p.getBoolean("bgUpdate", true)
        set(v) = p.edit().putBoolean("bgUpdate", v).apply()
    /** primo avviso di aggiornamento con la versione installata [updFirstCode] (da qui contano i giorni dell'aggiornamento obbligatorio) */
    var updFirstCode: Int
        get() = p.getInt("updFirstCode", 0)
        set(v) = p.edit().putInt("updFirstCode", v).apply()
    var updFirstAt: Long
        get() = p.getLong("updFirstAt", 0)
        set(v) = p.edit().putLong("updFirstAt", v).apply()
    /**
     * Versione nuova trovata dall'ultimo controllo (0 = nessuna): salvata su disco perché all'apertura, anche senza rete, il
     * blocco dell'aggiornamento obbligatorio valga subito (l'APK già scaricato si ritrova dal suo nome, vedi Updater.restore).
     */
    val updCode: Int get() = p.getInt("updCode", 0)
    val updVer: String get() = s("updVer")
    val updUrl: String get() = s("updUrl")
    /** impronta SHA-256 dell'APK annunciata dal file degli aggiornamenti (3.5.0; vuota = file senza impronta) */
    val updSha: String get() = s("updSha")
    fun saveUpd(code: Int, ver: String, url: String, sha: String = "") {
        if (code == updCode && ver == updVer && url == updUrl && sha == updSha) return // niente da riscrivere (il controllo gira ogni ora)
        p.edit().putInt("updCode", code).putString("updVer", ver).putString("updUrl", url).putString("updSha", sha).apply()
    }
    /** 4.0.9: canali UHD che su questa TV si sono congelati (UhdMemo): JSON { chiave: quando } */
    var uhdMemo: String
        get() = p.getString("uhdMemo", "{}") ?: "{}"
        set(v) = p.edit().putString("uhdMemo", v).apply()
    /** 4.1.27: via i rimedi ricordati dalla prova 4.1.26 ([FermoMemo.clean]); true = c'erano */
    fun dropFermoMemo(): Boolean { if (!p.contains("fermoMemo")) return false; p.edit().remove("fermoMemo").apply(); return true }
    /** 4.1.27: appunti per canale ([FermoMemo]): l'altro formato lì non serve */
    var fermoNotes: String
        get() = p.getString("fermoNotes", "{}") ?: "{}"
        set(v) = p.edit().putString("fermoNotes", v).apply()
    /** 4.0.6: canale che ha fatto piantare l'app (Unavail): chiave, nome, quando, e se il messaggio va ancora mostrato */
    val unavKey: String get() = p.getString("unavK", "") ?: ""
    val unavName: String get() = p.getString("unavN", "") ?: ""
    val unavAt: Long get() = p.getLong("unavT", 0L)
    val unavShow: Boolean get() = p.getBoolean("unavS", false)
    fun unavSet(key: String, name: String, t: Long) { p.edit().putString("unavK", key).putString("unavN", name.take(60)).putLong("unavT", t).putBoolean("unavS", true).commit() }
    fun unavShown() { p.edit().putBoolean("unavS", false).apply() }
    /** 4.1.24: canale su cui l'app si è piantata l'ultima volta, quando, e se la riga «si è riavviata da sola» va ancora mostrata (Unavail.twice) */
    val unavHitKey: String get() = p.getString("unavHK", "") ?: ""
    val unavHitAt: Long get() = p.getLong("unavHT", 0L)
    val unavSoft: Boolean get() = p.getBoolean("unavHS", false)
    fun unavHit(key: String, t: Long, soft: Boolean) { p.edit().putString("unavHK", key).putLong("unavHT", t).putBoolean("unavHS", soft).commit() }
    fun unavSoftShown() { p.edit().putBoolean("unavHS", false).apply() }
    /** 4.0.5: quando l'app appesa durante la visione è ripartita da sola (Rescue); scritto subito (commit): un attimo dopo l'app si chiude */
    fun rescueTimes(): List<Long> = (p.getString("rescueT", "") ?: "").split(',').mapNotNull { it.toLongOrNull() }
    fun rescueAdd(t: Long) { p.edit().putString("rescueT", (rescueTimes().takeLast(4) + t).joinToString(",")).commit() }
    /** aggiornamento senza conferma già tentato per questa versione (uno per versione: se non riesce resta la proposta di sempre) */
    var quietTried: Int
        get() = p.getInt("quietTried", 0)
        set(v) = p.edit().putInt("quietTried", v).apply()
    /** versione per cui l'app è già passata da sola alla schermata «Installa» di Android (UpdDirect, 7 dicembre 2026) */
    var directTried: Int
        get() = p.getInt("directTried", 0)
        set(v) = p.edit().putInt("directTried", v).apply()
    /** 3.6.19: quando l'app ha aperto da sola la schermata «Installa» (al massimo una volta al giorno, [UpdDirect.daily]) */
    var directAt: Long
        get() = p.getLong("directAt", 0L)
        set(v) = p.edit().putLong("directAt", v).apply()
    /** 3.6.19: quando si è provata l'installazione senza conferma (Android 12+): si riprova il giorno dopo, mai più proposte */
    var quietAt: Long
        get() = p.getLong("quietAt", 0L)
        set(v) = p.edit().putLong("quietAt", v).apply()
    /** quando l'app ha fatto partire l'installazione della versione nuova (0 = no): la versione nuova si riapre da sola (Reopen) */
    var selfInstallAt: Long
        get() = p.getLong("selfInstallAt", 0L)
        set(v) = p.edit().putLong("selfInstallAt", v).commit().let { }
    /** ultimo aggiornamento senza conferma non riuscito: versione ed esito di Android (2 = bloccato, es. «Blocco automatico») */
    val quietFailCode: Int get() = p.getInt("quietFailCode", 0)
    val quietFailSt: Int get() = p.getInt("quietFailSt", 0)
    fun quietFailed(code: Int, st: Int) { p.edit().putInt("quietFailCode", code).putInt("quietFailSt", st).apply() }
    /** ultima richiesta «Invia aggiornamento» del pannello già gestita */
    var updSeen: Long
        get() = p.getLong("updSeen", 0)
        set(v) = p.edit().putLong("updSeen", v).apply()
    /**
     * «Aggiornamenti app» decisi dal pannello (6 dicembre 2026): auto (di serie) | block | ask, vedi [UpdGate] e CONTRATTO-UPD.md.
     * Arriva con register (updMode) e con ogni battito (um); salvato qui vale anche offline e alla prossima apertura. Pannello
     * vecchio che non manda il campo = auto, come oggi.
     */
    var updMode: String
        get() = UpdGate.norm(p.getString("updMode", UpdGate.AUTO))
        set(v) { val n = UpdGate.norm(v); if (n != updMode) p.edit().putString("updMode", n).apply() }
    /** anteprima nella lista canali: click (primo OK = riquadro, secondo OK = schermo intero) | off */
    var preview: String
        get() = Remote.preview ?: s("previewMode", "click") // primo OK = anteprima nel riquadro, secondo OK = schermo intero
        set(v) = put("previewMode", v)
    var plChoice: String
        get() = s("plChoice")
        set(v) = put("plChoice", v)
    /* ---------------- Kairos Adaptive (vedi Line) ---------------- */
    /** classe del dispositivo D / N / O, calcolata una volta */
    var devCls: String
        get() = s("devCls")
        set(v) = put("devCls", v)
    /** classe della linea (weak / normal / good), data del giudizio e banda misurata in bit/s */
    val lineCls: String get() = s("lineCls")
    val lineAt: Long get() = p.getLong("lineAt", 0)
    val bw: Long get() = p.getLong("bw", 0)
    fun saveLine(cls: String, at: Long, bw: Long) {
        p.edit().putString("lineCls", cls).putLong("lineAt", at).putLong("bw", bw).apply()
    }
    /** versione «a scatti» imparata sul dispositivo (QualityPolicy.Heavy, vedi Line.heavy) */
    var heavy: String
        get() = s("heavyQ")
        set(v) = put("heavyQ", v)
    /** portale usato prima di quello attuale: le sue liste restano sul disco, per tornarci al volo */
    var plPrev: String
        get() = s("plPrev")
        set(v) = put("plPrev", v)
    /* liste scaricate PER PORTALE: tornando a un portale già usato le liste sono subito pronte */
    private fun syncKey(ids: List<String>) = ids.joinToString(",")
    fun syncSigOf(ids: List<String>): String = s("syncSig:" + syncKey(ids))
    fun syncAtOf(ids: List<String>): Long = p.getLong("syncAt:" + syncKey(ids), 0)

    // ---------- guida XMLTV: quando è stata letta e da quali fonti; indirizzo esterno messo dal cliente ----------
    val epgBuiltAt: Long get() = p.getLong("epgBuiltAt", 0L)
    val epgSourceSig: String get() = s("epgSourceSig")
    var externalEpgUrl: String
        get() = s("externalEpgUrl")
        set(v) = put("externalEpgUrl", v.trim())
    fun saveEpgBuild(signature: String, at: Long) { p.edit().putString("epgSourceSig", signature).putLong("epgBuiltAt", at).apply() }
    fun clearEpgBuild() { p.edit().remove("epgSourceSig").remove("epgBuiltAt").apply() }
    /** quante volte di fila il server ha mandato vuota una parte (live / vod / series) delle liste di una playlist: [EmptyGuard] */
    fun emptyRuns(pl: String, part: String): Int = p.getInt("emptyRuns:$pl:$part", 0)
    fun setEmptyRuns(pl: String, part: String, n: Int) { if (emptyRuns(pl, part) != n) p.edit().putInt("emptyRuns:$pl:$part", n).apply() }

    fun setSynced(ids: List<String>, sig: String, at: Long) {
        p.edit().putString("syncSig:" + syncKey(ids), Vault.hash(sig)).putLong("syncAt:" + syncKey(ids), at).apply() // impronta: la firma ha utente e password
    }
    /** ultimo aggiornamento delle liste del portale in uso */
    val syncAt: Long get() = syncAtOf(K.activeIds())
    /** archivio nuovo: tutte le liste si ricaricano */
    fun clearSync() {
        val e = p.edit()
        p.all.keys.filter { it.startsWith("syncSig") || it.startsWith("syncAt") }.forEach { e.remove(it) }
        e.apply()
    }
    var kickSeen: Long
        get() = p.getLong("kickSeen", 0)
        set(v) = p.edit().putLong("kickSeen", v).apply()
    /** comandi del pannello già eseguiti, con il loro esito (gli ultimi 30, vedi CmdBook) */
    val cmdDone: String get() = s("cmdDone")
    /** [now] = subito sul disco (prima di un riavvio o di una chiusura: porta con sé anche le scritture rimaste in sospeso) */
    fun saveCmdDone(v: String, now: Boolean = false) {
        val e = p.edit().putString("cmdDone", v)
        if (now) e.commit() else e.apply()
    }
    var vpnUser: Boolean
        get() = p.getBoolean("vpnUser", false)
        set(v) = p.edit().putBoolean("vpnUser", v).apply()
    /** il DNS cifrato serve davvero: un nome di server non si è trovato mentre internet rispondeva (vedi [DnsAsk]) */
    var dnsNeed: Boolean
        get() = p.getBoolean("dnsNeed", false)
        set(v) = p.edit().putBoolean("dnsNeed", v).apply()
    /** ultima volta che l'app ha chiesto il permesso per installare gli aggiornamenti */
    var permAskT: Long
        get() = p.getLong("permAskT", 0L)
        set(v) = p.edit().putLong("permAskT", v).apply()
    var privacyOk: Boolean
        get() = p.getBoolean("privacyOk", false)
        set(v) = p.edit().putBoolean("privacyOk", v).apply()
    var lastLiveCat: String
        get() = s("liveCat")
        set(v) = put("liveCat", v)
    /** ultimo canale guardato, per chiave stabile (portale:numero) */
    /** tema scelto dal cliente (vedi [Temi]) */
    var theme: String
        get() = s("theme", "classico")
        set(v) = put("theme", v)
    /** tema con la foto scelto dal cliente: «stile|versione»; vuoto = uno dei sei stili (4.1.18) */
    var themeX: String
        get() = s("themeX")
        set(v) = put("themeX", v)
    /** impronta del tema del titolare quando il cliente ha scelto il suo: cambiata l'impronta, torna quello del titolare */
    var themeStamp: String
        get() = s("themeStamp")
        set(v) = put("themeStamp", v)
    /** ultima risposta del fornitore già annunciata sulla Home (vedi [Chat]) */
    var chatTold: Long
        get() = s("chatTold", "0").toLongOrNull() ?: 0L
        set(v) = put("chatTold", v.toString())
    var lastLiveK: String
        get() = s("liveK")
        set(v) = put("liveK", v)
    /** preferiti del portale in uso (le chiavi iniziano con l'id della playlist) */
    fun favsIn(kind: String, pls: List<String>): Set<String> = favs(kind).filter { f -> pls.any { f.startsWith("$it:") } }.toSet()
    var lastLiveId: Long
        get() = p.getLong("liveId", 0)
        set(v) = p.edit().putLong("liveId", v).apply()
    /**
     * Ultimo canale (numero interno e chiave stabile) in una sola scrittura: a ogni cambio canale il file delle impostazioni
     * (con dentro lo stato del pannello) si riscrive una volta invece di due, e uscendo dalla schermata Android aspetta meno.
     */
    fun setLastLive(id: Long, k: String) {
        val e = p.edit().putLong("liveId", id).putString("liveK", k)
        // «Ultimi visti» (30 novembre 2026): il canale che parte va in testa all'elenco, nella stessa scrittura
        val now = System.currentTimeMillis()
        RecentLive.push(recentLive(), lines("recentLiveB_${prof()}"), k, now, p.getLong("recentLiveAt_${prof()}", 0L))?.let {
            e.putString("recentLive_${prof()}", it.list.joinToString("\n")).putString("recentLiveB_${prof()}", it.before.joinToString("\n"))
                .putLong("recentLiveAt_${prof()}", now)
        }
        e.apply()
    }

    /** «Ultimi visti» dei canali (per profilo): chiavi stabili (portale:numero), dal più recente; vedi [RecentLive] */
    fun recentLive(): List<String> = lines("recentLive_${prof()}")
    private fun lines(key: String): List<String> = s(key).split('\n').filter { it.isNotEmpty() }

    var seenMsgs: Set<String>
        get() = p.getStringSet("seenMsgs", emptySet()) ?: emptySet()
        set(v) = p.edit().putStringSet("seenMsgs", HashSet(v)).apply()

    /** server di una playlist M3U al momento del caricamento: se il pannello cambia DNS si sostituisce al volo */
    fun plOrigin(id: String): String = s("plo_$id")
    fun setPlOrigin(id: String, o: String) = put("plo_$id", o)

    private fun prof(): String = profileId.ifEmpty { "_" }

    /* ---------------- preferiti (per profilo) ---------------- */
    fun favs(kind: String): Set<String> = p.getStringSet("fav_${kind}_${prof()}", emptySet()) ?: emptySet()
    fun isFav(kind: String, k: String): Boolean = favs(kind).contains(k)
    fun toggleFav(kind: String, k: String): Boolean {
        val set = HashSet(favs(kind))
        val on = if (set.contains(k)) { set.remove(k); false } else { set.add(k); true }
        p.edit().putStringSet("fav_${kind}_${prof()}", set).apply()
        return on
    }

    /* ---------------- «Continua a guardare» (per profilo) ---------------- */
    fun recent(): List<JSONObject> {
        val t = s("recent_${prof()}")
        if (t.isEmpty()) return emptyList()
        return try {
            val a = JSONArray(t)
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }
        } catch (_: Exception) { emptyList() }
    }

    fun saveRecent(o: JSONObject) {
        val id = o.optString("id")
        val group = o.optString("group")
        val list = recent().filter { it.optString("id") != id && (group.isEmpty() || it.optString("group") != group) }.toMutableList()
        list.add(0, o)
        val a = JSONArray()
        list.take(20).forEach { a.put(it) }
        put("recent_${prof()}", a.toString())
    }

    fun removeRecent(id: String) {
        val a = JSONArray()
        recent().filter { it.optString("id") != id }.forEach { a.put(it) }
        put("recent_${prof()}", a.toString())
    }

    /* ---------------- posizione di visione di film ed episodi ---------------- */
    /* ---------------- «Già visto» (22 novembre 2026): film ed episodi visti fino alla fine, per profilo ---------------- */
    @Volatile private var seenCache: Pair<String, Set<String>>? = null
    private fun seenSet(): Set<String> {
        val k = "seen_${prof()}"
        seenCache?.let { if (it.first == k) return it.second }
        val set = LinkedHashSet(s(k).split('\n').filter { it.isNotEmpty() })
        seenCache = k to set
        return set
    }
    fun watched(id: String): Boolean = id.isNotEmpty() && seenSet().contains(id)
    fun setWatched(id: String, on: Boolean) {
        if (id.isEmpty()) return
        val l = LinkedHashSet(seenSet()); l.remove(id); if (on) l.add(id)
        val list = l.toList().takeLast(3000)
        put("seen_${prof()}", list.joinToString("\n"))
        seenCache = "seen_${prof()}" to LinkedHashSet(list)
    }

    fun position(id: String): Long = pos.getLong(id, 0)
    fun duration(id: String): Long = pos.getLong("$id#d", 0)
    fun setPosition(id: String, v: Long, dur: Long = 0) {
        if (v <= 0) pos.edit().remove(id).remove("$id#d").apply()
        else pos.edit().putLong(id, v).putLong("$id#d", dur).apply()
    }

    /** domini di riserva per gli aggiornamenti annunciati dal pannello («mirrors» del file, vedi UpdFeed) */
    fun dlMirrors(): List<String> = try { (p.getString("dl_mirrors", "") ?: "").split('\n').filter { it.isNotBlank() } } catch (_: Exception) { emptyList() }

    fun setDlMirrors(v: List<String>) {
        try { if (v.joinToString("\n") != (p.getString("dl_mirrors", "") ?: "")) p.edit().putString("dl_mirrors", v.joinToString("\n")).apply() } catch (_: Exception) {}
    }

    /**
     * «Ripristina impostazioni default» dal pannello (21 novembre 2026): le scelte fatte dal cliente nelle Impostazioni
     * (opzioni del lettore, liteMode, bgUpdate, previewMode) tornano quelle di serie. Restano codice, playlist, preferiti, cronologia, posizioni, PIN e
     * controllo genitori, VPN e guida esterna. Scritto subito sul disco: subito dopo l'app si riavvia.
     */
    // 3.6.21 (16 dicembre 2026, sera; il titolare: «Ripristina riaccende Velocizza»): anche «Velocizza la tua app» torna di serie:
    // via «Come prima» e le scelte di prima, il controllo riparte da solo alla prossima Home (Tune.autoDue con tuneAt = 0)
    private val RESET_KEYS = setOf("liteMode", "bgUpdate", "previewMode", "tunePrev", "tuneAt")
    fun resetSettings() {
        val e = p.edit()
        for (k in p.all.keys) if (k.startsWith("player_") || k in RESET_KEYS) { e.remove(k) }
        e.commit()
    }
}
