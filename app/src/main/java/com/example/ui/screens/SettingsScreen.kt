package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AccountManager
import com.example.data.AccountSecuritySettings
import com.example.data.AccountSlotInfo
import com.example.data.AppIconDesign
import com.example.data.SecurityEvent
import com.example.data.UserProfile
import com.example.ui.components.HuzaifchatLogoMark
import com.example.ui.components.UserAvatar
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.delay

@Composable
fun SettingsScreen(
    currentUserId: String = "",
    profile: UserProfile?,
    accounts: List<AccountSlotInfo> = emptyList(),
    isAddingAccount: Boolean = false,
    themeMode: ThemeMode,
    blockedUids: Set<String>,
    peerProfiles: Map<String, UserProfile>,
    securitySettings: AccountSecuritySettings = AccountSecuritySettings(),
    securityEvents: List<SecurityEvent> = emptyList(),
    isSavingProfile: Boolean,
    isSavingSecurity: Boolean = false,
    isDeletingAccount: Boolean = false,
    deleteAccountError: String? = null,
    onSelectTheme: (ThemeMode) -> Unit,
    onSaveProfile: (
        displayName: String,
        about: String,
        shortNote: String?,
        photoBase64: String?,
        updatePhoto: Boolean,
        onDone: () -> Unit,
    ) -> Unit,
    onSaveTwoStepPin: (newPin: String, hint: String, isChange: Boolean, onDone: () -> Unit) -> Unit = { _, _, _, d -> d() },
    onDisableTwoStepPin: (onDone: () -> Unit) -> Unit = { d -> d() },
    onToggleSecurityNotifications: (Boolean) -> Unit = {},
    onClearSecurityEvents: () -> Unit = {},
    onClearDeleteAccountError: () -> Unit = {},
    onDeleteAccount: () -> Unit = {},
    onLoadBlockedProfiles: (Set<String>) -> Unit,
    onUnblockUser: (String) -> Unit,
    onAddAccount: () -> Unit = {},
    onSwitchAccount: (String) -> Unit = {},
    onLogOutAccount: (AccountSlotInfo) -> Unit = {},
    onSignOut: () -> Unit,
    privacySummary: String = "Last seen, read receipts, app & chat lock",
    listsCount: Int = 0,
    broadcastsCount: Int = 0,
    eventsCount: Int = 0,
    appIconDesign: AppIconDesign = AppIconDesign.CLASSIC,
    onOpenPrivacy: () -> Unit = {},
    onOpenChatsSettings: () -> Unit = {},
    onOpenAppearance: () -> Unit = {},
    onOpenLists: () -> Unit = {},
    onOpenBroadcasts: () -> Unit = {},
    onOpenEvents: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var searchQuery by remember { mutableStateOf("") }
    var showEditProfileSheet by remember { mutableStateOf(false) }
    var showQrSheet by remember { mutableStateOf(false) }
    var showPinSheet by remember { mutableStateOf(false) }
    var showSecurityAlertsSheet by remember { mutableStateOf(false) }
    var showBlockedSheet by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var accountPendingLogout by remember { mutableStateOf<AccountSlotInfo?>(null) }
    var copiedFeedback by remember { mutableStateOf(false) }

    val username = profile?.username.orEmpty()
    val q = searchQuery.trim().lowercase()
    fun matches(vararg terms: String): Boolean = q.isEmpty() || terms.any { it.lowercase().contains(q) }

    val showProfileSection = matches("profile", "photo", "name", "username", "short note", "note", "about", "qr", "qr code", "edit")
    val showSecuritySection = matches("two-step", "two step", "pin", "security", "notifications", "alerts", "delete", "account", "log out", "logout", "add account", "accounts", "switch")
    val showAppearanceSection = matches("appearance", "theme", "dark", "light", "system", "chats", "font", "wallpaper", "icon", "backup", "restore", "archive", "transfer", "enter", "media", "reaction")
    val showPrivacySection = matches("privacy", "blocked", "contacts", "username privacy", "last seen", "online", "read receipts", "disappearing", "app lock", "chat lock", "link previews", "checkup", "groups")
    val showToolsSection = matches("lists", "favorites", "unread", "groups", "broadcast", "events", "rsvp", "tools")

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                IconButton(
                    onClick = { showQrSheet = true },
                    modifier = Modifier.testTag("settings_header_qr_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.QrCode2,
                        contentDescription = "My QR code",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // Working Settings Search
            TextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        "Search settings…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("settings_search_input"),
            )

            Spacer(Modifier.height(14.dp))

            if (!showProfileSection && !showAppearanceSection && !showPrivacySection && !showSecuritySection && !showToolsSection) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No settings match \"$searchQuery\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Profile Card
            if (showProfileSection) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("settings_profile_card"),
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { showEditProfileSheet = true }
                                    .testTag("profile_avatar_edit_target"),
                            ) {
                                UserAvatar(
                                    name = profile?.displayName ?: "Huzaifchat User",
                                    photoUrl = profile?.photoUrl,
                                    photoBase64 = profile?.photoBase64,
                                    size = 66.dp,
                                    showOnlineDot = true,
                                    isOnline = true,
                                    ringColor = MaterialTheme.colorScheme.surface,
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile?.displayName?.ifBlank { "Huzaifchat User" } ?: "Huzaifchat User",
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (username.isNotBlank()) username else "Assigning username…",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Surface(
                                    onClick = { showEditProfileSheet = true },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.testTag("profile_short_note_pill"),
                                ) {
                                    Text(
                                        text = profile?.shortNote?.takeIf { it.isNotBlank() } ?: "Add a short note…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (profile?.shortNote.isNullOrBlank())
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showQrSheet = true },
                                modifier = Modifier.testTag("profile_qr_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.QrCode2,
                                    contentDescription = "Show profile QR code",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            IconButton(
                                onClick = { showEditProfileSheet = true },
                                modifier = Modifier.testTag("edit_profile_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Edit profile",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(12.dp))

                        // Permanent Username Card with Copy & Share
                        Text(
                            text = "USERNAME (READ-ONLY)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_username_box"),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = if (username.isNotBlank()) username else "Generating your unique username…",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Permanent · share this so friends can find you",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(username))
                                            copiedFeedback = true
                                        },
                                        enabled = username.isNotBlank(),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("copy_username_button"),
                                    ) {
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (copiedFeedback) "Copied" else "Copy")
                                    }
                                    Button(
                                        onClick = {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, "Add me on Huzaifchat! My username is $username")
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, "Share username"))
                                        },
                                        enabled = username.isNotBlank(),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("share_username_button"),
                                    ) {
                                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Share")
                                    }
                                }
                            }
                        }

                        LaunchedEffect(copiedFeedback) {
                            if (copiedFeedback) {
                                delay(2000L)
                                copiedFeedback = false
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "ABOUT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = profile?.about?.ifBlank { "Available on Huzaifchat" } ?: "Available on Huzaifchat",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            // Account Security Section (Two-step PIN, Security notifications, Delete account)
            if (showSecuritySection) {
                SectionLabel("ACCOUNT & SECURITY")
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("settings_security_card"),
                ) {
                    Column {
                        if (matches("two-step", "two step", "pin", "security", "account")) {
                            ListItem(
                                headlineContent = { Text("Two-step PIN") },
                                supportingContent = {
                                    Text(
                                        if (securitySettings.twoStepEnabled) "Enabled · 6-digit PIN required on launch/switch"
                                        else "Add a 6-digit PIN to protect this account"
                                    )
                                },
                                leadingContent = {
                                    SettingsIconBadge(
                                        icon = Icons.Outlined.Lock,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        iconTint = MaterialTheme.colorScheme.primary,
                                    )
                                },
                                modifier = Modifier
                                    .clickable { showPinSheet = true }
                                    .testTag("two_step_pin_row"),
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                            )
                        }

                        if (matches("security", "notifications", "alerts", "account")) {
                            ListItem(
                                headlineContent = { Text("Security notifications") },
                                supportingContent = {
                                    val count = securityEvents.size
                                    val status = if (securitySettings.securityNotificationsEnabled) "On" else "Off"
                                    Text("$status · $count recent event${if (count == 1) "" else "s"}")
                                },
                                leadingContent = {
                                    SettingsIconBadge(
                                        icon = Icons.Outlined.NotificationsActive,
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        iconTint = MaterialTheme.colorScheme.secondary,
                                    )
                                },
                                modifier = Modifier
                                    .clickable { showSecurityAlertsSheet = true }
                                    .testTag("security_notifications_row"),
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                            )
                        }

                        if (matches("delete", "account", "remove")) {
                            ListItem(
                                headlineContent = {
                                    Text(
                                        "Delete account",
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Medium,
                                    )
                                },
                                supportingContent = {
                                    Text("Permanently remove this profile and local data")
                                },
                                leadingContent = {
                                    SettingsIconBadge(
                                        icon = Icons.Outlined.DeleteForever,
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        iconTint = MaterialTheme.colorScheme.error,
                                    )
                                },
                                modifier = Modifier
                                    .clickable {
                                        onClearDeleteAccountError()
                                        showDeleteAccountDialog = true
                                    }
                                    .testTag("delete_account_row"),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            // Chats & Appearance Section
            if (showAppearanceSection) {
                SectionLabel("CHATS & APPEARANCE")
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Column {
                        ListItem(
                            headlineContent = { Text("Chats") },
                            supportingContent = { Text("Enter is send, font size, reactions, backup & history") },
                            leadingContent = {
                                SettingsIconBadge(
                                    icon = Icons.Outlined.ChatBubbleOutline,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    iconTint = MaterialTheme.colorScheme.primary,
                                )
                            },
                            trailingContent = { Icon(Icons.Outlined.ChevronRight, contentDescription = null) },
                            modifier = Modifier
                                .clickable { onOpenChatsSettings() }
                                .testTag("settings_chats_row"),
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                        )
                        ListItem(
                            headlineContent = { Text("Appearance & icons") },
                            supportingContent = { Text("App accent palette, default chat theme & free icon designs") },
                            leadingContent = {
                                SettingsIconBadge(
                                    icon = Icons.Outlined.Palette,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    iconTint = MaterialTheme.colorScheme.secondary,
                                )
                            },
                            trailingContent = { Icon(Icons.Outlined.ChevronRight, contentDescription = null) },
                            modifier = Modifier
                                .clickable { onOpenAppearance() }
                                .testTag("settings_appearance_row"),
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                        )
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Display mode",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                ThemeChip(
                                    label = "System",
                                    icon = Icons.Outlined.BrightnessAuto,
                                    selected = themeMode == ThemeMode.SYSTEM,
                                    onClick = { onSelectTheme(ThemeMode.SYSTEM) },
                                    tag = "theme_system_chip",
                                    modifier = Modifier.weight(1f),
                                )
                                ThemeChip(
                                    label = "Light",
                                    icon = Icons.Outlined.LightMode,
                                    selected = themeMode == ThemeMode.LIGHT,
                                    onClick = { onSelectTheme(ThemeMode.LIGHT) },
                                    tag = "theme_light_chip",
                                    modifier = Modifier.weight(1f),
                                )
                                ThemeChip(
                                    label = "Dark",
                                    icon = Icons.Outlined.DarkMode,
                                    selected = themeMode == ThemeMode.DARK,
                                    onClick = { onSelectTheme(ThemeMode.DARK) },
                                    tag = "theme_dark_chip",
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            // Lists & Tools Section (Section 4)
            if (showToolsSection) {
                SectionLabel("LISTS & TOOLS")
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Column {
                        ListItem(
                            headlineContent = { Text("Lists") },
                            supportingContent = {
                                Text(
                                    if (listsCount == 0) "Unread, Favorites, Groups & custom filters"
                                    else "$listsCount private list${if (listsCount == 1) "" else "s"} configured"
                                )
                            },
                            leadingContent = {
                                SettingsIconBadge(
                                    icon = Icons.Outlined.PlaylistAddCheck,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    iconTint = MaterialTheme.colorScheme.primary,
                                )
                            },
                            trailingContent = { Icon(Icons.Outlined.ChevronRight, contentDescription = null) },
                            modifier = Modifier
                                .clickable { onOpenLists() }
                                .testTag("settings_lists_row"),
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                        )
                        ListItem(
                            headlineContent = { Text("Broadcast lists") },
                            supportingContent = {
                                Text(
                                    if (broadcastsCount == 0) "Send private 1-to-1 updates to multiple contacts"
                                    else "$broadcastsCount broadcast list${if (broadcastsCount == 1) "" else "s"}"
                                )
                            },
                            leadingContent = {
                                SettingsIconBadge(
                                    icon = Icons.Outlined.Campaign,
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            },
                            trailingContent = { Icon(Icons.Outlined.ChevronRight, contentDescription = null) },
                            modifier = Modifier
                                .clickable { onOpenBroadcasts() }
                                .testTag("settings_broadcasts_row"),
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                        )
                        ListItem(
                            headlineContent = { Text("Events & RSVPs") },
                            supportingContent = {
                                Text(
                                    if (eventsCount == 0) "Plan meetups with Going / Maybe / Can't go RSVPs"
                                    else "$eventsCount event${if (eventsCount == 1) "" else "s"}"
                                )
                            },
                            leadingContent = {
                                SettingsIconBadge(
                                    icon = Icons.Outlined.Event,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    iconTint = MaterialTheme.colorScheme.secondary,
                                )
                            },
                            trailingContent = { Icon(Icons.Outlined.ChevronRight, contentDescription = null) },
                            modifier = Modifier
                                .clickable { onOpenEvents() }
                                .testTag("settings_events_row"),
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            // Privacy Section
            if (showPrivacySection) {
                SectionLabel("PRIVACY & SAFETY")
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Column {
                        ListItem(
                            headlineContent = { Text("Privacy & checkup") },
                            supportingContent = { Text(privacySummary) },
                            leadingContent = {
                                SettingsIconBadge(
                                    icon = Icons.Outlined.Security,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    iconTint = MaterialTheme.colorScheme.primary,
                                )
                            },
                            trailingContent = { Icon(Icons.Outlined.ChevronRight, contentDescription = null) },
                            modifier = Modifier
                                .clickable { onOpenPrivacy() }
                                .testTag("settings_privacy_row"),
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                        )
                        ListItem(
                            headlineContent = { Text("Blocked contacts") },
                            supportingContent = {
                                Text(
                                    if (blockedUids.isEmpty()) "No blocked users"
                                    else "${blockedUids.size} blocked contact${if (blockedUids.size == 1) "" else "s"}"
                                )
                            },
                            leadingContent = {
                                SettingsIconBadge(
                                    icon = Icons.Outlined.Block,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    iconTint = MaterialTheme.colorScheme.secondary,
                                )
                            },
                            modifier = Modifier
                                .clickable {
                                    onLoadBlockedProfiles(blockedUids)
                                    showBlockedSheet = true
                                }
                                .testTag("blocked_contacts_row"),
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                        )
                        ListItem(
                            headlineContent = { Text("Username privacy") },
                            supportingContent = {
                                Text("Your email is never stored or shown to anyone. Friends can only find you with your exact permanent username.")
                            },
                            leadingContent = {
                                SettingsIconBadge(
                                    icon = Icons.Outlined.VerifiedUser,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    iconTint = MaterialTheme.colorScheme.primary,
                                )
                            },
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            // Accounts Section (Multi-Account Switching up to 3 Google accounts)
            if (showSecuritySection) {
                SectionLabel("ACCOUNTS (${accounts.size.coerceAtLeast(1)} / ${AccountManager.MAX_ACCOUNTS})")
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("settings_accounts_card"),
                ) {
                    Column {
                        accounts.forEachIndexed { idx, slot ->
                            val isActive = slot.uid == currentUserId
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isActive) { onSwitchAccount(slot.slotId) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .testTag(if (isActive) "account_row_active" else "account_row_${slot.slotId}"),
                            ) {
                                UserAvatar(
                                    name = slot.displayName,
                                    photoUrl = slot.photoUrl,
                                    photoBase64 = if (isActive) profile?.photoBase64 else null,
                                    size = 44.dp,
                                    showOnlineDot = isActive,
                                    isOnline = isActive,
                                    ringColor = MaterialTheme.colorScheme.surface,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = slot.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (isActive) {
                                            Spacer(Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Outlined.CheckCircle,
                                                contentDescription = "Active account",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = buildString {
                                            if (slot.username.isNotBlank()) append(slot.username)
                                            else append("Signed in")
                                            if (isActive) append(" · Active")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isActive) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (!isActive) {
                                    IconButton(
                                        onClick = { onSwitchAccount(slot.slotId) },
                                        modifier = Modifier.testTag("switch_account_${slot.slotId}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.SwapHoriz,
                                            contentDescription = "Switch to ${slot.displayName}",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { accountPendingLogout = slot },
                                    modifier = Modifier.testTag("logout_account_${slot.slotId}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Logout,
                                        contentDescription = "Log out ${slot.displayName}",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            if (idx < accounts.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                                )
                            }
                        }

                        if (accounts.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        }

                        val canAddMore = accounts.size < AccountManager.MAX_ACCOUNTS
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = if (isAddingAccount) "Opening Google picker…"
                                    else if (canAddMore) "Add account"
                                    else "Maximum ${AccountManager.MAX_ACCOUNTS} accounts added",
                                    color = if (canAddMore && !isAddingAccount) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium,
                                )
                            },
                            supportingContent = {
                                Text(
                                    if (canAddMore) "Keep up to ${AccountManager.MAX_ACCOUNTS} Google accounts signed in"
                                    else "Log out an account to add another one",
                                )
                            },
                            leadingContent = {
                                SettingsIconBadge(
                                    icon = Icons.Outlined.PersonAdd,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    iconTint = MaterialTheme.colorScheme.primary,
                                )
                            },
                            modifier = Modifier
                                .clickable(enabled = canAddMore && !isAddingAccount) { onAddAccount() }
                                .testTag("add_account_button"),
                        )

                        if (accounts.isEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            ListItem(
                                headlineContent = {
                                    Text(
                                        "Log out",
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Medium,
                                    )
                                },
                                supportingContent = { Text("Disconnect this Google account from Huzaifchat") },
                                leadingContent = {
                                    SettingsIconBadge(
                                        icon = Icons.AutoMirrored.Outlined.Logout,
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        iconTint = MaterialTheme.colorScheme.error,
                                    )
                                },
                                modifier = Modifier
                                    .clickable { showSignOutDialog = true }
                                    .testTag("sign_out_row"),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))

            // Footer Brand (reflects selected in-app AppIconDesign badge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(appIconDesign.bgHex)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "H",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(appIconDesign.fgHex),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Huzaifchat · ${appIconDesign.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showEditProfileSheet) {
        EditProfileSheet(
            profile = profile,
            isSaving = isSavingProfile,
            onSave = { name, about, shortNote, photoBase64, updatePhoto ->
                onSaveProfile(name, about, shortNote, photoBase64, updatePhoto) {
                    showEditProfileSheet = false
                }
            },
            onDismiss = { showEditProfileSheet = false },
        )
    }

    if (showQrSheet) {
        ProfileQrCodeSheet(
            profile = profile,
            onDismiss = { showQrSheet = false },
        )
    }

    if (showPinSheet) {
        TwoStepPinSheet(
            settings = securitySettings,
            isSaving = isSavingSecurity,
            onSavePin = { newPin, hint, isChange ->
                onSaveTwoStepPin(newPin, hint, isChange) { showPinSheet = false }
            },
            onDisablePin = {
                onDisableTwoStepPin { showPinSheet = false }
            },
            onDismiss = { showPinSheet = false },
        )
    }

    if (showSecurityAlertsSheet) {
        SecurityNotificationsSheet(
            enabled = securitySettings.securityNotificationsEnabled,
            events = securityEvents,
            onToggleEnabled = onToggleSecurityNotifications,
            onClearEvents = onClearSecurityEvents,
            onDismiss = { showSecurityAlertsSheet = false },
        )
    }

    if (showDeleteAccountDialog) {
        DeleteAccountDialog(
            username = username,
            isDeleting = isDeletingAccount,
            errorMessage = deleteAccountError,
            onConfirmDelete = { onDeleteAccount() },
            onDismiss = { showDeleteAccountDialog = false },
        )
    }

    if (showBlockedSheet) {
        BlockedUsersSheet(
            blockedUids = blockedUids,
            peerProfiles = peerProfiles,
            onUnblock = onUnblockUser,
            onDismiss = { showBlockedSheet = false },
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Log out of Huzaifchat?") },
            text = { Text("This clears local data for this account only. You can sign back in anytime.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    modifier = Modifier.testTag("confirm_sign_out_button"),
                ) {
                    Text("Log out", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) { Text("Cancel") }
            },
        )
    }

    val pendingSlot = accountPendingLogout
    if (pendingSlot != null) {
        AlertDialog(
            onDismissRequest = { accountPendingLogout = null },
            title = { Text("Log out ${pendingSlot.displayName}?") },
            text = {
                val otherCount = (accounts.size - 1).coerceAtLeast(0)
                Text(
                    if (otherCount > 0) {
                        "This removes only ${pendingSlot.displayName} and clears its local cache. Your other $otherCount signed-in account${if (otherCount == 1) "" else "s"} will stay signed in."
                    } else {
                        "This logs out ${pendingSlot.displayName} and clears its local cache."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        accountPendingLogout = null
                        onLogOutAccount(pendingSlot)
                    },
                    modifier = Modifier.testTag("confirm_logout_account_button"),
                ) {
                    Text("Log out", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { accountPendingLogout = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
    )
}

@Composable
private fun SettingsIconBadge(
    icon: ImageVector,
    containerColor: Color,
    iconTint: Color,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ThemeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        },
        modifier = modifier.testTag(tag),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BlockedUsersSheet(
    blockedUids: Set<String>,
    peerProfiles: Map<String, UserProfile>,
    onUnblock: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(text = "Blocked contacts", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Blocked users cannot send you new messages.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            if (blockedUids.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "You haven't blocked anyone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(blockedUids.toList(), key = { it }) { uid ->
                        val profile = peerProfiles[uid]
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                UserAvatar(
                                    name = profile?.displayName ?: "Blocked User",
                                    photoUrl = profile?.photoUrl,
                                    photoBase64 = profile?.photoBase64,
                                    size = 42.dp,
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = profile?.displayName ?: "Huzaifchat User",
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                TextButton(onClick = { onUnblock(uid) }) { Text("Unblock") }
                            }
                        }
                    }
                }
            }
        }
    }
}
