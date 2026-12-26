package com.kairos.xc

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 4.1.27: la parte della cassaforte ([Vault]) che cifra e decifra (AES-256-GCM), senza Android (VaultBoxTest).
 *
 * Ogni valore comincia con il suo IV, che si rilegge a [IV] = 12 byte. Fino alla 4.1.26 l'IV lo sceglieva Android: 12 byte da Android 6 in
 * poi, ma 16 su Android 5.1 (Fire TV vecchie, Fire OS 5; visto sulla TV simulata). Lì niente si rileggeva più: impostazioni del pannello e
 * «Continua a guardare» persi a ogni avvio, e una chiave nuova ogni volta. Ora l'IV lo mette sempre l'app: 12 byte a caso, nuovi per ogni
 * valore. Il formato su disco resta quello di Android 6 e successivi: quello che c'è si legge come prima, e la cifratura è la stessa.
 *
 * In lettura si prova prima il formato di sempre, poi quello vecchio di Android 5.1. Non ci si può sbagliare: con l'IV tagliato male il
 * sigillo del GCM (16 byte) non torna e il valore non si apre.
 */
object VaultBox {
    const val IV = 12
    /** l'IV che Android 5.1 metteva da solo */
    const val OLD_IV = 16
    private const val TAG = 128
    private val random = SecureRandom()

    fun cipher(): Cipher = Cipher.getInstance("AES/GCM/NoPadding")

    /** IV + testo cifrato. Non per le chiavi del portachiavi di Android: quelle l'IV lo vogliono scegliere loro ([Vault.wrap]) */
    fun seal(k: SecretKey, plain: ByteArray): ByteArray {
        val iv = ByteArray(IV).also(random::nextBytes)
        val c = cipher()
        c.init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(TAG, iv))
        return iv + c.doFinal(plain)
    }

    /** con un IV lungo [iv]; null se non si apre */
    fun read(k: SecretKey, raw: ByteArray, iv: Int): ByteArray? = try {
        if (raw.size < iv + TAG / 8) null else {
            val c = cipher()
            c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(TAG, raw, 0, iv))
            c.doFinal(raw, iv, raw.size - iv)
        }
    } catch (_: Exception) { null }

    /** un valore della cassaforte, nel formato di sempre o in quello vecchio di Android 5.1; null se non si apre */
    fun open(k: SecretKey, raw: ByteArray): ByteArray? = read(k, raw, IV) ?: read(k, raw, OLD_IV)
}
