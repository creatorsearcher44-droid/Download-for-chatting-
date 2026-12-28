package com.example.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.UUID

/**
 * Handles Status Privacy, Clear-Chat (for me only), Starred Messages, Chat Lists,
 * Reports (chats, groups, channels), and privacy-preserving Broadcast Channels.
 */
class FeaturesRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google.")

    private fun extractFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    // --- Status Privacy ---

    fun observeStatusPrivacy(userId: String): Flow<StatusPrivacySettings> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user privacy access." }
        val path = "users/$uid/privacy/status"
        emitAll(
            db.collection("users").document(uid).collection("privacy").document("status")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            StatusPrivacySettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ) ?: StatusPrivacySettings()
                    } else StatusPrivacySettings()
                }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.GET, path, auth)
                    }
                    emit(StatusPrivacySettings())
                }
        )
    }

    suspend fun saveStatusPrivacy(settings: StatusPrivacySettings): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("privacy").document("status")
            path = ref.path
            ref.set(
                mapOf(
                    "mode" to settings.parsedMode.wireValue,
                    "exceptUids" to settings.exceptUids.distinct().take(100),
                    "onlyShareWithUids" to settings.onlyShareWithUids.distinct().take(100),
                    "closeFriendsUids" to settings.closeFriendsUids.distinct().take(100),
                    "allowSharing" to settings.allowSharing,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    // --- Clear Chat (ONLY for me) ---

    fun observeChatClearedAt(userId: String, chatId: String): Flow<Long> = flow {
        val uid = requireUserId()
        if (uid != userId || chatId.isBlank()) {
            emit(0L)
            return@flow
        }
        val path = "users/$uid/chat_prefs/$chatId"
        emitAll(
            db.collection("users").document(uid).collection("chat_prefs").document(chatId)
                .snapshots()
                .map { snap -> snap.getTimestamp("clearedAt")?.toDate()?.time ?: 0L }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.GET, path, auth)
                    }
                    emit(0L)
                }
        )
    }

    fun observeAllChatClearedAt(userId: String): Flow<Map<String, Long>> = flow {
        val uid = requireUserId()
        if (uid != userId) {
            emit(emptyMap())
            return@flow
        }
        val path = "users/$uid/chat_prefs"
        emitAll(
            db.collection("users").document(uid).collection("chat_prefs")
                .snapshots()
                .map { snap ->
                    snap.documents.associate { doc ->
                        doc.id to (doc.getTimestamp("clearedAt")?.toDate()?.time ?: 0L)
                    }
                }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path, auth)
                    }
                    emit(emptyMap())
                }
        )
    }

    suspend fun clearChatForMe(chatId: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("chat_prefs").document(chatId)
            path = ref.path
            ref.set(
                mapOf(
                    "clearedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    // --- Starred Messages (Private per user) ---

    fun starredDocId(chatId: String, messageId: String): String =
        "${chatId}_${messageId}".take(128)

    fun observeStarredMessages(userId: String): Flow<List<StarredMessage>> = flow {
        val uid = requireUserId()
        if (uid != userId) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/starred_messages"
        emitAll(
            db.collection("users").document(uid).collection("starred_messages")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        StarredMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.starredAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path, auth)
                    }
                    emit(emptyList())
                }
        )
    }

    suspend fun starMessage(
        chatId: String,
        message: ChatMessage,
        chatTitle: String,
        senderName: String,
        isGroup: Boolean,
        peerUid: String,
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val starId = starredDocId(chatId, message.id)
            val ref = db.collection("users").document(uid).collection("starred_messages").document(starId)
            path = ref.path
            val payload = mutableMapOf<String, Any>(
                "chatId" to chatId,
                "messageId" to message.id,
                "chatTitle" to chatTitle.trim().ifBlank { "Chat" }.take(80),
                "senderName" to senderName.trim().ifBlank { "Member" }.take(80),
                "text" to message.text.take(2000),
                "isGroup" to isGroup,
                "peerUid" to peerUid,
                "starredAt" to FieldValue.serverTimestamp(),
            )
            message.createdAt?.let { payload["messageCreatedAt"] = it }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun unstarMessage(starId: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("starred_messages").document(starId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    // --- Custom Chat Lists (Private per user) ---

    fun observeChatLists(userId: String): Flow<List<ChatList>> = flow {
        val uid = requireUserId()
        if (uid != userId) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/chat_lists"
        emitAll(
            db.collection("users").document(uid).collection("chat_lists")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ChatList::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedBy { it.name.lowercase(Locale.getDefault()) }
                }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path, auth)
                    }
                    emit(emptyList())
                }
        )
    }

    suspend fun createChatList(name: String, initialChatId: String? = null): Result<String> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(40)
            require(cleanName.isNotEmpty()) { "Enter a list name." }
            val listId = "lst_" + UUID.randomUUID().toString().replace("-", "").take(16)
            val ref = db.collection("users").document(uid).collection("chat_lists").document(listId)
            path = ref.path
            val ids = if (!initialChatId.isNullOrBlank()) listOf(initialChatId) else emptyList()
            ref.set(
                mapOf(
                    "name" to cleanName,
                    "chatIds" to ids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(listId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun toggleChatInList(list: ChatList, chatId: String, include: Boolean): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("chat_lists").document(list.id)
            path = ref.path
            val op = if (include) FieldValue.arrayUnion(chatId) else FieldValue.arrayRemove(chatId)
            ref.update(
                mapOf(
                    "chatIds" to op,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteChatList(listId: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("chat_lists").document(listId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    // --- Reports (Direct Chat / Group / Channel) ---

    suspend fun reportChat(
        chatId: String,
        isGroup: Boolean,
        targetUid: String?,
        reason: String,
        details: String,
    ): Result<Unit> {
        val path = "reports"
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().take(100)
            require(cleanReason.isNotEmpty()) { "Select a reason for reporting." }
            val payload = mutableMapOf<String, Any>(
                "reporterId" to uid,
                "targetType" to if (isGroup) "group" else "chat",
                "chatId" to chatId,
                "reason" to cleanReason,
                "status" to "open",
                "createdAt" to FieldValue.serverTimestamp(),
            )
            if (!isGroup && !targetUid.isNullOrBlank()) {
                payload["targetUid"] = targetUid
            }
            details.trim().take(500).takeIf { it.isNotEmpty() }?.let { payload["details"] = it }
            db.collection("reports").document().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun reportChannel(
        channelId: String,
        channelName: String,
        reason: String,
        details: String,
    ): Result<Unit> {
        val path = "reports"
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().take(100)
            require(cleanReason.isNotEmpty()) { "Select a reason for reporting." }
            val payload = mutableMapOf<String, Any>(
                "reporterId" to uid,
                "targetType" to "channel",
                "channelId" to channelId,
                "channelName" to channelName.trim().take(80),
                "reason" to cleanReason,
                "status" to "open",
                "createdAt" to FieldValue.serverTimestamp(),
            )
            details.trim().take(500).takeIf { it.isNotEmpty() }?.let { payload["details"] = it }
            db.collection("reports").document().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    // --- Direct Chat Disappearing Timer ---

    suspend fun setDirectDisappearingDuration(chatId: String, option: DisappearingOption): Result<Unit> {
        val path = "chats/$chatId"
        return try {
            requireUserId()
            db.collection("chats").document(chatId)
                .update(
                    mapOf(
                        "disappearingDurationSec" to option.seconds,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    // --- Privacy-Preserving Channels ---

    fun observeAllChannels(): Flow<List<Channel>> = flow {
        requireUserId()
        val path = "channels"
        emitAll(
            db.collection("channels")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        Channel::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.followerCount }
                }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser != null) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path, auth)
                    }
                    throw error
                }
        )
    }

    fun observeFollowedChannelIds(userId: String): Flow<Set<String>> = flow {
        val uid = requireUserId()
        if (uid != userId) {
            emit(emptySet())
            return@flow
        }
        val path = "users/$uid/followed_channels"
        emitAll(
            db.collection("users").document(uid).collection("followed_channels")
                .snapshots()
                .map { snap -> snap.documents.map { it.id }.toSet() }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    emit(emptySet())
                }
        )
    }

    fun observeChannel(channelId: String): Flow<Channel?> = flow {
        requireUserId()
        val path = "channels/$channelId"
        emitAll(
            db.collection("channels").document(channelId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            Channel::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    } else null
                }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser != null) {
                        handleFirestoreError(fe ?: error, OperationType.GET, path, auth)
                    }
                    emit(null)
                }
        )
    }

    fun observeIsChannelAdmin(channelId: String): Flow<Boolean> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("channels").document(channelId)
                .collection("roles").document(uid)
                .snapshots()
                .map { snap -> snap.exists() }
                .catch { emit(false) }
        )
    }

    fun observeChannelPosts(channelId: String): Flow<List<ChannelPost>> = flow {
        requireUserId()
        val path = "channels/$channelId/posts"
        emitAll(
            db.collection("channels").document(channelId).collection("posts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ChannelPost::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedBy { it.createdAt ?: Timestamp(Long.MAX_VALUE / 2, 0) }
                }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser != null) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path, auth)
                    }
                    throw error
                }
        )
    }

    fun observeMyPostReaction(channelId: String, postId: String): Flow<String?> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("channels").document(channelId)
                .collection("posts").document(postId)
                .collection("my_reactions").document(uid)
                .snapshots()
                .map { snap -> if (snap.exists()) snap.getString("emoji") else null }
                .catch { emit(null) }
        )
    }

    suspend fun createChannel(
        name: String,
        description: String,
        iconKey: String,
        photoBase64: String?,
    ): Result<String> {
        var path = "channels"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Channel name cannot be empty." }
            val cleanDesc = description.trim().take(300)
            val cleanIcon = iconKey.trim().take(40).ifBlank { "teal_groups" }
            val channelId = "ch_" + UUID.randomUUID().toString().replace("-", "").take(18)

            val chRef = db.collection("channels").document(channelId)
            val roleRef = chRef.collection("roles").document(uid)
            val followerRef = chRef.collection("followers").document(uid)
            val myFollowedRef = db.collection("users").document(uid)
                .collection("followed_channels").document(channelId)
            path = chRef.path

            val chPayload = mutableMapOf<String, Any>(
                "channelId" to channelId,
                "name" to cleanName,
                "nameLower" to cleanName.lowercase(Locale.getDefault()),
                "description" to cleanDesc,
                "iconKey" to cleanIcon,
                "followerCount" to 1L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!photoBase64.isNullOrBlank()) {
                require(photoBase64.length <= ImageEncoder.MAX_AVATAR_BASE64_CHARS) {
                    "Channel photo is too large (must be under 100 KB). Please pick another photo."
                }
                chPayload["photoBase64"] = photoBase64
            }

            db.runBatch { batch ->
                batch.set(chRef, chPayload)
                batch.set(
                    roleRef,
                    mapOf(
                        "role" to "owner",
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                batch.set(
                    followerRef,
                    mapOf("followedAt" to FieldValue.serverTimestamp()),
                )
                batch.set(
                    myFollowedRef,
                    mapOf(
                        "channelId" to channelId,
                        "name" to cleanName,
                        "iconKey" to cleanIcon,
                        "followedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()

            Result.success(channelId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun followChannel(channel: Channel): Result<Unit> {
        val chId = channel.effectiveId
        val path = "channels/$chId"
        return try {
            val uid = requireUserId()
            val chRef = db.collection("channels").document(chId)
            val followerRef = chRef.collection("followers").document(uid)
            val myFollowedRef = db.collection("users").document(uid)
                .collection("followed_channels").document(chId)
            val snap = chRef.get().await()
            val currentCount = (snap.getLong("followerCount") ?: 0L).coerceAtLeast(0L)
            db.runBatch { batch ->
                batch.set(followerRef, mapOf("followedAt" to FieldValue.serverTimestamp()))
                batch.update(
                    chRef,
                    mapOf(
                        "followerCount" to currentCount + 1L,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                batch.set(
                    myFollowedRef,
                    mapOf(
                        "channelId" to chId,
                        "name" to channel.name.ifBlank { "Channel" }.take(80),
                        "iconKey" to channel.iconKey.ifBlank { "teal_groups" }.take(40),
                        "followedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun unfollowChannel(channelId: String): Result<Unit> {
        val path = "channels/$channelId"
        return try {
            val uid = requireUserId()
            val chRef = db.collection("channels").document(channelId)
            val followerRef = chRef.collection("followers").document(uid)
            val myFollowedRef = db.collection("users").document(uid)
                .collection("followed_channels").document(channelId)
            val snap = chRef.get().await()
            val currentCount = (snap.getLong("followerCount") ?: 0L).coerceAtLeast(0L)
            val nextCount = (currentCount - 1L).coerceAtLeast(0L)
            db.runBatch { batch ->
                batch.delete(followerRef)
                batch.update(
                    chRef,
                    mapOf(
                        "followerCount" to nextCount,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                batch.delete(myFollowedRef)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun postToChannel(
        channel: Channel,
        text: String,
        imageBase64: String? = null,
    ): Result<Unit> {
        val chId = channel.effectiveId
        val path = "channels/$chId/posts"
        return try {
            requireUserId()
            val cleanText = text.trim().take(2000)
            val hasPhoto = !imageBase64.isNullOrBlank() && imageBase64.length in 10..220_000
            require(cleanText.isNotEmpty() || hasPhoto) { "Enter a message or pick a photo." }

            val chRef = db.collection("channels").document(chId)
            val postRef = chRef.collection("posts").document()
            val postPayload = mutableMapOf<String, Any>(
                "channelName" to channel.name.ifBlank { "Channel" }.take(80),
                "text" to cleanText,
                "reactionCounts" to emptyMap<String, Long>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (hasPhoto && imageBase64 != null) {
                postPayload["imageBase64"] = imageBase64
            }
            val preview = if (cleanText.isNotEmpty()) cleanText.take(200) else "📷 Photo"
            db.runBatch { batch ->
                batch.set(postRef, postPayload)
                batch.update(
                    chRef,
                    mapOf(
                        "lastPostText" to preview,
                        "lastPostAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteChannelPost(channelId: String, postId: String): Result<Unit> {
        val path = "channels/$channelId/posts/$postId"
        return try {
            requireUserId()
            db.collection("channels").document(channelId)
                .collection("posts").document(postId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    /**
     * Updates a follower's private reaction marker + aggregate reactionCounts on the post.
     * NEVER leaks the reacting user's UID to other followers.
     */
    suspend fun toggleChannelPostReaction(
        channelId: String,
        post: ChannelPost,
        emoji: String,
        currentMyEmoji: String?,
    ): Result<Unit> {
        val path = "channels/$channelId/posts/${post.id}"
        return try {
            val uid = requireUserId()
            val cleanEmoji = emoji.trim().take(16)
            require(cleanEmoji.isNotEmpty()) { "Invalid emoji." }

            val postRef = db.collection("channels").document(channelId).collection("posts").document(post.id)
            val myReactionRef = postRef.collection("my_reactions").document(uid)

            val freshSnap = postRef.get().await()
            val nextCounts = mutableMapOf<String, Long>()
            @Suppress("UNCHECKED_CAST")
            val rawMap = freshSnap.get("reactionCounts") as? Map<String, Any?> ?: emptyMap()
            rawMap.forEach { (k, v) ->
                val n = (v as? Number)?.toLong() ?: 0L
                if (n > 0L) nextCounts[k] = n
            }

            db.runBatch { batch ->
                if (currentMyEmoji == cleanEmoji) {
                    val prevCount = (nextCounts[cleanEmoji] ?: 0L) - 1L
                    if (prevCount <= 0L) nextCounts.remove(cleanEmoji) else nextCounts[cleanEmoji] = prevCount
                    batch.delete(myReactionRef)
                } else {
                    if (!currentMyEmoji.isNullOrBlank()) {
                        val oldCount = (nextCounts[currentMyEmoji] ?: 0L) - 1L
                        if (oldCount <= 0L) nextCounts.remove(currentMyEmoji) else nextCounts[currentMyEmoji] = oldCount
                    }
                    nextCounts[cleanEmoji] = (nextCounts[cleanEmoji] ?: 0L) + 1L
                    batch.set(
                        myReactionRef,
                        mapOf(
                            "emoji" to cleanEmoji,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
                batch.update(
                    postRef,
                    mapOf(
                        "reactionCounts" to nextCounts,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }
}
