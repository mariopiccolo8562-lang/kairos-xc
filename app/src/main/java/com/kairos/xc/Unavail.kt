package com.kairos.xc

/**
 * 4.0.6 «Canale non disponibile» (17 dicembre 2026). Il titolare: «non devono nemmeno riavviare la chiavetta, deve vedere canale non
 * disponibile e loro ne aprono un altro», «io non voglio che diventi schermo nero bloccato».
 * - Il canale che ha fatto piantare l'app su QUESTA TV (il [Watchdog] l'ha chiusa e fatta ripartire, vedi [Rescue]) resta ricordato
 *   per [KEEP_MS]: se il cliente lo riapre non si carica, compare subito [MSG] (niente nero, niente blocco di nuovo).
 * - Dopo la ripartenza, alla prima schermata, il cliente legge che quel canale non è disponibile e ne sceglie un altro: per lui è un
 *   problema del canale, non dell'app.
 * Solo la diretta. Logica pura in [bad], [pending] e [twice] (UnavailTest); il resto legge e scrive le preferenze.
 *
 * 4.1.24: la prima volta che l'app si pianta su un canale il canale non si incolpa. Può essere stato un momento pesante della chiavetta,
 * e per mezz'ora il cliente non poteva più aprire il canale della partita. Si ricorda soltanto; resta «non disponibile» per [KEEP_MS]
 * solo se succede di nuovo sullo stesso canale entro [TWICE_MS].
 */
object Unavail {
    const val KEEP_MS = 30 * 60_000L
    /** due volte sullo stesso canale in così poco tempo: è il canale */
    const val TWICE_MS = 60 * 60_000L
    /** riga dopo una ripartenza senza colpa: non chiede OK */
    const val RESTARTED = "L'app si è riavviata da sola. Puoi riaprire il canale."
    /** il messaggio dopo la ripartenza vale se la ripartenza è recente (altrimenti il cliente ha già fatto altro) */
    const val SHOW_MS = 3 * 60_000L
    const val MSG = "Canale non disponibile in questo momento.\nProva un altro canale."

    /** l'app non si è fermata: sta ancora riprovando */
    const val RETRYING = "Riprovo da solo"
    /** 4.1.25: questo messaggio del lettore dice che il canale non va? Solo in diretta: allora al posto del riquadro di testo c'è la
     *  schermata [UnavailView]. Gli altri messaggi (VPN, blocco del pannello, internet di casa assente, film) restano come sono.
     *  4.1.27: la schermata rossa solo quando l'app si è fermata davvero. Finché scrive «Riprovo da solo» ([RETRYING]) resta il riquadro di
     *  testo della 4.1.24: tra poco il canale può ripartire, e «CANALE NON DISPONIBILE» a tutto schermo lo farebbe cambiare */
    fun screen(live: Boolean, text: String): Boolean =
        live && !text.contains(RETRYING, ignoreCase = true) && (text.startsWith("Canale non disponibile") || text.startsWith("Il canale non risponde")) // «Canale non più disponibile» no: lì il canale di prima continua ad andare sotto (revisione)

    /** il consiglio da scrivere in piccolo sotto la scritta rossa: il messaggio senza la prima riga, che la schermata dice già */
    fun hint(text: String): List<String> {
        val l = text.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        val rest = if (l.size > 1) l.drop(1) else l.firstOrNull()?.substringAfter(": ", "")?.takeIf { it.isNotEmpty() }?.let { listOf(it.replaceFirstChar { c -> c.uppercase() }) } ?: emptyList()
        return rest.take(3)
    }

    /** canale in visione adesso (chiave della lista e nome): lo legge il [Watchdog] dal suo filo */
    @Volatile var nowKey = ""
    @Volatile var nowName = ""

    fun playing(key: String, name: String) { nowKey = key; nowName = name }

    fun bad(storedKey: String, storedAt: Long, key: String, now: Long): Boolean =
        key.isNotEmpty() && key == storedKey && storedAt > 0 && now - storedAt in 0 until KEEP_MS

    fun pending(show: Boolean, storedAt: Long, now: Long): Boolean = show && storedAt > 0 && now - storedAt in 0 until SHOW_MS

    fun isBad(key: String, now: Long = System.currentTimeMillis()): Boolean = bad(Store.unavKey, Store.unavAt, key, now)

    /** l'app si era già piantata su [key] ([hitKey], [hitAt]) da meno di [TWICE_MS]? */
    fun twice(hitKey: String, hitAt: Long, key: String, now: Long): Boolean =
        key.isNotEmpty() && key == hitKey && hitAt > 0 && now - hitAt in 0 until TWICE_MS

    /** l'app si è piantata su questo canale: si ricorda (scritto subito: un attimo dopo l'app si chiude). Solo alla seconda volta
     *  sullo stesso canale resta «non disponibile» */
    fun markNow(now: Long = System.currentTimeMillis()) {
        if (nowKey.isEmpty()) return
        val again = twice(Store.unavHitKey, Store.unavHitAt, nowKey, now)
        Store.unavHit(nowKey, now, soft = !again)
        if (again) Store.unavSet(nowKey, nowName, now)
    }

    /** dopo una ripartenza senza colpa del canale: una riga sola, una volta sola */
    fun takeRestart(now: Long = System.currentTimeMillis()): Boolean {
        if (!pending(Store.unavSoft, Store.unavHitAt, now)) return false
        Store.unavSoftShown()
        return true
    }

    /** nome del canale da annunciare dopo la ripartenza (una volta sola), oppure null */
    fun takeMessage(now: Long = System.currentTimeMillis()): String? {
        if (!pending(Store.unavShow, Store.unavAt, now)) return null
        Store.unavShown()
        return Store.unavName.ifEmpty { "scelto" }
    }
}
