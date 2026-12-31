package com.kairos.xc

import android.os.SystemClock
import android.util.Log
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Collegamento continuo col pannello mentre l'app è aperta:
 * - battito ogni 60 s nei menu, ogni 20 s durante la visione (Utenti online, «Disconnetti»), sempre con «vis: true»
 * - app in sfondo (nessuna sua schermata visibile): il battito si ferma e parte un solo battito «vis: false» (state idle),
 *   così il pannello la mostra subito non in linea; al ritorno in primo piano un battito subito, senza aspettare il minuto.
 *   4.1.29: quel battito si ripete se il pannello non risponde ([Saluto]), e ogni richiesta dice di quale apertura è ([Sessione])
 * - se il pannello cambia qualcosa (DNS, permessi, VPN, limiti, messaggi) l'app si riallinea subito
 * - ogni 20 minuti si rilegge lo stato (scadenza, playlist)
 */
object Pulse {
    /** battito importante (ritorno in primo piano, inizio/fine visione) rimandato dal limite di frequenza */
    private val lateBeat = Runnable { beat(true) }
    /** «Disconnetti» da mostrare appena si apre una schermata */
    @Volatile var pendingKick = false
    class Watch(val state: String, val title: String, val ch: String, val chId: String, val group: String, val pl: String)

    @Volatile var watching: Watch? = null
    /** statistiche della visione in corso (le fornisce il player) */
    @Volatile var stats: (() -> JSONObject?)? = null
    @Volatile private var on = false
    /** ultimo battito accettato dal pannello (limite di frequenza): un battito fallito, un 429 o il «vado in sfondo» non lo toccano */
    @Volatile private var lastHb = 0L
    @Volatile private var lastSig = ""
    private var lastReg = SystemClock.elapsedRealtime()
    @Volatile private var kickAck = 0L
    private var pv = ""
    /** tornati in primo piano: il prossimo battito parte subito (anche prima del minuto dei menu) finché il pannello non lo accetta */
    @Volatile private var fgDue = false
    /** passaggi in primo piano: la risposta di un battito partito prima di andare in sfondo non vale per il ritorno */
    @Volatile private var fgSeq = 0
    /** il pannello ha risposto 429 con «wait»: prima di questo istante non si riprova */
    @Volatile private var waitUntil = 0L
    /** «vado in sfondo» già mandato per la chiusura chiesta dal pannello: quando le schermate si chiudono non se ne manda un altro */
    @Volatile private var left = false
    /** un battito alla volta e nell'ordine in cui partono: il «vado in sfondo» arriva sempre dopo quello già in viaggio */
    private val busy = AtomicBoolean(false)
    private val rxBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    private val hbPool = Executors.newSingleThreadExecutor { r -> Thread(r, "kx-hb").apply { isDaemon = true } }

    private val tick = object : Runnable {
        override fun run() {
            if (!on) return
            beat(false)
            Updater.maybeCheck()
            App.main.postDelayed(this, 20_000)
        }
    }

    private fun later(ms: Long) {
        App.main.removeCallbacks(lateBeat)
        App.main.postDelayed(lateBeat, ms.coerceIn(1_000L, 60_000L))
    }

    fun foreground(fg: Boolean) {
        davanti(fg)
        if (fg) Updater.onForeground() else {
            Updater.onBackground()
            // 6 dicembre 2026 (EngineReg, dal Player): nessuna schermata visibile ⇒ tutti i motori video fermi, niente audio in sfondo
            try { EngineReg.silence() } catch (_: Throwable) {}
        }
    }

    /** 4.1.29 ([TvGuardia]): TV spenta con l'app ancora davanti: per il pannello è un'uscita, e quando la TV torna un'apertura nuova */
    fun tv(spenta: Boolean) { if (spenta == on && !left) davanti(!spenta) }

    private fun davanti(fg: Boolean) {
        val era = on
        on = fg
        App.main.removeCallbacks(tick)
        App.main.removeCallbacks(lateBeat)
        if (fg) {
            left = false
            Sessione.ora.nuova() // 4.1.29: apertura nuova, nome nuovo: quello che arriva in ritardo da quella di prima non conta più
            fgSeq++
            fgDue = true
            App.main.postDelayed(tick, 1_000) // battito subito (entro 1-2 s), poi il giro solito ogni 20 s
        } else {
            watching = null
            fgDue = false
            if (era && !left) gone() // se era già fuori (TV spenta) il «vado via» è già partito
            Limite.forget() // 4.1.29: il posto è libero, al ritorno si richiede
        }
    }

    /**
     * Chiusura chiesta dal pannello (comando «exit»): prima il battito «vado in sfondo», così il pannello la mostra subito
     * non in linea, poi [then] appena è partito (al massimo dopo [maxMs]). 4.1.29: se la risposta non arriva si riprova subito, senza
     * pause e sempre dentro [maxMs]: la chiusura non aspetta più di prima.
     */
    fun leave(maxMs: Long, then: () -> Unit) {
        val once = AtomicBoolean(false)
        val go = Runnable { if (once.compareAndSet(false, true)) try { then() } catch (t: Throwable) { Log.w("KairosXC", "leave", t) } }
        App.main.postDelayed(go, maxMs)
        if (on) {
            on = false
            left = true
            App.main.removeCallbacks(tick)
            App.main.removeCallbacks(lateBeat)
            watching = null
            fgDue = false
            gone(quit = true)
        }
        // i battiti partono in fila: quando tocca a questo, il «vado in sfondo» (anche uno già in coda) è partito
        hbPool.execute { App.main.post(go) }
    }

    /** la schermata che in questo momento parla al pannello di che cosa si guarda ([parla]) */
    private val voce = Voce()

    /** 4.1.29 ([Voce]): da qui parla [chi], con le sue statistiche; quello che si sta guardando resta finché non dice altro. Thread principale */
    fun parla(chi: Any, statistiche: (() -> JSONObject?)?) { voce.prende(chi); stats = statistiche }

    /**
     * [chi] non guarda più niente. Se intanto parla un'altra schermata non cambia nulla: la visione continua di là (anteprima allargata, passaggio
     * a VLC e ritorno), e continua a valere anche il «sì, puoi guardare» del pannello ([Limite]). 29 dicembre 2026: se invece non parla più
     * nessuno il posto è lasciato e quel «sì» finisce qui. Prima durava ancora due minuti: chi tornava ai menu, lasciava il posto a un'altra TV e
     * riapriva lo stesso canale guardava senza chiedere, in due con un abbonamento da uno. [continua] = si sta chiudendo il riquadro per aprire
     * subito lo stesso canale a schermo intero: nessuno parla per un attimo, ma la visione non è finita
     */
    fun zitta(chi: Any, continua: Boolean = false) {
        if (!voce.lascia(chi)) return
        if (!continua) Limite.forget()
        stats = null
        watch(null)
    }

    /** visione dall'Area riservata: al pannello né titolo né canale né chiave */
    fun watch(area: Boolean, w: Watch) = watch(if (area) Watch(w.state, Area.NAME, "", "", "", w.pl) else w)

    /** chiamato dal player (e dall'anteprima della lista canali) quando inizia o finisce una visione */
    fun watch(w: Watch?) {
        watching = w
        beat(true)
        if (w == null) Remote.idle() // visione finita: partono i comandi del pannello rimasti in attesa
    }

    /**
     * 4.1.29: il pannello, quando dice sì a «posso guardare?», segna subito la TV in visione. Un tentativo da solo dietro una scritta (linea già in
     * uso) lo chiede, il fornitore rifiuta di nuovo, e qui non era partito niente: senza dirlo restava «sta guardando» fino al battito dei
     * menu, un minuto dopo, e al tentativo seguente da capo
     */
    fun libera() { if (watching == null) beat(true) }

    fun beat(force: Boolean) {
        if (!on) return // in sfondo vale solo il «vado in sfondo» (fine visione compresa: lo stato è già idle)
        val st = Panel.state ?: return
        if (!st.active) return
        val w = watching
        val sig = (w?.state ?: "idle") + "|" + (w?.chId ?: "")
        val now = SystemClock.elapsedRealtime()
        val due = force || fgDue
        if (!due && sig == lastSig && now - lastHb < (if (w == null) 60_000 else 20_000)) return
        // il pannello accetta al massimo un battito ogni 15 s (con un 429 dice quanto aspettare): quello importante parte appena si può
        val wait = maxOf(if (lastHb > 0) lastHb + 15_000 - now else 0L, waitUntil - now)
        if (wait > 0) { if (due) later(wait + 300); return }
        // il battito di prima è ancora in viaggio (rete lenta): niente doppioni, quello importante si riprova tra poco
        if (!busy.compareAndSet(false, true)) { if (due) later(5_000); return }
        val screen = App.top?.javaClass?.simpleName?.removeSuffix("Activity")?.lowercase() ?: ""
        val st2 = if (w != null) try { stats?.invoke() } catch (_: Exception) { null } else null
        val ack = kickAck
        val vpnOn = KxVpn.state == "on"
        val gen = fgSeq
        val sid = Sessione.ora.sid()
        // thread proprio: il battito non resta in coda dietro alle letture dell'archivio né alla guida TV
        hbPool.execute {
            // 4.1.29: il cliente è uscito mentre questo battito aspettava in fila: non parte più, così il «vado via» parte subito
            if (!on || gen != fgSeq) { busy.set(false); return@execute }
            var r: Pair<Int, JSONObject?> = 0 to null
            try { r = Panel.heartbeat(w, ack, vpnOn, screen, st2, vis = true, seg = Sessione.ora.segna(sid)) } catch (t: Throwable) { Log.w("KairosXC", "hb", t) } finally { busy.set(false) }
            // 6 dicembre 2026: gli eventi del lettore partono a ogni battito (prima solo alla chiusura del lettore, massimo 20)
            try { Telemetry.flush() } catch (t: Throwable) { Log.w("KairosXC", "ev", t) }
            // le prove di nascosto girano su un thread loro (kx-net), una alla volta: il battito non aspetta mai un DNS lento
            // 4.1.24: solo fuori dalla visione (né schermo intero né anteprima). Durante le partite player_api può essere lento o rispondere
            // male mentre i canali vanno: la XC lasciava il DNS buono per una riserva. Le altre app, guardando, al fornitore non chiedono niente
            // seconda verifica: e solo dopo 15 secondi di menu ([App.calm]): nel passaggio dall'anteprima allo schermo intero c'è un attimo
            // senza nessuno dei due, e questo battito («anteprima finita») cade proprio lì
            if (App.calm() && rxBusy.compareAndSet(false, true)) net {
                try {
                    // 3.6.17: DNS tornati dalla pausa di 30 minuti, provati di nascosto prima di riprenderli (PortalBack)
                    try { if (!App.viewing()) PortalBack.tick() } catch (t: Throwable) { Log.w("KairosXC", "back", t) }
                    // 3.6.18 (il titolare: «la XC deve provare di nascosto il dns ogni tot, se va bene lo cambia altrimenti no, ma sempre di
                    // nascosto»): ogni 10 minuti per lista si chiede al DNS in uso se fa entrare; se dice no due volte e una riserva
                    // sì, il prossimo canale usa la riserva. Le liste si rileggono solo fuori visione
                    try { if (!App.viewing() && PortalReach.onOpen(K.active(), check = { PortalReach.ensure(it, why = "controllo", stop = { App.viewing() }) }) && !App.viewing()) Sync.start() } catch (t: Throwable) { Log.w("KairosXC", "chk", t) }
                } finally { rxBusy.set(false) }
            }
            val (c, j) = r
            // dispositivo eliminato o non più riconosciuto (401/403): si rilegge subito lo stato
            if (c != 200 && Panel.hbDenied) { Panel.hbDenied = false; net { refresh() } }
            when {
                c == 200 && j != null -> {
                    // solo un battito accettato conta per il limite di frequenza, dall'istante della risposta: contato dalla
                    // partenza, un battito arrivato più in fretta del precedente cadeva prima dei 15 s e il pannello lo rifiutava (429)
                    lastHb = SystemClock.elapsedRealtime()
                    lastSig = sig
                    waitUntil = 0L
                    if (gen == fgSeq) fgDue = false
                    net { handle(j) }
                    net { Chiusura.manda() } // 4.1.39
                }
                // troppo presto per il pannello: si riprova dopo «wait» secondi (o al giro successivo)
                c == 429 -> {
                    val s = j?.optLong("wait", 0L) ?: 0L
                    if (s > 0) {
                        waitUntil = SystemClock.elapsedRealtime() + s * 1000L
                        if (due) later(s * 1000L + 300)
                    }
                }
                // rete assente o errore: l'istante dell'ultimo battito resta quello di prima, al giro successivo si riprova
                else -> {}
            }
        }
    }

    /**
     * L'app è andata in sfondo: battito «vis: false» con state idle (stessi campi di sempre), sul thread dei battiti e senza che nessuno
     * aspetti la risposta. Non conta per il limite di frequenza, quindi non tocca l'istante dell'ultimo battito.
     * 4.1.29: se la risposta non arriva si ripete ([Saluto]). [quit] = l'app si sta chiudendo: i tentativi vanno uno dietro l'altro.
     */
    private fun gone(quit: Boolean = false) {
        val st = Panel.state ?: return
        if (!st.active) return
        bye(Sessione.ora.sid(), fgSeq, kickAck, KxVpn.state == "on", 0, quit, SystemClock.elapsedRealtime())
    }

    /** un tentativo del «vado via» (con [quit] i primi tre); [sid] e [gen] = l'apertura che si sta chiudendo, [tried] = volte già provate,
     *  [da] = quando si è usciti */
    private fun bye(sid: String, gen: Int, ack: Long, vpnOn: Boolean, tried: Int, quit: Boolean, da: Long) {
        fun ms() = SystemClock.elapsedRealtime() - da
        fun dopo(fra: Long, n: Int) { App.main.postDelayed({ if (gen == fgSeq) bye(sid, gen, ack, vpnOn, n, false, da) }, fra) }
        hbPool.execute {
            if (gen != fgSeq || !Saluto.vale(ms())) return@execute // tornato, oppure la TV ha dormito e il saluto non serve più
            if (Saluto.aspetta(tried, Net.type())) { dopo(Saluto.RETE_MS, tried); return@execute }
            var n = tried
            var code: Int
            do {
                // il cliente è già tornato: non è più uscito, e il battito del ritorno dice tutto
                if (gen != fgSeq) return@execute
                code = try {
                    Panel.heartbeat(null, ack, vpnOn, "", null, vis = false, seg = Sessione.ora.segna(sid), ms = if (quit) Saluto.QUIT_NET_MS else Saluto.NET_MS).first
                } catch (t: Throwable) { Log.w("KairosXC", "hb", t); 0 }
                n++
            } while (quit && n < Saluto.TRIES && Saluto.again(code, n))
            // app in sfondo: gli eventi rimasti in coda partono adesso
            if (tried == 0) try { Telemetry.flush() } catch (t: Throwable) { Log.w("KairosXC", "ev", t) }
            // senza niente che tenga sveglia la TV: se dorme, il tentativo parte quando si sveglia
            if (Saluto.again(code, n, ms())) dopo(Saluto.waitMs(n), n)
        }
    }

    private fun handle(j: JSONObject) {
        // «Aggiornamenti app» del pannello (um: auto | block | ask, 6 dicembre 2026): PRIMA dei comandi, così «upd» e «update» trovano
        // già il valore giusto. Campo assente (pannello vecchio) = resta quello di register
        if (j.has("um")) try { Updater.setMode(UpdGate.fromBeat(j.optString("um"), Store.updMode)) } catch (t: Throwable) { Log.w("KairosXC", "um", t) }
        // controllo remoto: impostazioni imposte e comandi (un errore lì non ferma il resto: «Disconnetti», permessi, stato)
        try { Remote.onBeat(j) } catch (t: Throwable) { Log.w("KairosXC", "rc", t) }
        // avviso del debito: testo e modo a ogni battito (pagato → testo vuoto, sparisce)
        if (j.has("dbt")) try { Debt.update(j.optString("dbt"), j.optJSONObject("dbm")) } catch (t: Throwable) { Log.w("KairosXC", "debt", t) }
        val sat = j.optJSONArray("sat")
        if (sat != null) for (i in 0 until sat.length()) Portals.markBad(sat.optString(i), 30 * 60_000L)
        val kick = j.optLong("kick", 0)
        if (kick > 0) {
            kickAck = kick
            if (kick != Store.kickSeen) {
                Store.kickSeen = kick
                ui { val a = App.top as? BaseActivity; if (a != null) a.onKicked() else pendingKick = true }
            }
        }
        val s = Panel.state ?: return
        var changed = false
        val vm = j.optString("vm", "")
        if (vm.isNotEmpty() && vm != s.vpnMode) changed = true
        val acc = s.account
        if (j.has("ms") && acc != null && j.optInt("ms") != acc.maxStreams) changed = true
        val pm = j.optString("pm", "")
        if (pm.isNotEmpty() && acc != null && pm.split("|").take(2).joinToString("|") != acc.plMode + "|" + acc.plDefault) changed = true
        if (j.has("ph")) {
            val off = try { val o = JSONObject(j.optString("ph").ifEmpty { "{}" }); o.keys().asSequence().toList().sorted().joinToString(",") } catch (_: Exception) { "" }
            if (off != s.offPerms()) changed = true
        }
        val nv = j.optString("pv", "")
        if (nv.isNotEmpty()) { if (pv.isNotEmpty() && nv != pv) changed = true; pv = nv }
        // manutenzione accesa dal pannello: si passa subito alla schermata di attesa
        if (j.optInt("mt", 0) == 1) changed = true
        // account cambiato dal pannello (profili creati, modificati o tolti, profili massimi, blocco…): impronta «af».
        // Assente (pannello vecchio): come prima
        val af = j.optString("af", "")
        if (af.isNotEmpty() && af != s.af) changed = true
        val unseen = j.optInt("unseen", -1)
        if (unseen > K.unseenMessages().size) changed = true
        if (changed || SystemClock.elapsedRealtime() - lastReg > 20 * 60_000L) refresh()
    }

    /** rilegge lo stato dal pannello e riallinea l'app */
    fun refresh() {
        lastReg = SystemClock.elapsedRealtime()
        val s = try { Panel.register() } catch (_: Exception) { return }
        Vpns.warm() // libreria WireGuard caricata qui, non sul thread principale
        try { Panel.rekey() } catch (_: Throwable) {} // 3.5.0: segreto nuovo al pannello, se c'è ancora quello vecchio (mai bloccante)
        ui { applyState(s) }
    }

    fun applyState(s: State) {
        val a = App.top as? BaseActivity
        if (!s.active) { a?.goActivation(); return }
        // permesso «lite» cambiato dal pannello: la modalità leggera effettiva si ricalcola (come una scelta dalle Impostazioni)
        App.lite = App.I.detectLite()
        App.max = Store.liteMode == "max"
        Vpns.apply(a)
        if (!App.isPlayer(App.top)) {
            Sync.start() // mai durante la visione
            // 3.5.0: controllo dei server di riserva fuori visione (Portals.probe, al massimo ogni 6 ore per playlist; prima non
            // lo chiamava nessuno): la riserva è già scelta prima di un blocco. Su un thread suo, non frena le liste
            net { try { if (App.calm() && Vpns.awaitForced()) Portals.probe(K.active()) } catch (_: Throwable) {} }
            // 16 dicembre 2026: il server in uso fa ancora entrare questa casa? Se risponde «vietato» e un DNS di riserva no, si passa
            // a quello prima che il cliente apra un canale (PortalReach.onOpen, al massimo ogni 10 minuti)
            net { try { if (App.calm() && Vpns.awaitForced() && PortalReach.onOpen(K.active(), check = { PortalReach.ensure(it, why = "apertura", stop = { App.viewing() }) }) && !App.viewing()) Sync.start() } catch (_: Throwable) {} }
        }
        a?.stateChanged()
        // profilo in uso tolto dal pannello: di nuovo «Chi guarda?» (durante la visione al ritorno nel menu, vedi BaseActivity)
        a?.checkProfile()
    }
}
