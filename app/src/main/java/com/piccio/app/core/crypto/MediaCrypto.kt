package com.piccio.app.core.crypto

import com.piccio.app.core.config.AppConfig
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedMediaBundle(
    val encryptedBytes: ByteArray,
    val aesKeyBase64: String,
    val ivBase64: String,
)

/**
 * Hardware-accelerated AES-256-GCM media crypto using Android's BoringSSL/Conscrypt
 * provider (ARMv8 Crypto Extensions). Output format: `ciphertext || mac(16B)` —
 * 100% wire-compatible with the backend & Flutter client.
 */
object MediaCrypto {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_BYTES = 32
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val TAG_BYTES = 16
    private val rng = SecureRandom()

    fun encryptBytes(plaintext: ByteArray): EncryptedMediaBundle {
        require(plaintext.size + TAG_BYTES <= AppConfig.MAX_MEDIA_UPLOAD_BYTES) {
            "File exceeds maximum allowed encrypted size of 25 MB."
        }
        val key = ByteArray(KEY_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        val encrypted = cipher.doFinal(plaintext) // ciphertext || 16-byte GCM tag

        return EncryptedMediaBundle(
            encryptedBytes = encrypted,
            aesKeyBase64 = Base64.getEncoder().encodeToString(key),
            ivBase64 = Base64.getEncoder().encodeToString(iv),
        )
    }

    fun decryptBytes(
        encryptedBytes: ByteArray,
        aesKeyBase64: String,
        ivBase64: String,
    ): ByteArray {
        require(encryptedBytes.size >= TAG_BYTES) {
            "Encrypted media payload is too short."
        }
        val key = Base64.getDecoder().decode(aesKeyBase64)
        val iv = Base64.getDecoder().decode(ivBase64)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(encryptedBytes)
    }
}
