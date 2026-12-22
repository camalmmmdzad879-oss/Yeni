package com.example.core.database

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow

class HiddenAppRepository(private val dao: HiddenAppDao) {
    val hiddenApps: Flow<List<HiddenAppEntity>> = dao.observeAll()

    suspend fun hideApp(packageName: String, activityName: String, label: String): Result<Unit> =
        runCatching { dao.insert(HiddenAppEntity(packageName, activityName, label)) }

    suspend fun restoreApp(packageName: String): Result<Unit> =
        runCatching { dao.deleteByPackage(packageName) }

    suspend fun isHidden(packageName: String): Boolean =
        runCatching { dao.isHidden(packageName) }.getOrDefault(false)

    suspend fun getAllOnce(): List<HiddenAppEntity> =
        runCatching { dao.getAllOnce() }.getOrDefault(emptyList())
}

class HomeLayoutRepository(
    private val db: SecretVaultDatabase,
    private val dao: HomeItemDao
) {
    val homeItems: Flow<List<HomeItemEntity>> = dao.observeAll()

    suspend fun addItem(item: HomeItemEntity): Result<Long> =
        runCatching { dao.insert(item) }

    suspend fun updateItem(item: HomeItemEntity): Result<Unit> =
        runCatching { dao.update(item) }

    suspend fun removeById(id: Long): Result<Unit> =
        runCatching { dao.deleteById(id) }

    suspend fun removeByPackage(packageName: String): Result<Unit> =
        runCatching { dao.deleteByPackage(packageName) }

    suspend fun getAllOnce(): List<HomeItemEntity> =
        runCatching { dao.getAllOnce() }.getOrDefault(emptyList())

    suspend fun replaceAll(items: List<HomeItemEntity>): Result<Unit> = runCatching {
        db.withTransaction {
            dao.clearAll()
            if (items.isNotEmpty()) {
                dao.insertAll(items)
            }
        }
    }

    suspend fun swapPositions(first: HomeItemEntity, second: HomeItemEntity): Result<Unit> =
        runCatching {
            db.withTransaction {
                dao.update(
                    first.copy(
                        pageIndex = second.pageIndex,
                        row = second.row,
                        col = second.col,
                        isDock = second.isDock,
                        dockOrder = second.dockOrder
                    )
                )
                dao.update(
                    second.copy(
                        pageIndex = first.pageIndex,
                        row = first.row,
                        col = first.col,
                        isDock = first.isDock,
                        dockOrder = first.dockOrder
                    )
                )
            }
        }
}

class WidgetRepository(private val dao: WidgetPlacementDao) {
    val widgets: Flow<List<WidgetPlacementEntity>> = dao.observeAll()

    suspend fun saveWidget(widget: WidgetPlacementEntity): Result<Unit> =
        runCatching { dao.insert(widget) }

    suspend fun updateWidget(widget: WidgetPlacementEntity): Result<Unit> =
        runCatching { dao.update(widget) }

    suspend fun removeWidget(appWidgetId: Int): Result<Unit> =
        runCatching { dao.deleteById(appWidgetId) }

    suspend fun getAllOnce(): List<WidgetPlacementEntity> =
        runCatching { dao.getAllOnce() }.getOrDefault(emptyList())
}

class NoteRepository(private val dao: NoteDao) {
    val notes: Flow<List<NoteEntity>> = dao.observeAll()

    suspend fun saveNote(title: String, content: String, isPinned: Boolean = false): Result<Long> =
        runCatching {
            val now = System.currentTimeMillis()
            dao.insert(
                NoteEntity(
                    title = title.trim().ifBlank { "Untitled Note" },
                    content = content.trim(),
                    createdAt = now,
                    updatedAt = now,
                    isPinned = isPinned
                )
            )
        }

    suspend fun updateNote(note: NoteEntity): Result<Unit> = runCatching {
        dao.update(
            note.copy(
                title = note.title.trim().ifBlank { "Untitled Note" },
                content = note.content.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteNote(id: Long): Result<Unit> =
        runCatching { dao.deleteById(id) }

    suspend fun getAllOnce(): List<NoteEntity> =
        runCatching { dao.getAllOnce() }.getOrDefault(emptyList())
}

class SecurityEventRepository(private val dao: SecurityEventDao) {
    val events: Flow<List<SecurityEventEntity>> = dao.observeAll()

    suspend fun logEvent(
        eventType: String,
        consecutiveFailures: Int,
        details: String,
        captureFileName: String? = null
    ): Result<Long> = runCatching {
        dao.insert(
            SecurityEventEntity(
                timestamp = System.currentTimeMillis(),
                eventType = eventType,
                consecutiveFailures = consecutiveFailures,
                details = details,
                captureFileName = captureFileName
            )
        )
    }

    suspend fun deleteEvent(id: Long): Result<Unit> =
        runCatching { dao.deleteById(id) }

    suspend fun clearAll(): Result<Unit> =
        runCatching { dao.clearAll() }

    suspend fun getAllOnce(): List<SecurityEventEntity> =
        runCatching { dao.getAllOnce() }.getOrDefault(emptyList())
}

class AppUsageRepository(private val dao: AppUsageDao) {
    fun observeRecent(limit: Int = 8): Flow<List<AppUsageEntity>> = dao.observeRecent(limit)

    suspend fun recordLaunch(packageName: String, label: String): Result<Unit> = runCatching {
        val existing = dao.getByPackage(packageName)
        val count = (existing?.launchCount ?: 0) + 1
        dao.upsert(
            AppUsageEntity(
                packageName = packageName,
                label = label,
                lastLaunchedAt = System.currentTimeMillis(),
                launchCount = count
            )
        )
    }

    suspend fun removeByPackage(packageName: String): Result<Unit> =
        runCatching { dao.deleteByPackage(packageName) }
}
