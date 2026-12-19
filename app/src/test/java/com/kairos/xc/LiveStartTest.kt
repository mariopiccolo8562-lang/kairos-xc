package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LiveStartTest {
    @Test fun dentroLAppSiRitrovaIlPosto() {
        LiveStart.left()
        LiveStart.folder("Sport"); LiveStart.channel("p1:7"); LiveStart.channel("")
        assertEquals("Sport", LiveStart.cat); assertEquals("p1:7", LiveStart.k)
    }
    @Test fun dalMenuODallaRicercaSiRiparteDallInizio() {
        LiveStart.folder("Sport"); LiveStart.channel("p1:7")
        val v = LiveStart.visit
        LiveStart.menu()
        assertEquals("", LiveStart.cat); assertEquals("", LiveStart.k); assertNotEquals(v, LiveStart.visit)
    }
    @Test fun uscitoERientratoSiRiparteDallInizio() {
        LiveStart.folder("Sport"); LiveStart.channel("p1:7")
        val v = LiveStart.visit
        LiveStart.left()
        assertEquals("", LiveStart.cat); assertEquals("", LiveStart.k); assertNotEquals(v, LiveStart.visit)
    }
}
