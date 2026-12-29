package com.kairos.xc

/**
 * 4.1.29: l'attesa del posto libero sullo schermo (regola in [Attesa]), uguale per lettore normale, VLC e riquadro dell'anteprima. Tutto sul
 * thread principale; la domanda al pannello la fa [Limite.ancora] sul suo. [show] scrive la scritta, [alive] = la schermata c'è ancora.
 */
class Posto(private val alive: () -> Boolean, private val show: (String) -> Unit) {
    private val regola = Attesa()
    private var key = ""; private var state = ""; private var title = ""
    private var no = ""
    private var via: () -> Unit = {}
    private val r = Runnable { chiedi(false) }
    private fun mono(): Long = android.os.SystemClock.elapsedRealtime()

    val aspetta: Boolean get() = regola.on

    /** il pannello ha detto no con la scritta [text]: resta a video, e [via] parte quando il posto è libero */
    fun aspetta(key: String, state: String, title: String, text: String, via: () -> Unit) {
        this.key = key; this.state = state; this.title = title; no = text; this.via = via
        regola.comincia(mono())
        scrivi()
    }

    /** OK del cliente: si richiede adesso */
    fun ok() { if (!regola.on) return; regola.tasto(mono()); show("Controllo se il posto si è liberato…"); chiedi(true) }

    fun basta() { App.main.removeCallbacks(r); regola.basta() }

    private fun scrivi() {
        App.main.removeCallbacks(r)
        val ms = regola.pausa(mono())
        show(Attesa.testo(no, ms != Attesa.MAI))
        if (ms != Attesa.MAI) App.main.postDelayed(r, ms)
    }

    private fun chiedi(mano: Boolean) {
        if (!alive()) { basta(); return }
        App.main.removeCallbacks(r)
        val t = regola.chiede()
        if (t == 0) return // una domanda è già in viaggio: la sua risposta rimette a posto la scritta
        Limite.ancora(key, state, title) { risposto, text ->
            when (regola.esito(t, risposto, text != null, mano)) {
                Attesa.VIA -> if (alive()) via() else Limite.forget()
                Attesa.ANCORA -> { if (text != null) no = text; if (alive()) scrivi() else basta() }
                else -> if (text == null) Limite.forget() // il sì è arrivato a cliente già andato via: non vale per la prossima volta
            }
        }
    }
}
