package com.kairos.xc

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Aggiornamento con un tocco solo (7 dicembre 2026). Il titolare: «semplifica l'aggiornamento». Sulle Fire TV (Android 9 e 11)
 * Android obbliga alla sua conferma «Installa», e nessuna app la può togliere; da Android 12 c'è già l'aggiornamento senza
 * conferma ([Quiet]). Prima il cliente faceva tre passi: «Installa ora» nella finestra dell'app, «Installa» di Android, «Apri».
 * Ora, con la versione nuova già scaricata e verificata:
 * - all'apertura in un menu l'app passa direttamente alla schermata di Android ([go]), una volta per versione: se il cliente la
 *   chiude, la volta dopo torna la finestra di sempre con «Più tardi»;
 * - finita l'installazione l'app si riapre da sola ([relaunch], [Reopen]) fino ad Android 9 (Fire OS 7: Fire TV Stick Lite,
 *   Stick 3ª gen, 4K): da Android 10 Android non lascia aprire schermate da dietro le quinte e resta il suo «Apri».
 * Regole pure: provate in UpdDirectTest.
 */
object UpdDirect {
    /** dopo un'installazione fatta partire da noi, entro quanto la versione nuova si riapre da sola */
    const val REOPEN_MS = 15 * 60_000L

    /** si passa direttamente alla schermata di Android? (sotto Android 12, APK pronto, non già fatto per questa versione) */
    fun go(sdk: Int, ready: Boolean, tried: Int, code: Int): Boolean = sdk < 31 && ready && code > 0 && tried != code

    /**
     * 3.6.19 (il titolare: «gli aggiornamenti sono fastidiosi: rendi tutto quasi invisibile»): niente più finestra «Installa ora /
     * Più tardi». Con la versione nuova già scaricata, l'app apre da sola la schermata «Installa» di Android al massimo una volta
     * al giorno e solo appena aperta (entro [OPEN_MS] dall'apertura), mai mentre il cliente sta già usando i menu.
     */
    const val DAY_MS = 24 * 60 * 60_000L
    const val OPEN_MS = 90_000L
    fun daily(ready: Boolean, lastAt: Long, now: Long, sinceOpenMs: Long): Boolean =
        ready && (lastAt <= 0L || now - lastAt >= DAY_MS || now < lastAt) && sinceOpenMs in 0..OPEN_MS

    /** tentativo senza conferma (Android 12+) già fatto per [code] oggi? Il giorno dopo si riprova (prima: uno solo per versione) */
    fun quietDone(tried: Int, code: Int, at: Long, now: Long): Boolean = tried == code && at > 0L && now >= at && now - at < DAY_MS

    /** la versione appena installata si riapre da sola? (fino ad Android 9, installazione partita da noi da poco) */
    fun relaunch(sdk: Int, sinceMs: Long): Boolean = sdk < 29 && sinceMs in 0..REOPEN_MS
}

/** «app aggiornata» (MY_PACKAGE_REPLACED, arriva solo a questa app): riapre Kairos XC se l'aggiornamento l'avevamo fatto partire noi */
class Reopen : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val at = try { Store.selfInstallAt } catch (_: Exception) { 0L }
        if (at <= 0L) return
        try { Store.selfInstallAt = 0L } catch (_: Exception) {}
        if (!UpdDirect.relaunch(Build.VERSION.SDK_INT, System.currentTimeMillis() - at)) return
        try { c.startActivity(Intent(c, ActivationActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)) } catch (_: Exception) {}
    }
}
