package com.kairos.xc

/**
 * 4.0.6 «Canale non disponibile» (17 dicembre 2026). Il titolare: «non devono nemmeno riavviare la chiavetta, deve vedere canale non
 * disponibile e loro ne aprono un altro», «io non voglio che diventi schermo nero bloccato».
 * - Il canale che ha fatto piantare l'app su QUESTA TV (il [Watchdog] l'ha chiusa e fatta ripartire, vedi [Rescue]) resta ricordato
 *   per [KEEP_MS]: se il cliente lo riapre non si carica, compare subito [MSG] (niente nero, niente blocco di nuovo).
 * - Dopo la ripartenza, alla prima schermata, il cliente legge che quel canale non è disponibile e ne sceglie un altro: per lui è un
 *   problema del canale, non dell'app.
 * Solo la diretta. Logica pura in [bad] e [pending] (UnavailTest); il resto legge e scrive le preferenze.
 */
object Unavail {
    const val KEEP_MS = 30 * 60_000L
    /** il messaggio dopo la ripartenza vale se la ripartenza è recente (altrimenti il cliente ha già fatto altro) */
    const val SHOW_MS = 3 * 60_000L
    const val MSG = "Canale non disponibile in questo momento.\nProva un altro canale."

    /** canale in visione adesso (chiave della lista e nome): lo legge il [Watchdog] dal suo filo */
    @Volatile var nowKey = ""
    @Volatile var nowName = ""

    fun playing(key: String, name: String) { nowKey = key; nowName = name }

    fun bad(storedKey: String, storedAt: Long, key: String, now: Long): Boolean =
        key.isNotEmpty() && key == storedKey && storedAt > 0 && now - storedAt in 0 until KEEP_MS

    fun pending(show: Boolean, storedAt: Long, now: Long): Boolean = show && storedAt > 0 && now - storedAt in 0 until SHOW_MS

    fun isBad(key: String, now: Long = System.currentTimeMillis()): Boolean = bad(Store.unavKey, Store.unavAt, key, now)

    /** l'app si è piantata su questo canale: si ricorda (scritto subito: un attimo dopo l'app si chiude) */
    fun markNow(now: Long = System.currentTimeMillis()) { if (nowKey.isNotEmpty()) Store.unavSet(nowKey, nowName, now) }

    /** nome del canale da annunciare dopo la ripartenza (una volta sola), oppure null */
    fun takeMessage(now: Long = System.currentTimeMillis()): String? {
        if (!pending(Store.unavShow, Store.unavAt, now)) return null
        Store.unavShown()
        return Store.unavName.ifEmpty { "scelto" }
    }
}
