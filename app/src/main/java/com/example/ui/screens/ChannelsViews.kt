package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AddReaction
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.data.Channel
import com.example.data.ChannelPost
import com.example.data.FeaturesRepository
import com.example.data.GroupIconPresets
import com.example.data.ImageEncoder
import com.example.data.OperationType
import com.example.data.QuickReactionEmojis
import com.example.data.formatDateHeader
import com.example.data.formatTimeOnly
import com.example.data.friendlyFirestoreMessage
import com.example.ui.components.GroupAvatar
import com.example.ui.components.rememberBase64Bitmap
import com.example.ui.state.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChannelViewModel(
    private val features: FeaturesRepository,
    val channelId: String,
) : ViewModel() {

    val channel: StateFlow<Channel?> = features.observeChannel(channelId)
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val isAdmin: StateFlow<Boolean> = features.observeIsChannelAdmin(channelId)
        .catch { emit(false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val postsState: StateFlow<UiState<List<ChannelPost>>> = features.observeChannelPosts(channelId)
        .map<List<ChannelPost>, UiState<List<ChannelPost>>> { posts ->
            observeMyReactionsFor(posts.map { it.id }.toSet())
            UiState.Success(posts)
        }
        .catch { error ->
            val fe = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(UiState.Error(friendlyFirestoreMessage(fe ?: error, operation = OperationType.LIST, path = "channels/$channelId/posts")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _myReactions = MutableStateFlow<Map<String, String?>>(emptyMap())
    val myReactions: StateFlow<Map<String, String?>> = _myReactions.asStateFlow()

    private val _isPosting = MutableStateFlow(false)
    val isPosting: StateFlow<Boolean> = _isPosting.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val reactionJobs = mutableMapOf<String, Job>()

    private fun observeMyReactionsFor(postIds: Set<String>) {
        val removed = reactionJobs.keys - postIds
        removed.forEach { reactionJobs.remove(it)?.cancel() }
        postIds.forEach { postId ->
            if (!reactionJobs.containsKey(postId)) {
                reactionJobs[postId] = viewModelScope.launch {
                    features.observeMyPostReaction(channelId, postId)
                        .catch { }
                        .collect { emoji ->
                            _myReactions.value = _myReactions.value + (postId to emoji)
                        }
                }
            }
        }
    }

    fun post(text: String, imageBase64: String?, onDone: () -> Unit) {
        val currentChannel = channel.value ?: return
        if (_isPosting.value) return
        _isPosting.value = true
        viewModelScope.launch {
            features.postToChannel(currentChannel, text, imageBase64)
                .onSuccess {
                    onDone()
                }
                .onFailure { error ->
                    _message.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not publish post."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.CREATE, path = "channels/$channelId/posts")
                    }
                }
            _isPosting.value = false
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            features.deleteChannelPost(channelId, postId)
                .onSuccess { _message.value = "Post deleted" }
                .onFailure { error ->
                    _message.value = friendlyFirestoreMessage(error, operation = OperationType.DELETE, path = "channels/$channelId/posts/$postId")
                }
        }
    }

    fun toggleReaction(post: ChannelPost, emoji: String) {
        val currentEmoji = _myReactions.value[post.id]
        viewModelScope.launch {
            features.toggleChannelPostReaction(channelId, post, emoji, currentEmoji)
                .onFailure { error ->
                    _message.value = friendlyFirestoreMessage(error, operation = OperationType.UPDATE, path = "channels/$channelId/posts/${post.id}")
                }
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    override fun onCleared() {
        super.onCleared()
        reactionJobs.values.forEach { it.cancel() }
        reactionJobs.clear()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateChannelSheet(
    isCreating: Boolean,
    onCreateChannel: (name: String, description: String, iconKey: String, photoBase64: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedIconKey by remember { mutableStateOf(GroupIconPresets.first().key) }
    var photoBase64 by remember { mutableStateOf<String?>(null) }
    var isEncoding by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isEncoding = true
        photoError = null
        scope.launch {
            ImageEncoder.encodeGroupPhoto(context, uri)
                .onSuccess { photoBase64 = it }
                .onFailure { photoError = it.message ?: "Could not load photo." }
            isEncoding = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("create_channel_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = "Create channel",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Broadcast updates to followers. Your personal profile, username, and followers' details stay completely private.",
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
                    groupName = name.ifBlank { "Channel" },
                    photoBase64 = photoBase64,
                    size = 64.dp,
                )
                Spacer(Modifier.width(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isEncoding && !isCreating,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("pick_channel_photo_button"),
                    ) {
                        if (isEncoding) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Loading…")
                        } else {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (photoBase64 == null) "Add photo" else "Change photo")
                        }
                    }
                    if (photoBase64 != null) {
                        TextButton(onClick = { photoBase64 = null }) {
                            Text("Remove photo", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            if (photoError != null) {
                Spacer(Modifier.height(4.dp))
                Text(photoError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "Icon color",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GroupIconPresets.forEach { preset ->
                    val selected = selectedIconKey == preset.key
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(preset.bgHex))
                            .then(
                                if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                else Modifier
                            )
                            .clickable { selectedIconKey = preset.key },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(80) },
                label = { Text("Channel name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("channel_name_input"),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(300) },
                label = { Text("Description (optional)") },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("channel_description_input"),
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = { onCreateChannel(name.trim(), description.trim(), selectedIconKey, photoBase64) },
                enabled = name.trim().isNotEmpty() && !isCreating && !isEncoding,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("confirm_create_channel_button"),
            ) {
                if (isCreating) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Creating…")
                } else {
                    Text("Create channel")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelViewScreen(
    viewModel: ChannelViewModel,
    isFollowing: Boolean,
    onToggleFollow: (Channel, Boolean) -> Unit,
    onReportChannel: (Channel, reason: String, details: String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val channel by viewModel.channel.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val postsState by viewModel.postsState.collectAsStateWithLifecycle()
    val myReactions by viewModel.myReactions.collectAsStateWithLifecycle()
    val isPosting by viewModel.isPosting.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    var showMenu by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var reactingPost by remember { mutableStateOf<ChannelPost?>(null) }

    var draftText by remember { mutableStateOf("") }
    var draftPhotoBase64 by remember { mutableStateOf<String?>(null) }
    var draftPhotoPreview by remember { mutableStateOf<Bitmap?>(null) }
    var isEncodingPhoto by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isEncodingPhoto = true
        scope.launch {
            ImageEncoder.encodeStatusPhoto(context, uri)
                .onSuccess { base64 ->
                    draftPhotoBase64 = base64
                    draftPhotoPreview = ImageEncoder.decodeBase64BitmapAsync(base64)
                }
                .onFailure { err ->
                    android.util.Log.e("ChannelsViews", "Failed to load channel post photo: $uri", err)
                    snackbarHostState.showSnackbar(err.message ?: "Could not load selected photo.")
                }
            isEncodingPhoto = false
        }
    }

    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(m)
        viewModel.clearMessage()
    }

    val listState = rememberLazyListState()
    val postCount = (postsState as? UiState.Success)?.data?.size ?: 0
    LaunchedEffect(postCount) {
        if (postCount > 0) {
            listState.animateScrollToItem(postCount - 1)
        }
    }

    val activeChannel = channel

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("channel_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = activeChannel != null) { showInfoSheet = true },
                    ) {
                        GroupAvatar(
                            iconKey = activeChannel?.iconKey ?: "teal_groups",
                            groupName = activeChannel?.name ?: "Channel",
                            photoBase64 = activeChannel?.photoBase64,
                            size = 38.dp,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeChannel?.name ?: "Channel",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val count = activeChannel?.followerCount ?: 0L
                            Text(
                                text = if (count == 1L) "1 follower" else "$count followers",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    if (activeChannel != null && !isAdmin) {
                        TextButton(
                            onClick = { onToggleFollow(activeChannel, !isFollowing) },
                            modifier = Modifier.testTag("channel_follow_toggle_button"),
                        ) {
                            Text(
                                text = if (isFollowing) "Following" else "Follow",
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("channel_more_menu_button"),
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Channel options")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Channel info") },
                                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    showInfoSheet = true
                                },
                            )
                            if (activeChannel != null) {
                                DropdownMenuItem(
                                    text = { Text(if (isFollowing) "Unfollow" else "Follow") },
                                    leadingIcon = { Icon(Icons.Outlined.Campaign, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        onToggleFollow(activeChannel, !isFollowing)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Report channel", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.Flag,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        showReportDialog = true
                                    },
                                    modifier = Modifier.testTag("report_channel_menu_item"),
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (isAdmin && activeChannel != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        val preview = draftPhotoPreview
                        if (preview != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                            ) {
                                Image(
                                    bitmap = preview.asImageBitmap(),
                                    contentDescription = "Post photo preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Photo attached", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        draftPhotoBase64 = null
                                        draftPhotoPreview = null
                                    },
                                ) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Remove photo")
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            IconButton(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !isEncodingPhoto && !isPosting,
                                modifier = Modifier.testTag("channel_pick_post_photo_button"),
                            ) {
                                if (isEncodingPhoto) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                } else {
                                    Icon(
                                        Icons.Outlined.PhotoLibrary,
                                        contentDescription = "Attach photo",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            TextField(
                                value = draftText,
                                onValueChange = { draftText = it.take(2000) },
                                placeholder = { Text("Publish a channel update…") },
                                maxLines = 4,
                                shape = RoundedCornerShape(22.dp),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("channel_post_input"),
                            )
                            Spacer(Modifier.width(8.dp))
                            val canSend = (draftText.trim().isNotEmpty() || !draftPhotoBase64.isNullOrBlank()) &&
                                !isPosting && !isEncodingPhoto
                            Surface(
                                onClick = {
                                    if (!canSend) return@Surface
                                    viewModel.post(draftText.trim(), draftPhotoBase64) {
                                        draftText = ""
                                        draftPhotoBase64 = null
                                        draftPhotoPreview = null
                                    }
                                },
                                enabled = canSend,
                                shape = CircleShape,
                                color = if (canSend) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = if (canSend) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("channel_post_send_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isPosting) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    } else {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "Publish post",
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Icon(
                            Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Only channel admins can post. Tap a post to react.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        when (val state = postsState) {
            is UiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            is UiState.Success -> {
                val posts = state.data
                if (posts.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Outlined.Campaign,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp),
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "No posts yet",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (isAdmin) {
                                    "Share your first announcement with your followers below."
                                } else {
                                    "Updates posted by this channel's admins will appear here."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .testTag("channel_posts_list"),
                    ) {
                        items(posts, key = { it.id }) { post ->
                            ChannelPostCard(
                                post = post,
                                myEmoji = myReactions[post.id],
                                isAdmin = isAdmin,
                                onToggleReaction = { emoji -> viewModel.toggleReaction(post, emoji) },
                                onOpenReactionPicker = { reactingPost = post },
                                onDeletePost = { viewModel.deletePost(post.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    val reactTarget = reactingPost
    if (reactTarget != null) {
        AlertDialog(
            onDismissRequest = { reactingPost = null },
            title = { Text("React to post") },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    QuickReactionEmojis.forEach { emoji ->
                        val selected = myReactions[reactTarget.id] == emoji
                        Surface(
                            onClick = {
                                viewModel.toggleReaction(reactTarget, emoji)
                                reactingPost = null
                            },
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(emoji, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { reactingPost = null }) { Text("Close") }
            },
        )
    }

    if (showInfoSheet && activeChannel != null) {
        ModalBottomSheet(
            onDismissRequest = { showInfoSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp),
            ) {
                GroupAvatar(
                    iconKey = activeChannel.iconKey,
                    groupName = activeChannel.name,
                    photoBase64 = activeChannel.photoBase64,
                    size = 76.dp,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = activeChannel.name,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (activeChannel.followerCount == 1L) "1 follower · Broadcast channel"
                    else "${activeChannel.followerCount} followers · Broadcast channel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (activeChannel.description.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = activeChannel.description,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Icon(
                            Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Privacy protected: admins' and followers' personal details are hidden in channels.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            showInfoSheet = false
                            showReportDialog = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Report")
                    }
                    Button(
                        onClick = {
                            onToggleFollow(activeChannel, !isFollowing)
                            showInfoSheet = false
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (isFollowing) "Unfollow" else "Follow")
                    }
                }
            }
        }
    }

    if (showReportDialog && activeChannel != null) {
        ReportTargetDialog(
            title = "Report channel",
            subtitle = "Submit a report about \"${activeChannel.name}\" for the app owner to review.",
            onSubmit = { reason, details ->
                onReportChannel(activeChannel, reason, details)
            },
            onDismiss = { showReportDialog = false },
        )
    }
}

@Composable
private fun ChannelPostCard(
    post: ChannelPost,
    myEmoji: String?,
    isAdmin: Boolean,
    onToggleReaction: (String) -> Unit,
    onOpenReactionPicker: () -> Unit,
    onDeletePost: () -> Unit,
) {
    val decodedBitmap: Bitmap? = rememberBase64Bitmap(post.imageBase64)
    val reactions = remember(post.reactionCounts) { post.sortedReactions() }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("channel_post_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (post.hasPhoto && decodedBitmap != null) {
                Image(
                    bitmap = decodedBitmap.asImageBitmap(),
                    contentDescription = post.text.ifBlank { "Channel photo" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 280.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
                if (post.text.isNotBlank()) Spacer(Modifier.height(10.dp))
            }
            if (post.text.isNotBlank()) {
                Text(
                    text = post.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    reactions.forEach { (emoji, count) ->
                        val isMine = myEmoji == emoji
                        Surface(
                            onClick = { onToggleReaction(emoji) },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isMine) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.testTag("channel_reaction_chip"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(emoji, style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isMine) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onOpenReactionPicker,
                        modifier = Modifier.testTag("channel_add_reaction_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddReaction,
                            contentDescription = "React to post",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${formatDateHeader(post.createdAt)} · ${formatTimeOnly(post.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isAdmin) {
                    IconButton(
                        onClick = onDeletePost,
                        modifier = Modifier.testTag("channel_delete_post_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete post",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}
