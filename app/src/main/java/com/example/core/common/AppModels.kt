package com.example.core.common

import android.content.Intent
import android.graphics.drawable.Drawable

enum class ThemeMode(val label: String) {
    AMOLED("AMOLED Black"),
    DARK("Graphite Dark"),
    LIGHT("Platinum Light")
}

enum class AccentPreset(val label: String, val colorHex: Long) {
    ICE_CYAN("Ice Cyan", 0xFF56E0F5),
    SILVER("Titanium Silver", 0xFFC5D0DE),
    EMERALD("Signal Emerald", 0xFF39D996),
    SAPPHIRE("Cobalt Blue", 0xFF60A5FA),
    AMBER("Warm Amber", 0xFFF5B54D),
    VIOLET("Slate Violet", 0xFFA78BFA)
}

enum class WallpaperPreset(val label: String) {
    OBSIDIAN("Obsidian Wave"),
    GRAPHITE("Graphite Monolith"),
    AURORA("Silver Aurora"),
    PURE_BLACK("Pure AMOLED"),
    CUSTOM("Custom Image")
}

enum class FontPreset(val label: String) {
    SPACE_GROTESK("Space Grotesk"),
    INTER("Inter"),
    JETBRAINS_MONO("JetBrains Mono")
}

enum class WidgetCardStyle(val label: String) {
    GLASS("Frosted Glass"),
    SOLID("Solid Graphite"),
    MINIMAL("Minimal Border")
}

data class LauncherPreferences(
    val themeMode: ThemeMode = ThemeMode.AMOLED,
    val accentPreset: AccentPreset = AccentPreset.ICE_CYAN,
    val wallpaperPreset: WallpaperPreset = WallpaperPreset.OBSIDIAN,
    val customWallpaperUri: String? = null,
    val iconSizeDp: Int = 52,
    val gridColumns: Int = 4,
    val gridRows: Int = 5,
    val showIconLabels: Boolean = true,
    val fontPreset: FontPreset = FontPreset.SPACE_GROTESK,
    val animationsEnabled: Boolean = true,
    val widgetTransparency: Float = 0.72f,
    val widgetCardStyle: WidgetCardStyle = WidgetCardStyle.GLASS,
    val dockEnabled: Boolean = true,
    val dockMaxIcons: Int = 4,
    val dockShowLabels: Boolean = false,
    val homePageCount: Int = 2,
    val defaultHomePage: Int = 0,
    val threeTapEnabled: Boolean = true,
    val threeTapIntervalMs: Int = 950,
    val stealthModeEnabled: Boolean = true,
    val autoLockSeconds: Int = 30,
    val biometricEnabled: Boolean = true,
    val intruderThreshold: Int = 2,
    val selectedIconPackPackage: String? = null,
    val drawerColumns: Int = 4,
    val drawerShowRecent: Boolean = true,
    val showCalendarStrip: Boolean = true,
    val showQuickNotesCard: Boolean = true,
    val showMusicCard: Boolean = true,
    val use24HourClock: Boolean = true
)

data class InstalledApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: Drawable? = null,
    val launchIntent: Intent? = null,
    val isSystemApp: Boolean = false
) {
    val componentKey: String get() = "$packageName/$activityName"
}

data class IconPackInfo(
    val packageName: String,
    val label: String
)

data class BatteryState(
    val percentage: Int = -1,
    val isCharging: Boolean = false,
    val statusLabel: String = "Unknown"
)

data class MediaSessionState(
    val isAccessGranted: Boolean = false,
    val hasActiveSession: Boolean = false,
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val sourcePackage: String = "",
    val albumArt: android.graphics.Bitmap? = null
)

data class SecurityStateSnapshot(
    val isPinConfigured: Boolean = false,
    val isVaultUnlocked: Boolean = false,
    val consecutiveFailures: Int = 0,
    val lockoutRemainingSeconds: Int = 0,
    val shouldPromptIntruderCapture: Boolean = false
)
