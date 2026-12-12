package com.crazifiedstudios.focuslens.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Colours from the approved design. Text colours meet 4.5:1 on both backgrounds. */
@Immutable
data class Tokens(
    val bg: Color, val surface: Color, val ink: Color, val secondary: Color, val line: Color, val fill: Color, val accent: Color, val onAccent: Color,
    val youtube: Color, val youtubeOther: Color, val game: Color, val other: Color, val good: Color, val warn: Color, val bad: Color, val onBad: Color, val hatch: Color,
)

private val Light = Tokens(
    Color(0xFFF2F2F7), Color.White, Color(0xFF1C1C1E), Color(0xFF5F5F64), Color(0xFFD1D1D6), Color(0xFFE5E5EA), Color(0xFF0066D6), Color.White,
    Color(0xFFE8291F), Color(0xFFD06A5F), Color(0xFF7954C9), Color(0xFF83838D), Color(0xFF1F7A3C), Color(0xFFA85B00), Color(0xFFC9211A), Color.White, Color(0xFFB4B4BD),
)
private val Dark = Tokens(
    Color.Black, Color(0xFF1C1C1E), Color(0xFFF5F5F7), Color(0xFFAEAEB2), Color(0xFF38383A), Color(0xFF2C2C2E), Color(0xFF4DA3FF), Color(0xFF00264D),
    Color(0xFFFF453A), Color(0xFFA2544E), Color(0xFF9D7DF0), Color(0xFF7C7C85), Color(0xFF30D158), Color(0xFFFFB340), Color(0xFFFF6961), Color(0xFF330000), Color(0xFF5C5C62),
)

val LocalTokens = staticCompositionLocalOf { Light }
val colors: Tokens @Composable get() = LocalTokens.current

object Type {
    val big = TextStyle(fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.025).em)
    val title = TextStyle(fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.015).em)
    val number = TextStyle(fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.02).em)
    val section = TextStyle(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 16.sp, lineHeight = 21.sp)
    val bodyMedium = body.copy(fontWeight = FontWeight.Medium)
    val small = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val tiny = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
}

@Composable
fun FocusTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val t = if (dark) Dark else Light
    val base = if (dark) darkColorScheme() else lightColorScheme()
    // Material's own pickers and dialogs follow the same colours.
    val scheme = base.copy(
        primary = t.accent, onPrimary = t.onAccent, primaryContainer = t.fill, onPrimaryContainer = t.ink, secondaryContainer = t.fill, onSecondaryContainer = t.ink,
        tertiaryContainer = t.fill, onTertiaryContainer = t.ink, background = t.bg, onBackground = t.ink, surface = t.surface, onSurface = t.ink,
        surfaceVariant = t.fill, onSurfaceVariant = t.secondary, surfaceContainer = t.surface, surfaceContainerHigh = t.surface, surfaceContainerHighest = t.fill,
        surfaceContainerLow = t.bg, outline = t.secondary, outlineVariant = t.line, error = t.bad,
    )
    CompositionLocalProvider(LocalTokens provides t) { MaterialTheme(scheme, content = content) }
}
