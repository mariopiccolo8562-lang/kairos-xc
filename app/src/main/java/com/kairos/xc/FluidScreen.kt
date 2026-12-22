package com.kairos.xc

import android.app.Activity
import android.os.Build

/**
 * 4.1.25 «Partite fluide»: la parte che tocca lo schermo (le regole stanno in [Fluid]). Chiamata da ogni schermata quando torna in primo
 * piano ([BaseActivity.onResume]): con la voce accesa chiede la modalità a 50 Hz della stessa risoluzione, se c'è; con la voce spenta
 * toglie la richiesta, se l'aveva messa lei. Se qualcosa non va non fa niente: lo schermo resta com'è.
 */
object FluidScreen {
    /** frequenza dello schermo per il pannello ([Fluid.tag]); vuoto finché non si è letta */
    @Volatile var tag = ""

    @android.annotation.TargetApi(Build.VERSION_CODES.M)
    fun apply(a: Activity) {
        if (Build.VERSION.SDK_INT < 23) return
        try {
            @Suppress("DEPRECATION")
            val d = a.windowManager.defaultDisplay ?: return
            val cur = d.mode ?: return
            val same = d.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
            val rates = same.map { it.refreshRate }
            tag = Fluid.tag(cur.refreshRate, rates)
            val lp = a.window.attributes
            val want = if (Fluid.now()) Fluid.pick(rates) else null
            val id = if (want != null) same.firstOrNull { Fluid.near(it.refreshRate, want) }?.modeId ?: 0 else 0
            if (lp.preferredDisplayModeId != id) { lp.preferredDisplayModeId = id; a.window.attributes = lp }
        } catch (_: Throwable) {}
    }
}
