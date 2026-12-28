package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AccountSlotInfo
import com.example.data.Chat
import com.example.data.ChatList
import com.example.data.ChatPrefState
import com.example.data.GroupInvite
import com.example.data.MessageStatus
import com.example.data.UserProfile
import com.example.data.formatChatListTime
import com.example.data.isPeerEffectivelyOnline
import com.example.data.isValidUsernameFormat
import com.example.ui.components.GroupAvatar
import com.example.ui.components.HuzaifchatLogoMark
import com.example.ui.components.MessageStatusTicks
import com.example.ui.components.UserAvatar
import com.example.ui.state.UiState
import com.example.ui.theme.LocalHuzaifchatColors
import com.example.ui.viewmodel.InviteLookupState
import com.example.ui.viewmodel.UsernameLookupState

@Composable
fun ChatsScreen(
    currentUserId: String,
    activeAccount: AccountSlotInfo? = null,
    accounts: List<AccountSlotInfo> = emptyList(),
    chatsState: UiState<List<Chat>>,
    peerProfiles: Map<String, UserProfile>,
    blockedUids: Set<String>,
    chatLists: List<ChatList> = emptyList(),
    clearedAtByChat: Map<String, Long> = emptyMap(),
    usernameLookup: UsernameLookupState,
    inviteLookup: InviteLookupState = InviteLookupState.Idle,
    isJoiningInvite: Boolean = false,
    isCreatingGroup: Boolean,
    onOpenChat: (chatId: String, peerUid: String, isGroup: Boolean) -> Unit,
    onSearchUsername: (String) -> Unit,
    onResetUsernameLookup: () -> Unit,
    onStartChatWith: (UserProfile) -> Unit,
    onCreateGroup: (
        name: String,
        iconKey: String,
        members: List<UserProfile>,
        description: String,
        photoBase64: String?,
        onDone: () -> Unit,
    ) -> Unit,
    onPreviewInvite: (String) -> Unit = {},
    onResetInviteLookup: () -> Unit = {},
    onJoinInvite: (GroupInvite, onDone: () -> Unit) -> Unit = { _, _ -> },
    onSwitchAccount: (String) -> Unit = {},
    chatPrefsByChat: Map<String, ChatPrefState> = emptyMap(),
    lockedChatIds: Set<String> = emptySet(),
    keepChatsArchived: Boolean = true,
    onToggleArchiveChat: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteChatForMe: (String) -> Unit = {},
    onOpenLockedChat: (Chat) -> Unit = {},
    onOpenListsManager: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var filterQuery by remember { mutableStateOf("") }
    var showNewChatSheet by remember { mutableStateOf(false) }
    var showNewGroupSheet by remember { mutableStateOf(false) }
    var showJoinInviteSheet by remember { mutableStateOf(false) }
    var showAccountSwitcher by remember { mutableStateOf(false) }
    var selectedListId by remember { mutableStateOf<String?>(null) }
    var showArchivedExpanded by remember { mutableStateOf(false) }
    var showLockedExpanded by remember { mutableStateOf(false) }
    var chatForMenu by remember { mutableStateOf<Chat?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    onResetUsernameLookup()
                    showNewChatSheet = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag("new_chat_fab"),
            ) {
                Icon(
                    imageVector = Icons.Filled.AddComment,
                    contentDescription = "New chat by username",
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = accounts.size > 1) { showAccountSwitcher = true }
                            .padding(end = 6.dp),
                    ) {
                        HuzaifchatLogoMark(size = 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Huzaifchat",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            val activeLabel = activeAccount?.let { slot ->
                                if (slot.username.isNotBlank()) slot.username else slot.displayName
                            }
                            if (!activeLabel.isNullOrBlank()) {
                                Text(
                                    text = if (accounts.size > 1) "$activeLabel ▾" else activeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("active_account_header_label"),
                                )
                            }
                        }
                    }
                    DropdownMenu(
                        expanded = showAccountSwitcher,
                        onDismissRequest = { showAccountSwitcher = false },
                    ) {
                        accounts.forEach { slot ->
                            val isActive = slot.uid == currentUserId
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = buildString {
                                            append(slot.displayName)
                                            if (slot.username.isNotBlank()) append(" (${slot.username})")
                                            if (isActive) append(" ✓")
                                        },
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    showAccountSwitcher = false
                                    if (!isActive) onSwitchAccount(slot.slotId)
                                },
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            onResetInviteLookup()
                            showJoinInviteSheet = true
                        },
                        modifier = Modifier.testTag("join_invite_header_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = "Join group by invite link",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = {
                            onResetUsernameLookup()
                            showNewGroupSheet = true
                        },
                        modifier = Modifier.testTag("new_group_header_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GroupAdd,
                            contentDescription = "New group chat",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = {
                            onResetUsernameLookup()
                            showNewChatSheet = true
                        },
                        modifier = Modifier.testTag("find_user_header_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PersonSearch,
                            contentDescription = "Find user by exact username",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Search / Filter pill
            TextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = {
                    Text(
                        "Search chats or enter username…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingIcon = {
                    if (filterQuery.isNotEmpty()) {
                        IconButton(onClick = { filterQuery = "" }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear search",
                            )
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
                    disabledIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("chats_search_input"),
            )

            // Quick shortcut if user pastes/types a valid exact username into search bar
            if (isValidUsernameFormat(filterQuery)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onSearchUsername(filterQuery.trim())
                            showNewChatSheet = true
                        }
                        .testTag("quick_username_lookup_card"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AlternateEmail,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Find user \"${filterQuery.trim()}\"",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(10.dp))
            }

            // Preset + Custom Chat List Filters (Section 4)
            run {
                val customLists = remember(chatLists) {
                    chatLists.filterNot { it.presetKey == "favorites" || it.id == "preset_favorites" || it.presetKey == "unread" || it.presetKey == "groups" }
                }
                val validPresetKeys = setOf("__unread__", "__favorites__", "__groups__")
                val activeListStillExists = selectedListId == null ||
                    selectedListId in validPresetKeys ||
                    customLists.any { it.id == selectedListId }
                val effectiveSelectedListId = if (activeListStillExists) selectedListId else null
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = effectiveSelectedListId == null,
                        onClick = { selectedListId = null },
                        label = { Text("All") },
                        modifier = Modifier.testTag("chat_list_filter_all"),
                    )
                    FilterChip(
                        selected = effectiveSelectedListId == "__unread__",
                        onClick = { selectedListId = if (effectiveSelectedListId == "__unread__") null else "__unread__" },
                        label = { Text("Unread") },
                        modifier = Modifier.testTag("chat_list_filter_unread"),
                    )
                    FilterChip(
                        selected = effectiveSelectedListId == "__favorites__",
                        onClick = { selectedListId = if (effectiveSelectedListId == "__favorites__") null else "__favorites__" },
                        label = { Text("Favorites") },
                        modifier = Modifier.testTag("chat_list_filter_favorites"),
                    )
                    FilterChip(
                        selected = effectiveSelectedListId == "__groups__",
                        onClick = { selectedListId = if (effectiveSelectedListId == "__groups__") null else "__groups__" },
                        label = { Text("Groups") },
                        modifier = Modifier.testTag("chat_list_filter_groups"),
                    )
                    customLists.forEach { list ->
                        FilterChip(
                            selected = effectiveSelectedListId == list.id,
                            onClick = { selectedListId = if (effectiveSelectedListId == list.id) null else list.id },
                            label = { Text(list.name) },
                            modifier = Modifier.testTag("chat_list_filter_${list.id}"),
                        )
                    }
                    IconButton(
                        onClick = onOpenListsManager,
                        modifier = Modifier.testTag("chat_list_manage_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlaylistAddCheck,
                            contentDescription = "Manage lists",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }

            when (chatsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = chatsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                is UiState.Success -> {
                    val allChats = chatsState.data
                    val favoritesIds = remember(chatLists) {
                        chatLists.firstOrNull { it.presetKey == "favorites" || it.id == "preset_favorites" }?.chatIds?.toSet().orEmpty()
                    }
                    val selectedListChatIds = remember(chatLists, selectedListId) {
                        chatLists.firstOrNull { it.id == selectedListId }?.chatIds?.toSet()
                    }
                    val visibleChats = remember(allChats, chatPrefsByChat) {
                        allChats.filter { chat ->
                            val pref = chatPrefsByChat[chat.id]
                            val lastMsgMillis = chat.lastMessageAt?.toDate()?.time ?: 0L
                            !(pref != null && pref.deletedAtMillis > 0L && lastMsgMillis <= pref.deletedAtMillis)
                        }
                    }
                    val filteredChats = remember(visibleChats, filterQuery, peerProfiles, selectedListId, selectedListChatIds, favoritesIds, currentUserId) {
                        val q = filterQuery.trim().lowercase()
                        visibleChats.filter { chat ->
                            val matchesFilter = when (selectedListId) {
                                null -> true
                                "__unread__" -> chat.unreadCountFor(currentUserId) > 0
                                "__favorites__" -> chat.id in favoritesIds
                                "__groups__" -> chat.isGroup
                                else -> selectedListChatIds == null || chat.id in selectedListChatIds
                            }
                            val name = chat.displayTitleFor(currentUserId, peerProfiles)
                            val matchesQuery = q.isEmpty() ||
                                name.lowercase().contains(q) ||
                                chat.lastMessageText.lowercase().contains(q)
                            matchesFilter && matchesQuery
                        }
                    }
                    val lockedChats = remember(filteredChats, lockedChatIds) {
                        filteredChats.filter { it.id in lockedChatIds }
                    }
                    val unlockedChats = remember(filteredChats, lockedChatIds) {
                        filteredChats.filterNot { it.id in lockedChatIds }
                    }
                    val archivedChats = remember(unlockedChats, chatPrefsByChat, keepChatsArchived, currentUserId) {
                        unlockedChats.filter { chat ->
                            val pref = chatPrefsByChat[chat.id]
                            val isArchived = pref?.archived == true
                            isArchived && (keepChatsArchived || chat.unreadCountFor(currentUserId) == 0)
                        }
                    }
                    val mainChats = remember(unlockedChats, archivedChats) {
                        val archIds = archivedChats.map { it.id }.toSet()
                        unlockedChats.filterNot { it.id in archIds }
                    }

                    if (visibleChats.isEmpty()) {
                        EmptyChatsView(
                            onStartNewChat = {
                                onResetUsernameLookup()
                                showNewChatSheet = true
                            }
                        )
                    } else if (filteredChats.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "No matching conversations",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Try another filter or search for an exact username (like huz_4829173).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 96.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("chats_list"),
                        ) {
                            if (lockedChats.isNotEmpty()) {
                                item(key = "__locked_header__") {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showLockedExpanded = !showLockedExpanded }
                                            .testTag("locked_chats_banner"),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Lock,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Spacer(Modifier.width(14.dp))
                                            Text(
                                                text = "Locked chats (${lockedChats.size})",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Icon(
                                                imageVector = if (showLockedExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                                if (showLockedExpanded) {
                                    items(lockedChats, key = { "lk_${it.id}" }) { chat ->
                                        val isGroup = chat.isGroup
                                        val peerUid = chat.otherMemberUid(currentUserId)
                                        val peer = if (isGroup) null else peerProfiles[peerUid]
                                        val snippet = if (isGroup) null else chat.snippetFor(peerUid)
                                        ChatListItemRow(
                                            name = chat.displayTitleFor(currentUserId, peerProfiles),
                                            photoUrl = peer?.photoUrl ?: snippet?.photoUrl,
                                            photoBase64 = if (isGroup) null else peer?.photoBase64,
                                            isGroup = isGroup,
                                            groupIconKey = chat.groupIconKey,
                                            groupPhotoBase64 = chat.groupPhotoBase64,
                                            isMuted = chat.isMutedFor(currentUserId),
                                            isOnline = false,
                                            typingText = null,
                                            isBlocked = !isGroup && peerUid in blockedUids,
                                            lastMessageText = "PIN required to open",
                                            isFromMe = false,
                                            lastMessageStatus = MessageStatus.SENT,
                                            timeLabel = formatChatListTime(chat.lastMessageAt ?: chat.updatedAt),
                                            unreadCount = chat.unreadCountFor(currentUserId),
                                            onClick = { onOpenLockedChat(chat) },
                                            onLongClick = { chatForMenu = chat },
                                        )
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                            modifier = Modifier.padding(start = 84.dp, end = 16.dp),
                                        )
                                    }
                                }
                            }

                            if (archivedChats.isNotEmpty()) {
                                item(key = "__archived_header__") {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showArchivedExpanded = !showArchivedExpanded }
                                            .testTag("archived_chats_banner"),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Archive,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Spacer(Modifier.width(14.dp))
                                            Text(
                                                text = "Archived (${archivedChats.size})",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Icon(
                                                imageVector = if (showArchivedExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                                if (showArchivedExpanded) {
                                    items(archivedChats, key = { "ar_${it.id}" }) { chat ->
                                        val isGroup = chat.isGroup
                                        val peerUid = chat.otherMemberUid(currentUserId)
                                        val peer = if (isGroup) null else peerProfiles[peerUid]
                                        val snippet = if (isGroup) null else chat.snippetFor(peerUid)
                                        val clearedAtMillis = maxOf(clearedAtByChat[chat.id] ?: 0L, chatPrefsByChat[chat.id]?.clearedAtMillis ?: 0L)
                                        val lastMsgMillis = chat.lastMessageAt?.toDate()?.time ?: 0L
                                        val isClearedForMe = clearedAtMillis > 0L && lastMsgMillis <= clearedAtMillis
                                        ChatListItemRow(
                                            name = chat.displayTitleFor(currentUserId, peerProfiles),
                                            photoUrl = peer?.photoUrl ?: snippet?.photoUrl,
                                            photoBase64 = if (isGroup) null else peer?.photoBase64,
                                            isGroup = isGroup,
                                            groupIconKey = chat.groupIconKey,
                                            groupPhotoBase64 = chat.groupPhotoBase64,
                                            isMuted = chat.isMutedFor(currentUserId),
                                            isOnline = !isGroup && isPeerEffectivelyOnline(peer?.online == true, peer?.lastSeen),
                                            typingText = null,
                                            isBlocked = !isGroup && peerUid in blockedUids,
                                            lastMessageText = if (isClearedForMe) "Chat cleared" else chat.lastMessageText,
                                            isFromMe = !isClearedForMe && chat.lastMessageSenderId == currentUserId && chat.lastMessageId.isNotBlank(),
                                            lastMessageStatus = MessageStatus.fromWire(chat.lastMessageStatus),
                                            timeLabel = formatChatListTime(chat.lastMessageAt ?: chat.updatedAt),
                                            unreadCount = if (isClearedForMe) 0 else chat.unreadCountFor(currentUserId),
                                            onClick = { onOpenChat(chat.id, peerUid, isGroup) },
                                            onLongClick = { chatForMenu = chat },
                                        )
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                            modifier = Modifier.padding(start = 84.dp, end = 16.dp),
                                        )
                                    }
                                }
                            }

                            items(mainChats, key = { it.id }) { chat ->
                                val isGroup = chat.isGroup
                                val peerUid = chat.otherMemberUid(currentUserId)
                                val peer = if (isGroup) null else peerProfiles[peerUid]
                                val snippet = if (isGroup) null else chat.snippetFor(peerUid)
                                val typingNames = chat.typingMemberNames(currentUserId, peerProfiles)
                                val typingText = when {
                                    typingNames.isEmpty() -> null
                                    !isGroup -> "typing…"
                                    typingNames.size == 1 -> "${typingNames.first()} is typing…"
                                    else -> "${typingNames.size} people typing…"
                                }
                                val clearedAtMillis = maxOf(clearedAtByChat[chat.id] ?: 0L, chatPrefsByChat[chat.id]?.clearedAtMillis ?: 0L)
                                val lastMsgMillis = chat.lastMessageAt?.toDate()?.time ?: 0L
                                val isClearedForMe = clearedAtMillis > 0L && lastMsgMillis <= clearedAtMillis
                                val previewText = when {
                                    isClearedForMe -> "Chat cleared"
                                    isGroup &&
                                        chat.lastMessageText.isNotBlank() &&
                                        chat.lastMessageId.isNotBlank() &&
                                        chat.lastMessageSenderId != currentUserId -> {
                                        val senderFull = peerProfiles[chat.lastMessageSenderId]?.displayName
                                            ?: chat.snippetFor(chat.lastMessageSenderId).displayName
                                        val first = senderFull.substringBefore(" ").ifBlank { senderFull }
                                        "$first: ${chat.lastMessageText}"
                                    }
                                    else -> chat.lastMessageText
                                }
                                ChatListItemRow(
                                    name = chat.displayTitleFor(currentUserId, peerProfiles),
                                    photoUrl = peer?.photoUrl ?: snippet?.photoUrl,
                                    photoBase64 = if (isGroup) null else peer?.photoBase64,
                                    isGroup = isGroup,
                                    groupIconKey = chat.groupIconKey,
                                    groupPhotoBase64 = chat.groupPhotoBase64,
                                    isMuted = chat.isMutedFor(currentUserId),
                                    isOnline = !isGroup && isPeerEffectivelyOnline(
                                        online = peer?.online == true,
                                        lastSeen = peer?.lastSeen,
                                    ),
                                    typingText = typingText,
                                    isBlocked = !isGroup && peerUid in blockedUids,
                                    lastMessageText = previewText,
                                    isFromMe = !isClearedForMe && chat.lastMessageSenderId == currentUserId && chat.lastMessageId.isNotBlank(),
                                    lastMessageStatus = MessageStatus.fromWire(chat.lastMessageStatus),
                                    timeLabel = formatChatListTime(chat.lastMessageAt ?: chat.updatedAt),
                                    unreadCount = if (isClearedForMe) 0 else chat.unreadCountFor(currentUserId),
                                    onClick = { onOpenChat(chat.id, peerUid, isGroup) },
                                    onLongClick = { chatForMenu = chat },
                                )
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.padding(start = 84.dp, end = 16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewChatSheet) {
        NewChatByUsernameSheet(
            lookupState = usernameLookup,
            onSearch = onSearchUsername,
            onStartChat = { profile ->
                showNewChatSheet = false
                onStartChatWith(profile)
            },
            onDismiss = {
                showNewChatSheet = false
                onResetUsernameLookup()
            },
        )
    }
    if (showNewGroupSheet) {
        CreateGroupSheet(
            lookupState = usernameLookup,
            isCreating = isCreatingGroup,
            onSearchUsername = onSearchUsername,
            onResetLookup = onResetUsernameLookup,
            onCreateGroup = { name, iconKey, members, description, photoBase64 ->
                onCreateGroup(name, iconKey, members, description, photoBase64) {
                    showNewGroupSheet = false
                }
            },
            onDismiss = {
                showNewGroupSheet = false
                onResetUsernameLookup()
            },
        )
    }
    if (showJoinInviteSheet) {
        JoinByInviteSheet(
            lookupState = inviteLookup,
            isJoining = isJoiningInvite,
            onPreview = onPreviewInvite,
            onJoin = { invite ->
                onJoinInvite(invite) { showJoinInviteSheet = false }
            },
            onDismiss = {
                showJoinInviteSheet = false
                onResetInviteLookup()
            },
        )
    }

    val targetChat = chatForMenu
    if (targetChat != null) {
        val isArchived = chatPrefsByChat[targetChat.id]?.archived == true
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { chatForMenu = null },
            title = { Text(targetChat.displayTitleFor(currentUserId, peerProfiles)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    androidx.compose.material3.ListItem(
                        headlineContent = { Text(if (isArchived) "Unarchive chat" else "Archive chat") },
                        leadingContent = {
                            Icon(
                                imageVector = if (isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                contentDescription = null,
                            )
                        },
                        modifier = Modifier
                            .clickable {
                                onToggleArchiveChat(targetChat.id, !isArchived)
                                chatForMenu = null
                            }
                            .testTag("chat_menu_archive"),
                    )
                    androidx.compose.material3.ListItem(
                        headlineContent = { Text("Delete chat for me", color = MaterialTheme.colorScheme.error) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        modifier = Modifier
                            .clickable {
                                onDeleteChatForMe(targetChat.id)
                                chatForMenu = null
                            }
                            .testTag("chat_menu_delete"),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { chatForMenu = null }) { Text("Close") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JoinByInviteSheet(
    lookupState: InviteLookupState,
    isJoining: Boolean,
    onPreview: (String) -> Unit,
    onJoin: (GroupInvite) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var linkInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("join_invite_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
        ) {
            Text("Join group", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Paste a Huzaifchat invite link or code shared by a group admin.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = linkInput,
                onValueChange = { linkInput = it },
                label = { Text("Invite link or code") },
                placeholder = { Text("huzaifchat://join/...") },
                leadingIcon = { Icon(Icons.Outlined.Link, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("join_invite_input"),
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { onPreview(linkInput) },
                enabled = lookupState !is InviteLookupState.Searching && !isJoining,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("join_invite_lookup_button"),
            ) {
                if (lookupState is InviteLookupState.Searching) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Checking…")
                } else {
                    Text("Check link")
                }
            }
            Spacer(Modifier.height(14.dp))
            when (lookupState) {
                InviteLookupState.Idle, InviteLookupState.Searching -> Unit
                InviteLookupState.NotFound -> Text(
                    text = "This invite link is invalid or has been reset.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                is InviteLookupState.Error -> Text(
                    text = lookupState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                is InviteLookupState.Found -> {
                    val invite = lookupState.invite
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp),
                        ) {
                            GroupAvatar(
                                iconKey = invite.groupIconKey,
                                groupName = invite.groupName,
                                photoBase64 = null,
                                size = 44.dp,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(invite.groupName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = if (invite.requireAdminApproval) "Admin approval required" else "Join immediately",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                enabled = !isJoining,
                                onClick = { onJoin(invite) },
                                modifier = Modifier.testTag("confirm_join_invite_button"),
                            ) {
                                Text(if (invite.requireAdminApproval) "Request" else "Join", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatListItemRow(
    name: String,
    photoUrl: String?,
    photoBase64: String? = null,
    isGroup: Boolean,
    groupIconKey: String,
    groupPhotoBase64: String?,
    isMuted: Boolean,
    isOnline: Boolean,
    typingText: String?,
    isBlocked: Boolean,
    lastMessageText: String,
    isFromMe: Boolean,
    lastMessageStatus: MessageStatus,
    timeLabel: String,
    unreadCount: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    val chatColors = LocalHuzaifchatColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("chat_item_row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isGroup) {
            GroupAvatar(
                iconKey = groupIconKey,
                groupName = name,
                photoBase64 = groupPhotoBase64,
                size = 54.dp,
            )
        } else {
            UserAvatar(
                name = name,
                photoUrl = photoUrl,
                photoBase64 = photoBase64,
                size = 54.dp,
                showOnlineDot = true,
                isOnline = isOnline && !isBlocked,
                ringColor = MaterialTheme.colorScheme.background,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isBlocked) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Outlined.Block,
                            contentDescription = "Blocked",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp),
                        )
                    } else if (isMuted) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Outlined.NotificationsOff,
                            contentDescription = "Muted",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (unreadCount > 0) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    when {
                        typingText != null -> {
                            Text(
                                text = typingText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                        lastMessageText.isEmpty() -> {
                            Text(
                                text = "Say hello 👋",
                                style = MaterialTheme.typography.bodyMedium,
                                fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        else -> {
                            if (isFromMe) {
                                MessageStatusTicks(
                                    status = lastMessageStatus,
                                    size = 15.dp,
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                text = lastMessageText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontStyle = if (lastMessageText == "This message was deleted")
                                    FontStyle.Italic else FontStyle.Normal,
                                color = if (unreadCount > 0) MaterialTheme.colorScheme.onBackground
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (unreadCount > 0) FontWeight.Medium else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (unreadCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(chatColors.unreadBadge)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = chatColors.onUnreadBadge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChatsView(onStartNewChat: () -> Unit) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_chats)
    } else null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AsyncImage(
            model = R.drawable.img_empty_chats,
            contentDescription = "No conversations yet",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(180.dp)
                .clip(RoundedCornerShape(28.dp)),
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Your inbox is quiet",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Start a private conversation by searching for a friend's exact username.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onStartNewChat,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.testTag("empty_start_chat_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.AlternateEmail,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("Find by username", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewChatByUsernameSheet(
    lookupState: UsernameLookupState,
    onSearch: (String) -> Unit,
    onStartChat: (UserProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var usernameInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("new_chat_username_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
        ) {
            Text(
                text = "New chat",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Enter someone's exact username (like huz_4829173) to connect. Usernames are unique and private.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = usernameInput,
                onValueChange = { usernameInput = it },
                label = { Text("Exact username") },
                placeholder = { Text("huz_4829173") },
                leadingIcon = {
                    Icon(Icons.Outlined.AlternateEmail, contentDescription = null)
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Search,
                ),
                keyboardActions = KeyboardActions(
                    onSearch = { onSearch(usernameInput) }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("username_lookup_input"),
            )

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { onSearch(usernameInput) },
                enabled = lookupState !is UsernameLookupState.Searching,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("username_lookup_submit_button"),
            ) {
                if (lookupState is UsernameLookupState.Searching) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Searching…")
                } else {
                    Text("Find user")
                }
            }

            Spacer(Modifier.height(18.dp))

            when (lookupState) {
                is UsernameLookupState.Idle, UsernameLookupState.Searching -> Unit
                is UsernameLookupState.NotFound -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No Huzaifchat account found for \"${lookupState.username}\". Double-check the exact username.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                is UsernameLookupState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = lookupState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                is UsernameLookupState.Found -> {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("username_lookup_result_card"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                        ) {
                            UserAvatar(
                                name = lookupState.profile.displayName,
                                photoUrl = lookupState.profile.photoUrl,
                                photoBase64 = lookupState.profile.photoBase64,
                                size = 48.dp,
                                showOnlineDot = true,
                                isOnline = isPeerEffectivelyOnline(
                                    lookupState.profile.online,
                                    lookupState.profile.lastSeen,
                                ),
                                ringColor = MaterialTheme.colorScheme.primaryContainer,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lookupState.profile.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = lookupState.profile.username.ifBlank { lookupState.username },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            TextButton(
                                onClick = { onStartChat(lookupState.profile) },
                                modifier = Modifier.testTag("start_chat_with_found_button"),
                            ) {
                                Text("Chat", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
