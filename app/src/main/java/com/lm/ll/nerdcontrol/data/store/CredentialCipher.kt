package com.lm.ll.nerdcontrol.data.store

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Symmetric text cipher used to keep the API hash out of plain-text storage. */
interface CredentialCipher {
    fun encrypt(plain: String): String
    fun decrypt(stored: String): String

    companion object {
        fun create(context: Context): CredentialCipher = KeystoreCipher()

        /** No-op cipher used by tests and as a last-resort fallback. */
        val Identity: CredentialCipher = object : CredentialCipher {
            override fun encrypt(plain: String): String = plain
            override fun decrypt(stored: String): String = stored
        }
    }
}

/**
 * Encrypts with an Android Keystore AES/GCM key so the per-server API hash never
 * sits in DataStore as plain text.
 *
 * If the keystore is unavailable (an emulator image without a secure lock
 * screen, for example) values pass through unchanged and the app stays usable.
 */
class KeystoreCipher : CredentialCipher {

    private fun secretKey(): SecretKey? = try {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
            ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
                init(
                    KeyGenParameterSpec.Builder(
                        ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .build(),
                )
                generateKey()
            }
    } catch (e: Exception) {
        null
    }

    override fun encrypt(plain: String): String {
        if (plain.isEmpty()) return plain
        val key = secretKey() ?: return plain
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val payload = Base64.encodeToString(cipher.doFinal(plain.toByteArray()), Base64.NO_WRAP)
            "$PREFIX$iv:$payload"
        } catch (e: Exception) {
            plain
        }
    }

    override fun decrypt(stored: String): String {
        if (!stored.startsWith(PREFIX)) return stored
        val key = secretKey() ?: return stored
        return try {
            val parts = stored.removePrefix(PREFIX).split(':', limit = 2)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                key,
                GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)),
            )
            String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)))
        } catch (e: Exception) {
            stored
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFIX = "enc:v1:"
        private const val ALIAS = "nerd_control_api_hash"
    }
}
