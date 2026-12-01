package com.afkanerd.deku.DefaultSMS.ui.components

import android.content.Intent
import android.telephony.SubscriptionInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.afkanerd.deku.DefaultSMS.R
import com.afkanerd.smswithoutborders_libsmsmms.data.Addresses
import com.afkanerd.smswithoutborders_libsmsmms.extensions.context.retrieveContactName
import com.example.compose.AppTheme

@Composable
fun SecureConversationIncomingRequestView(
    address: Addresses,
    onCancelCallback: () -> Unit,
    onAgreeCallback: () -> Unit,
) {
    val context = LocalContext.current
    var contactName by remember{
        mutableStateOf( context.retrieveContactName(address.getAddress) ?: address.getFullE164Address)
    }

    val url = stringResource(
        R.string.conversations_secure_conversation_request_information_deku_encryption_link)
    val intent = remember{ Intent(Intent.ACTION_VIEW, url.toUri()) }

    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(
                com.afkanerd.deku.DefaultSMS.R.string.has_requested_to_secure_this_conversation,
                contactName
            ),
            textAlign = TextAlign.Center,
            fontSize = 20.sp,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        Text(
            text = stringResource(R.string
                .conversations_secure_conversation_request_information),
            textAlign = TextAlign.Center,
            fontSize = 16.sp,
            modifier = Modifier.padding(bottom = 24.dp)
        )

//        Spacer(Modifier.padding(16.dp))
//
//        SimCardLayout(subscriptionId, simCardChanger)
//
        Spacer(Modifier.padding(8.dp))

        Text(
            text = stringResource(
                R.string
                    .conversation_secure_popup_request_menu_description_subtext),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(4.dp)
        )

        Button(onClick = onAgreeCallback) {
            Text(stringResource(R.string.conversations_secure_conversation_request_agree))
        }

        Spacer(Modifier.padding(16.dp))
        Text(
            text = stringResource(R.string.canceling_would_not_send_an_sms),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.secondary
        )

        TextButton (
            onClick = onCancelCallback,
        ) {
            Text(
                stringResource(R.string.cancel_request),
                color = MaterialTheme.colorScheme.error
            )
        }

        TextButton (onClick={
            context.startActivity(intent)
        }) {
            Text(stringResource(R.string
                .conversations_secure_conversation_request_information_deku_encryption_read_more))
        }

    }
}


@Composable
fun SecureConversationIncomingRequestAcceptedView(
    address: Addresses,
    isRequester: Boolean,
    onCancelCallback: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.you_already_accepted_this_request),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom=16.dp),
        )

        val text = if( isRequester) {
            stringResource(
                R.string.has_accepted_your_requests_your_messages_would_be_encrypted_from_now_now_send_the_first_message_to_initiate_secure_messaging_on_their_end,
                address.getFullE164Address
            )
        }
        else {
            stringResource(
                R.string.once_you_receive_the_first_message_from_secure_communications_would_begin_cancelling_would_delete_all_the_encryption_details_would_know_not_you_canceled_until_you_send_them_a_message,
                address.getAddress,
                address
            )
        }
        Text(
            text = text,
            textAlign = TextAlign.Center,
        )
        
        Spacer(Modifier.padding(4.dp))

        Text(
            text = stringResource(
                R.string.cancelling_would_delete_all_the_encryption_details_would_know_not_you_canceled_until_you_send_them_a_message,
                address.getAddress
            ),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.secondary
        )

        Spacer(Modifier.padding(16.dp))

        Text(
            text = stringResource(R.string.canceling_would_not_send_an_sms),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.tertiary
        )

        Button (
            onClick = onCancelCallback,
            modifier = Modifier.padding(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colorResource(R.color.md_theme_error)
            )
        ) {
            Text(
                stringResource(R.string.cancel_request),
                color = colorResource(R.color.md_theme_onError)
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun SecureConversationRequestedView_preview() {
    val context = LocalContext.current
    val address = Addresses.build(context, "+123456789")

    AppTheme {
        SecureConversationIncomingRequestView(
            address = address,
            onCancelCallback = {}
        ) {}
    }
}

@Preview(showBackground = true)
@Composable
fun SecureConversationIncomingRequestAcceptedView_preview() {
    val context = LocalContext.current
    val address = Addresses.build(context, "+123456789")

    AppTheme {
        SecureConversationIncomingRequestAcceptedView(
            address = address,
            isRequester = true
        ) {}
    }
}

@Preview(showBackground = true)
@Composable
fun SecureConversationIncomingRequestAcceptedView_rec_preview() {
    val context = LocalContext.current
    val address = Addresses.build(context, "+123456789")

    AppTheme {
        SecureConversationIncomingRequestAcceptedView(
            address = address,
            isRequester = false
        ) {}
    }
}
