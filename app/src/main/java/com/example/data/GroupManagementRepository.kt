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

/**
 * WhatsApp-style group roles, permissions, join requests, invite links,
 * ownership transfer, media visibility, disappearing messages, and reporting.
 * Every operation is strictly enforced in firestore.rules as well as in code.
 */
class GroupManagementRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val chatRepo: ChatRepository,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google.")

    private fun sanitizeName(raw: String?): String =
        raw?.trim()?.take(80)?.takeIf { it.isNotBlank() } ?: "Huzaifchat User"

    private fun buildSnippet(displayName: String, photoUrl: String?): Map<String, Any> {
        val map = mutableMapOf<String, Any>("displayName" to sanitizeName(displayName))
        photoUrl?.trim()?.take(500)?.takeIf { it.isNotBlank() }?.let { map["photoUrl"] = it }
        return map
    }

    private fun extractFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    suspend fun updateGroupInfo(
        chat: Chat,
        actorName: String,
        groupName: String,
        groupIconKey: String,
        groupDescription: String? = null,
        groupPhotoBase64: String? = null,
        clearGroupPhoto: Boolean = false,
    ): Result<Unit> {
        val path = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            require(chat.canUserEditSettings(uid)) { "Only admins can edit group settings." }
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
            db.collection("chats").document(chat.id).update(updates).await()

            // Sync public invite preview metadata best-effort if user is admin & invite exists.
            if (chat.inviteCode.isNotBlank() && chat.isAdmin(uid)) {
                try {
                    db.collection("group_invites").document(chat.inviteCode)
                        .update(
                            mapOf(
                                "groupName" to cleanName,
                                "groupIconKey" to cleanIcon,
                            )
                        ).await()
                } catch (_: Exception) {
                }
            }

            val changedParts = mutableListOf<String>()
            if (cleanName != chat.groupName) changedParts.add("the group name to \"$cleanName\"")
            if (groupDescription != null && groupDescription.trim() != chat.groupDescription.trim()) {
                changedParts.add("the group description")
            }
            if (clearGroupPhoto || !groupPhotoBase64.isNullOrBlank() || cleanIcon != chat.groupIconKey) {
                changedParts.add("the group photo")
            }
            if (changedParts.isNotEmpty()) {
                chatRepo.sendSystemMessage(
                    chatId = chat.id,
                    memberUids = chat.effectiveMemberUids,
                    text = "${sanitizeName(actorName)} changed ${changedParts.joinToString(" and ")}",
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun setDisappearingDuration(
        chat: Chat,
        actorName: String,
        option: DisappearingOption,
    ): Result<Unit> {
        val path = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            require(chat.canUserEditSettings(uid)) { "Only admins can change disappearing messages." }
            db.collection("chats").document(chat.id)
                .update(
                    mapOf(
                        "disappearingDurationSec" to option.seconds,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            val text = if (option == DisappearingOption.OFF) {
                "${sanitizeName(actorName)} turned off disappearing messages"
            } else {
                "${sanitizeName(actorName)} set disappearing messages to ${option.label}"
            }
            chatRepo.sendSystemMessage(chat.id, chat.effectiveMemberUids, text)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun setGroupPermissions(
        chat: Chat,
        actorName: String,
        whoCanAddMembers: String? = null,
        requireAdminApproval: Boolean? = null,
        onlyAdminsCanSend: Boolean? = null,
        newMembersSeeHistory: Boolean? = null,
        whoCanEditSettings: String? = null,
    ): Result<Unit> {
        val path = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            require(chat.isAdmin(uid)) { "Only admins can change group permissions." }
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            val notes = mutableListOf<String>()
            if (whoCanAddMembers != null && whoCanAddMembers in setOf("everyone", "admins")) {
                updates["whoCanAddMembers"] = whoCanAddMembers
                notes.add("who can add members to ${if (whoCanAddMembers == "everyone") "everyone" else "only admins"}")
            }
            if (requireAdminApproval != null) {
                updates["requireAdminApproval"] = requireAdminApproval
                notes.add("admin approval ${if (requireAdminApproval) "on" else "off"}")
            }
            if (onlyAdminsCanSend != null) {
                updates["onlyAdminsCanSend"] = onlyAdminsCanSend
                notes.add("who can send messages to ${if (onlyAdminsCanSend) "only admins" else "everyone"}")
            }
            if (newMembersSeeHistory != null) {
                updates["newMembersSeeHistory"] = newMembersSeeHistory
                notes.add("message history for new members ${if (newMembersSeeHistory) "on" else "off"}")
            }
            if (whoCanEditSettings != null && whoCanEditSettings in setOf("everyone", "admins")) {
                updates["whoCanEditSettings"] = whoCanEditSettings
                notes.add("who can edit settings to ${if (whoCanEditSettings == "everyone") "everyone" else "only admins"}")
            }
            if (updates.size == 1) return Result.success(Unit)
            db.collection("chats").document(chat.id).update(updates).await()

            if (requireAdminApproval != null && chat.inviteCode.isNotBlank()) {
                try {
                    db.collection("group_invites").document(chat.inviteCode)
                        .update("requireAdminApproval", requireAdminApproval)
                        .await()
                } catch (_: Exception) {
                }
            }
            if (notes.isNotEmpty()) {
                chatRepo.sendSystemMessage(
                    chat.id,
                    chat.effectiveMemberUids,
                    "${sanitizeName(actorName)} updated group permissions: ${notes.joinToString(", ")}",
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun setMediaHidden(chatId: String, hidden: Boolean): Result<Unit> {
        val path = "chats/$chatId"
        return try {
            val uid = requireUserId()
            val op = if (hidden) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid)
            db.collection("chats").document(chatId)
                .update(
                    mapOf(
                        "mediaHiddenUids" to op,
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
     * Adds a member directly if allowed, or files a join request when admin approval is ON
     * and the actor is a non-admin member. Returns true if added directly, false if queued for approval.
     */
    suspend fun addOrRequestMember(
        chat: Chat,
        actorName: String,
        targetProfile: UserProfile,
    ): Result<Boolean> {
        val path = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            val targetUid = targetProfile.userId.ifBlank { targetProfile.id }
            require(targetUid.isNotBlank()) { "Invalid member." }
            val existingMembers = chat.effectiveMemberUids
            require(targetUid !in existingMembers) { "${targetProfile.displayName} is already in this group." }
            require(chat.canUserAddMembers(uid)) { "Only admins can add members to this group." }

            if (!chat.isAdmin(uid) && chat.requireAdminApproval) {
                val reqRef = db.collection("chats").document(chat.id)
                    .collection("join_requests").document(targetUid)
                val payload = mutableMapOf<String, Any>(
                    "userId" to targetUid,
                    "displayName" to sanitizeName(targetProfile.displayName),
                    "requestedBy" to uid,
                    "source" to "member_add",
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                if (targetProfile.username.isNotBlank()) payload["username"] = targetProfile.username
                targetProfile.photoUrl?.takeIf { it.isNotBlank() }?.let { payload["photoUrl"] = it.take(500) }
                reqRef.set(payload).await()
                return Result.success(false)
            }

            db.collection("chats").document(chat.id)
                .update(
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(targetUid),
                        "memberProfiles.$targetUid" to buildSnippet(targetProfile.displayName, targetProfile.photoUrl),
                        "memberJoinedAt.$targetUid" to FieldValue.serverTimestamp(),
                        "unreadCounts.$targetUid" to 0L,
                        "typing.$targetUid" to false,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            chatRepo.sendSystemMessage(
                chat.id,
                (existingMembers + targetUid).distinct(),
                "${sanitizeName(actorName)} added ${sanitizeName(targetProfile.displayName)}",
            )
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun removeGroupMember(
        chat: Chat,
        actorName: String,
        targetUid: String,
        targetName: String,
    ): Result<Unit> {
        val path = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            require(targetUid.isNotBlank()) { "Invalid member." }
            require(chat.isAdmin(uid)) { "Only admins can remove members." }
            require(!chat.isOwner(targetUid)) { "The group owner cannot be removed." }

            // Post system message BEFORE removing if we want clean audit, still including remaining members.
            db.collection("chats").document(chat.id)
                .update(
                    mapOf(
                        "memberUids" to FieldValue.arrayRemove(targetUid),
                        "adminUids" to FieldValue.arrayRemove(targetUid),
                        "mutedUids" to FieldValue.arrayRemove(targetUid),
                        "mediaHiddenUids" to FieldValue.arrayRemove(targetUid),
                        "memberProfiles.$targetUid" to FieldValue.delete(),
                        "memberJoinedAt.$targetUid" to FieldValue.delete(),
                        "unreadCounts.$targetUid" to FieldValue.delete(),
                        "typing.$targetUid" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()

            val remaining = chat.effectiveMemberUids.filter { it != targetUid }
            if (remaining.isNotEmpty()) {
                chatRepo.sendSystemMessage(
                    chat.id,
                    remaining,
                    "${sanitizeName(actorName)} removed ${sanitizeName(targetName)}",
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun setGroupAdmin(
        chat: Chat,
        actorName: String,
        targetUid: String,
        targetName: String,
        makeAdmin: Boolean,
    ): Result<Unit> {
        val path = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            require(targetUid.isNotBlank()) { "Invalid member." }
            require(chat.isAdmin(uid)) { "Only admins can manage roles." }
            if (!makeAdmin && chat.isOwner(targetUid)) {
                return Result.failure(IllegalArgumentException("The group owner cannot be demoted."))
            }
            val op = if (makeAdmin) FieldValue.arrayUnion(targetUid) else FieldValue.arrayRemove(targetUid)
            db.collection("chats").document(chat.id)
                .update(
                    mapOf(
                        "adminUids" to op,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            val text = if (makeAdmin) {
                "${sanitizeName(actorName)} promoted ${sanitizeName(targetName)} to Group Admin"
            } else {
                "${sanitizeName(actorName)} dismissed ${sanitizeName(targetName)} as admin"
            }
            chatRepo.sendSystemMessage(chat.id, chat.effectiveMemberUids, text)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun transferOwnership(
        chat: Chat,
        actorName: String,
        newOwnerUid: String,
        newOwnerName: String,
    ): Result<Unit> {
        val path = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            require(chat.isOwner(uid)) { "Only the group owner can transfer ownership." }
            require(newOwnerUid in chat.effectiveMemberUids && newOwnerUid != uid) {
                "Choose another member to receive ownership."
            }
            db.collection("chats").document(chat.id)
                .update(
                    mapOf(
                        "ownerId" to newOwnerUid,
                        "adminUids" to FieldValue.arrayUnion(newOwnerUid),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            chatRepo.sendSystemMessage(
                chat.id,
                chat.effectiveMemberUids,
                "${sanitizeName(actorName)} transferred ownership to ${sanitizeName(newOwnerName)}",
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun leaveGroup(chat: Chat, actorName: String): Result<Unit> {
        val path = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            val members = chat.effectiveMemberUids
            if (chat.isOwner(uid) && members.size > 1) {
                return Result.failure(
                    IllegalStateException("Transfer ownership to another member before exiting.")
                )
            }
            val remaining = members.filter { it != uid }
            if (remaining.isNotEmpty()) {
                // Best-effort system message before losing membership.
                chatRepo.sendSystemMessage(
                    chat.id,
                    members,
                    "${sanitizeName(actorName)} left the group",
                )
            }
            db.collection("chats").document(chat.id)
                .update(
                    mapOf(
                        "memberUids" to FieldValue.arrayRemove(uid),
                        "adminUids" to FieldValue.arrayRemove(uid),
                        "mutedUids" to FieldValue.arrayRemove(uid),
                        "mediaHiddenUids" to FieldValue.arrayRemove(uid),
                        "memberProfiles.$uid" to FieldValue.delete(),
                        "memberJoinedAt.$uid" to FieldValue.delete(),
                        "unreadCounts.$uid" to FieldValue.delete(),
                        "typing.$uid" to FieldValue.delete(),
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

    fun observeJoinRequests(chatId: String): Flow<List<JoinRequest>> = flow {
        requireUserId()
        val path = "chats/$chatId/join_requests"
        emitAll(
            db.collection("chats").document(chatId).collection("join_requests")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        JoinRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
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

    suspend fun approveJoinRequest(
        chat: Chat,
        actorName: String,
        request: JoinRequest,
    ): Result<Unit> {
        val reqUid = request.userId.ifBlank { request.id }
        val path = "chats/${chat.id}/join_requests/$reqUid"
        return try {
            val uid = requireUserId()
            require(chat.isAdmin(uid)) { "Only admins can approve join requests." }
            val chatRef = db.collection("chats").document(chat.id)
            val reqRef = chatRef.collection("join_requests").document(reqUid)
            db.runBatch { batch ->
                batch.update(
                    chatRef,
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(reqUid),
                        "memberProfiles.$reqUid" to buildSnippet(request.displayName, request.photoUrl),
                        "memberJoinedAt.$reqUid" to FieldValue.serverTimestamp(),
                        "unreadCounts.$reqUid" to 0L,
                        "typing.$reqUid" to false,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                batch.delete(reqRef)
            }.await()
            chatRepo.sendSystemMessage(
                chat.id,
                (chat.effectiveMemberUids + reqUid).distinct(),
                "${sanitizeName(actorName)} approved ${sanitizeName(request.displayName)}",
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun rejectJoinRequest(chatId: String, requestUid: String): Result<Unit> {
        val path = "chats/$chatId/join_requests/$requestUid"
        return try {
            requireUserId()
            db.collection("chats").document(chatId)
                .collection("join_requests").document(requestUid)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun ensureInviteCode(chat: Chat): Result<String> {
        val path = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            if (chat.inviteCode.isNotBlank()) return Result.success(chat.inviteCode)
            require(chat.isAdmin(uid)) { "Only admins can create an invite link." }
            val newCode = generateInviteCode()
            val inviteRef = db.collection("group_invites").document(newCode)
            val chatRef = db.collection("chats").document(chat.id)
            chatRef.update(
                mapOf(
                    "inviteCode" to newCode,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            inviteRef.set(
                mapOf(
                    "chatId" to chat.id,
                    "groupName" to chat.groupName.ifBlank { "Group Chat" }.take(80),
                    "groupIconKey" to chat.groupIconKey.ifBlank { "teal_groups" }.take(40),
                    "requireAdminApproval" to chat.requireAdminApproval,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(newCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun resetInviteCode(chat: Chat, actorName: String): Result<String> {
        val path = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            require(chat.isAdmin(uid)) { "Only admins can reset the invite link." }
            val oldCode = chat.inviteCode
            val newCode = generateInviteCode()
            val chatRef = db.collection("chats").document(chat.id)
            chatRef.update(
                mapOf(
                    "inviteCode" to newCode,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            db.collection("group_invites").document(newCode).set(
                mapOf(
                    "chatId" to chat.id,
                    "groupName" to chat.groupName.ifBlank { "Group Chat" }.take(80),
                    "groupIconKey" to chat.groupIconKey.ifBlank { "teal_groups" }.take(40),
                    "requireAdminApproval" to chat.requireAdminApproval,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            if (oldCode.isNotBlank()) {
                try {
                    db.collection("group_invites").document(oldCode).delete().await()
                } catch (_: Exception) {
                }
            }
            chatRepo.sendSystemMessage(
                chat.id,
                chat.effectiveMemberUids,
                "${sanitizeName(actorName)} reset the invite link",
            )
            Result.success(newCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun previewInviteLink(rawLinkOrCode: String): Result<GroupInvite?> {
        val code = parseInviteCode(rawLinkOrCode)
            ?: return Result.failure(IllegalArgumentException("Enter a valid group invite link or code."))
        val path = "group_invites/$code"
        return try {
            requireUserId()
            val snap = db.collection("group_invites").document(code).get().await()
            if (!snap.exists()) return Result.success(null)
            Result.success(
                snap.toObject(
                    GroupInvite::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path, auth)
            Result.failure(e)
        }
    }

    /**
     * Joins a group via invite link or submits a join request when admin approval is required.
     * Returns chatId when joined immediately, or null when a request was submitted for approval.
     */
    suspend fun joinByInvite(
        invite: GroupInvite,
        myProfile: UserProfile,
    ): Result<String?> {
        val path = "chats/${invite.chatId}"
        return try {
            val uid = requireUserId()
            if (invite.requireAdminApproval) {
                val reqRef = db.collection("chats").document(invite.chatId)
                    .collection("join_requests").document(uid)
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to sanitizeName(myProfile.displayName),
                    "requestedBy" to uid,
                    "source" to "invite_link",
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                if (myProfile.username.isNotBlank()) payload["username"] = myProfile.username
                myProfile.photoUrl?.takeIf { it.isNotBlank() }?.let { payload["photoUrl"] = it.take(500) }
                reqRef.set(payload).await()
                return Result.success(null)
            }

            db.collection("chats").document(invite.chatId)
                .update(
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(uid),
                        "memberProfiles.$uid" to buildSnippet(myProfile.displayName, myProfile.photoUrl),
                        "memberJoinedAt.$uid" to FieldValue.serverTimestamp(),
                        "unreadCounts.$uid" to 0L,
                        "typing.$uid" to false,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(invite.chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun reportGroup(
        chatId: String,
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
                "chatId" to chatId,
                "reason" to cleanReason,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            val cleanDetails = details.trim().take(500)
            if (cleanDetails.isNotEmpty()) payload["details"] = cleanDetails
            db.collection("reports").document().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }
}
