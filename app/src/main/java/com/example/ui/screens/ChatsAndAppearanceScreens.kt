package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppAccentPalette
import com.example.data.AppIconDesign
import com.example.data.AvailableDefaultReactions
import com.example.data.ChatBackupMeta
import com.example.data.ChatThemePresets
import com.example.data.ChatUiSettings
import com.example.data.FontSizeOption
import com.example.data.formatChatListTime
import com.example.ui.theme.ThemeMode

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatsSettingsScreen(
    uiSettings: ChatUiSettings,
    latestBackup: ChatBackupMeta?,
    isBusy: Boolean,
    archivedCount: Int,
    onSetEnterIsSend: (Boolean) -> Unit,
    onSetMediaVisibility: (Boolean) -> Unit,
    onSetFontSize: (FontSizeOption) -> Unit,
    onSetDefaultReactions: (List<String>) -> Unit,
    onSetKeepChatsArchived: (Boolean) -> Unit,
    onCreateBackup: () -> Unit,
    onRestoreBackup: (ChatBackupMeta) -> Unit,
    onExportTransferBundle: () -> String,
    onClearAllChats: () -> Unit,
    onDeleteAllChats: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    var showFontDialog by remember { mutableStateOf(false) }
    var showReactionsSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Chats") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chats_settings_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        modifier = Modifier.fillMaxSize().testTag("chats_settings_screen"),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
        ) {
            Text(
                "Chat settings",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            ListItem(
                leadingContent = { Icon(Icons.Outlined.Send, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                headlineContent = { Text("Enter is send") },
                supportingContent = { Text("Enter key will send your message") },
                trailingContent = {
                    Switch(
                        checked = uiSettings.enterIsSend,
                        onCheckedChange = onSetEnterIsSend,
                        modifier = Modifier.testTag("chats_enter_is_send_switch"),
                    )
                },
            )
            ListItem(
                leadingContent = { Icon(Icons.Outlined.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                headlineContent = { Text("Media visibility") },
                supportingContent = { Text("Show newly downloaded media preference") },
                trailingContent = {
                    Switch(
                        checked = uiSettings.mediaVisibility,
                        onCheckedChange = onSetMediaVisibility,
                        modifier = Modifier.testTag("chats_media_visibility_switch"),
                    )
                },
            )
            ListItem(
                leadingContent = { Icon(Icons.Outlined.FormatSize, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                headlineContent = { Text("Font size") },
                supportingContent = { Text(uiSettings.fontSize.label) },
                modifier = Modifier.clickable { showFontDialog = true }.testTag("chats_font_size_row"),
            )
            ListItem(
                leadingContent = { Icon(Icons.Outlined.EmojiEmotions, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                headlineContent = { Text("Default reactions") },
                supportingContent = { Text(uiSettings.defaultReactions.joinToString("  ")) },
                modifier = Modifier.clickable { showReactionsSheet = true }.testTag("chats_default_reactions_row"),
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(
                "Archived chats",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            ListItem(
                leadingContent = { Icon(Icons.Outlined.Archive, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                headlineContent = { Text("Keep chats archived") },
                supportingContent = {
                    Text(
                        if (archivedCount > 0) "Archived chats ($archivedCount) stay archived when new messages arrive"
                        else "Archived chats will remain archived when you receive a new message"
                    )
                },
                trailingContent = {
                    Switch(
                        checked = uiSettings.keepChatsArchived,
                        onCheckedChange = onSetKeepChatsArchived,
                        modifier = Modifier.testTag("chats_keep_archived_switch"),
                    )
                },
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(
                "Backup, transfer & history",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            ListItem(
                leadingContent = { Icon(Icons.Outlined.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                headlineContent = { Text("Chat backup") },
                supportingContent = {
                    Text(
                        if (latestBackup != null) {
                            "Last backup: ${formatChatListTime(latestBackup.createdAt)} • ${latestBackup.chatCount} chats, ${latestBackup.listCount} lists"
                        } else {
                            "Save your private lists, archive state, and chat summary snapshot"
                        }
                    )
                },
                trailingContent = {
                    Button(
                        onClick = onCreateBackup,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("create_backup_button"),
                    ) { Text("Back up") }
                },
            )
            if (latestBackup != null) {
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.Restore, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    headlineContent = { Text("Restore latest backup") },
                    supportingContent = { Text("Restore saved lists and archived chats") },
                    modifier = Modifier.clickable(enabled = !isBusy) { onRestoreBackup(latestBackup) }
                        .testTag("restore_backup_row"),
                )
            }
            ListItem(
                leadingContent = { Icon(Icons.Outlined.Smartphone, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                headlineContent = { Text("Transfer chats") },
                supportingContent = { Text("Export a portable JSON bundle via Android Share Sheet") },
                modifier = Modifier.clickable {
                    val bundle = onExportTransferBundle()
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Huzaifchat Transfer Bundle")
                        putExtra(Intent.EXTRA_TEXT, bundle)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Transfer chats"))
                }.testTag("transfer_chats_row"),
            )
            ListItem(
                leadingContent = { Icon(Icons.Outlined.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                headlineContent = { Text("Chat history") },
                supportingContent = { Text("Export, clear all, or delete all chats for me") },
                modifier = Modifier.clickable { showHistorySheet = true }.testTag("chat_history_row"),
            )
        }
    }

    if (showFontDialog) {
        AlertDialog(
            onDismissRequest = { showFontDialog = false },
            title = { Text("Font size") },
            text = {
                Column {
                    FontSizeOption.entries.forEach { opt ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSetFontSize(opt)
                                    showFontDialog = false
                                }
                                .padding(vertical = 8.dp),
                        ) {
                            RadioButton(selected = uiSettings.fontSize == opt, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(opt.label, fontSize = opt.bodySp.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showFontDialog = false }) { Text("Close") } },
        )
    }

    if (showReactionsSheet) {
        var selected by remember { mutableStateOf(uiSettings.defaultReactions.toSet()) }
        ModalBottomSheet(
            onDismissRequest = { showReactionsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Default reactions", style = MaterialTheme.typography.headlineSmall)
                Text("Pick up to 6 quick reaction emojis for chats.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AvailableDefaultReactions.forEach { emoji ->
                        val isSelected = emoji in selected
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selected = when {
                                    isSelected && selected.size > 1 -> selected - emoji
                                    !isSelected && selected.size < 6 -> selected + emoji
                                    else -> selected
                                }
                            },
                            label = { Text(emoji, fontSize = 20.sp) },
                        )
                    }
                }
                Button(
                    onClick = {
                        onSetDefaultReactions(selected.toList())
                        showReactionsSheet = false
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("Save reactions") }
            }
        }
    }

    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                Text("Chat history", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.IosShare, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    headlineContent = { Text("Export chat history") },
                    supportingContent = { Text("Share your chat summary JSON") },
                    modifier = Modifier.clickable {
                        showHistorySheet = false
                        val bundle = onExportTransferBundle()
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Huzaifchat Chat Export")
                            putExtra(Intent.EXTRA_TEXT, bundle)
                        }
                        context.startActivity(Intent.createChooser(share, "Export chat history"))
                    },
                )
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.CleaningServices, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    headlineContent = { Text("Clear all chats") },
                    supportingContent = { Text("Clears messages only for you") },
                    modifier = Modifier.clickable { showHistorySheet = false; confirmClearAll = true },
                )
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    headlineContent = { Text("Delete all chats", color = MaterialTheme.colorScheme.error) },
                    supportingContent = { Text("Removes all chats from your list only") },
                    modifier = Modifier.clickable { showHistorySheet = false; confirmDeleteAll = true },
                )
            }
        }
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Clear all chats?") },
            text = { Text("Existing messages will be hidden for you only. Other members keep their history.") },
            confirmButton = {
                Button(onClick = { confirmClearAll = false; onClearAllChats() }) { Text("Clear all") }
            },
            dismissButton = { TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") } },
        )
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text("Delete all chats?") },
            text = { Text("All chats will be cleared and hidden from your chat list only. New incoming messages will bring a chat back.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = { confirmDeleteAll = false; onDeleteAllChats() },
                ) { Text("Delete all") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppearanceSettingsScreen(
    themeMode: ThemeMode,
    uiSettings: ChatUiSettings,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectAccent: (AppAccentPalette) -> Unit,
    onSelectDefaultChatTheme: (String) -> Unit,
    onSelectAppIcon: (AppIconDesign) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Appearance") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("appearance_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        modifier = Modifier.fillMaxSize().testTag("appearance_settings_screen"),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Light / Dark / System
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Display mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { onSelectThemeMode(mode) },
                                label = { Text(mode.label.substringBefore(" ")) },
                                modifier = Modifier.testTag("appearance_mode_${mode.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            // Free Original Accent Themes (no paywall!)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("App theme (free)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppAccentPalette.entries.forEach { palette ->
                            val selected = uiSettings.appAccent == palette
                            Surface(
                                onClick = { onSelectAccent(palette) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.testTag("accent_palette_${palette.key}"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(Color(palette.primaryLightHex))
                                            .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (selected) {
                                            Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(palette.label, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }

            // Default Chat Theme
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Default chat theme", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ChatThemePresets.forEach { preset ->
                            val selected = uiSettings.defaultChatTheme == preset.key
                            Surface(
                                onClick = { onSelectDefaultChatTheme(preset.key) },
                                shape = RoundedCornerShape(14.dp),
                                color = Color(preset.canvasLightHex),
                                modifier = Modifier
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) Color(preset.accentHex) else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(14.dp),
                                    )
                                    .testTag("default_chat_theme_${preset.key}"),
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .width(64.dp)
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(preset.outgoingLightHex)),
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        preset.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color(0xFF111827),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Free Original App Icons (all unlocked)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("App icon (free original designs)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Updates your in-app Huzaifchat badge immediately across Chats, Settings, and headers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AppIconDesign.entries.forEach { design ->
                        val selected = uiSettings.appIcon == design
                        Surface(
                            onClick = { onSelectAppIcon(design) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth().testTag("app_icon_design_${design.key}"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(design.bgHex)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "H",
                                        color = Color(design.fgHex),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 20.sp,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(design.label, style = MaterialTheme.typography.titleSmall)
                                    Text(design.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (selected) {
                                    Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
