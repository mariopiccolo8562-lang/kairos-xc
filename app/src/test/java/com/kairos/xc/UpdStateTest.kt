package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Test

/** 4.1.12: lo stato dell'aggiornamento per il pannello resta in un elenco chiuso e non porta mai il testo dell'errore */
class UpdStateTest {
    @Test fun statiEMotivi() {
        UpdState.clear()
        UpdState.set("dl", "4.1.13"); assertEquals("dl", UpdState.st)
        UpdState.set("dlerr", "4.1.13", "rete"); UpdState.set("dlerr", "4.1.13", "rete"); assertEquals(2, UpdState.fails)
        UpdState.set("dlerr", "4.1.14", "rete"); assertEquals(1, UpdState.fails) // versione nuova: il conto riparte
        UpdState.set("inventato", "4.1.14"); assertEquals("dlerr", UpdState.st)
        UpdState.set("dlerr", "4.1.14", "http://server.esempio:8080/x.apk"); assertEquals("", UpdState.why)
        UpdState.clear(); assertEquals("", UpdState.st)
    }
    @Test fun motivoDalMessaggio() {
        assertEquals("spazio", UpdState.whyOf(java.io.IOException("write failed: ENOSPC (No space left on device)")))
        assertEquals("firma", UpdState.whyOf(Exception("L'aggiornamento è firmato con una chiave diversa")))
        assertEquals("file", UpdState.whyOf(Exception("il link non porta a un file APK")))
        assertEquals("http", UpdState.whyOf(Exception("file non trovato (HTTP 404)")))
        assertEquals("rete", UpdState.whyOf(java.net.SocketTimeoutException("timeout")))
    }
    /** la schermata dice sempre a che punto è, e se si ferma dice perché e che cosa premere */
    @Test fun schermataDelloScaricamento() {
        assertEquals("Sto scaricando la versione nuova: 42%. Poi premi «Installa».", UpdState.screen(42))
        assertEquals("Versione nuova pronta: premi «Installa».", UpdState.screen(100))
        for (w in listOf("spazio", "rete", "http", "file", "firma", "")) {
            val t = UpdState.screen(-1, w)
            assertEquals(true, t.startsWith("Lo scaricamento si è fermato: ") && t.endsWith("poi premi «Aggiorna ora»."))
        }
        assertEquals(true, "spazio" in UpdState.screen(-1, "spazio"))
    }
}
