package com.afkanerd.deku.DefaultSMS.ui.viewModels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.afkanerd.deku.Datastore
import com.afkanerd.deku.DefaultSMS.data.EncryptionUtils
import com.afkanerd.deku.DefaultSMS.data.models.SecureConversation
import com.afkanerd.deku.DefaultSMS.data.models.SecureConversationType
import com.afkanerd.smswithoutborders_libsmsmms.data.Addresses
import com.afkanerd.smswithoutborders_libsmsmms.ui.components.ConversationType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.cache
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch


class SecureConversationViewModel: ViewModel() {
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
}
