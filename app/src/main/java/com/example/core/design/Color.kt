package com.example.core.design

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.example.core.common.AccentPreset
import com.example.core.common.ThemeMode

val AmoledBlack = Color(0xFF000000)
val ObsidianBase = Color(0xFF050608)
val GraphiteSurface = Color(0xFF0E1117)
val GraphiteElevated = Color(0xFF161A23)
val GraphiteStroke = Color(0xFF282E3A)
val TitaniumSilver = Color(0xFFC9D1DC)
val MistWhite = Color(0xFFF2F5F9)
val SlateMuted = Color(0xFF8B94A5)
val DangerCrimson = Color(0xFFEF5350)
val SignalGreen = Color(0xFF39D996)

fun buildColorScheme(themeMode: ThemeMode, accentPreset: AccentPreset): ColorScheme {
    val accent = Color(accentPreset.colorHex)
    return when (themeMode) {
        ThemeMode.AMOLED -> darkColorScheme(
            primary = accent,
            onPrimary = Color(0xFF04070B),
            primaryContainer = accent.copy(alpha = 0.16f),
            onPrimaryContainer = accent,
            secondary = TitaniumSilver,
            onSecondary = Color(0xFF0B0E14),
            secondaryContainer = Color(0xFF1C212C),
            onSecondaryContainer = MistWhite,
            tertiary = SignalGreen,
            onTertiary = Color(0xFF04140D),
            background = AmoledBlack,
            onBackground = MistWhite,
            surface = ObsidianBase,
            onSurface = MistWhite,
            surfaceVariant = GraphiteSurface,
            onSurfaceVariant = SlateMuted,
            surfaceContainerLowest = AmoledBlack,
            surfaceContainerLow = Color(0xFF0A0C11),
            surfaceContainer = GraphiteSurface,
            surfaceContainerHigh = GraphiteElevated,
            surfaceContainerHighest = Color(0xFF1F2532),
            outline = GraphiteStroke,
            outlineVariant = Color(0xFF1C212C),
            error = DangerCrimson,
            onError = Color(0xFF1C0404),
            errorContainer = Color(0xFF3B1517),
            onErrorContainer = Color(0xFFFFB4AB)
        )

        ThemeMode.DARK -> darkColorScheme(
            primary = accent,
            onPrimary = Color(0xFF05080D),
            primaryContainer = accent.copy(alpha = 0.2f),
            onPrimaryContainer = MistWhite,
            secondary = TitaniumSilver,
            onSecondary = Color(0xFF0F131A),
            secondaryContainer = Color(0xFF232936),
            onSecondaryContainer = MistWhite,
            tertiary = SignalGreen,
            onTertiary = Color(0xFF04140D),
            background = Color(0xFF0C0F16),
            onBackground = MistWhite,
            surface = Color(0xFF11151F),
            onSurface = MistWhite,
            surfaceVariant = Color(0xFF1A202E),
            onSurfaceVariant = Color(0xFF9BA4B5),
            surfaceContainerLowest = Color(0xFF0A0D13),
            surfaceContainerLow = Color(0xFF11151F),
            surfaceContainer = Color(0xFF171C28),
            surfaceContainerHigh = Color(0xFF1E2433),
            surfaceContainerHighest = Color(0xFF272E40),
            outline = Color(0xFF313949),
            outlineVariant = Color(0xFF212735),
            error = DangerCrimson,
            onError = Color(0xFF1C0404)
        )

        ThemeMode.LIGHT -> lightColorScheme(
            primary = Color(0xFF0B6E82).takeIf { accentPreset == AccentPreset.ICE_CYAN } ?: accent.copy(
                red = (accent.red * 0.65f).coerceIn(0f, 1f),
                green = (accent.green * 0.65f).coerceIn(0f, 1f),
                blue = (accent.blue * 0.65f).coerceIn(0f, 1f)
            ),
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.18f),
            onPrimaryContainer = Color(0xFF0D141C),
            secondary = Color(0xFF475569),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE2E8F0),
            onSecondaryContainer = Color(0xFF0F172A),
            tertiary = Color(0xFF0D9488),
            onTertiary = Color.White,
            background = Color(0xFFF3F5F9),
            onBackground = Color(0xFF0C1118),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0C1118),
            surfaceVariant = Color(0xFFE9EDF3),
            onSurfaceVariant = Color(0xFF525E70),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF8FAFC),
            surfaceContainer = Color(0xFFF1F4F8),
            surfaceContainerHigh = Color(0xFFE7ECF2),
            surfaceContainerHighest = Color(0xFFDCE2EB),
            outline = Color(0xFFCBD5E1),
            outlineVariant = Color(0xFFE2E8F0),
            error = Color(0xFFDC2626),
            onError = Color.White
        )
    }
}
