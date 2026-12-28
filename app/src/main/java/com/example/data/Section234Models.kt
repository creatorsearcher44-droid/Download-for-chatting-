package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PrivacyAudience(val wireValue: String, val label: String) {
    EVERYONE("everyone", "Everyone"),
    MY_CONTACTS("my_contacts", "My contacts"),
    CONTACTS_EXCEPT("contacts_except", "My contacts except…"),
    NOBODY("nobody", "Nobody");

    companion object {
        fun fromWire(value: String?): PrivacyAudience =
            entries.firstOrNull { it.wireValue == value } ?: EVERYONE
    }
}

enum class OnlineAudience(val wireValue: String, val label: String) {
    EVERYONE("everyone", "Everyone"),
    SAME_AS_LAST_SEEN("same_as_last_seen", "Same as last seen");

    companion object {
        fun fromWire(value: String?): OnlineAudience =
            entries.firstOrNull { it.wireValue == value } ?: EVERYONE
    }
}

@Keep
@IgnoreExtraProperties
data class AccountPrivacySettings(
    val lastSeenMode: String = PrivacyAudience.EVERYONE.wireValue,
    val lastSeenExceptUids: List<String> = emptyList(),
    val onlineMode: String = OnlineAudience.EVERYONE.wireValue,
    val photoMode: String = PrivacyAudience.EVERYONE.wireValue,
    val photoExceptUids: List<String> = emptyList(),
    val aboutMode: String = PrivacyAudience.EVERYONE.wireValue,
    val aboutExceptUids: List<String> = emptyList(),
    val linksMode: String = PrivacyAudience.EVERYONE.wireValue,
    val linksExceptUids: List<String> = emptyList(),
    val groupsMode: String = PrivacyAudience.EVERYONE.wireValue,
    val groupsExceptUids: List<String> = emptyList(),
    val callsMode: String = PrivacyAudience.EVERYONE.wireValue,
    val callsExceptUids: List<String> = emptyList(),
    val readReceiptsEnabled: Boolean = true,
    val defaultDisappearingSec: Int = 0,
    val disableLinkPreviews: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedLastSeen get() = PrivacyAudience.fromWire(lastSeenMode)
    val parsedOnline get() = OnlineAudience.fromWire(onlineMode)
    val parsedPhoto get() = PrivacyAudience.fromWire(photoMode)
    val parsedAbout get() = PrivacyAudience.fromWire(aboutMode)
    val parsedLinks get() = PrivacyAudience.fromWire(linksMode)
    val parsedGroups get() = PrivacyAudience.fromWire(groupsMode)
    val parsedCalls get() = PrivacyAudience.fromWire(callsMode)

    fun summaryFor(mode: PrivacyAudience, exceptCount: Int): String = when (mode) {
        PrivacyAudience.CONTACTS_EXCEPT -> if (exceptCount == 1) "1 contact excluded" else "$exceptCount contacts excluded"
        else -> mode.label
    }
}

@Keep
@IgnoreExtraProperties
data class PrivacyLockSettings(
    val appLockEnabled: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val pinHint: String = "",
    val lockedChatIds: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val hasPin: Boolean get() = pinHash.length == 64 && pinSalt.length == 32
    fun verifyPin(rawPin: String): Boolean {
        if (!hasPin) return false
        return PinCrypto.hashPin(rawPin.trim(), pinSalt) == pinHash
    }
}

data class ChatPrefState(
    val clearedAtMillis: Long = 0L,
    val deletedAtMillis: Long = 0L,
    val archived: Boolean = false,
)

@Keep
@IgnoreExtraProperties
data class ChatBackupMeta(
    @DocumentId val id: String = "",
    val payloadJson: String = "",
    val chatCount: Int = 0,
    val listCount: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BroadcastList(
    @DocumentId val id: String = "",
    val name: String = "",
    val recipientUids: List<String> = emptyList(),
    val lastMessageText: String = "",
    val lastSentAt: Timestamp? = null,
    val sentCount: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatEvent(
    @DocumentId val id: String = "",
    val creatorId: String = "",
    val chatId: String = "",
    val title: String = "",
    val description: String = "",
    val location: String = "",
    val eventTimeMillis: Long = 0L,
    val memberUids: List<String> = emptyList(),
    val rsvps: Map<String, String> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun countFor(status: String): Int = rsvps.values.count { it == status }
}

enum class FontSizeOption(val wireValue: String, val label: String, val bodySp: Float) {
    SMALL("small", "Small", 13.5f),
    MEDIUM("medium", "Medium", 15.5f),
    LARGE("large", "Large", 18f);

    companion object {
        fun fromWire(value: String?): FontSizeOption =
            entries.firstOrNull { it.wireValue == value } ?: MEDIUM
    }
}

enum class AppAccentPalette(
    val key: String,
    val label: String,
    val primaryLightHex: Long,
    val primaryDarkHex: Long,
    val containerLightHex: Long,
    val containerDarkHex: Long,
) {
    TEAL("teal", "Classic Teal", 0xFF0F6967, 0xFF5DD8CF, 0xFFD9F2EE, 0xFF0E4D4B),
    OCEAN("ocean", "Ocean Blue", 0xFF1D4ED8, 0xFF93C5FD, 0xFFDBEAFE, 0xFF1E3A8A),
    EMERALD("emerald", "Forest Emerald", 0xFF047857, 0xFF6EE7B7, 0xFFD1FAE5, 0xFF065F46),
    CORAL("coral", "Warm Coral", 0xFFC2410C, 0xFFFDBA74, 0xFFFFEDD5, 0xFF7C2D12),
    PLUM("plum", "Violet Plum", 0xFF6D28D9, 0xFFC4B5FD, 0xFFEDE9FE, 0xFF4C1D95),
    SLATE("slate", "Midnight Slate", 0xFF334155, 0xFFCBD5E1, 0xFFE2E8F0, 0xFF1E293B);

    companion object {
        fun fromKey(key: String?): AppAccentPalette =
            entries.firstOrNull { it.key == key } ?: TEAL
    }
}

enum class AppIconDesign(
    val key: String,
    val label: String,
    val subtitle: String,
    val bgHex: Long,
    val fgHex: Long,
) {
    CLASSIC("classic", "Classic Teal", "Original Huzaifchat badge", 0xFF0F6967, 0xFFFFFFFF),
    AURORA("aurora", "Midnight Slate", "Deep matte graphite mark", 0xFF1E293B, 0xFF5DD8CF),
    CORAL("coral", "Coral Dawn", "Warm terracotta pulse", 0xFFC2410C, 0xFFFFFFFF),
    EMERALD("emerald", "Forest Leaf", "Fresh botanical green", 0xFF047857, 0xFFECFDF5);

    companion object {
        fun fromKey(key: String?): AppIconDesign =
            entries.firstOrNull { it.key == key } ?: CLASSIC
    }
}

data class ChatUiSettings(
    val enterIsSend: Boolean = false,
    val mediaVisibility: Boolean = true,
    val fontSize: FontSizeOption = FontSizeOption.MEDIUM,
    val defaultReactions: List<String> = QuickReactionEmojis,
    val defaultChatTheme: String = "default",
    val appAccent: AppAccentPalette = AppAccentPalette.TEAL,
    val appIcon: AppIconDesign = AppIconDesign.CLASSIC,
    val keepChatsArchived: Boolean = true,
)

val AvailableDefaultReactions: List<String> = listOf(
    "👍", "❤️", "😂", "😮", "😢", "🙏", "🔥", "🎉", "👏", "🤝", "💯", "✨",
)
