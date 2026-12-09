package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.6.0: voci del fornitore invisibili, voci «Decide il cliente» visibili con il valore di serie del pannello */
class PlayerChoiceTest {
    private val buf = listOf("fast", "balanced", "stable", "mt")

    @Test fun imposta_dal_pannello_vince_e_non_si_vede() {
        assertEquals("stable", PlayerChoice.eff(buf, "stable", null, "fast", null, "balanced"))
        assertFalse(PlayerChoice.visible("stable", null))
    }

    @Test fun decide_il_cliente_si_vede_e_vale_la_sua_scelta() {
        assertTrue(PlayerChoice.visible(null, null))
        assertEquals("fast", PlayerChoice.eff(buf, null, null, "fast", "mt", "balanced"))
    }

    @Test fun senza_scelta_del_cliente_vale_il_valore_di_serie_del_pannello() {
        assertEquals("mt", PlayerChoice.eff(buf, null, null, null, "mt", "balanced"))
        assertEquals("balanced", PlayerChoice.eff(buf, null, null, null, null, "balanced"))
    }

    @Test fun una_sola_possibilita_e_come_imposta() {
        assertFalse(PlayerChoice.visible(null, listOf("mt")))
        assertTrue(PlayerChoice.visible(null, listOf("mt", "stable")))
        assertEquals("mt", PlayerChoice.eff(buf, null, listOf("mt"), "fast", null, "balanced"))
    }

    @Test fun scelta_non_ammessa_torna_a_una_ammessa() {
        assertEquals("stable", PlayerChoice.eff(buf, null, listOf("mt", "stable"), "fast", "stable", "balanced"))
        assertEquals("mt", PlayerChoice.eff(buf, null, listOf("mt", "stable"), "fast", null, "balanced"))
    }
}
