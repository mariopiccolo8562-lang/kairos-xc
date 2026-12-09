package com.kairos.xc

import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** 3.6.1: video diretto con il DNS cifrato. Nomi finti (*.esempio), server finto su 127.0.0.1, nessuna rete vera */
class DirectDohTest {
    @After fun reset() {
        DohResolver.ask = { Doh.ask(it) }
        DohResolver.system = { InetAddress.getAllByName(it).toList() }
        DohResolver.clear()
        for (k in listOf("http.proxyHost", "http.proxyPort")) System.clearProperty(k)
    }

    /** risposta DNS finta con un solo record A = 127.0.0.1 */
    private fun localAnswer(q: ByteArray): ByteArray {
        val o = java.io.ByteArrayOutputStream()
        o.write(q, 0, 2); o.write(0x81); o.write(0x80)
        o.write(0); o.write(1); o.write(0); o.write(1); repeat(4) { o.write(0) }
        o.write(q, 12, q.size - 12)
        o.write(0xC0); o.write(12); o.write(0); o.write(1); o.write(0); o.write(1)
        o.write(0); o.write(0); o.write(1); o.write(44); o.write(0); o.write(4)
        o.write(byteArrayOf(127, 0, 0, 1))
        return o.toByteArray()
    }

    @Test fun il_nome_si_chiede_al_dns_cifrato_non_al_sistema() {
        var asked = 0
        DohResolver.ask = { asked++; localAnswer(it) }
        DohResolver.system = { throw AssertionError("il DNS normale non va chiesto") }
        val a = DirectDoh.dns.lookup("canale.esempio")
        assertEquals("127.0.0.1", a.first().hostAddress)
        assertEquals(1, asked)
    }

    @Test fun il_video_arriva_diretto_anche_con_il_proxy_di_sistema_impostato() {
        DohResolver.ask = { localAnswer(it) }
        DohResolver.system = { throw AssertionError("il DNS normale non va chiesto") }
        // proxy di sistema verso una porta morta (come il ponte): il client diretto non deve usarlo
        val dead = ServerSocket(0).also { it.close() }.localPort
        System.setProperty("http.proxyHost", "127.0.0.1"); System.setProperty("http.proxyPort", dead.toString())
        val srv = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        var hostHeader = ""
        thread(isDaemon = true) {
            srv.accept().use { c ->
                val r = c.getInputStream().bufferedReader()
                while (true) { val l = r.readLine() ?: break; if (l.isEmpty()) break; if (l.startsWith("Host:", true)) hostHeader = l.substringAfter(':').trim() }
                c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 5\r\nConnection: close\r\n\r\nvideo".toByteArray())
            }
        }
        val body = DirectDoh.client(2_000, 2_000, true).newCall(Request.Builder().url("http://canale.esempio:${srv.localPort}/live/1.ts").build())
            .execute().use { it.body!!.string() }
        srv.close()
        assertEquals("video", body)
        assertTrue("il server riceve il nome vero, non l'IP: $hostHeader", hostHeader.startsWith("canale.esempio"))
    }

    @Test fun nessun_proxy_nel_client() {
        assertEquals(java.net.Proxy.NO_PROXY, DirectDoh.client().proxy)
    }
}
