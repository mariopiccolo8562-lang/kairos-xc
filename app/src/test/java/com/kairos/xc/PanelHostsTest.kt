package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.5.0: il pannello può spostarsi solo verso i domini compilati nell'app (e i loro sottodomini) */
class PanelHostsTest {
    private val hosts = "api.pannello.example, riserva.example,https://vecchio.example/"

    @Test fun laListaSiLeggeDaUnaVariabileDelRepository() {
        assertEquals(listOf("api.pannello.example", "riserva.example", "vecchio.example"), PanelHosts.parse(hosts))
        assertEquals(listOf<String>(), PanelHosts.parse(""))
        assertEquals(listOf("a.example"), PanelHosts.parse("a.example,localhost,,A.EXAMPLE"))
    }

    @Test fun dominioInListaOSottodominio() {
        assertTrue(PanelHosts.allowed("https://api.pannello.example", hosts))
        assertTrue(PanelHosts.allowed("https://nuovo.riserva.example/", hosts))
        assertTrue(PanelHosts.allowed("https://API.Pannello.Example:8443", hosts))
    }

    @Test fun fuoriListaRifiutato() {
        assertFalse(PanelHosts.allowed("https://pannello-finto.example", hosts))
        assertFalse("somiglia ma non è un sottodominio", PanelHosts.allowed("https://riserva.example.evil.example", hosts))
        assertFalse("nome che finisce uguale ma non è sotto", PanelHosts.allowed("https://xriserva.example", hosts))
        assertFalse(PanelHosts.allowed("https://198.51.100.7", hosts))
    }

    @Test fun soloHttpsSenzaPercorsoNeTrucchi() {
        assertFalse(PanelHosts.allowed("http://api.pannello.example", hosts))
        assertFalse(PanelHosts.allowed("https://api.pannello.example/altro", hosts))
        assertFalse(PanelHosts.allowed("https://api.pannello.example@evil.example", hosts))
        assertFalse(PanelHosts.allowed("https://api.pannello.example?x=1", hosts))
        assertFalse(PanelHosts.allowed("https://api.pannello.example:abc", hosts))
        assertFalse(PanelHosts.allowed("", hosts))
        assertFalse("lista vuota: nessuno spostamento", PanelHosts.allowed("https://api.pannello.example", ""))
    }
}
