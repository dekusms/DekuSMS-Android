package com.afkanerd.deku.DefaultSMS.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afkanerd.deku.DefaultSMS.data.EncryptionUtils
import com.afkanerd.deku.DefaultSMS.data.models.SecureConversation
import com.afkanerd.deku.DefaultSMS.data.models.SecureConversationType
import com.afkanerd.deku.DefaultSMS.ui.components.SecureRequestAcceptModal
import com.afkanerd.deku.DefaultSMS.ui.viewModels.SecureConversationViewModel
import com.afkanerd.smswithoutborders_libsmsmms.ui.viewModels.ConversationsViewModel
import com.afkanerd.smswithoutborders_libsmsmms.ui.viewModels.CustomsConversationsViewModel

@Composable
fun SecureConversationComposable(
    customConversationsViewModel: CustomsConversationsViewModel,
    conversationsViewModel: ConversationsViewModel,
    secureConversationViewModel: SecureConversationViewModel
) {
    val context = LocalContext.current

    val showModal by customConversationsViewModel.triggerRequested.collectAsStateWithLifecycle()
    val address by customConversationsViewModel.address.collectAsStateWithLifecycle()
    val subscriptionId by customConversationsViewModel.subscriptionId.collectAsStateWithLifecycle()
    val threadId by customConversationsViewModel.threadId.collectAsStateWithLifecycle()

    val oobCodes by secureConversationViewModel.oobCodes.collectAsStateWithLifecycle()
    var isVerified by remember { mutableStateOf(false) }
    var manualClose by remember { mutableStateOf(false) }

    address?.let { address ->
        val secureConversation by secureConversationViewModel
            .get(context, address)
            .collectAsStateWithLifecycle(null)

        var displayMode: SecureConversationType by remember{ mutableStateOf(SecureConversationType.REQUEST) }
        LaunchedEffect(secureConversation) {
            secureConversation?.let {
                isVerified = it.isVerified
                val scType = SecureConversationType.fromInt(it.type)
                if (scType == SecureConversationType.OOB_REQUIRED) {
                    secureConversationViewModel.getOobCodes(it)
                }
                if (
                    (scType == SecureConversationType.ACKNOWLEDGE ||
                    scType == SecureConversationType.OOB_REQUIRED) &&
                    !isVerified && !manualClose
                ) {
                    customConversationsViewModel.setTrigger(true)
                }
            }
            displayMode = SecureConversationType
                .fromInt(secureConversation?.type ?: SecureConversationType.REQUEST.value)
                ?: throw Exception("Invalid request type: ${secureConversation?.type}")
        }

        SecureRequestAcceptModal(
            address = address,
            subscriptionId = subscriptionId,
            show = showModal,
            isRequester = secureConversation?.isRequester == true,
            displayMode = displayMode,
            oobCodes = oobCodes,
            isVerified = isVerified,
            dismissCallback = {
                customConversationsViewModel.setTrigger(false)
                manualClose = true
            },
            simCardChanger = { sim ->
                customConversationsViewModel.setConversationSubscriptionId(sim.subscriptionId.toLong())
            },
            onRequestClickedCallback = {
                customConversationsViewModel.setTrigger(false)
                secureConversationViewModel.getRequest(
                    context,
                    address
                ) { request ->
                    conversationsViewModel.sendSms(
                        context = context,
                        text = "",
                        address = address,
                        subscriptionId = subscriptionId,
                        threadId = threadId,
                        data = request,
                    ) {}
                }
            },
            onAcknowledgeCallback = {
                customConversationsViewModel.setTrigger(false)
                secureConversationViewModel.getAcknowledgement(
                    context,
                    address
                ) { response ->
                    conversationsViewModel.sendSms(
                        context = context,
                        text = "",
                        address = address,
                        subscriptionId = subscriptionId,
                        threadId = threadId,
                        data = response,
                    ) {}
                }
            },
            onCancelCallback = {
                secureConversationViewModel.cancelRequest(
                    context,
                    address
                )
            },
            onOobScanned = {
                secureConversationViewModel.verifyOob(
                    context,
                    it,
                    secureConversation
                )
            },
            onOobMarkedAsVerified = {
                secureConversationViewModel.updateVerification(
                    context,
                    true,
                    secureConversation
                )
                customConversationsViewModel.setTrigger(false)
            },
            onCancelVerification = {
                secureConversationViewModel.updateVerification(
                    context,
                    false,
                    secureConversation
                )
            },
            onRemoveSecureTexting = {
                secureConversationViewModel.cancelRequest(
                    context,
                    address
                )
            }
        )
    }
}