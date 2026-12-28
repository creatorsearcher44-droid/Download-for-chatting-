package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ChatList
import com.example.data.ChatMessage
import com.example.data.ChatThemePresets
import com.example.data.DisappearingOption
import com.example.data.GroupReportReasons
import com.example.data.formatDateHeader
import com.example.data.formatTimeOnly

private val URL_REGEX = Regex("""(https?://[^\s<>]+|huzaifchat://[^\s<>]+|www\.[^\s<>]+)""", RegexOption.IGNORE_CASE)
private val DOC_EXTENSIONS = listOf(".pdf", ".doc", ".docx", ".xls", ".xlsx", ".ppt", ".pptx", ".txt", ".zip", ".csv")
private val IMAGE_EXTENSIONS = listOf(".jpg", ".jpeg", ".png", ".gif", ".webp")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatMediaLinksDocsSheet(
    chatTitle: String,
    messages: List<ChatMessage>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var tabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf("Media", "Links", "Docs")

    val extractedLinks = remember(messages) {
        messages
            .filter { !it.deleted && !it.isSystemMessage }
            .flatMap { msg ->
                URL_REGEX.findAll(msg.text).map { it.value.trimEnd('.', ',', ')', ';') }.toList()
                    .map { url -> url to msg }
            }
            .distinctBy { it.first }
    }
    val mediaLinks = remember(extractedLinks) {
        extractedLinks.filter { (url, _) ->
            val low = url.lowercase().substringBefore('?')
            IMAGE_EXTENSIONS.any { low.endsWith(it) }
        }
    }
    val docLinks = remember(extractedLinks) {
        extractedLinks.filter { (url, _) ->
            val low = url.lowercase().substringBefore('?')
            DOC_EXTENSIONS.any { low.endsWith(it) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("chat_media_links_docs_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = "Media, links, and docs",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Text(
                text = chatTitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
            )
            Spacer(Modifier.height(10.dp))
            TabRow(selectedTabIndex = tabIndex) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = tabIndex == idx,
                        onClick = { tabIndex = idx },
                        text = { Text(label) },
                        modifier = Modifier.testTag("media_docs_tab_${label.lowercase()}"),
                    )
                }
            }

            val itemsToShow = when (tabIndex) {
                0 -> mediaLinks
                1 -> extractedLinks
                else -> docLinks
            }
            if (itemsToShow.isEmpty()) {
                val (icon, emptyText) = when (tabIndex) {
                    0 -> Icons.Outlined.PhotoLibrary to "No media shared in this chat yet."
                    1 -> Icons.Outlined.Link to "No links shared in this chat yet."
                    else -> Icons.Outlined.Description to "No documents shared in this chat yet."
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 40.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = emptyText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(itemsToShow, key = { it.first }) { (url, msg) ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    val normalized = if (url.startsWith("www.", ignoreCase = true)) "https://$url" else url
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized)))
                                    }.onFailure {
                                        Toast.makeText(context, "Could not open link", Toast.LENGTH_SHORT).show()
                                    }
                                },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(14.dp),
                            ) {
                                Icon(
                                    imageVector = when (tabIndex) {
                                        0 -> Icons.Outlined.PhotoLibrary
                                        2 -> Icons.Outlined.Description
                                        else -> Icons.Outlined.Link
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = url,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${formatDateHeader(msg.createdAt)} · ${formatTimeOnly(msg.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.OpenInNew,
                                    contentDescription = "Open",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatThemeSheet(
    selectedKey: String,
    isDark: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("chat_theme_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
        ) {
            Text("Chat theme", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Personalize the background and bubble accent for this chat only.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            ChatThemePresets.forEach { preset ->
                val isSelected = preset.key == selectedKey
                val bubble = Color(if (isDark) preset.outgoingDarkHex else preset.outgoingLightHex)
                val canvas = Color(if (isDark) preset.canvasDarkHex else preset.canvasLightHex)
                val accent = Color(preset.accentHex)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onSelect(preset.key)
                            onDismiss()
                        }
                        .testTag("chat_theme_option_${preset.key}"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(canvas)
                                .border(2.dp, accent, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bubble),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChatDisappearingDialog(
    currentOption: DisappearingOption,
    canEdit: Boolean,
    onSelect: (DisappearingOption) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Disappearing messages") },
        text = {
            Column {
                Text(
                    text = if (canEdit) {
                        "New messages in this chat will disappear after the selected duration."
                    } else {
                        "Only group admins can change disappearing messages."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                DisappearingOption.entries.forEach { option ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = canEdit) {
                                onSelect(option)
                                onDismiss()
                            }
                            .padding(vertical = 4.dp),
                    ) {
                        RadioButton(
                            selected = option == currentOption,
                            enabled = canEdit,
                            onClick = {
                                if (canEdit) {
                                    onSelect(option)
                                    onDismiss()
                                }
                            },
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(option.label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun ReportTargetDialog(
    title: String,
    subtitle: String,
    onSubmit: (reason: String, details: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedReason by remember { mutableStateOf(GroupReportReasons.first()) }
    var details by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                GroupReportReasons.forEach { reason ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedReason = reason }
                            .padding(vertical = 2.dp),
                    ) {
                        RadioButton(
                            selected = selectedReason == reason,
                            onClick = { selectedReason = reason },
                        )
                        Text(reason, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it.take(500) },
                    label = { Text("Details (optional)") },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSubmit(selectedReason, details)
                    onDismiss()
                },
                modifier = Modifier.testTag("confirm_report_button"),
            ) {
                Text("Report", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun ClearChatDialog(
    chatTitle: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clear this chat?") },
        text = {
            Text("Messages in \"$chatTitle\" will be cleared only for you. Other participants will still see the full conversation.")
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                modifier = Modifier.testTag("confirm_clear_chat_button"),
            ) {
                Text("Clear for me", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListsSheet(
    chatId: String,
    chatTitle: String,
    lists: List<ChatList>,
    onCreateList: (String) -> Unit,
    onToggleChat: (ChatList, Boolean) -> Unit,
    onDeleteList: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var newListName by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("chat_lists_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.PlaylistAddCheck, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Add to list", style = MaterialTheme.typography.headlineSmall)
            }
            Text(
                text = "Organize \"$chatTitle\" into private lists only you can see.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = newListName,
                    onValueChange = { newListName = it.take(40) },
                    placeholder = { Text("New list name (e.g. Work)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("new_list_name_input"),
                )
                Button(
                    onClick = {
                        val trimmed = newListName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreateList(trimmed)
                            newListName = ""
                        }
                    },
                    enabled = newListName.trim().isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("create_chat_list_button"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Create list")
                }
            }
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            if (lists.isEmpty()) {
                Text(
                    text = "No lists yet. Create one above to organize your chats.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                ) {
                    items(lists, key = { it.id }) { list ->
                        val included = chatId in list.chatIds
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleChat(list, !included) }
                                .padding(vertical = 6.dp),
                        ) {
                            Checkbox(
                                checked = included,
                                onCheckedChange = { checked -> onToggleChat(list, checked) },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(list.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${list.chatIds.size} chat${if (list.chatIds.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onDeleteList(list.id) }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete list ${list.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

fun exportChatTranscript(
    context: Context,
    chatTitle: String,
    messages: List<ChatMessage>,
    senderNameFor: (String) -> String,
) {
    val lines = buildString {
        appendLine("Huzaifchat export — $chatTitle")
        appendLine("Messages: ${messages.size}")
        appendLine()
        messages.forEach { msg ->
            if (msg.isSystemMessage) {
                appendLine("[${formatDateHeader(msg.createdAt)} ${formatTimeOnly(msg.createdAt)}] * ${msg.text}")
            } else {
                val sender = senderNameFor(msg.senderId)
                val body = if (msg.deleted) "This message was deleted" else msg.text
                appendLine("[${formatDateHeader(msg.createdAt)} ${formatTimeOnly(msg.createdAt)}] $sender: $body")
            }
        }
    }
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Huzaifchat — $chatTitle")
        putExtra(Intent.EXTRA_TEXT, lines)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Export chat"))
}

fun pinChatShortcut(
    context: Context,
    chatId: String,
    peerUid: String,
    isGroup: Boolean,
    title: String,
): Boolean {
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
        return false
    }
    val launchIntent = Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        putExtra(EXTRA_OPEN_CHAT_ID, chatId)
        putExtra(EXTRA_OPEN_PEER_UID, peerUid)
        putExtra(EXTRA_OPEN_IS_GROUP, isGroup)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val shortcut = ShortcutInfoCompat.Builder(context, "chat_$chatId")
        .setShortLabel(title.take(18).ifBlank { "Chat" })
        .setLongLabel(title.take(40).ifBlank { "Huzaifchat" })
        .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
        .setIntent(launchIntent)
        .build()
    return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
}

const val EXTRA_OPEN_CHAT_ID = "extra_open_chat_id"
const val EXTRA_OPEN_PEER_UID = "extra_open_peer_uid"
const val EXTRA_OPEN_IS_GROUP = "extra_open_is_group"
