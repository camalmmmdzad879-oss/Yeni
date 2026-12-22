package com.example.core.common

import com.example.core.database.HomeItemEntity
import com.example.core.database.NoteEntity
import org.json.JSONArray
import org.json.JSONObject

data class BackupSnapshot(
    val schemaVersion: Int,
    val exportedAt: Long,
    val preferences: LauncherPreferences,
    val homeItems: List<HomeItemEntity>,
    val notes: List<NoteEntity>
)

/**
 * Exports and imports non-sensitive launcher configuration, layout, and notes.
 * Plaintext PINs, password hashes, salts, recovery codes, and Keystore keys are NEVER included.
 */
object BackupManager {
    const val CURRENT_SCHEMA_VERSION = 1

    fun exportToJson(
        preferences: LauncherPreferences,
        homeItems: List<HomeItemEntity>,
        notes: List<NoteEntity>
    ): String {
        val root = JSONObject()
        root.put("schemaVersion", CURRENT_SCHEMA_VERSION)
        root.put("app", "SECRET VAULT")
        root.put("exportedAt", System.currentTimeMillis())

        val prefsObj = JSONObject().apply {
            put("themeMode", preferences.themeMode.name)
            put("accentPreset", preferences.accentPreset.name)
            put("wallpaperPreset", if (preferences.wallpaperPreset == WallpaperPreset.CUSTOM) WallpaperPreset.OBSIDIAN.name else preferences.wallpaperPreset.name)
            put("iconSizeDp", preferences.iconSizeDp)
            put("gridColumns", preferences.gridColumns)
            put("gridRows", preferences.gridRows)
            put("showIconLabels", preferences.showIconLabels)
            put("fontPreset", preferences.fontPreset.name)
            put("animationsEnabled", preferences.animationsEnabled)
            put("widgetTransparency", preferences.widgetTransparency.toDouble())
            put("widgetCardStyle", preferences.widgetCardStyle.name)
            put("dockEnabled", preferences.dockEnabled)
            put("dockMaxIcons", preferences.dockMaxIcons)
            put("dockShowLabels", preferences.dockShowLabels)
            put("homePageCount", preferences.homePageCount)
            put("defaultHomePage", preferences.defaultHomePage)
            put("threeTapEnabled", preferences.threeTapEnabled)
            put("threeTapIntervalMs", preferences.threeTapIntervalMs)
            put("stealthModeEnabled", preferences.stealthModeEnabled)
            put("autoLockSeconds", preferences.autoLockSeconds)
            put("biometricEnabled", preferences.biometricEnabled)
            put("intruderThreshold", preferences.intruderThreshold)
            put("drawerColumns", preferences.drawerColumns)
            put("drawerShowRecent", preferences.drawerShowRecent)
            put("showCalendarStrip", preferences.showCalendarStrip)
            put("showQuickNotesCard", preferences.showQuickNotesCard)
            put("showMusicCard", preferences.showMusicCard)
            put("use24HourClock", preferences.use24HourClock)
        }
        root.put("preferences", prefsObj)

        val homeArray = JSONArray()
        homeItems.forEach { item ->
            homeArray.put(
                JSONObject().apply {
                    put("packageName", item.packageName)
                    put("activityName", item.activityName)
                    put("label", item.label)
                    put("pageIndex", item.pageIndex)
                    put("row", item.row)
                    put("col", item.col)
                    put("isDock", item.isDock)
                    put("dockOrder", item.dockOrder)
                    put("isFavorite", item.isFavorite)
                }
            )
        }
        root.put("homeItems", homeArray)

        val notesArray = JSONArray()
        notes.forEach { note ->
            notesArray.put(
                JSONObject().apply {
                    put("title", note.title)
                    put("content", note.content)
                    put("createdAt", note.createdAt)
                    put("updatedAt", note.updatedAt)
                    put("isPinned", note.isPinned)
                }
            )
        }
        root.put("notes", notesArray)

        return root.toString(2)
    }

    fun importFromJson(rawJson: String): Result<BackupSnapshot> = runCatching {
        val root = JSONObject(rawJson)
        val version = root.optInt("schemaVersion", 0)
        require(version in 1..CURRENT_SCHEMA_VERSION) {
            "Unsupported backup schema version: $version"
        }

        val p = root.optJSONObject("preferences") ?: JSONObject()
        val preferences = LauncherPreferences(
            themeMode = enumOrDefault(p.optString("themeMode"), ThemeMode.AMOLED),
            accentPreset = enumOrDefault(p.optString("accentPreset"), AccentPreset.ICE_CYAN),
            wallpaperPreset = enumOrDefault(p.optString("wallpaperPreset"), WallpaperPreset.OBSIDIAN),
            customWallpaperUri = null,
            iconSizeDp = p.optInt("iconSizeDp", 52).coerceIn(40, 68),
            gridColumns = p.optInt("gridColumns", 4).coerceIn(3, 6),
            gridRows = p.optInt("gridRows", 5).coerceIn(4, 7),
            showIconLabels = p.optBoolean("showIconLabels", true),
            fontPreset = enumOrDefault(p.optString("fontPreset"), FontPreset.SPACE_GROTESK),
            animationsEnabled = p.optBoolean("animationsEnabled", true),
            widgetTransparency = p.optDouble("widgetTransparency", 0.72).toFloat().coerceIn(0.15f, 1.0f),
            widgetCardStyle = enumOrDefault(p.optString("widgetCardStyle"), WidgetCardStyle.GLASS),
            dockEnabled = p.optBoolean("dockEnabled", true),
            dockMaxIcons = p.optInt("dockMaxIcons", 4).coerceIn(3, 5),
            dockShowLabels = p.optBoolean("dockShowLabels", false),
            homePageCount = p.optInt("homePageCount", 2).coerceIn(1, 5),
            defaultHomePage = p.optInt("defaultHomePage", 0).coerceIn(0, 4),
            threeTapEnabled = p.optBoolean("threeTapEnabled", true),
            threeTapIntervalMs = p.optInt("threeTapIntervalMs", 950).coerceIn(350, 1800),
            stealthModeEnabled = p.optBoolean("stealthModeEnabled", true),
            autoLockSeconds = p.optInt("autoLockSeconds", 30).coerceIn(0, 600),
            biometricEnabled = p.optBoolean("biometricEnabled", true),
            intruderThreshold = p.optInt("intruderThreshold", 2).coerceIn(2, 5),
            drawerColumns = p.optInt("drawerColumns", 4).coerceIn(3, 5),
            drawerShowRecent = p.optBoolean("drawerShowRecent", true),
            showCalendarStrip = p.optBoolean("showCalendarStrip", true),
            showQuickNotesCard = p.optBoolean("showQuickNotesCard", true),
            showMusicCard = p.optBoolean("showMusicCard", true),
            use24HourClock = p.optBoolean("use24HourClock", true)
        )

        val homeItems = mutableListOf<HomeItemEntity>()
        val homeArray = root.optJSONArray("homeItems") ?: JSONArray()
        for (i in 0 until homeArray.length()) {
            val obj = homeArray.optJSONObject(i) ?: continue
            val pkg = obj.optString("packageName").takeIf { it.isNotBlank() } ?: continue
            val act = obj.optString("activityName")
            val label = obj.optString("label").ifBlank { pkg }
            homeItems.add(
                HomeItemEntity(
                    packageName = pkg,
                    activityName = act,
                    label = label,
                    pageIndex = obj.optInt("pageIndex", 0).coerceIn(0, 4),
                    row = obj.optInt("row", 0).coerceIn(0, 7),
                    col = obj.optInt("col", 0).coerceIn(0, 6),
                    isDock = obj.optBoolean("isDock", false),
                    dockOrder = obj.optInt("dockOrder", 0).coerceAtLeast(0),
                    isFavorite = obj.optBoolean("isFavorite", false)
                )
            )
        }

        val notes = mutableListOf<NoteEntity>()
        val notesArray = root.optJSONArray("notes") ?: JSONArray()
        for (i in 0 until notesArray.length()) {
            val obj = notesArray.optJSONObject(i) ?: continue
            val title = obj.optString("title").ifBlank { "Untitled Note" }
            val content = obj.optString("content")
            val now = System.currentTimeMillis()
            notes.add(
                NoteEntity(
                    title = title,
                    content = content,
                    createdAt = obj.optLong("createdAt", now),
                    updatedAt = obj.optLong("updatedAt", now),
                    isPinned = obj.optBoolean("isPinned", false)
                )
            )
        }

        BackupSnapshot(
            schemaVersion = version,
            exportedAt = root.optLong("exportedAt", System.currentTimeMillis()),
            preferences = preferences,
            homeItems = homeItems,
            notes = notes
        )
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String, fallback: T): T {
        if (raw.isBlank()) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }
}
