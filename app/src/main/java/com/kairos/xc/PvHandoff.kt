package com.kairos.xc

/**
 * 4.1.6 (17 dicembre 2026, il titolare: Monny, «in anteprima va, quando passo a schermo intero nero»; con l'anteprima spenta va).
 * Dalla 3.6.14 l'anteprima restava accesa mentre partiva lo schermo intero: due video insieme. Alcune Fire TV non lo reggono e lo
 * schermo intero resta nero senza errori. Sulle Fire TV (Amazon, modelli AFT…) l'anteprima si chiude prima, come prima del 16/12.
 * Logica pura (PvHandoffTest)
 */
object PvHandoff {
    fun twoVideosOk(manufacturer: String?, model: String?): Boolean {
        val m = (manufacturer ?: "").lowercase()
        val md = (model ?: "").uppercase()
        return !(m.contains("amazon") || md.startsWith("AFT"))
    }
}
