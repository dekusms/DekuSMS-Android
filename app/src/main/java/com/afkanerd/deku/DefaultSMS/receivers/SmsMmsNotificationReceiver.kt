package com.afkanerd.deku.DefaultSMS.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.widget.Toast
import androidx.datastore.dataStore
import com.afkanerd.deku.Datastore
import com.afkanerd.deku.DefaultSMS.data.EncryptionUtils
import com.afkanerd.deku.MainActivity
import com.afkanerd.deku.Forwarder.ui.viewModels.GatewayServerViewModel
import com.afkanerd.lib_smsmms_android.R
import com.afkanerd.smswithoutborders.libsignal_doubleratchet.EncryptionController
import com.afkanerd.smswithoutborders.libsignal_doubleratchet.SavedEncryptedModes
import com.afkanerd.smswithoutborders.libsignal_doubleratchet.getEncryptionModeStatesSync
import com.afkanerd.smswithoutborders.libsignal_doubleratchet.removeEncryptionModeStates
import com.afkanerd.smswithoutborders.libsignal_doubleratchet.removeEncryptionRatchetStates
import com.afkanerd.smswithoutborders_libsmsmms.data.Addresses
import com.afkanerd.smswithoutborders_libsmsmms.data.DatabaseImpl
import com.afkanerd.smswithoutborders_libsmsmms.data.SmsManager
import com.afkanerd.smswithoutborders_libsmsmms.data.entities.Conversations
import com.afkanerd.smswithoutborders_libsmsmms.extensions.context.NotificationTxType
import com.afkanerd.smswithoutborders_libsmsmms.extensions.context.getDatabase
import com.afkanerd.smswithoutborders_libsmsmms.extensions.context.notify
import com.afkanerd.smswithoutborders_libsmsmms.extensions.context.sendNotificationBroadcast
import com.afkanerd.smswithoutborders_libsmsmms.receivers.SmsMmsActionsImpl
import com.afkanerd.smswithoutborders_libsmsmms.receivers.SmsTextReceivedReceiver
import com.afkanerd.smswithoutborders_libsmsmms.ui.viewModels.ConversationsViewModel
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SmsMmsNotificationReceiver: BroadcastReceiver() {
    private val cls = MainActivity::class.java
    private val conversationsViewModel = ConversationsViewModel()

    override fun onReceive(context: Context?, intent: Intent?) {
        when(intent?.action) {
            SmsTextReceivedReceiver.SMS_SENT_BROADCAST_INTENT_LIB -> {
                val id = intent.getLongExtra("id", -1)
                val self = intent.getBooleanExtra("self", false)
                val type = intent.getStringExtra("type")
                CoroutineScope(Dispatchers.IO).launch {
                    val database = context?.getDatabase() ?: return@launch
                    database.conversationsDao()
                        ?.getConversation(id)
                        ?.let { conversation ->
                            when(conversation.sms?.status) {
                                Telephony.Sms.STATUS_FAILED -> {
                                    notifyMessageFailedToSend(context, conversation)

                                    if(conversation.sms_data != null) {
                                        context.removeEncryptionModeStates(
                                            conversation.sms?.address!!)
                                    }
                                }
                                else -> {
                                    if (type == NotificationTxType.DATA.name) {
                                        val datastore = Datastore.getDatastore(context)
                                        processIncomingData(
                                            context,
                                            conversation,
                                            datastore,
                                            self
                                        )
                                    } else {
                                        TODO("Implement decryption here")
                                        context.notify(
                                            conversation = conversation,
                                            cls = cls,
                                            self = self,
                                        )
                                    }

                                    // TODO: check when to notify and when to route
                                    GatewayServerViewModel().route(context, conversation)

                                }
                            }
                        }
                }
            }

            SmsMmsActionsImpl.NOTIFICATION_REPLY_ACTION_INTENT_ACTION_REPLAY -> {
                val address = intent.getStringExtra("address")
                    ?: throw Exception("Failed to get address in notification")
                val threadId = intent.getIntExtra("threadId", -1)
                val subscriptionId = intent.getLongExtra("subscriptionId", -1)
                val reply = intent.getStringExtra("reply")

                try {
                    conversationsViewModel.sendSms(
                        context = context!!,
                        text = reply!!,
                        address = Addresses.build(context, address),
                        threadId = threadId,
                        subscriptionId = subscriptionId,
                        data = null,
                    ) { conversation ->
                        if(conversation == null) return@sendSms
                        context.sendNotificationBroadcast(
                            conversation, self=true, type = NotificationTxType.TEXT)
                    }
                } catch(e: java.lang.Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    private fun processIncomingData(
        context: Context,
        conversation: Conversations,
        datastore: Datastore,
        isSelf: Boolean = false
    ) {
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
                cls = cls,
                self = isSelf,
                title = context.getString(R.string.secure_request),
                text = context.getString(com.afkanerd.deku.DefaultSMS.R.string.is_requesting_a_secure_conversation_with_you)
            )
        } else {
            EncryptionUtils.Handshake.isAckResponse(
                context,
                address,
                data
            )?.let { sessionId ->
                datastore.secureConversationDao()
                    .fetch(sessionId, address.getFullE164Address)?.let { sc ->
                        EncryptionUtils.Handshake.acceptAckRequest(
                            context = context,
                            response = data,
                            secureConversation = sc
                        )
                        context.notify(
                            conversation = conversation,
                            cls = cls,
                            self = isSelf,
                            title = context.getString(com.afkanerd.deku.DefaultSMS.R.string.secure_request_accepted),
                            text = context.getString(com.afkanerd.deku.DefaultSMS.R.string.you_should_send_the_first_message_for_your_contact_to_know_messaging_is_now_secure)
                        )
                    }
            }
        }
    }

    private fun notifyMessageFailedToSend(context: Context, conversation: Conversations) {
        val content = context
            .getString(
                R.string
                    .message_failed_send_notification_description_a_message_failed_to_send_to) +
                " ${conversation.sms?.address}"

        context.notify(
            conversation = conversation,
            actions = false,
            text = content,
            cls = cls,
        )
    }

    private suspend fun processEncryptedContent(
        context: Context,
        conversation: Conversations
    ) {
        val data = conversation.sms_data!!
        try {
            if(EncryptionController.MessageRequestType.fromMessage(data) ==
                EncryptionController.MessageRequestType.TYPE_REQUEST
            ) {
                context.removeEncryptionRatchetStates(conversation.sms?.address!!)
                context.removeEncryptionModeStates(conversation.sms?.address!!)
            }

            EncryptionController.receiveRequest(
                context,
                conversation.sms?.address!!,
                data
            )
        } catch(e: Exception) {
            e.printStackTrace()
            withContext(Dispatchers.Main) {
                Toast.makeText(context, e.message, Toast.LENGTH_LONG).show()
            }
        }
    }

    private suspend fun processEncryptedMessage(
        context: Context,
        conversation: Conversations,
    ) : String? {
        context.getEncryptionModeStatesSync(conversation.sms?.address!!)?.let { data ->
            val saveData = Gson().fromJson(data, SavedEncryptedModes::class.java)
            if(saveData.mode != EncryptionController.SecureRequestMode.REQUEST_ACCEPTED)
                return null

            return try {
                EncryptionController.decrypt(
                    context,
                    conversation.sms?.address!!,
                    conversation.sms?.body!!
                )
            } catch(e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, e.message, Toast.LENGTH_LONG).show()
                }
                null
            }
        }
        return null
    }
}