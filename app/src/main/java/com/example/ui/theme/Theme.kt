package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark"),
}

@Immutable
data class HuzaifchatColors(
    val outgoingBubble: Color,
    val onOutgoingBubble: Color,
    val incomingBubble: Color,
    val onIncomingBubble: Color,
    val chatCanvas: Color,
    val replyAccentOutgoing: Color,
    val replyAccentIncoming: Color,
    val onlineDot: Color,
    val readTick: Color,
    val mutedTick: Color,
    val unreadBadge: Color,
    val onUnreadBadge: Color,
    val isDark: Boolean,
)

private val LightChatColors = HuzaifchatColors(
    outgoingBubble = OutgoingBubbleLight,
    onOutgoingBubble = OnOutgoingBubbleLight,
    incomingBubble = IncomingBubbleLight,
    onIncomingBubble = OnIncomingBubbleLight,
    chatCanvas = ChatCanvasLight,
    replyAccentOutgoing = ReplyAccentOutgoingLight,
    replyAccentIncoming = ReplyAccentIncomingLight,
    onlineDot = OnlineGreenLight,
    readTick = ReadBlueLight,
    mutedTick = TickMutedLight,
    unreadBadge = UnreadBadgeLight,
    onUnreadBadge = Color.White,
    isDark = false,
)

private val DarkChatColors = HuzaifchatColors(
    outgoingBubble = OutgoingBubbleDark,
    onOutgoingBubble = OnOutgoingBubbleDark,
    incomingBubble = IncomingBubbleDark,
    onIncomingBubble = OnIncomingBubbleDark,
    chatCanvas = ChatCanvasDark,
    replyAccentOutgoing = ReplyAccentOutgoingDark,
    replyAccentIncoming = ReplyAccentIncomingDark,
    onlineDot = OnlineGreenDark,
    readTick = ReadBlueDark,
    mutedTick = TickMutedDark,
    unreadBadge = UnreadBadgeDark,
    onUnreadBadge = Color(0xFF003734),
    isDark = true,
)

val LocalHuzaifchatColors = staticCompositionLocalOf { LightChatColors }

private val LightColorScheme = lightColorScheme(
    primary = TealPrimaryLight,
    onPrimary = TealOnPrimaryLight,
    primaryContainer = TealContainerLight,
    onPrimaryContainer = TealOnContainerLight,
    secondary = CoralSecondaryLight,
    onSecondary = CoralOnSecondaryLight,
    secondaryContainer = CoralContainerLight,
    onSecondaryContainer = CoralOnContainerLight,
    tertiary = SlateTertiaryLight,
    onTertiary = SlateOnTertiaryLight,
    tertiaryContainer = SlateContainerLight,
    onTertiaryContainer = SlateOnContainerLight,
    background = BgLight,
    onBackground = OnBgLight,
    surface = SurfaceLight,
    onSurface = OnBgLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    surfaceContainerLowest = SurfaceLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceVariantLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = TealPrimaryDark,
    onPrimary = TealOnPrimaryDark,
    primaryContainer = TealContainerDark,
    onPrimaryContainer = TealOnContainerDark,
    secondary = CoralSecondaryDark,
    onSecondary = CoralOnSecondaryDark,
    secondaryContainer = CoralContainerDark,
    onSecondaryContainer = CoralOnContainerDark,
    tertiary = SlateTertiaryDark,
    onTertiary = SlateOnTertiaryDark,
    tertiaryContainer = SlateContainerDark,
    onTertiaryContainer = SlateOnContainerDark,
    background = BgDark,
    onBackground = OnBgDark,
    surface = SurfaceDark,
    onSurface = OnBgDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceContainerLowest = BgDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceVariantDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun HuzaifchatTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentPalette: com.example.data.AppAccentPalette = com.example.data.AppAccentPalette.TEAL,
    content: @Composable () -> Unit,
) {
    val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val baseScheme = if (useDarkTheme) DarkColorScheme else LightColorScheme
    val baseChatColors = if (useDarkTheme) DarkChatColors else LightChatColors

    val colorScheme = if (accentPalette == com.example.data.AppAccentPalette.TEAL) {
        baseScheme
    } else if (useDarkTheme) {
        baseScheme.copy(
            primary = Color(accentPalette.primaryDarkHex),
            primaryContainer = Color(accentPalette.containerDarkHex),
            onPrimaryContainer = Color(0xFFF3F4F6),
        )
    } else {
        baseScheme.copy(
            primary = Color(accentPalette.primaryLightHex),
            primaryContainer = Color(accentPalette.containerLightHex),
            onPrimaryContainer = Color(0xFF111827),
        )
    }

    val chatColors = if (accentPalette == com.example.data.AppAccentPalette.TEAL) {
        baseChatColors
    } else if (useDarkTheme) {
        baseChatColors.copy(
            outgoingBubble = Color(accentPalette.containerDarkHex),
            replyAccentOutgoing = Color(accentPalette.primaryDarkHex),
            unreadBadge = Color(accentPalette.primaryDarkHex),
        )
    } else {
        baseChatColors.copy(
            outgoingBubble = Color(accentPalette.containerLightHex),
            replyAccentOutgoing = Color(accentPalette.primaryLightHex),
            unreadBadge = Color(accentPalette.primaryLightHex),
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        LaunchedEffect(useDarkTheme, view) {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDarkTheme
                controller.isAppearanceLightNavigationBars = !useDarkTheme
            }
        }
    }

    CompositionLocalProvider(LocalHuzaifchatColors provides chatColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content,
        )
    }
}
