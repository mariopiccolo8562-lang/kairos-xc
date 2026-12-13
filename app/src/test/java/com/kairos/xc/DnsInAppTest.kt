package com.kairos.xc

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.UnknownHostException
import kotlin.concurrent.thread

/** 3.5.3: DNS cifrato dentro l'app (DnsInApp.kt). Nomi finti (*.esempio), server finti su 127.0.0.1 */
class DnsInAppTest {
    @After fun reset() {
        DohResolver.ask = { Doh.ask(it) }
        DohResolver.system = { InetAddress.getAllByName(it).toList() }
        DohResolver.clock = { System.currentTimeMillis() }
        DohResolver.clear()
    }

    /** risposta DNS finta: stessa domanda + [ips] come record A (con un CNAME davanti se [cname]) */
    private fun answer(q: ByteArray, ips: List<ByteArray>, rcode: Int = 0, ttl: Int = 300, cname: Boolean = false): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(q, 0, 2); o.write(0x81); o.write(0x80 or rcode)
        val an = ips.size + if (cname) 1 else 0
        o.write(0); o.write(1); o.write(an shr 8); o.write(an and 0xFF); repeat(4) { o.write(0) }
        o.write(q, 12, q.size - 12)
        fun rr(type: Int, data: ByteArray) {
            o.write(0xC0); o.write(12); o.write(0); o.write(type); o.write(0); o.write(1)
            o.write(ttl ushr 24); o.write(ttl ushr 16 and 0xFF); o.write(ttl ushr 8 and 0xFF); o.write(ttl and 0xFF)
            o.write(data.size shr 8); o.write(data.size and 0xFF); o.write(data)
        }
        if (cname) rr(5, byteArrayOf(3, 'c'.code.toByte(), 'd'.code.toByte(), 'n'.code.toByte(), 0xC0.toByte(), 12))
        ips.forEach { rr(1, it) }
        return o.toByteArray()
    }

    @Test fun domandaERisposta() {
        val q = DnsAnswer.queryA("server.esempio", 0x1234)
        assertEquals(0x12, q[0].toInt()); assertEquals(0x34, q[1].toInt())
        val a = DnsAnswer.parseA(answer(q, listOf(byteArrayOf(10, 0, 0, 7)), ttl = 120, cname = true))!!
        assertEquals(0, a.rcode); assertEquals(1, a.addrs.size); assertEquals(7, a.addrs[0][3].toInt()); assertEquals(120L, a.ttl)
        assertEquals("illeggibile", null, DnsAnswer.parseA(byteArrayOf(1, 2, 3)))
    }

    @Test fun indirizzoCifratoConMemoria() {
        var asked = 0
        DohResolver.ask = { q -> asked++; answer(q, listOf(byteArrayOf(10, 1, 2, 3))) }
        DohResolver.system = { fail("il DNS dell'operatore non va chiesto"); emptyList() }
        assertEquals("10.1.2.3", DohResolver.lookup("Server.Esempio").first().hostAddress)
        DohResolver.lookup("server.esempio")
        assertEquals("seconda volta dalla memoria", 1, asked)
    }

    @Test fun nomeCheNonEsisteDavvero() {
        DohResolver.ask = { q -> answer(q, emptyList(), rcode = 3) }
        DohResolver.system = { fail("con una risposta cifrata «non esiste» non si chiede all'operatore"); emptyList() }
        try { DohResolver.lookup("nessuno.esempio"); fail() } catch (_: UnknownHostException) {}
    }

    @Test fun senzaDnsCifratoComePrima() {
        DohResolver.ask = { null }
        DohResolver.system = { listOf(InetAddress.getByAddress(it, byteArrayOf(10, 9, 9, 9))) }
        assertEquals("10.9.9.9", DohResolver.lookup("server.esempio").first().hostAddress)
    }

    /** 3.6.5 (13 dicembre 2026): i servizi cifrati non rispondono → si ricorda 5 minuti; la risposta del DNS normale si tiene 60 s */
    @Test fun dnsCifratoMutoRicordatoPerCinqueMinuti() {
        var now = 1_000_000L
        var asked = 0
        var sys = 0
        DohResolver.clock = { now }
        DohResolver.ask = { asked++; null }
        DohResolver.system = { sys++; listOf(InetAddress.getByAddress(it, byteArrayOf(10, 9, 9, 9))) }
        assertEquals("10.9.9.9", DohResolver.lookup("server.esempio").first().hostAddress)
        assertEquals(1, asked); assertEquals(1, sys)
        // una sola domanda senza risposta non basta (può essere un attimo di Wi-Fi caduto): alla seconda di fila si ricorda
        now += 30_000L
        assertEquals("10.9.9.9", DohResolver.lookup("server.esempio").first().hostAddress)
        assertEquals(2, asked); assertEquals("la risposta del DNS normale era tenuta", 1, sys)
        // da qui, stesso nome (cambio canale, riapertura): né l'attesa del DNS cifrato né un'altra domanda al DNS normale
        assertEquals("10.9.9.9", DohResolver.lookup("server.esempio").first().hostAddress)
        assertEquals(2, asked); assertEquals(1, sys)
        // un altro nome nei 5 minuti: subito il DNS normale
        DohResolver.lookup("altro.esempio")
        assertEquals(2, asked); assertEquals(2, sys)
        // passati 60 s la risposta del DNS normale si richiede; il DNS cifrato ancora no
        now += 61_000L
        DohResolver.lookup("server.esempio")
        assertEquals(2, asked); assertEquals(3, sys)
        // passati i 5 minuti si riprova da soli il DNS cifrato: se ora risponde, il ricordo si cancella
        now += DohResolver.DOWN_MS
        DohResolver.ask = { q -> asked++; answer(q, listOf(byteArrayOf(10, 1, 2, 3))) }
        assertEquals("10.1.2.3", DohResolver.lookup("server.esempio").first().hostAddress)
        assertEquals(3, asked)
        DohResolver.lookup("terzo.esempio")
        assertEquals("di nuovo dal DNS cifrato", 4, asked)
        assertEquals(3, sys)
    }

    /** 3.6.5: una domanda senza risposta fra due buone non fa ricordare niente; ne servono due di fila, non nello stesso istante */
    @Test fun unaSolaDomandaMutaNonBasta() {
        var now = 1_000_000L
        var asked = 0
        var sys = 0
        var mute = true
        DohResolver.clock = { now }
        DohResolver.ask = { q -> asked++; if (mute) null else answer(q, listOf(byteArrayOf(10, 1, 2, 3))) }
        DohResolver.system = { sys++; listOf(InetAddress.getByAddress(it, byteArrayOf(10, 9, 9, 9))) }
        assertEquals("10.9.9.9", DohResolver.lookup("a.esempio").first().hostAddress)
        // altre domande nello stesso istante (lettore e immagini insieme): è sempre lo stesso momento di rete, non si ricorda
        DohResolver.lookup("a2.esempio"); DohResolver.lookup("a3.esempio")
        assertEquals(3, asked)
        now += 10_000L
        mute = false
        assertEquals("il DNS cifrato si chiede ancora", "10.1.2.3", DohResolver.lookup("b.esempio").first().hostAddress)
        assertEquals(4, asked); assertEquals(3, sys)
        // la risposta buona ha azzerato il conto: di nuovo una sola senza risposta non basta
        mute = true
        now += 10_000L
        DohResolver.lookup("c.esempio")
        assertEquals(5, asked)
        now += 10_000L
        DohResolver.lookup("d.esempio")
        assertEquals("seconda di fila: ancora chiesto, da qui si ricorda", 6, asked)
        DohResolver.lookup("e.esempio")
        assertEquals(6, asked); assertEquals(6, sys)
    }

    /** 3.6.5: nel ricordo, se il collegamento all'indirizzo del DNS normale non riesce, il lettore lo cancella (forgetDown) */
    @Test fun collegamentoFallitoCancellaIlRicordo() {
        var now = 1_000_000L
        var asked = 0
        var sys = 0
        var mute = true
        DohResolver.clock = { now }
        DohResolver.ask = { q -> asked++; if (mute) null else answer(q, listOf(byteArrayOf(10, 1, 2, 3))) }
        // l'operatore risponde con un indirizzo finto (non vuoto): il riparo «nome non trovato» non scatterebbe
        DohResolver.system = { sys++; listOf(InetAddress.getByAddress(it, byteArrayOf(10, 9, 9, 9))) }
        DohResolver.lookup("server.esempio")
        now += 10_000L
        DohResolver.lookup("server.esempio")
        assertEquals("10.9.9.9", DohResolver.lookup("server.esempio").first().hostAddress)
        assertEquals(2, asked); assertEquals(1, sys)
        // il collegamento a quell'indirizzo non riesce: alla riapertura si chiede di nuovo al DNS cifrato, che ora risponde
        mute = false
        DohResolver.forgetDown("Server.Esempio.")
        assertEquals("10.1.2.3", DohResolver.lookup("server.esempio").first().hostAddress)
        assertEquals(3, asked); assertEquals(1, sys)
        // di nuovo muti, e ricordati
        mute = true
        now += 10_000L
        DohResolver.lookup("altro.esempio")
        now += 10_000L
        DohResolver.lookup("terzo.esempio")
        assertEquals(5, asked); assertEquals(3, sys)
        // collegamento fallito, ma quelli cifrati sono ancora muti: si chiede (un'attesa sola) e si ricorda subito di nuovo
        DohResolver.forgetDown("terzo.esempio")
        DohResolver.lookup("terzo.esempio")
        assertEquals(6, asked); assertEquals("la risposta tenuta era stata buttata", 4, sys)
        DohResolver.lookup("quarto.esempio")
        assertEquals("ricordato subito", 6, asked); assertEquals(5, sys)
    }

    /** 3.6.5: con la rete caduta del tutto (non risponde nemmeno il DNS normale) non si ricorda niente */
    @Test fun reteCadutaNonSiRicorda() {
        var asked = 0
        DohResolver.ask = { asked++; null }
        DohResolver.system = { throw UnknownHostException(it) }
        try { DohResolver.lookup("server.esempio"); fail() } catch (_: UnknownHostException) {}
        // la rete torna: si riparte dal DNS cifrato, il DNS dell'operatore non si chiede
        DohResolver.ask = { q -> asked++; answer(q, listOf(byteArrayOf(10, 1, 2, 3))) }
        DohResolver.system = { fail("il DNS dell'operatore non va chiesto"); emptyList() }
        assertEquals("10.1.2.3", DohResolver.lookup("server.esempio").first().hostAddress)
        assertEquals(2, asked)
    }

    /** 3.6.5: il riparo non si indebolisce: nei 5 minuti, se il DNS normale non trova il nome, si chiede comunque a quello cifrato */
    @Test fun nelRicordoIlDnsCifratoRestaDiRiserva() {
        var asked = 0
        DohResolver.ask = { asked++; null }
        DohResolver.system = { listOf(InetAddress.getByAddress(it, byteArrayOf(10, 9, 9, 9))) }
        var now = 1_000_000L
        DohResolver.clock = { now }
        DohResolver.lookup("server.esempio")
        now += 10_000L
        DohResolver.lookup("altro.esempio") // due domande di fila senza risposta: ricordato
        DohResolver.ask = { q -> asked++; answer(q, listOf(byteArrayOf(10, 1, 2, 3))) }
        DohResolver.system = { throw UnknownHostException(it) }
        assertEquals("10.1.2.3", DohResolver.lookup("bloccato.esempio").first().hostAddress)
        assertEquals(3, asked)
    }

    @Test fun indirizziNumericiDiretti() {
        DohResolver.ask = { fail("un IP non si chiede"); null }
        assertEquals("127.0.0.1", DohResolver.lookup("127.0.0.1").first().hostAddress)
    }

    @Test fun pannelloFuoriDalPonte() {
        assertEquals("localhost|127.*|[::1]|panel.esempio|*.panel.esempio", DnsInApp.nonProxy(listOf("panel.esempio", "")))
    }

    private fun readAll(s: Socket): String = String(s.getInputStream().readBytes(), Charsets.ISO_8859_1)

    @Test fun httpDalPonteConIlNomeRisoltoCifrato() {
        val up = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        var seen = ""
        val t = thread {
            up.accept().use { c ->
                seen = String(LocalDnsProxy.readHead(c.getInputStream())!!.first, Charsets.ISO_8859_1)
                c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok".toByteArray()); c.getOutputStream().flush()
            }
        }
        val names = mutableListOf<String>()
        val p = LocalDnsProxy(resolve = { names.add(it); listOf(InetAddress.getByName("127.0.0.1")) })
        val port = p.start()
        try {
            Socket("127.0.0.1", port).use { s ->
                s.getOutputStream().write("GET http://server.esempio:${up.localPort}/player_api.php?username=u HTTP/1.1\r\nHost: server.esempio:${up.localPort}\r\nProxy-Connection: keep-alive\r\nConnection: keep-alive\r\n\r\n".toByteArray())
                val r = readAll(s)
                assertTrue(r, r.startsWith("HTTP/1.1 200 OK") && r.endsWith("ok"))
            }
            t.join(3000)
            assertEquals(listOf("server.esempio"), names)
            assertTrue(seen, seen.startsWith("GET /player_api.php?username=u HTTP/1.1\r\n"))
            assertTrue("Host originale", seen.contains("Host: server.esempio:${up.localPort}"))
            assertTrue("una richiesta per collegamento", seen.contains("Connection: close") && !seen.contains("keep-alive", true))
        } finally { p.stop(); up.close() }
    }

    @Test fun tunnelHttps() {
        val up = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val t = thread { up.accept().use { c -> val b = ByteArray(5); var n = 0; while (n < 5) n += c.getInputStream().read(b, n, 5 - n); c.getOutputStream().write(b.reversedArray()); c.getOutputStream().flush() } }
        val p = LocalDnsProxy(resolve = { listOf(InetAddress.getByName("127.0.0.1")) })
        val port = p.start()
        try {
            Socket("127.0.0.1", port).use { s ->
                s.getOutputStream().write("CONNECT server.esempio:${up.localPort} HTTP/1.1\r\nHost: server.esempio:${up.localPort}\r\n\r\n".toByteArray())
                val head = LocalDnsProxy.readHead(s.getInputStream())!!
                assertTrue(String(head.first).startsWith("HTTP/1.1 200"))
                s.getOutputStream().write("hello".toByteArray()); s.getOutputStream().flush()
                val b = ByteArray(5); var n = 0; while (n < 5) n += s.getInputStream().read(b, n, 5 - n)
                assertEquals("olleh", String(b))
            }
            t.join(3000)
        } finally { p.stop(); up.close() }
    }

    @Test fun serverIrraggiungibile() {
        val p = LocalDnsProxy(resolve = { throw UnknownHostException(it) })
        val port = p.start()
        try {
            Socket("127.0.0.1", port).use { s ->
                s.getOutputStream().write("CONNECT nessuno.esempio:443 HTTP/1.1\r\n\r\n".toByteArray())
                assertTrue(readAll(s).startsWith("HTTP/1.1 502"))
            }
            Socket("127.0.0.1", port).use { s ->
                s.getOutputStream().write("GET http://nessuno.esempio/ HTTP/1.1\r\n\r\n".toByteArray())
                assertEquals("http: chiuso senza risposta (per chi chiama «connessione non riuscita»)", "", readAll(s))
            }
        } finally { p.stop() }
    }

    /** un collegamento vero (HttpURLConnection, come liste, lettore e immagini) passa dal ponte e arriva al server */
    @Test fun collegamentoVeroAttraversoIlPonte() {
        val up = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val t = thread {
            repeat(2) {
                up.accept().use { c ->
                    LocalDnsProxy.readHead(c.getInputStream())
                    c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 5\r\n\r\nlista".toByteArray()); c.getOutputStream().flush()
                }
            }
        }
        val names = mutableListOf<String>()
        val p = LocalDnsProxy(resolve = { synchronized(names) { names.add(it) }; listOf(InetAddress.getByName("127.0.0.1")) })
        val port = p.start()
        try {
            val proxy = java.net.Proxy(java.net.Proxy.Type.HTTP, java.net.InetSocketAddress("127.0.0.1", port))
            repeat(2) { // due richieste di fila: ognuna col suo collegamento (Connection: close), nessuna risposta mescolata
                val c = java.net.URL("http://linea.esempio:${up.localPort}/get.php?n=$it").openConnection(proxy) as java.net.HttpURLConnection
                c.connectTimeout = 3000; c.readTimeout = 3000
                assertEquals(200, c.responseCode)
                assertEquals("lista", String(c.inputStream.readBytes()))
                c.disconnect()
            }
            t.join(3000)
            assertEquals("il nome del server lo risolve il ponte, non il DNS del sistema", listOf("linea.esempio", "linea.esempio"), names)
        } finally { p.stop(); up.close() }
    }

    /** riparo automatico: gli indirizzi del DNS cifrato non rispondono → si usa da solo il DNS normale */
    @Test fun riparoAutomaticoSulDnsNormale() {
        val up = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val t = thread { up.accept().use { c -> LocalDnsProxy.readHead(c.getInputStream()); c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok".toByteArray()); c.getOutputStream().flush() } }
        val dead = InetAddress.getByAddress("server.esempio", byteArrayOf(127, 0, 0, 2)) // nessuno risponde su 127.0.0.2:porta
        val p = LocalDnsProxy(resolve = { listOf(dead) }, connectMs = 500, system = { listOf(InetAddress.getByName("127.0.0.1")) })
        val port = p.start()
        try {
            Socket("127.0.0.1", port).use { s ->
                s.getOutputStream().write("GET http://server.esempio:${up.localPort}/ HTTP/1.1\r\nHost: server.esempio\r\n\r\n".toByteArray())
                val r = String(s.getInputStream().readBytes(), Charsets.ISO_8859_1)
                assertTrue(r, r.startsWith("HTTP/1.1 200 OK"))
            }
            t.join(3000)
        } finally { p.stop(); up.close() }
    }

    /** il ponte si ferma da solo → chi lo usa viene avvisato (l'app torna al collegamento diretto) */
    @Test fun ponteFermoAvvisa() {
        var avvisato = false
        val p = LocalDnsProxy(onDead = { avvisato = true })
        p.start()
        p.stop()
        Thread.sleep(300)
        assertTrue("stop() voluto: nessun avviso", !avvisato)
    }
}
