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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.example.data.GroupIconPresets
import com.example.data.ImageEncoder
import com.example.data.UserProfile
import com.example.ui.components.GroupAvatar
import com.example.ui.components.UserAvatar
import com.example.ui.components.groupIconVector
import com.example.ui.viewmodel.UsernameLookupState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateGroupSheet(
    lookupState: UsernameLookupState,
    isCreating: Boolean,
    onSearchUsername: (String) -> Unit,
    onResetLookup: () -> Unit,
    onCreateGroup: (
        name: String,
        iconKey: String,
        members: List<UserProfile>,
        description: String,
        photoBase64: String?,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var groupName by remember { mutableStateOf("") }
    var groupDescription by remember { mutableStateOf("") }
    var selectedIconKey by remember { mutableStateOf(GroupIconPresets.first().key) }
    var groupPhotoBase64 by remember { mutableStateOf<String?>(null) }
    var isEncodingPhoto by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }
    var usernameInput by remember { mutableStateOf("") }
    val selectedMembers = remember { mutableStateListOf<UserProfile>() }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isEncodingPhoto = true
        photoError = null
        scope.launch {
            ImageEncoder.encodeGroupPhoto(context, uri)
                .onSuccess { groupPhotoBase64 = it }
                .onFailure { photoError = it.message ?: "Could not load photo." }
            isEncodingPhoto = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("create_group_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
        ) {
            Text(
                text = "New group",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Choose a name, photo or icon, and add members by their exact username.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                GroupAvatar(
                    iconKey = selectedIconKey,
                    groupName = groupName.ifBlank { "Group" },
                    photoBase64 = groupPhotoBase64,
                    size = 56.dp,
                )
                Spacer(Modifier.width(12.dp))
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it.take(80) },
                    label = { Text("Group name") },
                    placeholder = { Text("Weekend Squad") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("group_name_input"),
                )
            }

            Spacer(Modifier.height(10.dp))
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
                    enabled = !isEncodingPhoto && !isCreating,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("create_group_photo_button"),
                ) {
                    if (isEncodingPhoto) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Loading…")
                    } else {
                        Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (groupPhotoBase64 == null) "Add photo" else "Change photo")
                    }
                }
                if (groupPhotoBase64 != null) {
                    TextButton(
                        onClick = { groupPhotoBase64 = null },
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Remove")
                    }
                }
            }
            if (photoError != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = photoError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = groupDescription,
                onValueChange = { groupDescription = it.take(300) },
                label = { Text("Description (optional)") },
                placeholder = { Text("What is this group about?") },
                maxLines = 3,
                shape = RoundedCornerShape(16.dp),
                supportingText = { Text("${groupDescription.length}/300") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("group_description_input"),
            )

            Spacer(Modifier.height(10.dp))
            Text(
                text = "Fallback icon",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GroupIconPresets.forEach { preset ->
                    val selected = selectedIconKey == preset.key
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(preset.bgHex))
                            .then(
                                if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                else Modifier
                            )
                            .clickable { selectedIconKey = preset.key },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = groupIconVector(preset.key),
                            contentDescription = preset.label,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = "Add members by exact username",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = usernameInput,
                    onValueChange = { usernameInput = it },
                    placeholder = { Text("huz_4829173") },
                    leadingIcon = { Icon(Icons.Outlined.AlternateEmail, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Search,
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = { onSearchUsername(usernameInput) }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("group_member_username_input"),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onSearchUsername(usernameInput) },
                    enabled = lookupState !is UsernameLookupState.Searching,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("group_member_find_button"),
                ) {
                    if (lookupState is UsernameLookupState.Searching) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Text("Find")
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            when (lookupState) {
                is UsernameLookupState.Idle, UsernameLookupState.Searching -> Unit
                is UsernameLookupState.NotFound -> {
                    Text(
                        text = "No Huzaifchat account found for \"${lookupState.username}\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is UsernameLookupState.Error -> {
                    Text(
                        text = lookupState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                is UsernameLookupState.Found -> {
                    val foundUid = lookupState.profile.userId.ifBlank { lookupState.profile.id }
                    val alreadyAdded = selectedMembers.any { (it.userId.ifBlank { it.id }) == foundUid }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            UserAvatar(
                                name = lookupState.profile.displayName,
                                photoUrl = lookupState.profile.photoUrl,
                                photoBase64 = lookupState.profile.photoBase64,
                                size = 40.dp,
                                showOnlineDot = false,
                                isOnline = false,
                                ringColor = MaterialTheme.colorScheme.primaryContainer,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lookupState.profile.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (lookupState.profile.username.isNotBlank()) {
                                    Text(
                                        text = lookupState.profile.username,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                            TextButton(
                                enabled = !alreadyAdded,
                                onClick = {
                                    if (!alreadyAdded) {
                                        selectedMembers.add(lookupState.profile)
                                    }
                                    usernameInput = ""
                                    onResetLookup()
                                },
                                modifier = Modifier.testTag("add_found_group_member_button"),
                            ) {
                                Text(if (alreadyAdded) "Added" else "Add", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (selectedMembers.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    selectedMembers.forEach { member ->
                        InputChip(
                            selected = true,
                            onClick = { selectedMembers.remove(member) },
                            label = { Text(member.displayName, maxLines = 1) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Remove ${member.displayName}",
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            val canCreate = groupName.trim().isNotEmpty() && !isCreating && !isEncodingPhoto
            Button(
                onClick = {
                    onCreateGroup(
                        groupName.trim(),
                        selectedIconKey,
                        selectedMembers.toList(),
                        groupDescription.trim(),
                        groupPhotoBase64,
                    )
                },
                enabled = canCreate,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("create_group_submit_button"),
            ) {
                if (isCreating) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Creating…")
                } else {
                    Text(
                        if (selectedMembers.isEmpty()) "Create group"
                        else "Create group (${selectedMembers.size + 1} members)"
                    )
                }
            }
        }
    }
}

