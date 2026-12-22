package com.example.core.common

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.launcherDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "secret_vault_launcher_prefs"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val WALLPAPER_PRESET = stringPreferencesKey("wallpaper_preset")
        val CUSTOM_WALLPAPER_URI = stringPreferencesKey("custom_wallpaper_uri")
        val ICON_SIZE_DP = intPreferencesKey("icon_size_dp")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")
        val GRID_ROWS = intPreferencesKey("grid_rows")
        val SHOW_ICON_LABELS = booleanPreferencesKey("show_icon_labels")
        val FONT_PRESET = stringPreferencesKey("font_preset")
        val ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
        val WIDGET_TRANSPARENCY = floatPreferencesKey("widget_transparency")
        val WIDGET_CARD_STYLE = stringPreferencesKey("widget_card_style")
        val DOCK_ENABLED = booleanPreferencesKey("dock_enabled")
        val DOCK_MAX_ICONS = intPreferencesKey("dock_max_icons")
        val DOCK_SHOW_LABELS = booleanPreferencesKey("dock_show_labels")
        val HOME_PAGE_COUNT = intPreferencesKey("home_page_count")
        val DEFAULT_HOME_PAGE = intPreferencesKey("default_home_page")
        val THREE_TAP_ENABLED = booleanPreferencesKey("three_tap_enabled")
        val THREE_TAP_INTERVAL_MS = intPreferencesKey("three_tap_interval_ms")
        val STEALTH_MODE_ENABLED = booleanPreferencesKey("stealth_mode_enabled")
        val AUTO_LOCK_SECONDS = intPreferencesKey("auto_lock_seconds")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val INTRUDER_THRESHOLD = intPreferencesKey("intruder_threshold")
        val ICON_PACK_PACKAGE = stringPreferencesKey("icon_pack_package")
        val DRAWER_COLUMNS = intPreferencesKey("drawer_columns")
        val DRAWER_SHOW_RECENT = booleanPreferencesKey("drawer_show_recent")
        val SHOW_CALENDAR_STRIP = booleanPreferencesKey("show_calendar_strip")
        val SHOW_QUICK_NOTES_CARD = booleanPreferencesKey("show_quick_notes_card")
        val SHOW_MUSIC_CARD = booleanPreferencesKey("show_music_card")
        val USE_24_HOUR_CLOCK = booleanPreferencesKey("use_24_hour_clock")
    }

    val preferences: Flow<LauncherPreferences> = context.launcherDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { p ->
            LauncherPreferences(
                themeMode = safeEnum(p[Keys.THEME_MODE], ThemeMode.AMOLED),
                accentPreset = safeEnum(p[Keys.ACCENT_PRESET], AccentPreset.ICE_CYAN),
                wallpaperPreset = safeEnum(p[Keys.WALLPAPER_PRESET], WallpaperPreset.OBSIDIAN),
                customWallpaperUri = p[Keys.CUSTOM_WALLPAPER_URI],
                iconSizeDp = (p[Keys.ICON_SIZE_DP] ?: 52).coerceIn(40, 68),
                gridColumns = (p[Keys.GRID_COLUMNS] ?: 4).coerceIn(3, 6),
                gridRows = (p[Keys.GRID_ROWS] ?: 5).coerceIn(4, 7),
                showIconLabels = p[Keys.SHOW_ICON_LABELS] ?: true,
                fontPreset = safeEnum(p[Keys.FONT_PRESET], FontPreset.SPACE_GROTESK),
                animationsEnabled = p[Keys.ANIMATIONS_ENABLED] ?: true,
                widgetTransparency = (p[Keys.WIDGET_TRANSPARENCY] ?: 0.72f).coerceIn(0.15f, 1.0f),
                widgetCardStyle = safeEnum(p[Keys.WIDGET_CARD_STYLE], WidgetCardStyle.GLASS),
                dockEnabled = p[Keys.DOCK_ENABLED] ?: true,
                dockMaxIcons = (p[Keys.DOCK_MAX_ICONS] ?: 4).coerceIn(3, 5),
                dockShowLabels = p[Keys.DOCK_SHOW_LABELS] ?: false,
                homePageCount = (p[Keys.HOME_PAGE_COUNT] ?: 2).coerceIn(1, 5),
                defaultHomePage = (p[Keys.DEFAULT_HOME_PAGE] ?: 0).coerceIn(0, 4),
                threeTapEnabled = p[Keys.THREE_TAP_ENABLED] ?: true,
                threeTapIntervalMs = (p[Keys.THREE_TAP_INTERVAL_MS] ?: 950).coerceIn(350, 1800),
                stealthModeEnabled = p[Keys.STEALTH_MODE_ENABLED] ?: true,
                autoLockSeconds = (p[Keys.AUTO_LOCK_SECONDS] ?: 30).coerceIn(0, 600),
                biometricEnabled = p[Keys.BIOMETRIC_ENABLED] ?: true,
                intruderThreshold = (p[Keys.INTRUDER_THRESHOLD] ?: 2).coerceIn(2, 5),
                selectedIconPackPackage = p[Keys.ICON_PACK_PACKAGE],
                drawerColumns = (p[Keys.DRAWER_COLUMNS] ?: 4).coerceIn(3, 5),
                drawerShowRecent = p[Keys.DRAWER_SHOW_RECENT] ?: true,
                showCalendarStrip = p[Keys.SHOW_CALENDAR_STRIP] ?: true,
                showQuickNotesCard = p[Keys.SHOW_QUICK_NOTES_CARD] ?: true,
                showMusicCard = p[Keys.SHOW_MUSIC_CARD] ?: true,
                use24HourClock = p[Keys.USE_24_HOUR_CLOCK] ?: true
            )
        }

    suspend fun update(transform: (LauncherPreferences) -> LauncherPreferences) {
        context.launcherDataStore.edit { prefs ->
            val current = LauncherPreferences(
                themeMode = safeEnum(prefs[Keys.THEME_MODE], ThemeMode.AMOLED),
                accentPreset = safeEnum(prefs[Keys.ACCENT_PRESET], AccentPreset.ICE_CYAN),
                wallpaperPreset = safeEnum(prefs[Keys.WALLPAPER_PRESET], WallpaperPreset.OBSIDIAN),
                customWallpaperUri = prefs[Keys.CUSTOM_WALLPAPER_URI],
                iconSizeDp = prefs[Keys.ICON_SIZE_DP] ?: 52,
                gridColumns = prefs[Keys.GRID_COLUMNS] ?: 4,
                gridRows = prefs[Keys.GRID_ROWS] ?: 5,
                showIconLabels = prefs[Keys.SHOW_ICON_LABELS] ?: true,
                fontPreset = safeEnum(prefs[Keys.FONT_PRESET], FontPreset.SPACE_GROTESK),
                animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,
                widgetTransparency = prefs[Keys.WIDGET_TRANSPARENCY] ?: 0.72f,
                widgetCardStyle = safeEnum(prefs[Keys.WIDGET_CARD_STYLE], WidgetCardStyle.GLASS),
                dockEnabled = prefs[Keys.DOCK_ENABLED] ?: true,
                dockMaxIcons = prefs[Keys.DOCK_MAX_ICONS] ?: 4,
                dockShowLabels = prefs[Keys.DOCK_SHOW_LABELS] ?: false,
                homePageCount = prefs[Keys.HOME_PAGE_COUNT] ?: 2,
                defaultHomePage = prefs[Keys.DEFAULT_HOME_PAGE] ?: 0,
                threeTapEnabled = prefs[Keys.THREE_TAP_ENABLED] ?: true,
                threeTapIntervalMs = prefs[Keys.THREE_TAP_INTERVAL_MS] ?: 950,
                stealthModeEnabled = prefs[Keys.STEALTH_MODE_ENABLED] ?: true,
                autoLockSeconds = prefs[Keys.AUTO_LOCK_SECONDS] ?: 30,
                biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: true,
                intruderThreshold = prefs[Keys.INTRUDER_THRESHOLD] ?: 2,
                selectedIconPackPackage = prefs[Keys.ICON_PACK_PACKAGE],
                drawerColumns = prefs[Keys.DRAWER_COLUMNS] ?: 4,
                drawerShowRecent = prefs[Keys.DRAWER_SHOW_RECENT] ?: true,
                showCalendarStrip = prefs[Keys.SHOW_CALENDAR_STRIP] ?: true,
                showQuickNotesCard = prefs[Keys.SHOW_QUICK_NOTES_CARD] ?: true,
                showMusicCard = prefs[Keys.SHOW_MUSIC_CARD] ?: true,
                use24HourClock = prefs[Keys.USE_24_HOUR_CLOCK] ?: true
            )
            val updated = transform(current)
            writePreferences(prefs, updated)
        }
    }

    suspend fun replaceAll(updated: LauncherPreferences) {
        context.launcherDataStore.edit { prefs ->
            writePreferences(prefs, updated)
        }
    }

    private fun writePreferences(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        u: LauncherPreferences
    ) {
        prefs[Keys.THEME_MODE] = u.themeMode.name
        prefs[Keys.ACCENT_PRESET] = u.accentPreset.name
        prefs[Keys.WALLPAPER_PRESET] = u.wallpaperPreset.name
        if (u.customWallpaperUri.isNullOrBlank()) {
            prefs.remove(Keys.CUSTOM_WALLPAPER_URI)
        } else {
            prefs[Keys.CUSTOM_WALLPAPER_URI] = u.customWallpaperUri
        }
        prefs[Keys.ICON_SIZE_DP] = u.iconSizeDp.coerceIn(40, 68)
        prefs[Keys.GRID_COLUMNS] = u.gridColumns.coerceIn(3, 6)
        prefs[Keys.GRID_ROWS] = u.gridRows.coerceIn(4, 7)
        prefs[Keys.SHOW_ICON_LABELS] = u.showIconLabels
        prefs[Keys.FONT_PRESET] = u.fontPreset.name
        prefs[Keys.ANIMATIONS_ENABLED] = u.animationsEnabled
        prefs[Keys.WIDGET_TRANSPARENCY] = u.widgetTransparency.coerceIn(0.15f, 1.0f)
        prefs[Keys.WIDGET_CARD_STYLE] = u.widgetCardStyle.name
        prefs[Keys.DOCK_ENABLED] = u.dockEnabled
        prefs[Keys.DOCK_MAX_ICONS] = u.dockMaxIcons.coerceIn(3, 5)
        prefs[Keys.DOCK_SHOW_LABELS] = u.dockShowLabels
        prefs[Keys.HOME_PAGE_COUNT] = u.homePageCount.coerceIn(1, 5)
        prefs[Keys.DEFAULT_HOME_PAGE] = u.defaultHomePage.coerceIn(0, (u.homePageCount - 1).coerceAtLeast(0))
        prefs[Keys.THREE_TAP_ENABLED] = u.threeTapEnabled
        prefs[Keys.THREE_TAP_INTERVAL_MS] = u.threeTapIntervalMs.coerceIn(350, 1800)
        prefs[Keys.STEALTH_MODE_ENABLED] = u.stealthModeEnabled
        prefs[Keys.AUTO_LOCK_SECONDS] = u.autoLockSeconds.coerceIn(0, 600)
        prefs[Keys.BIOMETRIC_ENABLED] = u.biometricEnabled
        prefs[Keys.INTRUDER_THRESHOLD] = u.intruderThreshold.coerceIn(2, 5)
        if (u.selectedIconPackPackage.isNullOrBlank()) {
            prefs.remove(Keys.ICON_PACK_PACKAGE)
        } else {
            prefs[Keys.ICON_PACK_PACKAGE] = u.selectedIconPackPackage
        }
        prefs[Keys.DRAWER_COLUMNS] = u.drawerColumns.coerceIn(3, 5)
        prefs[Keys.DRAWER_SHOW_RECENT] = u.drawerShowRecent
        prefs[Keys.SHOW_CALENDAR_STRIP] = u.showCalendarStrip
        prefs[Keys.SHOW_QUICK_NOTES_CARD] = u.showQuickNotesCard
        prefs[Keys.SHOW_MUSIC_CARD] = u.showMusicCard
        prefs[Keys.USE_24_HOUR_CLOCK] = u.use24HourClock
    }

    private inline fun <reified T : Enum<T>> safeEnum(raw: String?, fallback: T): T {
        if (raw == null) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }
}
