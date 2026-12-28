package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CallRecord
import com.example.data.CallRepository
import com.example.data.CallStatus
import com.example.data.CallType
import com.example.data.UserProfile
import com.example.data.WebRtcCallManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.webrtc.EglBase
import org.webrtc.VideoTrack
import java.util.UUID

sealed interface ActiveCallPhase {
    data object Idle : ActiveCallPhase
    data class Outgoing(val call: CallRecord) : ActiveCallPhase
    data class Incoming(val call: CallRecord) : ActiveCallPhase
    data class InCall(val call: CallRecord) : ActiveCallPhase
    data class Ended(val call: CallRecord, val reason: String) : ActiveCallPhase
}

class CallViewModel(
    appContext: Context,
    private val repository: CallRepository,
    val currentUserId: String,
) : ViewModel() {

    val rtc = WebRtcCallManager(appContext)
    val eglBase: EglBase get() = rtc.eglBase
    val localVideoTrack: StateFlow<VideoTrack?> = rtc.localVideoTrackFlow
    val remoteVideoTrack: StateFlow<VideoTrack?> = rtc.remoteVideoTrackFlow
    val connectionState: StateFlow<String> = rtc.connectionState
    val isMuted: StateFlow<Boolean> = rtc.isMuted
    val isSpeakerOn: StateFlow<Boolean> = rtc.isSpeakerOn
    val isCameraEnabled: StateFlow<Boolean> = rtc.isCameraEnabled

    private val _callHistory = MutableStateFlow<List<CallRecord>>(emptyList())
    val callHistory: StateFlow<List<CallRecord>> = _callHistory.asStateFlow()

    private val _phase = MutableStateFlow<ActiveCallPhase>(ActiveCallPhase.Idle)
    val phase: StateFlow<ActiveCallPhase> = _phase.asStateFlow()

    private val _elapsedSec = MutableStateFlow(0L)
    val elapsedSec: StateFlow<Long> = _elapsedSec.asStateFlow()

    private val _callError = MutableStateFlow<String?>(null)
    val callError: StateFlow<String?> = _callError.asStateFlow()

    private var activeCallJob: Job? = null
    private var candidatesJob: Job? = null
    private var timeoutJob: Job? = null
    private var timerJob: Job? = null
    private var endedBannerJob: Job? = null

    private var activeCallId: String? = null
    private var callDocReady = false
    private val pendingLocalCandidates = mutableListOf<Triple<String, Int, String>>()
    private val seenCandidateIds = mutableSetOf<String>()
    private val handledBusyCallIds = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            repository.observeCalls(currentUserId).collect { list ->
                _callHistory.value = list
                detectIncomingCall(list)
            }
        }
    }

    private fun detectIncomingCall(calls: List<CallRecord>) {
        val now = System.currentTimeMillis()
        val incoming = calls.firstOrNull { c ->
            c.calleeId == currentUserId &&
                c.parsedStatus == CallStatus.RINGING &&
                c.id != activeCallId &&
                c.id !in handledBusyCallIds &&
                (c.createdAt == null || now - c.createdAt.toDate().time < 55_000L)
        } ?: return

        val current = _phase.value
        if (current is ActiveCallPhase.Idle || current is ActiveCallPhase.Ended) {
            endedBannerJob?.cancel()
            activeCallId = incoming.id
            _phase.value = ActiveCallPhase.Incoming(incoming)
            subscribeToCallUpdates(incoming.id, isCaller = false)
        } else {
            // Busy: already in another call or ringing.
            handledBusyCallIds.add(incoming.id)
            viewModelScope.launch {
                repository.updateStatus(incoming.id, CallStatus.BUSY)
            }
        }
    }

    fun startOutgoingCall(
        calleeUid: String,
        calleeName: String,
        calleePhotoUrl: String?,
        chatId: String,
        callType: CallType,
        callerProfile: UserProfile,
    ) {
        if (_phase.value !is ActiveCallPhase.Idle && _phase.value !is ActiveCallPhase.Ended) {
            _callError.value = "You are already on another call."
            return
        }
        endedBannerJob?.cancel()
        val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        activeCallId = callId
        callDocReady = false
        pendingLocalCandidates.clear()
        seenCandidateIds.clear()
        _elapsedSec.value = 0L

        val initial = CallRecord(
            id = callId,
            callerId = currentUserId,
            calleeId = calleeUid,
            participantUids = listOf(currentUserId, calleeUid).sorted(),
            chatId = chatId,
            callType = callType.wireValue,
            status = CallStatus.RINGING.wireValue,
            callerName = callerProfile.displayName.ifBlank { "You" },
            callerPhotoUrl = callerProfile.photoUrl,
            calleeName = calleeName.ifBlank { "Contact" },
            calleePhotoUrl = calleePhotoUrl,
        )
        _phase.value = ActiveCallPhase.Outgoing(initial)

        viewModelScope.launch {
            val prep = rtc.preparePeerConnection(
                enableVideo = callType == CallType.VIDEO,
                onIceCandidate = { mid, idx, cand ->
                    viewModelScope.launch {
                        if (activeCallId != callId) return@launch
                        if (callDocReady) {
                            repository.addIceCandidate(callId, mid, idx, cand)
                        } else {
                            pendingLocalCandidates.add(Triple(mid, idx, cand))
                        }
                    }
                },
                onConnected = {
                    viewModelScope.launch {
                        if (activeCallId == callId && timerJob == null) startDurationTimer()
                    }
                },
                onFailed = { reason ->
                    viewModelScope.launch {
                        if (activeCallId == callId) endActiveCall(CallStatus.ENDED, reason)
                    }
                },
            )
            if (prep.isFailure) {
                cleanupCall()
                _callError.value = "Could not start WebRTC media engine."
                _phase.value = ActiveCallPhase.Idle
                return@launch
            }

            val offerSdp = rtc.createOfferSdp(enableVideo = callType == CallType.VIDEO)
                .getOrElse { err ->
                    cleanupCall()
                    _callError.value = err.message ?: "Could not create call offer."
                    _phase.value = ActiveCallPhase.Idle
                    return@launch
                }

            val createRes = repository.createOutgoingCall(
                callId = callId,
                calleeId = calleeUid,
                chatId = chatId,
                callType = callType,
                callerProfile = callerProfile,
                calleeName = calleeName,
                calleePhotoUrl = calleePhotoUrl,
                offerSdp = offerSdp,
            )
            if (createRes.isFailure) {
                val msg = repository.friendlyError(createRes.exceptionOrNull()!!)
                cleanupCall()
                _callError.value = msg
                _phase.value = ActiveCallPhase.Idle
                return@launch
            }

            callDocReady = true
            val buffered = pendingLocalCandidates.toList()
            pendingLocalCandidates.clear()
            buffered.forEach { (mid, idx, cand) ->
                repository.addIceCandidate(callId, mid, idx, cand)
            }

            subscribeToCallUpdates(callId, isCaller = true)
            subscribeToCandidates(callId)
            startNoAnswerTimeout(callId)
        }
    }

    fun acceptIncomingCall() {
        val current = _phase.value as? ActiveCallPhase.Incoming ?: return
        val call = current.call
        val offerSdp = call.offerSdp
        if (offerSdp.isNullOrBlank()) {
            _callError.value = "Waiting for caller connection details… try again in a second."
            return
        }

        _phase.value = ActiveCallPhase.InCall(call)
        callDocReady = true
        pendingLocalCandidates.clear()
        seenCandidateIds.clear()
        _elapsedSec.value = 0L

        viewModelScope.launch {
            val prep = rtc.preparePeerConnection(
                enableVideo = call.isVideo,
                onIceCandidate = { mid, idx, cand ->
                    viewModelScope.launch {
                        if (activeCallId == call.id) {
                            repository.addIceCandidate(call.id, mid, idx, cand)
                        }
                    }
                },
                onConnected = {
                    viewModelScope.launch {
                        if (activeCallId == call.id && timerJob == null) startDurationTimer()
                    }
                },
                onFailed = { reason ->
                    viewModelScope.launch {
                        if (activeCallId == call.id) endActiveCall(CallStatus.ENDED, reason)
                    }
                },
            )
            if (prep.isFailure) {
                endActiveCall(CallStatus.DECLINED, "Could not access microphone/camera.")
                return@launch
            }

            val answerSdp = rtc.applyRemoteOfferAndCreateAnswer(offerSdp, call.isVideo)
                .getOrElse { err ->
                    endActiveCall(CallStatus.DECLINED, err.message ?: "Could not answer call.")
                    return@launch
                }

            repository.acceptCallWithAnswer(call.id, answerSdp)
                .onSuccess {
                    subscribeToCandidates(call.id)
                    startDurationTimer()
                }
                .onFailure { err ->
                    endActiveCall(CallStatus.DECLINED, repository.friendlyError(err))
                }
        }
    }

    fun declineIncomingCall() {
        val current = _phase.value as? ActiveCallPhase.Incoming ?: return
        val call = current.call
        viewModelScope.launch {
            repository.updateStatus(call.id, CallStatus.DECLINED)
        }
        finishLocalState(call.copy(status = CallStatus.DECLINED.wireValue), "Call declined")
    }

    fun endActiveCall(status: CallStatus = CallStatus.ENDED, customReason: String? = null) {
        val current = _phase.value
        val call = when (current) {
            is ActiveCallPhase.Outgoing -> current.call
            is ActiveCallPhase.Incoming -> current.call
            is ActiveCallPhase.InCall -> current.call
            else -> return
        }
        val finalStatus = when {
            status != CallStatus.ENDED -> status
            current is ActiveCallPhase.Outgoing -> CallStatus.MISSED
            current is ActiveCallPhase.Incoming -> CallStatus.DECLINED
            else -> CallStatus.ENDED
        }
        val dur = _elapsedSec.value
        viewModelScope.launch {
            repository.updateStatus(call.id, finalStatus, dur)
        }
        val label = customReason ?: when (finalStatus) {
            CallStatus.DECLINED -> "Call declined"
            CallStatus.BUSY -> "User is busy"
            CallStatus.NO_ANSWER -> "No answer"
            CallStatus.MISSED -> "Call canceled"
            else -> if (dur > 0L) "Call ended" else "Call ended"
        }
        finishLocalState(call.copy(status = finalStatus.wireValue, durationSec = dur), label)
    }

    fun toggleMute() { rtc.toggleMute() }
    fun toggleSpeaker() { rtc.toggleSpeaker() }
    fun toggleCamera() { rtc.toggleCamera() }
    fun switchCamera() { rtc.switchCamera() }

    fun deleteCallFromHistory(callId: String) {
        viewModelScope.launch {
            repository.deleteCallRecord(callId)
                .onFailure { _callError.value = "Could not delete call history entry." }
        }
    }

    fun dismissEndedBanner() {
        endedBannerJob?.cancel()
        if (_phase.value is ActiveCallPhase.Ended) {
            _phase.value = ActiveCallPhase.Idle
        }
    }

    fun clearError() { _callError.value = null }

    private fun subscribeToCallUpdates(callId: String, isCaller: Boolean) {
        activeCallJob?.cancel()
        activeCallJob = viewModelScope.launch {
            repository.observeCall(callId).collect { updated ->
                if (updated == null) return@collect
                when (updated.parsedStatus) {
                    CallStatus.RINGING -> {
                        if (!isCaller && _phase.value is ActiveCallPhase.Incoming) {
                            _phase.value = ActiveCallPhase.Incoming(updated)
                        }
                    }
                    CallStatus.ACCEPTED -> {
                        timeoutJob?.cancel()
                        if (isCaller) {
                            val ans = updated.answerSdp
                            if (!ans.isNullOrBlank()) {
                                rtc.applyRemoteAnswer(ans)
                            }
                            if (_phase.value is ActiveCallPhase.Outgoing) {
                                _phase.value = ActiveCallPhase.InCall(updated)
                                startDurationTimer()
                            }
                        }
                    }
                    CallStatus.DECLINED,
                    CallStatus.BUSY,
                    CallStatus.NO_ANSWER,
                    CallStatus.MISSED,
                    CallStatus.ENDED -> {
                        if (activeCallId == callId && _phase.value !is ActiveCallPhase.Ended) {
                            val msg = when (updated.parsedStatus) {
                                CallStatus.DECLINED -> "Declined"
                                CallStatus.BUSY -> "Line busy"
                                CallStatus.NO_ANSWER -> if (isCaller) "No answer" else "Missed call"
                                CallStatus.MISSED -> if (isCaller) "Canceled" else "Missed call"
                                else -> "Call ended"
                            }
                            finishLocalState(updated, msg)
                        }
                    }
                }
            }
        }
    }

    private fun subscribeToCandidates(callId: String) {
        candidatesJob?.cancel()
        candidatesJob = viewModelScope.launch {
            repository.observeCandidates(callId).collect { list ->
                list.forEach { cand ->
                    if (cand.senderId != currentUserId && cand.id.isNotBlank() && seenCandidateIds.add(cand.id)) {
                        rtc.addRemoteIceCandidate(cand.sdpMid, cand.sdpMLineIndex, cand.candidate)
                    }
                }
            }
        }
    }

    private fun startNoAnswerTimeout(callId: String) {
        timeoutJob?.cancel()
        timeoutJob = viewModelScope.launch {
            delay(35_000L)
            if (activeCallId == callId && _phase.value is ActiveCallPhase.Outgoing) {
                endActiveCall(CallStatus.NO_ANSWER, "No answer")
            }
        }
    }

    private fun startDurationTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _elapsedSec.value += 1L
            }
        }
    }

    private fun finishLocalState(call: CallRecord, reason: String) {
        cleanupCall()
        _phase.value = ActiveCallPhase.Ended(call, reason)
        endedBannerJob?.cancel()
        endedBannerJob = viewModelScope.launch {
            delay(2200L)
            if (_phase.value is ActiveCallPhase.Ended) {
                _phase.value = ActiveCallPhase.Idle
            }
        }
    }

    private fun cleanupCall() {
        timeoutJob?.cancel(); timeoutJob = null
        timerJob?.cancel(); timerJob = null
        activeCallJob?.cancel(); activeCallJob = null
        candidatesJob?.cancel(); candidatesJob = null
        activeCallId = null
        callDocReady = false
        pendingLocalCandidates.clear()
        seenCandidateIds.clear()
        rtc.releasePeerOnly()
    }

    override fun onCleared() {
        super.onCleared()
        cleanupCall()
        try { rtc.releaseAll() } catch (e: Exception) { Log.w(TAG, "releaseAll failed", e) }
    }

    private companion object {
        const val TAG = "CallViewModel"
    }
}
