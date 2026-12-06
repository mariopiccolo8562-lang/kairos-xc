package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

/** 3.5.0: il file degli aggiornamenti porta l'impronta SHA-256 dell'APK; un APK diverso si rifiuta, i «mirrors» valgono solo con l'impronta */
class FeedShaTest {
    private val sha = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855" // SHA-256 di zero byte

    @Test fun improntaLettaDalFile() {
        assertEquals(sha, UpdFeed.sha(sha))
        assertEquals(sha, UpdFeed.sha(" " + sha.uppercase() + " "))
        assertEquals(sha, UpdFeed.sha("sha256:$sha"))
        assertEquals("", UpdFeed.sha(null))
        assertEquals("", UpdFeed.sha(""))
        assertEquals("", UpdFeed.sha(sha.dropLast(1)))
        assertEquals("", UpdFeed.sha(sha.dropLast(1) + "g"))
    }

    @Test fun apkDiversoRifiutatoUgualeAccettato() {
        val actual = UpdFeed.hex(MessageDigest.getInstance("SHA-256").digest(ByteArray(0)))
        assertEquals(sha, actual)
        assertTrue(UpdFeed.shaOk(sha, actual))
        assertTrue(UpdFeed.shaOk(sha, actual.uppercase()))
        assertFalse(UpdFeed.shaOk(sha, UpdFeed.hex(MessageDigest.getInstance("SHA-256").digest(byteArrayOf(1)))))
        assertFalse("file letto male: impronta vuota ≠ annunciata", UpdFeed.shaOk(sha, ""))
    }

    @Test fun fileVecchioSenzaImprontaPassaMaNonPortaRiserve() {
        assertTrue("file vecchio: restano i controlli di firma", UpdFeed.shaOk("", "qualunque"))
        assertFalse(UpdFeed.mirrorsOk(""))
        assertTrue(UpdFeed.mirrorsOk(sha))
    }

    @Test fun esadecimale() {
        assertEquals("00ff7f80", UpdFeed.hex(byteArrayOf(0, -1, 127, -128)))
    }
}
