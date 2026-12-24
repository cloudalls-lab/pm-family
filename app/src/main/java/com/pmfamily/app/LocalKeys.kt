package com.pmfamily.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keeps the account key on this phone only, locked by a key inside Android Keystore
 * (the phone's secure hardware where the phone has it). The locked copy is never backed up.
 */
class LocalKeys(context: Context) {
    private val prefs =
        context.applicationContext.getSharedPreferences("pm_secure", Context.MODE_PRIVATE)

    private fun wrapKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(ALIAS, null)
        if (existing is SecretKey) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun has(uid: String): Boolean = prefs.contains("ak_$uid")

    fun save(uid: String, accountKey: ByteArray): Boolean {
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, wrapKey())
            val iv = c.iv
            val ct = c.doFinal(accountKey)
            val blob = iv + ct
            prefs.edit().putString("ak_$uid", Base64.encodeToString(blob, Base64.NO_WRAP)).commit()
        } catch (e: Exception) {
            false
        }
    }

    fun load(uid: String): ByteArray? {
        return try {
            val s = prefs.getString("ak_$uid", null) ?: return null
            val blob = Base64.decode(s, Base64.NO_WRAP)
            val iv = blob.copyOfRange(0, 12)
            val ct = blob.copyOfRange(12, blob.size)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, wrapKey(), GCMParameterSpec(128, iv))
            c.doFinal(ct)
        } catch (e: Exception) {
            null
        }
    }

    fun remove(uid: String) {
        prefs.edit().remove("ak_$uid").commit()
    }

    companion object {
        private const val ALIAS = "pmfamily_wrap_v1"
    }
}
