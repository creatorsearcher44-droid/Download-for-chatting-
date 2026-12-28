package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.huzaifchatDataStore by preferencesDataStore(name = "huzaifchat_prefs")

class ThemePreferences(private val context: Context) {
    private val defaultThemeModeKey = stringPreferencesKey("theme_mode")

    private fun keyFor(uid: String?) =
        if (uid.isNullOrBlank()) defaultThemeModeKey else stringPreferencesKey("theme_mode_$uid")

    fun themeModeFor(uid: String?): Flow<ThemeMode> =
        context.applicationContext.huzaifchatDataStore.data.map { prefs ->
            val raw = prefs[keyFor(uid)] ?: prefs[defaultThemeModeKey]
            ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
        }

    suspend fun setThemeModeFor(uid: String?, mode: ThemeMode) {
        context.applicationContext.huzaifchatDataStore.edit { prefs ->
            prefs[keyFor(uid)] = mode.name
        }
    }

    fun accentPaletteFor(uid: String?): Flow<AppAccentPalette> =
        context.applicationContext.huzaifchatDataStore.data.map { prefs ->
            val raw = if (uid.isNullOrBlank()) null else prefs[stringPreferencesKey("app_accent_$uid")]
            AppAccentPalette.fromKey(raw)
        }

    suspend fun setAccentPaletteFor(uid: String, palette: AppAccentPalette) {
        context.applicationContext.huzaifchatDataStore.edit { prefs ->
            prefs[stringPreferencesKey("app_accent_$uid")] = palette.key
        }
    }

    fun chatThemeFor(uid: String, chatId: String): Flow<String> =
        context.applicationContext.huzaifchatDataStore.data.map { prefs ->
            prefs[stringPreferencesKey("chat_theme_${uid}_$chatId")]
                ?: prefs[stringPreferencesKey("default_chat_theme_$uid")]
                ?: "default"
        }

    suspend fun setChatThemeFor(uid: String, chatId: String, themeKey: String) {
        context.applicationContext.huzaifchatDataStore.edit { prefs ->
            prefs[stringPreferencesKey("chat_theme_${uid}_$chatId")] = themeKey
        }
    }

    fun chatUiSettingsFor(uid: String): Flow<ChatUiSettings> =
        context.applicationContext.huzaifchatDataStore.data.map { prefs ->
            val reactionsRaw = prefs[stringPreferencesKey("default_reactions_$uid")]
            val reactions = reactionsRaw?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
                ?.takeIf { it.isNotEmpty() } ?: QuickReactionEmojis
            ChatUiSettings(
                enterIsSend = prefs[booleanPreferencesKey("enter_is_send_$uid")] ?: false,
                mediaVisibility = prefs[booleanPreferencesKey("media_visibility_$uid")] ?: true,
                fontSize = FontSizeOption.fromWire(prefs[stringPreferencesKey("font_size_$uid")]),
                defaultReactions = reactions,
                defaultChatTheme = prefs[stringPreferencesKey("default_chat_theme_$uid")] ?: "default",
                appAccent = AppAccentPalette.fromKey(prefs[stringPreferencesKey("app_accent_$uid")]),
                appIcon = AppIconDesign.fromKey(prefs[stringPreferencesKey("app_icon_$uid")]),
                keepChatsArchived = prefs[booleanPreferencesKey("keep_chats_archived_$uid")] ?: true,
            )
        }

    suspend fun setEnterIsSend(uid: String, enabled: Boolean) {
        context.applicationContext.huzaifchatDataStore.edit { it[booleanPreferencesKey("enter_is_send_$uid")] = enabled }
    }

    suspend fun setMediaVisibility(uid: String, enabled: Boolean) {
        context.applicationContext.huzaifchatDataStore.edit { it[booleanPreferencesKey("media_visibility_$uid")] = enabled }
    }

    suspend fun setFontSize(uid: String, option: FontSizeOption) {
        context.applicationContext.huzaifchatDataStore.edit { it[stringPreferencesKey("font_size_$uid")] = option.wireValue }
    }

    suspend fun setDefaultReactions(uid: String, emojis: List<String>) {
        val clean = emojis.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(6)
            .ifEmpty { QuickReactionEmojis }
        context.applicationContext.huzaifchatDataStore.edit {
            it[stringPreferencesKey("default_reactions_$uid")] = clean.joinToString(",")
        }
    }

    suspend fun setDefaultChatTheme(uid: String, themeKey: String) {
        context.applicationContext.huzaifchatDataStore.edit { it[stringPreferencesKey("default_chat_theme_$uid")] = themeKey }
    }

    suspend fun setAppIcon(uid: String, icon: AppIconDesign) {
        context.applicationContext.huzaifchatDataStore.edit { it[stringPreferencesKey("app_icon_$uid")] = icon.key }
    }

    suspend fun setKeepChatsArchived(uid: String, enabled: Boolean) {
        context.applicationContext.huzaifchatDataStore.edit { it[booleanPreferencesKey("keep_chats_archived_$uid")] = enabled }
    }

    suspend fun clearForAccount(uid: String) {
        context.applicationContext.huzaifchatDataStore.edit { prefs ->
            val suffixes = listOf(
                "theme_mode_$uid",
                "enter_is_send_$uid",
                "media_visibility_$uid",
                "font_size_$uid",
                "default_reactions_$uid",
                "default_chat_theme_$uid",
                "app_accent_$uid",
                "app_icon_$uid",
                "keep_chats_archived_$uid",
            )
            val keysToRemove = prefs.asMap().keys.filter { key ->
                key.name in suffixes || key.name.startsWith("chat_theme_${uid}_")
            }
            keysToRemove.forEach { prefs.remove(it) }
        }
    }
}
