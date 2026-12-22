package com.alkeyboard.data

import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts pinned clips before they reach disk, so a pinned password is not readable from a backup,
 * a rooted file browser or a stray copy of the app's data folder.
 *
 * The production key lives in the Android Keystore and never leaves it. Tests pass their own key.
 */
class ClipCipher(private val key: () -> SecretKey) {

    /** Returns null when encryption is not possible. Callers must not fall back to plain text. */
    fun seal(plain: String): String? = try {
        val c = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val body = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        PREFIX + Base64.encodeToString(c.iv + body, Base64.NO_WRAP)
    } catch (_: java.security.GeneralSecurityException) {
        null
    } catch (_: java.security.ProviderException) {
        null
    } catch (_: java.io.IOException) {
        null
    }

    /** Returns null for data that was not sealed here, was altered, or was sealed with a lost key. */
    fun open(sealed: String): String? {
        if (!sealed.startsWith(PREFIX)) return null
        return try {
            val raw = Base64.decode(sealed.removePrefix(PREFIX), Base64.NO_WRAP)
            if (raw.size <= IV_BYTES) return null
            val c = Cipher.getInstance(TRANSFORM).apply {
                init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, raw, 0, IV_BYTES))
            }
            String(c.doFinal(raw, IV_BYTES, raw.size - IV_BYTES), Charsets.UTF_8)
        } catch (_: java.security.GeneralSecurityException) {
            null
        } catch (_: java.security.ProviderException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: java.io.IOException) {
            null
        }
    }

    companion object {
        const val PREFIX = "v1:"
        private const val TRANSFORM = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val PROVIDER = "AndroidKeyStore"
        private const val ALIAS = "letterpress_pinned_clips"

        /** The cipher the app uses. The key is created on first use and is not exportable. */
        val Keystore = ClipCipher {
            val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
            (ks.getKey(ALIAS, null) as? SecretKey) ?: KeyGenerator.getInstance("AES", PROVIDER).apply {
                init(
                    android.security.keystore.KeyGenParameterSpec.Builder(
                        ALIAS,
                        android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT,
                    )
                        .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build(),
                )
            }.generateKey()
        }
    }
}
