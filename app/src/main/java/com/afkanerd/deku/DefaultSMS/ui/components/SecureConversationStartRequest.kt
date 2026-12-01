package com.afkanerd.deku.DefaultSMS.ui.components

import android.R.attr.fontWeight
import android.telephony.SubscriptionInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.room.util.TableInfo
import com.afkanerd.lib_smsmms_android.R
import com.example.compose.AppTheme
import kotlinx.coroutines.launch

@Composable
fun SecureConversationStartRequestView(
    subscriptionId: Long,
    simCardChanger: (SubscriptionInfo) -> Unit,
    onAcceptCallback: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.secure_request),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom=16.dp),
        )

        Text(
            text = stringResource(
                R.string
                    .conversation_secure_popup_request_menu_description),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.padding(16.dp))
        SimCardLayout(subscriptionId, simCardChanger)
        Spacer(Modifier.padding(8.dp))

        Text(
            text = stringResource(
                R.string
                    .conversation_secure_popup_request_menu_description_subtext),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding()
        )

        Button (onClick = onAcceptCallback, modifier = Modifier.padding(16.dp)) {
            Text(stringResource(R.string.request))
        }
    }
}


@Composable
fun SecureConversationAlreadyRequestedView(
    onCancelCallback: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.secure_request),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom=16.dp),
        )

        Text(
            text = stringResource(com.afkanerd.deku.DefaultSMS.R.string.you_have_a_pending_request_with_this_contact_you_can_choose_to_cancel_this_request_and_send_another_later),
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.padding(16.dp))

        Text(
            text = stringResource(com.afkanerd.deku.DefaultSMS.R.string.canceling_would_not_send_an_sms),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding()
        )

        Button (
            onClick = onCancelCallback,
            modifier = Modifier.padding(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colorResource(R.color.md_theme_error)
            )
        ) {
            Text(
                stringResource(com.afkanerd.deku.DefaultSMS.R.string.cancel_request),
                color = colorResource(R.color.md_theme_onError)
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun SecureConversationStartRequestView_preview() {
    AppTheme {
        SecureConversationStartRequestView(
            subscriptionId =  -1,
            simCardChanger = {}
        ) {}
    }
}

@Preview(showBackground = true)
@Composable
fun SecureConversationAlreadyRequestedView_preview() {
    AppTheme {
        SecureConversationAlreadyRequestedView {}
    }
}
