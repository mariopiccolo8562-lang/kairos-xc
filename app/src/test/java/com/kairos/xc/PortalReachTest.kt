package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** 4.1.24: un server lento o un «no» solo non fanno lasciare il DNS in uso. Indirizzi inventati */
class PortalReachTest {
    private val cur = "http://server.esempio:8080"
    private val alt = "http://nuovo.server.tv:8080"
    private val alt2 = "http://altro.server.test:8080"
    private val yes = PortalReach.Ans.YES; private val no = PortalReach.Ans.NO; private val slow = PortalReach.Ans.SLOW

    /** [answers] = che cosa risponde ogni server, domanda dopo domanda (l'ultima si ripete) */
    private fun pick(answers: Map<String, List<PortalReach.Ans>>, stopAt: Int = -1, bad: Set<String> = emptySet()): Pair<String?, List<String>> {
        val asked = ArrayList<String>(); val n = HashMap<String, Int>()
        val to = PortalReach.pick(cur, listOf(alt, alt2), { h -> asked.add(h); val i = n[h] ?: 0; n[h] = i + 1; answers[h]!!.let { it[minOf(i, it.size - 1)] } },
            { asked.add("pausa") }, { stopAt >= 0 && asked.size >= stopAt }, { it in bad })
        return to to asked
    }

    @Test fun chiRispondeResta() {
        assertEquals(null to listOf(cur), pick(mapOf(cur to listOf(yes), alt to listOf(yes))))
    }

    @Test fun serverLentoNonSiLascia() {
        val (to, asked) = pick(mapOf(cur to listOf(slow), alt to listOf(yes)))
        assertNull(to); assertEquals("nemmeno si chiede alla riserva", listOf(cur), asked)
    }

    @Test fun unNoSoloNonBasta() {
        val (to, asked) = pick(mapOf(cur to listOf(no, yes), alt to listOf(yes)))
        assertNull(to); assertEquals(listOf(cur, "pausa", cur), asked)
        assertNull("no e poi lento", pick(mapOf(cur to listOf(no, slow), alt to listOf(yes))).first)
    }

    @Test fun dueNoDiFilaERiservaCheRisponde() {
        val (to, asked) = pick(mapOf(cur to listOf(no), alt to listOf(yes), alt2 to listOf(yes)))
        assertEquals(alt, to); assertEquals(listOf(cur, "pausa", cur, alt), asked)
        assertEquals("la prima riserva è lenta: la seconda", alt2, pick(mapOf(cur to listOf(no), alt to listOf(slow), alt2 to listOf(yes))).first)
        assertEquals("riserva in pausa: si salta", alt2, pick(mapOf(cur to listOf(no), alt to listOf(yes), alt2 to listOf(yes)), bad = setOf(alt)).first)
        assertNull("nessuno risponde (TV senza rete): non si segna niente", pick(mapOf(cur to listOf(no), alt to listOf(no), alt2 to listOf(no))).first)
    }

    /** solo al primo caricamento, senza nessuna lista: un server che resta muto non lascia la TV a zero canali se una riserva risponde */
    @Test fun senzaListeIlServerMutoSiLascia() {
        fun go(a: List<PortalReach.Ans>, slowIsNo: Boolean): String? { var i = 0
            return PortalReach.pick(cur, listOf(alt), { h -> if (h == cur) a[minOf(i++, a.size - 1)] else yes }, {}, slowIsNo = slowIsNo) }
        assertNull("con le liste già in casa il server lento resta", go(listOf(slow), false))
        assertEquals(alt, go(listOf(slow), true)); assertEquals(alt, go(listOf(no, slow), true))
        assertNull("muto una volta e poi risponde: resta", go(listOf(slow, yes), true))
    }

    @Test fun cominciaUnaVisioneSiLasciaPerdere() {
        assertNull(pick(mapOf(cur to listOf(no), alt to listOf(yes)), stopAt = 1).first)
        assertNull(pick(mapOf(cur to listOf(no), alt to listOf(yes)), stopAt = 3).first)
    }

    @Test fun cosaHaRispostoIlServer() {
        assertEquals(yes, PortalReach.kind(200, "{\"user_info\":{\"auth\":1}}", null))
        assertEquals("vietato", no, PortalReach.kind(403, "{}", null)); assertEquals("pagina d'errore", no, PortalReach.kind(200, "<html>errore</html>", null))
        assertEquals("risposta che non arriva: lento", slow, PortalReach.kind(0, "", SocketTimeoutException("timeout")))
        assertEquals(slow, PortalReach.kind(0, "", SocketTimeoutException("Read timed out"))); assertEquals(slow, PortalReach.kind(0, "", SocketTimeoutException()))
        assertEquals("non si collega proprio: giù", no, PortalReach.kind(0, "", SocketTimeoutException("failed to connect to server.esempio (port 8080) after 7000ms")))
        assertEquals(no, PortalReach.kind(0, "", SocketTimeoutException("connect timed out")))
        assertEquals(no, PortalReach.kind(0, "", ConnectException("Connection refused"))); assertEquals("nome bloccato dall'operatore", no, PortalReach.kind(0, "", UnknownHostException("server.esempio")))
    }

    @Test fun vietatoDalLettoreSoloSeSiRipete() {
        assertFalse("un 403 può voler dire linea ancora occupata", PortalReach.repeated(1)); assertFalse(PortalReach.repeated(2)); assertTrue(PortalReach.repeated(3))
    }
}
