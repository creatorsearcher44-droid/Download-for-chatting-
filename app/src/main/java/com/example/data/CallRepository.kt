package com.example.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class CallRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in to place calls.")

    /** Observes all calls involving [uid] (strictly participant-scoped in Firestore rules). */
    fun observeCalls(uid: String): Flow<List<CallRecord>> = callbackFlow {
        val reg = db.collection("calls")
            .whereArrayContains("participantUids", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "Failed observing calls for $uid: ${err.code} ${err.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty()
                    .mapNotNull { doc ->
                        try {
                            doc.toObject(CallRecord::class.java)
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed parsing call doc ${doc.id}", e)
                            null
                        }
                    }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    .take(80)
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeCall(callId: String): Flow<CallRecord?> = callbackFlow {
        val reg = db.collection("calls").document(callId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "Failed observing call $callId: ${err.code} ${err.message}")
                    trySend(null)
                    return@addSnapshotListener
                }
                val record = if (snap != null && snap.exists()) {
                    try {
                        snap.toObject(CallRecord::class.java)
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed parsing call $callId", e)
                        null
                    }
                } else null
                trySend(record)
            }
        awaitClose { reg.remove() }
    }

    fun observeCandidates(callId: String): Flow<List<CallIceCandidate>> = callbackFlow {
        val reg = db.collection("calls").document(callId).collection("candidates")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "Failed observing ICE candidates for $callId: ${err.code} ${err.message}")
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().mapNotNull { doc ->
                    try {
                        doc.toObject(CallIceCandidate::class.java)
                    } catch (_: Exception) {
                        null
                    }
                }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createOutgoingCall(
        callId: String,
        calleeId: String,
        chatId: String,
        callType: CallType,
        callerProfile: UserProfile,
        calleeName: String,
        calleePhotoUrl: String?,
        offerSdp: String? = null,
    ): Result<Unit> = try {
        val uid = requireUserId()
        require(calleeId.isNotBlank() && calleeId != uid) { "Invalid call recipient." }
        val payload = mutableMapOf<String, Any>(
            "callerId" to uid,
            "calleeId" to calleeId,
            "participantUids" to listOf(uid, calleeId).sorted(),
            "chatId" to chatId.take(120),
            "callType" to callType.wireValue,
            "status" to CallStatus.RINGING.wireValue,
            "callerName" to callerProfile.displayName.ifBlank { "Huzaifchat User" }.take(80),
            "calleeName" to calleeName.ifBlank { "Contact" }.take(80),
            "durationSec" to 0L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        callerProfile.photoUrl?.takeIf { it.isNotBlank() }?.let { payload["callerPhotoUrl"] = it.take(500) }
        calleePhotoUrl?.takeIf { it.isNotBlank() }?.let { payload["calleePhotoUrl"] = it.take(500) }
        if (!offerSdp.isNullOrBlank()) {
            payload["offerSdp"] = offerSdp.take(20_000)
            payload["offerType"] = "offer"
        }
        db.collection("calls").document(callId).set(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "createOutgoingCall failed for callee=$calleeId", e)
        Result.failure(e)
    }

    suspend fun setOffer(callId: String, offerSdp: String): Result<Unit> = try {
        db.collection("calls").document(callId).update(
            mapOf(
                "offerSdp" to offerSdp.take(20_000),
                "offerType" to "offer",
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "setOffer failed for $callId", e)
        Result.failure(e)
    }

    suspend fun acceptCallWithAnswer(callId: String, answerSdp: String): Result<Unit> = try {
        db.collection("calls").document(callId).update(
            mapOf(
                "status" to CallStatus.ACCEPTED.wireValue,
                "answerSdp" to answerSdp.take(20_000),
                "answerType" to "answer",
                "startedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "acceptCallWithAnswer failed for $callId", e)
        Result.failure(e)
    }

    suspend fun updateStatus(callId: String, status: CallStatus, durationSec: Long = 0L): Result<Unit> = try {
        val updates = mutableMapOf<String, Any>(
            "status" to status.wireValue,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (status.isTerminal) {
            updates["endedAt"] = FieldValue.serverTimestamp()
            updates["durationSec"] = durationSec.coerceIn(0L, 86_400L)
        }
        db.collection("calls").document(callId).update(updates).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "updateStatus($status) failed for $callId", e)
        Result.failure(e)
    }

    suspend fun addIceCandidate(
        callId: String,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String,
    ) {
        val uid = auth.currentUser?.uid ?: return
        try {
            db.collection("calls").document(callId).collection("candidates").document().set(
                mapOf(
                    "senderId" to uid,
                    "sdpMid" to sdpMid.take(64),
                    "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 16),
                    "candidate" to candidate.take(2000),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "addIceCandidate failed for $callId", e)
        }
    }

    suspend fun deleteCallRecord(callId: String): Result<Unit> = try {
        db.collection("calls").document(callId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "deleteCallRecord failed for $callId", e)
        Result.failure(e)
    }

    fun friendlyError(error: Throwable): String {
        val fe = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return when {
            fe?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Unable to place this call. This contact may be blocked or their call privacy restricts incoming calls."
            error is IllegalArgumentException || error is IllegalStateException ->
                error.message ?: "Could not start call."
            else -> "Call failed: ${error.localizedMessage ?: "please try again"}"
        }
    }

    private companion object {
        const val TAG = "CallRepository"
    }
}
