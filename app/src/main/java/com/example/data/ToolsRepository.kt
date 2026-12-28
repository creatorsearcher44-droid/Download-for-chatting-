package com.example.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Handles Section 3 (archive/delete chats per user, backup & restore)
 * and Section 4 (private broadcast lists sending 1:1 messages, member-scoped events with RSVP).
 */
class ToolsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val chatRepository: ChatRepository,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google.")

    private fun extractFe(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    // --- Section 3: Per-User Chat Prefs (archive, clear, delete for me) ---

    fun observeAllChatPrefs(userId: String): Flow<Map<String, ChatPrefState>> = flow {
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
                        doc.id to ChatPrefState(
                            clearedAtMillis = doc.getTimestamp("clearedAt")?.toDate()?.time ?: 0L,
                            deletedAtMillis = doc.getTimestamp("deletedAt")?.toDate()?.time ?: 0L,
                            archived = doc.getBoolean("archived") ?: false,
                        )
                    }
                }
                .catch { error ->
                    val fe = extractFe(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path, auth)
                    }
                    emit(emptyMap())
                }
        )
    }

    suspend fun setChatArchived(chatId: String, archived: Boolean): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("chat_prefs").document(chatId)
            path = ref.path
            ref.set(
                mapOf(
                    "archived" to archived,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
                SetOptions.merge(),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteChatForMe(chatId: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("chat_prefs").document(chatId)
            path = ref.path
            ref.set(
                mapOf(
                    "clearedAt" to FieldValue.serverTimestamp(),
                    "deletedAt" to FieldValue.serverTimestamp(),
                    "archived" to false,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
                SetOptions.merge(),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun clearAllChatsForMe(chatIds: List<String>): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("chat_prefs")
            path = col.path
            chatIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id ->
                    batch.set(
                        col.document(id),
                        mapOf(
                            "clearedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                        SetOptions.merge(),
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteAllChatsForMe(chatIds: List<String>): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("chat_prefs")
            path = col.path
            chatIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id ->
                    batch.set(
                        col.document(id),
                        mapOf(
                            "clearedAt" to FieldValue.serverTimestamp(),
                            "deletedAt" to FieldValue.serverTimestamp(),
                            "archived" to false,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                        SetOptions.merge(),
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    // --- Section 3: Private Cloud Backup & Restore ---

    fun observeLatestBackup(userId: String): Flow<ChatBackupMeta?> = flow {
        val uid = requireUserId()
        if (uid != userId) {
            emit(null)
            return@flow
        }
        val path = "users/$uid/backups/latest"
        emitAll(
            db.collection("users").document(uid).collection("backups").document("latest")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            ChatBackupMeta::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    } else null
                }
                .catch { error ->
                    val fe = extractFe(error)
                    if (fe == null && error is CancellationException) throw error
                    emit(null)
                }
        )
    }

    fun buildBackupJson(
        chats: List<Chat>,
        lists: List<ChatList>,
        archivedIds: Set<String>,
        privacy: AccountPrivacySettings,
    ): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val archivedArr = JSONArray()
        archivedIds.forEach { archivedArr.put(it) }
        root.put("archivedChatIds", archivedArr)

        val listsArr = JSONArray()
        lists.forEach { list ->
            val obj = JSONObject()
            obj.put("id", list.id)
            obj.put("name", list.name)
            obj.put("isPreset", list.isPreset)
            obj.put("presetKey", list.presetKey)
            val idsArr = JSONArray()
            list.chatIds.forEach { idsArr.put(it) }
            obj.put("chatIds", idsArr)
            listsArr.put(obj)
        }
        root.put("chatLists", listsArr)

        val chatsArr = JSONArray()
        chats.take(200).forEach { c ->
            val obj = JSONObject()
            obj.put("id", c.id)
            obj.put("type", c.type)
            obj.put("groupName", c.groupName)
            obj.put("lastMessageText", c.lastMessageText.take(120))
            chatsArr.put(obj)
        }
        root.put("chatsSummary", chatsArr)

        val privObj = JSONObject()
        privObj.put("readReceiptsEnabled", privacy.readReceiptsEnabled)
        privObj.put("defaultDisappearingSec", privacy.defaultDisappearingSec)
        privObj.put("disableLinkPreviews", privacy.disableLinkPreviews)
        root.put("privacy", privObj)

        return root.toString()
    }

    suspend fun createBackup(
        chats: List<Chat>,
        lists: List<ChatList>,
        archivedIds: Set<String>,
        privacy: AccountPrivacySettings,
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val json = buildBackupJson(chats, lists, archivedIds, privacy).take(390_000)
            val ref = db.collection("users").document(uid).collection("backups").document("latest")
            path = ref.path
            ref.set(
                mapOf(
                    "payloadJson" to json,
                    "chatCount" to chats.size.coerceAtMost(1000),
                    "listCount" to lists.size.coerceAtMost(200),
                    "createdAt" to FieldValue.serverTimestamp(),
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

    suspend fun restoreBackup(backup: ChatBackupMeta): Result<Int> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val root = JSONObject(backup.payloadJson)
            var restoredCount = 0

            val listsArr = root.optJSONArray("chatLists") ?: JSONArray()
            val listCol = db.collection("users").document(uid).collection("chat_lists")
            for (i in 0 until listsArr.length().coerceAtMost(50)) {
                val obj = listsArr.getJSONObject(i)
                val listId = obj.optString("id").takeIf { it.isNotBlank() }
                    ?: ("lst_" + UUID.randomUUID().toString().replace("-", "").take(12))
                val name = obj.optString("name").trim().take(40)
                if (name.isEmpty()) continue
                val chatIdsArr = obj.optJSONArray("chatIds") ?: JSONArray()
                val chatIds = buildList {
                    for (j in 0 until chatIdsArr.length().coerceAtMost(100)) {
                        add(chatIdsArr.getString(j))
                    }
                }
                path = listCol.document(listId).path
                listCol.document(listId).set(
                    mapOf(
                        "name" to name,
                        "chatIds" to chatIds,
                        "isPreset" to obj.optBoolean("isPreset", false),
                        "presetKey" to obj.optString("presetKey", "custom").let {
                            if (it in listOf("favorites", "unread", "groups", "custom")) it else "custom"
                        },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                restoredCount++
            }

            val archivedArr = root.optJSONArray("archivedChatIds") ?: JSONArray()
            val prefsCol = db.collection("users").document(uid).collection("chat_prefs")
            for (i in 0 until archivedArr.length().coerceAtMost(200)) {
                val chatId = archivedArr.getString(i).takeIf { it.isNotBlank() } ?: continue
                path = prefsCol.document(chatId).path
                prefsCol.document(chatId).set(
                    mapOf(
                        "archived" to true,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                    SetOptions.merge(),
                ).await()
                restoredCount++
            }
            Result.success(restoredCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    // --- Section 4: Private Preset / Custom Chat Lists ---

    suspend fun ensurePresetChatList(presetKey: String, name: String, iconKey: String): Result<String> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val listId = "preset_$presetKey"
            val ref = db.collection("users").document(uid).collection("chat_lists").document(listId)
            path = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "name" to name.take(40),
                        "chatIds" to emptyList<String>(),
                        "isPreset" to true,
                        "presetKey" to if (presetKey in listOf("favorites", "unread", "groups")) presetKey else "custom",
                        "iconKey" to iconKey.take(40),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(listId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun renameChatList(listId: String, newName: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val clean = newName.trim().take(40)
            require(clean.isNotEmpty()) { "Enter a list name." }
            val ref = db.collection("users").document(uid).collection("chat_lists").document(listId)
            path = ref.path
            ref.update(
                mapOf(
                    "name" to clean,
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

    // --- Section 4: Private Broadcast Lists (sends 1:1 messages; recipients stay hidden) ---

    fun observeBroadcastLists(userId: String): Flow<List<BroadcastList>> = flow {
        val uid = requireUserId()
        if (uid != userId) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/broadcast_lists"
        emitAll(
            db.collection("users").document(uid).collection("broadcast_lists")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        BroadcastList::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fe = extractFe(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path, auth)
                    }
                    emit(emptyList())
                }
        )
    }

    suspend fun saveBroadcastList(
        existing: BroadcastList? = null,
        name: String,
        recipientUids: List<String>,
    ): Result<String> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Enter a broadcast list name." }
            val cleanRecipients = recipientUids.filter { it.isNotBlank() && it != uid }.distinct().take(50)
            require(cleanRecipients.isNotEmpty()) { "Select at least one recipient." }
            val id = existing?.id?.takeIf { it.isNotBlank() }
                ?: ("bc_" + UUID.randomUUID().toString().replace("-", "").take(16))
            val ref = db.collection("users").document(uid).collection("broadcast_lists").document(id)
            path = ref.path
            if (existing == null) {
                ref.set(
                    mapOf(
                        "name" to cleanName,
                        "recipientUids" to cleanRecipients,
                        "sentCount" to 0,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "name" to cleanName,
                        "recipientUids" to cleanRecipients,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteBroadcastList(broadcastId: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("broadcast_lists").document(broadcastId)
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

    suspend fun sendBroadcast(
        list: BroadcastList,
        messageText: String,
        myProfile: UserProfile,
        peerProfiles: Map<String, UserProfile>,
    ): Result<Int> {
        return try {
            val uid = requireUserId()
            val cleanText = messageText.trim().take(2000)
            require(cleanText.isNotEmpty()) { "Write a message to broadcast." }
            var delivered = 0
            for (recipientUid in list.recipientUids.filter { it.isNotBlank() && it != uid }.distinct()) {
                val peer = peerProfiles[recipientUid]
                    ?: UserProfile(userId = recipientUid, displayName = "Huzaifchat User")
                val chatId = chatRepository.getOrCreateChat(myProfile, peer).getOrNull() ?: continue
                val res = chatRepository.sendMessage(
                    chatId = chatId,
                    memberUids = sortedMemberUids(uid, recipientUid),
                    isGroup = false,
                    myProfile = myProfile,
                    rawText = cleanText,
                    peerSnippet = MemberSnippet(displayName = peer.displayName.ifBlank { "Huzaifchat User" }, photoUrl = peer.photoUrl),
                    peerUidForSnippet = recipientUid,
                )
                if (res.isSuccess) delivered++
            }
            db.collection("users").document(uid).collection("broadcast_lists").document(list.id)
                .update(
                    mapOf(
                        "lastMessageText" to cleanText.take(200),
                        "lastSentAt" to FieldValue.serverTimestamp(),
                        "sentCount" to FieldValue.increment(1),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(delivered)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/broadcast_lists/${list.id}", auth)
            Result.failure(e)
        }
    }

    // --- Section 4: Events with RSVP (private to creator & invited members) ---

    fun observeEvents(userId: String): Flow<List<ChatEvent>> = flow {
        val uid = requireUserId()
        if (uid != userId) {
            emit(emptyList())
            return@flow
        }
        val path = "events"
        emitAll(
            db.collection("events")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ChatEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedBy { it.eventTimeMillis }
                }
                .catch { error ->
                    val fe = extractFe(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path, auth)
                    }
                    emit(emptyList())
                }
        )
    }

    suspend fun createEvent(
        title: String,
        description: String,
        location: String,
        eventTimeMillis: Long,
        invitedUids: List<String>,
        chatId: String = "",
    ): Result<String> {
        var path = "events"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Enter an event title." }
            require(eventTimeMillis > 0L) { "Choose a date and time." }
            val members = (listOf(uid) + invitedUids.filter { it.isNotBlank() }).distinct().take(50)
            val eventId = "evt_" + UUID.randomUUID().toString().replace("-", "").take(16)
            val ref = db.collection("events").document(eventId)
            path = ref.path
            ref.set(
                mapOf(
                    "creatorId" to uid,
                    "chatId" to chatId.take(128),
                    "title" to cleanTitle,
                    "description" to description.trim().take(300),
                    "location" to location.trim().take(120),
                    "eventTimeMillis" to eventTimeMillis,
                    "memberUids" to members,
                    "rsvps" to mapOf(uid to "going"),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(eventId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun setEventRsvp(eventId: String, status: String): Result<Unit> {
        var path = "events/$eventId"
        return try {
            val uid = requireUserId()
            require(status in listOf("going", "maybe", "declined")) { "Invalid RSVP status." }
            val ref = db.collection("events").document(eventId)
            path = ref.path
            ref.update(
                mapOf(
                    "rsvps.$uid" to status,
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

    suspend fun deleteEvent(eventId: String): Result<Unit> {
        var path = "events/$eventId"
        return try {
            requireUserId()
            val ref = db.collection("events").document(eventId)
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
}
