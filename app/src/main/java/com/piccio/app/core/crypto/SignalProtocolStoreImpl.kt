package com.piccio.app.core.crypto

import android.content.ContentValues
import com.piccio.app.core.storage.PiccioDatabase
import net.zetetic.database.sqlcipher.SQLiteDatabase
import org.signal.libsignal.protocol.IdentityKey
import org.signal.libsignal.protocol.IdentityKeyPair
import org.signal.libsignal.protocol.InvalidKeyIdException
import org.signal.libsignal.protocol.NoSessionException
import org.signal.libsignal.protocol.SignalProtocolAddress
import org.signal.libsignal.protocol.groups.state.SenderKeyRecord
import org.signal.libsignal.protocol.state.IdentityKeyStore
import org.signal.libsignal.protocol.state.KyberPreKeyRecord
import org.signal.libsignal.protocol.state.PreKeyRecord
import org.signal.libsignal.protocol.state.SessionRecord
import org.signal.libsignal.protocol.state.SignalProtocolStore
import org.signal.libsignal.protocol.state.SignedPreKeyRecord
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * SQLCipher-backed implementation of Signal's official Rust/JNI SignalProtocolStore
 * (Identity, PreKey, SignedPreKey, KyberPreKey, Session, and SenderKey stores).
 */
class SignalProtocolStoreImpl(
    private val piccioDb: PiccioDatabase,
) : SignalProtocolStore {

    @Volatile
    private var cachedIdentity: IdentityKeyPair? = null

    @Volatile
    private var cachedRegId: Int? = null

    // Tracks untrusted changed remote identity keys awaiting explicit user verification/trust
    private val pendingUntrustedIdentities = ConcurrentHashMap<String, IdentityKey>()
    private val _changedIdentityUserIds = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    val changedIdentityUserIds: kotlinx.coroutines.flow.StateFlow<Set<String>> = _changedIdentityUserIds

    fun clearMemoryCache() {
        cachedIdentity = null
        cachedRegId = null
        pendingUntrustedIdentities.clear()
        _changedIdentityUserIds.value = emptySet()
    }

    private fun userIdOf(address: SignalProtocolAddress): String =
        address.name.substringBefore("::")

    fun trustPendingIdentityForUser(userId: String) {
        val prefix = "$userId::"
        val matching = pendingUntrustedIdentities.entries.filter { it.key.startsWith(prefix) }
        for ((key, newIdentity) in matching) {
            val cv = ContentValues().apply {
                put("address", key)
                put("identity_key", newIdentity.serialize())
            }
            db().insertWithOnConflict(
                "signal_identities",
                null,
                cv,
                SQLiteDatabase.CONFLICT_REPLACE,
            )
            pendingUntrustedIdentities.remove(key)
        }
        _changedIdentityUserIds.value = _changedIdentityUserIds.value - userId
    }

    fun dismissIdentityChangeForUser(userId: String) {
        _changedIdentityUserIds.value = _changedIdentityUserIds.value - userId
    }

    fun markIdentityChangedForUser(userId: String) {
        if (userId.isNotBlank()) {
            _changedIdentityUserIds.value = _changedIdentityUserIds.value + userId
        }
    }

    private fun db(): SQLiteDatabase = piccioDb.rawDb()

    fun hasLocalIdentity(): Boolean {
        if (cachedIdentity != null && cachedRegId != null) return true
        return db().rawQuery(
            "SELECT registration_id, identity_key_pair FROM signal_local_identity WHERE id = 1 LIMIT 1",
            emptyArray(),
        ).use { c ->
            if (!c.moveToFirst()) return@use false
            cachedRegId = c.getInt(0)
            cachedIdentity = IdentityKeyPair(c.getBlob(1))
            true
        }
    }

    fun initializeLocalIdentity(registrationId: Int, identityKeyPair: IdentityKeyPair) {
        cachedRegId = registrationId
        cachedIdentity = identityKeyPair
        val cv = ContentValues().apply {
            put("id", 1)
            put("registration_id", registrationId)
            put("identity_key_pair", identityKeyPair.serialize())
        }
        db().insertWithOnConflict(
            "signal_local_identity",
            null,
            cv,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    // -------------------------------------------------------------------------
    // IdentityKeyStore
    // -------------------------------------------------------------------------

    override fun getIdentityKeyPair(): IdentityKeyPair {
        cachedIdentity?.let { return it }
        check(hasLocalIdentity()) { "Local Signal identity not initialized." }
        return cachedIdentity!!
    }

    override fun getLocalRegistrationId(): Int {
        cachedRegId?.let { return it }
        check(hasLocalIdentity()) { "Local Signal registrationId not initialized." }
        return cachedRegId!!
    }

    private fun addrKey(address: SignalProtocolAddress): String =
        "${address.name}:${address.deviceId}"

    override fun saveIdentity(address: SignalProtocolAddress, identityKey: IdentityKey): Boolean {
        val existing = getIdentity(address)
        val changed = existing != null && existing != identityKey
        if (changed) {
            // Do NOT silently overwrite a pinned peer identity key — stage it until user verifies/trusts
            val key = addrKey(address)
            pendingUntrustedIdentities[key] = identityKey
            markIdentityChangedForUser(userIdOf(address))
            return true
        }
        val cv = ContentValues().apply {
            put("address", addrKey(address))
            put("identity_key", identityKey.serialize())
        }
        db().insertWithOnConflict(
            "signal_identities",
            null,
            cv,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
        return false
    }

    override fun isTrustedIdentity(
        address: SignalProtocolAddress,
        identityKey: IdentityKey,
        direction: IdentityKeyStore.Direction,
    ): Boolean {
        val existing = getIdentity(address)
        // Trust On First Use (TOFU) when we have never seen this device identity before
        if (existing == null) return true
        // Exact match with the stored identity key
        if (existing == identityKey) return true
        // Key changed! Record the change so the UI alerts the user with a Safety Number warning banner/dialog
        pendingUntrustedIdentities[addrKey(address)] = identityKey
        markIdentityChangedForUser(userIdOf(address))
        return false
    }

    override fun getIdentity(address: SignalProtocolAddress): IdentityKey? {
        return db().rawQuery(
            "SELECT identity_key FROM signal_identities WHERE address = ? LIMIT 1",
            arrayOf(addrKey(address)),
        ).use { c ->
            if (!c.moveToFirst()) null else IdentityKey(c.getBlob(0), 0)
        }
    }

    fun getIdentityKeysForUser(userId: String): List<IdentityKey> {
        return db().rawQuery(
            "SELECT identity_key FROM signal_identities WHERE address LIKE ?",
            arrayOf("$userId::%"),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(IdentityKey(c.getBlob(0), 0))
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // PreKeyStore
    // -------------------------------------------------------------------------

    override fun loadPreKey(preKeyId: Int): PreKeyRecord {
        return db().rawQuery(
            "SELECT record FROM signal_prekeys WHERE key_id = ? LIMIT 1",
            arrayOf(preKeyId.toString()),
        ).use { c ->
            if (!c.moveToFirst()) throw InvalidKeyIdException("No such prekey: $preKeyId")
            PreKeyRecord(c.getBlob(0))
        }
    }

    override fun storePreKey(preKeyId: Int, record: PreKeyRecord) {
        val cv = ContentValues().apply {
            put("key_id", preKeyId)
            put("record", record.serialize())
        }
        db().insertWithOnConflict("signal_prekeys", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun containsPreKey(preKeyId: Int): Boolean {
        return db().rawQuery(
            "SELECT 1 FROM signal_prekeys WHERE key_id = ? LIMIT 1",
            arrayOf(preKeyId.toString()),
        ).use { it.moveToFirst() }
    }

    override fun removePreKey(preKeyId: Int) {
        db().delete("signal_prekeys", "key_id = ?", arrayOf(preKeyId.toString()))
    }

    // -------------------------------------------------------------------------
    // SignedPreKeyStore
    // -------------------------------------------------------------------------

    override fun loadSignedPreKey(signedPreKeyId: Int): SignedPreKeyRecord {
        return db().rawQuery(
            "SELECT record FROM signal_signed_prekeys WHERE key_id = ? LIMIT 1",
            arrayOf(signedPreKeyId.toString()),
        ).use { c ->
            if (!c.moveToFirst()) throw InvalidKeyIdException("No signed prekey: $signedPreKeyId")
            SignedPreKeyRecord(c.getBlob(0))
        }
    }

    override fun loadSignedPreKeys(): MutableList<SignedPreKeyRecord> {
        return db().rawQuery(
            "SELECT record FROM signal_signed_prekeys",
            emptyArray(),
        ).use { c ->
            mutableListOf<SignedPreKeyRecord>().apply {
                while (c.moveToNext()) add(SignedPreKeyRecord(c.getBlob(0)))
            }
        }
    }

    override fun storeSignedPreKey(signedPreKeyId: Int, record: SignedPreKeyRecord) {
        val cv = ContentValues().apply {
            put("key_id", signedPreKeyId)
            put("record", record.serialize())
        }
        db().insertWithOnConflict(
            "signal_signed_prekeys",
            null,
            cv,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    override fun containsSignedPreKey(signedPreKeyId: Int): Boolean {
        return db().rawQuery(
            "SELECT 1 FROM signal_signed_prekeys WHERE key_id = ? LIMIT 1",
            arrayOf(signedPreKeyId.toString()),
        ).use { it.moveToFirst() }
    }

    override fun removeSignedPreKey(signedPreKeyId: Int) {
        db().delete("signal_signed_prekeys", "key_id = ?", arrayOf(signedPreKeyId.toString()))
    }

    // -------------------------------------------------------------------------
    // KyberPreKeyStore
    // -------------------------------------------------------------------------

    override fun loadKyberPreKey(kyberPreKeyId: Int): KyberPreKeyRecord {
        return db().rawQuery(
            "SELECT record FROM signal_kyber_prekeys WHERE key_id = ? LIMIT 1",
            arrayOf(kyberPreKeyId.toString()),
        ).use { c ->
            if (!c.moveToFirst()) throw InvalidKeyIdException("No kyber prekey: $kyberPreKeyId")
            KyberPreKeyRecord(c.getBlob(0))
        }
    }

    override fun loadKyberPreKeys(): MutableList<KyberPreKeyRecord> {
        return db().rawQuery("SELECT record FROM signal_kyber_prekeys", emptyArray()).use { c ->
            mutableListOf<KyberPreKeyRecord>().apply {
                while (c.moveToNext()) add(KyberPreKeyRecord(c.getBlob(0)))
            }
        }
    }

    override fun storeKyberPreKey(kyberPreKeyId: Int, record: KyberPreKeyRecord) {
        val cv = ContentValues().apply {
            put("key_id", kyberPreKeyId)
            put("record", record.serialize())
        }
        db().insertWithOnConflict(
            "signal_kyber_prekeys",
            null,
            cv,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    override fun containsKyberPreKey(kyberPreKeyId: Int): Boolean {
        return db().rawQuery(
            "SELECT 1 FROM signal_kyber_prekeys WHERE key_id = ? LIMIT 1",
            arrayOf(kyberPreKeyId.toString()),
        ).use { it.moveToFirst() }
    }

    override fun markKyberPreKeyUsed(kyberPreKeyId: Int) {
        db().delete("signal_kyber_prekeys", "key_id = ?", arrayOf(kyberPreKeyId.toString()))
    }

    // -------------------------------------------------------------------------
    // SessionStore
    // -------------------------------------------------------------------------

    override fun loadSession(address: SignalProtocolAddress): SessionRecord {
        return db().rawQuery(
            "SELECT record FROM signal_sessions WHERE name = ? AND device_id = ? LIMIT 1",
            arrayOf(address.name, address.deviceId.toString()),
        ).use { c ->
            if (!c.moveToFirst()) SessionRecord() else SessionRecord(c.getBlob(0))
        }
    }

    override fun loadExistingSessions(
        addresses: MutableList<SignalProtocolAddress>,
    ): MutableList<SessionRecord> {
        return addresses.map { addr ->
            if (!containsSession(addr)) throw NoSessionException("No session for $addr")
            loadSession(addr)
        }.toMutableList()
    }

    override fun getSubDeviceSessions(name: String): MutableList<Int> {
        return db().rawQuery(
            "SELECT device_id FROM signal_sessions WHERE name = ? AND device_id != 1",
            arrayOf(name),
        ).use { c ->
            mutableListOf<Int>().apply {
                while (c.moveToNext()) add(c.getInt(0))
            }
        }
    }

    override fun storeSession(address: SignalProtocolAddress, record: SessionRecord) {
        val cv = ContentValues().apply {
            put("name", address.name)
            put("device_id", address.deviceId)
            put("record", record.serialize())
        }
        db().insertWithOnConflict("signal_sessions", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun containsSession(address: SignalProtocolAddress): Boolean {
        return db().rawQuery(
            "SELECT 1 FROM signal_sessions WHERE name = ? AND device_id = ? LIMIT 1",
            arrayOf(address.name, address.deviceId.toString()),
        ).use { it.moveToFirst() }
    }

    override fun deleteSession(address: SignalProtocolAddress) {
        db().delete(
            "signal_sessions",
            "name = ? AND device_id = ?",
            arrayOf(address.name, address.deviceId.toString()),
        )
    }

    override fun deleteAllSessions(name: String) {
        db().delete("signal_sessions", "name = ?", arrayOf(name))
    }

    // -------------------------------------------------------------------------
    // SenderKeyStore (Groups)
    // -------------------------------------------------------------------------

    override fun storeSenderKey(
        sender: SignalProtocolAddress,
        distributionId: UUID,
        record: SenderKeyRecord,
    ) {
        val cv = ContentValues().apply {
            put("distribution_id", distributionId.toString())
            put("sender_name", sender.name)
            put("sender_device_id", sender.deviceId)
            put("record", record.serialize())
        }
        db().insertWithOnConflict("signal_sender_keys", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun loadSenderKey(
        sender: SignalProtocolAddress,
        distributionId: UUID,
    ): SenderKeyRecord? {
        return db().rawQuery(
            "SELECT record FROM signal_sender_keys WHERE distribution_id = ? AND sender_name = ? AND sender_device_id = ? LIMIT 1",
            arrayOf(distributionId.toString(), sender.name, sender.deviceId.toString()),
        ).use { c ->
            if (!c.moveToFirst()) null else SenderKeyRecord(c.getBlob(0))
        }
    }

    fun deleteSenderKey(sender: SignalProtocolAddress, distributionId: UUID) {
        db().delete(
            "signal_sender_keys",
            "distribution_id = ? AND sender_name = ? AND sender_device_id = ?",
            arrayOf(distributionId.toString(), sender.name, sender.deviceId.toString()),
        )
    }

    fun deleteAllSenderKeysForGroup(distributionId: UUID) {
        db().delete(
            "signal_sender_keys",
            "distribution_id = ?",
            arrayOf(distributionId.toString()),
        )
    }
}
