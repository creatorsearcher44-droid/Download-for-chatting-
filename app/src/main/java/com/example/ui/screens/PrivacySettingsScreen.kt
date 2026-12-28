package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.AccountPrivacySettings
import com.example.data.Chat
import com.example.data.DisappearingOption
import com.example.data.OnlineAudience
import com.example.data.PinCrypto
import com.example.data.PrivacyAudience
import com.example.data.PrivacyLockSettings
import com.example.data.StatusPrivacySettings
import com.example.data.UserProfile

private enum class PrivacyFieldTarget(val title: String, val subtitle: String) {
    LAST_SEEN("Last seen and online", "Who can see my last seen"),
    PHOTO("Profile picture", "Who can see my profile picture"),
    ABOUT("About", "Who can see my About and short note"),
    LINKS("Links", "Who can see my profile links"),
    GROUPS("Groups", "Who can add me to groups"),
    CALLS("Calls", "Who can voice or video call me"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacySettingsScreen(
    currentUserId: String,
    privacy: AccountPrivacySettings,
    statusPrivacy: StatusPrivacySettings,
    locks: PrivacyLockSettings,
    blockedCount: Int,
    chats: List<Chat>,
    peerProfiles: Map<String, UserProfile>,
    isSaving: Boolean,
    onSavePrivacy: (AccountPrivacySettings) -> Unit,
    onOpenStatusPrivacy: () -> Unit,
    onOpenBlocked: () -> Unit,
    onSaveLockPin: (pin: String, hint: String, enableAppLock: Boolean, onDone: () -> Unit) -> Unit,
    onToggleAppLock: (Boolean) -> Unit,
    onToggleChatLocked: (chatId: String, locked: Boolean) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var showCheckupBanner by remember { mutableStateOf(true) }
    var showCheckupSheet by remember { mutableStateOf(false) }
    var editingTarget by remember { mutableStateOf<PrivacyFieldTarget?>(null) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showAppLockPinSheet by remember { mutableStateOf(false) }
    var showChatLockSheet by remember { mutableStateOf(false) }

    val contacts = remember(chats, currentUserId, peerProfiles) {
        chats
            .filter { !it.isGroup }
            .map { it.otherMemberUid(currentUserId) }
            .filter { it.isNotBlank() }
            .distinct()
            .map { uid -> peerProfiles[uid] ?: UserProfile(userId = uid, displayName = "Contact") }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Privacy") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("privacy_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        modifier = Modifier.fillMaxSize().testTag("privacy_settings_screen"),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
        ) {
            if (showCheckupBanner) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("privacy_checkup_banner"),
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp).padding(top = 2.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Privacy checkup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Control your privacy and choose the right settings for you.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            TextButton(
                                onClick = { showCheckupSheet = true },
                                modifier = Modifier.testTag("start_privacy_checkup_button"),
                            ) {
                                Text("Start checkup", fontWeight = FontWeight.Bold)
                            }
                        }
                        IconButton(onClick = { showCheckupBanner = false }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Dismiss banner")
                        }
                    }
                }
            }

            SectionLabel("Who can see my personal info")
            PrivacyRow(
                icon = Icons.Outlined.Visibility,
                title = "Last seen and online",
                value = "${privacy.summaryFor(privacy.parsedLastSeen, privacy.lastSeenExceptUids.size)} • Online: ${privacy.parsedOnline.label}",
                tag = "privacy_row_last_seen",
                onClick = { editingTarget = PrivacyFieldTarget.LAST_SEEN },
            )
            PrivacyRow(
                icon = Icons.Outlined.PhotoCamera,
                title = "Profile picture",
                value = privacy.summaryFor(privacy.parsedPhoto, privacy.photoExceptUids.size),
                tag = "privacy_row_photo",
                onClick = { editingTarget = PrivacyFieldTarget.PHOTO },
            )
            PrivacyRow(
                icon = Icons.Outlined.Info,
                title = "About",
                value = privacy.summaryFor(privacy.parsedAbout, privacy.aboutExceptUids.size),
                tag = "privacy_row_about",
                onClick = { editingTarget = PrivacyFieldTarget.ABOUT },
            )
            PrivacyRow(
                icon = Icons.Outlined.Person,
                title = "Links",
                value = privacy.summaryFor(privacy.parsedLinks, privacy.linksExceptUids.size),
                tag = "privacy_row_links",
                onClick = { editingTarget = PrivacyFieldTarget.LINKS },
            )
            PrivacyRow(
                icon = Icons.Outlined.CheckCircle,
                title = "Status",
                value = statusPrivacy.parsedMode.label,
                tag = "privacy_row_status",
                onClick = onOpenStatusPrivacy,
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            ListItem(
                headlineContent = { Text("Read receipts") },
                supportingContent = {
                    Text("If turned off, you won't send or receive read receipts in 1-to-1 chats. Read receipts are always sent for group chats.")
                },
                trailingContent = {
                    Switch(
                        checked = privacy.readReceiptsEnabled,
                        onCheckedChange = { onSavePrivacy(privacy.copy(readReceiptsEnabled = it)) },
                        enabled = !isSaving,
                        modifier = Modifier.testTag("privacy_read_receipts_switch"),
                    )
                },
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionLabel("Disappearing messages")
            PrivacyRow(
                icon = Icons.Outlined.Timer,
                title = "Default message timer",
                value = DisappearingOption.fromSeconds(privacy.defaultDisappearingSec).label,
                tag = "privacy_row_disappearing",
                onClick = { showDisappearingDialog = true },
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionLabel("Controls & locks")
            PrivacyRow(
                icon = Icons.Outlined.Groups,
                title = "Groups",
                value = privacy.summaryFor(privacy.parsedGroups, privacy.groupsExceptUids.size),
                tag = "privacy_row_groups",
                onClick = { editingTarget = PrivacyFieldTarget.GROUPS },
            )
            PrivacyRow(
                icon = Icons.Outlined.Groups,
                title = "Calls",
                value = privacy.summaryFor(privacy.parsedCalls, privacy.callsExceptUids.size),
                tag = "privacy_row_calls",
                onClick = { editingTarget = PrivacyFieldTarget.CALLS },
            )
            PrivacyRow(
                icon = Icons.Outlined.Block,
                title = "Blocked accounts",
                value = if (blockedCount == 0) "None" else "$blockedCount blocked",
                tag = "privacy_row_blocked",
                onClick = onOpenBlocked,
            )
            ListItem(
                leadingContent = { Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                headlineContent = { Text("App lock") },
                supportingContent = {
                    Text(if (locks.appLockEnabled) "Enabled (6-digit PIN)" else if (locks.hasPin) "Disabled — PIN saved" else "Require a 6-digit PIN to open Huzaifchat")
                },
                trailingContent = {
                    Switch(
                        checked = locks.appLockEnabled,
                        onCheckedChange = { checked ->
                            if (checked && !locks.hasPin) {
                                showAppLockPinSheet = true
                            } else {
                                onToggleAppLock(checked)
                            }
                        },
                        modifier = Modifier.testTag("privacy_app_lock_switch"),
                    )
                },
                modifier = Modifier.clickable { showAppLockPinSheet = true },
            )
            PrivacyRow(
                icon = Icons.Outlined.Lock,
                title = "Chat lock",
                value = if (locks.lockedChatIds.isEmpty()) "No locked chats" else "${locks.lockedChatIds.size} locked chat(s)",
                tag = "privacy_row_chat_lock",
                onClick = {
                    if (!locks.hasPin) showAppLockPinSheet = true else showChatLockSheet = true
                },
            )
            ListItem(
                leadingContent = { Icon(Icons.Outlined.LinkOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                headlineContent = { Text("Disable link previews") },
                supportingContent = { Text("Prevent links inside chats from being styled or previewed") },
                trailingContent = {
                    Switch(
                        checked = privacy.disableLinkPreviews,
                        onCheckedChange = { onSavePrivacy(privacy.copy(disableLinkPreviews = it)) },
                        enabled = !isSaving,
                        modifier = Modifier.testTag("privacy_disable_links_switch"),
                    )
                },
            )
        }
    }

    val target = editingTarget
    if (target != null) {
        AudiencePickerSheet(
            target = target,
            privacy = privacy,
            contacts = contacts,
            onSave = { updated ->
                onSavePrivacy(updated)
                editingTarget = null
            },
            onDismiss = { editingTarget = null },
        )
    }

    if (showDisappearingDialog) {
        AlertDialog(
            onDismissRequest = { showDisappearingDialog = false },
            title = { Text("Default message timer") },
            text = {
                Column {
                    DisappearingOption.entries.forEach { option ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSavePrivacy(privacy.copy(defaultDisappearingSec = option.seconds))
                                    showDisappearingDialog = false
                                }
                                .padding(vertical = 8.dp),
                        ) {
                            RadioButton(
                                selected = privacy.defaultDisappearingSec == option.seconds,
                                onClick = null,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(option.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDisappearingDialog = false }) { Text("Close") }
            },
        )
    }

    if (showAppLockPinSheet) {
        AppLockPinSheet(
            locks = locks,
            isSaving = isSaving,
            onSavePin = { pin, hint, enableApp ->
                onSaveLockPin(pin, hint, enableApp) { showAppLockPinSheet = false }
            },
            onDisableAppLock = {
                onToggleAppLock(false)
                showAppLockPinSheet = false
            },
            onDismiss = { showAppLockPinSheet = false },
        )
    }

    if (showChatLockSheet) {
        ChatLockPickerSheet(
            currentUserId = currentUserId,
            chats = chats,
            peerProfiles = peerProfiles,
            lockedChatIds = locks.lockedChatIds.toSet(),
            onToggle = onToggleChatLocked,
            onDismiss = { showChatLockSheet = false },
        )
    }

    if (showCheckupSheet) {
        PrivacyCheckupSheet(
            privacy = privacy,
            locks = locks,
            onEditLastSeen = { showCheckupSheet = false; editingTarget = PrivacyFieldTarget.LAST_SEEN },
            onEditPhoto = { showCheckupSheet = false; editingTarget = PrivacyFieldTarget.PHOTO },
            onEditGroups = { showCheckupSheet = false; editingTarget = PrivacyFieldTarget.GROUPS },
            onToggleReadReceipts = { onSavePrivacy(privacy.copy(readReceiptsEnabled = it)) },
            onOpenAppLock = { showCheckupSheet = false; showAppLockPinSheet = true },
            onDismiss = { showCheckupSheet = false },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun PrivacyRow(
    icon: ImageVector,
    title: String,
    value: String,
    tag: String,
    onClick: () -> Unit,
) {
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(title) },
        supportingContent = { Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        modifier = Modifier.clickable(onClick = onClick).testTag(tag),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudiencePickerSheet(
    target: PrivacyFieldTarget,
    privacy: AccountPrivacySettings,
    contacts: List<UserProfile>,
    onSave: (AccountPrivacySettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialMode = when (target) {
        PrivacyFieldTarget.LAST_SEEN -> privacy.parsedLastSeen
        PrivacyFieldTarget.PHOTO -> privacy.parsedPhoto
        PrivacyFieldTarget.ABOUT -> privacy.parsedAbout
        PrivacyFieldTarget.LINKS -> privacy.parsedLinks
        PrivacyFieldTarget.GROUPS -> privacy.parsedGroups
        PrivacyFieldTarget.CALLS -> privacy.parsedCalls
    }
    val initialExcept = when (target) {
        PrivacyFieldTarget.LAST_SEEN -> privacy.lastSeenExceptUids
        PrivacyFieldTarget.PHOTO -> privacy.photoExceptUids
        PrivacyFieldTarget.ABOUT -> privacy.aboutExceptUids
        PrivacyFieldTarget.LINKS -> privacy.linksExceptUids
        PrivacyFieldTarget.GROUPS -> privacy.groupsExceptUids
        PrivacyFieldTarget.CALLS -> privacy.callsExceptUids
    }

    var selectedMode by remember { mutableStateOf(initialMode) }
    var onlineMode by remember { mutableStateOf(privacy.parsedOnline) }
    var exceptSet by remember { mutableStateOf(initialExcept.toSet()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(target.title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text(target.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))

            PrivacyAudience.entries.forEach { mode ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedMode = mode }
                        .padding(vertical = 8.dp),
                ) {
                    RadioButton(selected = selectedMode == mode, onClick = null)
                    Spacer(Modifier.width(10.dp))
                    Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                }
            }

            if (target == PrivacyFieldTarget.LAST_SEEN) {
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                Text("Who can see when I'm online", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                OnlineAudience.entries.forEach { opt ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onlineMode = opt }
                            .padding(vertical = 8.dp),
                    ) {
                        RadioButton(selected = onlineMode == opt, onClick = null)
                        Spacer(Modifier.width(10.dp))
                        Text(opt.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Text(
                    "Restricted fields are enforced on the server so excluded users cannot read them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            if (selectedMode == PrivacyAudience.CONTACTS_EXCEPT) {
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                Text("Exclude contacts", style = MaterialTheme.typography.titleSmall)
                if (contacts.isEmpty()) {
                    Text(
                        "You have no direct contacts yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    contacts.forEach { contact ->
                        val checked = contact.userId in exceptSet
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    exceptSet = if (checked) exceptSet - contact.userId else exceptSet + contact.userId
                                }
                                .padding(vertical = 4.dp),
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(contact.displayName.ifBlank { "Contact" }, style = MaterialTheme.typography.bodyMedium)
                                if (contact.username.isNotBlank()) {
                                    Text(contact.username, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    val updated = when (target) {
                        PrivacyFieldTarget.LAST_SEEN -> privacy.copy(
                            lastSeenMode = selectedMode.wireValue,
                            lastSeenExceptUids = exceptSet.toList(),
                            onlineMode = onlineMode.wireValue,
                        )
                        PrivacyFieldTarget.PHOTO -> privacy.copy(
                            photoMode = selectedMode.wireValue,
                            photoExceptUids = exceptSet.toList(),
                        )
                        PrivacyFieldTarget.ABOUT -> privacy.copy(
                            aboutMode = selectedMode.wireValue,
                            aboutExceptUids = exceptSet.toList(),
                        )
                        PrivacyFieldTarget.LINKS -> privacy.copy(
                            linksMode = selectedMode.wireValue,
                            linksExceptUids = exceptSet.toList(),
                        )
                        PrivacyFieldTarget.GROUPS -> privacy.copy(
                            groupsMode = selectedMode.wireValue,
                            groupsExceptUids = exceptSet.toList(),
                        )
                        PrivacyFieldTarget.CALLS -> privacy.copy(
                            callsMode = selectedMode.wireValue,
                            callsExceptUids = exceptSet.toList(),
                        )
                    }
                    onSave(updated)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_privacy_audience_button"),
            ) {
                Text("Save")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppLockPinSheet(
    locks: PrivacyLockSettings,
    isSaving: Boolean,
    onSavePin: (pin: String, hint: String, enableAppLock: Boolean) -> Unit,
    onDisableAppLock: () -> Unit,
    onDismiss: () -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf(locks.pinHint) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(if (locks.hasPin) "Update lock PIN" else "Set App & Chat Lock PIN", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Stored privately as a salted SHA-256 hash. Used to unlock Huzaifchat and locked chats.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it.filter(Char::isDigit).take(6); error = null },
                label = { Text("6-digit PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth().testTag("app_lock_pin_input"),
            )
            OutlinedTextField(
                value = confirmPin,
                onValueChange = { confirmPin = it.filter(Char::isDigit).take(6); error = null },
                label = { Text("Confirm PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth().testTag("app_lock_confirm_input"),
            )
            OutlinedTextField(
                value = hint,
                onValueChange = { hint = it.take(60) },
                label = { Text("Hint (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (error != null) {
                Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Button(
                onClick = {
                    when {
                        !PinCrypto.isValidSixDigitPin(pin) -> error = "Enter exactly 6 digits."
                        pin != confirmPin -> error = "PIN entries do not match."
                        else -> onSavePin(pin, hint, true)
                    }
                },
                enabled = !isSaving && pin.length == 6 && confirmPin.length == 6,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_app_lock_pin_button"),
            ) {
                if (isSaving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Save & Enable App Lock")
            }
            if (locks.appLockEnabled) {
                OutlinedButton(
                    onClick = onDisableAppLock,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text("Turn off App Lock")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatLockPickerSheet(
    currentUserId: String,
    chats: List<Chat>,
    peerProfiles: Map<String, UserProfile>,
    lockedChatIds: Set<String>,
    onToggle: (chatId: String, locked: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text("Chat lock", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 24.dp))
            Text(
                "Locked chats move to a PIN-protected section at the top of Chats.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
            if (chats.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("No chats yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(modifier = Modifier.height(360.dp)) {
                    items(chats, key = { it.id }) { chat ->
                        val isLocked = chat.id in lockedChatIds
                        ListItem(
                            headlineContent = { Text(chat.displayTitleFor(currentUserId, peerProfiles)) },
                            supportingContent = { Text(if (chat.isGroup) "Group" else "Direct chat") },
                            trailingContent = {
                                Switch(
                                    checked = isLocked,
                                    onCheckedChange = { onToggle(chat.id, it) },
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrivacyCheckupSheet(
    privacy: AccountPrivacySettings,
    locks: PrivacyLockSettings,
    onEditLastSeen: () -> Unit,
    onEditPhoto: () -> Unit,
    onEditGroups: () -> Unit,
    onToggleReadReceipts: (Boolean) -> Unit,
    onOpenAppLock: () -> Unit,
    onDismiss: () -> Unit,
) {
    var step by remember { mutableIntStateOf(0) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Privacy checkup (${step + 1}/3)", style = MaterialTheme.typography.headlineSmall)
            when (step) {
                0 -> {
                    Text("Choose who can see your activity and profile.", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = onEditLastSeen, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text("Last seen & online: ${privacy.parsedLastSeen.label}")
                    }
                    OutlinedButton(onClick = onEditPhoto, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text("Profile photo: ${privacy.parsedPhoto.label}")
                    }
                }
                1 -> {
                    Text("Control who can contact and invite you.", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = onEditGroups, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text("Who can add me to groups: ${privacy.parsedGroups.label}")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Read receipts", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = privacy.readReceiptsEnabled, onCheckedChange = onToggleReadReceipts)
                    }
                }
                else -> {
                    Text("Add an extra lock layer to your account.", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = onOpenAppLock, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text(if (locks.appLockEnabled) "App lock: Enabled" else "Set up App lock")
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (step > 0) {
                    OutlinedButton(onClick = { step-- }, modifier = Modifier.weight(1f).height(48.dp)) { Text("Back") }
                }
                Button(
                    onClick = { if (step < 2) step++ else onDismiss() },
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text(if (step < 2) "Next" else "Done")
                }
            }
        }
    }
}

@Composable
fun PinLockScreen(
    title: String,
    subtitle: String,
    pinHint: String,
    onVerifyPin: (String) -> Boolean,
    onSecondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    var pinInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize().testTag("pin_lock_overlay"),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize().padding(32.dp),
        ) {
            Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            if (pinHint.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("Hint: $pinHint", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(18.dp))
            OutlinedTextField(
                value = pinInput,
                onValueChange = { pinInput = it.filter(Char::isDigit).take(6); errorText = null },
                label = { Text("6-digit PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth().testTag("pin_lock_input"),
            )
            if (errorText != null) {
                Spacer(Modifier.height(6.dp))
                Text(errorText.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    if (!onVerifyPin(pinInput)) {
                        errorText = "Incorrect PIN. Try again."
                        pinInput = ""
                    }
                },
                enabled = pinInput.length == 6,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pin_lock_unlock_button"),
            ) {
                Text("Unlock")
            }
            if (onSecondaryActionLabel != null && onSecondaryAction != null) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onSecondaryAction) {
                    Text(onSecondaryActionLabel)
                }
            }
        }
    }
}
