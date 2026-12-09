package com.kairos.xc

/**
 * 3.6.0 (9 dicembre 2026, il titolare: «nella XC le voci che gestisce il fornitore rendile invisibili, e lascia visibili quelle
 * che dal pannello metto "decide il cliente"»). Regole pure, senza Android, per le voci del lettore nelle Impostazioni.
 */
object PlayerChoice {
    /**
     * Il valore che vale per una voce: quello imposto dal pannello; altrimenti la scelta del cliente (se il pannello la ammette);
     * altrimenti il valore di serie mandato dal pannello (voci in «_def»: il cliente lo può cambiare); altrimenti quello dell'app.
     */
    fun eff(values: List<String>, imposed: String?, allowed: List<String>?, stored: String?, panelDef: String?, appDef: String): String {
        imposed?.takeIf { it in values }?.let { return it }
        val ok = allowed?.filter { it in values }?.takeIf { it.isNotEmpty() } ?: values
        stored?.takeIf { it in ok }?.let { return it }
        panelDef?.takeIf { it in ok }?.let { return it }
        return appDef.takeIf { it in ok } ?: ok.first()
    }

    /** la voce si vede solo se il cliente può davvero sceglierla: niente valore imposto, e almeno due possibilità */
    fun visible(imposed: String?, allowed: List<String>?): Boolean = imposed == null && (allowed == null || allowed.size > 1)
}
