package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StarredMessage
import com.example.data.StatusPrivacyMode
import com.example.data.StatusPrivacySettings
import com.example.data.formatDateHeader
import com.example.data.formatTimeOnly
import com.example.ui.components.UserAvatar

data class ContactOption(
    val uid: String,
    val displayName: String,
    val photoUrl: String?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusPrivacySheet(
    currentSettings: StatusPrivacySettings,
    contacts: List<ContactOption>,
    isSaving: Boolean,
    onSave: (StatusPrivacySettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedMode by remember(currentSettings) { mutableStateOf(currentSettings.parsedMode) }
    var exceptSet by remember(currentSettings) { mutableStateOf(currentSettings.exceptUids.toSet()) }
    var onlyShareSet by remember(currentSettings) { mutableStateOf(currentSettings.onlyShareWithUids.toSet()) }
    var closeFriendsSet by remember(currentSettings) { mutableStateOf(currentSettings.closeFriendsUids.toSet()) }
    var allowSharing by remember(currentSettings) { mutableStateOf(currentSettings.allowSharing) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("status_privacy_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Status privacy",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Choose who can see your status updates. \"My contacts\" means people you have chatted with.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))

            StatusPrivacyMode.entries.forEach { mode ->
                val countBadge = when (mode) {
                    StatusPrivacyMode.CONTACTS_EXCEPT -> exceptSet.size.takeIf { it > 0 }?.let { "$it excluded" }
                    StatusPrivacyMode.ONLY_SHARE_WITH -> onlyShareSet.size.takeIf { it > 0 }?.let { "$it selected" }
                    StatusPrivacyMode.CLOSE_FRIENDS -> closeFriendsSet.size.takeIf { it > 0 }?.let { "$it friends" }
                    StatusPrivacyMode.MY_CONTACTS -> null
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { selectedMode = mode }
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                        .testTag("status_privacy_mode_${mode.wireValue}"),
                ) {
                    RadioButton(
                        selected = selectedMode == mode,
                        onClick = { selectedMode = mode },
                    )
                    Spacer(Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = mode.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (countBadge != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = countBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }

            if (selectedMode != StatusPrivacyMode.MY_CONTACTS) {
                Spacer(Modifier.height(10.dp))
                val listLabel = when (selectedMode) {
                    StatusPrivacyMode.CONTACTS_EXCEPT -> "Select contacts to exclude"
                    StatusPrivacyMode.ONLY_SHARE_WITH -> "Select contacts to share with"
                    StatusPrivacyMode.CLOSE_FRIENDS -> "Select close friends"
                    StatusPrivacyMode.MY_CONTACTS -> ""
                }
                val activeSet = when (selectedMode) {
                    StatusPrivacyMode.CONTACTS_EXCEPT -> exceptSet
                    StatusPrivacyMode.ONLY_SHARE_WITH -> onlyShareSet
                    StatusPrivacyMode.CLOSE_FRIENDS -> closeFriendsSet
                    StatusPrivacyMode.MY_CONTACTS -> emptySet()
                }
                Text(
                    text = listLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
                if (contacts.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Start a chat with someone first to add them to your contact list.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                        ) {
                            contacts.forEachIndexed { idx, contact ->
                                val checked = contact.uid in activeSet
                                val toggle = {
                                    val next = if (checked) activeSet - contact.uid else activeSet + contact.uid
                                    when (selectedMode) {
                                        StatusPrivacyMode.CONTACTS_EXCEPT -> exceptSet = next
                                        StatusPrivacyMode.ONLY_SHARE_WITH -> onlyShareSet = next
                                        StatusPrivacyMode.CLOSE_FRIENDS -> closeFriendsSet = next
                                        StatusPrivacyMode.MY_CONTACTS -> Unit
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = toggle)
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    UserAvatar(
                                        name = contact.displayName,
                                        photoUrl = contact.photoUrl,
                                        size = 38.dp,
                                        showOnlineDot = false,
                                        isOnline = false,
                                        ringColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = contact.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { toggle() },
                                    )
                                }
                                if (idx < contacts.lastIndex) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.padding(start = 62.dp, end = 12.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Spacer(Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { allowSharing = !allowSharing }
                    .padding(vertical = 6.dp)
                    .testTag("status_allow_sharing_row"),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Allow sharing",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Let viewers share your status updates with others",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = allowSharing,
                    onCheckedChange = { allowSharing = it },
                    modifier = Modifier.testTag("status_allow_sharing_switch"),
                )
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    onSave(
                        StatusPrivacySettings(
                            mode = selectedMode.wireValue,
                            exceptUids = exceptSet.toList(),
                            onlyShareWithUids = onlyShareSet.toList(),
                            closeFriendsUids = closeFriendsSet.toList(),
                            allowSharing = allowSharing,
                        )
                    )
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_status_privacy_button"),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Saving…")
                } else {
                    Text("Save privacy settings")
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Changes apply to new status updates you post.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarredMessagesSheet(
    starredMessages: List<StarredMessage>,
    onOpenChat: (chatId: String, peerUid: String, isGroup: Boolean) -> Unit,
    onUnstar: (starId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("starred_messages_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Starred messages",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            if (starredMessages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Outlined.StarOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "No starred messages yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Long-press any message in a chat and tap Star to keep it handy here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { Spacer(Modifier.height(4.dp)) }
                    items(starredMessages, key = { it.id }) { star ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    onDismiss()
                                    onOpenChat(star.chatId, star.peerUid, star.isGroup)
                                }
                                .testTag("starred_message_item"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.padding(14.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = "${star.senderName} · ${star.chatTitle}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "${formatDateHeader(star.messageCreatedAt ?: star.starredAt)} ${formatTimeOnly(star.messageCreatedAt ?: star.starredAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = star.text.ifBlank { "(Message)" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { onUnstar(star.id) },
                                    modifier = Modifier.testTag("unstar_message_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = "Remove star",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
