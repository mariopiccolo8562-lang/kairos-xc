package com.kairos.xc

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

/** 4.0.3 «DNS cifrato solo se serve»: si usa solo quando il DNS dell'operatore non trova il nome o dà un indirizzo finto */
class SmartDnsTest {
    private var asked = 0
    private var now = 1_000_000L
    private val real = SmartDns.system

    private fun ip(vararg b: Int) = InetAddress.getByAddress(b.map { it.toByte() }.toByteArray())

    @Before fun su() {
        SmartDns.clear(); asked = 0
        SmartDns.clock = { now }
        SmartDns.system = { h ->
            asked++
            when (h) {
                "buono.esempio" -> listOf(ip(203, 0, 113, 10))
                "bloccato.esempio" -> throw UnknownHostException(h)
                "finto.esempio" -> listOf(ip(127, 0, 0, 1))
                "casa.esempio" -> listOf(ip(192, 168, 1, 1))
                "zero.esempio" -> listOf(ip(0, 0, 0, 0))
                else -> throw java.io.IOException("rete")
            }
        }
    }
    @After fun giu() { SmartDns.system = real; SmartDns.clear() }

    @Test fun soloSeServe() {
        assertFalse("il DNS normale lo trova: strada di sempre", SmartDns.needsDoh("buono.esempio"))
        assertTrue("l'operatore non lo trova", SmartDns.needsDoh("bloccato.esempio"))
        assertTrue("indirizzo finto (sé stesso)", SmartDns.needsDoh("finto.esempio"))
        assertTrue("indirizzo della rete di casa", SmartDns.needsDoh("casa.esempio"))
        assertTrue("0.0.0.0", SmartDns.needsDoh("zero.esempio"))
        assertFalse("rete assente: non si cambia strada", SmartDns.needsDoh("senza.rete.esempio"))
        assertFalse("indirizzo IP: niente DNS", SmartDns.needsDoh("203.0.113.5"))
        assertFalse(SmartDns.needsDoh("")); assertFalse(SmartDns.needsDoh(null))
    }

    @Test fun memoriaDiCinqueMinuti() {
        SmartDns.needsDoh("Bloccato.Esempio."); val n = asked
        assertTrue(SmartDns.needsDoh("bloccato.esempio")); assertEquals("dalla memoria, stesso nome scritto diverso", n, asked)
        now += SmartDns.KEEP_MS + 1
        SmartDns.needsDoh("bloccato.esempio"); assertEquals(n + 1, asked)
    }
}
