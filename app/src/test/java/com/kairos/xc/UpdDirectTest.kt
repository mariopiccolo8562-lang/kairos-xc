package com.kairos.xc

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdDirectTest {
    @Test fun fireTv_versionePronta_dirittiAllInstallazione_unaVoltaSola() {
        assertTrue(UpdDirect.go(28, true, 0, 30501))          // Fire OS 7 (Android 9)
        assertTrue(UpdDirect.go(30, true, 30500, 30501))      // Fire OS 8 (Android 11), versione diversa da quella già provata
        assertFalse(UpdDirect.go(28, true, 30501, 30501))     // già fatto per questa versione: torna la finestra con «Più tardi»
        assertFalse(UpdDirect.go(28, false, 0, 30501))        // non ancora scaricata
        assertFalse(UpdDirect.go(31, true, 0, 30501))         // Android 12+: aggiornamento senza conferma (Quiet)
        assertFalse(UpdDirect.go(28, true, 0, 0))
    }

    @Test fun riaperturaDaSola_soloFinoAdAndroid9_eSoloDopoUnaNostraInstallazione() {
        assertTrue(UpdDirect.relaunch(28, 60_000L))
        assertTrue(UpdDirect.relaunch(25, UpdDirect.REOPEN_MS))
        assertFalse(UpdDirect.relaunch(28, UpdDirect.REOPEN_MS + 1))   // troppo tempo fa (non l'abbiamo fatta partire noi adesso)
        assertFalse(UpdDirect.relaunch(28, -5L))
        assertFalse(UpdDirect.relaunch(29, 60_000L))                   // Android 10+: niente schermate da dietro le quinte
        assertFalse(UpdDirect.relaunch(30, 60_000L))
    }
}
