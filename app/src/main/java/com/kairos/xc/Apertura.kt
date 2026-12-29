package com.kairos.xc

/**
 * 4.1.29: a chi tocca aprire il video in VLC. Fra «apri questo canale» e l'apertura vera passano la lettura dell'archivio, l'attesa della VPN,
 * le pause fra un tentativo e l'altro e la coda del lettore. Se in mezzo il cliente premeva Home, l'apertura arrivava lo stesso: il canale
 * partiva di nascosto e il collegamento col fornitore restava occupato. Adesso ogni apertura prende un numero ([apre]) e subito prima di
 * collegarsi controlla se vale ancora ([vale]); uscendo ([ferma]) i numeri dati prima non valgono più. Al ritorno [riparte] dice se c'è
 * qualcosa da riaprire: prima restava lo schermo nero. Logica pura (AperturaTest).
 */
class Apertura {
    private var n = 0
    /** la schermata è ferma (Home, standby, un'altra schermata sopra): non si apre niente */
    @get:Synchronized var fermo = false
        private set

    /** si comincia ad aprire: il numero da mostrare a [vale]. Le aperture di prima non valgono più */
    @Synchronized fun apre(): Int = ++n

    /** il numero in uso, per chi continua un'apertura già cominciata */
    @Synchronized fun ora(): Int = n

    @Synchronized fun vale(t: Int): Boolean = !fermo && t == n

    /** la schermata si ferma */
    @Synchronized fun ferma() { n++; fermo = true }

    /** la schermata è di nuovo davanti: vero se si era fermata (il contenuto va riaperto), falso alla prima apertura */
    @Synchronized fun riparte(): Boolean { val era = fermo; fermo = false; return era }
}

/**
 * 4.1.29: VLC senza internet in casa, trovato con la TV simulata. Il canale non ha colpa, ma VLC consumava i suoi tentativi; se la rete tornava
 * durante la pausa di 30 secondi, i secondi per partire intanto scadevano: usciva «Canale non disponibile», la riprova si fermava e al pannello
 * arrivava un errore del canale. Adesso fa come il lettore normale: lo dice, non conta niente, guarda ogni [OGNI_MS] se la rete è tornata e
 * riapre da solo. Logica pura (AperturaTest); [net] è quello che dice [Net.type].
 */
class SenzaRete {
    var aspetta = false
        private set

    /** il lettore si è fermato: è perché manca la rete? */
    fun guasto(net: String): Boolean { aspetta = net == NIENTE; return aspetta }

    /** è ora di riprovare: vero = la rete manca ancora, si guarda di nuovo fra poco */
    fun ancora(net: String): Boolean { if (aspetta && net == NIENTE) return true; aspetta = false; return false }

    companion object {
        private const val NIENTE = "none"
        const val OGNI_MS = 3_000L
        const val TESTO = "Connessione assente.\nLa visione riprende da sola appena torna la rete."
    }
}
