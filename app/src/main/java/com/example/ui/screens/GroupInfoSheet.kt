package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Chat
import com.example.data.DisappearingOption
import com.example.data.GroupIconPresets
import com.example.data.GroupReportReasons
import com.example.data.ImageEncoder
import com.example.data.UserProfile
import com.example.ui.components.GroupAvatar
import com.example.ui.components.UserAvatar
import com.example.ui.components.groupIconVector
import com.example.ui.viewmodel.UsernameLookupState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInfoSheet(
    chat: Chat,
    currentUserId: String,
    memberProfiles: Map<String, UserProfile>,
    lookupState: UsernameLookupState,
    pendingRequestCount: Int,
    onUpdateGroupInfo: (
        name: String,
        iconKey: String,
        description: String,
        photoBase64: String?,
        clearPhoto: Boolean,
    ) -> Unit,
    onSetDisappearingDuration: (DisappearingOption) -> Unit,
    onToggleMute: (currentlyMuted: Boolean) -> Unit,
    onToggleMediaVisibility: (currentlyHidden: Boolean) -> Unit,
    onOpenPermissions: () -> Unit,
    onSearchMessages: () -> Unit,
    onSearchMember: (String) -> Unit,
    onAddMember: (UserProfile) -> Unit,
    onRemoveMember: (uid: String, displayName: String) -> Unit,
    onSetAdmin: (uid: String, displayName: String, makeAdmin: Boolean) -> Unit,
    onTransferOwnership: (newOwnerUid: String, newOwnerName: String, onDone: () -> Unit) -> Unit,
    onReportGroup: (reason: String, details: String, onDone: () -> Unit) -> Unit,
    onLeaveGroup: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val members = chat.effectiveMemberUids
    val amOwner = chat.isOwner(currentUserId)
    val amAdmin = chat.isAdmin(currentUserId)
    val canEdit = chat.canUserEditSettings(currentUserId)
    val canAdd = chat.canUserAddMembers(currentUserId)
    val isMuted = chat.isMutedFor(currentUserId)
    val isMediaHidden = chat.isMediaHiddenFor(currentUserId)
    val ownerMustTransfer = amOwner && members.size > 1

    var editName by remember(chat.groupName) { mutableStateOf(chat.groupName) }
    var editIconKey by remember(chat.groupIconKey) { mutableStateOf(chat.groupIconKey) }
    var editDescription by remember(chat.groupDescription) { mutableStateOf(chat.groupDescription) }
    var pendingPhotoBase64 by remember(chat.groupPhotoBase64) { mutableStateOf<String?>(null) }
    var clearPhoto by remember(chat.groupPhotoBase64) { mutableStateOf(false) }
    var isEncodingPhoto by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }

    var addUsernameInput by remember { mutableStateOf("") }
    var memberSearchQuery by remember { mutableStateOf("") }
    var showLeaveDialog by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    val displayedPhoto = when {
        clearPhoto -> null
        pendingPhotoBase64 != null -> pendingPhotoBase64
        else -> chat.groupPhotoBase64
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isEncodingPhoto = true
        photoError = null
        scope.launch {
            ImageEncoder.encodeGroupPhoto(context, uri)
                .onSuccess { base64 ->
                    pendingPhotoBase64 = base64
                    clearPhoto = false
                }
                .onFailure { err -> photoError = err.message ?: "Could not load photo." }
            isEncodingPhoto = false
        }
    }

    val filteredMembers = remember(members, memberProfiles, memberSearchQuery) {
        val q = memberSearchQuery.trim().lowercase()
        val sorted = members.sortedWith(
            compareBy<String>(
                { if (chat.isOwner(it)) 0 else if (chat.isAdmin(it)) 1 else 2 },
                { if (it == currentUserId) 0 else 1 },
                { (memberProfiles[it]?.displayName ?: chat.snippetFor(it).displayName).lowercase() },
            )
        )
        if (q.isEmpty()) sorted
        else sorted.filter { uid ->
            val name = (memberProfiles[uid]?.displayName ?: chat.snippetFor(uid).displayName).lowercase()
            val username = memberProfiles[uid]?.username.orEmpty().lowercase()
            name.contains(q) || username.contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("group_info_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                GroupAvatar(
                    iconKey = if (canEdit) editIconKey else chat.groupIconKey,
                    groupName = chat.groupName,
                    photoBase64 = if (canEdit) displayedPhoto else chat.groupPhotoBase64,
                    size = 64.dp,
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = chat.groupName.ifBlank { "Group Chat" },
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append("Group · ${members.size} ${if (members.size == 1) "member" else "members"}")
                            if (chat.disappearingDurationSec > 0) {
                                append(" · ${chat.disappearingOption().shortLabel}")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!canEdit && chat.groupDescription.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = chat.groupDescription,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            // Quick Actions Row (Search messages + Group permissions for admins)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onSearchMessages,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("group_search_messages_button"),
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Search", maxLines = 1)
                }
                if (amAdmin) {
                    Button(
                        onClick = onOpenPermissions,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("open_group_permissions_button"),
                    ) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (pendingRequestCount > 0) "Perms ($pendingRequestCount)" else "Permissions",
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Spacer(Modifier.height(6.dp))

            // Mute Notifications Toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleMute(isMuted) }
                    .padding(vertical = 8.dp)
                    .testTag("group_mute_toggle_row"),
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.Outlined.NotificationsOff else Icons.Outlined.NotificationsActive,
                    contentDescription = null,
                    tint = if (isMuted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mute notifications", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        if (isMuted) "Muted for you" else "Notifications active",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = isMuted,
                    onCheckedChange = { onToggleMute(isMuted) },
                    modifier = Modifier.testTag("group_mute_switch"),
                )
            }

            // Media Visibility Toggle (per user)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleMediaVisibility(isMediaHidden) }
                    .padding(vertical = 8.dp)
                    .testTag("group_media_visibility_row"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.PermMedia,
                    contentDescription = null,
                    tint = if (!isMediaHidden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Media visibility", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        if (isMediaHidden) "Hidden from gallery" else "Show newly downloaded media",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = !isMediaHidden,
                    onCheckedChange = { onToggleMediaVisibility(isMediaHidden) },
                    modifier = Modifier.testTag("group_media_visibility_switch"),
                )
            }

            // Disappearing Messages Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = canEdit) { showDisappearingDialog = true }
                    .padding(vertical = 10.dp)
                    .testTag("group_disappearing_row"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Timer,
                    contentDescription = null,
                    tint = if (chat.disappearingDurationSec > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Disappearing messages", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        chat.disappearingOption().label + if (!canEdit) " · Admins only" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Editable Group Settings (Admins or Everyone depending on whoCanEditSettings)
            if (canEdit) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Group settings",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isEncodingPhoto,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("edit_group_photo_button"),
                    ) {
                        if (isEncodingPhoto) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Loading…")
                        } else {
                            Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (displayedPhoto.isNullOrBlank()) "Add photo" else "Change photo")
                        }
                    }
                    if (!displayedPhoto.isNullOrBlank()) {
                        TextButton(
                            onClick = {
                                pendingPhotoBase64 = null
                                clearPhoto = true
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("remove_group_photo_button"),
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Remove")
                        }
                    }
                }
                if (photoError != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(photoError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it.take(80) },
                    label = { Text("Group name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_group_name_input"),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = editDescription,
                    onValueChange = { editDescription = it.take(300) },
                    label = { Text("Group description") },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    supportingText = { Text("${editDescription.length}/300") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_group_description_input"),
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroupIconPresets.forEach { preset ->
                        val selected = editIconKey == preset.key
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(preset.bgHex))
                                .then(
                                    if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .clickable { editIconKey = preset.key },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = groupIconVector(preset.key),
                                contentDescription = preset.label,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                val photoChanged = pendingPhotoBase64 != null || (clearPhoto && !chat.groupPhotoBase64.isNullOrBlank())
                val hasInfoChanges = editName.trim().isNotEmpty() && (
                    editName.trim() != chat.groupName ||
                        editIconKey != chat.groupIconKey ||
                        editDescription.trim() != chat.groupDescription.trim() ||
                        photoChanged
                    )
                if (hasInfoChanges) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onUpdateGroupInfo(
                                editName.trim(),
                                editIconKey,
                                editDescription.trim(),
                                pendingPhotoBase64,
                                clearPhoto,
                            )
                            pendingPhotoBase64 = null
                            clearPhoto = false
                        },
                        enabled = !isEncodingPhoto,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("save_group_info_button"),
                    ) {
                        Text("Save changes")
                    }
                }
            }

            // Add member by exact username (honors whoCanAddMembers & admin approval)
            if (canAdd) {
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (!amAdmin && chat.requireAdminApproval) {
                        "Request new member (admin approval required)"
                    } else {
                        "Add member by exact username"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = addUsernameInput,
                        onValueChange = { addUsernameInput = it },
                        placeholder = { Text("huz_4829173") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Search,
                        ),
                        keyboardActions = KeyboardActions(onSearch = { onSearchMember(addUsernameInput) }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("group_info_add_username_input"),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onSearchMember(addUsernameInput) },
                        enabled = lookupState !is UsernameLookupState.Searching,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("group_info_find_button"),
                    ) {
                        Text("Find")
                    }
                }
                Spacer(Modifier.height(8.dp))
                when (lookupState) {
                    is UsernameLookupState.Idle, UsernameLookupState.Searching -> Unit
                    is UsernameLookupState.NotFound -> Text(
                        "No user found for \"${lookupState.username}\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    is UsernameLookupState.Error -> Text(
                        lookupState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    is UsernameLookupState.Found -> {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        lookupState.profile.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (lookupState.profile.username.isNotBlank()) {
                                        Text(
                                            lookupState.profile.username,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        onAddMember(lookupState.profile)
                                        addUsernameInput = ""
                                    },
                                    modifier = Modifier.testTag("group_info_confirm_add_button"),
                                ) {
                                    Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (!amAdmin && chat.requireAdminApproval) "Request" else "Add")
                                }
                            }
                        }
                    }
                }
            }

            // Members List + Search Members
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Members (${members.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            if (members.size > 3) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = memberSearchQuery,
                    onValueChange = { memberSearchQuery = it },
                    placeholder = { Text("Search members") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("group_search_members_input"),
                )
            }
            Spacer(Modifier.height(6.dp))

            filteredMembers.forEach { uid ->
                val isMemberOwner = chat.isOwner(uid)
                val isMemberAdmin = chat.isAdmin(uid)
                val roleLabel = chat.roleLabel(uid)
                val isMe = uid == currentUserId
                val live = memberProfiles[uid]
                val snippet = chat.snippetFor(uid)
                val displayName = live?.displayName ?: snippet.displayName
                val shownName = if (isMe) "You" else displayName
                val photo = live?.photoUrl ?: snippet.photoUrl
                var showMemberMenu by remember { mutableStateOf(false) }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                ) {
                    UserAvatar(
                        name = displayName,
                        photoUrl = photo,
                        photoBase64 = live?.photoBase64,
                        size = 42.dp,
                        showOnlineDot = false,
                        isOnline = false,
                        ringColor = MaterialTheme.colorScheme.surface,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = shownName,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val username = live?.username.orEmpty()
                        if (username.isNotBlank()) {
                            Text(
                                text = username,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (roleLabel != null) {
                        Surface(
                            color = if (isMemberOwner) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = roleLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isMemberOwner) MaterialTheme.colorScheme.onTertiaryContainer
                                else MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    // Nobody can remove or demote the Owner.
                    if (amAdmin && !isMe && !isMemberOwner) {
                        Box {
                            IconButton(
                                onClick = { showMemberMenu = true },
                                modifier = Modifier.testTag("member_menu_$uid"),
                            ) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = "Member actions")
                            }
                            DropdownMenu(
                                expanded = showMemberMenu,
                                onDismissRequest = { showMemberMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (isMemberAdmin) "Dismiss as admin" else "Make Group Admin") },
                                    leadingIcon = { Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null) },
                                    onClick = {
                                        showMemberMenu = false
                                        onSetAdmin(uid, displayName, !isMemberAdmin)
                                    },
                                )
                                if (amOwner) {
                                    DropdownMenuItem(
                                        text = { Text("Transfer ownership") },
                                        leadingIcon = { Icon(Icons.Outlined.SwapHoriz, contentDescription = null) },
                                        onClick = {
                                            showMemberMenu = false
                                            onTransferOwnership(uid, displayName) {}
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Remove from group", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.PersonRemove, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    },
                                    onClick = {
                                        showMemberMenu = false
                                        onRemoveMember(uid, displayName)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Danger Zone: Transfer / Exit / Report
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Spacer(Modifier.height(10.dp))

            if (ownerMustTransfer) {
                OutlinedButton(
                    onClick = { showTransferDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("transfer_ownership_button"),
                ) {
                    Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Transfer ownership")
                }
                Spacer(Modifier.height(8.dp))
            }

            TextButton(
                onClick = {
                    if (ownerMustTransfer) showTransferDialog = true else showLeaveDialog = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("exit_group_button"),
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.ExitToApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Exit group", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
            }

            TextButton(
                onClick = { showReportDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("report_group_button"),
            ) {
                Icon(
                    Icons.Outlined.Flag,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Report group", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text("Exit ${chat.groupName}?") },
            text = { Text("You will no longer receive messages from this group.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveDialog = false
                        onLeaveGroup()
                    },
                    modifier = Modifier.testTag("confirm_exit_group_button"),
                ) {
                    Text("Exit", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showTransferDialog) {
        val candidates = members.filter { it != currentUserId }
        var selectedUid by remember { mutableStateOf(candidates.firstOrNull().orEmpty()) }
        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            title = { Text("Transfer ownership first") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "As the owner, choose another member to take ownership before exiting.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    candidates.forEach { uid ->
                        val label = memberProfiles[uid]?.displayName ?: chat.snippetFor(uid).displayName
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedUid = uid }
                                .padding(vertical = 4.dp),
                        ) {
                            RadioButton(selected = selectedUid == uid, onClick = { selectedUid = uid })
                            Spacer(Modifier.width(8.dp))
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = selectedUid.isNotBlank(),
                    onClick = {
                        val name = memberProfiles[selectedUid]?.displayName ?: chat.snippetFor(selectedUid).displayName
                        showTransferDialog = false
                        onTransferOwnership(selectedUid, name) {}
                    },
                    modifier = Modifier.testTag("confirm_transfer_owner_button"),
                ) {
                    Text("Transfer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTransferDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showDisappearingDialog) {
        AlertDialog(
            onDismissRequest = { showDisappearingDialog = false },
            title = { Text("Disappearing messages") },
            text = {
                Column {
                    Text(
                        "New messages sent in this group will disappear after the selected timer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    DisappearingOption.entries.forEach { option ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showDisappearingDialog = false
                                    onSetDisappearingDuration(option)
                                }
                                .padding(vertical = 6.dp)
                                .testTag("disappearing_opt_${option.seconds}"),
                        ) {
                            RadioButton(
                                selected = chat.disappearingOption() == option,
                                onClick = {
                                    showDisappearingDialog = false
                                    onSetDisappearingDuration(option)
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(option.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDisappearingDialog = false }) { Text("Close") }
            },
        )
    }

    if (showReportDialog) {
        var selectedReason by remember { mutableStateOf(GroupReportReasons.first()) }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report ${chat.groupName}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GroupReportReasons.forEach { reason ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedReason = reason }
                                .padding(vertical = 2.dp),
                        ) {
                            RadioButton(selected = selectedReason == reason, onClick = { selectedReason = reason })
                            Spacer(Modifier.width(6.dp))
                            Text(reason, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = details,
                        onValueChange = { details = it.take(500) },
                        label = { Text("Details (optional)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onReportGroup(selectedReason, details) {
                            showReportDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_report_group_button"),
                ) {
                    Text("Report", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
            },
        )
    }
}
