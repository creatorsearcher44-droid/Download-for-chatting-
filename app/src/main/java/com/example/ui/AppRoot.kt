package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AccountPrivacySettings
import com.example.data.AccountSecuritySettings
import com.example.data.AccountSession
import com.example.data.AccountSlotInfo
import com.example.data.AppIconDesign
import com.example.data.CallRecord
import com.example.data.CallRepository
import com.example.data.CallType
import com.example.data.Channel
import com.example.data.Chat
import com.example.data.ChatList
import com.example.data.ChatPrefState
import com.example.data.ChatRepository
import com.example.data.ChatUiSettings
import com.example.data.FeaturesRepository
import com.example.data.GroupInvite
import com.example.data.SecurityEvent
import com.example.data.StarredMessage
import com.example.data.StatusPrivacySettings
import com.example.data.StatusUpdate
import com.example.data.ThemePreferences
import com.example.data.UserProfile
import com.example.ui.components.HuzaifchatLogoMark
import com.example.ui.screens.AppearanceSettingsScreen
import com.example.ui.screens.BlockedUsersSheet
import com.example.ui.screens.BroadcastsScreen
import com.example.ui.screens.CallOverlayHost
import com.example.ui.screens.CallsScreen
import com.example.ui.screens.ChannelViewModel
import com.example.ui.screens.ChannelViewScreen
import com.example.ui.screens.ChatThreadScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.ChatsSettingsScreen
import com.example.ui.screens.ContactOption
import com.example.ui.screens.CreateGroupSheet
import com.example.ui.screens.EventsScreen
import com.example.ui.screens.ListsManagerScreen
import com.example.ui.screens.PinLockScreen
import com.example.ui.screens.PrivacySettingsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StatusPrivacySheet
import com.example.ui.screens.StatusScreen
import com.example.ui.screens.TwoStepPinLockOverlay
import com.example.ui.state.UiState
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.ActiveCallPhase
import com.example.ui.viewmodel.CallViewModel
import com.example.ui.viewmodel.ChatThreadViewModel
import com.example.ui.viewmodel.InviteLookupState
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.UsernameLookupState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

data class ShortcutChatTarget(
    val chatId: String,
    val peerUid: String = "",
    val isGroup: Boolean = false,
)

private enum class HomeTab(val label: String) {
    CHATS("Chats"),
    STATUS("Updates"),
    CALLS("Calls"),
    SETTINGS("Settings"),
}

private enum class SettingsSubScreen {
    NONE,
    PRIVACY,
    CHATS,
    APPEARANCE,
    LISTS,
    BROADCASTS,
    EVENTS,
}

private data class OpenThread(
    val chatId: String,
    val peerUid: String = "",
    val isGroup: Boolean = false,
)

private data class PendingCallRequest(
    val acceptCall: CallRecord? = null,
    val calleeUid: String = "",
    val calleeName: String = "",
    val calleePhotoUrl: String? = null,
    val chatId: String = "",
    val callType: CallType = CallType.VOICE,
)

@Composable
fun HuzaifchatMain(
    session: AccountSession,
    accounts: List<AccountSlotInfo>,
    isAddingAccount: Boolean,
    themeMode: ThemeMode,
    themePreferences: ThemePreferences? = null,
    initialShortcutChat: ShortcutChatTarget? = null,
    onConsumeShortcutChat: () -> Unit = {},
    onSelectTheme: (ThemeMode) -> Unit,
    onProfileSynced: (UserProfile) -> Unit,
    onAddAccount: () -> Unit,
    onSwitchAccount: (slotId: String) -> Unit,
    onLogOutAccount: (slotId: String, beforeSignOut: suspend () -> Unit) -> Unit,
) {
    val currentUserId = session.slot.uid
    val sessionKey = "${session.slot.slotId}:$currentUserId"
    val scope = rememberCoroutineScope()
    val appContext = LocalContext.current.applicationContext

    val mainViewModel: MainViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val repository = ChatRepository(session.db, session.auth)
                MainViewModel(
                    repository = repository,
                    currentUserId = currentUserId,
                    onProfileSynced = onProfileSynced,
                )
            }
        },
    )

    val callViewModel: CallViewModel = viewModel(
        key = "$sessionKey:calls",
        factory = viewModelFactory {
            initializer {
                val callRepo = CallRepository(session.db, session.auth)
                CallViewModel(
                    appContext = appContext,
                    repository = callRepo,
                    currentUserId = currentUserId,
                )
            }
        },
    )

    // Lifecycle-aware online/last-seen presence scoped to active account only
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, mainViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mainViewModel.setOnline(true)
                Lifecycle.Event.ON_STOP -> mainViewModel.setOnline(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var activeTab by remember { mutableStateOf(HomeTab.CHATS) }
    var openThread by remember { mutableStateOf<OpenThread?>(null) }
    var openChannelId by remember { mutableStateOf<String?>(null) }
    var settingsSubScreen by remember { mutableStateOf(SettingsSubScreen.NONE) }
    var pendingLockedThread by remember { mutableStateOf<OpenThread?>(null) }
    var showStatusPrivacyFromSettings by remember { mutableStateOf(false) }
    var showBlockedFromPrivacy by remember { mutableStateOf(false) }
    var showNewGroupFromThread by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(initialShortcutChat) {
        val target = initialShortcutChat ?: return@LaunchedEffect
        openChannelId = null
        openThread = OpenThread(target.chatId, target.peerUid, target.isGroup)
        onConsumeShortcutChat()
    }

    val profile by mainViewModel.currentProfile.collectAsStateWithLifecycle()
    val chatsState by mainViewModel.chatsState.collectAsStateWithLifecycle()
    val statusesState by mainViewModel.statusesState.collectAsStateWithLifecycle()
    val peerProfiles by mainViewModel.peerProfiles.collectAsStateWithLifecycle()
    val blockedUids by mainViewModel.blockedUids.collectAsStateWithLifecycle()
    val statusPrivacy by mainViewModel.statusPrivacy.collectAsStateWithLifecycle()
    val starredMessages by mainViewModel.starredMessages.collectAsStateWithLifecycle()
    val chatLists by mainViewModel.chatLists.collectAsStateWithLifecycle()
    val clearedAtByChat by mainViewModel.clearedAtByChat.collectAsStateWithLifecycle()
    val channelsState by mainViewModel.channelsState.collectAsStateWithLifecycle()
    val followedChannelIds by mainViewModel.followedChannelIds.collectAsStateWithLifecycle()
    val isCreatingChannel by mainViewModel.isCreatingChannel.collectAsStateWithLifecycle()
    val isSavingPrivacy by mainViewModel.isSavingPrivacy.collectAsStateWithLifecycle()
    val usernameLookup by mainViewModel.usernameLookup.collectAsStateWithLifecycle()
    val inviteLookup by mainViewModel.inviteLookup.collectAsStateWithLifecycle()
    val isJoiningInvite by mainViewModel.isJoiningInvite.collectAsStateWithLifecycle()
    val actionMessage by mainViewModel.actionMessage.collectAsStateWithLifecycle()
    val isSavingProfile by mainViewModel.isSavingProfile.collectAsStateWithLifecycle()
    val isPostingStatus by mainViewModel.isPostingStatus.collectAsStateWithLifecycle()
    val isCreatingGroup by mainViewModel.isCreatingGroup.collectAsStateWithLifecycle()
    val securitySettings by mainViewModel.securitySettings.collectAsStateWithLifecycle()
    val securityEvents by mainViewModel.securityEvents.collectAsStateWithLifecycle()
    val isTwoStepLocked by mainViewModel.isTwoStepLocked.collectAsStateWithLifecycle()
    val isSavingSecurity by mainViewModel.isSavingSecurity.collectAsStateWithLifecycle()
    val isDeletingAccount by mainViewModel.isDeletingAccount.collectAsStateWithLifecycle()
    val deleteAccountError by mainViewModel.deleteAccountError.collectAsStateWithLifecycle()
    val privacySettings by mainViewModel.privacySettings.collectAsStateWithLifecycle()
    val privacyLocks by mainViewModel.privacyLocks.collectAsStateWithLifecycle()
    val isAppLocked by mainViewModel.isAppLocked.collectAsStateWithLifecycle()
    val chatPrefsByChat by mainViewModel.chatPrefsByChat.collectAsStateWithLifecycle()
    val latestBackup by mainViewModel.latestBackup.collectAsStateWithLifecycle()
    val broadcastLists by mainViewModel.broadcastLists.collectAsStateWithLifecycle()
    val events by mainViewModel.events.collectAsStateWithLifecycle()
    val isToolsBusy by mainViewModel.isToolsBusy.collectAsStateWithLifecycle()
    val chatUiSettings by remember(currentUserId, themePreferences) {
        themePreferences?.chatUiSettingsFor(currentUserId) ?: flowOf(ChatUiSettings())
    }.collectAsStateWithLifecycle(initialValue = ChatUiSettings())

    val callHistory by callViewModel.callHistory.collectAsStateWithLifecycle()
    val callPhase by callViewModel.phase.collectAsStateWithLifecycle()
    val callElapsedSec by callViewModel.elapsedSec.collectAsStateWithLifecycle()
    val callError by callViewModel.callError.collectAsStateWithLifecycle()
    val isCallMuted by callViewModel.isMuted.collectAsStateWithLifecycle()
    val isCallSpeakerOn by callViewModel.isSpeakerOn.collectAsStateWithLifecycle()
    val isCallCameraEnabled by callViewModel.isCameraEnabled.collectAsStateWithLifecycle()
    val callConnState by callViewModel.connectionState.collectAsStateWithLifecycle()
    val localVideoTrack by callViewModel.localVideoTrack.collectAsStateWithLifecycle()
    val remoteVideoTrack by callViewModel.remoteVideoTrack.collectAsStateWithLifecycle()

    var pendingCallRequest by remember { mutableStateOf<PendingCallRequest?>(null) }

    val activeAccount = remember(accounts, session.slot) {
        accounts.firstOrNull { it.slotId == session.slot.slotId } ?: session.slot
    }

    val performPendingCall: (PendingCallRequest) -> Unit = { req ->
        if (req.acceptCall != null) {
            callViewModel.acceptIncomingCall()
        } else {
            val callerProfile = profile ?: UserProfile(
                userId = currentUserId,
                displayName = activeAccount.displayName.ifBlank { "Huzaifchat User" },
            )
            callViewModel.startOutgoingCall(
                calleeUid = req.calleeUid,
                calleeName = req.calleeName,
                calleePhotoUrl = req.calleePhotoUrl,
                chatId = req.chatId,
                callType = req.callType,
                callerProfile = callerProfile,
            )
        }
    }

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val req = pendingCallRequest
        pendingCallRequest = null
        if (req == null) return@rememberLauncherForActivityResult
        val needsCamera = req.callType == CallType.VIDEO
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camOk = !needsCamera ||
            grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (micOk && camOk) {
            performPendingCall(req)
        } else {
            val needed = if (!micOk && !camOk) "microphone and camera" else if (!micOk) "microphone" else "camera"
            scope.launch {
                snackbarHostState.showSnackbar("Allow $needed permission to join this call.")
            }
        }
    }

    val requestCallWithPermissions: (PendingCallRequest) -> Unit = { req ->
        val perms = buildList {
            if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (req.callType == CallType.VIDEO &&
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (perms.isEmpty()) {
            performPendingCall(req)
        } else {
            pendingCallRequest = req
            callPermissionLauncher.launch(perms.toTypedArray())
        }
    }

    val requestStartCall: (String, String, String?, String, CallType) -> Unit = { uid, name, photo, chatId, type ->
        if (uid in blockedUids) {
            scope.launch {
                snackbarHostState.showSnackbar("Unblock this contact before calling.")
            }
        } else {
            requestCallWithPermissions(
                PendingCallRequest(
                    calleeUid = uid,
                    calleeName = name,
                    calleePhotoUrl = photo,
                    chatId = chatId,
                    callType = type,
                )
            )
        }
    }

    val requestAcceptCall: (CallRecord) -> Unit = { call ->
        requestCallWithPermissions(
            PendingCallRequest(
                acceptCall = call,
                callType = if (call.isVideo) CallType.VIDEO else CallType.VOICE,
            )
        )
    }

    LaunchedEffect(actionMessage) {
        val msg = actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        mainViewModel.clearActionMessage()
    }

    LaunchedEffect(callError) {
        val msg = callError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        callViewModel.clearError()
    }

    val totalUnread = remember(chatsState, currentUserId) {
        (chatsState as? UiState.Success)?.data?.sumOf { it.unreadCountFor(currentUserId) } ?: 0
    }
    val hasContactStatuses = remember(statusesState, currentUserId) {
        (statusesState as? UiState.Success)?.data?.any { it.authorId != currentUserId } == true
    }
    val missedCallsCount = remember(callHistory, currentUserId) {
        callHistory.count { it.isMissedFor(currentUserId) }
    }

    val handleLogout: (AccountSlotInfo) -> Unit = { slot ->
        val before: suspend () -> Unit = if (slot.slotId == session.slot.slotId) {
            { mainViewModel.prepareSignOut() }
        } else {
            {}
        }
        onLogOutAccount(slot.slotId, before)
    }

    if (isTwoStepLocked) {
        TwoStepPinLockOverlay(
            accountName = profile?.displayName?.takeIf { it.isNotBlank() } ?: activeAccount.displayName,
            pinHint = securitySettings.pinHint,
            onVerifyPin = mainViewModel::unlockWithPin,
            onSignOutInstead = { handleLogout(activeAccount) },
        )
        return
    }

    if (isAppLocked && privacyLocks.hasPin) {
        PinLockScreen(
            title = "Huzaifchat is locked",
            subtitle = "Enter your 6-digit App Lock PIN for ${activeAccount.displayName}.",
            pinHint = privacyLocks.pinHint,
            onVerifyPin = mainViewModel::unlockAppLock,
            onSecondaryActionLabel = "Log out instead",
            onSecondaryAction = { handleLogout(activeAccount) },
        )
        return
    }

    val lockedTarget = pendingLockedThread
    if (lockedTarget != null) {
        PinLockScreen(
            title = "Chat is locked",
            subtitle = "Enter your 6-digit lock PIN to view this conversation.",
            pinHint = privacyLocks.pinHint,
            onVerifyPin = { pin ->
                val ok = privacyLocks.verifyPin(pin)
                if (ok) {
                    pendingLockedThread = null
                    openChannelId = null
                    openThread = lockedTarget
                }
                ok
            },
            onSecondaryActionLabel = "Cancel",
            onSecondaryAction = { pendingLockedThread = null },
        )
        return
    }

    val thread = openThread
    val activeOverlayKey = when {
        thread != null -> "chat:${thread.chatId}"
        openChannelId != null -> "channel:$openChannelId"
        settingsSubScreen != SettingsSubScreen.NONE -> "sub:${settingsSubScreen.name}"
        else -> "home"
    }
    Box(modifier = Modifier.fillMaxSize()) {
    AnimatedContent(
        targetState = activeOverlayKey,
        transitionSpec = {
            if (targetState != "home") {
                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith fadeOut()
            } else {
                fadeIn() togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
            }
        },
        label = "thread_navigation",
    ) { overlayKey ->
        val activeThread = thread
        val activeChannelId = openChannelId
        if (overlayKey.startsWith("chat:") && activeThread != null) {
            val threadVmKey = "$sessionKey:${activeThread.chatId}"
            val threadViewModel: ChatThreadViewModel = viewModel(
                key = threadVmKey,
                factory = viewModelFactory {
                    initializer {
                        val repository = ChatRepository(session.db, session.auth)
                        ChatThreadViewModel(
                            repository = repository,
                            currentUserId = currentUserId,
                            chatId = activeThread.chatId,
                            peerUid = activeThread.peerUid,
                            isGroup = activeThread.isGroup,
                        )
                    }
                },
            )
            val chatThemeKey by remember(currentUserId, activeThread.chatId, themePreferences) {
                themePreferences?.chatThemeFor(currentUserId, activeThread.chatId)
                    ?: kotlinx.coroutines.flow.flowOf("default")
            }.collectAsStateWithLifecycle(initialValue = "default")

            val threadAvailableChats = (chatsState as? UiState.Success)?.data.orEmpty()
            val threadAvailableContacts = remember(peerProfiles, currentUserId) {
                peerProfiles.values
                    .filter { it.userId != currentUserId && it.username.matches(Regex("""^huz_[0-9]{7}$""")) }
                    .sortedBy { it.displayName.lowercase() }
            }
            ChatThreadScreen(
                viewModel = threadViewModel,
                chatThemeKey = chatThemeKey,
                fontSizeSp = chatUiSettings.fontSize.bodySp,
                enterIsSend = chatUiSettings.enterIsSend,
                defaultReactions = chatUiSettings.defaultReactions,
                disableLinkPreviews = privacySettings.disableLinkPreviews,
                availableChats = threadAvailableChats,
                availableContacts = threadAvailableContacts,
                peerProfiles = peerProfiles,
                onSelectChatTheme = { nextKey ->
                    if (themePreferences != null) {
                        scope.launch {
                            themePreferences.setChatThemeFor(currentUserId, activeThread.chatId, nextKey)
                        }
                    }
                },
                onOpenNewGroup = {
                    mainViewModel.resetUsernameLookup()
                    showNewGroupFromThread = true
                },
                onViewGroupInvite = { code ->
                    mainViewModel.previewInviteLink(code)
                },
                onMessageContactByUsername = { username ->
                    val existing = peerProfiles.values.firstOrNull { it.username.equals(username, ignoreCase = true) }
                    if (existing != null) {
                        mainViewModel.startChatWith(existing) { chatId, peerUid ->
                            openThread = OpenThread(chatId, peerUid, isGroup = false)
                        }
                    } else {
                        mainViewModel.searchByExactUsername(username)
                        openThread = null
                        activeTab = HomeTab.CHATS
                    }
                },
                onStartVoiceCall = { peerUid, peerName, peerPhotoUrl, chatId ->
                    requestStartCall(peerUid, peerName, peerPhotoUrl, chatId, CallType.VOICE)
                },
                onStartVideoCall = { peerUid, peerName, peerPhotoUrl, chatId ->
                    requestStartCall(peerUid, peerName, peerPhotoUrl, chatId, CallType.VIDEO)
                },
                onBack = { openThread = null },
            )
        } else if (overlayKey.startsWith("channel:") && activeChannelId != null) {
            val channelVmKey = "$sessionKey:ch:$activeChannelId"
            val channelViewModel: ChannelViewModel = viewModel(
                key = channelVmKey,
                factory = viewModelFactory {
                    initializer {
                        ChannelViewModel(
                            features = FeaturesRepository(session.db, session.auth),
                            channelId = activeChannelId,
                        )
                    }
                },
            )
            ChannelViewScreen(
                viewModel = channelViewModel,
                isFollowing = activeChannelId in followedChannelIds,
                onToggleFollow = mainViewModel::toggleFollowChannel,
                onReportChannel = mainViewModel::reportChannel,
                onBack = { openChannelId = null },
            )
        } else if (overlayKey.startsWith("sub:")) {
            val allChats = (chatsState as? UiState.Success)?.data.orEmpty()
            val archivedCount = chatPrefsByChat.values.count { it.archived }
            when (settingsSubScreen) {
                SettingsSubScreen.PRIVACY -> PrivacySettingsScreen(
                    currentUserId = currentUserId,
                    privacy = privacySettings,
                    statusPrivacy = statusPrivacy,
                    locks = privacyLocks,
                    blockedCount = blockedUids.size,
                    chats = allChats,
                    peerProfiles = peerProfiles,
                    isSaving = isSavingPrivacy,
                    onSavePrivacy = mainViewModel::savePrivacySettings,
                    onOpenStatusPrivacy = { showStatusPrivacyFromSettings = true },
                    onOpenBlocked = {
                        mainViewModel.loadBlockedPeerProfiles(blockedUids)
                        showBlockedFromPrivacy = true
                    },
                    onSaveLockPin = mainViewModel::saveLockPin,
                    onToggleAppLock = mainViewModel::setAppLockEnabled,
                    onToggleChatLocked = mainViewModel::toggleChatLocked,
                    onBack = { settingsSubScreen = SettingsSubScreen.NONE },
                )
                SettingsSubScreen.CHATS -> ChatsSettingsScreen(
                    uiSettings = chatUiSettings,
                    latestBackup = latestBackup,
                    isBusy = isToolsBusy,
                    archivedCount = archivedCount,
                    onSetEnterIsSend = { enabled ->
                        if (themePreferences != null) scope.launch { themePreferences.setEnterIsSend(currentUserId, enabled) }
                    },
                    onSetMediaVisibility = { enabled ->
                        if (themePreferences != null) scope.launch { themePreferences.setMediaVisibility(currentUserId, enabled) }
                    },
                    onSetFontSize = { size ->
                        if (themePreferences != null) scope.launch { themePreferences.setFontSize(currentUserId, size) }
                    },
                    onSetDefaultReactions = { emojis ->
                        if (themePreferences != null) scope.launch { themePreferences.setDefaultReactions(currentUserId, emojis) }
                    },
                    onSetKeepChatsArchived = { enabled ->
                        if (themePreferences != null) scope.launch { themePreferences.setKeepChatsArchived(currentUserId, enabled) }
                    },
                    onCreateBackup = mainViewModel::createBackup,
                    onRestoreBackup = mainViewModel::restoreBackup,
                    onExportTransferBundle = mainViewModel::buildTransferBundle,
                    onClearAllChats = mainViewModel::clearAllChatsForMe,
                    onDeleteAllChats = mainViewModel::deleteAllChatsForMe,
                    onBack = { settingsSubScreen = SettingsSubScreen.NONE },
                )
                SettingsSubScreen.APPEARANCE -> AppearanceSettingsScreen(
                    themeMode = themeMode,
                    uiSettings = chatUiSettings,
                    onSelectThemeMode = onSelectTheme,
                    onSelectAccent = { palette ->
                        if (themePreferences != null) scope.launch { themePreferences.setAccentPaletteFor(currentUserId, palette) }
                    },
                    onSelectDefaultChatTheme = { key ->
                        if (themePreferences != null) scope.launch { themePreferences.setDefaultChatTheme(currentUserId, key) }
                    },
                    onSelectAppIcon = { icon ->
                        if (themePreferences != null) scope.launch { themePreferences.setAppIcon(currentUserId, icon) }
                    },
                    onBack = { settingsSubScreen = SettingsSubScreen.NONE },
                )
                SettingsSubScreen.LISTS -> ListsManagerScreen(
                    currentUserId = currentUserId,
                    chats = allChats,
                    peerProfiles = peerProfiles,
                    chatLists = chatLists,
                    onCreateList = mainViewModel::createChatList,
                    onEnsureFavorites = mainViewModel::ensureFavoritesList,
                    onToggleChatInList = mainViewModel::toggleChatInList,
                    onRenameList = mainViewModel::renameChatList,
                    onDeleteList = mainViewModel::deleteChatList,
                    onBack = { settingsSubScreen = SettingsSubScreen.NONE },
                )
                SettingsSubScreen.BROADCASTS -> BroadcastsScreen(
                    currentUserId = currentUserId,
                    chats = allChats,
                    peerProfiles = peerProfiles,
                    broadcastLists = broadcastLists,
                    isBusy = isToolsBusy,
                    onSaveList = mainViewModel::saveBroadcastList,
                    onDeleteList = mainViewModel::deleteBroadcastList,
                    onSendBroadcast = mainViewModel::sendBroadcast,
                    onBack = { settingsSubScreen = SettingsSubScreen.NONE },
                )
                SettingsSubScreen.EVENTS -> EventsScreen(
                    currentUserId = currentUserId,
                    chats = allChats,
                    peerProfiles = peerProfiles,
                    events = events,
                    onCreateEvent = mainViewModel::createEvent,
                    onSetRsvp = mainViewModel::setEventRsvp,
                    onDeleteEvent = mainViewModel::deleteEvent,
                    onBack = { settingsSubScreen = SettingsSubScreen.NONE },
                )
                SettingsSubScreen.NONE -> Unit
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp
                val tabBodyContent: @Composable (Modifier) -> Unit = { mod ->
                    TabBody(
                        activeTab = activeTab,
                        currentUserId = currentUserId,
                        activeAccount = activeAccount,
                        accounts = accounts,
                        isAddingAccount = isAddingAccount,
                        profile = profile,
                        chatsState = chatsState,
                        statusesState = statusesState,
                        callHistory = callHistory,
                        peerProfiles = peerProfiles,
                        blockedUids = blockedUids,
                        statusPrivacy = statusPrivacy,
                        isSavingPrivacy = isSavingPrivacy,
                        starredMessages = starredMessages,
                        chatLists = chatLists,
                        clearedAtByChat = clearedAtByChat,
                        channelsState = channelsState,
                        followedChannelIds = followedChannelIds,
                        isCreatingChannel = isCreatingChannel,
                        usernameLookup = usernameLookup,
                        inviteLookup = inviteLookup,
                        isJoiningInvite = isJoiningInvite,
                        themeMode = themeMode,
                        securitySettings = securitySettings,
                        securityEvents = securityEvents,
                        isSavingProfile = isSavingProfile,
                        isSavingSecurity = isSavingSecurity,
                        isDeletingAccount = isDeletingAccount,
                        deleteAccountError = deleteAccountError,
                        isPostingStatus = isPostingStatus,
                        isCreatingGroup = isCreatingGroup,
                        onSelectTheme = onSelectTheme,
                        onOpenChat = { chatId, peerUid, isGroup ->
                            openChannelId = null
                            openThread = OpenThread(chatId, peerUid, isGroup)
                        },
                        onSearchUsername = mainViewModel::searchByExactUsername,
                        onResetUsernameLookup = mainViewModel::resetUsernameLookup,
                        onStartChatWith = { peer ->
                            mainViewModel.startChatWith(peer) { chatId, peerUid ->
                                openThread = OpenThread(chatId, peerUid, isGroup = false)
                            }
                        },
                        onCreateGroup = { name, iconKey, members, description, photoBase64, onDone ->
                            mainViewModel.createGroupChat(
                                groupName = name,
                                groupIconKey = iconKey,
                                members = members,
                                groupDescription = description,
                                groupPhotoBase64 = photoBase64,
                            ) { chatId ->
                                onDone()
                                openThread = OpenThread(chatId, peerUid = "", isGroup = true)
                            }
                        },
                        onPreviewInvite = mainViewModel::previewInviteLink,
                        onResetInviteLookup = mainViewModel::resetInviteLookup,
                        onJoinInvite = { invite, onDone ->
                            mainViewModel.joinGroupByInvite(
                                invite = invite,
                                onJoined = { chatId ->
                                    onDone()
                                    openThread = OpenThread(chatId, peerUid = "", isGroup = true)
                                },
                                onRequested = onDone,
                            )
                        },
                        onPostTextStatus = mainViewModel::postTextStatus,
                        onPostPhotoStatus = mainViewModel::postPhotoStatus,
                        onMarkStatusViewed = mainViewModel::recordStatusView,
                        onReplyToStatus = { status, replyText, onResult ->
                            mainViewModel.replyToStatus(
                                status = status,
                                replyText = replyText,
                                onSent = { chatId, peerUid ->
                                    onResult(true)
                                    openThread = OpenThread(chatId, peerUid, isGroup = false)
                                },
                                onFailed = { onResult(false) },
                            )
                        },
                        onDeleteStatus = { id -> mainViewModel.deleteStatus(id) },
                        onSaveStatusPrivacy = mainViewModel::saveStatusPrivacy,
                        onOpenSettingsTab = { activeTab = HomeTab.SETTINGS },
                        onUnstarMessage = mainViewModel::unstarMessage,
                        onCreateChannel = mainViewModel::createChannel,
                        onOpenChannel = { chId ->
                            openThread = null
                            openChannelId = chId
                        },
                        onToggleFollowChannel = mainViewModel::toggleFollowChannel,
                        onSaveProfile = mainViewModel::updateProfile,
                        onSaveTwoStepPin = mainViewModel::saveTwoStepPin,
                        onDisableTwoStepPin = mainViewModel::disableTwoStepPin,
                        onToggleSecurityNotifications = mainViewModel::setSecurityNotifications,
                        onClearSecurityEvents = mainViewModel::clearSecurityEvents,
                        onClearDeleteAccountError = mainViewModel::clearDeleteAccountError,
                        onDeleteAccount = {
                            mainViewModel.deleteMyAccount { _ ->
                                handleLogout(activeAccount)
                            }
                        },
                        onLoadBlockedProfiles = mainViewModel::loadBlockedPeerProfiles,
                        onUnblockUser = mainViewModel::unblockUser,
                        onAddAccount = onAddAccount,
                        onSwitchAccount = onSwitchAccount,
                        onLogOutAccount = handleLogout,
                        onSignOut = { handleLogout(activeAccount) },
                        chatPrefsByChat = chatPrefsByChat,
                        lockedChatIds = privacyLocks.lockedChatIds.toSet(),
                        keepChatsArchived = chatUiSettings.keepChatsArchived,
                        onToggleArchiveChat = mainViewModel::setChatArchived,
                        onDeleteChatForMe = mainViewModel::deleteChatForMe,
                        onOpenLockedChat = { chat ->
                            pendingLockedThread = OpenThread(
                                chatId = chat.id,
                                peerUid = chat.otherMemberUid(currentUserId),
                                isGroup = chat.isGroup,
                            )
                        },
                        privacySummary = buildString {
                            append("Last seen: ${privacySettings.parsedLastSeen.label}")
                            if (!privacySettings.readReceiptsEnabled) append(" · Receipts off")
                            if (privacyLocks.appLockEnabled) append(" · App locked")
                        },
                        listsCount = chatLists.size,
                        broadcastsCount = broadcastLists.size,
                        eventsCount = events.size,
                        appIconDesign = chatUiSettings.appIcon,
                        onOpenPrivacy = { settingsSubScreen = SettingsSubScreen.PRIVACY },
                        onOpenChatsSettings = { settingsSubScreen = SettingsSubScreen.CHATS },
                        onOpenAppearance = { settingsSubScreen = SettingsSubScreen.APPEARANCE },
                        onOpenLists = { settingsSubScreen = SettingsSubScreen.LISTS },
                        onOpenBroadcasts = { settingsSubScreen = SettingsSubScreen.BROADCASTS },
                        onOpenEvents = { settingsSubScreen = SettingsSubScreen.EVENTS },
                        onStartCall = requestStartCall,
                        onDeleteCall = callViewModel::deleteCallFromHistory,
                        modifier = mod,
                    )
                }

                if (useRail) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.safeDrawing,
                            header = {
                                Spacer(Modifier.width(4.dp))
                                HuzaifchatLogoMark(size = 36.dp)
                            },
                        ) {
                            HomeTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { activeTab = tab },
                                    icon = { TabIcon(tab, selected, totalUnread, hasContactStatuses, missedCallsCount) },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                                )
                            }
                        }
                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            containerColor = MaterialTheme.colorScheme.background,
                            modifier = Modifier.weight(1f),
                        ) { padding ->
                            tabBodyContent(Modifier.padding(padding))
                        }
                    }
                } else {
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp,
                            ) {
                                HomeTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { activeTab = tab },
                                        icon = { TabIcon(tab, selected, totalUnread, hasContactStatuses, missedCallsCount) },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                                    )
                                }
                            }
                        },
                    ) { padding ->
                        tabBodyContent(Modifier.padding(padding))
                    }
                }
            }
        }
    }

    if (callPhase !is ActiveCallPhase.Idle) {
        CallOverlayHost(
            phase = callPhase,
            currentUserId = currentUserId,
            peerProfiles = peerProfiles,
            eglBase = callViewModel.eglBase,
            localVideoTrack = localVideoTrack,
            remoteVideoTrack = remoteVideoTrack,
            connectionState = callConnState,
            elapsedSec = callElapsedSec,
            isMuted = isCallMuted,
            isSpeakerOn = isCallSpeakerOn,
            isCameraEnabled = isCallCameraEnabled,
            onAccept = requestAcceptCall,
            onDecline = callViewModel::declineIncomingCall,
            onEnd = { callViewModel.endActiveCall() },
            onToggleMute = callViewModel::toggleMute,
            onToggleSpeaker = callViewModel::toggleSpeaker,
            onToggleCamera = callViewModel::toggleCamera,
            onSwitchCamera = callViewModel::switchCamera,
            onDismissEnded = callViewModel::dismissEndedBanner,
        )
    }
    }

    if (showNewGroupFromThread) {
        CreateGroupSheet(
            lookupState = usernameLookup,
            isCreating = isCreatingGroup,
            onSearchUsername = mainViewModel::searchByExactUsername,
            onResetLookup = mainViewModel::resetUsernameLookup,
            onCreateGroup = { name, iconKey, members, description, photoBase64 ->
                mainViewModel.createGroupChat(
                    groupName = name,
                    groupIconKey = iconKey,
                    members = members,
                    groupDescription = description,
                    groupPhotoBase64 = photoBase64,
                ) { chatId ->
                    showNewGroupFromThread = false
                    openChannelId = null
                    openThread = OpenThread(chatId, peerUid = "", isGroup = true)
                }
            },
            onDismiss = {
                showNewGroupFromThread = false
                mainViewModel.resetUsernameLookup()
            },
        )
    }

    if (showStatusPrivacyFromSettings) {
        val allChats = (chatsState as? UiState.Success)?.data.orEmpty()
        val contacts = remember(allChats, currentUserId, peerProfiles) {
            allChats
                .flatMap { it.effectiveMemberUids }
                .filter { it.isNotBlank() && it != currentUserId }
                .distinct()
                .map { uid ->
                    val p = peerProfiles[uid]
                    ContactOption(
                        uid = uid,
                        displayName = p?.displayName?.ifBlank { "Contact" } ?: "Contact",
                        photoUrl = p?.photoUrl,
                    )
                }
        }
        StatusPrivacySheet(
            currentSettings = statusPrivacy,
            contacts = contacts,
            isSaving = isSavingPrivacy,
            onSave = { next ->
                mainViewModel.saveStatusPrivacy(next) {
                    showStatusPrivacyFromSettings = false
                }
            },
            onDismiss = { showStatusPrivacyFromSettings = false },
        )
    }

    if (showBlockedFromPrivacy) {
        BlockedUsersSheet(
            blockedUids = blockedUids,
            peerProfiles = peerProfiles,
            onUnblock = mainViewModel::unblockUser,
            onDismiss = { showBlockedFromPrivacy = false },
        )
    }

    // Group invite preview dialog triggered from "View group" button on invite cards inside chats.
    if (openThread != null) {
        when (val inv = inviteLookup) {
            is InviteLookupState.Found -> {
                AlertDialog(
                    onDismissRequest = { mainViewModel.resetInviteLookup() },
                    title = { Text(inv.invite.groupName.ifBlank { "Group invite" }) },
                    text = {
                        Text(
                            if (inv.invite.requireAdminApproval) {
                                "This group requires admin approval to join. Send a join request?"
                            } else {
                                "Would you like to join this Huzaifchat group?"
                            }
                        )
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !isJoiningInvite,
                            onClick = {
                                mainViewModel.joinGroupByInvite(
                                    invite = inv.invite,
                                    onJoined = { chatId ->
                                        mainViewModel.resetInviteLookup()
                                        openThread = OpenThread(chatId, peerUid = "", isGroup = true)
                                    },
                                    onRequested = { mainViewModel.resetInviteLookup() },
                                )
                            },
                            modifier = Modifier.testTag("invite_dialog_join_button"),
                        ) {
                            Text(if (inv.invite.requireAdminApproval) "Request to join" else "Join group")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { mainViewModel.resetInviteLookup() }) {
                            Text("Close")
                        }
                    },
                )
            }
            is InviteLookupState.NotFound -> {
                AlertDialog(
                    onDismissRequest = { mainViewModel.resetInviteLookup() },
                    title = { Text("Invite unavailable") },
                    text = { Text("This group invite link is invalid or has been reset by an admin.") },
                    confirmButton = {
                        TextButton(onClick = { mainViewModel.resetInviteLookup() }) { Text("OK") }
                    },
                )
            }
            is InviteLookupState.Error -> {
                AlertDialog(
                    onDismissRequest = { mainViewModel.resetInviteLookup() },
                    title = { Text("Could not load group") },
                    text = { Text(inv.message) },
                    confirmButton = {
                        TextButton(onClick = { mainViewModel.resetInviteLookup() }) { Text("OK") }
                    },
                )
            }
            else -> Unit
        }
    }
}

@Composable
private fun TabIcon(
    tab: HomeTab,
    selected: Boolean,
    totalUnread: Int,
    hasContactStatuses: Boolean,
    missedCallsCount: Int,
) {
    when (tab) {
        HomeTab.CHATS -> {
            BadgedBox(
                badge = {
                    if (totalUnread > 0) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Text(if (totalUnread > 99) "99+" else totalUnread.toString())
                        }
                    }
                },
            ) {
                Icon(
                    imageVector = if (selected) Icons.Filled.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                    contentDescription = tab.label,
                )
            }
        }
        HomeTab.STATUS -> {
            BadgedBox(
                badge = {
                    if (hasContactStatuses) {
                        Badge(containerColor = MaterialTheme.colorScheme.primary)
                    }
                },
            ) {
                Icon(
                    imageVector = if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome,
                    contentDescription = tab.label,
                )
            }
        }
        HomeTab.CALLS -> {
            BadgedBox(
                badge = {
                    if (missedCallsCount > 0) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ) {
                            Text(if (missedCallsCount > 99) "99+" else missedCallsCount.toString())
                        }
                    }
                },
            ) {
                Icon(
                    imageVector = if (selected) Icons.Filled.Call else Icons.Outlined.Call,
                    contentDescription = tab.label,
                )
            }
        }
        HomeTab.SETTINGS -> {
            Icon(
                imageVector = if (selected) Icons.Filled.Settings else Icons.Outlined.Settings,
                contentDescription = tab.label,
            )
        }
    }
}

@Composable
private fun TabBody(
    activeTab: HomeTab,
    currentUserId: String,
    activeAccount: AccountSlotInfo,
    accounts: List<AccountSlotInfo>,
    isAddingAccount: Boolean,
    profile: UserProfile?,
    chatsState: UiState<List<Chat>>,
    statusesState: UiState<List<StatusUpdate>>,
    callHistory: List<CallRecord>,
    peerProfiles: Map<String, UserProfile>,
    blockedUids: Set<String>,
    statusPrivacy: StatusPrivacySettings,
    isSavingPrivacy: Boolean,
    starredMessages: List<StarredMessage>,
    chatLists: List<ChatList>,
    clearedAtByChat: Map<String, Long>,
    channelsState: UiState<List<Channel>>,
    followedChannelIds: Set<String>,
    isCreatingChannel: Boolean,
    usernameLookup: UsernameLookupState,
    inviteLookup: InviteLookupState,
    isJoiningInvite: Boolean,
    themeMode: ThemeMode,
    securitySettings: AccountSecuritySettings,
    securityEvents: List<SecurityEvent>,
    isSavingProfile: Boolean,
    isSavingSecurity: Boolean,
    isDeletingAccount: Boolean,
    deleteAccountError: String?,
    isPostingStatus: Boolean,
    isCreatingGroup: Boolean,
    onSelectTheme: (ThemeMode) -> Unit,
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
    onPreviewInvite: (String) -> Unit,
    onResetInviteLookup: () -> Unit,
    onJoinInvite: (GroupInvite, onDone: () -> Unit) -> Unit,
    onPostTextStatus: (text: String, bgColorHex: String, fontStyle: String, onDone: () -> Unit) -> Unit,
    onPostPhotoStatus: (caption: String, imageBase64: String, onDone: () -> Unit) -> Unit,
    onMarkStatusViewed: (StatusUpdate) -> Unit,
    onReplyToStatus: (status: StatusUpdate, replyText: String, onResult: (Boolean) -> Unit) -> Unit,
    onDeleteStatus: (String) -> Unit,
    onSaveStatusPrivacy: (StatusPrivacySettings, onDone: () -> Unit) -> Unit,
    onOpenSettingsTab: () -> Unit,
    onUnstarMessage: (String) -> Unit,
    onCreateChannel: (name: String, description: String, iconKey: String, photoBase64: String?, onCreated: (String) -> Unit) -> Unit,
    onOpenChannel: (String) -> Unit,
    onToggleFollowChannel: (Channel, Boolean) -> Unit,
    onSaveProfile: (
        displayName: String,
        about: String,
        shortNote: String?,
        photoBase64: String?,
        updatePhoto: Boolean,
        onDone: () -> Unit,
    ) -> Unit,
    onSaveTwoStepPin: (newPin: String, hint: String, isChange: Boolean, onDone: () -> Unit) -> Unit,
    onDisableTwoStepPin: (onDone: () -> Unit) -> Unit,
    onToggleSecurityNotifications: (Boolean) -> Unit,
    onClearSecurityEvents: () -> Unit,
    onClearDeleteAccountError: () -> Unit,
    onDeleteAccount: () -> Unit,
    onLoadBlockedProfiles: (Set<String>) -> Unit,
    onUnblockUser: (String) -> Unit,
    onAddAccount: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onLogOutAccount: (AccountSlotInfo) -> Unit,
    onSignOut: () -> Unit,
    chatPrefsByChat: Map<String, ChatPrefState>,
    lockedChatIds: Set<String>,
    keepChatsArchived: Boolean,
    onToggleArchiveChat: (String, Boolean) -> Unit,
    onDeleteChatForMe: (String) -> Unit,
    onOpenLockedChat: (Chat) -> Unit,
    privacySummary: String,
    listsCount: Int,
    broadcastsCount: Int,
    eventsCount: Int,
    appIconDesign: AppIconDesign,
    onOpenPrivacy: () -> Unit,
    onOpenChatsSettings: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenLists: () -> Unit,
    onOpenBroadcasts: () -> Unit,
    onOpenEvents: () -> Unit,
    onStartCall: (peerUid: String, name: String, photoUrl: String?, chatId: String, type: CallType) -> Unit,
    onDeleteCall: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (activeTab) {
        HomeTab.CHATS -> ChatsScreen(
            currentUserId = currentUserId,
            activeAccount = activeAccount,
            accounts = accounts,
            chatsState = chatsState,
            peerProfiles = peerProfiles,
            blockedUids = blockedUids,
            chatLists = chatLists,
            clearedAtByChat = clearedAtByChat,
            usernameLookup = usernameLookup,
            inviteLookup = inviteLookup,
            isJoiningInvite = isJoiningInvite,
            isCreatingGroup = isCreatingGroup,
            onOpenChat = onOpenChat,
            onSearchUsername = onSearchUsername,
            onResetUsernameLookup = onResetUsernameLookup,
            onStartChatWith = onStartChatWith,
            onCreateGroup = onCreateGroup,
            onPreviewInvite = onPreviewInvite,
            onResetInviteLookup = onResetInviteLookup,
            onJoinInvite = onJoinInvite,
            onSwitchAccount = onSwitchAccount,
            chatPrefsByChat = chatPrefsByChat,
            lockedChatIds = lockedChatIds,
            keepChatsArchived = keepChatsArchived,
            onToggleArchiveChat = onToggleArchiveChat,
            onDeleteChatForMe = onDeleteChatForMe,
            onOpenLockedChat = onOpenLockedChat,
            onOpenListsManager = onOpenLists,
            modifier = modifier,
        )
        HomeTab.STATUS -> StatusScreen(
            currentUserId = currentUserId,
            profile = profile,
            statusesState = statusesState,
            peerProfiles = peerProfiles,
            statusPrivacy = statusPrivacy,
            isSavingPrivacy = isSavingPrivacy,
            starredMessages = starredMessages,
            channelsState = channelsState,
            followedChannelIds = followedChannelIds,
            isCreatingChannel = isCreatingChannel,
            isPostingStatus = isPostingStatus,
            onPostTextStatus = onPostTextStatus,
            onPostPhotoStatus = onPostPhotoStatus,
            onMarkStatusViewed = onMarkStatusViewed,
            onReplyToStatus = onReplyToStatus,
            onDeleteStatus = onDeleteStatus,
            onSaveStatusPrivacy = onSaveStatusPrivacy,
            onOpenSettingsTab = onOpenSettingsTab,
            onOpenChat = onOpenChat,
            onUnstarMessage = onUnstarMessage,
            onCreateChannel = onCreateChannel,
            onOpenChannel = onOpenChannel,
            onToggleFollowChannel = onToggleFollowChannel,
            modifier = modifier,
        )
        HomeTab.CALLS -> {
            val allChats = (chatsState as? UiState.Success)?.data.orEmpty()
            val callContacts = remember(allChats, currentUserId, peerProfiles, blockedUids) {
                val chatPeerIds = allChats
                    .filter { !it.isGroup }
                    .map { it.otherMemberUid(currentUserId) }
                    .filter { it.isNotBlank() && it != currentUserId && it !in blockedUids }
                    .toSet()
                peerProfiles.values
                    .filter { it.userId in chatPeerIds }
                    .sortedBy { it.displayName.lowercase() }
            }
            CallsScreen(
                currentUserId = currentUserId,
                callHistory = callHistory,
                contacts = callContacts,
                peerProfiles = peerProfiles,
                onStartCall = onStartCall,
                onDeleteCall = onDeleteCall,
                modifier = modifier,
            )
        }
        HomeTab.SETTINGS -> SettingsScreen(
            currentUserId = currentUserId,
            profile = profile,
            accounts = accounts,
            isAddingAccount = isAddingAccount,
            themeMode = themeMode,
            blockedUids = blockedUids,
            peerProfiles = peerProfiles,
            securitySettings = securitySettings,
            securityEvents = securityEvents,
            isSavingProfile = isSavingProfile,
            isSavingSecurity = isSavingSecurity,
            isDeletingAccount = isDeletingAccount,
            deleteAccountError = deleteAccountError,
            onSelectTheme = onSelectTheme,
            onSaveProfile = onSaveProfile,
            onSaveTwoStepPin = onSaveTwoStepPin,
            onDisableTwoStepPin = onDisableTwoStepPin,
            onToggleSecurityNotifications = onToggleSecurityNotifications,
            onClearSecurityEvents = onClearSecurityEvents,
            onClearDeleteAccountError = onClearDeleteAccountError,
            onDeleteAccount = onDeleteAccount,
            onLoadBlockedProfiles = onLoadBlockedProfiles,
            onUnblockUser = onUnblockUser,
            onAddAccount = onAddAccount,
            onSwitchAccount = onSwitchAccount,
            onLogOutAccount = onLogOutAccount,
            onSignOut = onSignOut,
            privacySummary = privacySummary,
            listsCount = listsCount,
            broadcastsCount = broadcastsCount,
            eventsCount = eventsCount,
            appIconDesign = appIconDesign,
            onOpenPrivacy = onOpenPrivacy,
            onOpenChatsSettings = onOpenChatsSettings,
            onOpenAppearance = onOpenAppearance,
            onOpenLists = onOpenLists,
            onOpenBroadcasts = onOpenBroadcasts,
            onOpenEvents = onOpenEvents,
            modifier = modifier,
        )
    }
}
