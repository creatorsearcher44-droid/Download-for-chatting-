package com.example.data

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Context.accountsDataStore by preferencesDataStore(name = "huzaifchat_accounts")

data class AccountSlotInfo(
    val slotId: String,
    val uid: String,
    val displayName: String,
    val username: String = "",
    val photoUrl: String? = null,
)

data class AccountSession(
    val slot: AccountSlotInfo,
    val app: FirebaseApp,
    val auth: FirebaseAuth,
    val db: FirebaseFirestore,
)

/**
 * Manages up to 3 independent Google accounts simultaneously (WhatsApp-style).
 * Each account uses its own isolated FirebaseApp, FirebaseAuth, and FirebaseFirestore instance
 * so accounts stay signed in while switching and never mix data or caches.
 */
class AccountManager(context: Context) {
    private val appContext = context.applicationContext
    private val dbId = appContext.getString(R.string.firestore_database_id)
    private val themePreferences = ThemePreferences(appContext)

    private val accountsKey = stringPreferencesKey("saved_accounts_json")
    private val activeSlotKey = stringPreferencesKey("active_slot_id")

    private val _accounts = MutableStateFlow<List<AccountSlotInfo>>(emptyList())
    val accounts: StateFlow<List<AccountSlotInfo>> = _accounts.asStateFlow()

    private val _activeSession = MutableStateFlow<AccountSession?>(null)
    val activeSession: StateFlow<AccountSession?> = _activeSession.asStateFlow()

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    val canAddAccount: Boolean
        get() = _accounts.value.size < MAX_ACCOUNTS

    suspend fun initialize() = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val prefs = appContext.accountsDataStore.data.first()
        val storedSlots = parseSlots(prefs[accountsKey])
        val storedActiveSlot = prefs[activeSlotKey]

        val validSlots = mutableListOf<AccountSlotInfo>()
        // Keep any slot that still has a signed-in FirebaseUser in its dedicated FirebaseApp.
        for (slot in storedSlots) {
            if (slot.slotId !in ALL_SLOTS) continue
            val auth = authForSlot(slot.slotId)
            val user = auth.currentUser
            if (user != null) {
                validSlots.add(
                    slot.copy(
                        uid = user.uid,
                        displayName = slot.displayName.ifBlank { sanitizeFallbackName(user.displayName) },
                        photoUrl = slot.photoUrl ?: user.photoUrl?.toString(),
                    )
                )
            }
        }

        // Seamless upgrade: if slot_0 already has a signed-in default FirebaseAuth user not yet tracked, add it.
        if (validSlots.none { it.slotId == DEFAULT_SLOT }) {
            val defaultUser = authForSlot(DEFAULT_SLOT).currentUser
            if (defaultUser != null) {
                validSlots.add(
                    0,
                    AccountSlotInfo(
                        slotId = DEFAULT_SLOT,
                        uid = defaultUser.uid,
                        displayName = sanitizeFallbackName(defaultUser.displayName),
                        photoUrl = defaultUser.photoUrl?.toString(),
                    )
                )
            }
        }

        val deduped = validSlots.distinctBy { it.uid }.take(MAX_ACCOUNTS)
        val chosen = deduped.firstOrNull { it.slotId == storedActiveSlot } ?: deduped.firstOrNull()
        val session = chosen?.let { buildSession(it) }

        _accounts.value = deduped
        _activeSession.value = session
        _isReady.value = true

        // Only write back when persisted account metadata actually changed.
        if (deduped != storedSlots || chosen?.slotId != storedActiveSlot) {
            persist(deduped, chosen?.slotId)
        }
    }

    /** Signs into the first available slot (used by AuthScreen when no account is active). */
    suspend fun signInFirstAccount(
        activity: Activity,
        credentialManager: CredentialManager,
    ): Result<AccountSession> {
        return addOrActivateGoogleAccount(activity, credentialManager)
    }

    /** Used by AuthScreen silent auto-sign-in for slot_0 only. */
    fun defaultAuth(): FirebaseAuth = authForSlot(DEFAULT_SLOT)

    suspend fun onDefaultAuthSignedIn(): AccountSession? {
        val user = authForSlot(DEFAULT_SLOT).currentUser ?: return null
        val existing = _accounts.value.firstOrNull { it.uid == user.uid }
        val slot = existing ?: AccountSlotInfo(
            slotId = DEFAULT_SLOT,
            uid = user.uid,
            displayName = sanitizeFallbackName(user.displayName),
            photoUrl = user.photoUrl?.toString(),
        )
        val updated = (_accounts.value.filterNot { it.slotId == slot.slotId || it.uid == slot.uid } + slot)
            .sortedBy { ALL_SLOTS.indexOf(it.slotId) }
        _accounts.value = updated
        val session = buildSession(slot)
        _activeSession.value = session
        persist(updated, slot.slotId)
        return session
    }

    /**
     * Launches the Google account picker (always showing all Google accounts),
     * signs into a separate FirebaseApp/FirebaseAuth instance for the new slot,
     * and switches straight to it without signing out existing accounts.
     */
    suspend fun addOrActivateGoogleAccount(
        activity: Activity,
        credentialManager: CredentialManager,
    ): Result<AccountSession> {
        val freeSlotId = ALL_SLOTS.firstOrNull { candidate ->
            _accounts.value.none { it.slotId == candidate }
        } ?: return Result.failure(IllegalStateException("You can add up to $MAX_ACCOUNTS accounts."))

        // Force account picker so user can pick a different Google account.
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            Log.w(TAG, "Could not clear credential state before picker: ${e.message}")
        }

        val tokenResult = fetchGoogleIdTokenWithPicker(activity, credentialManager)
        val idToken = tokenResult.getOrElse { return Result.failure(it) }

        val targetAuth = authForSlot(freeSlotId)
        return try {
            val authResult = targetAuth.signInWithCredential(
                GoogleAuthProvider.getCredential(idToken, null)
            ).await()
            val firebaseUser = authResult.user
                ?: return Result.failure(IllegalStateException("Google Sign-In did not return a user."))

            // Prevent duplicate account slots for the same Google UID — just switch to the existing slot.
            val duplicateSlot = _accounts.value.firstOrNull { it.uid == firebaseUser.uid }
            if (duplicateSlot != null) {
                targetAuth.signOut()
                val session = switchAccount(duplicateSlot.slotId)
                return if (session != null) {
                    Result.success(session)
                } else {
                    Result.failure(IllegalStateException("Could not switch to existing account."))
                }
            }

            val newSlot = AccountSlotInfo(
                slotId = freeSlotId,
                uid = firebaseUser.uid,
                displayName = sanitizeFallbackName(firebaseUser.displayName),
                photoUrl = firebaseUser.photoUrl?.toString(),
            )
            val updated = (_accounts.value + newSlot)
                .sortedBy { ALL_SLOTS.indexOf(it.slotId) }
            _accounts.value = updated
            val session = buildSession(newSlot)
            _activeSession.value = session
            persist(updated, newSlot.slotId)
            Result.success(session)
        } catch (e: GetCredentialCancellationException) {
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed adding Google account in $freeSlotId", e)
            try {
                targetAuth.signOut()
            } catch (_: Exception) {
            }
            Result.failure(e)
        }
    }

    suspend fun switchAccount(slotId: String): AccountSession? {
        val slot = _accounts.value.firstOrNull { it.slotId == slotId } ?: return null
        val auth = authForSlot(slotId)
        if (auth.currentUser == null) {
            // Session expired — drop it cleanly and fall back.
            val remaining = _accounts.value.filterNot { it.slotId == slotId }
            _accounts.value = remaining
            val fallback = remaining.firstOrNull()
            _activeSession.value = fallback?.let { buildSession(it) }
            persist(remaining, fallback?.slotId)
            return _activeSession.value
        }
        val session = buildSession(slot)
        _activeSession.value = session
        persist(_accounts.value, slotId)
        return session
    }

    suspend fun syncAccountProfile(slotId: String, profile: UserProfile) {
        val current = _accounts.value
        val idx = current.indexOfFirst { it.slotId == slotId }
        if (idx < 0) return
        val existing = current[idx]
        val next = existing.copy(
            displayName = profile.displayName.ifBlank { existing.displayName },
            username = profile.username.ifBlank { existing.username },
            photoUrl = profile.photoUrl ?: existing.photoUrl,
        )
        if (next == existing) return
        val updated = current.toMutableList().apply { set(idx, next) }
        _accounts.value = updated
        val currentActive = _activeSession.value
        if (currentActive != null && currentActive.slot.slotId == slotId) {
            _activeSession.value = currentActive.copy(slot = next)
        }
        persist(updated, _activeSession.value?.slot?.slotId)
    }

    /**
     * Logs out ONLY the specified account slot, clears its Firestore local cache & theme prefs,
     * and leaves all other signed-in accounts completely untouched.
     */
    suspend fun logOutAccount(
        slotId: String,
        credentialManager: CredentialManager,
        beforeSignOut: suspend () -> Unit = {},
    ) {
        withContext(NonCancellable) {
            val targetSlot = _accounts.value.firstOrNull { it.slotId == slotId } ?: return@withContext
            val auth = authForSlot(slotId)
            val app = appForSlot(slotId)
            val db = firestoreForApp(app)

            try {
                beforeSignOut()
            } catch (e: Exception) {
                Log.w(TAG, "Pre-logout hook failed for $slotId: ${e.message}")
            }

            try {
                auth.signOut()
            } catch (e: Exception) {
                Log.w(TAG, "Auth signOut failed for $slotId: ${e.message}")
            }

            // Clear ONLY this account's local Firestore cache so data can never leak across accounts.
            try {
                db.terminate().await()
                db.clearPersistence().await()
            } catch (e: Exception) {
                Log.w(TAG, "Firestore cache clear skipped for $slotId: ${e.message}")
            }

            // Clear ONLY this account's local preferences.
            try {
                themePreferences.clearForAccount(targetSlot.uid)
            } catch (_: Exception) {
            }

            val remaining = _accounts.value.filterNot { it.slotId == slotId }
            if (remaining.isEmpty()) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (_: Exception) {
                }
            }

            val nextActiveSlot = if (_activeSession.value?.slot?.slotId == slotId) {
                remaining.firstOrNull()
            } else {
                _activeSession.value?.slot?.let { active ->
                    remaining.firstOrNull { it.slotId == active.slotId }
                } ?: remaining.firstOrNull()
            }

            _accounts.value = remaining
            _activeSession.value = nextActiveSlot?.let { buildSession(it) }
            persist(remaining, nextActiveSlot?.slotId)
        }
    }

    private fun buildSession(slot: AccountSlotInfo): AccountSession {
        val app = appForSlot(slot.slotId)
        return AccountSession(
            slot = slot,
            app = app,
            auth = FirebaseAuth.getInstance(app),
            db = firestoreForApp(app),
        )
    }

    private fun appForSlot(slotId: String): FirebaseApp {
        val defaultApp = FirebaseApp.getInstance()
        if (slotId == DEFAULT_SLOT) return defaultApp
        return try {
            FirebaseApp.getInstance(slotId)
        } catch (_: IllegalStateException) {
            FirebaseApp.initializeApp(appContext, defaultApp.options, slotId)
        }
    }

    private fun authForSlot(slotId: String): FirebaseAuth =
        FirebaseAuth.getInstance(appForSlot(slotId))

    private fun firestoreForApp(app: FirebaseApp): FirebaseFirestore =
        FirebaseFirestore.getInstance(app, dbId)

    private suspend fun persist(slots: List<AccountSlotInfo>, activeSlotId: String?) {
        val json = JSONArray().apply {
            slots.forEach { slot ->
                put(
                    JSONObject().apply {
                        put("slotId", slot.slotId)
                        put("uid", slot.uid)
                        put("displayName", slot.displayName)
                        put("username", slot.username)
                        put("photoUrl", slot.photoUrl ?: "")
                    }
                )
            }
        }.toString()
        appContext.accountsDataStore.edit { prefs ->
            prefs[accountsKey] = json
            if (activeSlotId != null) {
                prefs[activeSlotKey] = activeSlotId
            } else {
                prefs.remove(activeSlotKey)
            }
        }
    }

    private fun parseSlots(raw: String?): List<AccountSlotInfo> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val slotId = obj.optString("slotId")
                    val uid = obj.optString("uid")
                    if (slotId.isNotBlank() && uid.isNotBlank()) {
                        add(
                            AccountSlotInfo(
                                slotId = slotId,
                                uid = uid,
                                displayName = obj.optString("displayName", "Huzaifchat User"),
                                username = obj.optString("username", ""),
                                photoUrl = obj.optString("photoUrl", "").takeIf { it.isNotBlank() },
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun sanitizeFallbackName(raw: String?): String =
        raw?.trim()?.take(80)?.takeIf { it.isNotBlank() } ?: "Huzaifchat User"

    companion object {
        const val MAX_ACCOUNTS = 3
        const val DEFAULT_SLOT = "[DEFAULT]"
        val ALL_SLOTS = listOf(DEFAULT_SLOT, "huzaifchat_acct_1", "huzaifchat_acct_2")
        private const val TAG = "AccountManager"
    }
}
