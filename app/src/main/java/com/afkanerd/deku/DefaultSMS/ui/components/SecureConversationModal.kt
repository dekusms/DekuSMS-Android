package com.afkanerd.deku.DefaultSMS.ui.components

import android.app.ProgressDialog.show
import android.content.Intent
import android.telephony.SubscriptionInfo
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afkanerd.lib_smsmms_android.R
import androidx.core.net.toUri
import com.afkanerd.deku.DefaultSMS.data.EncryptionUtils
import com.afkanerd.deku.DefaultSMS.data.models.SecureConversation
import com.afkanerd.deku.DefaultSMS.data.models.SecureConversationType
import com.afkanerd.smswithoutborders_libsmsmms.data.Addresses
import com.afkanerd.smswithoutborders_libsmsmms.extensions.context.getSimCardInformation
import com.afkanerd.smswithoutborders_libsmsmms.extensions.context.getSubscriptionBitmap
import com.afkanerd.smswithoutborders_libsmsmms.extensions.context.getSubscriptionName
import com.afkanerd.smswithoutborders_libsmsmms.extensions.context.isDualSim
import com.afkanerd.smswithoutborders_libsmsmms.extensions.context.retrieveContactName
import com.afkanerd.smswithoutborders_libsmsmms.ui.components.SimChooser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterialApi::class)
@Composable
fun SecureRequestAcceptModal(
    address: Addresses,
    subscriptionId: Long,
    show: Boolean,
    isRequester: Boolean,
    displayMode: SecureConversationType,
    isVerified: Boolean,
    oobCodes: String? = null,
    dismissCallback: (() -> Unit)? = {},
    simCardChanger: (SubscriptionInfo) -> Unit = {},
    onRequestClickedCallback: () -> Unit,
    onAcknowledgeCallback: () -> Unit,
    onCancelCallback: () -> Unit,
    onOobMarkedAsVerified: () -> Unit,
    onOobScanned: (String) -> Unit,
    onCancelVerification: () -> Unit,
    onRemoveSecureTexting: () -> Unit
) {
    val state = rememberModalBottomSheetState(
        skipPartiallyExpanded = true // Forces the sheet to render fully open
    )

    val scope = rememberCoroutineScope()

    var showQrCode by remember{ mutableStateOf(false) }

    if (show) {
        ModalBottomSheet(
            onDismissRequest = {
                dismissCallback?.invoke()
            },
            sheetState = state,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {

                if (showQrCode) {
                    QrScannerScreen(
                        onBackNavigationCallback = { showQrCode = false },
                        onScanCallback = onOobScanned
                    )
                } else {
                    when(displayMode) {
                        SecureConversationType.REQUESTED -> {
                            SecureConversationAlreadyRequestedView {
                                scope.launch { state.hide() }
                                onCancelCallback()
                            }
                        }
                        SecureConversationType.ACKNOWLEDGE -> {
                            SecureConversationIncomingRequestView(
                                address = address,
                                onCancelCallback = onCancelCallback
                            ) {
                                scope.launch { state.hide() }
                                onAcknowledgeCallback()
                            }
                        }
                        SecureConversationType.OOB_REQUIRED -> {
                            OobVerificationView(
                                address = address.getFullE164Address,
                                oobCodes = oobCodes ?: throw Exception("No OOB codes"),
                                isVerified = isVerified,
                                onClickQr = { showQrCode = true },
                                onMarkAsVerified = onOobMarkedAsVerified,
                                onCancelVerification = onCancelVerification,
                                onRemoveSecureTexting = onRemoveSecureTexting
                            )
                        }
                        SecureConversationType.ACKNOWLEDGED -> {
                            SecureConversationIncomingRequestAcceptedView(
                                address = address,
                                isRequester = isRequester
                            ) {
                                scope.launch { state.hide() }
                                onCancelCallback()
                            }
                        }
                        else -> {
                            SecureConversationStartRequestView(
                                subscriptionId = subscriptionId,
                                simCardChanger = simCardChanger
                            ) {
                                scope.launch { state.hide() }
                                onRequestClickedCallback()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SimCardLayout(
    subscriptionId: Long,
    simCardChanger: (SubscriptionInfo) -> Unit
) {
    val context = LocalContext.current
    val inPreviewMode = LocalInspectionMode.current
    val simCardsInfo = if(inPreviewMode) listOf() else context.getSimCardInformation()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if(LocalInspectionMode.current || context.isDualSim()) {
            simCardsInfo?.forEach { simInfo ->
                IconButton(onClick = {
                    simCardChanger(simInfo)
                }) {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = (if(simInfo.subscriptionId
                            == subscriptionId.toInt())
                            Modifier.background(MaterialTheme
                                .colorScheme.onPrimary) else Modifier)
                            .padding(8.dp)
                    ) {
                        if(LocalInspectionMode.current) {
                            Icon(
                                Icons.Outlined.SimCard,
                                "Simcard information",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        } else {
                            context.getSubscriptionBitmap(
                                simInfo.subscriptionId)
                                ?.asImageBitmap()?.let { image ->
                                    Image(
                                        image,
                                        stringResource(
                                            R.string.choose_sim_card),
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                        }
                        Spacer(Modifier.padding(8.dp))
                        Text(
                            if(inPreviewMode) "Unknown" else
                                simInfo.carrierName.toString(),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

