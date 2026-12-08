package com.kairos.xc

import android.content.Context

/**
 * «Pulizia automatica» (19 novembre 2026). Il titolare: «dammi la possibilità su ogni applicazione di attivare con un bottone
 * lo svuotamento della RAM in automatico, con opzione di tot giorni, così da tenere sempre pulita la RAM del dispositivo».
 * Voce del pannello «clean» = ogni quanti giorni (1, 3, 7, 15, 30); spenta di serie (nessun valore = mai).
 * Quando è il momento, al primo battito del pannello in cui il cliente NON sta guardando:
 *  - svuota la cache delle immagini DELL'APP (locandine e loghi: si riscaricano quando servono) e quella in memoria.
 * 3.5.2 (8 dicembre 2026): non chiude più i processi delle altre app (tolti killBackgroundProcesses e il permesso
 * KILL_BACKGROUND_PROCESSES): l'app pulisce solo le cose sue.
 * Le liste dei canali, i preferiti e le impostazioni NON si toccano: l'app non ricarica niente.
 * Il giorno dell'ultima pulizia sta in un file suo («autoclean»), separato dal resto: «svuota cache» non lo azzera.
 */
object AutoClean {
    const val DAY_MS = 24 * 3600_000L
    private const val PREFS = "autoclean"
    @Volatile private var running = false

    /** voce del pannello → giorni (0 = spenta); valori sconosciuti = spenta */
    fun days(v: String?): Int = when (v?.trim()) { "1" -> 1; "3" -> 3; "7" -> 7; "15" -> 15; "30" -> 30; else -> 0 }

    /** è ora? [last] = ultima pulizia (0 = mai: la prima volta si pulisce subito); un orologio tornato indietro non blocca */
    fun due(now: Long, last: Long, days: Int): Boolean = days > 0 && (last <= 0L || now < last || now - last >= days * DAY_MS)

    /** da chiamare a ogni battito del pannello (fuori dal filo dell'interfaccia) */
    fun tick(ctx: Context, value: String?, watching: Boolean) {
        val d = days(value)
        if (d == 0 || watching || running) return
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!due(now, p.getLong("at", 0L), d)) return
        running = true
        try {
            p.edit().putLong("at", now).apply() // segnata subito: se qualcosa va storto non si riprova a ogni battito
            try { Img.glide().clearDiskCache() } catch (_: Throwable) {}
            ui { try { Img.glide().clearMemory() } catch (_: Throwable) {} }
        } catch (_: Throwable) {
        } finally { running = false }
    }
}
