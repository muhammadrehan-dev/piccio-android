package com.piccio.app.core.crypto

import com.piccio.app.core.config.AppConfig
import com.piccio.app.core.storage.KeystoreVault
import com.piccio.app.core.storage.PiccioDatabase
import com.piccio.app.data.model.OneTimePreKeyDto
import com.piccio.app.data.model.PiccioJson
import com.piccio.app.data.model.RemoteDevicePreKeyBundle
import com.piccio.app.data.model.SignedPreKeyDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.signal.libsignal.protocol.DuplicateMessageException
import org.signal.libsignal.protocol.IdentityKey
import org.signal.libsignal.protocol.IdentityKeyPair
import org.signal.libsignal.protocol.InvalidKeyIdException
import org.signal.libsignal.protocol.SessionBuilder
import org.signal.libsignal.protocol.SessionCipher
import org.signal.libsignal.protocol.SignalProtocolAddress
import org.signal.libsignal.protocol.ecc.Curve
import org.signal.libsignal.protocol.fingerprint.NumericFingerprintGenerator
import org.signal.libsignal.protocol.groups.GroupCipher
import org.signal.libsignal.protocol.groups.GroupSessionBuilder
import org.signal.libsignal.protocol.groups.state.SenderKeyStore
import org.signal.libsignal.protocol.message.CiphertextMessage
import org.signal.libsignal.protocol.message.PreKeySignalMessage
import org.signal.libsignal.protocol.message.SenderKeyDistributionMessage
import org.signal.libsignal.protocol.message.SignalMessage
import org.signal.libsignal.protocol.state.PreKeyBundle
import org.signal.libsignal.protocol.state.PreKeyRecord
import org.signal.libsignal.protocol.state.SignalProtocolStore
import org.signal.libsignal.protocol.state.SignedPreKeyRecord
import org.signal.libsignal.protocol.util.KeyHelper
import java.util.Base64
import java.util.UUID

@Serializable
data class KeyBundleUploadPayload(
    @SerialName("registration_id") val registrationId: Int,
    @SerialName("identity_key") val identityKey: String,
    @SerialName("signed_prekey") val signedPreKey: SignedPreKeyDto,
    @SerialName("one_time_prekeys") val oneTimePreKeys: List<OneTimePreKeyDto>,
)

@Serializable
data class OpkReplenishPayload(
    @SerialName("one_time_prekeys") val oneTimePreKeys: List<OneTimePreKeyDto>,
)

@Serializable
private data class WireEnvelope(
    val v: Int = 1,
    val st: String,
    val ct: String,
)

/**
 * Mutex-serialized native Rust/JNI Signal Protocol E2EE engine (`libsignal-android`):
 * - X3DH + Double Ratchet (1:1 per-device)
 * - Group Sender Keys (create, process, rotate, encrypt, decrypt)
 * - 60-digit Signal Safety Number fingerprints
 * - Zero Java protobuf dependency (100% native Rust serialization & Curve25519)
 */
class SignalEngine(
    private val signalStore: SignalProtocolStore,
    private val senderKeyStore: SenderKeyStore,
    private val sqliteStore: SignalProtocolStoreImpl? = null,
    private val db: PiccioDatabase? = null,
    private val vault: KeystoreVault? = null,
) {
    private val cryptoMutex = Mutex()

    val changedIdentityUserIds: kotlinx.coroutines.flow.StateFlow<Set<String>>?
        get() = sqliteStore?.changedIdentityUserIds

    fun trustPendingIdentityForUser(userId: String) {
        sqliteStore?.trustPendingIdentityForUser(userId)
    }

    fun dismissIdentityChangeForUser(userId: String) {
        sqliteStore?.dismissIdentityChangeForUser(userId)
    }

    fun addressFor(userId: String, deviceUuid: String): SignalProtocolAddress =
        SignalProtocolAddress("$userId::$deviceUuid", 1)

    private fun distributionIdFor(groupId: String): UUID =
        runCatching { UUID.fromString(groupId) }
            .getOrElse { UUID.nameUUIDFromBytes(groupId.toByteArray(Charsets.UTF_8)) }

    suspend fun ensureKeysAndBuildUploadPayload(
        opkCount: Int = AppConfig.INITIAL_OPK_BATCH_SIZE,
    ): KeyBundleUploadPayload = cryptoMutex.withLock {
        withContext(Dispatchers.Default) {
            if (sqliteStore != null && !sqliteStore.hasLocalIdentity()) {
                val idPair = IdentityKeyPair.generate()
                val regId = KeyHelper.generateRegistrationId(false)
                sqliteStore.initializeLocalIdentity(regId, idPair)
            }
            val identityKeyPair = signalStore.identityKeyPair
            val registrationId = signalStore.localRegistrationId

            val signedPreKeyId = 1
            val signedPreKey = if (signalStore.containsSignedPreKey(signedPreKeyId)) {
                signalStore.loadSignedPreKey(signedPreKeyId)
            } else {
                val spkPair = Curve.generateKeyPair()
                val signature = Curve.calculateSignature(
                    identityKeyPair.privateKey,
                    spkPair.publicKey.serialize(),
                )
                SignedPreKeyRecord(
                    signedPreKeyId,
                    System.currentTimeMillis(),
                    spkPair,
                    signature,
                ).also {
                    signalStore.storeSignedPreKey(signedPreKeyId, it)
                }
            }

            val startOpkId = vault?.nextOpkId ?: 100
            val opks = List(opkCount) { i ->
                val id = startOpkId + i
                PreKeyRecord(id, Curve.generateKeyPair()).also {
                    signalStore.storePreKey(id, it)
                }
            }
            vault?.setNextOpkId(startOpkId + opks.size)

            KeyBundleUploadPayload(
                registrationId = registrationId,
                identityKey = b64(identityKeyPair.publicKey.serialize()),
                signedPreKey = SignedPreKeyDto(
                    keyId = signedPreKey.id,
                    publicKey = b64(signedPreKey.keyPair.publicKey.serialize()),
                    signature = b64(signedPreKey.signature),
                ),
                oneTimePreKeys = opks.map {
                    OneTimePreKeyDto(
                        keyId = it.id,
                        publicKey = b64(it.keyPair.publicKey.serialize()),
                    )
                },
            )
        }
    }

    suspend fun generateOpkReplenishPayload(
        count: Int = AppConfig.REPLENISH_OPK_BATCH_SIZE,
    ): OpkReplenishPayload = cryptoMutex.withLock {
        withContext(Dispatchers.Default) {
            val startOpkId = vault?.nextOpkId ?: 200
            val opks = List(count) { i ->
                val id = startOpkId + i
                PreKeyRecord(id, Curve.generateKeyPair()).also {
                    signalStore.storePreKey(id, it)
                }
            }
            vault?.setNextOpkId(startOpkId + opks.size)
            OpkReplenishPayload(
                oneTimePreKeys = opks.map {
                    OneTimePreKeyDto(
                        keyId = it.id,
                        publicKey = b64(it.keyPair.publicKey.serialize()),
                    )
                },
            )
        }
    }

    suspend fun processRemoteDeviceBundle(
        remoteUserId: String,
        bundle: RemoteDevicePreKeyBundle,
    ) = cryptoMutex.withLock {
        withContext(Dispatchers.Default) {
            val address = addressFor(remoteUserId, bundle.deviceId)
            val identityKey = IdentityKey(b64Dec(bundle.identityKey), 0)
            val signedPreKeyPub = Curve.decodePoint(b64Dec(bundle.signedPreKey.publicKey), 0)
            val signedPreKeySig = b64Dec(bundle.signedPreKey.signature)
            val opkId = bundle.oneTimePreKey?.keyId ?: PreKeyBundle.NULL_PRE_KEY_ID
            val opkPub = bundle.oneTimePreKey?.let {
                Curve.decodePoint(b64Dec(it.publicKey), 0)
            }

            val preKeyBundle = PreKeyBundle(
                bundle.registrationId,
                1,
                opkId,
                opkPub,
                bundle.signedPreKey.keyId,
                signedPreKeyPub,
                signedPreKeySig,
                identityKey,
            )
            SessionBuilder(signalStore, address).process(preKeyBundle)
        }
    }

    suspend fun hasSession(remoteUserId: String, remoteDeviceId: String): Boolean =
        cryptoMutex.withLock {
            withContext(Dispatchers.IO) {
                signalStore.containsSession(addressFor(remoteUserId, remoteDeviceId))
            }
        }

    suspend fun encryptForDevice(
        recipientUserId: String,
        recipientDeviceId: String,
        plaintextUtf8: String,
    ): String = cryptoMutex.withLock {
        withContext(Dispatchers.Default) {
            val address = addressFor(recipientUserId, recipientDeviceId)
            val cipher = SessionCipher(signalStore, address)
            val ct = cipher.encrypt(plaintextUtf8.toByteArray(Charsets.UTF_8))
            val signalType = if (ct.type == CiphertextMessage.PREKEY_TYPE) "prekey" else "whisper"
            packEnvelope(signalType, ct.serialize())
        }
    }

    suspend fun decryptFromDevice(
        senderUserId: String,
        senderDeviceId: String,
        wireCiphertextBase64: String,
    ): String = cryptoMutex.withLock {
        withContext(Dispatchers.Default) {
            val address = addressFor(senderUserId, senderDeviceId)
            val cipher = SessionCipher(signalStore, address)
            val envelope = tryUnpackEnvelope(wireCiphertextBase64)

            val plainBytes = if (envelope != null) {
                if (envelope.first == "prekey") {
                    try {
                        cipher.decrypt(PreKeySignalMessage(envelope.second))
                    } catch (dup: DuplicateMessageException) {
                        // NEVER delete a live Signal session on a duplicate delivery
                        throw dup
                    } catch (keyErr: InvalidKeyIdException) {
                        // Missing local OPK/SPK: do not destroy other sessions; caller will re-upload PreKeys
                        throw keyErr
                    } catch (firstErr: Exception) {
                        // Stale mismatched session on genuine fresh X3DH PreKey message: reset once & retry
                        signalStore.deleteSession(address)
                        runCatching {
                            SessionCipher(signalStore, address).decrypt(PreKeySignalMessage(envelope.second))
                        }.getOrElse { throw firstErr }
                    }
                } else {
                    cipher.decrypt(SignalMessage(envelope.second))
                }
            } else {
                val raw = b64Dec(wireCiphertextBase64)
                try {
                    cipher.decrypt(PreKeySignalMessage(raw))
                } catch (dup: DuplicateMessageException) {
                    throw dup
                } catch (keyErr: InvalidKeyIdException) {
                    throw keyErr
                } catch (_: Exception) {
                    cipher.decrypt(SignalMessage(raw))
                }
            }
            plainBytes.toString(Charsets.UTF_8)
        }
    }

    // -------------------------------------------------------------------------
    // Group Sender Keys
    // -------------------------------------------------------------------------

    suspend fun createGroupSenderKeyDistribution(
        groupId: String,
        localUserId: String,
        localDeviceId: String,
    ): String = cryptoMutex.withLock {
        withContext(Dispatchers.Default) {
            val builder = GroupSessionBuilder(senderKeyStore)
            val sender = addressFor(localUserId, localDeviceId)
            val distId = distributionIdFor(groupId)
            val skdm = builder.create(sender, distId)
            b64(skdm.serialize())
        }
    }

    suspend fun rotateGroupSenderKey(
        groupId: String,
        localUserId: String,
        localDeviceId: String,
    ): String {
        val distId = distributionIdFor(groupId)
        cryptoMutex.withLock {
            withContext(Dispatchers.IO) {
                // Clear ALL cached sender keys for this group so every remaining member rotates cleanly
                // and the removed member's old sender key can never be reused.
                sqliteStore?.deleteAllSenderKeysForGroup(distId)
            }
        }
        db?.clearGroupSkdmSent(groupId)
        return createGroupSenderKeyDistribution(groupId, localUserId, localDeviceId)
    }

    suspend fun processGroupSenderKeyDistribution(
        groupId: String,
        senderUserId: String,
        senderDeviceId: String,
        skdmBase64: String,
    ) = cryptoMutex.withLock {
        withContext(Dispatchers.Default) {
            val builder = GroupSessionBuilder(senderKeyStore)
            val sender = addressFor(senderUserId, senderDeviceId)
            val skdm = SenderKeyDistributionMessage(b64Dec(skdmBase64))
            builder.process(sender, skdm)
        }
    }

    suspend fun encryptForGroup(
        groupId: String,
        localUserId: String,
        localDeviceId: String,
        plaintextUtf8: String,
    ): String = cryptoMutex.withLock {
        withContext(Dispatchers.Default) {
            val sender = addressFor(localUserId, localDeviceId)
            val distId = distributionIdFor(groupId)
            if (senderKeyStore.loadSenderKey(sender, distId) == null) {
                GroupSessionBuilder(senderKeyStore).create(sender, distId)
            }
            val ct = GroupCipher(senderKeyStore, sender)
                .encrypt(distId, plaintextUtf8.toByteArray(Charsets.UTF_8))
            packEnvelope("sender_key", ct.serialize())
        }
    }

    suspend fun decryptFromGroup(
        groupId: String,
        senderUserId: String,
        senderDeviceId: String,
        wireCiphertextBase64: String,
    ): String = cryptoMutex.withLock {
        withContext(Dispatchers.Default) {
            val sender = addressFor(senderUserId, senderDeviceId)
            val envelope = tryUnpackEnvelope(wireCiphertextBase64)
            val bytes = envelope?.second ?: b64Dec(wireCiphertextBase64)
            val plain = GroupCipher(senderKeyStore, sender).decrypt(bytes)
            plain.toString(Charsets.UTF_8)
        }
    }

    // -------------------------------------------------------------------------
    // Safety Numbers / Fingerprints
    // -------------------------------------------------------------------------

    suspend fun getLocalIdentityFingerprintHex(): String = cryptoMutex.withLock {
        withContext(Dispatchers.Default) {
            signalStore.identityKeyPair.publicKey.serialize()
                .joinToString("") { "%02x".format(it) }
        }
    }

    suspend fun generateSafetyNumber(
        localUserId: String,
        remoteUserId: String,
        remoteKeysOverride: List<IdentityKey>? = null,
    ): String? = cryptoMutex.withLock {
        withContext(Dispatchers.Default) {
            val localKey = signalStore.identityKeyPair.publicKey
            val activeRemoteKey = remoteKeysOverride?.firstOrNull() ?: run {
                // Prefer the peer's currently active device from peer_devices (avoids stale revoked devices)
                val activeDeviceIds = db?.getPeerDeviceIds(remoteUserId).orEmpty()
                val fromActive = activeDeviceIds.asReversed().firstNotNullOfOrNull { devId ->
                    sqliteStore?.getIdentity(addressFor(remoteUserId, devId))
                }
                fromActive ?: sqliteStore?.getIdentityKeysForUser(remoteUserId)?.lastOrNull()
            } ?: return@withContext null

            val generator = NumericFingerprintGenerator(5200)
            val fp = generator.createFor(
                1,
                localUserId.toByteArray(Charsets.UTF_8),
                localKey,
                remoteUserId.toByteArray(Charsets.UTF_8),
                activeRemoteKey,
            )
            fp.displayableFingerprint.displayText.chunked(5).joinToString(" ")
        }
    }

    companion object {
        private fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
        private fun b64Dec(str: String): ByteArray = Base64.getDecoder().decode(str)

        private fun packEnvelope(signalType: String, bytes: ByteArray): String {
            val json = PiccioJson.encodeToString(
                WireEnvelope.serializer(),
                WireEnvelope(v = 1, st = signalType, ct = b64(bytes)),
            )
            return b64(json.toByteArray(Charsets.UTF_8))
        }

        private fun tryUnpackEnvelope(wireBase64: String): Pair<String, ByteArray>? {
            return runCatching {
                val json = b64Dec(wireBase64).toString(Charsets.UTF_8)
                val obj = PiccioJson.parseToJsonElement(json) as? JsonObject ?: return null
                val v = obj["v"]?.jsonPrimitive?.intOrNull
                val st = obj["st"]?.jsonPrimitive?.content
                val ct = obj["ct"]?.jsonPrimitive?.content
                if (v == 1 && st != null && ct != null) st to b64Dec(ct) else null
            }.getOrNull()
        }
    }
}
