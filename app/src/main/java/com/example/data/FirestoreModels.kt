package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val photoBase64: String? = null,
    val shortNote: String = "",
    val about: String = "",
    val online: Boolean = false,
    @ServerTimestamp val lastSeen: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AccountSecuritySettings(
    val twoStepEnabled: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val pinHint: String = "",
    val securityNotificationsEnabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun verifyPin(rawPin: String): Boolean {
        if (!twoStepEnabled || pinHash.isBlank() || pinSalt.isBlank()) return false
        return PinCrypto.hashPin(rawPin.trim(), pinSalt) == pinHash
    }
}

@Keep
@IgnoreExtraProperties
data class SecurityEvent(
    @DocumentId val id: String = "",
    val type: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

object PinCrypto {
    private val HEX = "0123456789abcdef".toCharArray()

    fun generateSalt(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytesToHex(bytes)
    }

    fun hashPin(pin: String, saltHex: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$saltHex:$pin:huzaifchat_v1".toByteArray(Charsets.UTF_8)
        return bytesToHex(digest.digest(input))
    }

    fun isValidSixDigitPin(pin: String): Boolean =
        pin.length == 6 && pin.all { it.isDigit() }

    private fun bytesToHex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            append(HEX[v ushr 4])
            append(HEX[v and 0x0F])
        }
    }
}

val ShortNotePresets: List<String> = listOf(
    "Available",
    "At work",
    "Busy right now",
    "Coffee break",
    "Studying",
    "Traveling",
)

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val blockedUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MemberSnippet(
    val displayName: String = "",
    val photoUrl: String? = null,
)

@Keep
@IgnoreExtraProperties
data class JoinRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val photoUrl: String? = null,
    val requestedBy: String = "",
    val source: String = "invite_link",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GroupInvite(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val groupName: String = "",
    val groupIconKey: String = "teal_groups",
    val requireAdminApproval: Boolean = false,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

enum class DisappearingOption(val seconds: Int, val label: String, val shortLabel: String) {
    OFF(0, "Off", "Off"),
    DAY_1(86400, "24 hours", "24h"),
    DAYS_7(604800, "7 days", "7d"),
    DAYS_90(7776000, "90 days", "90d");

    companion object {
        fun fromSeconds(sec: Int): DisappearingOption =
            entries.firstOrNull { it.seconds == sec } ?: OFF
    }
}

val GroupReportReasons: List<String> = listOf(
    "Spam or scams",
    "Harassment or hate speech",
    "Unwanted or harmful content",
    "Impersonation",
    "Other",
)

@Keep
@IgnoreExtraProperties
data class Chat(
    @DocumentId val id: String = "",
    val type: String = "direct",
    val ownerId: String = "",
    val groupName: String = "",
    val groupIconKey: String = "teal_groups",
    val groupDescription: String = "",
    val groupPhotoBase64: String? = null,
    val onlyAdminsCanSend: Boolean = false,
    val whoCanAddMembers: String = "admins",
    val requireAdminApproval: Boolean = false,
    val newMembersSeeHistory: Boolean = true,
    val whoCanEditSettings: String = "admins",
    val disappearingDurationSec: Int = 0,
    val inviteCode: String = "",
    val adminUids: List<String> = emptyList(),
    val mutedUids: List<String> = emptyList(),
    val mediaHiddenUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val members: List<String> = emptyList(), // legacy read fallback
    val memberJoinedAt: Map<String, Timestamp?> = emptyMap(),
    val memberProfiles: Map<String, Map<String, Any?>> = emptyMap(),
    val lastMessageText: String = "",
    val lastMessageId: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageStatus: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val unreadCounts: Map<String, Long> = emptyMap(),
    val typing: Map<String, Boolean> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val isGroup: Boolean
        get() = type == "group" || id.startsWith("grp_")

    val effectiveMemberUids: List<String>
        get() = if (memberUids.isNotEmpty()) memberUids else members

    /** Explicit ownerId, falling back to first admin for legacy groups. */
    val effectiveOwnerId: String
        get() = when {
            !isGroup -> ""
            ownerId.isNotBlank() -> ownerId
            adminUids.isNotEmpty() -> adminUids.first()
            else -> effectiveMemberUids.firstOrNull().orEmpty()
        }

    fun isOwner(uid: String): Boolean = isGroup && uid.isNotBlank() && effectiveOwnerId == uid

    fun isAdmin(uid: String): Boolean = isGroup && (isOwner(uid) || uid in adminUids)

    fun isMutedFor(uid: String): Boolean = uid in mutedUids

    fun isMediaHiddenFor(uid: String): Boolean = uid in mediaHiddenUids

    fun canUserSendMessage(uid: String): Boolean =
        !isGroup || !onlyAdminsCanSend || isAdmin(uid)

    fun canUserAddMembers(uid: String): Boolean =
        isGroup && (isAdmin(uid) || whoCanAddMembers == "everyone")

    fun canUserEditSettings(uid: String): Boolean =
        isGroup && (isAdmin(uid) || whoCanEditSettings == "everyone")

    fun roleLabel(uid: String): String? = when {
        !isGroup -> null
        isOwner(uid) -> "Owner"
        isAdmin(uid) -> "Group Admin"
        else -> null
    }

    fun disappearingOption(): DisappearingOption = DisappearingOption.fromSeconds(disappearingDurationSec)

    fun otherMemberUid(currentUid: String): String =
        if (isGroup) "" else effectiveMemberUids.firstOrNull { it != currentUid }.orEmpty()

    fun snippetFor(uid: String): MemberSnippet {
        val raw = memberProfiles[uid] ?: return MemberSnippet(displayName = "Huzaifchat User")
        val name = (raw["displayName"] as? String)?.takeIf { it.isNotBlank() } ?: "Huzaifchat User"
        val photo = raw["photoUrl"] as? String
        return MemberSnippet(displayName = name, photoUrl = photo)
    }

    fun displayTitleFor(currentUid: String, peerProfiles: Map<String, UserProfile>): String {
        if (isGroup) return groupName.ifBlank { "Group Chat" }
        val peerUid = otherMemberUid(currentUid)
        return peerProfiles[peerUid]?.displayName ?: snippetFor(peerUid).displayName
    }

    fun unreadCountFor(uid: String): Int =
        ((unreadCounts[uid] as? Number)?.toInt() ?: 0).coerceAtLeast(0)

    fun isOtherTyping(currentUid: String): Boolean {
        if (isGroup) return effectiveMemberUids.any { it != currentUid && typing[it] == true }
        val otherUid = otherMemberUid(currentUid)
        return otherUid.isNotBlank() && typing[otherUid] == true
    }

    fun typingMemberNames(currentUid: String, peerProfiles: Map<String, UserProfile>): List<String> =
        effectiveMemberUids
            .filter { it != currentUid && typing[it] == true }
            .map { uid ->
                val fullName = peerProfiles[uid]?.displayName ?: snippetFor(uid).displayName
                fullName.substringBefore(" ").ifBlank { fullName }
            }
}

enum class MessageStatus(val wireValue: String) {
    SENT("sent"),
    DELIVERED("delivered"),
    READ("read");

    companion object {
        fun fromWire(raw: String?): MessageStatus =
            entries.firstOrNull { it.wireValue == raw } ?: SENT
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val senderId: String = "",
    val messageType: String = "text",
    val text: String = "",
    val status: String = MessageStatus.SENT.wireValue,
    val replyToMessageId: String? = null,
    val replyToText: String? = null,
    val replyToSenderName: String? = null,
    val deleted: Boolean = false,
    val deletedForUids: List<String> = emptyList(),
    val reactions: Map<String, String> = emptyMap(),
    val expiresAt: Timestamp? = null,
    // Rich media & attachment fields (Firestore free fallback, strictly < 500 KB)
    val mediaBase64: String? = null,
    val thumbBase64: String? = null,
    val mediaMimeType: String? = null,
    val mediaFileName: String? = null,
    val mediaSizeBytes: Long = 0L,
    val mediaDurationMs: Long = 0L,
    // Stickers
    val stickerPackId: String? = null,
    val stickerId: String? = null,
    val stickerEmoji: String? = null,
    // Shared contact (username only — never email)
    val contactName: String? = null,
    val contactUsername: String? = null,
    // Location share
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationLabel: String? = null,
    // Group invite card
    val inviteCode: String? = null,
    val inviteGroupName: String? = null,
    // Forwarding badge
    val forwarded: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedStatus: MessageStatus
        get() = MessageStatus.fromWire(status)

    val isSystemMessage: Boolean
        get() = messageType == "system"

    val isRichMessage: Boolean
        get() = messageType != "text" && messageType != "system"

    val previewLabel: String
        get() = when {
            deleted -> "This message was deleted"
            messageType == "image" -> if (text.isNotBlank()) "📷 $text" else "📷 Photo"
            messageType == "video" -> if (text.isNotBlank()) "🎥 $text" else "🎥 Video"
            messageType == "document" -> "📄 ${mediaFileName?.takeIf { it.isNotBlank() } ?: "Document"}"
            messageType == "voice" -> "🎤 Voice message"
            messageType == "sticker" -> "${stickerEmoji.orEmpty().ifBlank { "🙂" }} Sticker"
            messageType == "contact" -> "👤 ${contactName?.takeIf { it.isNotBlank() } ?: contactUsername.orEmpty()}"
            messageType == "location" -> "📍 ${locationLabel?.takeIf { it.isNotBlank() } ?: "Location"}"
            messageType == "invite" -> "🔗 Group invite: ${inviteGroupName?.takeIf { it.isNotBlank() } ?: "Huzaifchat group"}"
            else -> text
        }.take(200)

    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val exp = expiresAt?.toDate()?.time ?: return false
        return nowMillis >= exp
    }

    fun isHiddenFor(uid: String): Boolean = uid in deletedForUids

    fun myReaction(uid: String): String? = reactions[uid]?.takeIf { it.isNotBlank() }

    /** Returns emoji -> count ordered by count descending, then emoji. */
    fun reactionCounts(): List<Pair<String, Int>> {
        if (reactions.isEmpty()) return emptyList()
        return reactions.values
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }
    }
}

data class StatusViewerEntry(
    val userId: String,
    val displayName: String,
    val photoUrl: String?,
    val viewedAt: Timestamp?,
)

@Keep
@IgnoreExtraProperties
data class StatusUpdate(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorPhotoUrl: String? = null,
    val kind: String = "text",
    val text: String = "",
    val bgColorHex: String = "#0F6967",
    val fontStyle: String = "sans",
    val imageBase64: String? = null,
    val privacyMode: String = StatusPrivacyMode.MY_CONTACTS.wireValue,
    val allowSharing: Boolean = true,
    val allowedViewerUids: List<String> = emptyList(),
    val viewers: Map<String, Map<String, Any?>> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    val expiresAt: Timestamp? = null,
) {
    val isPhoto: Boolean
        get() = kind == "photo" && !imageBase64.isNullOrBlank()

    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val exp = expiresAt?.toDate()?.time ?: return false
        return nowMillis >= exp
    }

    fun viewerEntries(): List<StatusViewerEntry> =
        viewers.entries
            .filter { (uid, _) -> uid != authorId }
            .map { (uid, data) ->
                StatusViewerEntry(
                    userId = uid,
                    displayName = (data["displayName"] as? String)?.takeIf { it.isNotBlank() } ?: "Contact",
                    photoUrl = data["photoUrl"] as? String,
                    viewedAt = data["viewedAt"] as? Timestamp,
                )
            }
            .sortedByDescending { it.viewedAt?.toDate()?.time ?: 0L }

    fun hasViewed(uid: String): Boolean = uid == authorId || viewers.containsKey(uid)
}

enum class StatusPrivacyMode(val wireValue: String, val label: String, val subtitle: String) {
    MY_CONTACTS("my_contacts", "My contacts", "Everyone you have chatted with"),
    CONTACTS_EXCEPT("contacts_except", "My contacts except…", "Share with contacts excluding selected people"),
    ONLY_SHARE_WITH("only_share_with", "Only share with…", "Share strictly with selected contacts"),
    CLOSE_FRIENDS("close_friends", "Close friends", "Share strictly with your close friends list");

    companion object {
        fun fromWire(raw: String?): StatusPrivacyMode =
            entries.firstOrNull { it.wireValue == raw } ?: MY_CONTACTS
    }
}

@Keep
@IgnoreExtraProperties
data class StatusPrivacySettings(
    val mode: String = StatusPrivacyMode.MY_CONTACTS.wireValue,
    val exceptUids: List<String> = emptyList(),
    val onlyShareWithUids: List<String> = emptyList(),
    val closeFriendsUids: List<String> = emptyList(),
    val allowSharing: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedMode: StatusPrivacyMode
        get() = StatusPrivacyMode.fromWire(mode)

    fun resolveAllowedViewers(authorId: String, contactUids: Set<String>): List<String> {
        val cleanContacts = contactUids.filter { it.isNotBlank() && it != authorId }.toSet()
        val chosen = when (parsedMode) {
            StatusPrivacyMode.MY_CONTACTS -> cleanContacts
            StatusPrivacyMode.CONTACTS_EXCEPT -> cleanContacts - exceptUids.toSet()
            StatusPrivacyMode.ONLY_SHARE_WITH -> cleanContacts.intersect(onlyShareWithUids.toSet())
            StatusPrivacyMode.CLOSE_FRIENDS -> cleanContacts.intersect(closeFriendsUids.toSet())
        }
        return (listOf(authorId) + chosen).distinct().take(100)
    }
}

@Keep
@IgnoreExtraProperties
data class StarredMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val messageId: String = "",
    val chatTitle: String = "",
    val senderName: String = "",
    val text: String = "",
    val isGroup: Boolean = false,
    val peerUid: String = "",
    val messageCreatedAt: Timestamp? = null,
    @ServerTimestamp val starredAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatList(
    @DocumentId val id: String = "",
    val name: String = "",
    val chatIds: List<String> = emptyList(),
    val isPreset: Boolean = false,
    val presetKey: String = "custom",
    val iconKey: String = "list",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Channel(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val name: String = "",
    val nameLower: String = "",
    val description: String = "",
    val iconKey: String = "teal_groups",
    val photoBase64: String? = null,
    val followerCount: Long = 0L,
    val lastPostText: String = "",
    val lastPostAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val effectiveId: String get() = channelId.ifBlank { id }
}

@Keep
@IgnoreExtraProperties
data class ChannelPost(
    @DocumentId val id: String = "",
    val channelName: String = "",
    val text: String = "",
    val imageBase64: String? = null,
    val reactionCounts: Map<String, Long> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val hasPhoto: Boolean get() = !imageBase64.isNullOrBlank()
    fun sortedReactions(): List<Pair<String, Long>> =
        reactionCounts.entries
            .filter { it.key.isNotBlank() && it.value > 0L }
            .sortedByDescending { it.value }
            .map { it.key to it.value }
}

@Keep
@IgnoreExtraProperties
data class FollowedChannel(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val name: String = "",
    val iconKey: String = "teal_groups",
    @ServerTimestamp val followedAt: Timestamp? = null,
)

data class ChatThemePreset(
    val key: String,
    val label: String,
    val outgoingLightHex: Long,
    val outgoingDarkHex: Long,
    val canvasLightHex: Long,
    val canvasDarkHex: Long,
    val accentHex: Long,
)

val ChatThemePresets: List<ChatThemePreset> = listOf(
    ChatThemePreset("default", "Classic Teal", 0xFFD9F2EE, 0xFF0E4D4B, 0xFFEFF4F3, 0xFF0D1414, 0xFF0F6967),
    ChatThemePreset("ocean", "Ocean Blue", 0xFFD8ECFF, 0xFF143D66, 0xFFEEF3FA, 0xFF0E141C, 0xFF2563EB),
    ChatThemePreset("coral", "Rose Coral", 0xFFFFE3DC, 0xFF5D2A24, 0xFFFBF1EE, 0xFF1A1110, 0xFFDC644F),
    ChatThemePreset("forest", "Forest Sage", 0xFFDDF3E4, 0xFF1E4A34, 0xFFEDF5F0, 0xFF0E1712, 0xFF2D6A4F),
    ChatThemePreset("plum", "Violet Plum", 0xFFECE2FF, 0xFF3E2961, 0xFFF4F0FA, 0xFF14101C, 0xFF6D4AFF),
    ChatThemePreset("amber", "Warm Amber", 0xFFFFEFD3, 0xFF583F14, 0xFFFAF5EA, 0xFF18140C, 0xFFC77D1F),
)

data class StatusFontOption(
    val key: String,
    val label: String,
)

val StatusFontOptions: List<StatusFontOption> = listOf(
    StatusFontOption("sans", "Modern"),
    StatusFontOption("serif", "Serif"),
    StatusFontOption("mono", "Mono"),
    StatusFontOption("bold", "Bold"),
    StatusFontOption("italic", "Italic"),
)

data class GroupIconPreset(
    val key: String,
    val label: String,
    val bgHex: Long,
)

val GroupIconPresets: List<GroupIconPreset> = listOf(
    GroupIconPreset("teal_groups", "Teal", 0xFF0F6967),
    GroupIconPreset("coral_spark", "Coral", 0xFFDC644F),
    GroupIconPreset("slate_work", "Slate", 0xFF3E5673),
    GroupIconPreset("amber_star", "Amber", 0xFFC77D1F),
    GroupIconPreset("forest_leaf", "Forest", 0xFF2D6A4F),
    GroupIconPreset("plum_wave", "Plum", 0xFF6B3E6B),
)

val StatusBgPresets: List<String> = listOf(
    "#0F6967",
    "#DC644F",
    "#2F4858",
    "#5E4B8B",
    "#2D6A4F",
    "#A44A3F",
)

val QuickReactionEmojis: List<String> = listOf("❤️", "👍", "😂", "😮", "😢", "🙏")

const val STATUS_TTL_MILLIS: Long = 24L * 60L * 60L * 1000L
const val INVITE_LINK_PREFIX = "huzaifchat://join/"
private const val INVITE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"
private val INVITE_CODE_REGEX = Regex("^[a-zA-Z0-9]{12,24}$")

fun generateInviteCode(random: SecureRandom = SecureRandom()): String = buildString(16) {
    repeat(16) { append(INVITE_ALPHABET[random.nextInt(INVITE_ALPHABET.length)]) }
}

fun inviteLinkFor(code: String): String = "$INVITE_LINK_PREFIX$code"

fun parseInviteCode(raw: String): String? {
    val trimmed = raw.trim()
        .removePrefix(INVITE_LINK_PREFIX)
        .removePrefix("https://huzaifchat.app/join/")
        .trim('/')
    return trimmed.takeIf { INVITE_CODE_REGEX.matches(it) }
}

fun formatRelativeAgo(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return "Just now"
    val diffMin = ((System.currentTimeMillis() - date.time) / 60_000L).coerceAtLeast(0L)
    return when {
        diffMin < 1L -> "Just now"
        diffMin < 60L -> "${diffMin}m ago"
        diffMin < 24L * 60L -> "${diffMin / 60L}h ago"
        else -> SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(date)
    }
}

fun formatRemainingTime(expiresAt: Timestamp?): String {
    val exp = expiresAt?.toDate()?.time ?: return "Expires in 24h"
    val remMin = ((exp - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L)
    return when {
        remMin <= 0L -> "Expiring"
        remMin < 60L -> "${remMin}m left"
        else -> "${remMin / 60L}h left"
    }
}

fun sortedMemberUids(uidA: String, uidB: String): List<String> =
    if (uidA < uidB) listOf(uidA, uidB) else listOf(uidB, uidA)

fun chatIdFor(uidA: String, uidB: String): String {
    val sorted = sortedMemberUids(uidA, uidB)
    return "${sorted[0]}_${sorted[1]}"
}

private val USERNAME_REGEX = Regex("^huz_[0-9]{7}$")

fun normalizeUsername(raw: String): String =
    raw.trim().removePrefix("@").lowercase(Locale.US)

fun isValidUsernameFormat(raw: String): Boolean =
    USERNAME_REGEX.matches(normalizeUsername(raw))

fun generateRandomUsername(random: SecureRandom = SecureRandom()): String {
    val digits = random.nextInt(10_000_000)
    return String.format(Locale.US, "huz_%07d", digits)
}

fun sha256EmailLegacy(email: String): String {
    val normalized = email.trim().lowercase(Locale.US)
    val bytes = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
    return buildString(bytes.size * 2) {
        bytes.forEach { byte ->
            val v = byte.toInt() and 0xFF
            append(HEX_CHARS[v ushr 4])
            append(HEX_CHARS[v and 0x0F])
        }
    }
}

private const val HEX_CHARS = "0123456789abcdef"

fun formatTimeOnly(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return ""
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
}

fun formatChatListTime(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return ""
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { time = date }
    return when {
        isSameDay(now, target) ->
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
        isYesterday(now, target) -> "Yesterday"
        now.get(Calendar.WEEK_OF_YEAR) == target.get(Calendar.WEEK_OF_YEAR) &&
            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) ->
            SimpleDateFormat("EEE", Locale.getDefault()).format(date)
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) ->
            SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
        else ->
            SimpleDateFormat("MM/dd/yy", Locale.getDefault()).format(date)
    }
}

fun formatDateHeader(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return "Today"
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { time = date }
    return when {
        isSameDay(now, target) -> "Today"
        isYesterday(now, target) -> "Yesterday"
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) ->
            SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(date)
        else ->
            SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(date)
    }
}

fun formatLastSeen(online: Boolean, lastSeen: Timestamp?): String {
    if (online) {
        val ts = lastSeen?.toDate()?.time
        if (ts == null || System.currentTimeMillis() - ts < 180_000L) {
            return "Online"
        }
    }
    val date: Date = lastSeen?.toDate() ?: return "Offline"
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { time = date }
    val diffMinutes = ((System.currentTimeMillis() - date.time) / 60_000L).coerceAtLeast(0L)
    return when {
        diffMinutes < 1L -> "Last seen just now"
        diffMinutes < 60L -> "Last seen ${diffMinutes}m ago"
        isSameDay(now, target) ->
            "Last seen today at ${SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)}"
        isYesterday(now, target) ->
            "Last seen yesterday at ${SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)}"
        else ->
            "Last seen ${SimpleDateFormat("MMM d 'at' h:mm a", Locale.getDefault()).format(date)}"
    }
}

fun isPeerEffectivelyOnline(online: Boolean, lastSeen: Timestamp?): Boolean {
    if (!online) return false
    val ts = lastSeen?.toDate()?.time ?: return true
    return System.currentTimeMillis() - ts < 180_000L
}

fun isSameDay(ts1: Timestamp?, ts2: Timestamp?): Boolean {
    if (ts1 == null || ts2 == null) return true
    val c1 = Calendar.getInstance().apply { time = ts1.toDate() }
    val c2 = Calendar.getInstance().apply { time = ts2.toDate() }
    return isSameDay(c1, c2)
}

private fun isSameDay(c1: Calendar, c2: Calendar): Boolean =
    c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
        c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)

private fun isYesterday(now: Calendar, target: Calendar): Boolean {
    val yesterday = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    return isSameDay(yesterday, target)
}
