package com.personalsmsorganizer.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteException
import android.os.Build
import android.telephony.TelephonyManager
import android.text.format.DateUtils
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personalsmsorganizer.backup.BackupManager
import com.personalsmsorganizer.core.MessageCategory
import com.personalsmsorganizer.core.IngestionSummary
import com.personalsmsorganizer.core.MessageRecord
import com.personalsmsorganizer.core.MessageTransport
import com.personalsmsorganizer.core.SenderRule
import com.personalsmsorganizer.data.MessageRepository
import com.personalsmsorganizer.data.OrganizerDatabase
import com.personalsmsorganizer.notify.OtpNotificationPublisher
import com.personalsmsorganizer.sms.SmsGateway
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONException
import java.io.IOException

private val filters = listOf(
    null to "Everything",
    MessageCategory.PERSONAL to "Personal",
    MessageCategory.TRANSACTIONS to "Money",
    MessageCategory.OTP to "Codes",
    MessageCategory.TRAVEL to "Travel",
    MessageCategory.OFFERS to "Offers",
    MessageCategory.SPAM to "Spam"
)
private const val OLD_OTP_RETENTION_MILLIS = 90L * 24 * 60 * 60 * 1000

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrganizerApp() {
    val context = LocalContext.current
    val database = remember(context) { OrganizerDatabase.create(context) }
    val repository = remember(database) { MessageRepository(database) }
    val smsGateway = remember(context, repository) { SmsGateway(context, repository) }
    val backupManager = remember(context, repository) {
        BackupManager(context.contentResolver, repository)
    }
    val otpNotifications = remember(context) { OtpNotificationPublisher(context) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var searchText by remember { mutableStateOf("") }
    val allMessagesFlow = remember(repository) { repository.observeMessages() }
    val searchFlow = remember(repository, searchText) { repository.searchMessages(searchText) }
    val messages by allMessagesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val searchResults by searchFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var hasReadPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasContactsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasReceivePermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasNotificationPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasPhoneStatePermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var isSyncing by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf<MessageCategory?>(null) }
    var searchVisible by remember { mutableStateOf(false) }
    var selectedMessage by remember { mutableStateOf<MessageRecord?>(null) }
    var showComposer by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pendingSend by remember { mutableStateOf<Pair<String, String>?>(null) }
    var syncSummary by remember { mutableStateOf<IngestionSummary?>(null) }
    var replyRecipient by remember { mutableStateOf("") }

    fun showError(message: String) {
        errorMessage = message
    }

    fun refreshInbox(showSummary: Boolean = false) {
        scope.launch {
            isSyncing = true
            try {
                val oldIds = repository.observeMessages().first().mapTo(mutableSetOf()) { it.id }
                val summary = smsGateway.refreshFromDevice()
                repository.archiveOldOtps(
                    System.currentTimeMillis() - OLD_OTP_RETENTION_MILLIS
                )
                if (showSummary) syncSummary = summary
                val currentMessages = repository.observeMessages().first()
                if (oldIds.isNotEmpty()) {
                    currentMessages
                        .asSequence()
                        .filterNot { it.id in oldIds }
                        .firstOrNull { it.category == MessageCategory.OTP }
                        ?.let(otpNotifications::notify)
                }
            } catch (exception: SecurityException) {
                showError(exception.message ?: "SMS permission is needed to sync your inbox.")
            } catch (exception: IllegalStateException) {
                showError(exception.message ?: "Could not read the SMS inbox.")
            } catch (exception: SQLiteException) {
                Log.e(TAG, "Could not sync SMS messages.", exception)
                showError("Could not sync SMS messages. Check SMS access and try again.")
            } finally {
                isSyncing = false
            }
        }
    }

    fun sendMessage(destination: String, body: String) {
        scope.launch {
            try {
                smsGateway.send(destination, body)
                showComposer = false
                replyRecipient = ""
                snackbarHostState.showSnackbar("Message handed to Android for delivery.")
            } catch (exception: SecurityException) {
                showError(exception.message ?: "SMS permission is needed to send a message.")
            } catch (exception: IllegalArgumentException) {
                showError(exception.message ?: "The message could not be sent.")
            } catch (exception: IllegalStateException) {
                showError(exception.message ?: "Could not send this message.")
            } catch (exception: UnsupportedOperationException) {
                showError(exception.message ?: "SMS sending is not available on this device.")
            }
        }
    }

    val readPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasReadPermission = granted
        if (!granted) showError("SMS access is needed to organize your inbox.")
    }
    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasContactsPermission = granted
        if (granted && hasReadPermission) refreshInbox()
        else if (!granted) showError("Contact access is optional; sender numbers will still be shown.")
    }
    val receivePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasReceivePermission = granted
        if (!granted) showError("Live SMS sorting is optional; you can still sync your inbox.")
    }
    val notificationsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        if (!granted) showError("OTP alerts are optional; you can still find codes in your inbox.")
    }
    val phoneStatePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPhoneStatePermission = granted
        if (!granted) showError("Call-aware OTP warnings are optional.")
    }
    val sendPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val message = pendingSend
        pendingSend = null
        if (granted && message != null) sendMessage(message.first, message.second)
        else if (!granted) showError("SMS permission is needed to send a message.")
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val count = backupManager.export(uri, messages)
                    snackbarHostState.showSnackbar("Saved a backup of $count messages.")
                } catch (exception: SecurityException) {
                    showError(exception.message ?: "The selected backup location is not available.")
                } catch (exception: IOException) {
                    showError(exception.message ?: "Could not save the backup.")
                } catch (exception: JSONException) {
                    showError(exception.message ?: "Could not encode the backup.")
                }
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    syncSummary = backupManager.import(uri)
                } catch (exception: SecurityException) {
                    showError(exception.message ?: "The selected backup file cannot be read.")
                } catch (exception: IOException) {
                    showError(exception.message ?: "Could not read the selected backup.")
                } catch (exception: JSONException) {
                    showError(exception.message ?: "This file is not a valid SMS organizer backup.")
                } catch (exception: IllegalArgumentException) {
                    showError(exception.message ?: "Could not import this backup.")
                } catch (exception: SQLiteException) {
                    showError(exception.message ?: "Could not save imported messages.")
                }
            }
        }
    }

    LaunchedEffect(hasReadPermission) {
        if (hasReadPermission) refreshInbox()
    }
    LaunchedEffect(errorMessage) {
        val message = errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        errorMessage = null
    }

    val visibleMessages = remember(messages, searchResults, selectedFilter, searchText) {
        (if (searchText.isBlank()) messages else searchResults)
            .filter { selectedFilter == null || it.category == selectedFilter }
            .groupBy(MessageRecord::address)
            .values
            .map { conversation -> conversation.maxBy(MessageRecord::timestamp) }
            .sortedByDescending(MessageRecord::timestamp)
    }
    val cellularCallActive = isCellularCallActive(context, hasPhoneStatePermission)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Personal SMS organizer", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Your messages, gently sorted",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { searchVisible = !searchVisible }) {
                        Icon(Icons.Default.Search, contentDescription = "Search messages")
                    }
                    IconButton(
                        onClick = { refreshInbox(showSummary = true) },
                        enabled = hasReadPermission && !isSyncing
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Sync messages")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (hasReadPermission) {
                ExtendedFloatingActionButton(
                    onClick = { showComposer = true },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("New message") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = 8.dp,
                        pressedElevation = 12.dp
                    )
                )
            }
        }
    ) { padding ->
        if (!hasReadPermission) {
            PermissionWelcome(
                modifier = Modifier.padding(padding),
                onGrantPermission = {
                    readPermissionLauncher.launch(Manifest.permission.READ_SMS)
                }
            )
        } else {
            InboxContent(
                modifier = Modifier.padding(padding),
                messages = visibleMessages,
                selectedFilter = selectedFilter,
                onSelectFilter = { selectedFilter = it },
                searchVisible = searchVisible,
                searchText = searchText,
                onSearchTextChange = { searchText = it },
                isSyncing = isSyncing,
                isCellularCallActive = cellularCallActive,
                hasMessages = messages.isNotEmpty(),
                onOpenMessage = { selectedMessage = it },
                onExport = { exportLauncher.launch("personal-sms-backup.json") },
                onImport = { importLauncher.launch(arrayOf("application/json", "text/*")) },
                showContactsAction = !hasContactsPermission,
                onEnableContactNames = {
                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                },
                showReceiveAction = !hasReceivePermission,
                onEnableIncomingMessages = {
                    receivePermissionLauncher.launch(Manifest.permission.RECEIVE_SMS)
                },
                showNotificationAction = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !hasNotificationPermission,
                onEnableNotifications = {
                    notificationsPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
                showPhoneStateAction = !hasPhoneStatePermission,
                onEnableCallWarnings = {
                    phoneStatePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                }
            )
        }
    }

    selectedMessage?.let { message ->
        MessageDetailsDialog(
            message = message,
            isCellularCallActive = cellularCallActive,
            onDismiss = { selectedMessage = null },
            onSetRule = { category, blocked ->
                scope.launch {
                    try {
                        repository.setSenderRule(
                            SenderRule(message.threadId, category, blocked)
                        )
                        selectedMessage = null
                    } catch (exception: SQLiteException) {
                        showError(exception.message ?: "Could not save this sender rule.")
                    }
                }
            },
            onArchive = {
                scope.launch {
                    try {
                        repository.archiveMessage(message.id)
                        selectedMessage = null
                        snackbarHostState.showSnackbar("Archived in this organizer. The phone copy is unchanged.")
                    } catch (exception: SQLiteException) {
                        showError(exception.message ?: "Could not archive this message.")
                    }
                }
            },
            onRemove = {
                scope.launch {
                    try {
                        repository.deleteFromOrganizer(message.id)
                        selectedMessage = null
                        snackbarHostState.showSnackbar("Removed from this organizer. The phone copy is unchanged.")
                    } catch (exception: SQLiteException) {
                        showError(exception.message ?: "Could not remove this message.")
                    }
                }
            },
            onReply = {
                replyRecipient = message.address
                selectedMessage = null
                showComposer = true
            }
        )
    }

    syncSummary?.let { summary ->
        IngestionSummaryDialog(summary = summary, onDismiss = { syncSummary = null })
    }

    if (showComposer) {
        ComposeMessageDialog(
            initialRecipient = replyRecipient,
            onDismiss = { showComposer = false },
            onSend = { destination, body ->
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    sendMessage(destination, body)
                } else {
                    pendingSend = destination to body
                    sendPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                }
            }
        )
    }
}

private const val TAG = "OrganizerApp"

@Composable
private fun PermissionWelcome(
    modifier: Modifier = Modifier,
    onGrantPermission: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(72.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Inbox,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("A little more order.\nA lot more calm.", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(12.dp))
        Text(
            "Bring your SMS into one private, searchable inbox. Codes, bookings, and money updates are sorted on this device.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(24.dp)
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Private by design", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Messages stay on your phone. The app does not need internet access.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onGrantPermission,
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 14.dp,
                    shape = RoundedCornerShape(18.dp),
                    ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
                ),
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = 3.dp,
                pressedElevation = 8.dp
            )
        ) {
            Text("Connect my SMS inbox")
        }
        Text(
            "You can revoke SMS access any time in Android settings.",
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 12.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun InboxContent(
    modifier: Modifier,
    messages: List<MessageRecord>,
    selectedFilter: MessageCategory?,
    onSelectFilter: (MessageCategory?) -> Unit,
    searchVisible: Boolean,
    searchText: String,
    onSearchTextChange: (String) -> Unit,
    isSyncing: Boolean,
    isCellularCallActive: Boolean,
    hasMessages: Boolean,
    onOpenMessage: (MessageRecord) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    showContactsAction: Boolean,
    onEnableContactNames: () -> Unit,
    showReceiveAction: Boolean,
    onEnableIncomingMessages: () -> Unit,
    showNotificationAction: Boolean,
    onEnableNotifications: () -> Unit,
    showPhoneStateAction: Boolean,
    onEnableCallWarnings: () -> Unit
) {
    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Your inbox", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        if (isSyncing) "Taking a fresh look…" else "${messages.size} conversations",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = onImport) {
                        Icon(Icons.Default.Download, contentDescription = "Import backup")
                    }
                    IconButton(onClick = onExport) {
                        Icon(Icons.Default.UploadFile, contentDescription = "Export backup")
                    }
                }
            }
            if (searchVisible) {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = searchText,
                    onValueChange = onSearchTextChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Search messages") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    shape = RoundedCornerShape(20.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filters.forEach { (category, label) ->
                    FilterChip(
                        selected = selectedFilter == category,
                        onClick = { onSelectFilter(category) },
                        label = { Text(label) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            if (showContactsAction) {
                AssistChip(
                    onClick = onEnableContactNames,
                    label = { Text("Add names from contacts (optional)") },
                    leadingIcon = {
                        Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
                Spacer(Modifier.height(8.dp))
            }
            if (showReceiveAction) {
                AssistChip(
                    onClick = onEnableIncomingMessages,
                    label = { Text("Sort new SMS as they arrive (optional)") },
                    leadingIcon = {
                        Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
                Spacer(Modifier.height(8.dp))
            }
            if (showNotificationAction) {
                AssistChip(
                    onClick = onEnableNotifications,
                    label = { Text("Turn on OTP alerts (optional)") },
                    leadingIcon = {
                        Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
                Spacer(Modifier.height(8.dp))
            }
            if (showPhoneStateAction) {
                AssistChip(
                    onClick = onEnableCallWarnings,
                    label = { Text("Enable call-aware OTP warnings (optional)") },
                    leadingIcon = {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
                Spacer(Modifier.height(8.dp))
            }
            RcsInfoCard()
        }

        if (isSyncing && messages.isEmpty()) {
            LoadingState(modifier = Modifier.weight(1f))
        } else if (messages.isEmpty()) {
            EmptyState(
                modifier = Modifier.weight(1f),
                title = if (hasMessages) "Nothing in this collection" else "Your inbox is ready",
                subtitle = if (hasMessages) {
                    "Try a different filter or search."
                } else {
                    "New messages from your phone will appear here after syncing."
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = MessageRecord::id) { message ->
                    ConversationCard(
                        message = message,
                        isCellularCallActive = isCellularCallActive,
                        onClick = { onOpenMessage(message) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RcsInfoCard() {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("RCS-ready architecture", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Live RCS messages need a carrier/OEM provider; Android does not expose them to ordinary apps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
    }
}

@Composable
private fun ConversationCard(
    message: MessageRecord,
    isCellularCallActive: Boolean,
    onClick: () -> Unit
) {
    val category = message.category
    val displayName = message.contactName?.takeIf(String::isNotBlank) ?: message.address
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (message.isRead) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        displayName.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        displayName,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (message.isRead) FontWeight.Medium else FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        DateUtils.getRelativeTimeSpanString(
                            message.timestamp,
                            System.currentTimeMillis(),
                            DateUtils.MINUTE_IN_MILLIS
                        ).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (isCellularCallActive && message.otp != null) {
                        "Don't share this OTP"
                    } else {
                        message.body
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    CategoryPill(category)
                    if (message.transport != MessageTransport.SMS) {
                        TransportPill(message.transport)
                    }
                }
            }
            if (!message.isRead) {
                Spacer(Modifier.width(8.dp))
                Surface(
                    modifier = Modifier.size(8.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary
                ) {}
            }
        }
    }
}

@Composable
private fun TransportPill(transport: MessageTransport) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.tertiaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.ChatBubbleOutline,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.tertiary
            )
            Spacer(Modifier.width(5.dp))
            Text(transport.name, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun CategoryPill(category: MessageCategory) {
    val label = when (category) {
        MessageCategory.PERSONAL -> "Personal"
        MessageCategory.TRANSACTIONS -> "Money"
        MessageCategory.OTP -> "Code"
        MessageCategory.TRAVEL -> "Travel"
        MessageCategory.OFFERS -> "Offer"
        MessageCategory.SPAM -> "Review"
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

@Composable
private fun LoadingState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier.size(76.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.size(34.dp),
                    strokeWidth = 3.dp
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("Tidying up your inbox", style = MaterialTheme.typography.titleMedium)
        Text("Your messages never leave this device.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier, title: String, subtitle: String) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier.size(72.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Inbox, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MessageDetailsDialog(
    message: MessageRecord,
    isCellularCallActive: Boolean,
    onDismiss: () -> Unit,
    onSetRule: (MessageCategory?, Boolean) -> Unit,
    onArchive: () -> Unit,
    onRemove: () -> Unit,
    onReply: () -> Unit
) {
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(message.contactName?.takeIf(String::isNotBlank) ?: message.address) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    DateUtils.getRelativeTimeSpanString(
                        message.timestamp,
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS
                    ).toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                if (isCellularCallActive && message.otp != null) {
                    Text(
                        "Don't share this OTP. Message content is hidden while you're on a cellular call.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(message.body, style = MaterialTheme.typography.bodyLarge)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "${message.category.name.lowercase().replaceFirstChar(Char::uppercase)} · ${message.transport.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (message.warningReasons.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (message.scamLevel == com.personalsmsorganizer.core.ScamLevel.RED) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.tertiaryContainer
                            }
                        )
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                if (message.scamLevel == com.personalsmsorganizer.core.ScamLevel.RED) {
                                    "Possible scam"
                                } else {
                                    "Be careful"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                            message.warningReasons.forEach { reason ->
                                Text(reason, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                if (message.otp != null && !isCellularCallActive) {
                    Row {
                        TextButton(onClick = {
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("Verification code", message.otp))
                        }) {
                            Text("Copy OTP")
                        }
                        TextButton(onClick = onReply) {
                            Text("Reply")
                        }
                    }
                }
                if (message.category == MessageCategory.OTP && !message.isArchived) {
                    TextButton(onClick = onArchive) { Text("Archive this code") }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { categoryMenuExpanded = true }) {
                    Text(if (message.categoryOverride == null) "Choose a category" else "Change category")
                }
                DropdownMenu(
                    expanded = categoryMenuExpanded,
                    onDismissRequest = { categoryMenuExpanded = false }
                ) {
                    MessageCategory.entries.forEach { category ->
                        DropdownMenuItem(
                            text = { Text(category.name.lowercase().replaceFirstChar(Char::uppercase)) },
                            onClick = {
                                categoryMenuExpanded = false
                                onSetRule(category, message.isSenderBlocked)
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Clear custom category") },
                        onClick = {
                            categoryMenuExpanded = false
                            onSetRule(null, message.isSenderBlocked)
                        }
                    )
                }
                TextButton(
                    onClick = { onSetRule(message.categoryOverride, !message.isSenderBlocked) }
                ) {
                    Text(if (message.isSenderBlocked) "Unblock sender" else "Block sender")
                }
                TextButton(onClick = onRemove) {
                    Text("Remove from organizer")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

private fun isCellularCallActive(
    context: android.content.Context,
    hasPhoneStatePermission: Boolean
): Boolean {
    if (!hasPhoneStatePermission) return false
    return context.getSystemService(TelephonyManager::class.java)?.callState ==
        TelephonyManager.CALL_STATE_OFFHOOK
}

@Composable
private fun IngestionSummaryDialog(
    summary: IngestionSummary,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Inbox check complete") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Read: ${summary.read}")
                Text("Added: ${summary.added}")
                Text("Skipped (duplicate or previously removed): ${summary.skipped}")
                Text("Errors: ${summary.errors}")
                summary.errorDetails.forEach { detail ->
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Text(
                    "Each message was checked by its ID and fingerprint.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun ComposeMessageDialog(
    initialRecipient: String,
    onDismiss: () -> Unit,
    onSend: (destination: String, body: String) -> Unit
) {
    var destination by remember(initialRecipient) { mutableStateOf(initialRecipient) }
    var body by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("A note to someone") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = destination,
                    onValueChange = { destination = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Phone number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Message") },
                    minLines = 3,
                    maxLines = 6
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSend(destination.trim(), body.trim()) },
                enabled = destination.isNotBlank() && body.isNotBlank()
            ) {
                Text("Send")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
