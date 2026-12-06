package com.kairos.xc

/**
 * «Aggiornamenti app» decisi dal pannello (6 dicembre 2026, decisione del titolare: da oggi è LUI a decidere, dispositivo per
 * dispositivo o di massa, chi riceve un aggiornamento). Logica pura, senza Android: la provano i test JVM ([UpdGateTest]).
 *
 * Il valore arriva nello stato di register (`updMode`) e in ogni battito (`um`), vedi CONTRATTO-UPD.md; si salva in [Store.updMode]
 * così vale anche offline e all'apertura successiva.
 * - [AUTO] (di serie, e pannello vecchio che non manda il campo): come oggi. Controllo all'apertura e ogni ora, scaricamento in
 *   sottofondo, proposta, «Invia aggiornamento» e comando «update» dal pannello.
 * - [BLOCK]: resta sulla versione che ha. Niente controllo (nemmeno manuale dalle Impostazioni: «Aggiornamenti gestiti dal
 *   fornitore»), niente scaricamento, niente proposta; «Invia aggiornamento» e «update» si rifiutano con [BLOCKED_INFO]; una versione
 *   nuova già trovata si dimentica.
 * - [ASK]: si aggiorna SOLO quando arriva il via del titolare («Invia aggiornamento» = `upd` nel battito, o comando «update»). Nessun
 *   controllo da soli né dalle Impostazioni; dopo il via la versione trovata si scarica e si propone come sempre.
 */
object UpdGate {
    const val AUTO = "auto"
    const val BLOCK = "block"
    const val ASK = "ask"

    /** testo per il cliente quando non può controllare da solo (Impostazioni → «Aggiornamenti dell'app») */
    const val MANAGED = "Aggiornamenti gestiti dal fornitore"
    /** esito per il pannello di «Invia aggiornamento» / «update» rifiutati con [BLOCK] */
    const val BLOCKED_INFO = "aggiornamenti bloccati dal pannello per questo dispositivo"

    /** valore pulito: solo i tre conosciuti, tutto il resto (vuoto, null, sconosciuto) = [AUTO] */
    fun norm(v: String?): String = when (v?.trim()?.lowercase()) { BLOCK -> BLOCK; ASK -> ASK; else -> AUTO }

    /** dopo register: il campo manca (pannello vecchio) = [AUTO], come oggi */
    fun fromRegister(v: String?): String = norm(v)

    /** dopo un battito: campo assente o vuoto = resta [current] (il pannello nuovo lo manda sempre, quello vecchio mai) */
    fun fromBeat(v: String?, current: String): String = if (v.isNullOrBlank()) norm(current) else norm(v)

    /** controllo da soli (apertura dell'app, ogni ora, ritorno in primo piano)? Solo con [AUTO] */
    fun autoCheck(mode: String): Boolean = norm(mode) == AUTO

    /** controllo chiesto dal cliente dalle Impostazioni? Solo con [AUTO]; altrimenti si mostra [MANAGED] */
    fun manualCheck(mode: String): Boolean = norm(mode) == AUTO

    /** «Invia aggiornamento» / comando «update» dal pannello: con [AUTO] e [ASK] sì (è il via), con [BLOCK] no */
    fun panelCheck(mode: String): Boolean = norm(mode) != BLOCK

    /** una versione nuova già trovata (anche salvata su disco) si può tenere, proporre e installare? Con [BLOCK] no: si dimentica */
    fun canOffer(mode: String): Boolean = norm(mode) != BLOCK

    /**
     * Cambio di valore: true se la versione nuova in attesa va dimenticata (si passa a [BLOCK]). Da [BLOCK] ad altro non si fa
     * niente di speciale: il prossimo controllo consentito la ritrova.
     */
    fun dropPending(oldMode: String, newMode: String): Boolean = norm(newMode) == BLOCK && norm(oldMode) != BLOCK

    /** riga delle Impostazioni: cosa si legge sotto «Aggiornamenti dell'app» quando non c'è una versione nuova da installare */
    fun settingsHint(mode: String, installed: String): String =
        "Versione installata " + installed + (if (manualCheck(mode)) "" else " · " + MANAGED)
}
