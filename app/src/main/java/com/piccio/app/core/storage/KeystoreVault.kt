package com.piccio.app.core.storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.piccio.app.data.model.AuthResponse
import com.piccio.app.data.model.PiccioJson
import com.piccio.app.data.model.PublicUser
import kotlinx.serialization.Serializable
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable
data class VaultSnapshot(
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val deviceId: String? = null,
    val user: PublicUser? = null,
    val dbKeyHex: String? = null,
    val fcmToken: String? = null,
    val nextOpkId: Int = 100,
    val keysUploadedDeviceId: String? = null,
)

/**
 * Single-read Android Keystore AES-256-GCM vault.
 * Stores the entire session + raw 256-bit SQLCipher hex key in ONE encrypted
 * blob so cold-start session hydration takes ~2 ms instead of 4+ Keystore IPCs.
 */
class KeystoreVault(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    @Volatile
    private var cached: VaultSnapshot? = null

    fun snapshot(): VaultSnapshot {
        cached?.let { return it }
        synchronized(lock) {
            cached?.let { return it }
            val loaded = readFromDisk()
            cached = loaded
            return loaded
        }
    }

    private fun update(transform: (VaultSnapshot) -> VaultSnapshot): VaultSnapshot {
        synchronized(lock) {
            val next = transform(snapshot())
            writeToDisk(next)
            cached = next
            return next
        }
    }

    fun saveAuthSession(auth: AuthResponse) {
        update {
            it.copy(
                accessToken = auth.accessToken,
                refreshToken = auth.refreshToken,
                deviceId = auth.deviceId,
                user = auth.user,
            )
        }
    }

    fun updateCurrentUser(user: PublicUser) {
        update { it.copy(user = user) }
    }

    fun saveFcmToken(token: String) {
        update { it.copy(fcmToken = token) }
    }

    fun setNextOpkId(nextId: Int) {
        update { it.copy(nextOpkId = nextId) }
    }

    fun setKeysUploadedDeviceId(deviceId: String) {
        update { it.copy(keysUploadedDeviceId = deviceId) }
    }

    /**
     * Returns (or creates) a random 256-bit raw hex key for SQLCipher.
     * Using raw hex (`x'...'`) skips 256,000 PBKDF2 rounds so SQLCipher opens
     * in <15 ms on 3 GB RAM phones with identical AES-256-CBC encryption.
     */
    fun getOrCreateDatabaseKeyHex(): String {
        snapshot().dbKeyHex?.takeIf { it.length == 64 }?.let { return it }
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val hex = bytes.joinToString("") { "%02x".format(it) }
        update { it.copy(dbKeyHex = hex) }
        return hex
    }

    /** Clears active JWT tokens while preserving `dbKeyHex` (for 401 refresh failure). */
    fun clearAuthTokens() {
        update {
            it.copy(
                accessToken = null,
                refreshToken = null,
                user = null,
            )
        }
    }

    /** Full account wipe on logout / account switch (preserves only `dbKeyHex` & `fcmToken`). */
    fun clearAllSessionData() {
        update {
            VaultSnapshot(
                dbKeyHex = it.dbKeyHex,
                fcmToken = it.fcmToken,
                nextOpkId = 100,
            )
        }
    }

    val accessToken: String? get() = snapshot().accessToken
    val refreshToken: String? get() = snapshot().refreshToken
    val deviceId: String? get() = snapshot().deviceId
    val currentUser: PublicUser? get() = snapshot().user
    val nextOpkId: Int get() = snapshot().nextOpkId
    val keysUploadedDeviceId: String? get() = snapshot().keysUploadedDeviceId

    private fun getOrCreateMasterKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE,
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun writeToDisk(value: VaultSnapshot) {
        val plaintext = PiccioJson.encodeToString(VaultSnapshot.serializer(), value)
            .toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext)
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
        // Synchronous commit() guarantees rotated refresh_token is flushed to disk BEFORE
        // any caller retries requests or the process can crash/be killed.
        prefs.edit().putString(KEY_BLOB, encoded).commit()
    }

    private fun readFromDisk(): VaultSnapshot {
        val encoded = prefs.getString(KEY_BLOB, null) ?: return VaultSnapshot()
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            val iv = combined.copyOfRange(0, 12)
            val ciphertext = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
            PiccioJson.decodeFromString(VaultSnapshot.serializer(), plain)
        }.getOrElse {
            prefs.edit().remove(KEY_BLOB).apply()
            VaultSnapshot()
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "piccio_master_aes256_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFS_NAME = "piccio_vault_prefs"
        private const val KEY_BLOB = "vault_v1"
    }
}
