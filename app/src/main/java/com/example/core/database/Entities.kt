package com.example.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "hidden_apps")
data class HiddenAppEntity(
    @PrimaryKey val packageName: String,
    val activityName: String,
    val label: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "home_items")
data class HomeItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val packageName: String,
    val activityName: String,
    val label: String,
    val pageIndex: Int = 0,
    val row: Int = 0,
    val col: Int = 0,
    val isDock: Boolean = false,
    val dockOrder: Int = 0,
    val isFavorite: Boolean = false
)

@Entity(tableName = "widget_placements")
data class WidgetPlacementEntity(
    @PrimaryKey val appWidgetId: Int,
    val providerPackage: String,
    val providerClass: String,
    val label: String,
    val pageIndex: Int = 0,
    val row: Int = 0,
    val col: Int = 0,
    val spanX: Int = 4,
    val spanY: Int = 2,
    val minWidthDp: Int = 200,
    val minHeightDp: Int = 110,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false
)

@Entity(tableName = "security_events")
data class SecurityEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val eventType: String,
    val consecutiveFailures: Int = 0,
    val details: String,
    val captureFileName: String? = null
)

@Entity(tableName = "app_usage")
data class AppUsageEntity(
    @PrimaryKey val packageName: String,
    val label: String,
    val lastLaunchedAt: Long = System.currentTimeMillis(),
    val launchCount: Int = 1
)
