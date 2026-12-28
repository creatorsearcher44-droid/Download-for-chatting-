package com.example.data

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
 * Handles Section 2 Privacy Settings, App/Chat Lock (salted SHA-256 PIN only),
 * and server-gated `profile_fields` syncing so restricted fields are never leaked
 * through the public `users/{uid}` document.
 */
class PrivacyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google.")

    private fun extractFe(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    fun observePrivacySettings(userId: String): Flow<AccountPrivacySettings> = flow {
        val uid = requireUserId()
        if (uid != userId) {
            emit(AccountPrivacySettings())
            return@flow
        }
        val path = "users/$uid/privacy/settings"
        emitAll(
            db.collection("users").document(uid).collection("privacy").document("settings")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            AccountPrivacySettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ) ?: AccountPrivacySettings()
                    } else AccountPrivacySettings()
                }
                .catch { error ->
                    val fe = extractFe(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.GET, path, auth)
                    }
                    emit(AccountPrivacySettings())
                }
        )
    }

    suspend fun savePrivacySettings(
        settings: AccountPrivacySettings,
        currentProfile: UserProfile?,
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("privacy").document("settings")
            path = ref.path
            ref.set(
                mapOf(
                    "lastSeenMode" to settings.parsedLastSeen.wireValue,
                    "lastSeenExceptUids" to settings.lastSeenExceptUids.distinct().take(100),
                    "onlineMode" to settings.parsedOnline.wireValue,
                    "photoMode" to settings.parsedPhoto.wireValue,
                    "photoExceptUids" to settings.photoExceptUids.distinct().take(100),
                    "aboutMode" to settings.parsedAbout.wireValue,
                    "aboutExceptUids" to settings.aboutExceptUids.distinct().take(100),
                    "linksMode" to settings.parsedLinks.wireValue,
                    "linksExceptUids" to settings.linksExceptUids.distinct().take(100),
                    "groupsMode" to settings.parsedGroups.wireValue,
                    "groupsExceptUids" to settings.groupsExceptUids.distinct().take(100),
                    "callsMode" to settings.parsedCalls.wireValue,
                    "callsExceptUids" to settings.callsExceptUids.distinct().take(100),
                    "readReceiptsEnabled" to settings.readReceiptsEnabled,
                    "defaultDisappearingSec" to DisappearingOption.fromSeconds(settings.defaultDisappearingSec).seconds,
                    "disableLinkPreviews" to settings.disableLinkPreviews,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            // Mirror full fields into server-gated `profile_fields` and scrub restricted fields from `users/{uid}`
            if (currentProfile != null) {
                syncProfileFieldPrivacy(uid, currentProfile, settings)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun syncProfileFieldPrivacy(
        uid: String,
        profile: UserProfile,
        settings: AccountPrivacySettings,
    ) {
        val userRef = db.collection("users").document(uid)
        val fieldsCol = userRef.collection("profile_fields")
        val batch = db.batch()

        // Always keep authentic values in server-gated profile_fields subcollection
        val photoData = mutableMapOf<String, Any>(
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        profile.photoUrl?.takeIf { it.isNotBlank() }?.let { photoData["photoUrl"] = it }
        profile.photoBase64?.takeIf { it.isNotBlank() }?.let { photoData["photoBase64"] = it }
        batch.set(fieldsCol.document("photo"), photoData)

        batch.set(
            fieldsCol.document("about"),
            mapOf(
                "about" to profile.about.take(180),
                "shortNote" to profile.shortNote.take(60),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        )

        batch.set(
            fieldsCol.document("last_seen"),
            mapOf(
                "lastSeen" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        )

        batch.set(
            fieldsCol.document("online"),
            mapOf(
                "online" to profile.online,
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        )

        // Mask restricted fields on the public `users/{uid}` document so raw API reads cannot bypass rules
        val maskUpdates = mutableMapOf<String, Any>(
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (settings.parsedPhoto != PrivacyAudience.EVERYONE) {
            maskUpdates["photoUrl"] = FieldValue.delete()
            maskUpdates["photoBase64"] = FieldValue.delete()
        }
        if (settings.parsedAbout != PrivacyAudience.EVERYONE) {
            maskUpdates["about"] = ""
            maskUpdates["shortNote"] = ""
        }
        if (settings.parsedLastSeen != PrivacyAudience.EVERYONE &&
            settings.parsedOnline != OnlineAudience.EVERYONE
        ) {
            maskUpdates["online"] = false
        }
        batch.update(userRef, maskUpdates)
        batch.commit().await()
    }

    // --- App Lock & Chat Lock (salted SHA-256 PIN only; strictly owner-only) ---

    fun observePrivacyLocks(userId: String): Flow<PrivacyLockSettings> = flow {
        val uid = requireUserId()
        if (uid != userId) {
            emit(PrivacyLockSettings())
            return@flow
        }
        val path = "users/$uid/privacy/locks"
        emitAll(
            db.collection("users").document(uid).collection("privacy").document("locks")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            PrivacyLockSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ) ?: PrivacyLockSettings()
                    } else PrivacyLockSettings()
                }
                .catch { error ->
                    val fe = extractFe(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.GET, path, auth)
                    }
                    emit(PrivacyLockSettings())
                }
        )
    }

    suspend fun saveLockPin(
        pin: String,
        hint: String,
        enableAppLock: Boolean,
        current: PrivacyLockSettings,
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val cleanPin = pin.trim()
            require(PinCrypto.isValidSixDigitPin(cleanPin)) { "PIN must be exactly 6 digits." }
            val salt = PinCrypto.generateSalt()
            val hash = PinCrypto.hashPin(cleanPin, salt)
            val ref = db.collection("users").document(uid).collection("privacy").document("locks")
            path = ref.path
            ref.set(
                mapOf(
                    "appLockEnabled" to enableAppLock,
                    "pinHash" to hash,
                    "pinSalt" to salt,
                    "pinHint" to hint.trim().take(60),
                    "lockedChatIds" to current.lockedChatIds.distinct().take(100),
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

    suspend fun setAppLockEnabled(enabled: Boolean, current: PrivacyLockSettings): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            require(!enabled || current.hasPin) { "Set a 6-digit lock PIN first." }
            val ref = db.collection("users").document(uid).collection("privacy").document("locks")
            path = ref.path
            ref.set(
                mapOf(
                    "appLockEnabled" to enabled,
                    "pinHash" to current.pinHash,
                    "pinSalt" to current.pinSalt,
                    "pinHint" to current.pinHint,
                    "lockedChatIds" to current.lockedChatIds.distinct().take(100),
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

    suspend fun toggleChatLocked(
        chatId: String,
        locked: Boolean,
        current: PrivacyLockSettings,
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            require(!locked || current.hasPin) { "Set an App & Chat Lock PIN in Privacy settings first." }
            val updated = if (locked) {
                (current.lockedChatIds + chatId).distinct().take(100)
            } else {
                current.lockedChatIds.filterNot { it == chatId }
            }
            val ref = db.collection("users").document(uid).collection("privacy").document("locks")
            path = ref.path
            ref.set(
                mapOf(
                    "appLockEnabled" to current.appLockEnabled,
                    "pinHash" to current.pinHash,
                    "pinSalt" to current.pinSalt,
                    "pinHint" to current.pinHint,
                    "lockedChatIds" to updated,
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
}
