package com.example.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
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
import java.util.Date
import java.util.UUID

class ChatRepository(
    val db: FirebaseFirestore,
    val auth: FirebaseAuth,
) {
    val groups: GroupManagementRepository by lazy { GroupManagementRepository(db, auth, this) }
    val features: FeaturesRepository by lazy { FeaturesRepository(db, auth) }
    val security: AccountSecurityRepository by lazy { AccountSecurityRepository(db, auth) }
    val privacy: PrivacyRepository by lazy { PrivacyRepository(db, auth) }
    val tools: ToolsRepository by lazy { ToolsRepository(db, auth, this) }

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google.")

    private fun requireUser(): FirebaseUser =
        auth.currentUser ?: throw IllegalStateException("User must be signed in with Google.")

    private fun sanitizeName(raw: String?): String =
        raw?.trim()?.take(80)?.takeIf { it.isNotBlank() } ?: "Huzaifchat User"

    private fun sanitizePhoto(raw: String?): String? =
        raw?.trim()?.take(500)?.takeIf { it.isNotBlank() }

    private val usernameRandom = java.security.SecureRandom()

    private class UsernameTakenException : Exception()

    /**
     * Ensures the signed-in user has a profile document (without any email address)
     * and a unique, permanent auto-generated username (huz_ + 7 random digits).
     * Automatically migrates existing users and removes any legacy stored email data.
     */
    suspend fun syncCurrentUserProfile(): Result<UserProfile> {
        var path = "users"
        return try {
            val user = requireUser()
            val uid = user.uid
            val userRef = db.collection("users").document(uid)
            path = userRef.path

            val googleName = sanitizeName(user.displayName)
            val googlePhoto = sanitizePhoto(user.photoUrl?.toString())

            val existingSnap = userRef.get().await()
            val existingUsername = existingSnap.getString("username")?.takeIf { isValidUsernameFormat(it) }

            if (existingSnap.exists() && existingUsername != null) {
                val currentPhoto = existingSnap.getString("photoUrl")
                val currentName = existingSnap.getString("displayName")
                val updates = mutableMapOf<String, Any>(
                    "online" to true,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (currentName.isNullOrBlank()) {
                    updates["displayName"] = googleName
                }
                if (googlePhoto != null && googlePhoto != currentPhoto) {
                    updates["photoUrl"] = googlePhoto
                }
                if (existingSnap.contains("email")) {
                    updates["email"] = FieldValue.delete()
                }
                if (existingSnap.contains("emailHash")) {
                    updates["emailHash"] = FieldValue.delete()
                }
                userRef.update(updates).await()
            } else {
                // Claim a unique permanent username atomically in a transaction.
                // Retries with a new random candidate if a collision occurs.
                var assigned = false
                for (attempt in 0 until 12) {
                    val candidate = generateRandomUsername(usernameRandom)
                    val usernameRef = db.collection("usernames").document(candidate)
                    path = usernameRef.path
                    try {
                        db.runTransaction { tx ->
                            val currentUserSnap = tx.get(userRef)
                            val alreadyHasUsername = currentUserSnap.getString("username")
                                ?.takeIf { isValidUsernameFormat(it) }
                            if (alreadyHasUsername != null) {
                                // Already claimed concurrently on another device/session.
                                val scrubUpdates = mutableMapOf<String, Any>(
                                    "online" to true,
                                    "lastSeen" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                )
                                if (currentUserSnap.contains("email")) scrubUpdates["email"] = FieldValue.delete()
                                if (currentUserSnap.contains("emailHash")) scrubUpdates["emailHash"] = FieldValue.delete()
                                tx.update(userRef, scrubUpdates)
                                return@runTransaction alreadyHasUsername
                            }

                            val takenSnap = tx.get(usernameRef)
                            if (takenSnap.exists()) {
                                throw UsernameTakenException()
                            }

                            tx.set(
                                usernameRef,
                                mapOf(
                                    "userId" to uid,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                )
                            )

                            if (!currentUserSnap.exists()) {
                                val payload = mutableMapOf<String, Any>(
                                    "userId" to uid,
                                    "username" to candidate,
                                    "displayName" to googleName,
                                    "about" to "Available on Huzaifchat",
                                    "online" to true,
                                    "lastSeen" to FieldValue.serverTimestamp(),
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                )
                                if (googlePhoto != null) {
                                    payload["photoUrl"] = googlePhoto
                                }
                                tx.set(userRef, payload)
                            } else {
                                val currentPhoto = currentUserSnap.getString("photoUrl")
                                val currentName = currentUserSnap.getString("displayName")
                                val updates = mutableMapOf<String, Any>(
                                    "username" to candidate,
                                    "online" to true,
                                    "lastSeen" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                )
                                if (currentName.isNullOrBlank()) {
                                    updates["displayName"] = googleName
                                }
                                if (googlePhoto != null && googlePhoto != currentPhoto) {
                                    updates["photoUrl"] = googlePhoto
                                }
                                if (currentUserSnap.contains("email")) {
                                    updates["email"] = FieldValue.delete()
                                }
                                if (currentUserSnap.contains("emailHash")) {
                                    updates["emailHash"] = FieldValue.delete()
                                }
                                tx.update(userRef, updates)
                            }
                            candidate
                        }.await()
                        assigned = true
                        break
                    } catch (_: UsernameTakenException) {
                        // Candidate already claimed; retry with a fresh random username.
                    }
                }
                if (!assigned) {
                    return Result.failure(IllegalStateException("Could not assign a unique username. Please try again."))
                }
            }

            // Best-effort cleanup of any legacy email_directory entry owned by this user.
            val legacyEmail = user.email
            if (!legacyEmail.isNullOrBlank()) {
                try {
                    val hash = sha256EmailLegacy(legacyEmail)
                    db.collection("email_directory").document(hash).delete().await()
                } catch (_: Exception) {
                    // Already removed or inaccessible; safe to ignore.
                }
            }

            path = userRef.path
            val updatedSnap = userRef.get().await()
            val profile = updatedSnap.toObject(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: UserProfile(userId = uid, displayName = googleName, photoUrl = googlePhoto, online = true)
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun updatePresence(online: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.success(Unit)
            }
            docRef.update(
                mapOf(
                    "online" to online,
                    "lastSeen" to FieldValue.serverTimestamp(),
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

    suspend fun updateProfile(
        displayName: String,
        about: String,
        shortNote: String? = null,
        photoBase64: String? = null,
        updatePhoto: Boolean = false,
    ): Result<Unit> {
        var path = "users"
        return try {
            val user = requireUser()
            val uid = user.uid
            val cleanName = sanitizeName(displayName)
            val cleanAbout = about.trim().take(180)
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Profile is still initializing. Please try again."))
            }
            val updates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "about" to cleanAbout,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (shortNote != null) {
                updates["shortNote"] = shortNote.trim().take(60)
            }
            if (updatePhoto) {
                if (photoBase64.isNullOrBlank()) {
                    updates["photoBase64"] = FieldValue.delete()
                } else if (photoBase64.length <= ImageEncoder.MAX_AVATAR_BASE64_CHARS) {
                    updates["photoBase64"] = photoBase64
                } else {
                    return Result.failure(IllegalArgumentException("Profile photo is too large (must be under 100 KB). Please pick another photo."))
                }
            }
            if (snap.contains("email")) updates["email"] = FieldValue.delete()
            if (snap.contains("emailHash")) updates["emailHash"] = FieldValue.delete()
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        requireUserId()
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser != null) {
                        handleFirestoreError(fe ?: error, OperationType.GET, path, auth)
                    }
                    throw error
                }
        )
    }

    suspend fun getUserProfileOnce(userId: String): UserProfile? {
        if (userId.isBlank() || auth.currentUser == null) return null
        val path = "users/$userId"
        return try {
            val snap = db.collection("users").document(userId).get().await()
            if (snap.exists()) {
                snap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path, auth)
            null
        }
    }

    /**
     * Looks up a user strictly by exact username (huz_ + 7 digits). Never lists or enumerates usernames.
     */
    suspend fun findUserByExactUsername(rawUsername: String): Result<UserProfile?> {
        var path = "usernames"
        return try {
            val uid = requireUserId()
            val normalized = normalizeUsername(rawUsername)
            if (!isValidUsernameFormat(normalized)) {
                return Result.failure(IllegalArgumentException("Enter an exact username like huz_4829173."))
            }
            val lookupRef = db.collection("usernames").document(normalized)
            path = lookupRef.path
            val lookupSnap = lookupRef.get().await()
            if (!lookupSnap.exists()) {
                return Result.success(null)
            }
            val targetUid = lookupSnap.getString("userId")?.takeIf { it.isNotBlank() }
                ?: return Result.success(null)
            if (targetUid == uid) {
                return Result.failure(IllegalArgumentException("That's your own username."))
            }
            val profileRef = db.collection("users").document(targetUid)
            path = profileRef.path
            val profileSnap = profileRef.get().await()
            val profile = if (profileSnap.exists()) {
                profileSnap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else null
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path, auth)
            Result.failure(e)
        }
    }

    fun observeBlockedUids(userId: String): Flow<Set<String>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user blocked list access." }
        val path = "users/$uid/blocked"
        emitAll(
            db.collection("users").document(uid).collection("blocked")
                .snapshots()
                .map { snapshot -> snapshot.documents.map { it.id }.toSet() }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path, auth)
                    }
                    throw error
                }
        )
    }

    suspend fun blockUser(targetUid: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            require(targetUid.isNotBlank() && targetUid != uid) { "Invalid user to block." }
            val ref = db.collection("users").document(uid).collection("blocked").document(targetUid)
            path = ref.path
            ref.set(
                mapOf(
                    "blockedUid" to targetUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(targetUid: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            require(targetUid.isNotBlank()) { "Invalid user to unblock." }
            val ref = db.collection("users").document(uid).collection("blocked").document(targetUid)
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

    suspend fun getOrCreateChat(myProfile: UserProfile, peerProfile: UserProfile): Result<String> {
        var path = "chats"
        return try {
            val uid = requireUserId()
            val peerUid = peerProfile.userId.ifBlank { peerProfile.id }
            require(peerUid.isNotBlank() && peerUid != uid) { "Invalid chat peer." }

            val chatId = chatIdFor(uid, peerUid)
            val chatRef = db.collection("chats").document(chatId)
            path = chatRef.path
            val snap = chatRef.get().await()
            if (!snap.exists()) {
                val memberUids = sortedMemberUids(uid, peerUid)
                val mySnippet = buildSnippet(myProfile.displayName, myProfile.photoUrl)
                val peerSnippet = buildSnippet(peerProfile.displayName, peerProfile.photoUrl)
                val profilesMap = mapOf(
                    uid to mySnippet,
                    peerUid to peerSnippet,
                )
                chatRef.set(
                    mapOf(
                        "memberUids" to memberUids,
                        "memberProfiles" to profilesMap,
                        "lastMessageText" to "",
                        "lastMessageId" to "",
                        "lastMessageSenderId" to "",
                        "lastMessageStatus" to "",
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "unreadCounts" to mapOf(memberUids[0] to 0, memberUids[1] to 0),
                        "typing" to mapOf(memberUids[0] to false, memberUids[1] to false),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    fun observeChats(userId: String): Flow<List<Chat>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user chat query." }
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Chat::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path, auth)
                    }
                    throw error
                }
        )
    }

    fun observeChat(chatId: String): Flow<Chat?> = flow {
        requireUserId()
        val path = "chats/$chatId"
        emitAll(
            db.collection("chats").document(chatId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            Chat::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser != null) {
                        handleFirestoreError(fe ?: error, OperationType.GET, path, auth)
                    }
                    throw error
                }
        )
    }

    /**
     * Safely migrates legacy chat documents that only have `members` (no `memberUids`)
     * or legacy groups missing `ownerId`. Never throws into UI observers.
     */
    suspend fun ensureChatMigrated(chatId: String) {
        val uid = auth.currentUser?.uid ?: return
        val path = "chats/$chatId"
        try {
            val chatRef = db.collection("chats").document(chatId)
            val snap = chatRef.get().await()
            if (!snap.exists()) return

            val hasMemberUids = snap.contains("memberUids") &&
                (snap.get("memberUids") as? List<*>)?.isNotEmpty() == true
            @Suppress("UNCHECKED_CAST")
            val legacyMembers = (snap.get("members") as? List<*>)
                ?.filterIsInstance<String>()
                ?.filter { it.isNotBlank() }
                .orEmpty()

            if (!hasMemberUids && legacyMembers.isNotEmpty() && uid in legacyMembers) {
                val updates = mutableMapOf<String, Any>(
                    "memberUids" to legacyMembers,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (!snap.contains("lastMessageStatus")) updates["lastMessageStatus"] = ""
                if (!snap.contains("unreadCounts")) updates["unreadCounts"] = legacyMembers.associateWith { 0L }
                if (!snap.contains("typing")) updates["typing"] = legacyMembers.associateWith { false }
                chatRef.update(updates).await()
                return
            }

            val isGroup = snap.getString("type") == "group" || chatId.startsWith("grp_")
            val hasOwnerId = !snap.getString("ownerId").isNullOrBlank()
            @Suppress("UNCHECKED_CAST")
            val admins = (snap.get("adminUids") as? List<*>)
                ?.filterIsInstance<String>()
                .orEmpty()
            if (isGroup && !hasOwnerId && uid in admins) {
                chatRef.update(
                    mapOf(
                        "ownerId" to admins.first(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
        }
    }

    fun observeMessages(chatId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(Long.MAX_VALUE / 2, 0) }
                }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path, auth)
                    }
                    throw error
                }
        )
    }

    suspend fun sendMessage(
        chatId: String,
        memberUids: List<String>,
        isGroup: Boolean,
        myProfile: UserProfile,
        rawText: String,
        replyTo: ChatMessage? = null,
        replySenderName: String? = null,
        peerSnippet: MemberSnippet? = null,
        peerUidForSnippet: String? = null,
        disappearingDurationSec: Int = 0,
    ): Result<Unit> {
        val path = "chats/$chatId/messages"
        return try {
            val uid = requireUserId()
            val cleanText = rawText.trim()
            if (cleanText.isEmpty()) {
                return Result.failure(IllegalArgumentException("Message cannot be empty."))
            }
            require(cleanText.length <= 2000) { "Message is too long (max 2,000 characters)." }
            require(uid in memberUids) { "You are not a member of this chat." }

            val chatRef = db.collection("chats").document(chatId)
            val msgRef = chatRef.collection("messages").document()

            val detectedInvite = extractInviteCode(cleanText)
            val msgPayload = mutableMapOf<String, Any>(
                "memberUids" to memberUids,
                "senderId" to uid,
                "messageType" to if (detectedInvite != null) "invite" else "text",
                "text" to cleanText,
                "status" to MessageStatus.SENT.wireValue,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (detectedInvite != null) {
                msgPayload["inviteCode"] = detectedInvite
                msgPayload["inviteGroupName"] = "Huzaifchat group"
            }
            if (disappearingDurationSec > 0) {
                msgPayload["expiresAt"] = Timestamp(
                    Date(System.currentTimeMillis() + disappearingDurationSec.toLong() * 1000L)
                )
            }
            if (replyTo != null && replyTo.id.isNotBlank()) {
                msgPayload["replyToMessageId"] = replyTo.id
                val preview = if (replyTo.deleted) "This message was deleted" else replyTo.previewLabel
                if (preview.isNotBlank()) {
                    msgPayload["replyToText"] = preview
                }
                val rName = replySenderName?.trim()?.take(80)?.takeIf { it.isNotBlank() }
                if (rName != null) {
                    msgPayload["replyToSenderName"] = rName
                }
            }

            val previewText = if (detectedInvite != null) "🔗 Group invite link" else cleanText.take(200)
            val chatUpdates = mutableMapOf<String, Any>(
                "lastMessageText" to previewText,
                "lastMessageId" to msgRef.id,
                "lastMessageSenderId" to uid,
                "lastMessageStatus" to MessageStatus.SENT.wireValue,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "unreadCounts.$uid" to 0,
                "typing.$uid" to false,
                "memberProfiles.$uid" to buildSnippet(myProfile.displayName, myProfile.photoUrl),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            memberUids.forEach { memberUid ->
                if (memberUid != uid) {
                    chatUpdates["unreadCounts.$memberUid"] = FieldValue.increment(1L)
                }
            }
            if (!isGroup && peerSnippet != null && !peerUidForSnippet.isNullOrBlank()) {
                chatUpdates["memberProfiles.$peerUidForSnippet"] = buildSnippet(
                    peerSnippet.displayName,
                    peerSnippet.photoUrl,
                )
            }

            db.runBatch { batch ->
                batch.set(msgRef, msgPayload)
                batch.update(chatRef, chatUpdates)
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    /** Sends a rich chat message (image, video, document, voice, sticker, contact, location, invite). */
    suspend fun sendRichMessage(
        chatId: String,
        memberUids: List<String>,
        isGroup: Boolean,
        myProfile: UserProfile,
        messageType: String,
        captionOrText: String = "",
        mediaBase64: String? = null,
        thumbBase64: String? = null,
        mediaMimeType: String? = null,
        mediaFileName: String? = null,
        mediaSizeBytes: Long = 0L,
        mediaDurationMs: Long = 0L,
        stickerPackId: String? = null,
        stickerId: String? = null,
        stickerEmoji: String? = null,
        contactName: String? = null,
        contactUsername: String? = null,
        latitude: Double? = null,
        longitude: Double? = null,
        locationLabel: String? = null,
        inviteCode: String? = null,
        inviteGroupName: String? = null,
        forwarded: Boolean = false,
        replyTo: ChatMessage? = null,
        replySenderName: String? = null,
        peerSnippet: MemberSnippet? = null,
        peerUidForSnippet: String? = null,
        disappearingDurationSec: Int = 0,
    ): Result<Unit> {
        val path = "chats/$chatId/messages"
        return try {
            val uid = requireUserId()
            require(uid in memberUids) { "You are not a member of this chat." }
            val cleanText = captionOrText.trim().take(2000)

            val chatRef = db.collection("chats").document(chatId)
            val msgRef = chatRef.collection("messages").document()

            val msgPayload = mutableMapOf<String, Any>(
                "memberUids" to memberUids,
                "senderId" to uid,
                "messageType" to messageType,
                "text" to cleanText,
                "status" to MessageStatus.SENT.wireValue,
                "deleted" to false,
                "forwarded" to forwarded,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (mediaBase64 != null) {
                require(mediaBase64.length <= FileSizeLimits.MAX_BASE64_MEDIA_CHARS) {
                    "Media exceeds free Firestore limit (500 KB)."
                }
                msgPayload["mediaBase64"] = mediaBase64
            }
            if (thumbBase64 != null) msgPayload["thumbBase64"] = thumbBase64.take(100_000)
            if (mediaMimeType != null) msgPayload["mediaMimeType"] = mediaMimeType.take(100)
            if (mediaFileName != null) msgPayload["mediaFileName"] = mediaFileName.take(160)
            if (mediaSizeBytes > 0L) msgPayload["mediaSizeBytes"] = mediaSizeBytes.coerceAtMost(400_000L)
            if (mediaDurationMs > 0L) msgPayload["mediaDurationMs"] = mediaDurationMs.coerceAtMost(180_000L)
            if (stickerPackId != null) msgPayload["stickerPackId"] = stickerPackId.take(40)
            if (stickerId != null) msgPayload["stickerId"] = stickerId.take(40)
            if (stickerEmoji != null) msgPayload["stickerEmoji"] = stickerEmoji.take(16)
            if (contactName != null) msgPayload["contactName"] = contactName.take(80)
            if (contactUsername != null) {
                val normalized = contactUsername.trim().lowercase()
                require(Regex("""^huz_[0-9]{7}$""").matches(normalized)) {
                    "Contacts can only be shared by valid username."
                }
                msgPayload["contactUsername"] = normalized
            }
            if (latitude != null && longitude != null) {
                msgPayload["latitude"] = latitude.coerceIn(-90.0, 90.0)
                msgPayload["longitude"] = longitude.coerceIn(-180.0, 180.0)
            }
            if (locationLabel != null) msgPayload["locationLabel"] = locationLabel.take(120)
            if (inviteCode != null) msgPayload["inviteCode"] = inviteCode.take(64)
            if (inviteGroupName != null) msgPayload["inviteGroupName"] = inviteGroupName.take(80)
            if (disappearingDurationSec > 0) {
                msgPayload["expiresAt"] = Timestamp(
                    Date(System.currentTimeMillis() + disappearingDurationSec.toLong() * 1000L)
                )
            }
            if (replyTo != null && replyTo.id.isNotBlank()) {
                msgPayload["replyToMessageId"] = replyTo.id
                val preview = replyTo.previewLabel
                if (preview.isNotBlank()) msgPayload["replyToText"] = preview
                replySenderName?.trim()?.take(80)?.takeIf { it.isNotBlank() }?.let {
                    msgPayload["replyToSenderName"] = it
                }
            }

            val previewText = when (messageType) {
                "image" -> if (cleanText.isNotBlank()) "📷 $cleanText" else "📷 Photo"
                "video" -> if (cleanText.isNotBlank()) "🎥 $cleanText" else "🎥 Video"
                "document" -> "📄 ${mediaFileName?.takeIf { it.isNotBlank() } ?: "Document"}"
                "voice" -> "🎤 Voice message"
                "sticker" -> "${stickerEmoji.orEmpty().ifBlank { "🙂" }} Sticker"
                "contact" -> "👤 ${contactName?.takeIf { it.isNotBlank() } ?: contactUsername.orEmpty()}"
                "location" -> "📍 ${locationLabel?.takeIf { it.isNotBlank() } ?: "Location"}"
                "invite" -> "🔗 Group invite: ${inviteGroupName?.takeIf { it.isNotBlank() } ?: "Huzaifchat group"}"
                else -> cleanText.ifBlank { "Message" }
            }.take(200)

            val chatUpdates = mutableMapOf<String, Any>(
                "lastMessageText" to previewText,
                "lastMessageId" to msgRef.id,
                "lastMessageSenderId" to uid,
                "lastMessageStatus" to MessageStatus.SENT.wireValue,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "unreadCounts.$uid" to 0,
                "typing.$uid" to false,
                "memberProfiles.$uid" to buildSnippet(myProfile.displayName, myProfile.photoUrl),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            memberUids.forEach { memberUid ->
                if (memberUid != uid) {
                    chatUpdates["unreadCounts.$memberUid"] = FieldValue.increment(1L)
                }
            }
            if (!isGroup && peerSnippet != null && !peerUidForSnippet.isNullOrBlank()) {
                chatUpdates["memberProfiles.$peerUidForSnippet"] = buildSnippet(
                    peerSnippet.displayName,
                    peerSnippet.photoUrl,
                )
            }

            db.runBatch { batch ->
                batch.set(msgRef, msgPayload)
                batch.update(chatRef, chatUpdates)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun forwardMessageToChat(
        targetChat: Chat,
        myProfile: UserProfile,
        source: ChatMessage,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in."))
        if (!targetChat.canUserSendMessage(uid)) {
            return Result.failure(IllegalStateException("Only admins can send messages in ${targetChat.groupName.ifBlank { "this group" }}."))
        }
        if (source.deleted || source.isSystemMessage) {
            return Result.failure(IllegalArgumentException("This message cannot be forwarded."))
        }
        return sendRichMessage(
            chatId = targetChat.id,
            memberUids = targetChat.effectiveMemberUids,
            isGroup = targetChat.isGroup,
            myProfile = myProfile,
            messageType = source.messageType,
            captionOrText = source.text,
            mediaBase64 = source.mediaBase64,
            thumbBase64 = source.thumbBase64,
            mediaMimeType = source.mediaMimeType,
            mediaFileName = source.mediaFileName,
            mediaSizeBytes = source.mediaSizeBytes,
            mediaDurationMs = source.mediaDurationMs,
            stickerPackId = source.stickerPackId,
            stickerId = source.stickerId,
            stickerEmoji = source.stickerEmoji,
            contactName = source.contactName,
            contactUsername = source.contactUsername,
            latitude = source.latitude,
            longitude = source.longitude,
            locationLabel = source.locationLabel,
            inviteCode = source.inviteCode,
            inviteGroupName = source.inviteGroupName,
            forwarded = true,
            disappearingDurationSec = targetChat.disappearingDurationSec,
        )
    }

    /** Posts a centered system audit message inside a group chat (best-effort; logs errors). */
    suspend fun sendSystemMessage(
        chatId: String,
        memberUids: List<String>,
        text: String,
    ) {
        val uid = auth.currentUser?.uid ?: return
        val cleanText = text.trim().take(200)
        if (cleanText.isEmpty()) return
        val safeMembers = (memberUids + uid).distinct().take(50)
        val path = "chats/$chatId/messages"
        try {
            val chatRef = db.collection("chats").document(chatId)
            val msgRef = chatRef.collection("messages").document()
            db.runBatch { batch ->
                batch.set(
                    msgRef,
                    mapOf(
                        "memberUids" to safeMembers,
                        "senderId" to uid,
                        "messageType" to "system",
                        "text" to cleanText,
                        "status" to MessageStatus.SENT.wireValue,
                        "deleted" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                batch.update(
                    chatRef,
                    mapOf(
                        "lastMessageText" to cleanText,
                        "lastMessageId" to msgRef.id,
                        "lastMessageSenderId" to uid,
                        "lastMessageStatus" to MessageStatus.SENT.wireValue,
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
        }
    }

    suspend fun deleteMessage(chatId: String, messageId: String, isLastMessage: Boolean): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            val chatRef = db.collection("chats").document(chatId)
            val msgRef = chatRef.collection("messages").document(messageId)
            db.runBatch { batch ->
                batch.update(
                    msgRef,
                    mapOf(
                        "deleted" to true,
                        "text" to "",
                        "mediaBase64" to FieldValue.delete(),
                        "thumbBase64" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                if (isLastMessage) {
                    batch.update(
                        chatRef,
                        mapOf(
                            "lastMessageText" to "This message was deleted",
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteMessageForMe(chatId: String, messageId: String): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            val uid = requireUserId()
            db.collection("chats").document(chatId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        "deletedForUids" to FieldValue.arrayUnion(uid),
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

    suspend fun toggleReaction(
        chatId: String,
        messageId: String,
        emoji: String,
        currentEmojiForMe: String?,
    ): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            val uid = requireUserId()
            val cleanEmoji = emoji.trim().take(16)
            require(cleanEmoji.isNotEmpty()) { "Invalid reaction." }
            val nextValue: Any = if (currentEmojiForMe == cleanEmoji) {
                FieldValue.delete()
            } else {
                cleanEmoji
            }
            db.collection("chats").document(chatId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        "reactions.$uid" to nextValue,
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

    suspend fun createGroupChat(
        myProfile: UserProfile,
        groupName: String,
        groupIconKey: String,
        initialMembers: List<UserProfile>,
        groupDescription: String = "",
        groupPhotoBase64: String? = null,
    ): Result<String> {
        var path = "chats"
        return try {
            val uid = requireUserId()
            val cleanName = groupName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Group name cannot be empty." }
            val cleanIcon = groupIconKey.trim().take(40).ifBlank { "teal_groups" }
            val cleanDesc = groupDescription.trim().take(300)

            val uniqueMembers = LinkedHashMap<String, UserProfile>()
            uniqueMembers[uid] = myProfile
            initialMembers.forEach { member ->
                val mUid = member.userId.ifBlank { member.id }
                if (mUid.isNotBlank() && uniqueMembers.size < 50) {
                    uniqueMembers[mUid] = member
                }
            }
            val memberUids = uniqueMembers.keys.toList()
            val memberProfiles = uniqueMembers.mapValues { (_, profile) ->
                buildSnippet(profile.displayName, profile.photoUrl)
            }
            val unreadCounts = memberUids.associateWith { 0L }
            val typing = memberUids.associateWith { false }

            val chatId = "grp_" + UUID.randomUUID().toString().replace("-", "").take(20)
            val inviteCode = generateInviteCode()
            val chatRef = db.collection("chats").document(chatId)
            path = chatRef.path
            val joinedAtMap = memberUids.associateWith { FieldValue.serverTimestamp() }
            val createdMsgText = "${sanitizeName(myProfile.displayName)} created this group"
            val payload = mutableMapOf<String, Any>(
                "type" to "group",
                "ownerId" to uid,
                "groupName" to cleanName,
                "groupIconKey" to cleanIcon,
                "groupDescription" to cleanDesc,
                "onlyAdminsCanSend" to false,
                "whoCanAddMembers" to "admins",
                "requireAdminApproval" to false,
                "newMembersSeeHistory" to true,
                "whoCanEditSettings" to "admins",
                "disappearingDurationSec" to 0,
                "inviteCode" to inviteCode,
                "adminUids" to listOf(uid),
                "mutedUids" to emptyList<String>(),
                "mediaHiddenUids" to emptyList<String>(),
                "memberUids" to memberUids,
                "memberJoinedAt" to joinedAtMap,
                "memberProfiles" to memberProfiles,
                "lastMessageText" to createdMsgText,
                "lastMessageId" to "",
                "lastMessageSenderId" to uid,
                "lastMessageStatus" to "",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "unreadCounts" to unreadCounts,
                "typing" to typing,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!groupPhotoBase64.isNullOrBlank()) {
                require(groupPhotoBase64.length <= ImageEncoder.MAX_AVATAR_BASE64_CHARS) {
                    "Group photo is too large (must be under 100 KB). Please pick another photo."
                }
                payload["groupPhotoBase64"] = groupPhotoBase64
            }
            chatRef.set(payload).await()
            try {
                db.collection("group_invites").document(inviteCode).set(
                    mapOf(
                        "chatId" to chatId,
                        "groupName" to cleanName,
                        "groupIconKey" to cleanIcon,
                        "requireAdminApproval" to false,
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, "group_invites/$inviteCode", auth)
            }
            sendSystemMessage(chatId, memberUids, createdMsgText)
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun updateGroupInfo(
        chatId: String,
        groupName: String,
        groupIconKey: String,
        groupDescription: String? = null,
        groupPhotoBase64: String? = null,
        clearGroupPhoto: Boolean = false,
        onlyAdminsCanSend: Boolean? = null,
    ): Result<Unit> {
        val path = "chats/$chatId"
        return try {
            requireUserId()
            val cleanName = groupName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Group name cannot be empty." }
            val cleanIcon = groupIconKey.trim().take(40).ifBlank { "teal_groups" }
            val updates = mutableMapOf<String, Any>(
                "groupName" to cleanName,
                "groupIconKey" to cleanIcon,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (groupDescription != null) {
                updates["groupDescription"] = groupDescription.trim().take(300)
            }
            when {
                clearGroupPhoto -> updates["groupPhotoBase64"] = FieldValue.delete()
                !groupPhotoBase64.isNullOrBlank() -> {
                    require(groupPhotoBase64.length <= ImageEncoder.MAX_AVATAR_BASE64_CHARS) {
                        "Group photo is too large (must be under 100 KB). Please pick another photo."
                    }
                    updates["groupPhotoBase64"] = groupPhotoBase64
                }
            }
            if (onlyAdminsCanSend != null) {
                updates["onlyAdminsCanSend"] = onlyAdminsCanSend
            }
            db.collection("chats").document(chatId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun setGroupOnlyAdminsCanSend(chatId: String, enabled: Boolean): Result<Unit> {
        val path = "chats/$chatId"
        return try {
            requireUserId()
            db.collection("chats").document(chatId)
                .update(
                    mapOf(
                        "onlyAdminsCanSend" to enabled,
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

    suspend fun setChatMuted(chatId: String, muted: Boolean): Result<Unit> {
        val path = "chats/$chatId"
        return try {
            val uid = requireUserId()
            val op = if (muted) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid)
            db.collection("chats").document(chatId)
                .update(
                    mapOf(
                        "mutedUids" to op,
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

    suspend fun addGroupMember(chatId: String, memberProfile: UserProfile): Result<Unit> {
        val path = "chats/$chatId"
        return try {
            requireUserId()
            val targetUid = memberProfile.userId.ifBlank { memberProfile.id }
            require(targetUid.isNotBlank()) { "Invalid member." }
            db.collection("chats").document(chatId)
                .update(
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(targetUid),
                        "memberProfiles.$targetUid" to buildSnippet(memberProfile.displayName, memberProfile.photoUrl),
                        "unreadCounts.$targetUid" to 0L,
                        "typing.$targetUid" to false,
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

    suspend fun removeGroupMember(chatId: String, targetUid: String): Result<Unit> {
        val path = "chats/$chatId"
        return try {
            requireUserId()
            require(targetUid.isNotBlank()) { "Invalid member." }
            db.collection("chats").document(chatId)
                .update(
                    mapOf(
                        "memberUids" to FieldValue.arrayRemove(targetUid),
                        "adminUids" to FieldValue.arrayRemove(targetUid),
                        "mutedUids" to FieldValue.arrayRemove(targetUid),
                        "memberProfiles.$targetUid" to FieldValue.delete(),
                        "unreadCounts.$targetUid" to FieldValue.delete(),
                        "typing.$targetUid" to FieldValue.delete(),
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

    suspend fun setGroupAdmin(chatId: String, targetUid: String, makeAdmin: Boolean): Result<Unit> {
        val path = "chats/$chatId"
        return try {
            requireUserId()
            require(targetUid.isNotBlank()) { "Invalid member." }
            val op = if (makeAdmin) FieldValue.arrayUnion(targetUid) else FieldValue.arrayRemove(targetUid)
            db.collection("chats").document(chatId)
                .update(
                    mapOf(
                        "adminUids" to op,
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

    suspend fun leaveGroup(chatId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        return removeGroupMember(chatId, uid)
    }

    fun observeStatuses(userId: String): Flow<List<StatusUpdate>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user status query." }
        val path = "statuses"
        emitAll(
            db.collection("statuses")
                .whereArrayContains("allowedViewerUids", uid)
                .snapshots()
                .map { snapshot ->
                    val now = System.currentTimeMillis()
                    snapshot.toObjects(
                        StatusUpdate::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .filter { !it.isExpired(now) }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path, auth)
                    }
                    throw error
                }
        )
    }

    suspend fun postTextStatus(
        myProfile: UserProfile,
        text: String,
        bgColorHex: String,
        fontStyle: String,
        contactUids: Set<String>,
        privacySettings: StatusPrivacySettings = StatusPrivacySettings(),
    ): Result<Unit> {
        var path = "statuses"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(500)
            require(cleanText.isNotEmpty()) { "Status text cannot be empty." }
            val cleanColor = bgColorHex.takeIf { Regex("^#[0-9A-Fa-f]{6}$").matches(it) } ?: "#0F6967"
            val cleanFont = fontStyle.takeIf { it in setOf("sans", "serif", "mono", "bold", "italic") } ?: "sans"
            val viewers = privacySettings.resolveAllowedViewers(uid, contactUids)
            val expiresAt = Timestamp(Date(System.currentTimeMillis() + STATUS_TTL_MILLIS))

            val ref = db.collection("statuses").document()
            path = ref.path
            val payload = mutableMapOf<String, Any>(
                "authorId" to uid,
                "authorName" to sanitizeName(myProfile.displayName),
                "kind" to "text",
                "text" to cleanText,
                "bgColorHex" to cleanColor,
                "fontStyle" to cleanFont,
                "privacyMode" to privacySettings.parsedMode.wireValue,
                "allowSharing" to privacySettings.allowSharing,
                "allowedViewerUids" to viewers,
                "viewers" to emptyMap<String, Any>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "expiresAt" to expiresAt,
            )
            sanitizePhoto(myProfile.photoUrl)?.let { payload["authorPhotoUrl"] = it }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun postPhotoStatus(
        myProfile: UserProfile,
        caption: String,
        imageBase64: String,
        contactUids: Set<String>,
        privacySettings: StatusPrivacySettings = StatusPrivacySettings(),
    ): Result<Unit> {
        var path = "statuses"
        return try {
            val uid = requireUserId()
            require(imageBase64.length in 10..220_000) { "Photo is invalid or too large." }
            val cleanCaption = caption.trim().take(500)
            val viewers = privacySettings.resolveAllowedViewers(uid, contactUids)
            val expiresAt = Timestamp(Date(System.currentTimeMillis() + STATUS_TTL_MILLIS))

            val ref = db.collection("statuses").document()
            path = ref.path
            val payload = mutableMapOf<String, Any>(
                "authorId" to uid,
                "authorName" to sanitizeName(myProfile.displayName),
                "kind" to "photo",
                "text" to cleanCaption,
                "imageBase64" to imageBase64,
                "privacyMode" to privacySettings.parsedMode.wireValue,
                "allowSharing" to privacySettings.allowSharing,
                "allowedViewerUids" to viewers,
                "viewers" to emptyMap<String, Any>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "expiresAt" to expiresAt,
            )
            sanitizePhoto(myProfile.photoUrl)?.let { payload["authorPhotoUrl"] = it }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun recordStatusView(status: StatusUpdate, myProfile: UserProfile): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (status.id.isBlank() || status.authorId == uid || status.hasViewed(uid) || status.isExpired()) {
            return Result.success(Unit)
        }
        val path = "statuses/${status.id}"
        return try {
            val entry = mutableMapOf<String, Any>(
                "displayName" to sanitizeName(myProfile.displayName),
                "viewedAt" to FieldValue.serverTimestamp(),
            )
            sanitizePhoto(myProfile.photoUrl)?.let { entry["photoUrl"] = it }
            db.collection("statuses").document(status.id)
                .update("viewers.$uid", entry)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun replyToStatus(
        myProfile: UserProfile,
        status: StatusUpdate,
        replyText: String,
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val authorUid = status.authorId
            require(authorUid.isNotBlank() && authorUid != uid) { "Cannot reply to your own status." }
            val cleanReply = replyText.trim()
            require(cleanReply.isNotEmpty()) { "Reply cannot be empty." }

            val authorProfile = getUserProfileOnce(authorUid) ?: UserProfile(
                userId = authorUid,
                displayName = status.authorName.ifBlank { "Contact" },
                photoUrl = status.authorPhotoUrl,
            )
            val chatId = getOrCreateChat(myProfile, authorProfile).getOrThrow()
            val statusPreview = if (status.isPhoto) {
                if (status.text.isNotBlank()) "📷 Status: ${status.text.take(120)}" else "📷 Photo status"
            } else {
                "Status: ${status.text.take(140)}"
            }
            val messageText = "↪ $statusPreview\n$cleanReply".take(2000)
            sendMessage(
                chatId = chatId,
                memberUids = sortedMemberUids(uid, authorUid),
                isGroup = false,
                myProfile = myProfile,
                rawText = messageText,
                peerSnippet = MemberSnippet(authorProfile.displayName, authorProfile.photoUrl),
                peerUidForSnippet = authorUid,
            ).getOrThrow()
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "statuses/${status.id}/reply", auth)
            Result.failure(e)
        }
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> {
        val path = "statuses/$statusId"
        return try {
            requireUserId()
            db.collection("statuses").document(statusId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun setTyping(chatId: String, isTyping: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "chats/$chatId"
        return try {
            db.collection("chats").document(chatId)
                .update(
                    mapOf(
                        "typing.$uid" to isTyping,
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

    suspend fun markChatDelivered(chat: Chat): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (chat.id.isBlank() ||
            chat.lastMessageSenderId.isBlank() ||
            chat.lastMessageSenderId == uid ||
            chat.lastMessageStatus != MessageStatus.SENT.wireValue
        ) {
            return Result.success(Unit)
        }
        val path = "chats/${chat.id}"
        return try {
            db.collection("chats").document(chat.id)
                .update(
                    mapOf(
                        "lastMessageStatus" to MessageStatus.DELIVERED.wireValue,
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

    /**
     * Marks incoming unread messages as read and resets the user's unread count.
     * Decoupled so a single failed receipt update never blocks chat unread reset
     * or hides loaded messages.
     */
    suspend fun markMessagesRead(
        chatId: String,
        chat: Chat?,
        unreadIncomingMessages: List<ChatMessage>,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val chatPath = "chats/$chatId"
        val chatRef = db.collection("chats").document(chatId)
        val toMarkRead = unreadIncomingMessages.filter {
            it.id.isNotBlank() &&
                !it.isSystemMessage &&
                it.senderId != uid &&
                it.parsedStatus != MessageStatus.READ
        }
        val needUnreadReset = chat != null && chat.unreadCountFor(uid) > 0
        val needLastStatusRead = chat != null &&
            chat.lastMessageSenderId.isNotBlank() &&
            chat.lastMessageSenderId != uid &&
            chat.lastMessageStatus != MessageStatus.READ.wireValue &&
            chat.lastMessageStatus.isNotEmpty()
        val needChatReset = needUnreadReset || needLastStatusRead
        if (toMarkRead.isEmpty() && !needChatReset) {
            return Result.success(Unit)
        }

        var firstError: Exception? = null

        // 1. Reset chat-level unread count & lastMessageStatus independently.
        if (needChatReset) {
            try {
                val updates = mutableMapOf<String, Any>(
                    "unreadCounts.$uid" to 0,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (needLastStatusRead) {
                    updates["lastMessageStatus"] = MessageStatus.READ.wireValue
                }
                chatRef.update(updates).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, chatPath, auth)
                firstError = e
            }
        }

        // 2. Advance individual message read receipts (best-effort per batch, fallback per doc on denial).
        toMarkRead.chunked(400).forEach { batchMessages ->
            try {
                db.runBatch { batch ->
                    batchMessages.forEach { msg ->
                        batch.update(
                            chatRef.collection("messages").document(msg.id),
                            mapOf(
                                "status" to MessageStatus.READ.wireValue,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                }.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, "$chatPath/messages (batch)", auth)
                if (firstError == null) firstError = e
            }
        }

        return if (firstError == null) Result.success(Unit) else Result.failure(firstError!!)
    }

    private fun buildSnippet(displayName: String, photoUrl: String?): Map<String, Any> {
        val map = mutableMapOf<String, Any>("displayName" to sanitizeName(displayName))
        val photo = sanitizePhoto(photoUrl)
        if (photo != null) {
            map["photoUrl"] = photo
        }
        return map
    }

    private fun extractFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
