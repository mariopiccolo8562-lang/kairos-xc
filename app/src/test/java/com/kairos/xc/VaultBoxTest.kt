package com.kairos.xc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** 4.1.27: la cassaforte su Android 5.1 scriveva un IV da 16 byte e ne rileggeva 12. Quello che c'è sulle altre TV si legge come prima */
class VaultBoxTest {
    private fun bytes(n: Int) = ByteArray(n).also(SecureRandom()::nextBytes)
    private fun key(): SecretKey = SecretKeySpec(bytes(32), "AES")
    private val testo = "impostazioni del pannello, «Continua a guardare»".toByteArray(Charsets.UTF_8)

    /** come scriveva l'app fino alla 4.1.26: IV scelto dal sistema (12 byte da Android 6 in poi, 16 su Android 5.1) + testo cifrato */
    private fun comePrima(k: SecretKey, plain: ByteArray, iv: Int): ByteArray {
        val v = bytes(iv)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, v))
        return v + c.doFinal(plain)
    }
    /** come rileggeva l'app fino alla 4.1.26: sempre 12 byte */
    private fun rileggeVecchia(k: SecretKey, raw: ByteArray): ByteArray? = try {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, raw, 0, 12))
        c.doFinal(raw, 12, raw.size - 12)
    } catch (_: Exception) { null }

    @Test fun suAndroid6ESuccessiviQuelloCheCESiLeggeComePrima() {
        val k = key()
        repeat(50) { n -> val t = bytes(n * 7 + 1); assertArrayEquals(t, VaultBox.open(k, comePrima(k, t, 12))) }
        // con l'IV scelto davvero dal sistema (qui è Java, 12 byte come Android 6)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k) }
        assertArrayEquals(testo, VaultBox.open(k, c.iv + c.doFinal(testo)))
    }

    @Test fun suAndroid51IDatiVecchiPrimaNonSiRileggevanoOraSi() {
        val k = key()
        repeat(50) { n ->
            val t = bytes(n * 7 + 1); val v = comePrima(k, t, 16)
            assertNull("il difetto: scritto con 16, riletto con 12", rileggeVecchia(k, v))
            assertArrayEquals(t, VaultBox.open(k, v))
        }
    }

    @Test fun quelloNuovoLoLeggeAncheUnaVersioneDiPrima() {
        // stesso formato di sempre: se un giorno si torna indietro il segreto della TV si apre ancora e la TV non resta fuori
        val k = key()
        val v = VaultBox.seal(k, testo)
        assertArrayEquals(testo, rileggeVecchia(k, v)); assertArrayEquals(testo, VaultBox.open(k, v))
        assertEquals("IV da 12, testo, sigillo da 16", 12 + testo.size + 16, v.size)
    }

    @Test fun ivACasoENuovoOgniVolta() {
        val k = key()
        val visti = HashSet<String>()
        repeat(2_000) { assertTrue("un IV non si ripete mai", visti.add(VaultBox.seal(k, testo).copyOf(VaultBox.IV).joinToString(","))) }
    }

    @Test fun laChiaveDeiDatiSiRiapre() {
        val w = key(); val dek = bytes(32)
        val vecchia = comePrima(w, dek, 16)
        assertEquals("Android 5.1 fino alla 4.1.26", 64, vecchia.size)
        assertNull("con 12 non si apre", VaultBox.read(w, vecchia, VaultBox.IV))
        assertArrayEquals(dek, VaultBox.read(w, vecchia, VaultBox.OLD_IV))
        val nuova = VaultBox.seal(w, dek)
        assertEquals("riscritta come sulle altre TV", 60, nuova.size)
        assertArrayEquals(dek, VaultBox.read(w, nuova, VaultBox.IV))
    }

    @Test fun identificativoCheMancaPerUnAvvioNonFaPerdereLaChiave() {
        val salt = bytes(16); val dek = bytes(32); val pkg = "app.esempio"
        val buona = VaultBox.seal(VaultBox.localKey("id-finto", pkg, salt), dek)
        VaultBox.openLocal(buona, "id-finto", pkg, salt).let { assertArrayEquals(dek, it.dek); assertFalse(it.old || it.rewrite || it.later) }
        VaultBox.openLocal(buona, "", pkg, salt).let { assertNull(it.dek); assertTrue("si riprova tra poco", it.later) }
        // lo stesso se la chiave è ancora quella scritta fino alla 4.1.26
        val vecchia = comePrima(VaultBox.localKey("id-finto", pkg, salt), dek, 16)
        VaultBox.openLocal(vecchia, "id-finto", pkg, salt).let { assertArrayEquals(dek, it.dek); assertTrue(it.old && it.rewrite) }
        assertTrue(VaultBox.openLocal(vecchia, "", pkg, salt).later)
    }

    @Test fun chiaveFattaSenzaIdentificativoSiApreQuandoTorna() {
        val salt = bytes(16); val dek = bytes(32); val pkg = "app.esempio"
        val senza = VaultBox.seal(VaultBox.localKey("", pkg, salt), dek)
        VaultBox.openLocal(senza, "", pkg, salt).let { assertArrayEquals(dek, it.dek); assertFalse(it.rewrite || it.later) }
        VaultBox.openLocal(senza, "id-finto", pkg, salt).let { assertArrayEquals(dek, it.dek); assertTrue("si riscrive con l'identificativo", it.rewrite); assertFalse(it.old) }
    }

    @Test fun chiaveDavveroPersaSeNeFaUnaNuova() {
        val salt = bytes(16); val pkg = "app.esempio"; val altra = VaultBox.seal(VaultBox.localKey("id-altro", pkg, salt), bytes(32))
        VaultBox.openLocal(altra, "id-finto", pkg, salt).let { assertNull(it.dek); assertFalse("altra TV: si rigenera, come prima", it.later) }
        for (n in listOf(0, 10, 59, 61)) VaultBox.openLocal(bytes(n), "", pkg, salt).let { assertNull(it.dek); assertFalse("rovinata: aspettare non serve", it.later) }
    }

    @Test fun laChiaveLocaleEQuellaDiPrima() {
        // PBKDF2 di Java con gli stessi dati: una TV già installata riapre la sua
        val salt = ByteArray(16) { it.toByte() }
        val f = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(javax.crypto.spec.PBEKeySpec("id-finto:app.esempio".toCharArray(), salt, 2_000, 256)).encoded
        assertArrayEquals(f, VaultBox.localKey("id-finto", "app.esempio", salt).encoded)
    }

    @Test fun quelloCheNonSiApreValeVuotoSenzaErrori() {
        val k = key()
        for (iv in listOf(12, 16)) {
            val v = comePrima(k, testo, iv)
            assertNull("altra chiave (Android 5.1 ne faceva una a ogni avvio)", VaultBox.open(key(), v))
            for (i in v.indices) assertNull("byte $i cambiato", VaultBox.open(k, v.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }))
        }
        for (n in 0..60) assertNull("$n byte qualsiasi", VaultBox.open(k, bytes(n)))
    }

    @Test fun laCassaforteUsaQuesteRegole() {
        val src = java.io.File("src/main/java/com/kairos/xc")
        val v = java.io.File(src, "Vault.kt").readText()
        assertTrue("il formato vecchio della chiave vale solo senza portachiavi: su Android 6 e successivi la strada è quella di prima",
            v.contains("if (mode == \"ks\") keystoreKey(false)?.let { k = unwrap(it, wrapped) }\n                    else savedSalt(p)") && v.contains("VaultBox.IV)\n"))
        assertTrue("identificativo che manca per un avvio: non si rigenera niente", v.contains("if (l.later) { retryAt = SystemClock.elapsedRealtime() + 5_000L; return null }"))
        assertTrue("con il portachiavi l'IV lo sceglie lui", v.contains("if (ks) VaultBox.cipher().let { c -> c.init(Cipher.ENCRYPT_MODE, w); c.iv + c.doFinal(raw) }"))
        assertFalse("nessun altro cifra per conto suo", v.contains("GCMParameterSpec"))
        assertTrue("i valori vecchi che si aprono si riscrivono, una volta sola", java.io.File(src, "Store.kt").readText().contains("else if (Vault.oldFormat && vaulted(k)) Vault.open(v)"))
    }
}
