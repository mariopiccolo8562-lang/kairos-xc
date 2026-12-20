package com.kairos.xc

import android.app.Activity
import android.app.AlertDialog
import android.os.SystemClock

/**
 * Chiusura da sola (4.1.17, 19 dicembre 2026; il titolare: «se il cliente esce male, dopo 10 minuti che l'app sta nel menu esci da
 * sola»). Con l'app in vista nei menu e il telecomando fermo da [minutes] minuti compare «L'app si chiude tra 30 secondi»: un tasto
 * qualsiasi e si resta, altrimenti l'app si chiude come con «Esci». Mai durante la visione a schermo intero; l'anteprima piccola
 * non la ferma (tiene occupata la linea). Mai mentre scarica le liste o un aggiornamento.
 * Minuti dal pannello (voce «x.idle»: off, 10, 20, 30); senza scelta 10 nelle versioni di prova, spenta nelle ufficiali.
 */
object Idle {
    const val WARN_S = 30
    private const val TICK = 10_000L
    private var last = 0L
    private var running = false
    private var dlg: AlertDialog? = null

    fun minutes(rc: String?, prova: Boolean): Int = when (rc) { "10", "20", "30" -> rc.toInt(); "off" -> 0; else -> if (prova) 10 else 0 }
    /** è ora di avvisare? */
    fun due(min: Int, idleMs: Long, player: Boolean, busy: Boolean): Boolean = min > 0 && !player && !busy && idleMs >= min * 60_000L

    /** l'app sta lavorando (scarica le liste o un aggiornamento)? Le liste ferme ad aspettare che finisca la visione non contano: dalla
     *  4.1.24 aspettano senza limite, e con l'anteprima rimasta accesa l'app non si sarebbe chiusa mai (linea occupata tutta la notte) */
    fun busy(syncRunning: Boolean, syncWaiting: Boolean, updating: Boolean): Boolean = (syncRunning && !syncWaiting) || updating

    /** il cliente ha toccato il telecomando, o è cambiata schermata */
    fun touch() { last = SystemClock.elapsedRealtime() }

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            App.main.postDelayed(this, TICK)
            val a = App.top ?: return
            if (App.isPlayer(a)) { touch(); return }
            // 4.1.24: le liste che aspettano la fine della visione (anteprima compresa) non stanno scaricando: non tengono aperta l'app
            if (dlg == null && due(Remote.idleMin, SystemClock.elapsedRealtime() - last, false, busy(Sync.running, Sync.waiting, Updater.working))) warn(a)
        }
    }

    fun foreground(fg: Boolean) {
        App.main.removeCallbacks(tick)
        running = fg
        if (fg) { touch(); App.main.postDelayed(tick, TICK) } else close()
    }

    private fun close() { try { dlg?.dismiss() } catch (_: Throwable) {}; dlg = null }

    private fun warn(a: Activity) {
        if (a.isFinishing) return
        var left = WARN_S
        val end = SystemClock.elapsedRealtime() + WARN_S * 1000L
        fun text() = "Non stai usando Kairos XC: l'app si chiude tra $left secondi.\n\nPremi un tasto per restare."
        val d = Ui.dialog(a, "Sei ancora lì?", text(), "Resta") ?: return
        dlg = d
        d.setOnKeyListener { _, _, e -> if (e.action == android.view.KeyEvent.ACTION_UP) { touch(); close() }; true }
        d.setOnDismissListener { touch(); if (dlg === d) dlg = null }
        App.main.postDelayed(object : Runnable {
            override fun run() {
                if (dlg !== d) return
                left = ((end - SystemClock.elapsedRealtime() + 999) / 1000).toInt()
                if (left <= 0) { close(); Remote.exitNow(); return }
                d.setMessage(text())
                App.main.postDelayed(this, 1_000)
            }
        }, 1_000)
    }
}
