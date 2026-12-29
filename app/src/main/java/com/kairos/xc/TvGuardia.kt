package com.kairos.xc

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.view.Display
import android.view.KeyEvent
import org.json.JSONObject

/**
 * 4.1.29: ascolta schermo, standby e HDMI finché l'app è davanti, e chiede alla regola ([TvSpenta]) se la TV è spenta. Se è sicuro: motori
 * fermi e linea libera ([BaseActivity.onTv]), «vado via» al pannello ([Pulse.tv]); quando torna, tutto riparte da solo. Se non è sicuro parte
 * solo una riga per il pannello, e il canale non si tocca. Non tiene sveglia la chiavetta: a visione ferma lo schermo può addormentarsi, e da
 * lì vale la strada di sempre (standby e ritorno). Tutto sul thread principale; se Android non dà un'informazione, quella non conta.
 */
object TvGuardia {
    private const val GIRO_MS = 15_000L
    private var regola: TvSpenta? = null
    private var on = false
    private fun mono(): Long = android.os.SystemClock.elapsedRealtime()
    private fun audio(): AudioManager? = App.I.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private fun schermi(): DisplayManager? = App.I.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager

    /** il dispositivo è in standby; se Android non lo dice, no */
    private fun dorme(): Boolean = (App.I.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive == false

    /** la visione è ferma perché la TV è spenta */
    val ferma: Boolean get() = regola?.ferma == true

    private val giro = object : Runnable { override fun run() { if (!on) return; guarda(); App.main.postDelayed(this, GIRO_MS) } }
    private val hdmiR = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { hdmi(i); guarda() } }
    private val schermoL = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) {}
        override fun onDisplayRemoved(id: Int) {}
        override fun onDisplayChanged(id: Int) { if (id == Display.DEFAULT_DISPLAY) guarda() }
    }

    fun foreground(fg: Boolean) {
        if (fg == on) return
        on = fg
        App.main.removeCallbacks(giro)
        try {
            if (fg) {
                (regola ?: TvSpenta(!Store.tvHdmiNo && fidati()).also { regola = it }).riapri()
                val f = IntentFilter(AudioManager.ACTION_HDMI_AUDIO_PLUG) // la manda solo Android; l'ultimo stato arriva subito
                hdmi(if (Build.VERSION.SDK_INT >= 33) App.I.registerReceiver(hdmiR, f, Context.RECEIVER_NOT_EXPORTED) else App.I.registerReceiver(hdmiR, f))
                schermi()?.registerDisplayListener(schermoL, App.main)
                App.main.postDelayed(giro, GIRO_MS)
            } else {
                regola?.riapri()
                schermi()?.unregisterDisplayListener(schermoL)
                App.I.unregisterReceiver(hdmiR)
            }
        } catch (_: Throwable) {}
    }

    /** qualcuno ha toccato lo schermo o il telecomando */
    fun tasto() { val r = regola ?: return; if (!on) return; r.tasto(mono()); if (r.ferma) passo(r) }

    /** un tasto del telecomando. Vero = è servito a far ripartire la visione ferma, e non deve fare altro (cambiare canale, mettere in pausa);
     *  «Indietro» e il volume fanno sempre il loro */
    fun tasto(e: KeyEvent): Boolean {
        val era = ferma
        if (e.action == KeyEvent.ACTION_DOWN) tasto()
        return era && e.keyCode !in LIBERI
    }
    private val LIBERI = setOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE)

    private fun hdmi(i: Intent?) {
        val v = i?.getIntExtra(AudioManager.EXTRA_AUDIO_PLUG_STATE, -1) ?: -1
        if (v == 0 || v == 1) regola?.hdmi(v == 1)
    }

    private fun guarda() {
        val r = regola ?: return
        if (!on) return
        when (try { schermi()?.getDisplay(Display.DEFAULT_DISPLAY)?.state } catch (_: Throwable) { null }) {
            null, Display.STATE_UNKNOWN -> r.schermo(null)
            Display.STATE_OFF -> r.schermo(false, standby = try { dorme() } catch (_: Throwable) { false })
            else -> r.schermo(true) // acceso, o acceso a metà: nel dubbio qualcuno può guardare
        }
        passo(r)
    }

    private fun passo(r: TvSpenta) {
        val era = r.credibile
        // addormentandosi la schermata può restare in pausa senza chiudersi: davanti non risulta niente ([App.viewing]), ma il canale va
        val visione = App.viewing() || Pulse.watching != null
        val che = r.passo(mono(), visione, cuffie(), aperte().any { it.soloAudio() })
        if (era && !r.credibile) Store.tvHdmiNo = true
        when (che) {
            TvSpenta.FERMA -> {
                riga(TvSpenta.RIGA_FERMA, r.perche(), Pulse.watching)
                Pulse.tv(spenta = true)
                Area.close() // come uscendo dall'app: al ritorno l'Area riservata richiede il PIN
                for (a in aperte()) try { a.onTv(spenta = true) } catch (_: Throwable) {}
                if (Telemetry.pending() > 0) net { Telemetry.flush() } // da qui non partono più battiti: la riga si manda adesso
            }
            TvSpenta.DUBBIO -> riga(TvSpenta.RIGA_DUBBIO, r.perche(), Pulse.watching) // parte col battito, come le altre righe
            TvSpenta.RIPARTE -> {
                Pulse.tv(spenta = false)
                for (a in aperte()) try { a.onTv(spenta = false) } catch (_: Throwable) {}
            }
        }
    }

    /** le schermate dell'app che si vedono adesso */
    private fun aperte(): List<BaseActivity> = App.alive.filterIsInstance<BaseActivity>().filter { !it.stopped && !it.isFinishing }

    private fun riga(che: String, perche: String, w: Pulse.Watch?) {
        try {
            Telemetry.add(JSONObject().put("t", System.currentTimeMillis()).put("problem", "info").put("action", che).put("outcome", "applicato").put("err", perche)
                .put("title", w?.let { it.ch.ifEmpty { it.title } } ?: "").put("id", w?.chId ?: "").put("k", w?.state ?: "live"))
        } catch (_: Throwable) {}
    }

    private fun uscite(): List<Int> =
        if (Build.VERSION.SDK_INT < 23) emptyList() else try { audio()?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.map { it.type } ?: emptyList() } catch (_: Throwable) { emptyList() }

    private val CUFFIE = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_HEARING_AID, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER)
    private fun cuffie(): Boolean = uscite().any { it in CUFFIE }

    private fun fidati(): Boolean = TvSpenta.fidati(proprieta("ro.hdmi.device_type").ifEmpty { proprieta("ro.hdmi.cec_device_types") },
        altoparlante = Build.VERSION.SDK_INT < 23 || uscite().any { it == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER })
    /** che cosa dice di essere il dispositivo sull'HDMI; vuoto se non lo dice */
    private fun proprieta(n: String): String =
        try { Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, n) as? String ?: "" } catch (_: Throwable) { "" }
}
