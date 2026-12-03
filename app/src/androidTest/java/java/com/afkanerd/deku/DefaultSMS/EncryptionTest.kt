package java.com.afkanerd.deku.DefaultSMS

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afkanerd.deku.Datastore
import com.afkanerd.deku.DefaultSMS.data.EncryptionUtils
import com.afkanerd.deku.DefaultSMS.data.models.SecureConversation
import com.afkanerd.deku.DefaultSMS.data.models.SecureConversationType
import com.afkanerd.deku.DefaultSMS.extensions.toRaw32Bytes
import com.afkanerd.smswithoutborders_libsmsmms.data.Addresses
import com.afkanerd.smswithoutborders_libsmsmms.ui.components.ConversationType
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertNotNull
import org.junit.Assert.assertArrayEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random


@RunWith(AndroidJUnit4::class)
class EncryptionTest {
    val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    val aliceAddress = Addresses.build(context, "+12345678790")
    val bobAddress = Addresses.build(context, "+12345678791")

    var sessionId = Random.nextBytes(16)

    val datastore = Datastore.getDatastore(context).secureConversationDao()

    @Before
    fun initialization() {
        Datastore.getDatastore(context).clearAllTables()
    }

    @Test
    fun isSameSecret() {
        val encryptionUtils = EncryptionUtils()

        val aliceKeypair = encryptionUtils.generateX25519Keys()
        val bobKeypair = encryptionUtils.generateX25519Keys()

        val alicePublicKey = aliceKeypair.keyPair.public.toRaw32Bytes()
        val bobPublicKey = bobKeypair.keyPair.public.toRaw32Bytes()

        assertEquals(32, alicePublicKey.size)
        assertEquals(32, bobPublicKey.size)

        val saltData: ByteArray = Random.nextBytes(16)

        // Bob's device
        val bobSharedSecret = encryptionUtils.computeX25519SharedSecret(
            keyPair = encryptionUtils.getX25519KeyPairFromRawPrivate(bobKeypair.keyPair.private.toRaw32Bytes()),
            requesterPublicKey = alicePublicKey,
            recipientPublicKey = bobPublicKey,
            peerPublicKey = alicePublicKey,
            saltData = saltData
        )

        val aliceSharedSecret = encryptionUtils.computeX25519SharedSecret(
            keyPair = encryptionUtils.getX25519KeyPairFromRawPrivate(aliceKeypair.keyPair.private.toRaw32Bytes()),
            requesterPublicKey = alicePublicKey,
            recipientPublicKey = bobPublicKey,
            peerPublicKey = bobPublicKey,
            saltData = saltData
        )

        assertArrayEquals(bobSharedSecret.encoded, aliceSharedSecret.encoded)
    }

    @Test
    fun canHandshake() {
        val (secureConversationRequest, request) = EncryptionUtils.Handshake.makeRequest(context, bobAddress)
        sessionId = secureConversationRequest.sessionId

        assertEquals(EncryptionUtils.Handshake.HANDSHAKE_REQ_SIZE, request.size)
        assert(EncryptionUtils.Handshake.isIncomingRequest(request))

        val acceptInitiationRequest = EncryptionUtils.Handshake.acceptRequest(
            context,
            aliceAddress,
            request
        )
        assertArrayEquals(acceptInitiationRequest.sessionId, secureConversationRequest.sessionId)
        assertArrayEquals(acceptInitiationRequest.peerPublicKey, secureConversationRequest.publicKey)

        val (ackSc, ackResponse) = EncryptionUtils.Handshake.makeAcknowledgementRequest(
            context,
            acceptInitiationRequest,
        )

        assertEquals(EncryptionUtils.Handshake.HANDSHAKE_ACK_SIZE, ackResponse.size)
        assertNotNull(EncryptionUtils.Handshake.isAckResponse(context, bobAddress, ackResponse))

        val acceptedRequest = EncryptionUtils.Handshake
            .acceptAckRequest(context, ackResponse, secureConversationRequest)

        assertArrayEquals(secureConversationRequest.sessionId, acceptedRequest.sessionId)
        assertArrayEquals(ackSc.publicKey, acceptedRequest.peerPublicKey)

        val aliceOob = EncryptionUtils.Handshake.generateOobVerification( secureConversationRequest)
        val bobOob = EncryptionUtils.Handshake.generateOobVerification( acceptedRequest)

        assertArrayEquals(aliceOob, bobOob)

        val aliceNumeric = EncryptionUtils.hashTo60Digits(aliceOob)
        val bobNumeric = EncryptionUtils.hashTo60Digits(bobOob)

        assertEquals(aliceNumeric, bobNumeric)
    }

    @Test
    fun canOob() {
        val alicePublicKey = android.util.Base64.decode("YW1b2pvL1mU++q1EVO6wy1MfGKraFkgp/rn+0qOJxSM=", android.util.Base64.DEFAULT)
        val bobPublicKey = android.util.Base64.decode("HD2tS9uYdz591mnTbgqH+ipcPd5ChdshHFLClLwdllc=", android.util.Base64.DEFAULT)

        val aliceAddress = "+1234567890"
        val bobAddress = "+1234567891"

        val expected = "eb90b082a418edc8f80ca23fdd9da57938b5129d74662d222697745aabecaba9".hexToByteArray()

        val timestamp = ByteBuffer.allocate(Long.SIZE_BYTES)
            .order(ByteOrder.BIG_ENDIAN)
            .putLong(System.currentTimeMillis())
            .array()

        val aliceOob = EncryptionUtils.Handshake.generateOobVerification(
            SecureConversation(
                address = bobAddress,
                type = SecureConversationType.OOB_REQUIRED.value,
                isRequester = true,
                sessionId = sessionId,
                timestamp = timestamp,
                privateKey = ByteArray(0),
                publicKey = alicePublicKey,
                ownAddress = aliceAddress,
                peerPublicKey = bobPublicKey,
                sharedSecret = ByteArray(0),
            )
        )

        val bobOob = EncryptionUtils.Handshake.generateOobVerification(
            SecureConversation(
                address = aliceAddress,
                type = SecureConversationType.OOB_REQUIRED.value,
                isRequester = false,
                sessionId = sessionId,
                timestamp = timestamp,
                privateKey = ByteArray(0),
                publicKey = bobPublicKey,
                ownAddress = bobAddress,
                peerPublicKey = alicePublicKey,
                sharedSecret = ByteArray(0),
            )
        )

        assertArrayEquals(aliceOob, bobOob)
        assertArrayEquals(aliceOob, expected)

        val aliceNumeric = EncryptionUtils.hashTo60Digits(aliceOob)
        val bobNumeric = EncryptionUtils.hashTo60Digits(bobOob)

        assertEquals(aliceNumeric, bobNumeric)
    }


    @Test
    fun canOobWithDatabase() {
        canHandshake()

        val aliceSc = datastore.fetch(sessionId, bobAddress.getFullE164Address) ?: throw Exception("No alice sc")
        val bobSc = datastore.fetch(sessionId, aliceAddress.getFullE164Address) ?: throw Exception("No bob sc")

        val aliceOob = EncryptionUtils.Handshake.generateOobVerification( aliceSc)
        val bobOob = EncryptionUtils.Handshake.generateOobVerification( bobSc)

        assertArrayEquals(aliceOob, bobOob)

        val aliceNumeric = EncryptionUtils.hashTo60Digits(aliceOob)
        val bobNumeric = EncryptionUtils.hashTo60Digits(bobOob)

        assertEquals(aliceNumeric, bobNumeric)
    }
}