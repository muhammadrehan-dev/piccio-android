package com.piccio.app

import com.piccio.app.core.crypto.MediaCrypto
import com.piccio.app.core.crypto.SignalEngine
import com.piccio.app.data.model.MessageStatus
import com.piccio.app.data.model.RemoteDevicePreKeyBundle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.signal.libsignal.protocol.IdentityKeyPair
import org.signal.libsignal.protocol.state.impl.InMemorySignalProtocolStore
import org.signal.libsignal.protocol.util.KeyHelper
import java.util.Base64

class CryptoUnitTest {

    @Test
    fun mediaCryptoEncryptDecryptAndTamperCheck() {
        val plain = "Zero-knowledge AES-256-GCM native BoringSSL payload!".toByteArray()
        val encrypted = MediaCrypto.encryptBytes(plain)

        assertEquals(32, Base64.getDecoder().decode(encrypted.aesKeyBase64).size)
        assertEquals(12, Base64.getDecoder().decode(encrypted.ivBase64).size)

        val decrypted = MediaCrypto.decryptBytes(
            encrypted.encryptedBytes,
            encrypted.aesKeyBase64,
            encrypted.ivBase64,
        )
        assertArrayEquals(plain, decrypted)

        val tampered = encrypted.encryptedBytes.copyOf()
        tampered[0] = (tampered[0].toInt() xor 0xFF).toByte()
        var threw = false
        try {
            MediaCrypto.decryptBytes(tampered, encrypted.aesKeyBase64, encrypted.ivBase64)
        } catch (_: Exception) {
            threw = true
        }
        assertTrue("Tampered ciphertext must fail GCM authentication", threw)
    }

    @Test
    fun signalX3dhDoubleRatchetAndSymmetricSafetyNumbers() = runTest {
        val aliceStore = InMemorySignalProtocolStore(
            IdentityKeyPair.generate(),
            KeyHelper.generateRegistrationId(false),
        )
        val alice = SignalEngine(aliceStore, aliceStore)

        val bobStore = InMemorySignalProtocolStore(
            IdentityKeyPair.generate(),
            KeyHelper.generateRegistrationId(false),
        )
        val bob = SignalEngine(bobStore, bobStore)

        alice.ensureKeysAndBuildUploadPayload(opkCount = 5)
        val bobUpload = bob.ensureKeysAndBuildUploadPayload(opkCount = 5)

        val bobBundle = RemoteDevicePreKeyBundle(
            deviceId = "bob-dev-1",
            registrationId = bobUpload.registrationId,
            identityKey = bobUpload.identityKey,
            signedPreKey = bobUpload.signedPreKey,
            oneTimePreKey = bobUpload.oneTimePreKeys.first(),
        )
        alice.processRemoteDeviceBundle("bob", bobBundle)

        val ct1 = alice.encryptForDevice("bob", "bob-dev-1", """{"kind":"text","text":"Hello Bob!"}""")
        val pt1 = bob.decryptFromDevice("alice", "alice-dev-1", ct1)
        assertEquals("""{"kind":"text","text":"Hello Bob!"}""", pt1)

        val ct2 = bob.encryptForDevice("alice", "alice-dev-1", """{"kind":"text","text":"Hi Alice!"}""")
        val pt2 = alice.decryptFromDevice("bob", "bob-dev-1", ct2)
        assertEquals("""{"kind":"text","text":"Hi Alice!"}""", pt2)

        val aliceSafety = alice.generateSafetyNumber(
            "alice",
            "bob",
            listOf(bobStore.identityKeyPair.publicKey),
        )
        val bobSafety = bob.generateSafetyNumber(
            "bob",
            "alice",
            listOf(aliceStore.identityKeyPair.publicKey),
        )
        assertNotNull(aliceSafety)
        assertEquals(aliceSafety, bobSafety)
        assertEquals(60, aliceSafety!!.replace(" ", "").length)
    }

    @Test
    fun groupSenderKeysRoundTrip() = runTest {
        val aliceStore = InMemorySignalProtocolStore(
            IdentityKeyPair.generate(),
            KeyHelper.generateRegistrationId(false),
        )
        val alice = SignalEngine(aliceStore, aliceStore)

        val bobStore = InMemorySignalProtocolStore(
            IdentityKeyPair.generate(),
            KeyHelper.generateRegistrationId(false),
        )
        val bob = SignalEngine(bobStore, bobStore)

        val skdm = alice.createGroupSenderKeyDistribution("group-1", "alice", "alice-dev-1")
        bob.processGroupSenderKeyDistribution("group-1", "alice", "alice-dev-1", skdm)

        val groupCt = alice.encryptForGroup("group-1", "alice", "alice-dev-1", "Piccio Native Group!")
        val plain = bob.decryptFromGroup("group-1", "alice", "alice-dev-1", groupCt)
        assertEquals("Piccio Native Group!", plain)
    }

    @Test
    fun statusRankMonotonicity() {
        assertTrue(MessageStatus.PENDING.rank < MessageStatus.SENT.rank)
        assertTrue(MessageStatus.SENT.rank < MessageStatus.DELIVERED.rank)
        assertTrue(MessageStatus.DELIVERED.rank < MessageStatus.READ.rank)
    }
}
