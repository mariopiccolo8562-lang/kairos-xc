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
        // dopo 24 ore si riprova
        adesso += 24 * ore
        assertNull(book.get(flusso))
        assertEquals(flusso, book.pick(flusso, httpsOnly = false))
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
}
