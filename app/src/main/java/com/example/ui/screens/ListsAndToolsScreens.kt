package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MarkChatUnread
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.BroadcastList
import com.example.data.Chat
import com.example.data.ChatEvent
import com.example.data.ChatList
import com.example.data.UserProfile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListsManagerScreen(
    currentUserId: String,
    chats: List<Chat>,
    peerProfiles: Map<String, UserProfile>,
    chatLists: List<ChatList>,
    onCreateList: (name: String, chatIds: List<String>) -> Unit,
    onEnsureFavorites: () -> Unit,
    onToggleChatInList: (list: ChatList, chatId: String, include: Boolean) -> Unit,
    onRenameList: (listId: String, newName: String) -> Unit,
    onDeleteList: (listId: String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingList by remember { mutableStateOf<ChatList?>(null) }

    val favoritesList = remember(chatLists) {
        chatLists.firstOrNull { it.presetKey == "favorites" || it.id == "preset_favorites" }
    }
    val customLists = remember(chatLists) {
        chatLists.filterNot { it.presetKey == "favorites" || it.id == "preset_favorites" }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Lists") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("lists_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        modifier = Modifier.fillMaxSize().testTag("lists_manager_screen"),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                        BadgeIconCircle(Icons.Outlined.Favorite)
                        BadgeIconCircle(Icons.Outlined.Work)
                        BadgeIconCircle(Icons.Outlined.Add)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Any list you create becomes a filter at the top of your Chats tab. All lists are strictly private.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { showCreateDialog = true },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_custom_list_button"),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Create a custom list")
                    }
                }
                Text(
                    "Your lists",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            item {
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.MarkChatUnread, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    headlineContent = { Text("Unread") },
                    supportingContent = { Text("Preset filter • ${chats.count { it.unreadCountFor(currentUserId) > 0 }} unread chat(s)") },
                )
            }
            item {
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    headlineContent = { Text("Favorites") },
                    supportingContent = {
                        Text(
                            if (favoritesList == null || favoritesList.chatIds.isEmpty()) "Tap to add people or groups"
                            else "${favoritesList.chatIds.size} favorite chat(s)"
                        )
                    },
                    modifier = Modifier.clickable {
                        if (favoritesList == null) {
                            onEnsureFavorites()
                        } else {
                            editingList = favoritesList
                        }
                    }.testTag("preset_favorites_row"),
                )
            }
            item {
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    headlineContent = { Text("Groups") },
                    supportingContent = { Text("Preset filter • ${chats.count { it.isGroup }} group(s)") },
                )
            }

            if (customLists.isNotEmpty()) {
                item {
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Text(
                        "Custom lists",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                items(customLists, key = { it.id }) { list ->
                    ListItem(
                        leadingContent = { Icon(Icons.Outlined.PlaylistAddCheck, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text(list.name) },
                        supportingContent = { Text("${list.chatIds.size} chat(s)") },
                        trailingContent = {
                            IconButton(onClick = { onDeleteList(list.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete list", tint = MaterialTheme.colorScheme.error)
                            }
                        },
                        modifier = Modifier.clickable { editingList = list },
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var pickedIds by remember { mutableStateOf(emptySet<String>()) }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create custom list") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(40) },
                        label = { Text("List name (e.g. Work, Family)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_list_name_input"),
                    )
                    if (chats.isNotEmpty()) {
                        Text("Include chats", style = MaterialTheme.typography.labelLarge)
                        chats.take(20).forEach { chat ->
                            val checked = chat.id in pickedIds
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    pickedIds = if (checked) pickedIds - chat.id else pickedIds + chat.id
                                },
                            ) {
                                Checkbox(checked = checked, onCheckedChange = null)
                                Text(chat.displayTitleFor(currentUserId, peerProfiles), maxLines = 1)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.trim().isNotEmpty(),
                    onClick = {
                        onCreateList(name.trim(), pickedIds.toList())
                        showCreateDialog = false
                    },
                    modifier = Modifier.testTag("confirm_create_list_button"),
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } },
        )
    }

    val listToEdit = editingList
    if (listToEdit != null) {
        val fresh = chatLists.firstOrNull { it.id == listToEdit.id } ?: listToEdit
        var rename by remember(fresh.id) { mutableStateOf(fresh.name) }
        ModalBottomSheet(
            onDismissRequest = { editingList = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Text("Edit ${fresh.name}", style = MaterialTheme.typography.headlineSmall)
                if (!fresh.isPreset) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = rename,
                            onValueChange = { rename = it.take(40) },
                            label = { Text("List name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            enabled = rename.trim().isNotEmpty() && rename.trim() != fresh.name,
                            onClick = { onRenameList(fresh.id, rename.trim()) },
                        ) { Text("Rename") }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Chats in this list", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                LazyColumn(modifier = Modifier.height(300.dp)) {
                    items(chats, key = { it.id }) { chat ->
                        val included = chat.id in fresh.chatIds
                        ListItem(
                            headlineContent = { Text(chat.displayTitleFor(currentUserId, peerProfiles)) },
                            trailingContent = {
                                Checkbox(
                                    checked = included,
                                    onCheckedChange = { onToggleChatInList(fresh, chat.id, it) },
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BadgeIconCircle(icon: ImageVector) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(54.dp).border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BroadcastsScreen(
    currentUserId: String,
    chats: List<Chat>,
    peerProfiles: Map<String, UserProfile>,
    broadcastLists: List<BroadcastList>,
    isBusy: Boolean,
    onSaveList: (existing: BroadcastList?, name: String, recipients: List<String>, onDone: () -> Unit) -> Unit,
    onDeleteList: (String) -> Unit,
    onSendBroadcast: (BroadcastList, String, onDone: () -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var showCreateSheet by remember { mutableStateOf(false) }
    var editingList by remember { mutableStateOf<BroadcastList?>(null) }
    var sendingList by remember { mutableStateOf<BroadcastList?>(null) }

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
                title = { Text("Broadcasts") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("broadcasts_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editingList = null; showCreateSheet = true },
                modifier = Modifier.testTag("new_broadcast_fab"),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "New broadcast list")
            }
        },
        modifier = Modifier.fillMaxSize().testTag("broadcasts_screen"),
    ) { innerPadding ->
        if (broadcastLists.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(innerPadding).padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                    Text("No broadcast lists yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Send one message privately to multiple contacts. Recipients never see each other.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                items(broadcastLists, key = { it.id }) { list ->
                    ListItem(
                        leadingContent = {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(44.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        },
                        headlineContent = { Text(list.name, fontWeight = FontWeight.SemiBold) },
                        supportingContent = {
                            Text(
                                buildString {
                                    append("${list.recipientUids.size} recipient(s)")
                                    if (list.lastMessageText.isNotBlank()) append(" • ${list.lastMessageText}")
                                },
                                maxLines = 1,
                            )
                        },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { editingList = list; showCreateSheet = true }) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Edit broadcast list")
                                }
                                IconButton(onClick = { onDeleteList(list.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete broadcast list", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        },
                        modifier = Modifier.clickable { sendingList = list },
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    if (showCreateSheet) {
        var name by remember(editingList) { mutableStateOf(editingList?.name.orEmpty()) }
        var picked by remember(editingList) { mutableStateOf(editingList?.recipientUids?.toSet().orEmpty()) }
        ModalBottomSheet(
            onDismissRequest = { showCreateSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (editingList == null) "New broadcast list" else "Edit broadcast list", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("List name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("broadcast_name_input"),
                )
                Text("Select recipients (contacts)", style = MaterialTheme.typography.labelLarge)
                if (contacts.isEmpty()) {
                    Text("Start a direct chat first to add contacts.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(contacts, key = { it.userId }) { contact ->
                            val checked = contact.userId in picked
                            ListItem(
                                headlineContent = { Text(contact.displayName.ifBlank { "Contact" }) },
                                supportingContent = { if (contact.username.isNotBlank()) Text(contact.username) },
                                trailingContent = {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = {
                                            picked = if (it) picked + contact.userId else picked - contact.userId
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
                Button(
                    enabled = !isBusy && name.trim().isNotEmpty() && picked.isNotEmpty(),
                    onClick = { onSaveList(editingList, name.trim(), picked.toList()) { showCreateSheet = false } },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_broadcast_button"),
                ) { Text("Save broadcast list") }
            }
        }
    }

    val target = sendingList
    if (target != null) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { sendingList = null },
            title = { Text("Send to ${target.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Delivered individually to ${target.recipientUids.size} contact(s). Recipients cannot see who else received it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it.take(2000) },
                        label = { Text("Broadcast message") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("broadcast_message_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isBusy && text.trim().isNotEmpty(),
                    onClick = {
                        onSendBroadcast(target, text.trim()) { sendingList = null }
                    },
                    modifier = Modifier.testTag("send_broadcast_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Send")
                }
            },
            dismissButton = { TextButton(onClick = { sendingList = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EventsScreen(
    currentUserId: String,
    chats: List<Chat>,
    peerProfiles: Map<String, UserProfile>,
    events: List<ChatEvent>,
    onCreateEvent: (title: String, description: String, location: String, timeMillis: Long, invitedUids: List<String>, onDone: () -> Unit) -> Unit,
    onSetRsvp: (eventId: String, status: String) -> Unit,
    onDeleteEvent: (eventId: String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var showCreateSheet by remember { mutableStateOf(false) }

    val contacts = remember(chats, currentUserId, peerProfiles) {
        chats
            .flatMap { it.effectiveMemberUids }
            .filter { it.isNotBlank() && it != currentUserId }
            .distinct()
            .map { uid -> peerProfiles[uid] ?: UserProfile(userId = uid, displayName = "Contact") }
    }
    val dateFmt = remember { SimpleDateFormat("EEE, MMM d • h:mm a", Locale.getDefault()) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Events") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("events_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateSheet = true },
                modifier = Modifier.testTag("new_event_fab"),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Create event")
            }
        },
        modifier = Modifier.fillMaxSize().testTag("events_screen"),
    ) { innerPadding ->
        if (events.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(innerPadding).padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Event, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                    Text("No upcoming events", style = MaterialTheme.typography.titleMedium)
                    Text("Create a private event and collect Going / Maybe / Can't go RSVPs.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(events, key = { it.id }) { event ->
                    val myRsvp = event.rsvps[currentUserId]
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(event.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                if (event.creatorId == currentUserId) {
                                    IconButton(onClick = { onDeleteEvent(event.id) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete event", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                            Text(dateFmt.format(Date(event.eventTimeMillis)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            if (event.location.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.LocationOn, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(4.dp))
                                    Text(event.location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (event.description.isNotBlank()) {
                                Text(event.description, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(
                                "${event.countFor("going")} going • ${event.countFor("maybe")} maybe • ${event.countFor("declined")} can't go",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = myRsvp == "going",
                                    onClick = { onSetRsvp(event.id, "going") },
                                    label = { Text("Going") },
                                )
                                FilterChip(
                                    selected = myRsvp == "maybe",
                                    onClick = { onSetRsvp(event.id, "maybe") },
                                    label = { Text("Maybe") },
                                )
                                FilterChip(
                                    selected = myRsvp == "declined",
                                    onClick = { onSetRsvp(event.id, "declined") },
                                    label = { Text("Can't go") },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var location by remember { mutableStateOf("") }
        var offsetHours by remember { mutableLongStateOf(24L) }
        var invited by remember { mutableStateOf(emptySet<String>()) }

        ModalBottomSheet(
            onDismissRequest = { showCreateSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Create event", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(value = title, onValueChange = { title = it.take(80) }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("event_title_input"))
                OutlinedTextField(value = location, onValueChange = { location = it.take(120) }, label = { Text("Location (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it.take(300) }, label = { Text("Description (optional)") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                Text("When", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2L to "In 2 hrs", 24L to "Tomorrow", 72L to "In 3 days", 168L to "Next week").forEach { (hrs, label) ->
                        FilterChip(selected = offsetHours == hrs, onClick = { offsetHours = hrs }, label = { Text(label) })
                    }
                }
                if (contacts.isNotEmpty()) {
                    Text("Invite contacts", style = MaterialTheme.typography.labelLarge)
                    contacts.take(15).forEach { contact ->
                        val checked = contact.userId in invited
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable {
                                invited = if (checked) invited - contact.userId else invited + contact.userId
                            },
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Text(contact.displayName.ifBlank { "Contact" })
                        }
                    }
                }
                Button(
                    enabled = title.trim().isNotEmpty(),
                    onClick = {
                        onCreateEvent(
                            title.trim(),
                            desc.trim(),
                            location.trim(),
                            System.currentTimeMillis() + offsetHours * 3_600_000L,
                            invited.toList(),
                        ) { showCreateSheet = false }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_event_button"),
                ) { Text("Create event") }
            }
        }
    }
}
