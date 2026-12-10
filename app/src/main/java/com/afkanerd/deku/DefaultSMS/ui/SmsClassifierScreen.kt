package com.afkanerd.deku.DefaultSMS.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.afkanerd.deku.DefaultSMS.R
import com.afkanerd.deku.DefaultSMS.data.ClassifiedSms
import com.afkanerd.deku.DefaultSMS.data.SmsInboxRepository
import com.afkanerd.deku.DefaultSMS.data.SmsMessageCategory
import com.afkanerd.deku.DefaultSMS.data.SmsPageKey
import com.afkanerd.deku.ClassifierInboxScreen
import com.afkanerd.deku.ClassifierOtpScreen
import com.afkanerd.deku.ClassifierSpamScreen
import com.afkanerd.smswithoutborders_libsmsmms.ui.navigation.ComposeNewMessageScreenNav
import com.afkanerd.smswithoutborders_libsmsmms.ui.navigation.ConversationsScreenNav
import com.afkanerd.smswithoutborders_libsmsmms.ui.navigation.HomeScreenNav
import com.afkanerd.smswithoutborders_libsmsmms.ui.navigation.SettingsScreenNav
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ClassifierBottomTab {
    INBOX,
    OTP,
    SPAM,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmsClassifierScreen(
    navController: NavHostController,
    initialCategory: SmsMessageCategory,
    selectedTab: ClassifierBottomTab,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var messages by remember { mutableStateOf<List<ClassifiedSms>>(emptyList()) }
    var nextKey by remember { mutableStateOf<SmsPageKey?>(null) }
    var hasMore by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var loadingOlder by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadMoreError by remember { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }

    suspend fun loadFirstPage() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            error = context.getString(R.string.sms_classifier_permission_required)
            messages = emptyList()
            return
        }

        loading = true
        error = null
        try {
            val page = withContext(Dispatchers.IO) {
                SmsInboxRepository.loadPage(context)
            }
            messages = page.messages
            nextKey = page.nextKey
            hasMore = page.hasMore
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: SecurityException) {
            error = context.getString(R.string.sms_classifier_permission_required)
        } catch (exception: Exception) {
            error = context.getString(
                R.string.sms_classifier_query_failed,
                exception.localizedMessage ?: exception.javaClass.simpleName,
            )
        } finally {
            loading = false
        }
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            loadFirstPage()
            awaitCancellation()
        }
    }

    val visibleMessages = remember(messages, selectedCategory, searchQuery) {
        val query = searchQuery.trim()
        messages.filter { message ->
            (selectedCategory == SmsMessageCategory.ALL ||
                message.classification.category == selectedCategory) &&
                (query.isEmpty() ||
                    message.address.contains(query, ignoreCase = true) ||
                    message.body.contains(query, ignoreCase = true))
        }
    }

    val title = when (selectedTab) {
        ClassifierBottomTab.INBOX -> stringResource(R.string.sms_classifier_title)
        ClassifierBottomTab.OTP -> stringResource(R.string.sms_classifier_otps)
        ClassifierBottomTab.SPAM -> stringResource(R.string.sms_classifier_spam_alerts)
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(title) },
                actions = {
                    IconButton(onClick = { navController.navigate(ComposeNewMessageScreenNav()) }) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.sms_classifier_new_message),
                        )
                    }
                    IconButton(onClick = { navController.navigate(HomeScreenNav()) }) {
                        Icon(
                            imageVector = Icons.Outlined.Inbox,
                            contentDescription = stringResource(R.string.sms_classifier_threads),
                        )
                    }
                },
            )
        },
        bottomBar = {
            SmsClassifierBottomNavigation(navController, selectedTab)
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                singleLine = true,
                label = { Text(stringResource(R.string.sms_classifier_search)) },
            )

            if (selectedTab == ClassifierBottomTab.INBOX) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CategoryChip(SmsMessageCategory.ALL, selectedCategory) {
                        selectedCategory = it
                    }
                    CategoryChip(SmsMessageCategory.OTP, selectedCategory) {
                        selectedCategory = it
                    }
                    CategoryChip(SmsMessageCategory.REGULAR, selectedCategory) {
                        selectedCategory = it
                    }
                    CategoryChip(SmsMessageCategory.SPAM, selectedCategory) {
                        selectedCategory = it
                    }
                }
            } else {
                Text(
                    text = if (selectedTab == ClassifierBottomTab.OTP) {
                        stringResource(R.string.sms_classifier_otp_subtitle)
                    } else {
                        stringResource(R.string.sms_classifier_spam_subtitle)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }

            when {
                error != null -> Text(
                    text = error.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(20.dp),
                )
                loading && messages.isEmpty() -> CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(32.dp),
                )
                else -> LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (visibleMessages.isEmpty()) {
                        item {
                            Text(
                                text = if (messages.isEmpty()) {
                                    stringResource(R.string.sms_classifier_no_messages)
                                } else {
                                    stringResource(R.string.sms_classifier_no_search_results)
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                            )
                        }
                    }

                    if (loadMoreError != null) {
                        item {
                            Text(
                                text = loadMoreError.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }

                    items(visibleMessages, key = { it.id }) { message ->
                        ClassifiedSmsCard(
                            message = message,
                            compactOtp = selectedTab != ClassifierBottomTab.OTP,
                            onOpen = {
                                navController.navigate(
                                    ConversationsScreenNav(
                                        address = message.address,
                                        threadId = message.threadId.toInt(),
                                    ),
                                )
                            },
                            onCopy = { code -> copyOtp(context, code) },
                        )
                    }

                    if (loadingOlder) {
                        item {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(16.dp),
                            )
                        }
                    } else if (hasMore && nextKey != null) {
                        item {
                            Button(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val key = nextKey ?: return@Button
                                    scope.launch {
                                        loadingOlder = true
                                        loadMoreError = null
                                        try {
                                            val page = withContext(Dispatchers.IO) {
                                                SmsInboxRepository.loadPage(context, key)
                                            }
                                            messages = messages + page.messages
                                            nextKey = page.nextKey
                                            hasMore = page.hasMore
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (exception: Exception) {
                                            loadMoreError = context.getString(
                                                R.string.sms_classifier_query_failed,
                                                exception.localizedMessage
                                                    ?: exception.javaClass.simpleName,
                                            )
                                        } finally {
                                            loadingOlder = false
                                        }
                                    }
                                },
                            ) {
                                Text(stringResource(R.string.sms_classifier_load_older))
                            }
                        }
                    }

                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(
    category: SmsMessageCategory,
    selected: SmsMessageCategory,
    onSelected: (SmsMessageCategory) -> Unit,
) {
    val label = when (category) {
        SmsMessageCategory.ALL -> stringResource(R.string.sms_classifier_all)
        SmsMessageCategory.OTP -> stringResource(R.string.sms_classifier_otps)
        SmsMessageCategory.REGULAR -> stringResource(R.string.sms_classifier_regular)
        SmsMessageCategory.SPAM -> stringResource(R.string.sms_classifier_spam)
    }
    FilterChip(
        selected = selected == category,
        onClick = { onSelected(category) },
        label = { Text(label) },
    )
}

@Composable
private fun ClassifiedSmsCard(
    message: ClassifiedSms,
    compactOtp: Boolean,
    onOpen: () -> Unit,
    onCopy: (String) -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message.address.ifBlank {
                        stringResource(R.string.sms_classifier_unknown_sender)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = DateUtils.getRelativeTimeSpanString(
                        message.date,
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS,
                    ).toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!message.isRead) {
                Text(
                    text = stringResource(R.string.sms_classifier_unread),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            when (message.classification.category) {
                SmsMessageCategory.OTP -> {
                    if (compactOtp) {
                        Text(
                            text = message.body,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = message.classification.otpCode.orEmpty(),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 2.sp,
                            )
                            Button(
                                onClick = {
                                    message.classification.otpCode?.let(onCopy)
                                },
                                contentPadding = PaddingValues(
                                    horizontal = 14.dp,
                                    vertical = 4.dp,
                                ),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = androidx.compose.ui.graphics.Color(0xFF4A90E2),
                                ),
                            ) {
                                Text(stringResource(R.string.sms_classifier_copy_otp))
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.sms_classifier_otp_label),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = message.classification.otpCode.orEmpty(),
                            modifier = Modifier.padding(vertical = 8.dp),
                            fontSize = 38.sp,
                            letterSpacing = 4.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.sms_classifier_never_share),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = message.body,
                            modifier = Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Button(
                            onClick = {
                                message.classification.otpCode?.let(onCopy)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = androidx.compose.ui.graphics.Color(0xFF4A90E2),
                            ),
                        ) {
                            Text(stringResource(R.string.sms_classifier_copy_otp))
                        }
                    }
                }
                SmsMessageCategory.SPAM -> {
                    Text(
                        text = stringResource(R.string.sms_classifier_potential_spam),
                        modifier = Modifier.padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = message.body,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                else -> Text(
                    text = message.body,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }

        }
    }
}

@Composable
fun SmsClassifierBottomNavigation(
    navController: NavHostController,
    selectedTab: ClassifierBottomTab,
) {
    NavigationBar {
        NavigationBarItem(
            selected = selectedTab == ClassifierBottomTab.INBOX,
            onClick = { navController.navigate(ClassifierInboxScreen) },
            icon = {
                Icon(
                    Icons.Outlined.Inbox,
                    contentDescription = stringResource(R.string.sms_classifier_title),
                )
            },
            label = { Text(stringResource(R.string.sms_classifier_title)) },
        )
        NavigationBarItem(
            selected = selectedTab == ClassifierBottomTab.OTP,
            onClick = { navController.navigate(ClassifierOtpScreen) },
            icon = {
                Icon(
                    Icons.Outlined.Key,
                    contentDescription = stringResource(R.string.sms_classifier_otps),
                )
            },
            label = { Text(stringResource(R.string.sms_classifier_otps)) },
        )
        NavigationBarItem(
            selected = selectedTab == ClassifierBottomTab.SPAM,
            onClick = { navController.navigate(ClassifierSpamScreen) },
            icon = {
                Icon(
                    Icons.Outlined.Report,
                    contentDescription = stringResource(R.string.sms_classifier_spam_alerts),
                )
            },
            label = { Text(stringResource(R.string.sms_classifier_spam_alerts)) },
        )
        NavigationBarItem(
            selected = false,
            onClick = { navController.navigate(SettingsScreenNav) },
            icon = {
                Icon(
                    Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.sms_classifier_settings),
                )
            },
            label = { Text(stringResource(R.string.sms_classifier_settings)) },
        )
    }
}

private fun copyOtp(context: Context, code: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("OTP", code))
    Toast.makeText(context, R.string.sms_classifier_copied, Toast.LENGTH_SHORT).show()
}
