package com.kairos.xc

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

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

    /* ---- senza portachiavi (Android 5.1, o portachiavi guasto) ---- */
    /** chiave dall'identificativo del dispositivo e da un sale a caso (PBKDF2, 2 000 giri: pochi millisecondi anche sulle chiavette vecchie) */
    fun localKey(aid: String, pkg: String, salt: ByteArray): SecretKey {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec("$aid:$pkg".toByteArray(Charsets.UTF_8), "HmacSHA256"))
        var u = mac.doFinal(salt + byteArrayOf(0, 0, 0, 1))
        val out = u.copyOf()
        repeat(1_999) { u = mac.doFinal(u); for (i in out.indices) out[i] = (out[i].toInt() xor u[i].toInt()).toByte() }
        return SecretKeySpec(out, "AES")
    }

    /** [dek] = la chiave dei dati, null se non si apre; [old] = formato di Android 5.1 fino alla 4.1.26; [rewrite] = va riscritta con la
     *  chiave di adesso; [later] = non si apre perché Android in questo momento non dice l'identificativo: non si rigenera niente */
    class Local(val dek: ByteArray?, val old: Boolean = false, val rewrite: Boolean = false, val later: Boolean = false)

    /**
     * Apre la chiave dei dati chiusa con [localKey]. Può capitare che Android per un momento non dia l'identificativo ([aid] vuoto): prima si faceva
     * una chiave nuova sopra quella buona, e la TV perdeva il suo segreto. Ora si riprova dopo qualche secondo. Al contrario, una chiave fatta
     * quando l'identificativo mancava si apre ancora quando torna, e si riscrive.
     */
    fun openLocal(env: ByteArray, aid: String, pkg: String, salt: ByteArray): Local {
        for (a in if (aid.isEmpty()) listOf("") else listOf(aid, "")) {
            val w = localKey(a, pkg, salt)
            read(w, env, IV)?.let { if (it.size == 32) return Local(it, rewrite = a != aid) }
            read(w, env, OLD_IV)?.let { if (it.size == 32) return Local(it, old = true, rewrite = true) }
        }
        // 60 e 64 byte: una chiave intera, nei due formati. Se è rovinata aspettare non serve
        return Local(null, later = aid.isEmpty() && (env.size == IV + 48 || env.size == OLD_IV + 48))
    }
}
