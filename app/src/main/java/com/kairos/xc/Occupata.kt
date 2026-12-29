package com.kairos.xc

/**
 * 4.1.29: la linea è già in uso da qualche altra parte, e a dirlo è il server dei canali: 429, 458 e 509 vogliono dire proprio quello («troppi
 * collegamenti»). Prima, con un profilo, l'app riapriva il canale senza fine con la rotellina, e il cliente non sapeva che bastava spegnere
 * l'altro dispositivo; senza profilo usciva «Canale non disponibile», come se il guasto fosse del canale.
 *
 * Il «no» dei primi secondi non conta: può essere il collegamento di prima, che certi fornitori contano fino a mezzo minuto. Se insiste per
 * [DOPO_MS] esce [TESTO], e l'app riprova da sola ogni [PAUSA_MS]; OK riprova subito. Appena il canale va la scritta sparisce.
 *
 * Che cosa NON è: 503 e gli altri 5xx (è il server che non ce la fa), la rete che cade, 401 e 403 (possono voler dire altro, hanno già la loro
 * scritta in [Vero]). Un 5xx o la rete che cade fanno ripartire il conto da capo; un 404 o un 403 no: è l'altro formato dello stesso canale
 * che non c'è, e della linea non dice niente.
 *
 * Come in [Attesa], da sola l'app insiste per [AUTO_MS] da quando è uscita la scritta: una TV dimenticata accesa, altrimenti, si prenderebbe la
 * linea appena chi guarda davvero cambia canale. Dopo resta la scritta, e basta OK.
 *
 * Logica pura (OccupataTest). Le regole dei profili ([Modo], [Vero], [Fermo], [HlsNo]) restano com'erano: questa si guarda prima.
 */
class Occupata {
    private var da = 0L
    private var ultima = 0L
    private var n = 0
    private var fuori = 0L
    private var vietato = false

    /** la scritta è a video, e l'app sta riprovando piano */
    var scritta = false
        private set

    /** il server ha risposto [http] (0 = nessuna risposta: rete, flusso chiuso). Vero = è ora della scritta, o resta quella che c'è */
    fun risposta(http: Int, now: Long): Boolean {
        if (http !in DICE) {
            if (http == 0 || http >= 500) { da = 0L; n = 0 }
            vietato = http == 401 || http == 403
            return false
        }
        vietato = false
        if (da == 0L || now - ultima > BUCO_MS) { da = now; n = 0 }
        n++; ultima = now
        return scritta || (n >= MIN && now - da >= DOPO_MS)
    }

    /** l'app si sta arrendendo per conto suo: è per la linea occupata? Il server l'ha appena detto, e non una volta sola; se dopo ha detto
     *  «vietato» (401, 403) è un'altra cosa */
    fun colpa(now: Long): Boolean = da > 0L && !vietato && n >= MIN && now - ultima in 0..FRESCA_MS

    /** la scritta esce adesso; vero la prima volta (una riga sola al pannello) */
    fun mostra(now: Long): Boolean {
        if (scritta) return false
        scritta = true; fuori = now
        return true
    }

    /** fra quanto si riprova da soli; [MAI] = solo con OK */
    fun pausa(now: Long): Long = if (now - fuori in 0 until AUTO_MS) PAUSA_MS else MAI

    /** il canale va, il cliente ha scelto altro o ha premuto OK, o adesso il guaio è un altro: si riparte da capo. Vero = c'era la scritta */
    fun basta(): Boolean {
        val c = scritta
        scritta = false; da = 0L; ultima = 0L; n = 0
        return c
    }

    companion object {
        /** le risposte che dicono «linea già in uso»: le stesse di [Modo.slotMax] e [Fermo.busyMs] */
        val DICE = setOf(429, 458, 509)
        const val DOPO_MS = 40_000L
        const val MIN = 3
        /** oltre questo silenzio fra due «occupato» il conto riparte (le pause dei profili arrivano a 30 secondi) */
        const val BUCO_MS = 60_000L
        const val FRESCA_MS = 10_000L
        const val PAUSA_MS = 15_000L
        const val AUTO_MS = 10 * 60_000L
        const val MAI = -1L
        const val TESTO = "Collegamento rifiutato. La linea può essere già in uso su un altro dispositivo: esci da lì e riprova."
    }
}
