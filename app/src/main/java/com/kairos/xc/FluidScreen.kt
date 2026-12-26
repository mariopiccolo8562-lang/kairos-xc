package com.kairos.xc

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display

/**
 * 4.1.25 «Partite fluide»: la parte che tocca lo schermo (le regole stanno in [Fluid]).
 * La richiesta dei 50 Hz si fa SOLO sulla finestra del lettore, mentre va un canale in diretta ([apply] con [want]): mai nei menu, mai
 * nei film (24 immagini al secondo a 50 Hz scattano di più) e non sui canali a 30 o 60 immagini. Prima versione, mai uscita: la chiedeva
 * ogni schermata, ma da Android 10 a ogni cambio di schermata lo schermo sarebbe tornato a 60 Hz e poi di nuovo a 50 (trovato in revisione).
 * Lo schermo cambia entrando e uscendo dal lettore; cambiando canale solo se quello nuovo vuole altro ([Fluid], [FluidFps]).
 * Nelle altre schermate si legge soltanto a quanti Hz è lo schermo, per dirlo al pannello ([read]). Se qualcosa non va non si fa niente.
 */
object FluidScreen {
    /** frequenza dello schermo per il pannello ([Fluid.tag]); vuoto finché non si è letta */
    @Volatile var tag = ""
    /** da quando l'app è aperta ha chiesto i 50 Hz almeno una volta */
    @Volatile private var asked = false

    /** solo lettura: a quanti Hz è lo schermo e se i 50 ci sono. Non tocca la finestra */
    @android.annotation.TargetApi(Build.VERSION_CODES.M)
    fun read(a: Activity) {
        if (Build.VERSION.SDK_INT < 23) return
        try {
            @Suppress("DEPRECATION")
            val d = a.windowManager.defaultDisplay ?: return
            val cur = d.mode ?: return
            // dentro il lettore con i 50 Hz chiesti si leggerebbe «50»: il dato per il pannello è quello dei menu
            if (a.window.attributes.preferredDisplayModeId != 0) return
            tag = Fluid.tag(tag, asked, cur.refreshRate, d.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }.map { it.refreshRate })
        } catch (_: Throwable) {}
    }

    /** 4.1.27: con la voce accesa, su questo schermo l'app può davvero cambiare gli Hz mentre si guarda? Se i 50 Hz non ci sono (quasi
     *  tutti i telefoni) no, e lì, come con la voce spenta, il lettore resta com'era: staccate le cuffie va in pausa ([Players.build]) */
    @android.annotation.TargetApi(Build.VERSION_CODES.M)
    fun changes(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 23 || !Fluid.now()) return false
        return try {
            val d = (ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).getDisplay(Display.DEFAULT_DISPLAY)
            val cur = d.mode
            Fluid.changes(d.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }.map { it.refreshRate })
        } catch (_: Throwable) { false }
    }

    /** la finestra del lettore: con [want] chiede la modalità a 50 Hz della stessa risoluzione, se c'è; senza, toglie la richiesta */
    @android.annotation.TargetApi(Build.VERSION_CODES.M)
    fun apply(a: Activity, want: Boolean) {
        if (Build.VERSION.SDK_INT < 23) return
        try {
            val lp = a.window.attributes
            var id = 0
            if (want) {
                @Suppress("DEPRECATION")
                val d = a.windowManager.defaultDisplay ?: return
                val cur = d.mode ?: return
                val same = d.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
                val hz = Fluid.pick(same.map { it.refreshRate })
                id = if (hz != null) same.firstOrNull { Fluid.near(it.refreshRate, hz) }?.modeId ?: 0 else 0
            }
            if (id != 0) asked = true
            if (lp.preferredDisplayModeId != id) { lp.preferredDisplayModeId = id; a.window.attributes = lp }
        } catch (_: Throwable) {}
    }
}
