package com.kairos.xc

import android.app.Activity
import android.content.Intent

/**
 * «Area riservata» (4.1.13, 18 dicembre 2026): canali, film e serie per adulti stanno SOLO qui. Nel resto dell'app non esistono
 * (elenchi, «Tutti», ricerca, recenti, preferiti, numero del canale, Home, eventi): lo garantisce Db, che di serie li esclude.
 * - Si apre da Impostazioni con il PIN (0000 la prima volta, e va cambiato subito); dentro non si chiede più (4.1.27, il titolare, 29 dicembre 2026:
 *   «il pin sia inserito una sola volta per accedere all'area dedicata»; prima si rimetteva per ogni canale, film o episodio).
 * - Si richiude uscendo dall'area e quando l'app va in sfondo: la volta dopo il PIN si rimette.
 * - Non lascia tracce: niente ultimi visti, continua a guardare, già visto, posizione, preferiti, parole cercate. Al pannello
 *   arriva solo «Area riservata», mai il titolo.
 * - Il titolare la spegne dal pannello (voce «x.area» = off): spariscono la voce e tutti i contenuti. Mai nel profilo bambini.
 */
object Area {
    const val NAME = "Area riservata"
    const val EXTRA = "area"
    @Volatile var open = false
        private set

    fun on(): Boolean = Remote.areaOn && !K.kids
    fun close() { open = false }
    fun pinIsDefault(): Boolean = Store.pin.isEmpty()
    /** comando «Reimposta PIN» del pannello: torna 0000 e l'area si chiude; al prossimo ingresso si sceglie il PIN nuovo */
    fun reset() { Store.pin = ""; Store.areaFails = 0; Store.areaUntil = 0L; close() }

    fun ask(a: Activity, title: String = NAME, hint: String = "PIN di 4 cifre", onOk: () -> Unit) {
        val left = AreaRules.waitLeft(Store.areaUntil, System.currentTimeMillis())
        if (left > 0) { Ui.toast("Troppi PIN sbagliati: riprova tra " + ((left + 59_999) / 60_000) + " min"); return }
        Ui.input(a, title, hint, true, secret = true, max = AreaRules.PIN_LEN) { p ->
            if (AreaRules.check(p, Store.pin)) { Store.areaFails = 0; onOk() }
            else {
                val n = Store.areaFails + 1
                if (n >= AreaRules.MAX_FAILS) { Store.areaFails = 0; Store.areaUntil = System.currentTimeMillis() + AreaRules.WAIT_MS }
                else Store.areaFails = n
                Ui.toast("PIN errato")
            }
        }
    }

    /** si apre un titolo dell'area. Se nel frattempo l'area si è chiusa («Reimposta PIN» dal pannello) la schermata si chiude e si rientra da
     *  [enter], che chiede il PIN: chiederlo qui non serviva, perché ad area chiusa il titolo si richiudeva subito */
    fun play(a: Activity, onOk: () -> Unit) { if (!on()) return; if (open) onOk() else a.finish() }

    /** PIN nuovo, scritto due volte */
    fun choose(a: Activity, onDone: () -> Unit) {
        Ui.input(a, "Scegli il tuo PIN", "4 cifre", true, secret = true, max = AreaRules.PIN_LEN) { p1 ->
            AreaRules.pinError(p1)?.let { Ui.toast(it); choose(a, onDone); return@input }
            Ui.input(a, "Ripeti il PIN", "4 cifre", true, secret = true, max = AreaRules.PIN_LEN) { p2 ->
                if (p1 != p2) { Ui.toast("I due PIN non coincidono"); choose(a, onDone); return@input }
                Store.pin = p1
                Ui.toast("✓ PIN impostato")
                onDone()
            }
        }
    }

    /** ingresso dalle Impostazioni: con il PIN ancora a 0000 non si vede niente finché non se ne sceglie uno proprio */
    fun enter(a: Activity) {
        if (!on()) return
        val go = { if (!a.isFinishing && on()) { open = true; a.startActivity(Intent(a, AreaActivity::class.java).putExtra(EXTRA, true)) } }
        ask(a, NAME, if (pinIsDefault()) "PIN (la prima volta 0000)" else "PIN di 4 cifre") { if (pinIsDefault()) choose(a) { go() } else go() }
    }

    /* ---------------- categorie decise dal pannello ---------------- */
    @Volatile private var memoKey: String? = null
    @Volatile private var memoWords: List<String> = emptyList()
    fun words(): List<String> {
        val raw = Remote.areaCats
        if (raw != memoKey) { memoWords = AreaRules.words(raw); memoKey = raw }
        return memoWords
    }
    fun isCat(name: String): Boolean = AreaRules.isCat(name, words())

    /** regola o parole cambiate: si ricontrollano le liste già scaricate, senza riscaricarle (thread di lavoro) */
    private const val RULE = "2"
    fun sig(): String = RULE + "|" + words().joinToString(",")
    private val lock = Any()
    fun recheck(force: Boolean = false) {
        synchronized(lock) {
            val s = sig()
            val changed = s != Store.areaSig
            if (changed) {
                val db = Db.w
                db.beginTransactionNonExclusive()
                try { Db.reflag(db); db.setTransactionSuccessful() } finally { db.endTransaction() }
                Store.areaSig = s
            }
            if (changed || force) Store.forgetAdult(Db.adultKeys())
            if (changed) Sync.relist()
        }
    }
}
