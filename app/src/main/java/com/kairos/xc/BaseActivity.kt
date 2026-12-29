package com.kairos.xc

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView

/** Base di tutte le schermate: schermo intero, stato dell'abbonamento, VPN, «Disconnetti» dal pannello */
abstract class BaseActivity : Activity() {
    /** le schermate dei contenuti richiedono un abbonamento attivo */
    open val needsActive = true

    private var clockView: TextView? = null
    private val clockTick = object : Runnable {
        override fun run() {
            clockView?.text = Ui.hm(System.currentTimeMillis())
            shieldRefresh()
            App.main.postDelayed(this, 20_000)
        }
    }
    private var shieldView: ImageView? = null
    private var dnsView: ImageView? = null

    /**
     * Lucchetto «DNS» accanto allo scudo (13 novembre 2026): c'è quando il fornitore ha acceso il DNS cifrato dal pannello.
     * Colori e frasi in [DnsBadge]. Al tocco dice lo stato; dopo un rifiuto o un errore riprova.
     */
    private var dnsPill: Pills.Pill? = null
    private var rotPill: Pills.Pill? = null
    private var ponPill: Pills.Pill? = null // «PONTE» (24 novembre 2026)
    fun dnsBadge(v: ImageView?) {
        v ?: return
        // 23 novembre 2026 (il titolare: «scrivi CRIPTO DNS, falli della stessa dimensione»): al posto del lucchetto il pulsante
        // largo «CRIPTO DNS» e accanto «ROTAX DNS» (Pills, RotBadge)
        val p = Pills.swap(v, R.drawable.ic_dns_lock, "CRIPTO", "DNS")
        if (p != null) {
            dnsPill = p; dnsView = p.icon
            p.box.setOnClickListener { dnsTap() }
            rotPill = Pills.after(p, R.drawable.ic_dns_rot, "ROTAX", "DNS", false)?.also { r -> r.box.setOnClickListener { rotTap() } }
            ponPill = rotPill?.let { r -> Pills.after(r, R.drawable.ic_ponte, "PONTE", "KAIROS", false) }?.also { q -> q.box.setOnClickListener { ponteTap() } }
        } else { dnsView = v; v.setOnClickListener { dnsTap() } }
        dnsRefresh()
    }
    /** «ROTAX DNS»: c'è quando la lista in uso ha server di riserva; il numero = quanti indirizzi */
    fun rotRefresh() {
        ponteRefresh()
        val r = rotPill ?: return
        val s = RotBadge.of(K.active().firstOrNull())
        r.box.visibility = View.VISIBLE // 24 novembre 2026: sempre in vista, grigio senza lista
        if (s == null) { Pills.paint(r, 0xCCFFFFFF.toInt()); r.box.alpha = 0.75f; r.box.contentDescription = "ROTAX DNS"; return }
        r.box.alpha = 1f
        r.count?.text = s.second.toString()
        Pills.paint(r, RotBadge.color(s.first))
        r.box.contentDescription = RotBadge.text(s.first, s.third, s.second)
    }
    fun rotTap() { val s = RotBadge.of(K.active().firstOrNull()); Ui.toast(if (s == null) RotBadge.MSG else RotBadge.text(s.first, s.third, s.second)) }
    /** «PONTE» (24 novembre 2026, il titolare: «icona con una figura di un ponte»): c'è quando la lista passa dal Ponte del
     *  fornitore, verde se il Ponte va bene, giallo se usa una riserva. Al tocco niente dettagli. */
    fun ponteRefresh() {
        val q = ponPill ?: return
        val st = RotBadge.ponte(K.active().firstOrNull())
        q.box.visibility = View.VISIBLE // sempre in vista: grigio se la lista non passa dal Ponte
        Pills.paint(q, if (st == null) 0xCCFFFFFF.toInt() else RotBadge.color(st))
        q.box.alpha = if (st == null) 0.75f else 1f
        q.box.contentDescription = "PONTE " + RotBadge.ponteText(st ?: "")
    }
    fun ponteTap() { Ui.toast(RotBadge.ponteText(RotBadge.ponte(K.active().firstOrNull()) ?: "")) }
    /** stato del DNS cifrato da mostrare ("" = il fornitore non lo ha acceso: niente lucchetto) */
    fun dnsState(): String = DnsBadge.state(Remote.sdns && Panel.state?.active == true, KxVpn.state == "on", DnsShield.state)
    fun dnsRefresh() {
        onDnsChanged()
        rotRefresh()
        val v = dnsView ?: return
        val box: View = dnsPill?.box ?: v
        val st = dnsState()
        box.visibility = View.VISIBLE // 24 novembre 2026: sempre in vista, grigio se il fornitore non lo ha acceso
        box.isFocusable = true; box.isClickable = true
        v.imageTintList = android.content.res.ColorStateList.valueOf(if (st.isEmpty()) 0xCCFFFFFF.toInt() else DnsBadge.color(st))
        dnsPill?.let { Pills.paint(it, if (st.isEmpty()) 0xCCFFFFFF.toInt() else DnsBadge.color(st)) }
        box.alpha = if (st == "off" || st.isEmpty()) 0.75f else 1f
        box.contentDescription = if (st.isEmpty()) "DNS cifrato non attivo" else DnsBadge.text(st)
    }
    fun dnsTap() {
        val st = dnsState()
        if (st.isEmpty()) { Ui.toast("DNS cifrato non attivo: lo decide il fornitore"); return }
        if (!DnsBadge.canRetry(st)) { Ui.toast(DnsBadge.text(st)); return }
        DnsShield.retry()
        Vpns.apply(this)
        Ui.toast(if (st == "denied") "DNS cifrato: riprovo. Conferma la richiesta di Android" else "DNS cifrato: riprovo ad attivarlo…")
        for (ms in longArrayOf(800, 2_000, 4_000, 8_000)) App.main.postDelayed({ if (!isFinishing) dnsRefresh() }, ms)
    }
    /** lo stato del DNS cifrato può essere cambiato: le Home che lo disegnano a modo loro si aggiornano qui */
    open fun onDnsChanged() {}


    /** Scudo VPN nella barra in alto. Compare solo se il fornitore lo ha permesso dal pannello: VPN «Consentita» + permesso
     *  «Accendere/spegnere la VPN». Con «Sempre attiva» è un semplice indicatore (acceso, non si tocca); altrimenti è nascosto. */
    private var vpnPill: Pills.Pill? = null
    fun vpnShield(v: ImageView?) {
        v ?: return
        // 24 novembre 2026 (il titolare: «è scomparso lo scudo della VPN… a tutte le app devono esserci in PRIMO PIANO PONTE,
        // ROTEX, DNS e VPN»): al posto dell'icona il pulsante largo «SCUDO VPN», uguale a CRIPTO DNS / ROTAX DNS / PONTE
        val p = Pills.swap(v, R.drawable.ic_shield, "SCUDO", "VPN")
        if (p != null) { vpnPill = p; shieldView = p.icon; p.box.setOnClickListener { vpnToggle() } }
        else { shieldView = v; v.setOnClickListener { vpnToggle() } }
        shieldRefresh()
    }
    fun shieldRefresh() {
        dnsRefresh()
        val v = shieldView ?: return
        val s = Panel.state
        val ok = s != null && s.active && s.vpnConf.isNotEmpty()
        val can = ok && s!!.vpnMode == "allow" && s.perm("vpn")
        val forced = ok && s!!.vpnMode == "force"
        // la VPN la gestisce il fornitore (sempre attiva, consentita senza permesso, spenta): lo scudo c'è lo stesso e si può
        // premere, per leggere «VPN gestita dal fornitore» (voce «shield» del pannello)
        val managed = s != null && s.active && s.vpnShield
        @Suppress("UNUSED_VARIABLE") val shown = can || forced || managed // 24 novembre 2026: lo scudo c'è sempre (grigio se la VPN non c'è)
        val box: View = vpnPill?.box ?: v
        box.visibility = View.VISIBLE
        box.isFocusable = true; box.isClickable = true
        val st = KxVpn.state
        val on = st == "on" || (forced && KxVpn.active())
        val col = if (on) 0xFF2EE59D.toInt() else if (st == "connecting" || st == "error" || st == "denied") 0xFFF5B041.toInt() else 0xCCFFFFFF.toInt()
        v.imageTintList = android.content.res.ColorStateList.valueOf(col)
        vpnPill?.let { Pills.paint(it, col) }
        box.alpha = if (on || st == "connecting") 1f else 0.75f
        box.contentDescription = if (!can) "VPN gestita dal fornitore" else if (on) "VPN attiva: premi per spegnerla" else "VPN spenta: premi per accenderla"
    }
    private fun vpnToggle() {
        val s = Panel.state ?: return
        if (!(s.active && s.vpnConf.isNotEmpty() && s.vpnMode == "allow" && s.perm("vpn"))) { Ui.toast("VPN gestita dal fornitore"); return }
        Store.vpnUser = !Store.vpnUser
        if (Store.vpnUser) Vpns.retry()
        Ui.toast(if (Store.vpnUser) "Attivo la VPN…" else "VPN spenta")
        Vpns.apply(this)
        shieldRefresh()
        for (ms in longArrayOf(800, 2_000, 4_000, 8_000)) App.main.postDelayed({ if (!isFinishing) shieldRefresh() }, ms)
    }
    /** lo stato dal pannello è cambiato: prima lo scudo, poi la schermata */
    fun stateChanged() { shieldRefresh(); onStateChanged() }

    /** tema scelto dal cliente (vedi [Temi]): colori e immagini di tutta la schermata */
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        // letto una volta sola: se il tema del pannello arriva mentre la schermata si apre, colori e misure restano dello stesso stile
        try { look = Temi.cur; Temi.config(look)?.let { applyOverrideConfiguration(it) } } catch (_: Throwable) {}
    }
    /** stile con cui è nata questa schermata */
    protected var look: Temi.T = Temi.ALL[0]
        private set

    override fun onUserInteraction() { super.onUserInteraction(); Idle.touch() }

    // 4.1.29 ([TvGuardia]): un tasto (più sotto) o un tocco vero, non le schermate che l'app apre da sola: per quelle Android chiama
    // onUserInteraction lo stesso
    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean { TvGuardia.tasto(); return super.dispatchTouchEvent(event) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // dopo una chiusura forzata di Android (poca memoria) si riparte dall'ultimo stato salvato
        if (Panel.state == null) Panel.loadCached()
        Vpns.forgetAsk()
        if (App.lite) overridePendingTransition(0, 0)
    }

    /** schermata aperta dall'Area riservata: con l'area chiusa (app andata in sfondo, riavvio) non si riapre */
    val inArea: Boolean by lazy { intent?.getBooleanExtra(Area.EXTRA, false) == true }

    /** schermata non visibile (dopo onStop): entrando nel lettore lascia andare le immagini */
    var stopped = false
        private set
    /** immagini lasciate andare perché sopra c'è il lettore: si ricaricano al ritorno */
    private var imgReleased = false
    /** sopra c'è il lettore: le immagini che arrivano adesso (dalla rete) si caricano solo al ritorno */
    val imagesReleased: Boolean get() = imgReleased

    override fun onStart() {
        super.onStart()
        stopped = false
        if (inArea && !Area.open && !isFinishing) finish()
        if (imgReleased) {
            imgReleased = false
            window.setBackgroundDrawableResource(R.drawable.app_window)
            restoreImages()
        }
    }

    override fun onStop() {
        super.onStop()
        stopped = true
        // si è appena aperto il lettore sopra questa schermata
        if (!App.isPlayer(this) && App.isPlayer(App.top)) releaseForPlayer()
        // 4.1.29 ([Filo]): si esce mentre il server tace: il collegamento si chiude adesso, non dopo gli 8 secondi di ascolto
        App.main.postDelayed({ bg { try { Filo.sgombera() } catch (_: InterruptedException) {} } }, 700)
    }

    /** sopra c'è il lettore: sfondi e locandine di questa schermata via dalla memoria (il buffer video ha spazio) */
    fun releaseForPlayer() {
        if (imgReleased || App.isPlayer(this) || this is ActivationActivity) return
        imgReleased = true
        releaseImages()
        // sfondo della finestra (immagine 960×540): un colore pieno finché la schermata è sotto il lettore
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(androidx.core.content.ContextCompat.getColor(this, R.color.bg)))
        Img.free()
    }

    /** immagini grandi della schermata da lasciare andare / da ricaricare (dalla cache su disco) */
    open fun releaseImages() {}
    open fun restoreImages() {}

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (TvGuardia.tasto(event)) return true // 4.1.29: ha fatto ripartire la visione ferma a TV spenta
        Img.key(this, event) // tasto tenuto premuto: i caricamenti delle immagini aspettano il rilascio
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        super.onResume()
        FluidScreen.read(this) // 4.1.25 «Partite fluide»: qui si legge soltanto a quanti Hz è lo schermo (per il pannello); la richiesta la fa il lettore
        Img.reset(this)
        if (needsActive) {
            val s = Panel.state ?: Panel.loadCached()
            if (s == null || !s.active) { goActivation(); return }
            if (checkProfile()) return // profilo tolto dal pannello mentre si guardava
            Vpns.apply(this)
        }
        if (clockView != null) { App.main.removeCallbacks(clockTick); clockTick.run() }
        shieldRefresh()
        // «Disconnetti» arrivato mentre si passava da una schermata all'altra
        if (Pulse.pendingKick) { Pulse.pendingKick = false; onKicked() }
        Updater.offer(this) // versione nuova trovata mentre si guardava un canale: la si propone qui
        // comandi del pannello rimasti in attesa durante la visione (liste, permesso, speed test)
        if (!App.isPlayer(this)) Remote.idle()
        Debt.show(this) // avviso del debito, se il pannello lo ha acceso per questo cliente
        // 4.0.6: l'app è appena ripartita da sola perché un canale l'aveva piantata: il cliente legge che il canale non è disponibile
        // 4.1.24: la prima volta il canale non si incolpa: una riga che non chiede OK e il canale si può riaprire (Unavail.twice)
        if (needsActive && !App.isPlayer(this) && !isFinishing) {
            val n = Unavail.takeMessage()
            if (n != null) Ui.dialog(this, "Canale non disponibile", "Il canale «$n» non è disponibile in questo momento.\nProva un altro canale.")
            else if (Unavail.takeRestart()) Ui.toast(Unavail.RESTARTED)
        }
    }

    override fun onPause() {
        super.onPause()
        App.main.removeCallbacks(clockTick)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immersive()
        // una finestra (messaggio, PIN…) prende i tasti: il rilascio di un tasto tenuto premuto non arriverebbe qui
        else Img.reset(this)
    }

    @Suppress("DEPRECATION")
    fun immersive() {
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
    }

    fun clock(v: TextView?) {
        clockView = v
        if (v != null) v.text = Ui.hm(System.currentTimeMillis())
    }

    /**
     * Il profilo in uso non c'è più (tolto dal pannello): si torna a «Chi guarda?». Mai nel lettore (si applica al ritorno
     * nei menu) né nella scelta del profilo stessa. true = questa schermata è stata lasciata.
     */
    fun checkProfile(): Boolean {
        if (!needsActive || App.isPlayer(this) || this is ProfilesActivity || isFinishing) return false
        if (!K.profileGone()) return false
        startActivity(Intent(this, ProfilesActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
        return true
    }

    fun goActivation() {
        if (this is ActivationActivity) return
        startActivity(Intent(this, ActivationActivity::class.java).putExtra("stay", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }

    /**
     * Il fornitore ha premuto «Disconnetti» nel pannello: si ferma la visione senza nessun avviso (i controlli a distanza sono
     * invisibili al cliente). Nei menu non c'è niente da fermare; il lettore e l'anteprima della lista canali lo fanno da sé.
     */
    open fun onKicked() {}

    /** 4.1.29 ([TvGuardia]): la TV è spenta di sicuro da qualche minuto: si ferma la visione come uscendo dall'app; [spenta] falso = è tornata, si riparte */
    open fun onTv(spenta: Boolean) {}
    /** va una radio: si ascolta anche a schermo spento */
    open fun soloAudio(): Boolean = false

    /** lo stato dal pannello è cambiato (playlist, permessi, messaggi…) */
    open fun onStateChanged() {}

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == Vpns.REQ) Vpns.onConsent(resultCode == RESULT_OK)
        if (requestCode == DnsShield.REQ) DnsShield.onConsent(resultCode == RESULT_OK)
    }

    override fun finish() {
        super.finish()
        if (App.lite) overridePendingTransition(0, 0)
    }

    fun open(c: Class<out Activity>, fill: (Intent.() -> Unit)? = null) {
        val i = Intent(this, c)
        fill?.invoke(i)
        startActivity(i)
    }
}
