package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.Chat
import com.example.data.ChatList
import com.example.data.ChatMessage
import com.example.data.ChatRepository
import com.example.data.DisappearingOption
import com.example.data.JoinRequest
import com.example.data.MemberSnippet
import com.example.data.MessageStatus
import com.example.data.OperationType
import com.example.data.UserProfile
import com.example.data.friendlyFirestoreMessage
import com.example.data.sortedMemberUids
import com.example.ui.state.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import android.content.Context
import android.net.Uri
import com.example.data.CapturedLocation
import com.example.data.DocumentHelper
import com.example.data.ImageEncoder
import com.example.data.StickerItem
import com.example.data.VideoHelper
import com.example.data.VideoInspection
import java.util.UUID
import kotlinx.coroutines.launch

data class PendingUpload(
    val id: String,
    val label: String,
    val kind: String,
    val progress: Float = 0.05f,
    val error: String? = null,
    val isFailed: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatThreadViewModel(
    private val repository: ChatRepository,
    val currentUserId: String,
    val chatId: String,
    val peerUid: String,
    val isGroup: Boolean = false,
) : ViewModel() {

    private val _replyTarget = MutableStateFlow<ChatMessage?>(null)
    val replyTarget: StateFlow<ChatMessage?> = _replyTarget.asStateFlow()

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _infoMessage = MutableStateFlow<String?>(null)
    val infoMessage: StateFlow<String?> = _infoMessage.asStateFlow()

    private val _myProfile = MutableStateFlow(UserProfile(userId = currentUserId, displayName = "You"))

    private val _groupMemberProfiles = MutableStateFlow<Map<String, UserProfile>>(emptyMap())
    val groupMemberProfiles: StateFlow<Map<String, UserProfile>> = _groupMemberProfiles.asStateFlow()

    private val _memberLookup = MutableStateFlow<UsernameLookupState>(UsernameLookupState.Idle)
    val memberLookup: StateFlow<UsernameLookupState> = _memberLookup.asStateFlow()

    private val _messageSearchQuery = MutableStateFlow("")
    val messageSearchQuery: StateFlow<String> = _messageSearchQuery.asStateFlow()

    private val _isSearchOpen = MutableStateFlow(false)
    val isSearchOpen: StateFlow<Boolean> = _isSearchOpen.asStateFlow()

    private val _messagesRetryTick = MutableStateFlow(0)

    private val _activeUploads = MutableStateFlow<List<PendingUpload>>(emptyList())
    val activeUploads: StateFlow<List<PendingUpload>> = _activeUploads.asStateFlow()

    private val uploadJobs = mutableMapOf<String, Job>()
    private val retryActions = mutableMapOf<String, () -> Unit>()

    private val memberJobs = mutableMapOf<String, Job>()
    private var typingStopJob: Job? = null
    private var currentlyTyping = false
    private var lastReadSignature: String = ""

    val chat: StateFlow<Chat?> = repository.observeChat(chatId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fe == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing chat $chatId", fe ?: error)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val peerProfile: StateFlow<UserProfile?> = (
        if (isGroup || peerUid.isBlank()) {
            flowOf(null)
        } else {
            repository.observeUserProfile(peerUid)
        }
    ).catch { error ->
        val fe = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fe == null && error is CancellationException) throw error
        Log.w(TAG, "Error observing peer $peerUid", fe ?: error)
        emit(null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val isPeerBlockedByMe: StateFlow<Boolean> = (
        if (isGroup || peerUid.isBlank()) {
            flowOf(false)
        } else {
            repository.observeBlockedUids(currentUserId)
                .map { blocked -> peerUid in blocked }
        }
    ).catch { error ->
        val fe = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fe == null && error is CancellationException) throw error
        emit(false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val joinRequests: StateFlow<List<JoinRequest>> = chat
        .flatMapLatest { chatDoc ->
            if (chatDoc != null && chatDoc.isGroup && chatDoc.isAdmin(currentUserId)) {
                repository.groups.observeJoinRequests(chatId)
                    .catch { emit(emptyList()) }
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val clearedAtMillis: StateFlow<Long> = repository.features.observeChatClearedAt(currentUserId, chatId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0L)

    val starredMessageIds: StateFlow<Set<String>> = repository.features.observeStarredMessages(currentUserId)
        .map { list -> list.filter { it.chatId == chatId }.map { it.messageId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val chatLists: StateFlow<List<ChatList>> = repository.features.observeChatLists(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val messagesState: StateFlow<UiState<List<ChatMessage>>> = _messagesRetryTick
        .flatMapLatest {
            repository.observeMessages(chatId)
                .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing messages for $chatId", fe ?: error)
                    emit(
                        UiState.Error(
                            friendlyFirestoreMessage(
                                error = fe ?: error,
                                operation = OperationType.LIST,
                                path = "chats/$chatId/messages",
                            )
                        )
                    )
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    init {
        // Non-blocking legacy chat migration (members -> memberUids, ownerId backfill).
        viewModelScope.launch(Dispatchers.IO) {
            repository.ensureChatMigrated(chatId)
        }

        viewModelScope.launch {
            repository.observeUserProfile(currentUserId)
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                }
                .collect { profile ->
                    if (profile != null) {
                        _myProfile.value = profile
                        _groupMemberProfiles.value = _groupMemberProfiles.value + (currentUserId to profile)
                    }
                }
        }

        if (isGroup) {
            viewModelScope.launch {
                chat.collect { chatDoc ->
                    val memberUids = chatDoc?.effectiveMemberUids.orEmpty()
                        .filter { it.isNotBlank() && it != currentUserId }
                        .toSet()
                    observeGroupMembers(memberUids)
                }
            }
        }

        // Automatically mark incoming unread messages as read while viewing the thread.
        // Strictly isolated: any failed read receipt is logged and never affects messagesState.
        viewModelScope.launch(Dispatchers.IO) {
            combine(messagesState, chat) { msgState, chatDoc ->
                Pair(msgState, chatDoc)
            }.collect { (msgState, chatDoc) ->
                if (msgState is UiState.Success) {
                    val unreadIncoming = msgState.data.filter {
                        !it.isSystemMessage &&
                            it.senderId != currentUserId &&
                            it.parsedStatus != MessageStatus.READ
                    }
                    val needReset = chatDoc != null && chatDoc.unreadCountFor(currentUserId) > 0
                    val sig = "${unreadIncoming.joinToString(",") { it.id }}|$needReset|${chatDoc?.lastMessageStatus}"
                    if ((unreadIncoming.isNotEmpty() || needReset) && sig != lastReadSignature) {
                        lastReadSignature = sig
                        repository.markMessagesRead(chatId, chatDoc, unreadIncoming)
                            .onFailure { err ->
                                Log.w(TAG, "Read receipt update failed (messages remain visible): ${err.message}")
                            }
                    }
                }
            }
        }
    }

    fun retryMessages() {
        _messagesRetryTick.value += 1
    }

    fun setSearchOpen(open: Boolean) {
        _isSearchOpen.value = open
        if (!open) _messageSearchQuery.value = ""
    }

    fun updateMessageSearchQuery(query: String) {
        _messageSearchQuery.value = query.take(100)
    }

    private fun observeGroupMembers(memberUids: Set<String>) {
        val removed = memberJobs.keys - memberUids
        removed.forEach { uid -> memberJobs.remove(uid)?.cancel() }
        memberUids.forEach { uid ->
            if (!memberJobs.containsKey(uid)) {
                memberJobs[uid] = viewModelScope.launch {
                    repository.observeUserProfile(uid)
                        .catch { error ->
                            val fe = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (fe == null && error is CancellationException) throw error
                            Log.w(TAG, "Error observing member $uid", fe ?: error)
                        }
                        .collect { profile ->
                            if (profile != null) {
                                _groupMemberProfiles.value = _groupMemberProfiles.value + (uid to profile)
                            }
                        }
                }
            }
        }
    }

    fun senderDisplayName(senderId: String): String {
        if (senderId == currentUserId) return "You"
        if (isGroup) {
            return _groupMemberProfiles.value[senderId]?.displayName
                ?: chat.value?.snippetFor(senderId)?.displayName
                ?: "Member"
        }
        return peerProfile.value?.displayName
            ?: chat.value?.snippetFor(peerUid)?.displayName
            ?: "Contact"
    }

    private fun actorName(): String =
        _myProfile.value.displayName.ifBlank { "Member" }

    fun onComposerChanged(newText: String) {
        val clamped = newText.take(2000)
        _composerText.value = clamped
        val shouldType = clamped.isNotBlank()
        if (shouldType && !currentlyTyping) {
            currentlyTyping = true
            viewModelScope.launch { repository.setTyping(chatId, true) }
        }
        typingStopJob?.cancel()
        if (shouldType) {
            typingStopJob = viewModelScope.launch {
                delay(2800L)
                currentlyTyping = false
                repository.setTyping(chatId, false)
            }
        } else if (currentlyTyping) {
            currentlyTyping = false
            viewModelScope.launch { repository.setTyping(chatId, false) }
        }
    }

    fun appendEmoji(emoji: String) {
        onComposerChanged(_composerText.value + emoji)
    }

    fun setReplyTarget(message: ChatMessage?) {
        _replyTarget.value = message
    }

    fun sendCurrentMessage() {
        val text = _composerText.value.trim()
        if (text.isEmpty() || _isSending.value) return
        val reply = _replyTarget.value
        val chatDoc = chat.value
        if (chatDoc != null && !chatDoc.canUserSendMessage(currentUserId)) {
            _errorMessage.value = "Only admins can send messages in this group."
            return
        }
        val effectiveMemberUids = when {
            chatDoc != null && chatDoc.effectiveMemberUids.isNotEmpty() -> chatDoc.effectiveMemberUids
            !isGroup && peerUid.isNotBlank() -> sortedMemberUids(currentUserId, peerUid)
            else -> {
                _errorMessage.value = "Still loading chat details. Try again in a moment."
                return
            }
        }

        val replySenderName = reply?.let { senderDisplayName(it.senderId) }
        val peerName = if (!isGroup) {
            peerProfile.value?.displayName
                ?: chatDoc?.snippetFor(peerUid)?.displayName
                ?: "Contact"
        } else null
        val peerSnippet = if (!isGroup && peerName != null) {
            MemberSnippet(
                displayName = peerName,
                photoUrl = peerProfile.value?.photoUrl ?: chatDoc?.snippetFor(peerUid)?.photoUrl,
            )
        } else null

        _isSending.value = true
        _composerText.value = ""
        _replyTarget.value = null
        typingStopJob?.cancel()
        currentlyTyping = false

        viewModelScope.launch {
            repository.sendMessage(
                chatId = chatId,
                memberUids = effectiveMemberUids,
                isGroup = isGroup,
                myProfile = _myProfile.value,
                rawText = text,
                replyTo = reply,
                replySenderName = replySenderName,
                peerSnippet = peerSnippet,
                peerUidForSnippet = peerUid.takeIf { !isGroup && it.isNotBlank() },
                disappearingDurationSec = chatDoc?.disappearingDurationSec ?: 0,
            ).onFailure { error ->
                _composerText.value = text
                _replyTarget.value = reply
                _errorMessage.value = friendlyFirestoreMessage(
                    error = error,
                    isDirectSend = !isGroup,
                    operation = OperationType.CREATE,
                    path = "chats/$chatId/messages",
                )
            }
            _isSending.value = false
        }
    }

    fun deleteForEveryone(message: ChatMessage) {
        val currentList = (messagesState.value as? UiState.Success)?.data.orEmpty()
        val isLast = currentList.lastOrNull()?.id == message.id ||
            chat.value?.lastMessageId == message.id
        viewModelScope.launch {
            repository.deleteMessage(chatId, message.id, isLast)
                .onFailure { error ->
                    _errorMessage.value = friendlyFirestoreMessage(error, operation = OperationType.UPDATE, path = "chats/$chatId/messages/${message.id}")
                }
        }
    }

    fun deleteForMe(message: ChatMessage) {
        viewModelScope.launch {
            repository.deleteMessageForMe(chatId, message.id)
                .onSuccess {
                    if (_replyTarget.value?.id == message.id) {
                        _replyTarget.value = null
                    }
                    _infoMessage.value = "Message deleted for you"
                }
                .onFailure { error ->
                    _errorMessage.value = friendlyFirestoreMessage(error, operation = OperationType.UPDATE, path = "chats/$chatId/messages/${message.id}")
                }
        }
    }

    fun toggleReaction(message: ChatMessage, emoji: String) {
        val myCurrent = message.myReaction(currentUserId)
        viewModelScope.launch {
            repository.toggleReaction(chatId, message.id, emoji, myCurrent)
                .onFailure { error ->
                    _errorMessage.value = friendlyFirestoreMessage(error, operation = OperationType.UPDATE, path = "chats/$chatId/messages/${message.id}")
                }
        }
    }

    fun toggleBlockPeer(currentlyBlocked: Boolean) {
        if (isGroup || peerUid.isBlank()) return
        viewModelScope.launch {
            val result = if (currentlyBlocked) {
                repository.unblockUser(peerUid)
            } else {
                repository.blockUser(peerUid)
            }
            result.onFailure { error ->
                _errorMessage.value = friendlyFirestoreMessage(error)
            }
        }
    }

    // --- Group Management & Permissions ---

    fun updateGroupInfo(
        groupName: String,
        groupIconKey: String,
        groupDescription: String? = null,
        groupPhotoBase64: String? = null,
        clearGroupPhoto: Boolean = false,
        onDone: () -> Unit = {},
    ) {
        val chatDoc = chat.value ?: return
        viewModelScope.launch {
            repository.groups.updateGroupInfo(
                chat = chatDoc,
                actorName = actorName(),
                groupName = groupName,
                groupIconKey = groupIconKey,
                groupDescription = groupDescription,
                groupPhotoBase64 = groupPhotoBase64,
                clearGroupPhoto = clearGroupPhoto,
            )
                .onSuccess {
                    _infoMessage.value = "Group updated"
                    onDone()
                }
                .onFailure { error ->
                    _errorMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Invalid group name."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.UPDATE, path = "chats/$chatId")
                    }
                }
        }
    }

    fun setDisappearingDuration(option: DisappearingOption) {
        val chatDoc = chat.value ?: return
        viewModelScope.launch {
            val result = if (isGroup) {
                repository.groups.setDisappearingDuration(chatDoc, actorName(), option)
            } else {
                repository.features.setDirectDisappearingDuration(chatId, option)
            }
            result
                .onSuccess {
                    _infoMessage.value = if (option == DisappearingOption.OFF) {
                        "Disappearing messages turned off"
                    } else {
                        "Disappearing messages set to ${option.label}"
                    }
                }
                .onFailure { error ->
                    _errorMessage.value = friendlyFirestoreMessage(error, operation = OperationType.UPDATE, path = "chats/$chatId")
                }
        }
    }

    fun clearChatForMe() {
        viewModelScope.launch {
            repository.features.clearChatForMe(chatId)
                .onSuccess { _infoMessage.value = "Chat cleared for you" }
                .onFailure { error ->
                    _errorMessage.value = friendlyFirestoreMessage(error, operation = OperationType.WRITE, path = "users/$currentUserId/chat_prefs/$chatId")
                }
        }
    }

    fun toggleStarMessage(message: ChatMessage, chatTitle: String) {
        val isStarred = message.id in starredMessageIds.value
        val starId = repository.features.starredDocId(chatId, message.id)
        viewModelScope.launch {
            val result = if (isStarred) {
                repository.features.unstarMessage(starId)
            } else {
                repository.features.starMessage(
                    chatId = chatId,
                    message = message,
                    chatTitle = chatTitle,
                    senderName = senderDisplayName(message.senderId),
                    isGroup = isGroup,
                    peerUid = peerUid,
                )
            }
            result
                .onSuccess { _infoMessage.value = if (isStarred) "Removed from starred" else "Message starred" }
                .onFailure { error -> _errorMessage.value = friendlyFirestoreMessage(error) }
        }
    }

    fun createChatList(name: String) {
        viewModelScope.launch {
            repository.features.createChatList(name, initialChatId = chatId)
                .onSuccess { _infoMessage.value = "Added to \"$name\"" }
                .onFailure { error ->
                    _errorMessage.value = if (error is IllegalArgumentException) error.message else friendlyFirestoreMessage(error)
                }
        }
    }

    fun toggleChatInList(list: ChatList, include: Boolean) {
        viewModelScope.launch {
            repository.features.toggleChatInList(list, chatId, include)
                .onSuccess {
                    _infoMessage.value = if (include) "Added to ${list.name}" else "Removed from ${list.name}"
                }
                .onFailure { error -> _errorMessage.value = friendlyFirestoreMessage(error) }
        }
    }

    fun deleteChatList(listId: String) {
        viewModelScope.launch {
            repository.features.deleteChatList(listId)
                .onFailure { error -> _errorMessage.value = friendlyFirestoreMessage(error) }
        }
    }

    fun reportChat(reason: String, details: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.features.reportChat(
                chatId = chatId,
                isGroup = isGroup,
                targetUid = peerUid.takeIf { !isGroup && it.isNotBlank() },
                reason = reason,
                details = details,
            )
                .onSuccess {
                    _infoMessage.value = "Report submitted. Thank you."
                    onDone()
                }
                .onFailure { error ->
                    _errorMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Select a reason."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.CREATE, path = "reports")
                    }
                }
        }
    }

    fun setGroupPermissions(
        whoCanAddMembers: String? = null,
        requireAdminApproval: Boolean? = null,
        onlyAdminsCanSend: Boolean? = null,
        newMembersSeeHistory: Boolean? = null,
        whoCanEditSettings: String? = null,
    ) {
        val chatDoc = chat.value ?: return
        viewModelScope.launch {
            repository.groups.setGroupPermissions(
                chat = chatDoc,
                actorName = actorName(),
                whoCanAddMembers = whoCanAddMembers,
                requireAdminApproval = requireAdminApproval,
                onlyAdminsCanSend = onlyAdminsCanSend,
                newMembersSeeHistory = newMembersSeeHistory,
                whoCanEditSettings = whoCanEditSettings,
            )
                .onSuccess { _infoMessage.value = "Permissions updated" }
                .onFailure { error ->
                    _errorMessage.value = friendlyFirestoreMessage(error, operation = OperationType.UPDATE, path = "chats/$chatId")
                }
        }
    }

    fun setOnlyAdminsCanSend(enabled: Boolean) {
        setGroupPermissions(onlyAdminsCanSend = enabled)
    }

    fun toggleMute(currentlyMuted: Boolean) {
        val nextMuted = !currentlyMuted
        viewModelScope.launch {
            repository.setChatMuted(chatId, nextMuted)
                .onSuccess {
                    _infoMessage.value = if (nextMuted) "Notifications muted" else "Notifications unmuted"
                }
                .onFailure { error ->
                    _errorMessage.value = friendlyFirestoreMessage(error)
                }
        }
    }

    fun toggleMediaVisibility(currentlyHidden: Boolean) {
        val nextHidden = !currentlyHidden
        viewModelScope.launch {
            repository.groups.setMediaHidden(chatId, nextHidden)
                .onSuccess {
                    _infoMessage.value = if (nextHidden) "Media hidden in gallery" else "Media visible in gallery"
                }
                .onFailure { error ->
                    _errorMessage.value = friendlyFirestoreMessage(error)
                }
        }
    }

    fun searchMemberByUsername(rawUsername: String) {
        val trimmed = rawUsername.trim()
        if (trimmed.isEmpty()) {
            _memberLookup.value = UsernameLookupState.Error("Enter a username like huz_4829173.")
            return
        }
        _memberLookup.value = UsernameLookupState.Searching
        viewModelScope.launch {
            repository.findUserByExactUsername(trimmed)
                .onSuccess { profile ->
                    if (profile == null) {
                        _memberLookup.value = UsernameLookupState.NotFound(trimmed)
                    } else {
                        val existingUids = chat.value?.effectiveMemberUids.orEmpty()
                        val targetUid = profile.userId.ifBlank { profile.id }
                        if (targetUid in existingUids) {
                            _memberLookup.value = UsernameLookupState.Error("${profile.displayName} is already in this group.")
                        } else {
                            _memberLookup.value = UsernameLookupState.Found(profile, trimmed)
                        }
                    }
                }
                .onFailure { error ->
                    val message = if (error is IllegalArgumentException) {
                        error.message ?: "Enter an exact username like huz_4829173."
                    } else {
                        friendlyFirestoreMessage(error)
                    }
                    _memberLookup.value = UsernameLookupState.Error(message)
                }
        }
    }

    fun resetMemberLookup() {
        _memberLookup.value = UsernameLookupState.Idle
    }

    fun addGroupMember(member: UserProfile) {
        val chatDoc = chat.value ?: return
        viewModelScope.launch {
            repository.groups.addOrRequestMember(chatDoc, actorName(), member)
                .onSuccess { addedDirectly ->
                    _memberLookup.value = UsernameLookupState.Idle
                    _infoMessage.value = if (addedDirectly) {
                        "${member.displayName} added to group"
                    } else {
                        "Request sent for admin approval"
                    }
                }
                .onFailure { error ->
                    _errorMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Could not add member."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.UPDATE, path = "chats/$chatId")
                    }
                }
        }
    }

    fun removeGroupMember(targetUid: String, displayName: String) {
        val chatDoc = chat.value ?: return
        viewModelScope.launch {
            repository.groups.removeGroupMember(chatDoc, actorName(), targetUid, displayName)
                .onSuccess { _infoMessage.value = "Removed $displayName" }
                .onFailure { error ->
                    _errorMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Cannot remove this member."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.UPDATE, path = "chats/$chatId")
                    }
                }
        }
    }

    fun setGroupAdmin(targetUid: String, displayName: String, makeAdmin: Boolean) {
        val chatDoc = chat.value ?: return
        viewModelScope.launch {
            repository.groups.setGroupAdmin(chatDoc, actorName(), targetUid, displayName, makeAdmin)
                .onSuccess {
                    _infoMessage.value = if (makeAdmin) {
                        "$displayName is now a Group Admin"
                    } else {
                        "Dismissed $displayName as admin"
                    }
                }
                .onFailure { error ->
                    _errorMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Cannot change this role."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.UPDATE, path = "chats/$chatId")
                    }
                }
        }
    }

    fun transferOwnership(newOwnerUid: String, newOwnerName: String, onDone: () -> Unit = {}) {
        val chatDoc = chat.value ?: return
        viewModelScope.launch {
            repository.groups.transferOwnership(chatDoc, actorName(), newOwnerUid, newOwnerName)
                .onSuccess {
                    _infoMessage.value = "Ownership transferred to $newOwnerName"
                    onDone()
                }
                .onFailure { error ->
                    _errorMessage.value = friendlyFirestoreMessage(error, operation = OperationType.UPDATE, path = "chats/$chatId")
                }
        }
    }

    fun approveJoinRequest(request: JoinRequest) {
        val chatDoc = chat.value ?: return
        viewModelScope.launch {
            repository.groups.approveJoinRequest(chatDoc, actorName(), request)
                .onSuccess { _infoMessage.value = "${request.displayName} approved" }
                .onFailure { error ->
                    _errorMessage.value = friendlyFirestoreMessage(error, operation = OperationType.UPDATE, path = "chats/$chatId")
                }
        }
    }

    fun rejectJoinRequest(request: JoinRequest) {
        val reqUid = request.userId.ifBlank { request.id }
        viewModelScope.launch {
            repository.groups.rejectJoinRequest(chatId, reqUid)
                .onSuccess { _infoMessage.value = "Request declined" }
                .onFailure { error ->
                    _errorMessage.value = friendlyFirestoreMessage(error, operation = OperationType.DELETE, path = "chats/$chatId/join_requests/$reqUid")
                }
        }
    }

    fun ensureInviteCode() {
        val chatDoc = chat.value ?: return
        if (chatDoc.inviteCode.isNotBlank() || !chatDoc.isAdmin(currentUserId)) return
        viewModelScope.launch {
            repository.groups.ensureInviteCode(chatDoc)
                .onFailure { error ->
                    _errorMessage.value = friendlyFirestoreMessage(error, operation = OperationType.WRITE, path = "chats/$chatId")
                }
        }
    }

    fun resetInviteCode() {
        val chatDoc = chat.value ?: return
        viewModelScope.launch {
            repository.groups.resetInviteCode(chatDoc, actorName())
                .onSuccess { _infoMessage.value = "Invite link reset" }
                .onFailure { error ->
                    _errorMessage.value = friendlyFirestoreMessage(error, operation = OperationType.WRITE, path = "chats/$chatId")
                }
        }
    }

    fun reportGroup(reason: String, details: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.groups.reportGroup(chatId, reason, details)
                .onSuccess {
                    _infoMessage.value = "Group reported. Thank you."
                    onDone()
                }
                .onFailure { error ->
                    _errorMessage.value = if (error is IllegalArgumentException) {
                        error.message ?: "Select a reason."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.CREATE, path = "reports")
                    }
                }
        }
    }

    fun leaveGroup(onLeft: () -> Unit) {
        val chatDoc = chat.value ?: return
        viewModelScope.launch {
            repository.groups.leaveGroup(chatDoc, actorName())
                .onSuccess { onLeft() }
                .onFailure { error ->
                    _errorMessage.value = if (error is IllegalStateException) {
                        error.message ?: "Transfer ownership before leaving."
                    } else {
                        friendlyFirestoreMessage(error, operation = OperationType.UPDATE, path = "chats/$chatId")
                    }
                }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun clearInfo() {
        _infoMessage.value = null
    }

    fun cancelUpload(uploadId: String) {
        uploadJobs.remove(uploadId)?.cancel()
        retryActions.remove(uploadId)
        _activeUploads.value = _activeUploads.value.filterNot { it.id == uploadId }
    }

    fun retryUpload(uploadId: String) {
        val action = retryActions[uploadId] ?: return
        _activeUploads.value = _activeUploads.value.filterNot { it.id == uploadId }
        action()
    }

    private fun runTrackedUpload(
        label: String,
        kind: String,
        retryBlock: () -> Unit,
        work: suspend (updateProgress: (Float) -> Unit) -> Result<Unit>,
    ) {
        val chatDoc = chat.value
        if (chatDoc != null && !chatDoc.canUserSendMessage(currentUserId)) {
            _errorMessage.value = "Only admins can send messages in this group."
            return
        }
        val uploadId = "up_${UUID.randomUUID().toString().take(8)}"
        retryActions[uploadId] = retryBlock
        _activeUploads.value = _activeUploads.value + PendingUpload(
            id = uploadId,
            label = label,
            kind = kind,
            progress = 0.1f,
        )
        val job = viewModelScope.launch {
            val result = try {
                work { p ->
                    _activeUploads.value = _activeUploads.value.map {
                        if (it.id == uploadId) it.copy(progress = p.coerceIn(0.05f, 0.98f)) else it
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            uploadJobs.remove(uploadId)
            result.onSuccess {
                retryActions.remove(uploadId)
                _activeUploads.value = _activeUploads.value.filterNot { it.id == uploadId }
            }.onFailure { err ->
                val msg = when (err) {
                    is IllegalArgumentException, is IllegalStateException -> err.message ?: "Upload failed."
                    else -> friendlyFirestoreMessage(err, isDirectSend = !isGroup, operation = OperationType.CREATE, path = "chats/$chatId/messages")
                }
                _activeUploads.value = _activeUploads.value.map {
                    if (it.id == uploadId) it.copy(isFailed = true, error = msg, progress = 0f) else it
                }
                _errorMessage.value = msg
            }
        }
        uploadJobs[uploadId] = job
    }

    private fun resolveMembersAndReply(): Triple<List<String>, ChatMessage?, String?>? {
        val chatDoc = chat.value
        val members = when {
            chatDoc != null && chatDoc.effectiveMemberUids.isNotEmpty() -> chatDoc.effectiveMemberUids
            !isGroup && peerUid.isNotBlank() -> sortedMemberUids(currentUserId, peerUid)
            else -> {
                _errorMessage.value = "Still loading chat details. Try again in a moment."
                return null
            }
        }
        val reply = _replyTarget.value
        val replyName = reply?.let { senderDisplayName(it.senderId) }
        return Triple(members, reply, replyName)
    }

    private fun currentPeerSnippet(): MemberSnippet? {
        if (isGroup) return null
        val chatDoc = chat.value
        val name = peerProfile.value?.displayName ?: chatDoc?.snippetFor(peerUid)?.displayName ?: "Contact"
        return MemberSnippet(
            displayName = name,
            photoUrl = peerProfile.value?.photoUrl ?: chatDoc?.snippetFor(peerUid)?.photoUrl,
        )
    }

    fun sendPhotoUri(context: Context, uri: Uri, caption: String, fromCamera: Boolean = false) {
        val appContext = context.applicationContext
        runTrackedUpload(
            label = if (fromCamera) "Camera photo" else "Photo",
            kind = "image",
            retryBlock = { sendPhotoUri(appContext, uri, caption, fromCamera) },
        ) { progress ->
            val triple = resolveMembersAndReply() ?: return@runTrackedUpload Result.failure(IllegalStateException("Chat not ready yet."))
            progress(0.25f)
            val (b64, rawSize) = ImageEncoder.encodeChatPhoto(appContext, uri)
                .getOrElse { return@runTrackedUpload Result.failure(it) }
            progress(0.72f)
            val res = repository.sendRichMessage(
                chatId = chatId,
                memberUids = triple.first,
                isGroup = isGroup,
                myProfile = _myProfile.value,
                messageType = "image",
                captionOrText = caption,
                mediaBase64 = b64,
                mediaMimeType = "image/jpeg",
                mediaSizeBytes = rawSize.toLong(),
                replyTo = triple.second,
                replySenderName = triple.third,
                peerSnippet = currentPeerSnippet(),
                peerUidForSnippet = peerUid.takeIf { !isGroup && it.isNotBlank() },
                disappearingDurationSec = chat.value?.disappearingDurationSec ?: 0,
            )
            if (res.isSuccess) _replyTarget.value = null
            progress(1f)
            res
        }
    }

    fun sendVideoUri(context: Context, uri: Uri, inspection: VideoInspection, caption: String) {
        val appContext = context.applicationContext
        runTrackedUpload(
            label = inspection.fileName,
            kind = "video",
            retryBlock = { sendVideoUri(appContext, uri, inspection, caption) },
        ) { progress ->
            val triple = resolveMembersAndReply() ?: return@runTrackedUpload Result.failure(IllegalStateException("Chat not ready yet."))
            progress(0.25f)
            val encoded = VideoHelper.encodeVideoIfSmall(appContext, uri, inspection)
                .getOrElse { return@runTrackedUpload Result.failure(it) }
            progress(0.7f)
            val res = repository.sendRichMessage(
                chatId = chatId,
                memberUids = triple.first,
                isGroup = isGroup,
                myProfile = _myProfile.value,
                messageType = "video",
                captionOrText = caption,
                mediaBase64 = encoded.base64,
                thumbBase64 = encoded.thumbBase64,
                mediaMimeType = encoded.mimeType,
                mediaFileName = encoded.fileName,
                mediaSizeBytes = encoded.sizeBytes,
                mediaDurationMs = encoded.durationMs,
                replyTo = triple.second,
                replySenderName = triple.third,
                peerSnippet = currentPeerSnippet(),
                peerUidForSnippet = peerUid.takeIf { !isGroup && it.isNotBlank() },
                disappearingDurationSec = chat.value?.disappearingDurationSec ?: 0,
            )
            if (res.isSuccess) _replyTarget.value = null
            res
        }
    }

    fun sendDocumentUri(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        runTrackedUpload(
            label = "Document",
            kind = "document",
            retryBlock = { sendDocumentUri(appContext, uri) },
        ) { progress ->
            val triple = resolveMembersAndReply() ?: return@runTrackedUpload Result.failure(IllegalStateException("Chat not ready yet."))
            progress(0.3f)
            val doc = DocumentHelper.readDocumentMetaAndBase64(appContext, uri)
                .getOrElse { return@runTrackedUpload Result.failure(it) }
            progress(0.7f)
            val res = repository.sendRichMessage(
                chatId = chatId,
                memberUids = triple.first,
                isGroup = isGroup,
                myProfile = _myProfile.value,
                messageType = "document",
                mediaBase64 = doc.base64,
                mediaMimeType = doc.mimeType,
                mediaFileName = doc.fileName,
                mediaSizeBytes = doc.sizeBytes,
                replyTo = triple.second,
                replySenderName = triple.third,
                peerSnippet = currentPeerSnippet(),
                peerUidForSnippet = peerUid.takeIf { !isGroup && it.isNotBlank() },
                disappearingDurationSec = chat.value?.disappearingDurationSec ?: 0,
            )
            if (res.isSuccess) _replyTarget.value = null
            res
        }
    }

    fun sendVoiceNote(audioBase64: String, durationMs: Long, sizeBytes: Long) {
        runTrackedUpload(
            label = "Voice message",
            kind = "voice",
            retryBlock = { sendVoiceNote(audioBase64, durationMs, sizeBytes) },
        ) { progress ->
            val triple = resolveMembersAndReply() ?: return@runTrackedUpload Result.failure(IllegalStateException("Chat not ready yet."))
            progress(0.6f)
            val res = repository.sendRichMessage(
                chatId = chatId,
                memberUids = triple.first,
                isGroup = isGroup,
                myProfile = _myProfile.value,
                messageType = "voice",
                mediaBase64 = audioBase64,
                mediaMimeType = "audio/mp4",
                mediaSizeBytes = sizeBytes,
                mediaDurationMs = durationMs,
                replyTo = triple.second,
                replySenderName = triple.third,
                peerSnippet = currentPeerSnippet(),
                peerUidForSnippet = peerUid.takeIf { !isGroup && it.isNotBlank() },
                disappearingDurationSec = chat.value?.disappearingDurationSec ?: 0,
            )
            if (res.isSuccess) _replyTarget.value = null
            res
        }
    }

    fun sendSticker(sticker: StickerItem) {
        val triple = resolveMembersAndReply() ?: return
        val chatDoc = chat.value
        if (chatDoc != null && !chatDoc.canUserSendMessage(currentUserId)) {
            _errorMessage.value = "Only admins can send messages in this group."
            return
        }
        viewModelScope.launch {
            repository.sendRichMessage(
                chatId = chatId,
                memberUids = triple.first,
                isGroup = isGroup,
                myProfile = _myProfile.value,
                messageType = "sticker",
                stickerPackId = sticker.packId,
                stickerId = sticker.id,
                stickerEmoji = sticker.emoji,
                replyTo = triple.second,
                replySenderName = triple.third,
                peerSnippet = currentPeerSnippet(),
                peerUidForSnippet = peerUid.takeIf { !isGroup && it.isNotBlank() },
                disappearingDurationSec = chatDoc?.disappearingDurationSec ?: 0,
            ).onSuccess { _replyTarget.value = null }
                .onFailure { _errorMessage.value = friendlyFirestoreMessage(it, isDirectSend = !isGroup, operation = OperationType.CREATE, path = "chats/$chatId/messages") }
        }
    }

    fun sendContactCard(displayName: String, username: String) {
        val triple = resolveMembersAndReply() ?: return
        val chatDoc = chat.value
        if (chatDoc != null && !chatDoc.canUserSendMessage(currentUserId)) {
            _errorMessage.value = "Only admins can send messages in this group."
            return
        }
        viewModelScope.launch {
            repository.sendRichMessage(
                chatId = chatId,
                memberUids = triple.first,
                isGroup = isGroup,
                myProfile = _myProfile.value,
                messageType = "contact",
                contactName = displayName.ifBlank { username },
                contactUsername = username.trim().lowercase(),
                replyTo = triple.second,
                replySenderName = triple.third,
                peerSnippet = currentPeerSnippet(),
                peerUidForSnippet = peerUid.takeIf { !isGroup && it.isNotBlank() },
                disappearingDurationSec = chatDoc?.disappearingDurationSec ?: 0,
            ).onSuccess { _replyTarget.value = null }
                .onFailure { _errorMessage.value = friendlyFirestoreMessage(it, isDirectSend = !isGroup, operation = OperationType.CREATE, path = "chats/$chatId/messages") }
        }
    }

    fun sendLocationMessage(location: CapturedLocation, label: String) {
        val triple = resolveMembersAndReply() ?: return
        val chatDoc = chat.value
        if (chatDoc != null && !chatDoc.canUserSendMessage(currentUserId)) {
            _errorMessage.value = "Only admins can send messages in this group."
            return
        }
        viewModelScope.launch {
            repository.sendRichMessage(
                chatId = chatId,
                memberUids = triple.first,
                isGroup = isGroup,
                myProfile = _myProfile.value,
                messageType = "location",
                latitude = location.latitude,
                longitude = location.longitude,
                locationLabel = label.trim().ifBlank { "Shared location" },
                replyTo = triple.second,
                replySenderName = triple.third,
                peerSnippet = currentPeerSnippet(),
                peerUidForSnippet = peerUid.takeIf { !isGroup && it.isNotBlank() },
                disappearingDurationSec = chatDoc?.disappearingDurationSec ?: 0,
            ).onSuccess { _replyTarget.value = null }
                .onFailure { _errorMessage.value = friendlyFirestoreMessage(it, isDirectSend = !isGroup, operation = OperationType.CREATE, path = "chats/$chatId/messages") }
        }
    }

    fun forwardMessage(source: ChatMessage, targetChat: Chat, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.forwardMessageToChat(targetChat, _myProfile.value, source)
                .onSuccess {
                    _infoMessage.value = "Message forwarded"
                    onDone()
                }
                .onFailure { err ->
                    _errorMessage.value = if (err is IllegalStateException || err is IllegalArgumentException) {
                        err.message ?: "Could not forward message."
                    } else {
                        friendlyFirestoreMessage(err, operation = OperationType.CREATE, path = "chats/${targetChat.id}/messages")
                    }
                }
        }
    }

    fun showInfo(message: String) {
        _infoMessage.value = message
    }

    fun showError(message: String) {
        _errorMessage.value = message
    }

    override fun onCleared() {
        super.onCleared()
        typingStopJob?.cancel()
        uploadJobs.values.forEach { it.cancel() }
        uploadJobs.clear()
        memberJobs.values.forEach { it.cancel() }
        memberJobs.clear()
        currentlyTyping = false
    }

    private companion object {
        const val TAG = "ChatThreadVM"
    }
}
