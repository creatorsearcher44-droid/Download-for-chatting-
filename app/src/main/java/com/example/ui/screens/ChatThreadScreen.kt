package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.widget.Toast
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.ui.platform.LocalContext
import com.example.data.ChatMessage
import com.example.data.ChatThemePresets
import com.example.data.DisappearingOption
import com.example.data.QuickReactionEmojis
import com.example.data.formatDateHeader
import com.example.data.formatLastSeen
import com.example.data.formatTimeOnly
import com.example.data.isPeerEffectivelyOnline
import com.example.data.isSameDay
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material.icons.automirrored.outlined.ForwardToInbox
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.core.content.ContextCompat
import com.example.data.CapturedLocation
import com.example.data.Chat
import com.example.data.DocumentHelper
import com.example.data.LocationHelper
import com.example.data.UserProfile
import com.example.data.VideoHelper
import com.example.data.VideoInspection
import com.example.data.VoicePlayerManager
import com.example.data.VoiceRecorderHelper
import com.example.data.createTempCameraFile
import com.example.data.tickVoicePlayer
import com.example.ui.components.ActiveUploadsStrip
import com.example.ui.components.AttachmentPickerSheet
import com.example.ui.components.EmojiPickerSheet
import com.example.ui.components.ForwardMessageSheet
import com.example.ui.components.FullscreenPhotoDialog
import com.example.ui.components.GroupAvatar
import com.example.ui.components.LocationPreviewDialog
import com.example.ui.components.MediaCaptionPreviewDialog
import com.example.ui.components.MessageStatusTicks
import com.example.ui.components.RichMessageBody
import com.example.ui.components.ShareContactSheet
import com.example.ui.components.TypingDotsBubble
import com.example.ui.components.UserAvatar
import com.example.ui.components.VoiceRecordingBar
import com.example.ui.state.UiState
import com.example.ui.theme.LocalHuzaifchatColors
import com.example.ui.viewmodel.ChatThreadViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatThreadScreen(
    viewModel: ChatThreadViewModel,
    chatThemeKey: String = "default",
    fontSizeSp: Float = 15.5f,
    enterIsSend: Boolean = false,
    defaultReactions: List<String> = QuickReactionEmojis,
    disableLinkPreviews: Boolean = false,
    availableChats: List<Chat> = emptyList(),
    availableContacts: List<UserProfile> = emptyList(),
    peerProfiles: Map<String, UserProfile> = emptyMap(),
    onSelectChatTheme: (String) -> Unit = {},
    onOpenNewGroup: () -> Unit = {},
    onViewGroupInvite: (inviteCode: String) -> Unit = {},
    onMessageContactByUsername: (username: String) -> Unit = {},
    onStartVoiceCall: (peerUid: String, peerName: String, peerPhotoUrl: String?, chatId: String) -> Unit = { _, _, _, _ -> },
    onStartVideoCall: (peerUid: String, peerName: String, peerPhotoUrl: String?, chatId: String) -> Unit = { _, _, _, _ -> },
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val chat by viewModel.chat.collectAsStateWithLifecycle()
    val peerProfile by viewModel.peerProfile.collectAsStateWithLifecycle()
    val groupMemberProfiles by viewModel.groupMemberProfiles.collectAsStateWithLifecycle()
    val memberLookup by viewModel.memberLookup.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val isBlocked by viewModel.isPeerBlockedByMe.collectAsStateWithLifecycle()
    val composerText by viewModel.composerText.collectAsStateWithLifecycle()
    val replyTarget by viewModel.replyTarget.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val infoMessage by viewModel.infoMessage.collectAsStateWithLifecycle()
    val joinRequests by viewModel.joinRequests.collectAsStateWithLifecycle()
    val isSearchOpen by viewModel.isSearchOpen.collectAsStateWithLifecycle()
    val searchQuery by viewModel.messageSearchQuery.collectAsStateWithLifecycle()
    val clearedAtMillis by viewModel.clearedAtMillis.collectAsStateWithLifecycle()
    val starredIds by viewModel.starredMessageIds.collectAsStateWithLifecycle()
    val chatLists by viewModel.chatLists.collectAsStateWithLifecycle()

    val baseChatColors = LocalHuzaifchatColors.current
    val activeThemePreset = remember(chatThemeKey) {
        ChatThemePresets.firstOrNull { it.key == chatThemeKey } ?: ChatThemePresets.first()
    }
    val chatColors = remember(baseChatColors, activeThemePreset) {
        if (activeThemePreset.key == "default") baseChatColors
        else baseChatColors.copy(
            outgoingBubble = Color(if (baseChatColors.isDark) activeThemePreset.outgoingDarkHex else activeThemePreset.outgoingLightHex),
            chatCanvas = Color(if (baseChatColors.isDark) activeThemePreset.canvasDarkHex else activeThemePreset.canvasLightHex),
            replyAccentOutgoing = Color(activeThemePreset.accentHex),
        )
    }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    val isGroup = viewModel.isGroup || (chat?.isGroup == true)
    val isMuted = chat?.isMutedFor(viewModel.currentUserId) == true
    val canSendInGroup = !isGroup || (chat?.canUserSendMessage(viewModel.currentUserId) != false)

    var showOverflow by remember { mutableStateOf(false) }
    var showMoreSubmenu by remember { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var showContactInfo by remember { mutableStateOf(false) }
    var showGroupInfo by remember { mutableStateOf(false) }
    var showGroupPermissions by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var showMediaLinksDocs by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showClearChatDialog by remember { mutableStateOf(false) }
    var showChatListsSheet by remember { mutableStateOf(false) }
    var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var messageToDeleteEveryone by remember { mutableStateOf<ChatMessage?>(null) }

    // Rich attachments, camera, voice, stickers, location, contact, and forward state
    val activeUploads by viewModel.activeUploads.collectAsStateWithLifecycle()
    val uiScope = rememberCoroutineScope()
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showShareContactSheet by remember { mutableStateOf(false) }
    var forwardSourceMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var previewPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var previewPhotoFromCamera by remember { mutableStateOf(false) }
    var previewVideoUri by remember { mutableStateOf<Uri?>(null) }
    var previewVideoInspection by remember { mutableStateOf<VideoInspection?>(null) }
    var previewLocation by remember { mutableStateOf<CapturedLocation?>(null) }
    var fullscreenPhoto by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingCameraAction by remember { mutableStateOf<String?>(null) } // "photo" | "video"
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    // Voice recording & playback
    val voiceRecorder = remember(context) { VoiceRecorderHelper(context) }
    val voicePlayer = remember(context) { VoicePlayerManager(context) }
    val playingMsgId by voicePlayer.playingMessageId.collectAsStateWithLifecycle()
    val isVoicePlaying by voicePlayer.isPlaying.collectAsStateWithLifecycle()
    val voicePosMs by voicePlayer.positionMs.collectAsStateWithLifecycle()
    val voiceDurMs by voicePlayer.durationMs.collectAsStateWithLifecycle()
    val voiceSpeed by voicePlayer.speed.collectAsStateWithLifecycle()
    var isRecordingVoice by remember { mutableStateOf(false) }
    var isCancelingVoice by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(voicePlayer) { tickVoicePlayer(voicePlayer) }
    LaunchedEffect(isRecordingVoice) {
        while (isRecordingVoice) {
            recordingElapsedMs = voiceRecorder.elapsedMs()
            delay(150L)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.stopAndDiscard()
            voicePlayer.release()
        }
    }

    // Zero-permission Android Photo Picker (photos & videos)
    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            if (mime.startsWith("video/")) {
                uiScope.launch {
                    VideoHelper.inspectVideo(context, uri)
                        .onSuccess { info ->
                            previewVideoUri = uri
                            previewVideoInspection = info
                        }
                        .onFailure { viewModel.showError(it.message ?: "Could not open selected video.") }
                }
            } else {
                previewPhotoUri = uri
                previewPhotoFromCamera = false
            }
        }
    }

    // Zero-permission SAF document picker
    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.sendDocumentUri(context, uri)
        }
    }

    // Camera capture launchers (write to app cache via FileProvider)
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { saved ->
        val uri = pendingCameraUri
        if (saved && uri != null) {
            previewPhotoUri = uri
            previewPhotoFromCamera = true
        }
    }
    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo(),
    ) { saved ->
        val uri = pendingCameraUri
        if (saved && uri != null) {
            uiScope.launch {
                VideoHelper.inspectVideo(context, uri)
                    .onSuccess { info ->
                        previewVideoUri = uri
                        previewVideoInspection = info
                    }
                    .onFailure { viewModel.showError(it.message ?: "Could not read recorded video.") }
            }
        }
    }

    fun launchCamera(isVideo: Boolean) {
        runCatching {
            val (_, uri) = createTempCameraFile(context, isVideo)
            pendingCameraUri = uri
            if (isVideo) captureVideoLauncher.launch(uri) else takePictureLauncher.launch(uri)
        }.onFailure {
            viewModel.showError("Unable to open camera: ${it.message ?: "unknown error"}")
        }
    }

    // Just-in-time runtime permission launchers
    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pendingCameraAction
        pendingCameraAction = null
        if (granted) {
            launchCamera(isVideo = action == "video")
        } else {
            viewModel.showError("Camera permission is needed to take photos or videos.")
        }
    }
    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.showInfo("Microphone ready — hold the mic button to record.")
        } else {
            viewModel.showError("Microphone permission is needed to send voice messages.")
        }
    }
    val locationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            uiScope.launch {
                LocationHelper.fetchCurrentLocation(context)
                    .onSuccess { previewLocation = it }
                    .onFailure { viewModel.showError(it.message ?: "Could not get current location.") }
            }
        } else {
            viewModel.showError("Location permission is needed to share your location.")
        }
    }

    fun requestCamera(isVideo: Boolean) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) launchCamera(isVideo)
        else {
            pendingCameraAction = if (isVideo) "video" else "photo"
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun requestLocation() {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            uiScope.launch {
                LocationHelper.fetchCurrentLocation(context)
                    .onSuccess { previewLocation = it }
                    .onFailure { viewModel.showError(it.message ?: "Could not get current location.") }
            }
        } else {
            locationPermLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    val peerSnippet = if (!isGroup) chat?.snippetFor(viewModel.peerUid) else null
    val headerTitle = if (isGroup) {
        chat?.groupName?.ifBlank { "Group Chat" } ?: "Group Chat"
    } else {
        peerProfile?.displayName ?: peerSnippet?.displayName ?: "Chat"
    }
    val peerPhoto = peerProfile?.photoUrl ?: peerSnippet?.photoUrl
    val peerOnline = !isGroup && !isBlocked && isPeerEffectivelyOnline(
        online = peerProfile?.online == true,
        lastSeen = peerProfile?.lastSeen,
    )
    val typingNames = chat?.typingMemberNames(viewModel.currentUserId, groupMemberProfiles).orEmpty()
    val isAnyoneTyping = !isBlocked && (chat?.isOtherTyping(viewModel.currentUserId) == true)

    val subtitleText = when {
        isGroup && typingNames.size == 1 -> "${typingNames.first()} is typing…"
        isGroup && typingNames.size > 1 -> "${typingNames.size} people typing…"
        isGroup -> {
            val count = chat?.effectiveMemberUids?.size ?: 0
            if (count == 1) "1 member" else "$count members"
        }
        isBlocked -> "Blocked"
        isAnyoneTyping -> "typing…"
        else -> formatLastSeen(peerProfile?.online == true, peerProfile?.lastSeen)
    }

    LaunchedEffect(errorMessage) {
        val msg = errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearError()
    }
    LaunchedEffect(infoMessage) {
        val msg = infoMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearInfo()
    }

    val nonClearedMessages = remember(messagesState, viewModel.currentUserId, chat, clearedAtMillis) {
        val now = System.currentTimeMillis()
        val myJoinedAt = chat?.memberJoinedAt?.get(viewModel.currentUserId)?.toDate()?.time
        val hideOldHistory = isGroup && chat?.newMembersSeeHistory == false && myJoinedAt != null
        (messagesState as? UiState.Success)?.data
            ?.filterNot { it.isHiddenFor(viewModel.currentUserId) }
            ?.filterNot { !it.isSystemMessage && it.isExpired(now) }
            ?.filter { msg ->
                if (clearedAtMillis <= 0L) true
                else (msg.createdAt?.toDate()?.time ?: Long.MAX_VALUE) > clearedAtMillis
            }
            ?.filter { msg ->
                if (!hideOldHistory || msg.isSystemMessage) true
                else {
                    val msgTime = msg.createdAt?.toDate()?.time ?: Long.MAX_VALUE
                    msgTime >= myJoinedAt!!
                }
            }
            .orEmpty()
    }
    val visibleMessages = remember(nonClearedMessages, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) nonClearedMessages
        else nonClearedMessages.filter { !it.deleted && it.text.lowercase().contains(q) }
    }
    val messageCount = visibleMessages.size
    LaunchedEffect(messageCount, isAnyoneTyping, isSearchOpen) {
        if (messageCount > 0 && !isSearchOpen) {
            val targetIndex = (messageCount - 1) + if (isAnyoneTyping) 1 else 0
            listState.animateScrollToItem(targetIndex.coerceAtLeast(0))
        }
    }

    Scaffold(
        containerColor = chatColors.chatCanvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("thread_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to chats",
                        )
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (isGroup) showGroupInfo = true else showContactInfo = true
                            }
                            .padding(end = 8.dp)
                            .testTag("thread_header_peer"),
                    ) {
                        if (isGroup) {
                            GroupAvatar(
                                iconKey = chat?.groupIconKey ?: "teal_groups",
                                groupName = headerTitle,
                                photoBase64 = chat?.groupPhotoBase64,
                                size = 40.dp,
                            )
                        } else {
                            UserAvatar(
                                name = headerTitle,
                                photoUrl = peerPhoto,
                                photoBase64 = peerProfile?.photoBase64,
                                size = 40.dp,
                                showOnlineDot = true,
                                isOnline = peerOnline,
                                ringColor = MaterialTheme.colorScheme.surface,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = headerTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodySmall,
                                color = when {
                                    isBlocked -> MaterialTheme.colorScheme.error
                                    isAnyoneTyping -> MaterialTheme.colorScheme.primary
                                    peerOnline -> chatColors.onlineDot
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontWeight = if (isAnyoneTyping || peerOnline) FontWeight.Medium else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                },
                actions = {
                    if (!isGroup && viewModel.peerUid.isNotBlank()) {
                        IconButton(
                            onClick = {
                                if (isBlocked) {
                                    viewModel.showError("Unblock this contact before calling.")
                                } else {
                                    onStartVoiceCall(viewModel.peerUid, headerTitle, peerPhoto, viewModel.chatId)
                                }
                            },
                            modifier = Modifier.testTag("thread_voice_call_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Call,
                                contentDescription = "Voice call $headerTitle",
                            )
                        }
                        IconButton(
                            onClick = {
                                if (isBlocked) {
                                    viewModel.showError("Unblock this contact before calling.")
                                } else {
                                    onStartVideoCall(viewModel.peerUid, headerTitle, peerPhoto, viewModel.chatId)
                                }
                            },
                            modifier = Modifier.testTag("thread_video_call_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Videocam,
                                contentDescription = "Video call $headerTitle",
                            )
                        }
                    }
                    IconButton(
                        onClick = { viewModel.setSearchOpen(!isSearchOpen) },
                        modifier = Modifier.testTag("thread_search_toggle_button"),
                    ) {
                        Icon(
                            imageVector = if (isSearchOpen) Icons.Outlined.Close else Icons.Outlined.Search,
                            contentDescription = if (isSearchOpen) "Close search" else "Search messages",
                        )
                    }
                    Box {
                        IconButton(
                            onClick = {
                                showMoreSubmenu = false
                                showOverflow = true
                            },
                            modifier = Modifier.testTag("thread_menu_button"),
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(
                            expanded = showOverflow,
                            onDismissRequest = {
                                showOverflow = false
                                showMoreSubmenu = false
                            },
                        ) {
                            if (!showMoreSubmenu) {
                                DropdownMenuItem(
                                    text = { Text("New group") },
                                    leadingIcon = { Icon(Icons.Outlined.GroupAdd, contentDescription = null) },
                                    onClick = {
                                        showOverflow = false
                                        onOpenNewGroup()
                                    },
                                    modifier = Modifier.testTag("menu_new_group"),
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isGroup) "Group info" else "View contact") },
                                    leadingIcon = {
                                        Icon(
                                            if (isGroup) Icons.Outlined.Groups else Icons.Outlined.Info,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        showOverflow = false
                                        if (isGroup) {
                                            viewModel.resetMemberLookup()
                                            showGroupInfo = true
                                        } else {
                                            showContactInfo = true
                                        }
                                    },
                                    modifier = Modifier.testTag(if (isGroup) "menu_group_info" else "menu_contact_info"),
                                )
                                DropdownMenuItem(
                                    text = { Text("Search") },
                                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                    onClick = {
                                        showOverflow = false
                                        viewModel.setSearchOpen(true)
                                    },
                                    modifier = Modifier.testTag("menu_search_chat"),
                                )
                                DropdownMenuItem(
                                    text = { Text("Media, links, and docs") },
                                    leadingIcon = { Icon(Icons.Outlined.PermMedia, contentDescription = null) },
                                    onClick = {
                                        showOverflow = false
                                        showMediaLinksDocs = true
                                    },
                                    modifier = Modifier.testTag("menu_media_links_docs"),
                                )
                                if (chat != null) {
                                    DropdownMenuItem(
                                        text = { Text(if (isMuted) "Unmute notifications" else "Mute notifications") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isMuted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            showOverflow = false
                                            viewModel.toggleMute(isMuted)
                                        },
                                        modifier = Modifier.testTag("menu_toggle_mute"),
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Disappearing messages") },
                                        leadingIcon = { Icon(Icons.Outlined.Timer, contentDescription = null) },
                                        onClick = {
                                            showOverflow = false
                                            showDisappearingDialog = true
                                        },
                                        modifier = Modifier.testTag("menu_disappearing_messages"),
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Chat theme") },
                                    leadingIcon = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                                    onClick = {
                                        showOverflow = false
                                        showThemeSheet = true
                                    },
                                    modifier = Modifier.testTag("menu_chat_theme"),
                                )
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(
                                    text = { Text("More") },
                                    trailingIcon = { Icon(Icons.Filled.ChevronRight, contentDescription = null) },
                                    onClick = { showMoreSubmenu = true },
                                    modifier = Modifier.testTag("menu_more_submenu"),
                                )
                            } else {
                                DropdownMenuItem(
                                    text = { Text("Back", fontWeight = FontWeight.SemiBold) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) },
                                    onClick = { showMoreSubmenu = false },
                                    modifier = Modifier.testTag("menu_more_back"),
                                )
                                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                DropdownMenuItem(
                                    text = { Text("Report") },
                                    leadingIcon = { Icon(Icons.Outlined.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showOverflow = false
                                        showMoreSubmenu = false
                                        showReportDialog = true
                                    },
                                    modifier = Modifier.testTag("menu_more_report"),
                                )
                                if (!isGroup) {
                                    DropdownMenuItem(
                                        text = { Text(if (isBlocked) "Unblock" else "Block") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isBlocked) Icons.Outlined.LockOpen else Icons.Outlined.Block,
                                                contentDescription = null,
                                                tint = if (isBlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                            )
                                        },
                                        onClick = {
                                            showOverflow = false
                                            showMoreSubmenu = false
                                            showBlockDialog = true
                                        },
                                        modifier = Modifier.testTag("menu_toggle_block"),
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text("Exit group", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = {
                                            Icon(Icons.AutoMirrored.Outlined.ExitToApp, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                        },
                                        onClick = {
                                            showOverflow = false
                                            showMoreSubmenu = false
                                            viewModel.leaveGroup(onBack)
                                        },
                                        modifier = Modifier.testTag("menu_more_exit_group"),
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Clear chat") },
                                    leadingIcon = { Icon(Icons.Outlined.CleaningServices, contentDescription = null) },
                                    onClick = {
                                        showOverflow = false
                                        showMoreSubmenu = false
                                        showClearChatDialog = true
                                    },
                                    modifier = Modifier.testTag("menu_more_clear_chat"),
                                )
                                DropdownMenuItem(
                                    text = { Text("Export chat") },
                                    leadingIcon = { Icon(Icons.Outlined.IosShare, contentDescription = null) },
                                    onClick = {
                                        showOverflow = false
                                        showMoreSubmenu = false
                                        exportChatTranscript(
                                            context = context,
                                            chatTitle = headerTitle,
                                            messages = nonClearedMessages,
                                            senderNameFor = viewModel::senderDisplayName,
                                        )
                                    },
                                    modifier = Modifier.testTag("menu_more_export_chat"),
                                )
                                DropdownMenuItem(
                                    text = { Text("Add shortcut") },
                                    leadingIcon = { Icon(Icons.Outlined.PushPin, contentDescription = null) },
                                    onClick = {
                                        showOverflow = false
                                        showMoreSubmenu = false
                                        val ok = pinChatShortcut(
                                            context = context,
                                            chatId = viewModel.chatId,
                                            peerUid = viewModel.peerUid,
                                            isGroup = isGroup,
                                            title = headerTitle,
                                        )
                                        Toast.makeText(
                                            context,
                                            if (ok) "Shortcut added to home screen" else "Shortcuts aren't supported on this launcher",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                    modifier = Modifier.testTag("menu_more_add_shortcut"),
                                )
                                DropdownMenuItem(
                                    text = { Text("Add to list") },
                                    leadingIcon = { Icon(Icons.Outlined.PlaylistAddCheck, contentDescription = null) },
                                    onClick = {
                                        showOverflow = false
                                        showMoreSubmenu = false
                                        showChatListsSheet = true
                                    },
                                    modifier = Modifier.testTag("menu_more_add_to_list"),
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                if (isBlocked) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "You blocked $headerTitle.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { viewModel.toggleBlockPeer(true) },
                            modifier = Modifier.testTag("unblock_banner_button"),
                        ) {
                            Text("Unblock", fontWeight = FontWeight.Bold)
                        }
                    }
                } else if (!canSendInGroup) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("admins_only_composer_banner"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Only admins can send messages",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    // Reply Preview Banner
                    AnimatedVisibility(
                        visible = replyTarget != null,
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { it / 2 },
                    ) {
                        val reply = replyTarget
                        if (reply != null) {
                            val replyName = viewModel.senderDisplayName(reply.senderId)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(start = 10.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Replying to $replyName",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = if (reply.deleted) "This message was deleted" else reply.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.setReplyTarget(null) },
                                    modifier = Modifier.testTag("cancel_reply_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Cancel reply",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Active upload queue (progress, cancel, retry)
                    ActiveUploadsStrip(
                        uploads = activeUploads,
                        onCancel = viewModel::cancelUpload,
                        onRetry = viewModel::retryUpload,
                    )

                    // Composer Row (with voice recording hold-to-record + slide-to-cancel)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        if (isRecordingVoice) {
                            VoiceRecordingBar(
                                elapsedMs = recordingElapsedMs,
                                isCanceling = isCancelingVoice,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(26.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.weight(1f),
                            ) {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    IconButton(
                                        onClick = { showEmojiPicker = true },
                                        modifier = Modifier.testTag("emoji_picker_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.EmojiEmotions,
                                            contentDescription = "Emoji and stickers",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    TextField(
                                        value = composerText,
                                        onValueChange = { next ->
                                            if (enterIsSend && next.endsWith("\n") && !composerText.endsWith("\n")) {
                                                val trimmed = next.trimEnd('\n')
                                                viewModel.onComposerChanged(trimmed)
                                                if (trimmed.isNotBlank()) viewModel.sendCurrentMessage()
                                            } else {
                                                viewModel.onComposerChanged(next)
                                            }
                                        },
                                        placeholder = {
                                            Text(
                                                "Message…",
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        },
                                        maxLines = 5,
                                        colors = TextFieldDefaults.colors(
                                            focusedContainerColor = Color.Transparent,
                                            unfocusedContainerColor = Color.Transparent,
                                            focusedIndicatorColor = Color.Transparent,
                                            unfocusedIndicatorColor = Color.Transparent,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("message_composer_input"),
                                    )
                                    IconButton(
                                        onClick = { showAttachmentSheet = true },
                                        modifier = Modifier.testTag("attach_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AttachFile,
                                            contentDescription = "Attach file, photo, location or contact",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (composerText.isEmpty()) {
                                        IconButton(
                                            onClick = { requestCamera(isVideo = false) },
                                            modifier = Modifier.testTag("camera_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.CameraAlt,
                                                contentDescription = "Take photo",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        val canSend = composerText.trim().isNotEmpty()
                        if (canSend && !isRecordingVoice) {
                            Surface(
                                onClick = { viewModel.sendCurrentMessage() },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("send_message_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send message",
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                            }
                        } else {
                            // Hold to record, slide left to cancel
                            Surface(
                                shape = CircleShape,
                                color = if (isRecordingVoice && isCancelingVoice) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier
                                    .size(48.dp)
                                    .pointerInput(Unit) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val hasMic = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO,
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (!hasMic) {
                                                waitForUpOrCancellation()
                                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                return@awaitEachGesture
                                            }
                                            var canceled = false
                                            val startRes = voiceRecorder.start()
                                            if (startRes.isFailure) {
                                                viewModel.showError("Could not start microphone recording.")
                                                waitForUpOrCancellation()
                                                return@awaitEachGesture
                                            }
                                            isRecordingVoice = true
                                            isCancelingVoice = false
                                            recordingElapsedMs = 0L
                                            val startX = down.position.x
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == down.id }
                                                if (change == null || !change.pressed) break
                                                if (change.position.x - startX < -120f) {
                                                    canceled = true
                                                    isCancelingVoice = true
                                                } else {
                                                    canceled = false
                                                    isCancelingVoice = false
                                                }
                                            }
                                            isRecordingVoice = false
                                            isCancelingVoice = false
                                            if (canceled) {
                                                voiceRecorder.stopAndDiscard()
                                                viewModel.showInfo("Voice message canceled")
                                            } else {
                                                voiceRecorder.stopAndEncode()
                                                    .onSuccess { (b64, durMs, sizeBytes) ->
                                                        viewModel.sendVoiceNote(b64, durMs, sizeBytes)
                                                    }
                                                    .onFailure { err ->
                                                        viewModel.showError(err.message ?: "Voice message too short.")
                                                    }
                                            }
                                        }
                                    }
                                    .testTag("voice_record_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Mic,
                                        contentDescription = "Hold to record voice message, slide left to cancel",
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            AnimatedVisibility(visible = isSearchOpen) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextField(
                        value = searchQuery,
                        onValueChange = viewModel::updateMessageSearchQuery,
                        placeholder = { Text("Search messages…") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateMessageSearchQuery("") }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("thread_search_input"),
                    )
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (val state = messagesState) {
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
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = viewModel::retryMessages,
                                modifier = Modifier.testTag("retry_messages_button"),
                            ) {
                                Text("Retry")
                            }
                        }
                    }
                }
                is UiState.Success -> {
                    if (visibleMessages.isEmpty() && !isAnyoneTyping) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            ) {
                                Text(
                                    text = if (isGroup) {
                                        "Welcome to $headerTitle 👋\nOnly group members can read or send messages."
                                    } else {
                                        "Say hello to $headerTitle 👋\nMessages are private to chat members."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("messages_list"),
                        ) {
                            itemsIndexed(visibleMessages, key = { _, m -> m.id }) { index, msg ->
                                val showDateHeader = index == 0 ||
                                    !isSameDay(visibleMessages[index - 1].createdAt, msg.createdAt)
                                if (showDateHeader) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                            tonalElevation = 1.dp,
                                        ) {
                                            Text(
                                                text = formatDateHeader(msg.createdAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                                if (msg.isSystemMessage) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                            modifier = Modifier.testTag("system_message_pill"),
                                        ) {
                                            Text(
                                                text = msg.text,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                            )
                                        }
                                    }
                                } else {
                                    val isOutgoing = msg.senderId == viewModel.currentUserId
                                    val senderLabel = if (isGroup && !isOutgoing) {
                                        viewModel.senderDisplayName(msg.senderId)
                                    } else null
                                    MessageBubbleRow(
                                        message = msg,
                                        currentUserId = viewModel.currentUserId,
                                        isOutgoing = isOutgoing,
                                        isStarred = msg.id in starredIds,
                                        fontSizeSp = fontSizeSp,
                                        disableLinkPreviews = disableLinkPreviews,
                                        outgoingBubbleColor = chatColors.outgoingBubble,
                                        replyAccentOutgoingColor = chatColors.replyAccentOutgoing,
                                        senderLabel = senderLabel,
                                        senderColor = senderAccentColor(msg.senderId),
                                        isVoicePlaying = isVoicePlaying && playingMsgId == msg.id,
                                        voicePositionMs = if (playingMsgId == msg.id) voicePosMs else 0L,
                                        voiceDurationMs = if (playingMsgId == msg.id) voiceDurMs else msg.mediaDurationMs,
                                        voiceSpeed = voiceSpeed,
                                        onLongPress = { selectedMessage = msg },
                                        onReplyQuick = {
                                            if (!msg.deleted) viewModel.setReplyTarget(msg)
                                        },
                                        onToggleReaction = { emoji ->
                                            viewModel.toggleReaction(msg, emoji)
                                        },
                                        onOpenPhoto = { b64, caption -> fullscreenPhoto = b64 to caption },
                                        onOpenVideo = { videoMsg ->
                                            val b64 = videoMsg.mediaBase64 ?: return@MessageBubbleRow
                                            DocumentHelper.writeBase64ToSharedCache(
                                                context,
                                                b64,
                                                videoMsg.mediaFileName ?: "video.mp4",
                                                videoMsg.id,
                                            ).onSuccess { file ->
                                                DocumentHelper.openFileExternally(context, file, videoMsg.mediaMimeType ?: "video/mp4")
                                                    .onFailure { viewModel.showError("No app available to play this video.") }
                                            }.onFailure { viewModel.showError("Could not open video.") }
                                        },
                                        onOpenDocument = { docMsg ->
                                            val b64 = docMsg.mediaBase64 ?: return@MessageBubbleRow
                                            DocumentHelper.writeBase64ToSharedCache(
                                                context,
                                                b64,
                                                docMsg.mediaFileName ?: "document",
                                                docMsg.id,
                                            ).onSuccess { file ->
                                                DocumentHelper.openFileExternally(context, file, docMsg.mediaMimeType ?: "*/*")
                                                    .onFailure { viewModel.showError("No app available to open this file type.") }
                                            }.onFailure { viewModel.showError("Could not open document.") }
                                        },
                                        onDownloadDocument = { docMsg ->
                                            val b64 = docMsg.mediaBase64 ?: return@MessageBubbleRow
                                            uiScope.launch {
                                                DocumentHelper.saveToDownloads(
                                                    context,
                                                    b64,
                                                    docMsg.mediaFileName ?: "document",
                                                    docMsg.mediaMimeType ?: "application/octet-stream",
                                                ).onSuccess { msgText -> viewModel.showInfo(msgText) }
                                                    .onFailure { viewModel.showError(it.message ?: "Save failed.") }
                                            }
                                        },
                                        onToggleVoice = { voiceMsg ->
                                            val b64 = voiceMsg.mediaBase64 ?: return@MessageBubbleRow
                                            voicePlayer.togglePlay(voiceMsg.id, b64, voiceMsg.mediaDurationMs)
                                                .onFailure { viewModel.showError("Could not play voice message.") }
                                        },
                                        onCycleVoiceSpeed = { voicePlayer.cycleSpeed() },
                                        onMessageContact = onMessageContactByUsername,
                                        onOpenLocation = { lat, lng, label ->
                                            val uri = Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(label)})")
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, uri).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                })
                                            }.onFailure {
                                                val web = Uri.parse("https://maps.google.com/?q=$lat,$lng")
                                                context.startActivity(Intent(Intent.ACTION_VIEW, web).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                })
                                            }
                                        },
                                        onViewGroupInvite = onViewGroupInvite,
                                    )
                                }
                            }

                            if (isAnyoneTyping) {
                                item(key = "typing_indicator") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.Start,
                                    ) {
                                        TypingDotsBubble()
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }

    if (showEmojiPicker) {
        EmojiPickerSheet(
            onEmojiSelected = { emoji -> viewModel.appendEmoji(emoji) },
            onStickerSelected = { sticker -> viewModel.sendSticker(sticker) },
            onDismiss = { showEmojiPicker = false },
        )
    }

    if (showAttachmentSheet) {
        AttachmentPickerSheet(
            onPickGallery = {
                galleryPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
            },
            onCameraPhoto = { requestCamera(isVideo = false) },
            onCameraVideo = { requestCamera(isVideo = true) },
            onPickDocument = { documentPicker.launch(arrayOf("*/*")) },
            onPickLocation = { requestLocation() },
            onPickContact = { showShareContactSheet = true },
            onDismiss = { showAttachmentSheet = false },
        )
    }

    if (previewPhotoUri != null) {
        val uri = previewPhotoUri!!
        MediaCaptionPreviewDialog(
            photoUri = uri,
            onSend = { caption ->
                previewPhotoUri = null
                viewModel.sendPhotoUri(context, uri, caption, fromCamera = previewPhotoFromCamera)
            },
            onDismiss = { previewPhotoUri = null },
        )
    }

    if (previewVideoUri != null && previewVideoInspection != null) {
        val vUri = previewVideoUri!!
        val vInfo = previewVideoInspection!!
        MediaCaptionPreviewDialog(
            videoInspection = vInfo,
            onSend = { caption ->
                previewVideoUri = null
                previewVideoInspection = null
                viewModel.sendVideoUri(context, vUri, vInfo, caption)
            },
            onDismiss = {
                previewVideoUri = null
                previewVideoInspection = null
            },
        )
    }

    val pendingLoc = previewLocation
    if (pendingLoc != null) {
        LocationPreviewDialog(
            location = pendingLoc,
            onSend = { label ->
                previewLocation = null
                viewModel.sendLocationMessage(pendingLoc, label)
            },
            onDismiss = { previewLocation = null },
        )
    }

    if (showShareContactSheet) {
        ShareContactSheet(
            contacts = availableContacts,
            onSelect = { profile ->
                viewModel.sendContactCard(profile.displayName, profile.username)
            },
            onDismiss = { showShareContactSheet = false },
        )
    }

    val forwardMsg = forwardSourceMessage
    if (forwardMsg != null) {
        ForwardMessageSheet(
            chats = availableChats,
            currentUserId = viewModel.currentUserId,
            peerProfiles = peerProfiles,
            onSelectTarget = { target ->
                viewModel.forwardMessage(forwardMsg, target)
                forwardSourceMessage = null
            },
            onDismiss = { forwardSourceMessage = null },
        )
    }

    val fullPhoto = fullscreenPhoto
    if (fullPhoto != null) {
        FullscreenPhotoDialog(
            base64 = fullPhoto.first,
            caption = fullPhoto.second,
            onDownload = {
                uiScope.launch {
                    DocumentHelper.saveToDownloads(
                        context,
                        fullPhoto.first,
                        "huzaifchat_${System.currentTimeMillis()}.jpg",
                        "image/jpeg",
                    ).onSuccess { viewModel.showInfo(it) }
                        .onFailure { viewModel.showError(it.message ?: "Could not save photo.") }
                }
            },
            onDismiss = { fullscreenPhoto = null },
        )
    }

    // Message Long-Press Actions Sheet (with Quick Emoji Reaction Row + Delete for Me / Everyone)
    val actionMsg = selectedMessage
    if (actionMsg != null) {
        val myReaction = actionMsg.myReaction(viewModel.currentUserId)
        ModalBottomSheet(
            onDismissRequest = { selectedMessage = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.testTag("message_actions_sheet"),
        ) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                if (!actionMsg.deleted) {
                    // Quick Emoji Reaction Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        defaultReactions.ifEmpty { QuickReactionEmojis }.take(6).forEach { emoji ->
                            val isSelected = myReaction == emoji
                            Surface(
                                shape = CircleShape,
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(44.dp)
                                    .then(
                                        if (isSelected) Modifier.border(
                                            1.5.dp,
                                            MaterialTheme.colorScheme.primary,
                                            CircleShape,
                                        ) else Modifier
                                    )
                                    .clickable {
                                        viewModel.toggleReaction(actionMsg, emoji)
                                        selectedMessage = null
                                    }
                                    .testTag("reaction_pick_$emoji"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(text = emoji, fontSize = 22.sp)
                                }
                            }
                        }
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    ListItem(
                        headlineContent = { Text("Reply") },
                        leadingContent = {
                            Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null)
                        },
                        modifier = Modifier
                            .clickable {
                                viewModel.setReplyTarget(actionMsg)
                                selectedMessage = null
                            }
                            .testTag("message_action_reply"),
                    )
                    ListItem(
                        headlineContent = { Text("Copy text") },
                        leadingContent = {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                        },
                        modifier = Modifier
                            .clickable {
                                clipboard.setText(AnnotatedString(actionMsg.text))
                                selectedMessage = null
                            }
                            .testTag("message_action_copy"),
                    )
                    ListItem(
                        headlineContent = { Text("Forward") },
                        leadingContent = {
                            Icon(Icons.AutoMirrored.Outlined.ForwardToInbox, contentDescription = null)
                        },
                        modifier = Modifier
                            .clickable {
                                forwardSourceMessage = actionMsg
                                selectedMessage = null
                            }
                            .testTag("message_action_forward"),
                    )
                    val isStarred = actionMsg.id in starredIds
                    ListItem(
                        headlineContent = { Text(if (isStarred) "Unstar message" else "Star message") },
                        leadingContent = {
                            Icon(
                                if (isStarred) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                contentDescription = null,
                                tint = if (isStarred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        modifier = Modifier
                            .clickable {
                                viewModel.toggleStarMessage(actionMsg, headerTitle)
                                selectedMessage = null
                            }
                            .testTag("message_action_star"),
                    )
                }

                // Delete for me (available on any message)
                ListItem(
                    headlineContent = { Text("Delete for me") },
                    leadingContent = {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                    },
                    modifier = Modifier
                        .clickable {
                            viewModel.deleteForMe(actionMsg)
                            selectedMessage = null
                        }
                        .testTag("message_action_delete_for_me"),
                )

                // Delete for everyone (own non-deleted messages only)
                if (actionMsg.senderId == viewModel.currentUserId && !actionMsg.deleted) {
                    ListItem(
                        headlineContent = {
                            Text("Delete for everyone", color = MaterialTheme.colorScheme.error)
                        },
                        leadingContent = {
                            Icon(
                                Icons.Outlined.DeleteForever,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        modifier = Modifier
                            .clickable {
                                messageToDeleteEveryone = actionMsg
                                selectedMessage = null
                            }
                            .testTag("message_action_delete_everyone"),
                    )
                }
            }
        }
    }

    // Delete For Everyone Confirmation Dialog
    val deleteTarget = messageToDeleteEveryone
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { messageToDeleteEveryone = null },
            title = { Text("Delete for everyone?") },
            text = {
                Text("This message will be replaced with \"This message was deleted\" for everyone in this chat.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteForEveryone(deleteTarget)
                        messageToDeleteEveryone = null
                    },
                    modifier = Modifier.testTag("confirm_delete_message_button"),
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { messageToDeleteEveryone = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    // Block / Unblock Confirmation (direct chats only)
    if (showBlockDialog && !isGroup) {
        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            title = { Text(if (isBlocked) "Unblock $headerTitle?" else "Block $headerTitle?") },
            text = {
                Text(
                    if (isBlocked) "$headerTitle will be able to send you messages again."
                    else "$headerTitle won't be able to send you new messages in Huzaifchat."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.toggleBlockPeer(isBlocked)
                        showBlockDialog = false
                    },
                    modifier = Modifier.testTag("confirm_block_button"),
                ) {
                    Text(
                        text = if (isBlocked) "Unblock" else "Block",
                        color = if (isBlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    // Contact Info Dialog (direct chats only)
    if (showContactInfo && !isGroup) {
        AlertDialog(
            onDismissRequest = { showContactInfo = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UserAvatar(
                        name = headerTitle,
                        photoUrl = peerPhoto,
                        photoBase64 = peerProfile?.photoBase64,
                        size = 48.dp,
                        showOnlineDot = true,
                        isOnline = peerOnline,
                        ringColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(headerTitle, style = MaterialTheme.typography.titleMedium)
                        val peerUsername = peerProfile?.username.orEmpty()
                        if (peerUsername.isNotBlank()) {
                            Text(
                                text = peerUsername,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = formatLastSeen(peerProfile?.online == true, peerProfile?.lastSeen),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "About",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = peerProfile?.about?.ifBlank { "Available on Huzaifchat" } ?: "Available on Huzaifchat",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showContactInfo = false }) {
                    Text("Close")
                }
            },
        )
    }

    // Group Info & Management Sheet
    val groupDoc = chat
    if (showGroupInfo && isGroup && groupDoc != null) {
        GroupInfoSheet(
            chat = groupDoc,
            currentUserId = viewModel.currentUserId,
            memberProfiles = groupMemberProfiles,
            lookupState = memberLookup,
            pendingRequestCount = joinRequests.size,
            onUpdateGroupInfo = { name, iconKey, description, photoBase64, clearPhoto ->
                viewModel.updateGroupInfo(
                    groupName = name,
                    groupIconKey = iconKey,
                    groupDescription = description,
                    groupPhotoBase64 = photoBase64,
                    clearGroupPhoto = clearPhoto,
                )
            },
            onSetDisappearingDuration = viewModel::setDisappearingDuration,
            onToggleMute = viewModel::toggleMute,
            onToggleMediaVisibility = viewModel::toggleMediaVisibility,
            onOpenPermissions = {
                showGroupInfo = false
                showGroupPermissions = true
            },
            onSearchMessages = {
                showGroupInfo = false
                viewModel.setSearchOpen(true)
            },
            onSearchMember = viewModel::searchMemberByUsername,
            onAddMember = viewModel::addGroupMember,
            onRemoveMember = viewModel::removeGroupMember,
            onSetAdmin = viewModel::setGroupAdmin,
            onTransferOwnership = viewModel::transferOwnership,
            onReportGroup = viewModel::reportGroup,
            onLeaveGroup = {
                showGroupInfo = false
                viewModel.leaveGroup(onBack)
            },
            onDismiss = {
                showGroupInfo = false
                viewModel.resetMemberLookup()
            },
        )
    }

    // Admin-Only Group Permissions Sheet (with pending join requests & QR invite link)
    if (showGroupPermissions && isGroup && groupDoc != null && groupDoc.isAdmin(viewModel.currentUserId)) {
        GroupPermissionsSheet(
            chat = groupDoc,
            joinRequests = joinRequests,
            onSetWhoCanAddMembers = { choice -> viewModel.setGroupPermissions(whoCanAddMembers = choice) },
            onSetRequireAdminApproval = { enabled -> viewModel.setGroupPermissions(requireAdminApproval = enabled) },
            onSetOnlyAdminsCanSend = { enabled -> viewModel.setGroupPermissions(onlyAdminsCanSend = enabled) },
            onSetNewMembersSeeHistory = { enabled -> viewModel.setGroupPermissions(newMembersSeeHistory = enabled) },
            onSetWhoCanEditSettings = { choice -> viewModel.setGroupPermissions(whoCanEditSettings = choice) },
            onApproveRequest = viewModel::approveJoinRequest,
            onRejectRequest = viewModel::rejectJoinRequest,
            onEnsureInviteCode = viewModel::ensureInviteCode,
            onResetInviteCode = viewModel::resetInviteCode,
            onCopiedNotice = {
                Toast.makeText(context, "Invite link copied", Toast.LENGTH_SHORT).show()
            },
            onBack = {
                showGroupPermissions = false
                showGroupInfo = true
            },
            onDismiss = { showGroupPermissions = false },
        )
    }

    if (showMediaLinksDocs) {
        ChatMediaLinksDocsSheet(
            chatTitle = headerTitle,
            messages = nonClearedMessages,
            onDismiss = { showMediaLinksDocs = false },
        )
    }

    if (showDisappearingDialog && chat != null) {
        val canEditTimer = !isGroup || (chat?.canUserEditSettings(viewModel.currentUserId) == true)
        ChatDisappearingDialog(
            currentOption = chat?.disappearingOption() ?: DisappearingOption.OFF,
            canEdit = canEditTimer,
            onSelect = viewModel::setDisappearingDuration,
            onDismiss = { showDisappearingDialog = false },
        )
    }

    if (showThemeSheet) {
        ChatThemeSheet(
            selectedKey = chatThemeKey,
            isDark = baseChatColors.isDark,
            onSelect = onSelectChatTheme,
            onDismiss = { showThemeSheet = false },
        )
    }

    if (showReportDialog) {
        ReportTargetDialog(
            title = if (isGroup) "Report group?" else "Report $headerTitle?",
            subtitle = "Your report will be saved privately for the app owner to review.",
            onSubmit = { reason, details ->
                viewModel.reportChat(reason, details)
            },
            onDismiss = { showReportDialog = false },
        )
    }

    if (showClearChatDialog) {
        ClearChatDialog(
            chatTitle = headerTitle,
            onConfirm = viewModel::clearChatForMe,
            onDismiss = { showClearChatDialog = false },
        )
    }

    if (showChatListsSheet) {
        ChatListsSheet(
            chatId = viewModel.chatId,
            chatTitle = headerTitle,
            lists = chatLists,
            onCreateList = viewModel::createChatList,
            onToggleChat = viewModel::toggleChatInList,
            onDeleteList = viewModel::deleteChatList,
            onDismiss = { showChatListsSheet = false },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun MessageBubbleRow(
    message: ChatMessage,
    currentUserId: String,
    isOutgoing: Boolean,
    isStarred: Boolean = false,
    fontSizeSp: Float = 15.5f,
    disableLinkPreviews: Boolean = false,
    outgoingBubbleColor: Color? = null,
    replyAccentOutgoingColor: Color? = null,
    senderLabel: String?,
    senderColor: Color,
    isVoicePlaying: Boolean = false,
    voicePositionMs: Long = 0L,
    voiceDurationMs: Long = 0L,
    voiceSpeed: Float = 1f,
    onLongPress: () -> Unit,
    onReplyQuick: () -> Unit,
    onToggleReaction: (String) -> Unit,
    onOpenPhoto: (base64: String, caption: String) -> Unit = { _, _ -> },
    onOpenVideo: (ChatMessage) -> Unit = {},
    onOpenDocument: (ChatMessage) -> Unit = {},
    onDownloadDocument: (ChatMessage) -> Unit = {},
    onToggleVoice: (ChatMessage) -> Unit = {},
    onCycleVoiceSpeed: () -> Unit = {},
    onMessageContact: (username: String) -> Unit = {},
    onOpenLocation: (lat: Double, lng: Double, label: String) -> Unit = { _, _, _ -> },
    onViewGroupInvite: (inviteCode: String) -> Unit = {},
) {
    val chatColors = LocalHuzaifchatColors.current
    val bubbleShape = if (isOutgoing) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    }
    val bubbleColor = if (isOutgoing) (outgoingBubbleColor ?: chatColors.outgoingBubble) else chatColors.incomingBubble
    val textColor = if (isOutgoing) chatColors.onOutgoingBubble else chatColors.onIncomingBubble
    val accentColor = if (isOutgoing) (replyAccentOutgoingColor ?: chatColors.replyAccentOutgoing) else chatColors.replyAccentIncoming
    val reactionCounts = message.reactionCounts()
    val myReaction = message.myReaction(currentUserId)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start,
    ) {
        Surface(
            color = if (message.messageType == "sticker" && !message.deleted) Color.Transparent else bubbleColor,
            shape = bubbleShape,
            tonalElevation = if (isOutgoing || message.messageType == "sticker") 0.dp else 1.dp,
            modifier = Modifier
                .widthIn(min = 84.dp, max = 300.dp)
                .clip(bubbleShape)
                .combinedClickable(
                    onClick = {},
                    onLongClick = onLongPress,
                    onDoubleClick = onReplyQuick,
                )
                .testTag(if (isOutgoing) "outgoing_message_bubble" else "incoming_message_bubble"),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                // Sender label inside group incoming messages
                if (!senderLabel.isNullOrBlank()) {
                    Text(
                        text = senderLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = senderColor,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }

                // Forwarded indicator
                if (message.forwarded && !message.deleted) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ForwardToInbox,
                            contentDescription = "Forwarded",
                            tint = textColor.copy(alpha = 0.6f),
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Forwarded",
                            style = MaterialTheme.typography.labelSmall,
                            fontStyle = FontStyle.Italic,
                            color = textColor.copy(alpha = 0.6f),
                        )
                    }
                }

                // Quoted Reply Block
                if (!message.deleted && !message.replyToMessageId.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(30.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(accentColor)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = message.replyToSenderName ?: "Message",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                            Text(
                                text = message.replyToText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = textColor.copy(alpha = 0.78f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Rich message body OR standard text body
                if (!message.deleted && message.isRichMessage) {
                    RichMessageBody(
                        message = message,
                        textColor = textColor,
                        accentColor = accentColor,
                        isVoicePlaying = isVoicePlaying,
                        voicePositionMs = voicePositionMs,
                        voiceDurationMs = voiceDurationMs,
                        voiceSpeed = voiceSpeed,
                        onOpenPhoto = onOpenPhoto,
                        onOpenVideo = onOpenVideo,
                        onOpenDocument = onOpenDocument,
                        onDownloadDocument = onDownloadDocument,
                        onToggleVoice = onToggleVoice,
                        onCycleVoiceSpeed = onCycleVoiceSpeed,
                        onMessageContact = onMessageContact,
                        onOpenLocation = onOpenLocation,
                        onViewGroupInvite = onViewGroupInvite,
                    )
                } else {
                    val hasLink = !message.deleted && !disableLinkPreviews &&
                        Regex("""(https?://|www\.)\S+""", RegexOption.IGNORE_CASE).containsMatchIn(message.text)
                    Text(
                        text = if (message.deleted) "This message was deleted" else message.text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = if (isEmojiOnly(message.text) && !message.deleted) (fontSizeSp + 12.5f).sp else fontSizeSp.sp,
                            lineHeight = if (isEmojiOnly(message.text) && !message.deleted) (fontSizeSp + 18.5f).sp else (fontSizeSp + 5.5f).sp,
                        ),
                        fontStyle = if (message.deleted) FontStyle.Italic else FontStyle.Normal,
                        color = if (message.deleted) textColor.copy(alpha = 0.58f) else textColor,
                    )
                    if (hasLink) {
                        val urlMatch = Regex("""(https?://\S+|www\.\S+)""", RegexOption.IGNORE_CASE).find(message.text)?.value
                        if (!urlMatch.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                                modifier = Modifier.padding(top = 4.dp),
                            ) {
                                Text(
                                    text = urlMatch.removePrefix("https://").removePrefix("http://").take(42),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }

                // Timestamp + star + delivery ticks
                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (isStarred && !message.deleted) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = "Starred",
                            tint = textColor.copy(alpha = 0.65f),
                            modifier = Modifier.size(11.dp),
                        )
                    }
                    Text(
                        text = formatTimeOnly(message.createdAt),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = textColor.copy(alpha = 0.62f),
                    )
                    if (isOutgoing && !message.deleted) {
                        MessageStatusTicks(
                            status = message.parsedStatus,
                            size = 14.dp,
                        )
                    }
                }
            }
        }

        // Reaction Pills Row
        if (reactionCounts.isNotEmpty() && !message.deleted) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp),
            ) {
                reactionCounts.forEach { (emoji, count) ->
                    val mine = myReaction == emoji
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (mine) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .then(
                                if (mine) Modifier.border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    RoundedCornerShape(12.dp),
                                ) else Modifier
                            )
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onToggleReaction(emoji) }
                            .testTag("reaction_pill_$emoji"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(text = emoji, fontSize = 12.sp)
                            if (count > 1) {
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (mine) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val SenderPalette = listOf(
    Color(0xFF0F6967),
    Color(0xFFC4553F),
    Color(0xFF3E5673),
    Color(0xFF6B3E6B),
    Color(0xFF2D6A4F),
    Color(0xFF9C6615),
)

private fun senderAccentColor(senderId: String): Color {
    if (senderId.isBlank()) return SenderPalette.first()
    val idx = abs(senderId.hashCode()) % SenderPalette.size
    return SenderPalette[idx]
}

private fun isEmojiOnly(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed.length > 8) return false
    return trimmed.none { it.isLetterOrDigit() }
}
