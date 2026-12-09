package com.afkanerd.deku.DefaultSMS.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Colors
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.afkanerd.deku.DefaultSMS.R
import com.afkanerd.deku.DefaultSMS.data.EncryptionUtils.Companion.generateQrBitmap
import com.example.compose.AppTheme
import java.security.SecureRandom
import kotlin.random.Random

@Composable
fun OobVerificationView(
    address: String,
    oobCodes: String,
    isVerified: Boolean,
    onClickQr: () -> Unit,
    onMarkAsVerified: () -> Unit,
    onCancelVerification: () -> Unit,
    onRemoveSecureTexting: () -> Unit,
) {
    val qrBitmap = remember(oobCodes) {
        generateQrBitmap(oobCodes, sizePx = 512)?.asImageBitmap()
    }
    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primary
        ) {
            Column(
                modifier = Modifier.padding(top = 30.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Card(
                    onClick = onClickQr,
                ) {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp),
                    ) {
                        if (qrBitmap == null) {
                            Image(
                                painterResource(R.drawable.dekusms_icon_default),
                                "",
                                modifier = Modifier.padding(8.dp)
                            )
                        } else {
                            Image(
                                bitmap = qrBitmap,
                                "",
                                modifier = Modifier.padding(8.dp)
                            )
                        }

                        Spacer(Modifier.size(8.dp))

                        Text(stringResource(R.string.tap_to_scan))
                    }
                }

                Spacer(Modifier.size(16.dp))
                HashGridCard(
                    oobCodes,
                    isVerified,
                    onMarkAsVerified,
                    onCancelVerification,
                )
            }
        }

        Text(
            stringResource(
                R.string.to_verify_end_to_end_encryption_with_compare_he_numbers_above_with_their_device_you_can_also_scan_the_code_on_their_device,
                address
            ),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(16.dp),
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.size(16.dp))

        Button(
            onClick = onRemoveSecureTexting,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error
            )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Image(
                    painterResource(R.drawable.ic_alert),
                    "",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.size(16.dp))
                Text(
                    stringResource(R.string.remove_secure_texting),
                    color = MaterialTheme.colorScheme.onError
                )
            }
        }
    }
}

private fun split60DigitsToGrid(digits60: String): List<List<String>> {
//    require(digits60.length == 60 && digits60.all { it.isDigit() }) {
//        "Input must be a 60-character numeric string"
//    }

    val rows = 3
    val cols = 4
    val cellSize = 5

    return digits60
        .chunked(cellSize)
        .chunked(cols)
        .take(rows)
}


@Composable
fun HashGridCard(
    digits60: String,
    isVerified: Boolean,
    onMarkAsVerified: () -> Unit,
    onCancelVerification: () -> Unit,
) {
    val grid = remember(digits60) { split60DigitsToGrid(digits60) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            grid.forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    row.forEach { cell ->
                        Box(
                            modifier = Modifier
                                .padding(vertical = 4.dp, horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = cell,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.size(16.dp))

            Button(
                onClick = if (isVerified) onCancelVerification else onMarkAsVerified,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    if (isVerified) stringResource(R.string.cancel_verification)
                    else stringResource(R.string.mark_as_verified),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun OobVerificationView_preview() {
    AppTheme {
        OobVerificationView(
            address = "User",
            isVerified = false,
            oobCodes = buildString(60) {
                repeat(60) {
                    append(Random.nextInt(10))
                }
            },
            onClickQr = {},
            onMarkAsVerified = {},
            onCancelVerification = {}
        ){}
    }
}

@Preview(showBackground = true)
@Composable
fun OobVerificationView_Verified_preview() {
    AppTheme {
        OobVerificationView(
            address = "User",
            isVerified = true,
            oobCodes = buildString(60) {
                repeat(60) {
                    append(Random.nextInt(10))
                }
            },
            onClickQr = {},
            onMarkAsVerified = {},
            onCancelVerification = {}
        ){}
    }
}
