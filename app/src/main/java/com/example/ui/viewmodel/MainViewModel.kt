package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AccountPrivacySettings
import com.example.data.AccountSecuritySettings
import com.example.data.BroadcastList
import com.example.data.Channel
import com.example.data.Chat
import com.example.data.ChatBackupMeta
import com.example.data.ChatEvent
import com.example.data.ChatList
import com.example.data.ChatPrefState
import com.example.data.ChatRepository
import com.example.data.DeleteAccountResult
import com.example.data.GroupInvite
import com.example.data.OperationType
import com.example.data.PrivacyLockSettings
import com.example.data.SecurityEvent
import com.example.data.StarredMessage
import com.example.data.StatusPrivacySettings
import com.example.data.StatusUpdate
import com.example.data.UserProfile
import com.example.data.friendlyFirestoreMessage
import com.example.ui.state.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UsernameLookupState {
    data object Idle : UsernameLookupState
    data object Searching : UsernameLookupState
    data class Found(val profile: UserProfile, val username: String) : UsernameLookupState
    data class NotFound(val username: String) : UsernameLookupState
    data class Error(val message: String) : UsernameLookupState
}

sealed interface InviteLookupState {
    data object Idle : InviteLookupState
    data object Searching : InviteLookupState
    data class Found(val invite: GroupInvite) : InviteLookupState
    data object NotFound : InviteLookupState
    data class Error(val message: String) : InviteLookupState
}

class MainViewModel(
    private val repository: ChatRepository,
    val currentUserId: String,
    private val onProfileSynced: (UserProfile) -> Unit = {},
) : ViewModel() {

    private val _currentProfile = MutableStateFlow<UserProfile?>(null)
    val currentProfile: StateFlow<UserProfile?> = _currentProfile.asStateFlow()

    private val _peerProfiles = MutableStateFlow<Map<String, UserProfile>>(emptyMap())
    val peerProfiles: StateFlow<Map<String, UserProfile>> = _peerProfiles.asStateFlow()

    private val _usernameLookup = MutableStateFlow<UsernameLookupState>(UsernameLookupState.Idle)
    val usernameLookup: StateFlow<UsernameLookupState> = _usernameLookup.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isSavingProfile = MutableStateFlow(false)
    val isSavingProfile: StateFlow<Boolean> = _isSavingProfile.asStateFlow()

    private val _isPostingStatus = MutableStateFlow(false)
    val isPostingStatus: StateFlow<Boolean> = _isPostingStatus.asStateFlow()

    private val _isCreatingGroup = MutableStateFlow(false)
    val isCreatingGroup: StateFlow<Boolean> = _isCreatingGroup.asStateFlow()

    private val _inviteLookup = MutableStateFlow<InviteLookupState>(InviteLookupState.Idle)
    val inviteLookup: StateFlow<InviteLookupState> = _inviteLookup.asStateFlow()

    private val _isJoiningInvite = MutableStateFlow(false)
    val isJoiningInvite: StateFlow<Boolean> = _isJoiningInvite.asStateFlow()

    private val _isCreatingChannel = MutableStateFlow(false)
    val isCreatingChannel: StateFlow<Boolean> = _isCreatingChannel.asStateFlow()

    private val _isSavingPrivacy = MutableStateFlow(false)
    val isSavingPrivacy: StateFlow<Boolean> = _isSavingPrivacy.asStateFlow()

    private val _isSavingSecurity = MutableStateFlow(false)
    val isSavingSecurity: StateFlow<Boolean> = _isSavingSecurity.asStateFlow()

    private val _isTwoStepLocked = MutableStateFlow(false)
    val isTwoStepLocked: StateFlow<Boolean> = _isTwoStepLocked.asStateFlow()

    private val _isDeletingAccount = MutableStateFlow(false)
    val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

    private val _deleteAccountError = MutableStateFlow<String?>(null)
    val deleteAccountError: StateFlow<String?> = _deleteAccountError.asStateFlow()

    private val _isToolsBusy = MutableStateFlow(false)
    val isToolsBusy: StateFlow<Boolean> = _isToolsBusy.asStateFlow()

    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    @Volatile private var checkedInitialTwoStep = false
    @Volatile private var checkedInitialAppLock = false

    private val peerJobs = mutableMapOf<String, Job>()
    private val deliveredMarkedIds = mutableSetOf<String>()
    @Volatile private var isProfileSynced = false
    @Volatile private var desiredOnline = true

    val chatsState: StateFlow<UiState<List<Chat>>> = repository.observeChats(currentUserId)
        .map<List<Chat>, UiState<List<Chat>>> { chats ->
            // Track live presence for peers in direct & group chats (capped for listener economy)
            val peerUids = chats
                .flatMap { it.effectiveMemberUids }
                .filter { it.isNotBlank() && it != currentUserId }
                .distinct()
                .take(40)
                .toSet()
            observePeerPresence(peerUids)
            // Silently mark incoming "sent" previews as delivered once per message ID
            chats.forEach { chat ->
                val deliveryKey = "${chat.id}:${chat.lastMessageId}"
                if (chat.lastMessageId.isNotBlank() &&
                    chat.lastMessageSenderId.isNotBlank() &&
                    chat.lastMessageSenderId != currentUserId &&
                    chat.lastMessageStatus == "sent" &&
                    deliveredMarkedIds.add(deliveryKey)
                ) {
                    viewModelScope.launch(Dispatchers.IO) { repository.markChatDelivered(chat) }
                }
            }
            UiState.Success(chats)
        }
        .catch { error ->
            val fe = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fe == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing chats", fe ?: error)
            emit(UiState.Error(friendlyFirestoreMessage(fe ?: error, operation = OperationType.LIST, path = "chats")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    val statusesState: StateFlow<UiState<List<StatusUpdate>>> = repository.observeStatuses(currentUserId)
        .map<List<StatusUpdate>, UiState<List<StatusUpdate>>> { UiState.Success(it) }
        .catch { error ->
            val fe = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fe == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing statuses", fe ?: error)
            emit(UiState.Error(friendlyFirestoreMessage(fe ?: error, operation = OperationType.LIST, path = "statuses")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    val blockedUids: StateFlow<Set<String>> = repository.observeBlockedUids(currentUserId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fe == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing blocked users", fe ?: error)
            emit(emptySet())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptySet(),
        )

    val statusPrivacy: StateFlow<StatusPrivacySettings> = repository.features
        .observeStatusPrivacy(currentUserId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(StatusPrivacySettings())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = StatusPrivacySettings(),
        )

    val starredMessages: StateFlow<List<StarredMessage>> = repository.features
        .observeStarredMessages(currentUserId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList(),
        )

    val chatLists: StateFlow<List<ChatList>> = repository.features
        .observeChatLists(currentUserId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList(),
        )

    val clearedAtByChat: StateFlow<Map<String, Long>> = repository.features
        .observeAllChatClearedAt(currentUserId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(emptyMap())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyMap(),
        )

    val channelsState: StateFlow<UiState<List<Channel>>> = repository.features
        .observeAllChannels()
        .map<List<Channel>, UiState<List<Channel>>> { UiState.Success(it) }
        .catch { error ->
            val fe = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fe == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing channels", fe ?: error)
            emit(UiState.Error(friendlyFirestoreMessage(fe ?: error, operation = OperationType.LIST, path = "channels")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    val followedChannelIds: StateFlow<Set<String>> = repository.features
        .observeFollowedChannelIds(currentUserId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(emptySet())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptySet(),
        )

    val securitySettings: StateFlow<AccountSecuritySettings> = repository.security
        .observeSecuritySettings(currentUserId)
        .map { settings ->
            if (!checkedInitialTwoStep) {
                checkedInitialTwoStep = true
                if (settings.twoStepEnabled && settings.pinHash.isNotBlank()) {
                    _isTwoStepLocked.value = true
                }
            }
            settings
        }
        .catch { emit(AccountSecuritySettings()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = AccountSecuritySettings(),
        )

    val securityEvents: StateFlow<List<SecurityEvent>> = repository.security
        .observeSecurityEvents(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList(),
        )

    val privacySettings: StateFlow<AccountPrivacySettings> = repository.privacy
        .observePrivacySettings(currentUserId)
        .catch { emit(AccountPrivacySettings()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = AccountPrivacySettings(),
        )

    val privacyLocks: StateFlow<PrivacyLockSettings> = repository.privacy
        .observePrivacyLocks(currentUserId)
        .map { locks ->
            if (!checkedInitialAppLock) {
                checkedInitialAppLock = true
                if (locks.appLockEnabled && locks.hasPin) {
                    _isAppLocked.value = true
                }
            }
            locks
        }
        .catch { emit(PrivacyLockSettings()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = PrivacyLockSettings(),
        )

    val chatPrefsByChat: StateFlow<Map<String, ChatPrefState>> = repository.tools
        .observeAllChatPrefs(currentUserId)
        .catch { emit(emptyMap()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyMap(),
        )

    val latestBackup: StateFlow<ChatBackupMeta?> = repository.tools
        .observeLatestBackup(currentUserId)
        .catch { emit(null) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null,
        )

    val broadcastLists: StateFlow<List<BroadcastList>> = repository.tools
        .observeBroadcastLists(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList(),
        )

    val events: StateFlow<List<ChatEvent>> = repository.tools
        .observeEvents(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList(),
        )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.syncCurrentUserProfile()
                .onSuccess { profile ->
                    _currentProfile.value = profile
                    onProfileSynced(profile)
                    isProfileSynced = true
                    if (!desiredOnline) {
                        repository.updatePresence(false)
                    }
                }
                .onFailure { _actionMessage.value = friendlyFirestoreMessage(it) }
            // Keep own profile reactive
            repository.observeUserProfile(currentUserId)
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing own profile", fe ?: error)
                }
                .collect { profile ->
                    if (profile != null) {
                        _currentProfile.value = profile
                        onProfileSynced(profile)
                    }
                }
        }
    }

    private fun observePeerPresence(peerUids: Set<String>) {
        // Cancel listeners for peers no longer present
        val removed = peerJobs.keys - peerUids
        removed.forEach { uid ->
            peerJobs.remove(uid)?.cancel()
        }
        peerUids.forEach { uid ->
            if (!peerJobs.containsKey(uid)) {
                peerJobs[uid] = viewModelScope.launch {
                    repository.observeUserProfile(uid)
                        .catch { error ->
                            val fe = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (fe == null && error is CancellationException) throw error
                            Log.w(TAG, "Error observing peer $uid", fe ?: error)
                        }
                        .collect { profile ->
                            if (profile != null) {
                                _peerProfiles.value = _peerProfiles.value + (uid to profile)
                            }
                        }
                }
            }
        }
    }

    fun loadBlockedPeerProfiles(uids: Set<String>) {
        val missing = uids - _peerProfiles.value.keys
        missing.forEach { uid ->
            viewModelScope.launch {
                val profile = repository.getUserProfileOnce(uid)
                if (profile != null) {
                    _peerProfiles.value = _peerProfiles.value + (uid to profile)
                }
            }
        }
    }

    fun setOnline(online: Boolean) {
        desiredOnline = online
        if (!isProfileSynced) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.updatePresence(online)
        }
    }

    suspend fun prepareSignOut() {
        desiredOnline = false
        peerJobs.values.forEach { it.cancel() }
        peerJobs.clear()
        if (isProfileSynced) {
            repository.updatePresence(false)
        }
    }

    fun searchByExactUsername(rawUsername: String) {
        val trimmed = rawUsername.trim()
        if (trimmed.isEmpty()) {
            _usernameLookup.value = UsernameLookupState.Error("Enter a username like huz_4829173.")
            return
        }
        _usernameLookup.value = UsernameLookupState.Searching
        viewModelScope.launch {
            repository.findUserByExactUsername(trimmed)
                .onSuccess { profile ->
                    if (profile != null) {
                        _usernameLookup.value = UsernameLookupState.Found(profile, trimmed)
                    } else {
                        _usernameLookup.value = UsernameLookupState.NotFound(trimmed)
                    }
                }
                .onFailure { error ->
                    val message = if (error is IllegalArgumentException) {
                        error.message ?: "Enter an exact username like huz_4829173."
                    } else {
                        friendlyFirestoreMessage(error)
                    }
                    _usernameLookup.value = UsernameLookupState.Error(message)
                }
        }
    }

    fun resetUsernameLookup() {
        _usernameLookup.value = UsernameLookupState.Idle
    }

    fun startChatWith(peer: UserProfile, onReady: (chatId: String, peerUid: String) -> Unit) {
        val me = _currentProfile.value ?: UserProfile(
            userId = currentUserId,
            displayName = "Huzaifchat User",
        )
        viewModelScope.launch {
            repository.getOrCreateChat(me, peer)
                .onSuccess { chatId ->
                    resetUsernameLookup()
                    val peerUid = peer.userId.ifBlank { peer.id }
                    _peerProfiles.value = _peerProfiles.value + (peerUid to peer)
                    onReady(chatId, peerUid)
                }
                .onFailure { error ->
                    _actionMessage.value = friendlyFirestoreMessage(error)
                }
        }
    }

    fun createGroupChat(
        groupName: String,
        groupIconKey: String,
        members: List<UserProfile>,
        groupDescription: String = "",
        groupPhotoBase64: String? = null,
        onReady: (chatId: String) -> Unit,
    ) {
        if (_isCreatingGroup.value) return
        val me = _currentProfile.value ?: UserProfile(
            userId = currentUserId,
            displayName = "Huzaifchat User",
        )
        _isCreatingGroup.value = true
        viewModelScope.launch {
            repository.createGroupChat(
                myProfile = me,
                groupName = groupName,
                groupIconKey = groupIconKey,
                initialMembers = members,
                groupDescription = groupDescription,
                groupPhotoBase64 = groupPhotoBase64,
            )
                .onSuccess { chatId ->
                    resetUsernameLookup()
                    members.forEach { member ->
                        val uid = member.userId.ifBlank { member.id }
                        if (uid.isNotBlank()) {
                            _peerProfiles.value = _peerProfiles.value + (uid to member)
                        }
                    }
                    onReady(chatId)
                }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not create group."
                    } else {
                        friendlyFirestoreMessage(error)
                    }
                }
            _isCreatingGroup.value = false
        }
    }

    private fun currentContactUids(): Set<String> {
        val chats = (chatsState.value as? UiState.Success)?.data.orEmpty()
        return chats
            .flatMap { it.effectiveMemberUids }
            .filter { it.isNotBlank() && it != currentUserId }
            .toSet()
    }

    fun previewInviteLink(rawLinkOrCode: String) {
        _inviteLookup.value = InviteLookupState.Searching
        viewModelScope.launch {
            repository.groups.previewInviteLink(rawLinkOrCode)
                .onSuccess { invite ->
                    _inviteLookup.value = if (invite != null) {
                        InviteLookupState.Found(invite)
                    } else {
                        InviteLookupState.NotFound
                    }
                }
                .onFailure { error ->
                    val msg = if (error is IllegalArgumentException) {
                        error.message ?: "Invalid invite link."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.GET, path = "group_invites")
                    }
                    _inviteLookup.value = InviteLookupState.Error(msg)
                }
        }
    }

    fun resetInviteLookup() {
        _inviteLookup.value = InviteLookupState.Idle
    }

    fun joinGroupByInvite(invite: GroupInvite, onJoined: (chatId: String) -> Unit, onRequested: () -> Unit) {
        if (_isJoiningInvite.value) return
        val me = _currentProfile.value ?: UserProfile(
            userId = currentUserId,
            displayName = "Huzaifchat User",
        )
        _isJoiningInvite.value = true
        viewModelScope.launch {
            repository.groups.joinByInvite(invite, me)
                .onSuccess { joinedChatId ->
                    resetInviteLookup()
                    if (joinedChatId != null) {
                        _actionMessage.value = "Joined ${invite.groupName}"
                        onJoined(joinedChatId)
                    } else {
                        _actionMessage.value = "Join request sent for admin approval"
                        onRequested()
                    }
                }
                .onFailure { error ->
                    _actionMessage.value = friendlyFirestoreMessage(
                        error,
                        operation = OperationType.UPDATE,
                        path = "chats/${invite.chatId}",
                    )
                }
            _isJoiningInvite.value = false
        }
    }

    fun postTextStatus(
        text: String,
        bgColorHex: String,
        fontStyle: String,
        onDone: () -> Unit,
    ) {
        if (_isPostingStatus.value) return
        val me = _currentProfile.value ?: UserProfile(
            userId = currentUserId,
            displayName = "Huzaifchat User",
        )
        _isPostingStatus.value = true
        viewModelScope.launch {
            repository.postTextStatus(
                myProfile = me,
                text = text,
                bgColorHex = bgColorHex,
                fontStyle = fontStyle,
                contactUids = currentContactUids(),
                privacySettings = statusPrivacy.value,
            )
                .onSuccess {
                    _actionMessage.value = "Status posted for 24 hours"
                    onDone()
                }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not post status."
                    } else {
                        friendlyFirestoreMessage(error)
                    }
                }
            _isPostingStatus.value = false
        }
    }

    fun postPhotoStatus(caption: String, imageBase64: String, onDone: () -> Unit) {
        if (_isPostingStatus.value) return
        val me = _currentProfile.value ?: UserProfile(
            userId = currentUserId,
            displayName = "Huzaifchat User",
        )
        _isPostingStatus.value = true
        viewModelScope.launch {
            repository.postPhotoStatus(
                myProfile = me,
                caption = caption,
                imageBase64 = imageBase64,
                contactUids = currentContactUids(),
                privacySettings = statusPrivacy.value,
            )
                .onSuccess {
                    _actionMessage.value = "Photo status posted for 24 hours"
                    onDone()
                }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not post photo status."
                    } else {
                        friendlyFirestoreMessage(error)
                    }
                }
            _isPostingStatus.value = false
        }
    }

    fun recordStatusView(status: StatusUpdate) {
        if (status.authorId == currentUserId || status.hasViewed(currentUserId)) return
        val me = _currentProfile.value ?: UserProfile(
            userId = currentUserId,
            displayName = "Huzaifchat User",
        )
        viewModelScope.launch(Dispatchers.IO) {
            repository.recordStatusView(status, me)
        }
    }

    fun replyToStatus(
        status: StatusUpdate,
        replyText: String,
        onSent: (chatId: String, peerUid: String) -> Unit = { _, _ -> },
        onFailed: () -> Unit = {},
    ) {
        val me = _currentProfile.value ?: UserProfile(
            userId = currentUserId,
            displayName = "Huzaifchat User",
        )
        viewModelScope.launch {
            repository.replyToStatus(me, status, replyText)
                .onSuccess { chatId ->
                    _actionMessage.value = "Reply sent to ${status.authorName.ifBlank { "contact" }}"
                    onSent(chatId, status.authorId)
                }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not send reply."
                    } else {
                        friendlyFirestoreMessage(error, isDirectSend = true)
                    }
                    onFailed()
                }
        }
    }

    fun deleteStatus(statusId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteStatus(statusId)
                .onSuccess {
                    _actionMessage.value = "Status deleted"
                    onDone()
                }
                .onFailure { error ->
                    _actionMessage.value = friendlyFirestoreMessage(error)
                }
        }
    }

    fun toggleMuteChat(chatId: String, muted: Boolean) {
        viewModelScope.launch {
            repository.setChatMuted(chatId, muted)
                .onSuccess {
                    _actionMessage.value = if (muted) "Chat muted" else "Chat unmuted"
                }
                .onFailure { error ->
                    _actionMessage.value = friendlyFirestoreMessage(error)
                }
        }
    }

    fun updateProfile(
        displayName: String,
        about: String,
        shortNote: String? = null,
        photoBase64: String? = null,
        updatePhoto: Boolean = false,
        onDone: () -> Unit,
    ) {
        _isSavingProfile.value = true
        viewModelScope.launch {
            repository.updateProfile(
                displayName = displayName,
                about = about,
                shortNote = shortNote,
                photoBase64 = photoBase64,
                updatePhoto = updatePhoto,
            )
                .onSuccess {
                    if (updatePhoto) {
                        val updatedProfile = (_currentProfile.value ?: UserProfile(userId = currentUserId))
                            .copy(
                                displayName = displayName.trim().ifBlank { _currentProfile.value?.displayName ?: "Huzaifchat User" },
                                about = about.trim().take(180),
                                shortNote = shortNote?.trim()?.take(60) ?: _currentProfile.value?.shortNote.orEmpty(),
                                photoBase64 = photoBase64?.takeIf { it.isNotBlank() },
                            )
                        try {
                            repository.privacy.syncProfileFieldPrivacy(currentUserId, updatedProfile, privacySettings.value)
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to sync profile_fields after photo update", e)
                        }
                    }
                    if (securitySettings.value.securityNotificationsEnabled) {
                        repository.security.logEvent("profile_updated", "Profile details updated")
                    }
                    _actionMessage.value = "Profile updated"
                    onDone()
                }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not update profile."
                    } else {
                        friendlyFirestoreMessage(error)
                    }
                }
            _isSavingProfile.value = false
        }
    }

    fun unlockWithPin(pin: String): Boolean {
        val ok = securitySettings.value.verifyPin(pin)
        if (ok) _isTwoStepLocked.value = false
        return ok
    }

    fun saveTwoStepPin(newPin: String, hint: String, isChange: Boolean, onDone: () -> Unit = {}) {
        if (_isSavingSecurity.value) return
        _isSavingSecurity.value = true
        viewModelScope.launch {
            repository.security.saveTwoStepPin(
                pin = newPin,
                hint = hint,
                currentSettings = securitySettings.value,
                isChange = isChange,
            )
                .onSuccess {
                    _isTwoStepLocked.value = false
                    _actionMessage.value = if (isChange) "Two-step PIN updated" else "Two-step PIN enabled"
                    onDone()
                }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not save PIN."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.WRITE, path = "users/$currentUserId/security/account")
                    }
                }
            _isSavingSecurity.value = false
        }
    }

    fun disableTwoStepPin(onDone: () -> Unit = {}) {
        if (_isSavingSecurity.value) return
        _isSavingSecurity.value = true
        viewModelScope.launch {
            repository.security.disableTwoStepPin(securitySettings.value)
                .onSuccess {
                    _isTwoStepLocked.value = false
                    _actionMessage.value = "Two-step PIN turned off"
                    onDone()
                }
                .onFailure { error ->
                    _actionMessage.value = friendlyFirestoreMessage(error, operation = OperationType.WRITE, path = "users/$currentUserId/security/account")
                }
            _isSavingSecurity.value = false
        }
    }

    fun setSecurityNotifications(enabled: Boolean) {
        viewModelScope.launch {
            repository.security.setSecurityNotifications(enabled, securitySettings.value)
                .onSuccess {
                    _actionMessage.value = if (enabled) "Security notifications on" else "Security notifications off"
                }
                .onFailure { error ->
                    _actionMessage.value = friendlyFirestoreMessage(error, operation = OperationType.WRITE, path = "users/$currentUserId/security/account")
                }
        }
    }

    fun clearSecurityEvents() {
        viewModelScope.launch {
            repository.security.clearSecurityEvents()
                .onSuccess { _actionMessage.value = "Security log cleared" }
                .onFailure { _actionMessage.value = friendlyFirestoreMessage(it) }
        }
    }

    fun clearDeleteAccountError() {
        _deleteAccountError.value = null
    }

    fun deleteMyAccount(onDeleted: (needsReauthNotice: Boolean) -> Unit) {
        if (_isDeletingAccount.value) return
        _isDeletingAccount.value = true
        _deleteAccountError.value = null
        viewModelScope.launch {
            when (val res = repository.security.deleteAccount()) {
                DeleteAccountResult.Deleted -> {
                    _actionMessage.value = "Account deleted"
                    onDeleted(false)
                }
                DeleteAccountResult.ProfileDeletedNeedsReauth -> {
                    _actionMessage.value = "Profile removed. Sign in again to finish deleting your Google Auth record."
                    onDeleted(true)
                }
                is DeleteAccountResult.Failed -> {
                    _deleteAccountError.value = res.message
                }
            }
            _isDeletingAccount.value = false
        }
    }

    fun unblockUser(targetUid: String) {
        viewModelScope.launch {
            repository.unblockUser(targetUid)
                .onSuccess { _actionMessage.value = "User unblocked" }
                .onFailure { _actionMessage.value = friendlyFirestoreMessage(it) }
        }
    }

    fun saveStatusPrivacy(settings: StatusPrivacySettings, onDone: () -> Unit = {}) {
        if (_isSavingPrivacy.value) return
        _isSavingPrivacy.value = true
        viewModelScope.launch {
            repository.features.saveStatusPrivacy(settings)
                .onSuccess {
                    _actionMessage.value = "Status privacy updated"
                    onDone()
                }
                .onFailure { error ->
                    _actionMessage.value = friendlyFirestoreMessage(error, operation = OperationType.WRITE, path = "users/$currentUserId/privacy/status")
                }
            _isSavingPrivacy.value = false
        }
    }

    fun unstarMessage(starId: String) {
        viewModelScope.launch {
            repository.features.unstarMessage(starId)
                .onSuccess { _actionMessage.value = "Removed from starred messages" }
                .onFailure { _actionMessage.value = friendlyFirestoreMessage(it) }
        }
    }

    fun createChannel(
        name: String,
        description: String,
        iconKey: String,
        photoBase64: String?,
        onCreated: (channelId: String) -> Unit,
    ) {
        if (_isCreatingChannel.value) return
        _isCreatingChannel.value = true
        viewModelScope.launch {
            repository.features.createChannel(name, description, iconKey, photoBase64)
                .onSuccess { channelId ->
                    _actionMessage.value = "Channel created"
                    onCreated(channelId)
                }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not create channel."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.CREATE, path = "channels")
                    }
                }
            _isCreatingChannel.value = false
        }
    }

    fun toggleFollowChannel(channel: Channel, follow: Boolean) {
        viewModelScope.launch {
            val result = if (follow) {
                repository.features.followChannel(channel)
            } else {
                repository.features.unfollowChannel(channel.effectiveId)
            }
            result
                .onSuccess {
                    _actionMessage.value = if (follow) "Following ${channel.name}" else "Unfollowed ${channel.name}"
                }
                .onFailure { error ->
                    _actionMessage.value = friendlyFirestoreMessage(error, operation = OperationType.UPDATE, path = "channels/${channel.effectiveId}")
                }
        }
    }

    fun reportChannel(channel: Channel, reason: String, details: String) {
        viewModelScope.launch {
            repository.features.reportChannel(channel.effectiveId, channel.name, reason, details)
                .onSuccess { _actionMessage.value = "Report submitted for review" }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not submit report."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.CREATE, path = "reports")
                    }
                }
        }
    }

    // --- Section 2: Privacy Settings & App/Chat Lock ---

    fun savePrivacySettings(settings: AccountPrivacySettings) {
        if (_isSavingPrivacy.value) return
        _isSavingPrivacy.value = true
        viewModelScope.launch {
            repository.privacy.savePrivacySettings(settings, _currentProfile.value)
                .onSuccess { _actionMessage.value = "Privacy settings updated" }
                .onFailure { error ->
                    _actionMessage.value = friendlyFirestoreMessage(
                        error,
                        operation = OperationType.WRITE,
                        path = "users/$currentUserId/privacy/settings",
                    )
                }
            _isSavingPrivacy.value = false
        }
    }

    fun unlockAppLock(pin: String): Boolean {
        val ok = privacyLocks.value.verifyPin(pin)
        if (ok) _isAppLocked.value = false
        return ok
    }

    fun saveLockPin(pin: String, hint: String, enableAppLock: Boolean, onDone: () -> Unit = {}) {
        if (_isSavingPrivacy.value) return
        _isSavingPrivacy.value = true
        viewModelScope.launch {
            repository.privacy.saveLockPin(pin, hint, enableAppLock, privacyLocks.value)
                .onSuccess {
                    _isAppLocked.value = false
                    _actionMessage.value = if (enableAppLock) "App lock PIN saved and enabled" else "Lock PIN updated"
                    onDone()
                }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not save PIN."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.WRITE, path = "users/$currentUserId/privacy/locks")
                    }
                }
            _isSavingPrivacy.value = false
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.privacy.setAppLockEnabled(enabled, privacyLocks.value)
                .onSuccess {
                    if (!enabled) _isAppLocked.value = false
                    _actionMessage.value = if (enabled) "App lock enabled" else "App lock turned off"
                }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Set a 6-digit PIN first."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.WRITE, path = "users/$currentUserId/privacy/locks")
                    }
                }
        }
    }

    fun toggleChatLocked(chatId: String, locked: Boolean) {
        viewModelScope.launch {
            repository.privacy.toggleChatLocked(chatId, locked, privacyLocks.value)
                .onSuccess {
                    _actionMessage.value = if (locked) "Chat locked" else "Chat unlocked"
                }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Set a lock PIN first."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.WRITE, path = "users/$currentUserId/privacy/locks")
                    }
                }
        }
    }

    // --- Section 3: Archive, Clear/Delete History, Backup, Restore, Transfer ---

    fun setChatArchived(chatId: String, archived: Boolean) {
        viewModelScope.launch {
            repository.tools.setChatArchived(chatId, archived)
                .onSuccess {
                    _actionMessage.value = if (archived) "Chat archived" else "Chat unarchived"
                }
                .onFailure { error ->
                    _actionMessage.value = friendlyFirestoreMessage(error)
                }
        }
    }

    fun deleteChatForMe(chatId: String) {
        viewModelScope.launch {
            repository.tools.deleteChatForMe(chatId)
                .onSuccess { _actionMessage.value = "Chat deleted for you" }
                .onFailure { error ->
                    _actionMessage.value = friendlyFirestoreMessage(error)
                }
        }
    }

    fun clearAllChatsForMe() {
        val chatIds = (chatsState.value as? UiState.Success)?.data?.map { it.id }.orEmpty()
        if (chatIds.isEmpty()) {
            _actionMessage.value = "No chats to clear"
            return
        }
        if (_isToolsBusy.value) return
        _isToolsBusy.value = true
        viewModelScope.launch {
            repository.tools.clearAllChatsForMe(chatIds)
                .onSuccess { _actionMessage.value = "Cleared ${chatIds.size} chat${if (chatIds.size == 1) "" else "s"} for you" }
                .onFailure { error -> _actionMessage.value = friendlyFirestoreMessage(error) }
            _isToolsBusy.value = false
        }
    }

    fun deleteAllChatsForMe() {
        val chatIds = (chatsState.value as? UiState.Success)?.data?.map { it.id }.orEmpty()
        if (chatIds.isEmpty()) {
            _actionMessage.value = "No chats to delete"
            return
        }
        if (_isToolsBusy.value) return
        _isToolsBusy.value = true
        viewModelScope.launch {
            repository.tools.deleteAllChatsForMe(chatIds)
                .onSuccess { _actionMessage.value = "Deleted ${chatIds.size} chat${if (chatIds.size == 1) "" else "s"} for you" }
                .onFailure { error -> _actionMessage.value = friendlyFirestoreMessage(error) }
            _isToolsBusy.value = false
        }
    }

    fun buildTransferBundle(): String {
        val chats = (chatsState.value as? UiState.Success)?.data.orEmpty()
        val archivedIds = chatPrefsByChat.value.filterValues { it.archived }.keys
        return repository.tools.buildBackupJson(chats, chatLists.value, archivedIds, privacySettings.value)
    }

    fun createBackup() {
        if (_isToolsBusy.value) return
        _isToolsBusy.value = true
        val chats = (chatsState.value as? UiState.Success)?.data.orEmpty()
        val archivedIds = chatPrefsByChat.value.filterValues { it.archived }.keys
        viewModelScope.launch {
            repository.tools.createBackup(chats, chatLists.value, archivedIds, privacySettings.value)
                .onSuccess { _actionMessage.value = "Cloud backup saved" }
                .onFailure { error ->
                    _actionMessage.value = friendlyFirestoreMessage(
                        error,
                        operation = OperationType.WRITE,
                        path = "users/$currentUserId/backups/latest",
                    )
                }
            _isToolsBusy.value = false
        }
    }

    fun restoreBackup(backup: ChatBackupMeta) {
        if (_isToolsBusy.value) return
        _isToolsBusy.value = true
        viewModelScope.launch {
            repository.tools.restoreBackup(backup)
                .onSuccess { count ->
                    _actionMessage.value = "Restored $count list/archive item${if (count == 1) "" else "s"}"
                }
                .onFailure { error ->
                    _actionMessage.value = friendlyFirestoreMessage(error)
                }
            _isToolsBusy.value = false
        }
    }

    // --- Section 4: Lists (Preset + Custom), Broadcast Lists, Events with RSVP ---

    fun ensureFavoritesList() {
        viewModelScope.launch {
            repository.tools.ensurePresetChatList("favorites", "Favorites", "favorite")
                .onSuccess { _actionMessage.value = "Favorites list ready" }
                .onFailure { error -> _actionMessage.value = friendlyFirestoreMessage(error) }
        }
    }

    fun createChatList(name: String, chatIds: List<String>) {
        viewModelScope.launch {
            val cleanIds = chatIds.distinct()
            repository.features.createChatList(name, cleanIds.firstOrNull())
                .onSuccess { listId ->
                    val tempList = ChatList(id = listId, name = name, chatIds = listOfNotNull(cleanIds.firstOrNull()))
                    cleanIds.drop(1).forEach { id ->
                        repository.features.toggleChatInList(tempList, id, true)
                    }
                    _actionMessage.value = "List \"$name\" created"
                }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not create list."
                    } else {
                        friendlyFirestoreMessage(error)
                    }
                }
        }
    }

    fun toggleChatInList(list: ChatList, chatId: String, include: Boolean) {
        viewModelScope.launch {
            repository.features.toggleChatInList(list, chatId, include)
                .onFailure { error -> _actionMessage.value = friendlyFirestoreMessage(error) }
        }
    }

    fun renameChatList(listId: String, newName: String) {
        viewModelScope.launch {
            repository.tools.renameChatList(listId, newName)
                .onSuccess { _actionMessage.value = "List renamed" }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not rename list."
                    } else {
                        friendlyFirestoreMessage(error)
                    }
                }
        }
    }

    fun deleteChatList(listId: String) {
        viewModelScope.launch {
            repository.features.deleteChatList(listId)
                .onSuccess { _actionMessage.value = "List deleted" }
                .onFailure { error -> _actionMessage.value = friendlyFirestoreMessage(error) }
        }
    }

    fun saveBroadcastList(
        existing: BroadcastList?,
        name: String,
        recipientUids: List<String>,
        onDone: () -> Unit,
    ) {
        if (_isToolsBusy.value) return
        _isToolsBusy.value = true
        viewModelScope.launch {
            repository.tools.saveBroadcastList(existing, name, recipientUids)
                .onSuccess {
                    _actionMessage.value = if (existing == null) "Broadcast list created" else "Broadcast list updated"
                    onDone()
                }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not save broadcast list."
                    } else {
                        friendlyFirestoreMessage(error)
                    }
                }
            _isToolsBusy.value = false
        }
    }

    fun deleteBroadcastList(broadcastId: String) {
        viewModelScope.launch {
            repository.tools.deleteBroadcastList(broadcastId)
                .onSuccess { _actionMessage.value = "Broadcast list deleted" }
                .onFailure { error -> _actionMessage.value = friendlyFirestoreMessage(error) }
        }
    }

    fun sendBroadcast(list: BroadcastList, messageText: String, onDone: () -> Unit) {
        if (_isToolsBusy.value) return
        val me = _currentProfile.value ?: UserProfile(userId = currentUserId, displayName = "Huzaifchat User")
        _isToolsBusy.value = true
        viewModelScope.launch {
            repository.tools.sendBroadcast(list, messageText, me, _peerProfiles.value)
                .onSuccess { sent ->
                    _actionMessage.value = "Sent to $sent recipient${if (sent == 1) "" else "s"} privately"
                    onDone()
                }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not send broadcast."
                    } else {
                        friendlyFirestoreMessage(error)
                    }
                }
            _isToolsBusy.value = false
        }
    }

    fun createEvent(
        title: String,
        description: String,
        location: String,
        eventTimeMillis: Long,
        invitedUids: List<String>,
        onDone: () -> Unit,
    ) {
        viewModelScope.launch {
            repository.tools.createEvent(title, description, location, eventTimeMillis, invitedUids)
                .onSuccess {
                    _actionMessage.value = "Event created"
                    onDone()
                }
                .onFailure { error ->
                    _actionMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not create event."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.CREATE, path = "events")
                    }
                }
        }
    }

    fun setEventRsvp(eventId: String, status: String) {
        viewModelScope.launch {
            repository.tools.setEventRsvp(eventId, status)
                .onSuccess {
                    val label = when (status) {
                        "going" -> "Going"
                        "maybe" -> "Maybe"
                        else -> "Can't go"
                    }
                    _actionMessage.value = "RSVP updated: $label"
                }
                .onFailure { error ->
                    _actionMessage.value = friendlyFirestoreMessage(error, operation = OperationType.UPDATE, path = "events/$eventId")
                }
        }
    }

    fun deleteEvent(eventId: String) {
        viewModelScope.launch {
            repository.tools.deleteEvent(eventId)
                .onSuccess { _actionMessage.value = "Event deleted" }
                .onFailure { error ->
                    _actionMessage.value = friendlyFirestoreMessage(error, operation = OperationType.DELETE, path = "events/$eventId")
                }
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    override fun onCleared() {
        super.onCleared()
        peerJobs.values.forEach { it.cancel() }
        peerJobs.clear()
    }

    private companion object {
        const val TAG = "MainVM"
    }
}
