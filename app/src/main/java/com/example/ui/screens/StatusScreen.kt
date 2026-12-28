package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Channel
import com.example.data.StarredMessage
import com.example.data.StatusPrivacySettings
import com.example.data.StatusUpdate
import com.example.data.UserProfile
import com.example.data.formatRelativeAgo
import com.example.ui.components.GroupAvatar
import com.example.ui.components.HuzaifchatLogoMark
import com.example.ui.components.NewStatusSheet
import com.example.ui.components.StatusRingAvatar
import com.example.ui.components.StatusViewerOverlay
import com.example.ui.state.UiState

@Composable
fun StatusScreen(
    currentUserId: String,
    profile: UserProfile?,
    statusesState: UiState<List<StatusUpdate>>,
    peerProfiles: Map<String, UserProfile>,
    statusPrivacy: StatusPrivacySettings = StatusPrivacySettings(),
    isSavingPrivacy: Boolean = false,
    starredMessages: List<StarredMessage> = emptyList(),
    channelsState: UiState<List<Channel>> = UiState.Success(emptyList()),
    followedChannelIds: Set<String> = emptySet(),
    isCreatingChannel: Boolean = false,
    isPostingStatus: Boolean,
    onPostTextStatus: (text: String, bgColorHex: String, fontStyle: String, onDone: () -> Unit) -> Unit,
    onPostPhotoStatus: (caption: String, imageBase64: String, onDone: () -> Unit) -> Unit,
    onMarkStatusViewed: (StatusUpdate) -> Unit,
    onReplyToStatus: (status: StatusUpdate, replyText: String, onResult: (Boolean) -> Unit) -> Unit,
    onDeleteStatus: (String) -> Unit,
    onSaveStatusPrivacy: (StatusPrivacySettings, onDone: () -> Unit) -> Unit = { _, done -> done() },
    onOpenSettingsTab: () -> Unit = {},
    onOpenChat: (chatId: String, peerUid: String, isGroup: Boolean) -> Unit = { _, _, _ -> },
    onUnstarMessage: (String) -> Unit = {},
    onCreateChannel: (name: String, description: String, iconKey: String, photoBase64: String?, onCreated: (String) -> Unit) -> Unit = { _, _, _, _, _ -> },
    onOpenChannel: (String) -> Unit = {},
    onToggleFollowChannel: (Channel, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    var showNewStatusSheet by remember { mutableStateOf(false) }
    var newStatusPhotoMode by remember { mutableStateOf(false) }
    var viewingAuthorId by remember { mutableStateOf<String?>(null) }

    var showUpdatesMenu by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    var showStarredSheet by remember { mutableStateOf(false) }
    var showCreateChannelSheet by remember { mutableStateOf(false) }
    var channelSearchQuery by remember { mutableStateOf("") }

    val allLiveStatuses = (statusesState as? UiState.Success)?.data.orEmpty()
    val viewingStatuses = remember(viewingAuthorId, allLiveStatuses) {
        val authorId = viewingAuthorId ?: return@remember null
        allLiveStatuses
            .filter { it.authorId == authorId }
            .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            .ifEmpty { null }
    }

    val contactOptions = remember(peerProfiles, currentUserId) {
        peerProfiles.entries
            .filter { (uid, _) -> uid.isNotBlank() && uid != currentUserId }
            .map { (uid, p) ->
                ContactOption(
                    uid = uid,
                    displayName = p.displayName.ifBlank { p.username.ifBlank { "Contact" } },
                    photoUrl = p.photoUrl,
                )
            }
            .sortedBy { it.displayName.lowercase() }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    newStatusPhotoMode = false
                    showNewStatusSheet = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag("new_status_fab"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Add status",
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Header: Updates + Overflow Menu (Status privacy, Starred messages, Settings)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HuzaifchatLogoMark(size = 34.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Updates",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("updates_screen_title"),
                    )
                }
                Box {
                    IconButton(
                        onClick = { showUpdatesMenu = true },
                        modifier = Modifier.testTag("updates_more_menu_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Updates options",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    DropdownMenu(
                        expanded = showUpdatesMenu,
                        onDismissRequest = { showUpdatesMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Status privacy") },
                            leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                            onClick = {
                                showUpdatesMenu = false
                                showPrivacySheet = true
                            },
                            modifier = Modifier.testTag("menu_status_privacy"),
                        )
                        DropdownMenuItem(
                            text = { Text("Starred messages") },
                            leadingIcon = { Icon(Icons.Outlined.StarOutline, contentDescription = null) },
                            onClick = {
                                showUpdatesMenu = false
                                showStarredSheet = true
                            },
                            modifier = Modifier.testTag("menu_starred_messages"),
                        )
                        DropdownMenuItem(
                            text = { Text("Settings") },
                            leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                            onClick = {
                                showUpdatesMenu = false
                                onOpenSettingsTab()
                            },
                            modifier = Modifier.testTag("menu_updates_settings"),
                        )
                    }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(bottom = 96.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("status_list"),
            ) {
                // --- Status Section ---
                item(key = "status_section_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Status",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Surface(
                            onClick = { showPrivacySheet = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = statusPrivacy.parsedMode.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                when (statusesState) {
                    is UiState.Loading -> {
                        item(key = "status_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }
                    is UiState.Error -> {
                        item(key = "status_error") {
                            Text(
                                text = statusesState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 16.dp),
                            )
                        }
                    }
                    is UiState.Success -> {
                        val allStatuses = statusesState.data
                        val myStatuses = allStatuses
                            .filter { it.authorId == currentUserId }
                            .sortedBy { it.createdAt?.toDate()?.time ?: 0L }

                        val allContactGroups = allStatuses
                            .filter { it.authorId != currentUserId }
                            .groupBy { it.authorId }
                            .entries
                            .sortedByDescending { entry ->
                                entry.value.maxOfOrNull { it.createdAt?.toDate()?.time ?: 0L } ?: 0L
                            }
                            .map { (authorId, list) ->
                                authorId to list.sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                            }

                        val recentGroups = allContactGroups.filter { (_, list) ->
                            list.any { !it.hasViewed(currentUserId) }
                        }
                        val viewedGroups = allContactGroups.filter { (_, list) ->
                            list.all { it.hasViewed(currentUserId) }
                        }

                        // My Status + Explicit Add status (Text & Photo)
                        item(key = "my_status") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (myStatuses.isNotEmpty()) {
                                            viewingAuthorId = currentUserId
                                        } else {
                                            newStatusPhotoMode = false
                                            showNewStatusSheet = true
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("my_status_row"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                StatusRingAvatar(
                                    name = profile?.displayName ?: "You",
                                    photoUrl = profile?.photoUrl,
                                    hasStatus = myStatuses.isNotEmpty(),
                                    isViewed = false,
                                    showAddBadge = myStatuses.isEmpty(),
                                    size = 54.dp,
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (myStatuses.isEmpty()) "Add status" else "My status",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    val latestMine = myStatuses.lastOrNull()
                                    Text(
                                        text = if (latestMine == null) {
                                            "Share a text or photo update (24h)"
                                        } else {
                                            val countLabel = if (myStatuses.size == 1) "1 update" else "${myStatuses.size} updates"
                                            val views = myStatuses.sumOf { it.viewerEntries().size }
                                            val viewsLabel = if (views == 1) " · 1 view" else if (views > 1) " · $views views" else ""
                                            "$countLabel · ${formatRelativeAgo(latestMine.createdAt)}$viewsLabel"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        newStatusPhotoMode = false
                                        showNewStatusSheet = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("add_text_status_button"),
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add text", maxLines = 1)
                                }
                                FilledTonalButton(
                                    onClick = {
                                        newStatusPhotoMode = true
                                        showNewStatusSheet = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("add_photo_status_button"),
                                ) {
                                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add photo", maxLines = 1)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                        }

                        if (recentGroups.isNotEmpty()) {
                            item(key = "recent_header") {
                                Text(
                                    text = "Recent updates",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                                )
                            }
                            items(recentGroups, key = { "recent_${it.first}" }) { (authorId, list) ->
                                ContactStatusRow(
                                    authorId = authorId,
                                    list = list,
                                    peerProfiles = peerProfiles,
                                    isViewed = false,
                                    onClick = { viewingAuthorId = authorId },
                                )
                            }
                        }

                        if (viewedGroups.isNotEmpty()) {
                            item(key = "viewed_header") {
                                Text(
                                    text = "Viewed updates",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                                )
                            }
                            items(viewedGroups, key = { "viewed_${it.first}" }) { (authorId, list) ->
                                ContactStatusRow(
                                    authorId = authorId,
                                    list = list,
                                    peerProfiles = peerProfiles,
                                    isViewed = true,
                                    onClick = { viewingAuthorId = authorId },
                                )
                            }
                        }

                        if (recentGroups.isEmpty() && viewedGroups.isEmpty()) {
                            item(key = "empty_contacts") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                        modifier = Modifier.size(44.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Outlined.AutoAwesome,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = "No updates from contacts yet. Statuses expire after 24 hours and follow your privacy settings.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                // --- Channels Section ---
                item(key = "channels_divider") {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Campaign,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Channels",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        TextButton(
                            onClick = { showCreateChannelSheet = true },
                            modifier = Modifier.testTag("create_channel_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Create", fontWeight = FontWeight.Bold)
                        }
                    }
                    TextField(
                        value = channelSearchQuery,
                        onValueChange = { channelSearchQuery = it },
                        placeholder = { Text("Search channels…", style = MaterialTheme.typography.bodyMedium) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (channelSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { channelSearchQuery = "" }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(22.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("channels_search_input"),
                    )
                }

                when (channelsState) {
                    is UiState.Loading -> {
                        item(key = "channels_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                    is UiState.Error -> {
                        item(key = "channels_error") {
                            Text(
                                text = channelsState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                            )
                        }
                    }
                    is UiState.Success -> {
                        val q = channelSearchQuery.trim().lowercase()
                        val matching = channelsState.data.filter { ch ->
                            q.isEmpty() ||
                                ch.name.lowercase().contains(q) ||
                                ch.description.lowercase().contains(q)
                        }
                        val followedChannels = matching.filter { it.effectiveId in followedChannelIds }
                        val discoverChannels = matching.filter { it.effectiveId !in followedChannelIds }

                        if (followedChannels.isNotEmpty()) {
                            item(key = "following_header") {
                                Text(
                                    text = "Following",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
                                )
                            }
                            items(followedChannels, key = { "followed_${it.effectiveId}" }) { ch ->
                                ChannelListRow(
                                    channel = ch,
                                    isFollowing = true,
                                    onOpen = { onOpenChannel(ch.effectiveId) },
                                    onToggleFollow = { onToggleFollowChannel(ch, false) },
                                )
                            }
                        }

                        if (discoverChannels.isNotEmpty()) {
                            item(key = "discover_header") {
                                Text(
                                    text = if (q.isEmpty()) "Find channels" else "Search results",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
                                )
                            }
                            items(discoverChannels, key = { "discover_${it.effectiveId}" }) { ch ->
                                ChannelListRow(
                                    channel = ch,
                                    isFollowing = false,
                                    onOpen = { onOpenChannel(ch.effectiveId) },
                                    onToggleFollow = { onToggleFollowChannel(ch, true) },
                                )
                            }
                        }

                        if (followedChannels.isEmpty() && discoverChannels.isEmpty()) {
                            item(key = "empty_channels") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(20.dp),
                                    ) {
                                        Text(
                                            text = if (q.isEmpty()) "No channels yet" else "No channels match \"$channelSearchQuery\"",
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "Create a channel to broadcast news and updates while keeping everyone's personal details private.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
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

    if (showNewStatusSheet) {
        NewStatusSheet(
            isPosting = isPostingStatus,
            initialPhotoMode = newStatusPhotoMode,
            onPostText = { text, hex, fontStyle ->
                onPostTextStatus(text, hex, fontStyle) { showNewStatusSheet = false }
            },
            onPostPhoto = { caption, base64 ->
                onPostPhotoStatus(caption, base64) { showNewStatusSheet = false }
            },
            onDismiss = { showNewStatusSheet = false },
        )
    }

    val viewerList = viewingStatuses
    if (viewerList != null) {
        StatusViewerOverlay(
            statuses = viewerList,
            currentUserId = currentUserId,
            onMarkViewed = onMarkStatusViewed,
            onReply = onReplyToStatus,
            onDelete = { statusId -> onDeleteStatus(statusId) },
            onDismiss = { viewingAuthorId = null },
        )
    }

    if (showPrivacySheet) {
        StatusPrivacySheet(
            currentSettings = statusPrivacy,
            contacts = contactOptions,
            isSaving = isSavingPrivacy,
            onSave = { next ->
                onSaveStatusPrivacy(next) { showPrivacySheet = false }
            },
            onDismiss = { showPrivacySheet = false },
        )
    }

    if (showStarredSheet) {
        StarredMessagesSheet(
            starredMessages = starredMessages,
            onOpenChat = onOpenChat,
            onUnstar = onUnstarMessage,
            onDismiss = { showStarredSheet = false },
        )
    }

    if (showCreateChannelSheet) {
        CreateChannelSheet(
            isCreating = isCreatingChannel,
            onCreateChannel = { name, desc, iconKey, photoBase64 ->
                onCreateChannel(name, desc, iconKey, photoBase64) { channelId ->
                    showCreateChannelSheet = false
                    onOpenChannel(channelId)
                }
            },
            onDismiss = { showCreateChannelSheet = false },
        )
    }
}

@Composable
private fun ContactStatusRow(
    authorId: String,
    list: List<StatusUpdate>,
    peerProfiles: Map<String, UserProfile>,
    isViewed: Boolean,
    onClick: () -> Unit,
) {
    val latest = list.last()
    val liveProfile = peerProfiles[authorId]
    val displayName = liveProfile?.displayName ?: latest.authorName.ifBlank { "Contact" }
    val photoUrl = liveProfile?.photoUrl ?: latest.authorPhotoUrl
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(if (isViewed) "viewed_status_row" else "contact_status_row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusRingAvatar(
            name = displayName,
            photoUrl = photoUrl,
            hasStatus = true,
            isViewed = isViewed,
            size = 50.dp,
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            val typeHint = if (latest.isPhoto) "Photo · " else ""
            Text(
                text = "$typeHint${formatRelativeAgo(latest.createdAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        modifier = Modifier.padding(start = 80.dp, end = 16.dp),
    )
}

@Composable
private fun ChannelListRow(
    channel: Channel,
    isFollowing: Boolean,
    onOpen: () -> Unit,
    onToggleFollow: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("channel_list_row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GroupAvatar(
            iconKey = channel.iconKey,
            groupName = channel.name,
            photoBase64 = channel.photoBase64,
            size = 48.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = channel.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = when {
                channel.lastPostText.isNotBlank() -> channel.lastPostText
                channel.description.isNotBlank() -> channel.description
                else -> if (channel.followerCount == 1L) "1 follower" else "${channel.followerCount} followers"
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (channel.followerCount == 1L) "1 follower" else "${channel.followerCount} followers",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            )
        }
        Spacer(Modifier.width(8.dp))
        if (isFollowing) {
            OutlinedButton(
                onClick = onToggleFollow,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("channel_unfollow_button"),
            ) {
                Text("Following", style = MaterialTheme.typography.labelMedium)
            }
        } else {
            FilledTonalButton(
                onClick = onToggleFollow,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.testTag("channel_follow_button"),
            ) {
                Text("Follow", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        modifier = Modifier.padding(start = 76.dp, end = 16.dp),
    )
}
