package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** memoria della prova https per origine (6 dicembre 2026, sera): 24 ore se valido, 6 ore se no, poi si riprova */
class HttpsMemoTest {
    private val ora = 1_800_000_000_000L
    private val ore = 60 * 60_000L

    @Test fun scadenze() {
        val ok = HttpsMemo.encode(true, ora)
        assertEquals(true, HttpsMemo.read(ok, ora))
        assertEquals(true, HttpsMemo.read(ok, ora + 24 * ore - 1))
        assertNull(HttpsMemo.read(ok, ora + 24 * ore)) // scaduto: si riprova
        val ko = HttpsMemo.encode(false, ora)
        assertEquals(false, HttpsMemo.read(ko, ora + 6 * ore - 1))
        assertNull(HttpsMemo.read(ko, ora + 6 * ore))
    }

    @Test fun valoriRottiNonValgono() {
        assertNull(HttpsMemo.read("", ora))
        assertNull(HttpsMemo.read("1", ora))
        assertNull(HttpsMemo.read("1:abc", ora))
        assertNull(HttpsMemo.read("2:${ora + ore}", ora))
        assertNull(HttpsMemo.read("10:${ora + ore}", ora))
    }

    @Test fun quadernoSceglieERicordaPerOrigine() {
        var adesso = ora
        val salvati = HashMap<String, String>()
        val book = HttpsMemo.Book({ salvati[it].orEmpty() }, { k, v -> salvati[k] = v }, { adesso })
        val lista = "http://linea.example:8080/player_api.php?username=u&password=p"
        val flusso = "http://linea.example:8080/live/u/p/1.ts"
        // mai provato: resta l'http del pannello
        assertNull(book.get(lista))
        assertEquals(flusso, book.pick(flusso, httpsOnly = false))
        // https valido per la lista: vale per tutto il server (stessa origine), anche per i flussi
        book.put(lista, true)
        assertEquals(true, book.get(flusso))
        assertEquals("https://linea.example/live/u/p/1.ts", book.pick(flusso, httpsOnly = false))
        assertEquals(setOf("https://linea.example"), salvati.keys) // la chiave è l'origine del gemello https
        // dopo 24 ore si riprova (get = null: Http.open rifà la prova), ma lettori e immagini restano in https finché una prova
        // nuova non dice «no»: niente utente e password in chiaro alla scadenza (revisione «sicurezza», punto 2)
        adesso += 24 * ore
        assertNull(book.get(flusso))
        assertEquals(true, book.last(flusso))
        assertEquals("https://linea.example/live/u/p/1.ts", book.pick(flusso, httpsOnly = false))
        // https non valido: 6 ore di http, poi si riprova
        book.put(flusso, false)
        assertEquals(flusso, book.pick(flusso, httpsOnly = false))
        adesso += 6 * ore - 1
        assertEquals(false, book.get(lista))
        adesso += 1
        assertNull(book.get(lista))
    }

    @Test fun laMemoriaRestaAppChiusa() {
        val salvati = HashMap<String, String>()
        HttpsMemo.Book({ salvati[it].orEmpty() }, { k, v -> salvati[k] = v }, { ora }).put("http://linea.example:8080/a", true)
        val dopo = HttpsMemo.Book({ salvati[it].orEmpty() }, { _, _ -> }, { ora + ore })
        assertEquals(true, dopo.get("http://linea.example:8080/b"))
    }

    @Test fun serverDiversiNonSiMescolano() {
        val book = HttpsMemo.Book(clock = { ora })
        book.put("http://linea.example:8080/a", true)
        assertNull(book.get("http://riserva.example:8080/a"))
        assertNull(book.get("http://linea.example:8443/a")) // altra porta, altro gemello (https://linea.example:8443)
        assertNull(book.get("http://203.0.113.10:8080/a"))
    }

    @Test fun indirizziGiaHttpsEDSoloHttpsNonScendono() {
        val book = HttpsMemo.Book(clock = { ora })
        book.put("http://linea.example:8080/a", false)
        // un indirizzo dato già in https resta https anche se la prova del gemello è andata male
        assertEquals("https://linea.example/a", book.pick("https://linea.example/a", httpsOnly = false))
        // «solo https»: nessuna scelta (fix l'ha già portato a https; un http rimasto lo rifiuta Http/lettore)
        book.put("http://linea.example:8080/a", true)
        assertEquals("http://linea.example:8080/a", book.pick("http://linea.example:8080/a", httpsOnly = true))
    }

    @Test fun cheCosaNonSiRicorda() {
        val salvati = HashMap<String, String>()
        val book = HttpsMemo.Book({ salvati[it].orEmpty() }, { k, v -> salvati[k] = v }, { ora })
        book.put("rtmp://linea.example/a", true) // non è http: niente gemello, niente da ricordare
        assertTrue(salvati.isEmpty())
        assertFalse(book.get("rtmp://linea.example/a") == true)
    }

    @Test fun ultimoEsitoAncheScaduto() {
        assertEquals(true, HttpsMemo.last(HttpsMemo.encode(true, ora)))
        assertEquals(false, HttpsMemo.last(HttpsMemo.encode(false, ora)))
        assertNull(HttpsMemo.last(""))
        assertNull(HttpsMemo.last("1:abc"))
        // scaduto «no»: non si sa (si rifà la prova, intanto l'http del pannello)
        val dopo = HttpsMemo.Book({ HttpsMemo.encode(false, ora) }, { _, _ -> }, { ora + 7 * ore })
        assertNull(dopo.line("http://linea.example:8080/a"))
        assertEquals("http://linea.example:8080/a", dopo.pick("http://linea.example:8080/a", httpsOnly = false))
    }

    @Test fun laProvaDellaRadiceNonCopreQuellaVera() {
        val book = HttpsMemo.Book(clock = { ora })
        val lista = "http://linea.example:8080/player_api.php?username=u&password=p"
        // la prova vera (Http.open) ha detto «no»: la radice (sito valido sulla 443) non la cambia
        book.put(lista, false)
        assertFalse(book.putIfUnknown("http://linea.example:8080/images/1.png", true))
        assertEquals(false, book.get(lista))
        // e nemmeno il contrario
        book.put(lista, true)
        assertFalse(book.putIfUnknown(lista, false))
        assertEquals(true, book.get(lista))
        // server mai provato: la radice scrive
        assertTrue(book.putIfUnknown("http://riserva.example:8080/a.png", true))
        assertEquals(true, book.get("http://riserva.example:8080/x"))
    }

    @Test fun provaDellaRadiceNonSiRipeteSubito() {
        var adesso = ora
        val book = HttpsMemo.Book(clock = { adesso })
        val logo = "http://morto.example:8080/images/1.png"
        assertTrue(book.rootDue(logo))
        book.rootTried(logo)
        assertFalse(book.rootDue("http://morto.example:8080/images/2.png")) // stesso server: una prova ogni 30 minuti
        assertTrue(book.rootDue("http://altro.example:8080/images/1.png"))
        adesso += HttpsMemo.ROOT_RETRY_MS
        assertTrue(book.rootDue(logo))
        assertFalse(book.rootDue("rtmp://morto.example/a"))
    }

    /** 3.5.2: prima prova https caduta per lettura scaduta: per 30 minuti le richieste vanno subito in http, senza nuova attesa */
    @Test fun primaProvaLentaNonSiRipeteSubito() {
        var adesso = ora
        val book = HttpsMemo.Book(clock = { adesso })
        val lista = "http://linea.example:8080/player_api.php?username=u&password=p"
        assertTrue(book.firstDue(lista))
        book.firstSlow(lista)
        assertFalse("stesso server, altra richiesta", book.firstDue("http://linea.example:8080/xmltv.php"))
        assertTrue("altro server", book.firstDue("http://altro.example:8080/xmltv.php"))
        assertNull("nessun «no» ricordato", book.get(lista))
        adesso += HttpsMemo.ROOT_RETRY_MS - 1
        assertFalse(book.firstDue(lista))
        adesso += 1
        assertTrue("dopo 30 minuti si riprova", book.firstDue(lista))
        book.firstSlow(lista)
        adesso -= 10 * 60_000L // orologio tornato indietro: si riprova
        assertTrue(book.firstDue(lista))
        assertFalse(book.firstDue("rtmp://linea.example/a"))
    }

    @Test fun flussoHttpsRottoSiProvaLHttpSenzaRicordare() {
        var adesso = ora
        val book = HttpsMemo.Book(clock = { adesso })
        val canale = "http://linea.example:8080/live/u/p/1.ts"
        val altro = "http://linea.example:8080/live/u/p/2.ts"
        book.put(canale, true)
        assertEquals("https://linea.example/live/u/p/1.ts", book.pick(canale, httpsOnly = false))
        // il flusso https non parte: per 90 s il server va in http, ma non si ricorda niente
        book.tryClear(canale)
        assertTrue(book.trying(canale))
        assertEquals(canale, book.pick(canale, httpsOnly = false))
        assertEquals(false, book.line(altro)) // anche i pezzi HLS dello stesso server
        assertEquals(true, book.get(canale))
        // un ALTRO canale che parte in http non conta (il primo poteva essere spento dal fornitore)
        assertFalse(book.clearWorked(altro))
        assertEquals(true, book.get(canale))
        // lo stesso flusso parte in http: ora sì, «https no» per 6 ore
        assertTrue(book.clearWorked(canale))
        assertEquals(false, book.get(canale))
        assertFalse(book.trying(canale))
        assertFalse(book.clearWorked(canale)) // una volta sola
    }

    @Test fun provaDellHttpScaduta() {
        var adesso = ora
        val book = HttpsMemo.Book(clock = { adesso })
        val canale = "http://linea.example:8080/live/u/p/1.ts"
        book.put(canale, true)
        book.tryClear(canale)
        adesso += HttpsMemo.TRY_MS
        // finita la prova (anche l'http non è partito: canale spento) si torna in https, e un avvio dopo non scrive «no»
        assertFalse(book.trying(canale))
        assertEquals("https://linea.example/live/u/p/1.ts", book.pick(canale, httpsOnly = false))
        assertFalse(book.clearWorked(canale))
        assertEquals(true, book.get(canale))
    }
}
