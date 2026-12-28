package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HowToReg
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Chat
import com.example.data.JoinRequest
import com.example.data.inviteLinkFor
import com.example.ui.components.QrCodeImage
import com.example.ui.components.UserAvatar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupPermissionsSheet(
    chat: Chat,
    joinRequests: List<JoinRequest>,
    onSetWhoCanAddMembers: (String) -> Unit,
    onSetRequireAdminApproval: (Boolean) -> Unit,
    onSetOnlyAdminsCanSend: (Boolean) -> Unit,
    onSetNewMembersSeeHistory: (Boolean) -> Unit,
    onSetWhoCanEditSettings: (String) -> Unit,
    onApproveRequest: (JoinRequest) -> Unit,
    onRejectRequest: (JoinRequest) -> Unit,
    onEnsureInviteCode: () -> Unit,
    onResetInviteCode: () -> Unit,
    onCopiedNotice: () -> Unit,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showResetConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(chat.inviteCode) {
        if (chat.inviteCode.isBlank()) {
            onEnsureInviteCode()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("group_permissions_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("group_permissions_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to group info")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Group permissions",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        text = "Admins only · Enforced by server rules",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Spacer(Modifier.height(14.dp))

            // 1. Add new members: Everyone / Only admins
            PermissionChoiceRow(
                icon = Icons.Outlined.PersonAdd,
                title = "Add new members",
                subtitle = "Who can add people directly to this group",
                selectedValue = chat.whoCanAddMembers,
                onSelect = onSetWhoCanAddMembers,
                everyoneTag = "perm_add_everyone",
                adminsTag = "perm_add_admins",
            )

            Spacer(Modifier.height(12.dp))

            // 2. Require admin approval for new members: On / Off
            PermissionToggleRow(
                icon = Icons.Outlined.HowToReg,
                title = "Require admin approval",
                subtitle = "New members must be approved by an admin before joining",
                checked = chat.requireAdminApproval,
                onCheckedChange = onSetRequireAdminApproval,
                testTag = "perm_admin_approval_switch",
            )

            Spacer(Modifier.height(12.dp))

            // 3. Send new messages: Everyone / Only admins
            PermissionChoiceRow(
                icon = Icons.Outlined.Lock,
                title = "Send new messages",
                subtitle = "Choose who can post messages in this group",
                selectedValue = if (chat.onlyAdminsCanSend) "admins" else "everyone",
                onSelect = { choice -> onSetOnlyAdminsCanSend(choice == "admins") },
                everyoneTag = "perm_send_everyone",
                adminsTag = "perm_send_admins",
            )

            Spacer(Modifier.height(12.dp))

            // 4. New members can see message history: On / Off
            PermissionToggleRow(
                icon = Icons.Outlined.History,
                title = "New members see history",
                subtitle = "Allow newly added members to read older messages",
                checked = chat.newMembersSeeHistory,
                onCheckedChange = onSetNewMembersSeeHistory,
                testTag = "perm_see_history_switch",
            )

            Spacer(Modifier.height(12.dp))

            // 5. Edit group settings: Everyone / Only admins
            PermissionChoiceRow(
                icon = Icons.Outlined.Edit,
                title = "Edit group settings",
                subtitle = "Name, photo, description, and disappearing messages",
                selectedValue = chat.whoCanEditSettings,
                onSelect = onSetWhoCanEditSettings,
                everyoneTag = "perm_edit_everyone",
                adminsTag = "perm_edit_admins",
            )

            // Pending Join Requests Queue
            if (joinRequests.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Pending requests (${joinRequests.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                joinRequests.forEach { req ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            UserAvatar(
                                name = req.displayName,
                                photoUrl = req.photoUrl,
                                size = 38.dp,
                                showOnlineDot = false,
                                isOnline = false,
                                ringColor = MaterialTheme.colorScheme.surfaceContainer,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = req.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (req.username.isNotBlank()) req.username
                                    else if (req.source == "invite_link") "Via invite link" else "Added by member",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { onRejectRequest(req) },
                                modifier = Modifier.testTag("reject_request_${req.id}"),
                            ) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "Decline ${req.displayName}",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                            IconButton(
                                onClick = { onApproveRequest(req) },
                                modifier = Modifier.testTag("approve_request_${req.id}"),
                            ) {
                                Icon(
                                    Icons.Outlined.Check,
                                    contentDescription = "Approve ${req.displayName}",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }

            // Invite Link & QR Code Section
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Spacer(Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Invite link & QR code",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(10.dp))

            val inviteLink = if (chat.inviteCode.isNotBlank()) inviteLinkFor(chat.inviteCode) else ""
            if (inviteLink.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp),
                    ) {
                        QrCodeImage(
                            content = inviteLink,
                            size = 172.dp,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = inviteLink,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("group_invite_link_text"),
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(inviteLink))
                                    onCopiedNotice()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("copy_invite_link_button"),
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy")
                            }
                            Button(
                                onClick = {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Join \"${chat.groupName}\" on Huzaifchat:\n$inviteLink",
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Share invite link"))
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("share_invite_link_button"),
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share")
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            onClick = { showResetConfirm = true },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("reset_invite_link_button"),
                        ) {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Reset link", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            } else {
                Text(
                    text = "Generating invite link…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset invite link?") },
            text = {
                Text("The previous link and QR code will stop working immediately. A new link will be generated.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        onResetInviteCode()
                    },
                    modifier = Modifier.testTag("confirm_reset_invite_button"),
                ) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun PermissionChoiceRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selectedValue: String,
    onSelect: (String) -> Unit,
    everyoneTag: String,
    adminsTag: String,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 36.dp),
        ) {
            FilterChip(
                selected = selectedValue == "everyone",
                onClick = { onSelect("everyone") },
                label = { Text("Everyone") },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(everyoneTag),
            )
            FilterChip(
                selected = selectedValue == "admins",
                onClick = { onSelect("admins") },
                label = { Text("Only admins") },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(adminsTag),
            )
        }
    }
}

@Composable
private fun PermissionToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}
