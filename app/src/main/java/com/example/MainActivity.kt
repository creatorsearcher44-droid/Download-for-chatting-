package com.example

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AccountManager
import com.example.data.AppAccentPalette
import com.example.data.ThemePreferences
import com.example.ui.HuzaifchatMain
import com.example.ui.ShortcutChatTarget
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.EXTRA_OPEN_CHAT_ID
import com.example.ui.screens.EXTRA_OPEN_IS_GROUP
import com.example.ui.screens.EXTRA_OPEN_PEER_UID
import com.example.ui.theme.HuzaifchatTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val pendingShortcutChat = MutableStateFlow<ShortcutChatTarget?>(null)

    private fun parseShortcutIntent(intent: Intent?): ShortcutChatTarget? {
        val chatId = intent?.getStringExtra(EXTRA_OPEN_CHAT_ID)?.takeIf { it.isNotBlank() } ?: return null
        val peerUid = intent.getStringExtra(EXTRA_OPEN_PEER_UID).orEmpty()
        val isGroup = intent.getBooleanExtra(EXTRA_OPEN_IS_GROUP, false)
        return ShortcutChatTarget(chatId = chatId, peerUid = peerUid, isGroup = isGroup)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseShortcutIntent(intent)?.let { pendingShortcutChat.value = it }
    }

    private val accountManager by lazy { AccountManager(applicationContext) }
    private val themePreferences by lazy { ThemePreferences(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        pendingShortcutChat.value = parseShortcutIntent(intent)

        setContent {
            val scope = rememberCoroutineScope()
            val credentialManager = remember { lazy { CredentialManager.create(this@MainActivity) } }

            LaunchedEffect(Unit) {
                accountManager.initialize()
            }

            val isReady by accountManager.isReady.collectAsStateWithLifecycle()
            val accounts by accountManager.accounts.collectAsStateWithLifecycle()
            val activeSession by accountManager.activeSession.collectAsStateWithLifecycle()

            var isAddingAccount by remember { mutableStateOf(false) }
            var skipAutoSignIn by remember { mutableStateOf(false) }

            val activeUid = activeSession?.slot?.uid
            val themeMode by remember(activeUid) {
                themePreferences.themeModeFor(activeUid)
            }.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val accentPalette by remember(activeUid) {
                themePreferences.accentPaletteFor(activeUid)
            }.collectAsStateWithLifecycle(initialValue = AppAccentPalette.TEAL)

            val shortcutTarget by pendingShortcutChat.collectAsStateWithLifecycle()

            HuzaifchatTheme(themeMode = themeMode, accentPalette = accentPalette) {
                val session = activeSession
                when {
                    !isReady -> {
                        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                            Box(contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    session == null -> {
                        val defaultAuth = remember { accountManager.defaultAuth() }
                        AuthScreen(
                            auth = defaultAuth,
                            skipAutoSignIn = skipAutoSignIn,
                            onAuthSuccess = {
                                skipAutoSignIn = false
                                scope.launch {
                                    accountManager.onDefaultAuthSignedIn()
                                }
                            },
                        )
                    }
                    else -> {
                        // Distinct key per account slot + UID guarantees zero state or listener carryover when switching.
                        key("${session.slot.slotId}:${session.slot.uid}") {
                            HuzaifchatMain(
                                session = session,
                                accounts = accounts,
                                isAddingAccount = isAddingAccount,
                                themeMode = themeMode,
                                themePreferences = themePreferences,
                                initialShortcutChat = shortcutTarget,
                                onConsumeShortcutChat = { pendingShortcutChat.value = null },
                                onSelectTheme = { mode ->
                                    scope.launch { themePreferences.setThemeModeFor(session.slot.uid, mode) }
                                },
                                onProfileSynced = { profile ->
                                    scope.launch { accountManager.syncAccountProfile(session.slot.slotId, profile) }
                                },
                                onAddAccount = {
                                    if (isAddingAccount) return@HuzaifchatMain
                                    isAddingAccount = true
                                    scope.launch {
                                        accountManager.addOrActivateGoogleAccount(
                                            activity = this@MainActivity,
                                            credentialManager = credentialManager.value,
                                        ).onFailure { err ->
                                            if (err !is GetCredentialCancellationException) {
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    err.localizedMessage ?: "Could not add account.",
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            }
                                        }
                                        isAddingAccount = false
                                    }
                                },
                                onSwitchAccount = { slotId ->
                                    scope.launch {
                                        accountManager.switchAccount(slotId)
                                    }
                                },
                                onLogOutAccount = { slotId, beforeSignOut ->
                                    scope.launch {
                                        accountManager.logOutAccount(
                                            slotId = slotId,
                                            credentialManager = credentialManager.value,
                                            beforeSignOut = beforeSignOut,
                                        )
                                        if (accountManager.activeSession.value == null) {
                                            skipAutoSignIn = true
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
