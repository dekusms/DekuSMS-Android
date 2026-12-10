package com.afkanerd.deku.DefaultSMS.ui.viewModels

import android.content.Context
import android.os.Bundle
import android.util.Base64
import androidx.lifecycle.viewModelScope
import com.afkanerd.deku.Datastore
import com.afkanerd.deku.DefaultSMS.data.EncryptionUtils
import com.afkanerd.deku.DefaultSMS.data.models.SecureConversation
import com.afkanerd.deku.DefaultSMS.data.models.SecureConversationType
import com.afkanerd.lib_smsmms_android.R
import com.afkanerd.smswithoutborders_libsmsmms.data.Addresses
import com.afkanerd.smswithoutborders_libsmsmms.data.entities.Conversations
import com.afkanerd.smswithoutborders_libsmsmms.extensions.context.notify
import com.afkanerd.smswithoutborders_libsmsmms.ui.viewModels.CustomsConversationsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch


class SecureConversationViewModel: CustomsConversationsViewModel() {
    private val encryptionHeaderSize = 36

    private val encryptionAd = "DekuSMS-OOB-v1".encodeToByteArray()

    private val _oobCodes = MutableStateFlow("")
    val oobCodes = _oobCodes.asStateFlow()

    private val _requestType = MutableStateFlow<Map<Long, EncryptionUtils.Handshake.REQUEST_TYPE>?>(null)
    val requestType = _requestType.asStateFlow()

    fun get(
        context: Context,
        address: Addresses
    ) : Flow<SecureConversation?> {
        val datastore = Datastore.getDatastore(context)
        return datastore.secureConversationDao().fetch(address.getFullE164Address)
    }

    fun getRequest(
        context: Context,
        address: Addresses,
        completeCallback: (ByteArray) -> Unit,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val (_, request) = EncryptionUtils.Handshake.makeRequest(
                context,
                address
            )
            completeCallback(request)
        }
    }

    fun getAcknowledgement(
        context: Context,
        address: Addresses,
        completeCallback: (ByteArray) -> Unit,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val secureDao = Datastore.getDatastore(context)
                .secureConversationDao()
            val sc = secureDao
                .fetch(address.getFullE164Address)
                .first() ?: throw Exception("No keys found for address ${address.getFullE164Address}")
            val (_, response) = EncryptionUtils.Handshake.makeAcknowledgementRequest(
                context,
                sc
            )
            completeCallback(response)
        }
    }

    fun cancelRequest(
        context: Context,
        address: Addresses,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            Datastore.getDatastore(context)
                .secureConversationDao()
                .delete(address.getFullE164Address)
        }
    }


    fun getOobCodes( secureConversation: SecureConversation, ) {
        viewModelScope.launch(Dispatchers.IO) {
            val oobCodes = EncryptionUtils.Handshake.generateOobVerification(
                secureConversation
            )

            _oobCodes.value = EncryptionUtils.hashTo60Digits(oobCodes)
        }
    }

    fun verifyOob(
        context: Context,
        incomingOobCode: String,
        secureConversation: SecureConversation?
    ) {
        if (secureConversation == null)
            return

        val isVerified = incomingOobCode == _oobCodes.value
        secureConversation.isVerified = isVerified
        viewModelScope.launch(Dispatchers.IO) {
            Datastore.getDatastore(context)
                .secureConversationDao()
                .insert(secureConversation)
        }
    }

    fun updateVerification(
        context: Context,
        status: Boolean,
        secureConversation: SecureConversation?
    ) {
        if (secureConversation == null)
            return

        secureConversation.isVerified = status
        viewModelScope.launch(Dispatchers.IO) {
            Datastore.getDatastore(context)
                .secureConversationDao()
                .insert(secureConversation)
        }
    }

    fun getRequestType(
        context: Context,
        conversationId: Long,
        address: Addresses,
        data: ByteArray,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val type = EncryptionUtils.Handshake.getRequestType(context, address, data)
            type?.let {
                _requestType.update {
                    it?.plus(conversationId to type) ?: mapOf(conversationId to type)
                }
            }
        }
    }

    suspend fun receiveSms(
        context: Context,
        address: Addresses,
        msg: String
    ) : String? {
        val datastore = Datastore.getDatastore(context)
        val sc = datastore.secureConversationDao()
            .fetch(address.getFullE164Address)
            .firstOrNull() ?: return null

        if (sc.isVerified || sc.type == SecureConversationType.OOB_REQUIRED.value) {
            return (if (sc.state == null) {
                processIsBob(
                    datastore = datastore,
                    sc = sc,
                    Base64.decode(msg, Base64.NO_WRAP)
                )
            } else {
                decrypt(
                    datastore = datastore,
                    sc = sc,
                    data = Base64.decode(msg, Base64.NO_WRAP),
                )
            })?.run { String(this, Charsets.UTF_8) }
        }
        return null
    }

    override fun sendSms(
        context: Context,
        text: String,
        address: Addresses,
        subscriptionId: Long,
        threadId: Int,
        data: ByteArray?,
        bundle: Bundle?,
        callback: (Conversations?) -> Unit
    ){
        viewModelScope.launch(Dispatchers.IO) {
            val datastore = Datastore.getDatastore(context)
            val sc = datastore.secureConversationDao()
                .fetch(address.getFullE164Address)
                .firstOrNull() ?: return@launch

            val payload = if (sc.isRequester && sc.state == null) {
                processIsAlice(
                    datastore = datastore,
                    sc = sc,
                    data = text
                )
            } else {
                encrypt(
                    datastore = datastore,
                    sc = sc,
                    data = text.encodeToByteArray()
                )
            }.run {
                Base64.encodeToString(this, Base64.NO_WRAP)
            }

            super.sendSms(
                context,
                payload,
                address,
                subscriptionId,
                threadId,
                data,
                bundle,
                callback
            )
        }
    }

    private fun encrypt(
        datastore: Datastore,
        sc: SecureConversation,
        data: ByteArray
    ): ByteArray {
        val encryptionUtils = EncryptionUtils()
        val (state, ciphertext, header) = encryptionUtils.ratchetEncrypt(
            state = sc.state!!,
            data = data,
            ad = encryptionAd
        )

        datastore.secureConversationDao()
            .insert(sc.apply {
                this.state = state
            })

        return header + ciphertext
    }

    private fun decrypt(
        datastore: Datastore,
        sc: SecureConversation,
        data: ByteArray,
    ): ByteArray? {
        val (header, msg) = data.run {
            take(encryptionHeaderSize) to takeLast(data.size - encryptionHeaderSize)
        }

        val encryptionUtils = EncryptionUtils()
        val (state, plaintext) = encryptionUtils.ratchetDecrypt(
            state = sc.state ?: return null,
            header = header.toByteArray(),
            ciphertext = msg.toByteArray(),
            ad = encryptionAd
        )

        datastore.secureConversationDao()
            .insert(sc.apply {
                this.state = state
            })

        return plaintext
    }

    private fun processIsAlice(
        datastore: Datastore,
        sc: SecureConversation,
        data: String
    ): ByteArray? {
        val encryptionUtils = EncryptionUtils()
        sc.state = encryptionUtils.ratchetInitAlice(
            sk = sc.sharedSecret ?: return null,
            bobPublic = sc.peerPublicKey ?: return null
        )
        // TODO: delete private key
        datastore.secureConversationDao()
            .insert(sc)

        return encrypt(
            datastore = datastore,
            sc = sc,
            data = data.encodeToByteArray()
        )
    }

    private fun processIsBob(
        datastore: Datastore,
        sc: SecureConversation,
        ciphertext: ByteArray
    ): ByteArray? {
        val encryptionUtils = EncryptionUtils()
        sc.state = encryptionUtils.ratchetInitBob(
            sk = sc.sharedSecret ?: return null,
            bobPrivate = sc.privateKey
        )
        // TODO: delete private key
        datastore.secureConversationDao()
            .insert(sc)

        return decrypt(
            datastore = datastore,
            sc = sc,
            data = ciphertext,
        )
    }

    fun processIncomingDataSmsMessage(
        context: Context,
        pendingActivity: Class<*>,
        conversation: Conversations,
        isSelf: Boolean = false
    ) {
        val datastore = Datastore.getDatastore(context)
        val data = conversation.sms_data!!
        val address = Addresses.build(context, conversation.sms!!.address!!)

        if (EncryptionUtils.Handshake.isIncomingRequest(data)) {
            EncryptionUtils.Handshake.acceptRequest(
                context = context,
                address = address,
                data = data
            )

            context.notify(
                conversation = conversation,
                cls = pendingActivity,
                self = isSelf,
                title = context.getString(R.string.secure_request),
                text = context.getString(com.afkanerd.deku.DefaultSMS.R.string.is_requesting_a_secure_conversation_with_you)
            )
        } else {
            val sessionId = EncryptionUtils.Handshake.isAckResponse(context, address, data)
            if (sessionId != null){
                datastore.secureConversationDao()
                    .fetch(sessionId, address.getFullE164Address)?.let { sc ->
                        EncryptionUtils.Handshake.acceptAckRequest(
                            context = context,
                            response = data,
                            secureConversation = sc
                        )
                        context.notify(
                            conversation = conversation,
                            cls = pendingActivity,
                            self = isSelf,
                            title = context.getString(com.afkanerd.deku.DefaultSMS.R.string.secure_request_accepted),
                            text = context.getString(com.afkanerd.deku.DefaultSMS.R.string.you_should_send_the_first_message_for_your_contact_to_know_messaging_is_now_secure)
                        )
                    }
            }
        }
    }
}
