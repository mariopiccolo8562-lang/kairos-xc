package com.kairos.xc

/**
 * Scala dei rimedi del lettore (6 dicembre 2026): solo le regole, senza Android, provate in FixLadderTest.
 *
 * Prima la scala stava dentro PlayerActivity.recover e sotto un blocco dell'operatore il passo «server» (dominio o IP di
 * riserva) arrivava tardi: 2º posto dopo una ricarica (8 s di timeout + 1,2 s + altri 8 s), 5º posto in modalità semplice
 * (oltre un minuto di schermo nero), e mai con il Wi-Fi debole (RSSI fra -120 e -76, dove stanno molte TV di casa).
 *
 * Ora si distingue l'ERRORE DI RETE PURA (la connessione non si apre, cade o resta muta: codici ExoPlayer 2000/2001/2002/2007,
 * nome non risolto) e l'AVVIO LENTO (il canale non parte) dalla risposta del server (HTTP 403/404/5xx) e dal decoder (4xxx):
 *  - errore di rete ⇒ «server» al primo o al secondo posto, anche in modalità semplice;
 *  - con quegli errori il Wi-Fi debole non ferma il cambio server (è la rete che non arriva al server, non la banda);
 *  - 3.5.2 (8 dicembre 2026): l'AVVIO LENTO torna come nella 3.4.59: prima l'altro formato e poi il server (in modalità semplice
 *    il server in fondo), con il veto del Wi-Fi debole; un canale lento non segna giù il server principale (Portals.next).
 *  - VLC non è un rimedio per un errore di rete pura: un altro lettore non aggira un blocco dell'operatore.
 * Obiettivo: sotto blocco, cambio server entro 10-12 s dal primo errore di rete (timeout di connessione 8 s).
 */
object FixLadder {
    /** errori di ExoPlayer che sono rete pura: 2000 I/O generico (connessione caduta), 2001 connessione non riuscita,
     *  2002 timeout, 2007 traffico in chiaro vietato. Non 2003-2006 (il server ha risposto), non 4xxx (decoder) */
    fun netCode(code: Int): Boolean = code == 2000 || code == 2001 || code == 2002 || code == 2007

    /** la connessione non si è proprio aperta (rifiutata, timeout, chiaro vietato): tipico di un blocco, server di riserva subito */
    fun connectCode(code: Int): Boolean = code == 2001 || code == 2002 || code == 2007

    /** l'errore di rete nel nome dell'errore del lettore (per i rimedi chiamati senza codice) */
    fun netName(err: String): Boolean {
        val e = err.lowercase()
        return e.startsWith("io_network_") || e.startsWith("io_unspecified") || e.startsWith("io_cleartext") || e.startsWith("dns")
    }

    const val SLOW_START = "avvio lento"

    /**
     * I passi da provare, in ordine. [problem] = stall / freeze / error; [err] = descrizione; [longStall] = blocco lungo (non una
     * serie di blocchi brevi); [device] = classe del dispositivo (Line.device); [netErr] = errore di rete pura (vedi [netCode]);
     * [connect] = la connessione non si è aperta (vedi [connectCode]); [started] = il video era andato almeno 10 s prima dell'errore.
     * In diretta, salvo per i blocchi brevi, l'ultimo passo è «other» (un'altra versione dello stesso canale, VariantPick).
     */
    fun ladder(live: Boolean, simple: Boolean, problem: String, err: String, longStall: Boolean, device: String,
               netErr: Boolean, connect: Boolean, started: Boolean, refused: Boolean = false, decoder: Boolean = false): List<String> {
        val slow = problem == "stall" && longStall && err == SLOW_START
        val base = if (live && simple && problem != "freeze") when (problem) {
            // modalità semplice: prima lo stesso indirizzo, con la connessione di prima chiusa (linee con 1 sola connessione), poi il resto.
            // Ma se il canale non parte o la rete non arriva al server, il server di riserva viene prima
            "stall" -> when {
                !longStall -> emptyList()
                // 3.5.2: anche l'avvio lento come nella 3.4.59 (il server di riserva in fondo, non al primo posto)
                else -> listOf("same", "same", "alt", "lighter", "server")
            }
            else -> when {
                netErr && connect -> listOf("server", "same", "alt", "soft", "lighter")
                netErr -> listOf("same", "server", "alt", "soft", "lighter")
                else -> listOf("same", "same", "same", "alt", "server", "soft", "lighter")
            }
        } else if (live) when (problem) {
            // video nero con l'audio (23 novembre 2026, il titolare: «con video nero… il secondo DNS entra?»): dopo il riavvio il DNS di riserva
            // 3.5.4 (9 dicembre 2026, il titolare: «mettere in automatico che passa a VLC»): immagine ferma, nera o a scatti con
            // l'audio che va = è il decoder di ExoPlayer. Dopo la ricarica si passa SUBITO a VLC (passo «vlc»), che legge i flussi
            // imperfetti meglio; prima VLC arrivava solo in fondo, dopo 4-5 rimedi da ~10 s l'uno. Se VLC non si può usare
            // (lettore scelto dal pannello, appena fallito su quel canale) il passo si salta e restano i rimedi di prima
            "freeze" -> when {
                err == "video nero" -> listOf("reload", "vlc", "server", "soft", "alt", "lighter")
                device == "D" || err == "immagine a scatti" -> listOf("reload", "lighter", "vlc", "alt", "soft")
                else -> listOf("reload", "vlc", "soft", "alt", "lighter")
            }
            "stall" -> when {
                // 3.5.2: canale che non parte, come nella 3.4.59: prima l'altro formato, poi il server di riserva (secondo posto).
                // Nella 3.5.0/3.5.1 il server era al primo posto: un solo canale lento spostava tutto su un altro server
                slow -> listOf("alt", "server", "reload", "lighter")
                longStall -> listOf("alt", "lighter", "reload", "server")
                else -> listOf("lighter", "alt", "cushion")
            }
            else -> when {
                // la connessione non si apre, o cade prima che il video sia mai partito: server di riserva per primo
                netErr && (connect || !started) -> listOf("server", "reload", "alt", "soft", "lighter")
                else -> listOf("reload", "server", "alt", "soft", "lighter")
            }
        } else when (problem) {
            "stall" -> if (longStall) FilmFix.stallSteps() else listOf("cushion", "cushion")
            else -> FilmFix.errorSteps(refused, decoder, netErr && connect) // 4.1.38: con «altra copia», e l'ordine che può dire il pannello
        }
        return if (live && !(problem == "stall" && !longStall)) base + "other" else base
    }

    /**
     * Il passo «server» si può fare? Serve una playlist in modo auto/rot con almeno 2 server, niente errori del decoder e una
     * rete presente. Il Wi-Fi debole (RSSI -120..-76) lo ferma SOLO quando il problema è di banda: con un errore di rete pura
     * ([netErr]) si cambia server lo stesso. 3.5.2: l'avvio lento NON è un errore di rete (veto del Wi-Fi debole, come nella 3.4.59).
     */
    fun serverAllowed(mode: String, cands: Int, decoderProblem: Boolean, netType: String, rssi: Int, netErr: Boolean): Boolean {
        if (mode != "auto" && mode != "rot") return false
        if (cands < 2 || decoderProblem || netType == "none") return false
        if (!netErr && netType == "wifi" && rssi in -120..-76) return false
        return true
    }

    /**
     * 3.5.2: il passo «server» segna giù per 30 minuti il server lasciato, e salva il nuovo come scelta della playlist, SOLO per
     * un errore vero. Per un avvio lento (UN canale che non parte) né l'uno né l'altro: il cambio vale solo per quel canale e gli
     * altri canali restano sul server principale (nella 3.5.1 un solo canale spostava tutto, vedi Portals.next).
     */
    fun serverMarksBad(err: String): Boolean = err != SLOW_START

    /**
     * VLC come ultimo rimedio, SEMPRE, come nella 3.4.59 (6 dicembre 2026, sera). Prima della correzione VLC non si provava per gli
     * errori «di rete» (2000-2002, 2007): così i canali FHD, che sul dispositivo spesso solo VLC apre (o che ExoPlayer vede come
     * apertura fallita / tempo scaduto), restavano neri. Il titolare: «i canali fhd non li apre». [netErr] resta per compatibilità.
     */
    @Suppress("UNUSED_PARAMETER")
    fun vlcAllowed(netErr: Boolean): Boolean = true
}
