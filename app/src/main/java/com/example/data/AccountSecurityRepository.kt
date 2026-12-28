package com.example.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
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
import java.util.UUID

sealed interface DeleteAccountResult {
    data object Deleted : DeleteAccountResult
    data object ProfileDeletedNeedsReauth : DeleteAccountResult
    data class Failed(val message: String) : DeleteAccountResult
}

/**
 * Owner-only repository for Account security settings (salted SHA-256 two-step PIN),
 * security notifications log, and account deletion.
 */
class AccountSecurityRepository(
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

    fun observeSecuritySettings(userId: String): Flow<AccountSecuritySettings> = flow {
        val uid = requireUserId()
        if (uid != userId) {
            emit(AccountSecuritySettings())
            return@flow
        }
        val path = "users/$uid/security/account"
        emitAll(
            db.collection("users").document(uid).collection("security").document("account")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            AccountSecuritySettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ) ?: AccountSecuritySettings()
                    } else AccountSecuritySettings()
                }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.GET, path, auth)
                    }
                    emit(AccountSecuritySettings())
                }
        )
    }

    fun observeSecurityEvents(userId: String): Flow<List<SecurityEvent>> = flow {
        val uid = requireUserId()
        if (uid != userId) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/security_events"
        emitAll(
            db.collection("users").document(uid).collection("security_events")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SecurityEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                        .take(30)
                }
                .catch { error ->
                    val fe = extractFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    suspend fun saveTwoStepPin(
        pin: String,
        hint: String,
        currentSettings: AccountSecuritySettings,
        isChange: Boolean,
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            require(PinCrypto.isValidSixDigitPin(pin)) { "PIN must be exactly 6 digits." }
            val salt = PinCrypto.generateSalt()
            val hash = PinCrypto.hashPin(pin, salt)
            val docRef = db.collection("users").document(uid).collection("security").document("account")
            path = docRef.path
            docRef.set(
                mapOf(
                    "twoStepEnabled" to true,
                    "pinHash" to hash,
                    "pinSalt" to salt,
                    "pinHint" to hint.trim().take(60),
                    "securityNotificationsEnabled" to currentSettings.securityNotificationsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            if (currentSettings.securityNotificationsEnabled) {
                logEvent(
                    type = if (isChange) "pin_changed" else "pin_enabled",
                    summary = if (isChange) "Two-step PIN was changed" else "Two-step PIN was turned on",
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun disableTwoStepPin(currentSettings: AccountSecuritySettings): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("security").document("account")
            path = docRef.path
            docRef.set(
                mapOf(
                    "twoStepEnabled" to false,
                    "pinHash" to "",
                    "pinSalt" to "",
                    "pinHint" to "",
                    "securityNotificationsEnabled" to currentSettings.securityNotificationsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            if (currentSettings.securityNotificationsEnabled) {
                logEvent("pin_disabled", "Two-step PIN was turned off")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun setSecurityNotifications(
        enabled: Boolean,
        currentSettings: AccountSecuritySettings,
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("security").document("account")
            path = docRef.path
            docRef.set(
                mapOf(
                    "twoStepEnabled" to currentSettings.twoStepEnabled,
                    "pinHash" to currentSettings.pinHash,
                    "pinSalt" to currentSettings.pinSalt,
                    "pinHint" to currentSettings.pinHint,
                    "securityNotificationsEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            logEvent(
                type = "alerts_toggled",
                summary = if (enabled) "Security notifications turned on" else "Security notifications turned off",
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun logEvent(type: String, summary: String) {
        try {
            val uid = auth.currentUser?.uid ?: return
            val eventId = "ev_" + UUID.randomUUID().toString().replace("-", "").take(16)
            db.collection("users").document(uid)
                .collection("security_events").document(eventId)
                .set(
                    mapOf(
                        "type" to type,
                        "summary" to summary.trim().take(160),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
        } catch (_: Exception) {
            // Non-blocking audit event
        }
    }

    suspend fun clearSecurityEvents(): Result<Unit> {
        return try {
            val uid = requireUserId()
            val snap = db.collection("users").document(uid).collection("security_events").get().await()
            if (!snap.isEmpty) {
                val batch = db.batch()
                snap.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Deletes the user's Firestore profile & private settings docs (leaving `/usernames/{username}`
     * permanently reserved so nobody can impersonate the deleted handle), then deletes the
     * Firebase Auth account.
     */
    suspend fun deleteAccount(): DeleteAccountResult {
        return try {
            val user = auth.currentUser
                ?: return DeleteAccountResult.Failed("You must be signed in to delete your account.")
            val uid = user.uid
            val userRef = db.collection("users").document(uid)

            // Clean up private subcollections owned by this user
            runCatching { userRef.collection("security").document("account").delete().await() }
            runCatching { userRef.collection("privacy").document("status").delete().await() }
            runCatching {
                val events = userRef.collection("security_events").get().await()
                if (!events.isEmpty) {
                    val b = db.batch()
                    events.documents.forEach { b.delete(it.reference) }
                    b.commit().await()
                }
            }
            runCatching { userRef.delete().await() }

            // Delete Firebase Auth record
            try {
                user.delete().await()
                DeleteAccountResult.Deleted
            } catch (_: FirebaseAuthRecentLoginRequiredException) {
                DeleteAccountResult.ProfileDeletedNeedsReauth
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DeleteAccountResult.Failed(e.localizedMessage ?: "Could not delete account. Please try again.")
        }
    }
}
