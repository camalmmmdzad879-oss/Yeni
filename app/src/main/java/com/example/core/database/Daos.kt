package com.example.core.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HiddenAppDao {
    @Query("SELECT * FROM hidden_apps ORDER BY label COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<HiddenAppEntity>>

    @Query("SELECT * FROM hidden_apps ORDER BY label COLLATE NOCASE ASC")
    suspend fun getAllOnce(): List<HiddenAppEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: HiddenAppEntity)

    @Query("DELETE FROM hidden_apps WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("SELECT EXISTS(SELECT 1 FROM hidden_apps WHERE packageName = :packageName)")
    suspend fun isHidden(packageName: String): Boolean
}

@Dao
interface HomeItemDao {
    @Query("SELECT * FROM home_items ORDER BY isDock ASC, pageIndex ASC, row ASC, col ASC, dockOrder ASC")
    fun observeAll(): Flow<List<HomeItemEntity>>

    @Query("SELECT * FROM home_items")
    suspend fun getAllOnce(): List<HomeItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: HomeItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<HomeItemEntity>)

    @Update
    suspend fun update(item: HomeItemEntity)

    @Query("DELETE FROM home_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM home_items WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("DELETE FROM home_items")
    suspend fun clearAll()
}

@Dao
interface WidgetPlacementDao {
    @Query("SELECT * FROM widget_placements ORDER BY pageIndex ASC, row ASC, col ASC, addedAt ASC")
    fun observeAll(): Flow<List<WidgetPlacementEntity>>

    @Query("SELECT * FROM widget_placements")
    suspend fun getAllOnce(): List<WidgetPlacementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(widget: WidgetPlacementEntity)

    @Update
    suspend fun update(widget: WidgetPlacementEntity)

    @Query("DELETE FROM widget_placements WHERE appWidgetId = :appWidgetId")
    suspend fun deleteById(appWidgetId: Int)
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getAllOnce(): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: NoteEntity): Long

    @Update
    suspend fun update(note: NoteEntity)

    @Delete
    suspend fun delete(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SecurityEventDao {
    @Query("SELECT * FROM security_events ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<SecurityEventEntity>>

    @Query("SELECT * FROM security_events ORDER BY timestamp DESC")
    suspend fun getAllOnce(): List<SecurityEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: SecurityEventEntity): Long

    @Query("DELETE FROM security_events WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM security_events")
    suspend fun clearAll()
}

@Dao
interface AppUsageDao {
    @Query("SELECT * FROM app_usage ORDER BY lastLaunchedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 8): Flow<List<AppUsageEntity>>

    @Query("SELECT * FROM app_usage WHERE packageName = :packageName")
    suspend fun getByPackage(packageName: String): AppUsageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(usage: AppUsageEntity)

    @Query("DELETE FROM app_usage WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)
}
