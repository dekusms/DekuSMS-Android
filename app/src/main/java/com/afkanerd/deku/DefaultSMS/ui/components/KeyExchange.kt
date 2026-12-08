package com.afkanerd.deku.DefaultSMS.ui.components

import android.provider.Telephony
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afkanerd.deku.DefaultSMS.R
import com.afkanerd.deku.DefaultSMS.data.EncryptionUtils
import com.afkanerd.deku.DefaultSMS.data.models.SecureConversationType
import com.afkanerd.deku.DefaultSMS.ui.viewModels.SecureConversationViewModel
import com.afkanerd.smswithoutborders_libsmsmms.data.Addresses
import com.afkanerd.smswithoutborders_libsmsmms.data.SmsMmsNatives
import com.afkanerd.smswithoutborders_libsmsmms.data.entities.Conversations
import com.example.compose.AppTheme

@Composable
fun ConversationIsKey(
    conversation: Conversations,
    secureConversationViewModel: SecureConversationViewModel
) {
    val address = conversation.sms?.address ?: return
    val data = conversation.sms_data ?: return

    val context = LocalContext.current

    val requestType by secureConversationViewModel.requestType.collectAsStateWithLifecycle()
    LaunchedEffect(conversation) {
        secureConversationViewModel.getRequestType(
            context,
            conversation.id,
            Addresses.build(context, address),
            data
        )
    }

//    val secureConversation by secureConversationViewModel
//        .get(context, Addresses.build(context, address))
//        .collectAsStateWithLifecycle(null)

    requestType?.let { requestType ->
        Column(
            modifier = Modifier
                .fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text= "-- ${
                    when(requestType[conversation.id]) {
                        EncryptionUtils.Handshake.REQUEST_TYPE.ACKNOWLEDGE -> {
                            when (conversation.sms!!.type) {
                                Telephony.Sms.MESSAGE_TYPE_INBOX -> stringResource(R.string.secure_communications_accepted)
                                else -> stringResource(R.string.secure_communications_accepted_and_sent)
                            }
                        }

                        EncryptionUtils.Handshake.REQUEST_TYPE.REQUEST -> {
                            when (conversation.sms!!.type) {
                                Telephony.Sms.MESSAGE_TYPE_INBOX -> stringResource(R.string.secure_message_requested)
                                else -> stringResource(R.string.secure_communication_requested)
                            }
                        }

                        null -> ""
                    }
                } --",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(24.dp),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun KeyExchangeType_received_Preview() {
    AppTheme {
        val conversation = Conversations(sms = SmsMmsNatives.Sms(
            thread_id = 1,
            address = "+123456789",
            date = System.currentTimeMillis(),
            date_sent = System.currentTimeMillis(),
            read = 1,
            status = 1,
            type = 1,
            body = "",
            sub_id = -1
        ))
        ConversationIsKey(conversation, remember { SecureConversationViewModel() })
    }
}