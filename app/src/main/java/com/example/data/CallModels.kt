package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CallType(val wireValue: String, val label: String) {
    VOICE("voice", "Voice call"),
    VIDEO("video", "Video call");

    companion object {
        fun fromWire(raw: String?): CallType =
            entries.firstOrNull { it.wireValue == raw } ?: VOICE
    }
}

enum class CallStatus(val wireValue: String) {
    RINGING("ringing"),
    ACCEPTED("accepted"),
    DECLINED("declined"),
    MISSED("missed"),
    BUSY("busy"),
    NO_ANSWER("no_answer"),
    ENDED("ended");

    val isTerminal: Boolean
        get() = this == DECLINED || this == MISSED || this == BUSY || this == NO_ANSWER || this == ENDED

    companion object {
        fun fromWire(raw: String?): CallStatus =
            entries.firstOrNull { it.wireValue == raw } ?: ENDED
    }
}

@Keep
@IgnoreExtraProperties
data class CallRecord(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val calleeId: String = "",
    val participantUids: List<String> = emptyList(),
    val chatId: String = "",
    val callType: String = CallType.VOICE.wireValue,
    val status: String = CallStatus.RINGING.wireValue,
    val callerName: String = "Caller",
    val callerPhotoUrl: String? = null,
    val calleeName: String = "Contact",
    val calleePhotoUrl: String? = null,
    val offerSdp: String? = null,
    val offerType: String? = null,
    val answerSdp: String? = null,
    val answerType: String? = null,
    val durationSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val startedAt: Timestamp? = null,
    val endedAt: Timestamp? = null,
) {
    val parsedType: CallType get() = CallType.fromWire(callType)
    val parsedStatus: CallStatus get() = CallStatus.fromWire(status)
    val isVideo: Boolean get() = parsedType == CallType.VIDEO

    fun isOutgoingFor(uid: String): Boolean = callerId == uid

    fun otherUid(uid: String): String =
        if (callerId == uid) calleeId else callerId

    fun otherName(uid: String): String =
        if (callerId == uid) calleeName.ifBlank { "Contact" } else callerName.ifBlank { "Caller" }

    fun otherPhotoUrl(uid: String): String? =
        if (callerId == uid) calleePhotoUrl else callerPhotoUrl

    fun isMissedFor(uid: String): Boolean =
        !isOutgoingFor(uid) && (parsedStatus == CallStatus.MISSED || parsedStatus == CallStatus.NO_ANSWER)

    fun statusLabelFor(uid: String): String = when (parsedStatus) {
        CallStatus.RINGING -> if (isOutgoingFor(uid)) "Calling…" else "Incoming…"
        CallStatus.ACCEPTED -> "Ongoing"
        CallStatus.DECLINED -> if (isOutgoingFor(uid)) "Declined" else "Declined"
        CallStatus.BUSY -> "Busy"
        CallStatus.NO_ANSWER -> if (isOutgoingFor(uid)) "No answer" else "Missed"
        CallStatus.MISSED -> if (isOutgoingFor(uid)) "No answer" else "Missed"
        CallStatus.ENDED -> if (durationSec > 0L) formatDurationMs(durationSec * 1000L) else "Ended"
    }
}

@Keep
@IgnoreExtraProperties
data class CallIceCandidate(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)
