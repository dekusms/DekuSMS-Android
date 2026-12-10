package com.afkanerd.deku.DefaultSMS.data

import android.R.id.input
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.afkanerd.deku.Datastore
import com.afkanerd.deku.DefaultSMS.data.models.SecureConversation
import com.afkanerd.deku.DefaultSMS.data.models.SecureConversationType
import com.afkanerd.deku.DefaultSMS.extensions.isValidTimestampWithinHours
import com.afkanerd.deku.DefaultSMS.extensions.toRaw32Bytes
import com.afkanerd.smswithoutborders_libsmsmms.data.Addresses
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import org.bouncycastle.crypto.util.SubjectPublicKeyInfoFactory
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Security
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.SecretKey
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.security.auth.DestroyFailedException
import kotlin.uuid.Uuid
import androidx.core.graphics.createBitmap
import androidx.core.graphics.set
import com.afkanerd.deku.DefaultSMS.data.EncryptionUtils.Handshake.ADDITIONAL_DATA_EPHEMERAL_KEY
import com.afkanerd.deku.rust.RustyRatchetBridge
import com.afkanerd.deku.rust.RustyRatchetBridge.decrypt
import com.afkanerd.deku.rust.RustyRatchetBridge.encrypt
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.collections.component3

class EncryptionUtils {
    init {
        setupBouncyCastle()
    }

    object Handshake {
        /** HANDSHAKE_REQ_SIZE =
         *
         * 16 Byte session ID (UUID)
         * 32 Bytes x25519 static public key
         * 8 Bytes timestamp
         */
        const val HANDSHAKE_REQ_SIZE = 72

        /** HANDSHAKE_ACK_SIZE =
         *
         * 16 Byte session ID (UUID)
         * 32 Bytes x25519 static public key
         * 60 Bytes x25519 chacha encrypted ephemeral public key
         * 32 Bytes chacha encrypted payload
         */
        const val HANDSHAKE_ACK_SIZE = 72
        const val MAX_VALID_HOURS = 3L
        const val ADDITIONAL_DATA_EPHEMERAL_KEY = "DekuSMS-X25519-CHACHAPOLY1305-HANDSHAKE-EPHEMERAL_KEY"

        enum class REQUEST_TYPE(val value: Int) {
            REQUEST(0),
            ACKNOWLEDGE(1);

            companion object {
                fun fromInt(value: Int) = entries.firstOrNull { it.value == value }
            }
        }

        fun getRequestType(
            context: Context,
            address: Addresses,
            data: ByteArray
        ): REQUEST_TYPE? {
            if (isIncomingRequest( data, ignoreTimestamp = true))
                return REQUEST_TYPE.REQUEST
            else if (isAckResponse(context, address, data, ignoreTimestamp = true) != null)
                return REQUEST_TYPE.ACKNOWLEDGE

            return null
        }

        fun makeRequest(
            context: Context,
            address: Addresses,
        ) : Pair<SecureConversation, ByteArray> {
            val sessionId = Uuid.random().toByteArray()

            val timestamp = ByteBuffer.allocate(Long.SIZE_BYTES)
                .order(ByteOrder.BIG_ENDIAN)
                .putLong(System.currentTimeMillis())
                .array()

            val keyPair = EncryptionUtils().generateX25519Keys()
            val publicKey = keyPair.keyPair.public.toRaw32Bytes()

            val paddedAddress = if (address.getFullE164AddressAsByteArray.size < 15)
                (
                        "0".repeat(15 - address.getFullE164AddressAsByteArray.size) +
                                String(address.getFullE164AddressAsByteArray)
                        ).encodeToByteArray()
            else address.getFullE164AddressAsByteArray

            val request = byteArrayOf(REQUEST_TYPE.REQUEST.value.toByte()) +
                    sessionId +
                    publicKey +
                    paddedAddress +
                    timestamp

            val sc = SecureConversation(
                type = SecureConversationType.REQUESTED.value,
                sessionId = sessionId,
                address = address.getFullE164Address,
                timestamp = timestamp,
                privateKey = ByteArray(0),
                publicKey = publicKey,
                isRequester = true
            )
            keyPair.use { kp ->
                val database = Datastore.getDatastore(context)
                database.secureConversationDao()
                    .insert(sc.apply{ privateKey = kp.keyPair.private.toRaw32Bytes()} )
            }
            return Pair(sc, request)
        }

        fun isIncomingRequest(
            data: ByteArray,
            ignoreTimestamp: Boolean = false
        ) : Boolean{
            if (data.size != HANDSHAKE_REQ_SIZE)
                return false

            if (data[0].toInt() != REQUEST_TYPE.REQUEST.value)
                return false

            data.takeLast(23).toByteArray().run {
                // Checking address here
                val ownAddress = String(take(15).toByteArray(), Charsets.UTF_8)
                    .trimStart('0')
                    .run { "+$this" }
                val phoneNumberUtil = PhoneNumberUtil.getInstance()
                val validNumber = phoneNumberUtil
                    .isValidNumber(phoneNumberUtil.parse(ownAddress, null))

                if (!validNumber)
                    return false

                if (!ignoreTimestamp) {
                    return data.takeLast(8)
                        .toByteArray()
                        .isValidTimestampWithinHours(MAX_VALID_HOURS)
                }
                return true
            }
        }


        /**
         * Bob receives Alice's request
         */
        fun acceptRequest(
            context: Context,
            address: Addresses,
            data: ByteArray,
        ) : SecureConversation {
            val sessionId = data.copyOfRange(1, 17)
            val (ownAddress, timestamp) = data.takeLast(23).toByteArray().run {
                val incomingAddress = String(take(15).toByteArray(), Charsets.UTF_8)
                    .trimStart('0')
                    .run { "+$this" }
                incomingAddress to takeLast(8).toByteArray()
            }
            if (!timestamp.isValidTimestampWithinHours(MAX_VALID_HOURS)) {
                throw IllegalArgumentException("Invalid timestamp")
            }
            val peerPublicKey = data.copyOfRange(17, 49)

            val sc = SecureConversation(
                type = SecureConversationType.ACKNOWLEDGE.value,
                sessionId = sessionId,
                address = address.getFullE164Address,
                ownAddress = ownAddress,
                timestamp = timestamp,
                privateKey = ByteArray(0),
                publicKey = ByteArray(0),
                peerPublicKey = peerPublicKey,
                isRequester = false
            )
            Datastore.getDatastore(context)
                .secureConversationDao()
                .insert(sc)

            return sc
        }

        /**
         * Bob sends a response to Alice
         */
        fun makeAcknowledgementRequest(
            context: Context,
            secureConversation: SecureConversation
        ) : Pair<SecureConversation, ByteArray> {
            val encryptionUtils = EncryptionUtils()
            encryptionUtils.generateX25519Keys().use { keypair ->
                require(secureConversation.peerPublicKey != null) { "Peer public key cannot be null"}

                val sharedSecret = encryptionUtils.computeX25519SharedSecret(
                    keyPair = keypair.keyPair,
                    requesterPublicKey = secureConversation.peerPublicKey!!,
                    recipientPublicKey = keypair.keyPair.public.toRaw32Bytes(),
                    peerPublicKey = secureConversation.peerPublicKey!!,
                    saltData = secureConversation.timestamp
                )

                val address = secureConversation.address.trim('+')

                val paddedAddress = if (address.length < 15)
                    ("0".repeat(15 - address.length) + address).encodeToByteArray()
                else address.encodeToByteArray()

                val response = byteArrayOf(REQUEST_TYPE.ACKNOWLEDGE.value.toByte()) +
                        secureConversation.sessionId +
                        keypair.keyPair.public.toRaw32Bytes() +
                        paddedAddress +
                        secureConversation.timestamp

                val database = Datastore.getDatastore(context)
                database.secureConversationDao().insert(
                    secureConversation.apply {
                        this.privateKey = keypair.keyPair.private.toRaw32Bytes()
                        this.publicKey = keypair.keyPair.public.toRaw32Bytes()
                        this.type = SecureConversationType.OOB_REQUIRED.value
                        this.sharedSecret = sharedSecret.encoded
                    }
                )

                return Pair(secureConversation, response)
            }
        }


        fun isAckResponse(
            context: Context,
            address: Addresses,
            data: ByteArray,
            ignoreTimestamp: Boolean = false
        ): ByteArray? {
            if (data.size != HANDSHAKE_ACK_SIZE || data[0].toInt() != REQUEST_TYPE.ACKNOWLEDGE.value)
                return null

            val timestamp = data.takeLast(8).toByteArray()
            if (!ignoreTimestamp) {
                if (!timestamp.isValidTimestampWithinHours(MAX_VALID_HOURS))
                    return null
            }

            if (!data.takeLast(23).toByteArray().run {
                    // Checking address here
                    val ownAddress = String(take(15).toByteArray(), Charsets.UTF_8)
                        .trimStart('0')
                        .run { "+$this" }
                    val phoneNumberUtil = PhoneNumberUtil.getInstance()
                    phoneNumberUtil.isValidNumber(phoneNumberUtil.parse(ownAddress, null))
                }) return null

            val sessionId = data.copyOfRange(1, 17)
            return if (
                Datastore.getDatastore(context)
                    .secureConversationDao()
                    .isPresent(sessionId, address.getFullE164Address, timestamp)
            ) sessionId
            else null
        }

        /**
         * Alice receives Bob's response
         */
        fun acceptAckRequest(
            context: Context,
            response: ByteArray,
            secureConversation: SecureConversation,
        ) : SecureConversation{
            val sessionId = response.copyOfRange(1, 17)

            require(sessionId.contentEquals(secureConversation.sessionId)) { "Session ID does not match" }

            val peerPublicKey = response.copyOfRange(17, 49)
            require(peerPublicKey.size == 32) { "Peer public key should be 32 bytes longs" }

            val ownAddress = response.copyOfRange(49, 64).run {
                String(this, Charsets.UTF_8)
                    .trimStart('0')
                    .run{ "+$this" }
            }
            val phoneNuUtils = PhoneNumberUtil.getInstance()
            require(phoneNuUtils
                .isValidNumber(
                    phoneNuUtils
                        .parse(ownAddress, null)
                )
            ) {
                "Valid phone number required!"
            }

            val encryptionUtils = EncryptionUtils()

            val keypair = encryptionUtils
                .getX25519KeyPairFromRawPrivate(secureConversation.privateKey)

            val sharedSecret = encryptionUtils.computeX25519SharedSecret(
                keyPair = keypair,
                requesterPublicKey = secureConversation.publicKey,
                recipientPublicKey = peerPublicKey,
                peerPublicKey = peerPublicKey,
                saltData = secureConversation.timestamp
            )

            secureConversation.peerPublicKey = peerPublicKey
            secureConversation.type = SecureConversationType.OOB_REQUIRED.value
            secureConversation.ownAddress = ownAddress
            secureConversation.sharedSecret = sharedSecret.encoded

            Datastore.getDatastore(context)
                .secureConversationDao()
                .insert(secureConversation)

            return secureConversation
        }

        /**
         * Both party do an OOB check
         */
        fun generateOobVerification(secureConversation: SecureConversation) : ByteArray {
            val requesterPublicKey = if (secureConversation.isRequester)
                secureConversation.publicKey
            else secureConversation.peerPublicKey ?: throw Exception("No peer public key")

            val recipientPublicKey = if (secureConversation.isRequester)
                secureConversation.peerPublicKey ?: throw Exception("No peer public key")
            else secureConversation.publicKey

            val requesterAddress = if (secureConversation.isRequester)
                secureConversation.ownAddress ?: throw Exception("Own address not found")
            else secureConversation.address

            val recipientAddress = if (secureConversation.isRequester)
                secureConversation.address
            else secureConversation.ownAddress ?: throw Exception("Own address not found")

            return MessageDigest
                .getInstance("SHA-256")
                .digest(
                    OOB_INFO.toByteArray() +
                            requesterPublicKey +
                            recipientPublicKey +
                            requesterAddress.encodeToByteArray() +
                            recipientAddress.encodeToByteArray()
                )
        }
    }

    class CloseableKeyPair(val keyPair: KeyPair) : AutoCloseable {
        override fun close() {
            try {
                if (!keyPair.private.isDestroyed) {
                    keyPair.private.destroy()
                }
            } catch (_: DestroyFailedException) {
                // Ignore if the underlying provider does not support destruction
            }
        }
    }

    fun generateX25519Keys(): CloseableKeyPair {
        val keyPairGenerator = KeyPairGenerator.getInstance("X25519", "BC")
        return CloseableKeyPair(keyPairGenerator.generateKeyPair())
    }

    fun computeX25519SharedSecret(
        keyPair: KeyPair,
        requesterPublicKey: ByteArray,
        recipientPublicKey: ByteArray,
        peerPublicKey: ByteArray,
        saltData: ByteArray,
    ): SecretKey {
        val keyAgreement = KeyAgreement.getInstance("X25519", "BC")
        keyAgreement.init(keyPair.private)
        keyAgreement.doPhase(raw32BytesToX25519PublicKey(peerPublicKey), true)

        val salt = MessageDigest
            .getInstance("SHA-256")
            .digest(requesterPublicKey + recipientPublicKey + saltData)

        return deriveAesKeyFromSharedSecret(
            sharedSecret = keyAgreement.generateSecret(),
            salt = salt,
            info = ADDITIONAL_DATA_EPHEMERAL_KEY.encodeToByteArray(),
        )
    }

    private fun deriveAesKeyFromSharedSecret(
        sharedSecret: ByteArray,
        salt: ByteArray? = null,
        info: ByteArray = "ECDH-AES-256-GCM".toByteArray(Charsets.UTF_8),
        keyLengthBytes: Int = 32
    ): SecretKey {
        val hkdf = HKDFBytesGenerator(SHA256Digest())

        val params = HKDFParameters(sharedSecret, salt, info)
        hkdf.init(params)

        val derivedKeyBytes = ByteArray(keyLengthBytes)
        hkdf.generateBytes(derivedKeyBytes, 0, keyLengthBytes)

        sharedSecret.fill(0)

        return SecretKeySpec(derivedKeyBytes, "AES").also {
            derivedKeyBytes.fill(0)
        }
    }

    private fun setupBouncyCastle() {
        val provider = Security.getProvider(BouncyCastleProvider.PROVIDER_NAME)
        if (provider != null && provider::class.java != BouncyCastleProvider::class.java) {
            // Remove Android's built-in stripped BC provider
            Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME)
        }
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(BouncyCastleProvider())
        }
    }

    fun raw32BytesToX25519PublicKey(rawBytes: ByteArray): PublicKey {
        require(rawBytes.size == 32) { "X25519 raw public key must be exactly 32 bytes" }
        setupBouncyCastle()

        val pubParams = X25519PublicKeyParameters(rawBytes, 0)
        val spki = SubjectPublicKeyInfoFactory.createSubjectPublicKeyInfo(pubParams)
        val keyFactory = KeyFactory.getInstance("X25519", "BC")

        return keyFactory.generatePublic(X509EncodedKeySpec(spki.encoded))
    }

    fun raw32BytesToX25519PrivateKey(rawBytes: ByteArray): PrivateKey {
        require(rawBytes.size == 32) { "X25519 raw public key must be exactly 32 bytes" }
        setupBouncyCastle()

        val pubParams = X25519PublicKeyParameters(rawBytes, 0)
        val spki = SubjectPublicKeyInfoFactory.createSubjectPublicKeyInfo(pubParams)
        val keyFactory = KeyFactory.getInstance("X25519", "BC")

        return keyFactory.generatePrivate(X509EncodedKeySpec(spki.encoded))
    }

    private val secureRandom = SecureRandom()

//    fun encrypt(
//        key: SecretKey,
//        plaintext: ByteArray,
//        associatedData: ByteArray? = null
//    ): ByteArray {
//        require(key.encoded?.size == 32) { "ChaCha20-Poly1305 requires a 256-bit (32-byte) key" }
//
//        val nonce = ByteArray(NONCE_SIZE_BYTES).also { secureRandom.nextBytes(it) }
//        val cipher = Cipher.getInstance(TRANSFORMATION)
//        cipher.init(Cipher.ENCRYPT_MODE, key, IvParameterSpec(nonce))
//
//        associatedData?.let { cipher.updateAAD(it) }
//
//        val ciphertextWithTag = cipher.doFinal(plaintext)
//        return ByteArray(NONCE_SIZE_BYTES + ciphertextWithTag.size).apply {
//            System.arraycopy(nonce, 0, this, 0, NONCE_SIZE_BYTES)
//            System.arraycopy(ciphertextWithTag, 0, this, NONCE_SIZE_BYTES, ciphertextWithTag.size)
//        }
//    }
//
//    fun decrypt(
//        key: SecretKey,
//        payload: ByteArray,
//        associatedData: ByteArray? = null
//    ): ByteArray {
//        require(key.encoded?.size == 32) { "ChaCha20-Poly1305 requires a 256-bit (32-byte) key" }
//        require(payload.size > NONCE_SIZE_BYTES) { "Payload is too short to contain a nonce" }
//
//        val nonce = payload.copyOfRange(0, NONCE_SIZE_BYTES)
//        val ciphertextWithTag = payload.copyOfRange(NONCE_SIZE_BYTES, payload.size)
//
//        val cipher = Cipher.getInstance(TRANSFORMATION)
//        cipher.init(Cipher.DECRYPT_MODE, key, IvParameterSpec(nonce))
//
//        associatedData?.let { cipher.updateAAD(it) }
//
//        return cipher.doFinal(ciphertextWithTag)
//    }
//
//    fun keyFromBytes(rawKey: ByteArray): SecretKey {
//        require(rawKey.size == 32) { "Key must be exactly 32 bytes" }
//        return SecretKeySpec(rawKey, KEY_ALGORITHM)
//    }

    fun getX25519KeyPairFromRawPrivate(rawPrivateKeyBytes: ByteArray): KeyPair {
        require(rawPrivateKeyBytes.size == 32) { "X25519 raw private key must be 32 bytes" }

        // Ensure Bouncy Castle provider is registered
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(BouncyCastleProvider())
        }

        // 1. Load private key parameters and derive the public key
        val privParams = X25519PrivateKeyParameters(rawPrivateKeyBytes, 0)
        val pubParams = privParams.generatePublicKey()

        // 2. Wrap into standard JCA PrivateKey and PublicKey objects
        val keyFactory = KeyFactory.getInstance("X25519", BouncyCastleProvider.PROVIDER_NAME)

        // Convert Bouncy Castle params to JCA keys via ASN.1/DER encoding
        val privateKeyInfo = org.bouncycastle.crypto.util.PrivateKeyInfoFactory.createPrivateKeyInfo(privParams)
        val publicKeyInfo = org.bouncycastle.crypto.util.SubjectPublicKeyInfoFactory.createSubjectPublicKeyInfo(pubParams)

        val privateKey = keyFactory.generatePrivate(PKCS8EncodedKeySpec(privateKeyInfo.encoded))
        val publicKey = keyFactory.generatePublic(X509EncodedKeySpec(publicKeyInfo.encoded))

        return KeyPair(publicKey, privateKey)
    }

    companion object {
        private const val TRANSFORMATION = "ChaCha20-Poly1305"
        private const val KEY_ALGORITHM = "ChaCha20"
        private const val NONCE_SIZE_BYTES = 12
        private const val OOB_INFO = "DekuSMS-OOB-v1"

        fun hashTo60Digits(hash: ByteArray): String {
            require(hash.isNotEmpty()) { "Hash byte array must not be empty" }

            val digits = BigInteger(1, hash).toString(10)
            return when {
                digits.length >= 60 -> digits.take(60)
                else -> digits.padStart(60, '0')
            }
        }

        fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
            if (content.isBlank()) return null

            val hints = mapOf(
                EncodeHintType.MARGIN to 1 // Reduces default white border padding
            )

            return try {
                val bitMatrix = QRCodeWriter().encode(
                    content,
                    BarcodeFormat.QR_CODE,
                    sizePx,
                    sizePx,
                    hints
                )
                val bitmap = createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
                for (x in 0 until sizePx) {
                    for (y in 0 until sizePx) {
                        bitmap[x, y] = if (bitMatrix[x, y]) Color.BLACK else Color.WHITE
                    }
                }
                bitmap
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }

    }

    fun ratchetInitAlice(
        sk: ByteArray,
        bobPublic: ByteArray
    ): ByteArray {
        return RustyRatchetBridge.initAlice(
            state = RustyRatchetBridge.newState(),
            sk = sk,
            bob_dh_public_key = bobPublic
        )
    }


    fun ratchetInitBob(
        sk: ByteArray,
        bobPrivate: ByteArray
    ): ByteArray {
        return RustyRatchetBridge.initBob(
            state = RustyRatchetBridge.newState(),
            sk = sk,
            bob_keypair = bobPrivate
        )
    }

    fun ratchetEncrypt(
        state: ByteArray,
        data: ByteArray,
        ad: ByteArray
    ): Array<ByteArray> {
        return encrypt(
            state = state,
            plaintextText = data,
            ad = ad
        )
    }

    fun ratchetDecrypt(
        state: ByteArray,
        header: ByteArray,
        ciphertext: ByteArray,
        ad: ByteArray
    ): Array<ByteArray> {
        return decrypt(
            state = state,
            header = header,
            ciphertext = ciphertext,
            ad = ad
        )
    }

}