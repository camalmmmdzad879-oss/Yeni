package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        HiddenAppEntity::class,
        HomeItemEntity::class,
        WidgetPlacementEntity::class,
        NoteEntity::class,
        SecurityEventEntity::class,
        AppUsageEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SecretVaultDatabase : RoomDatabase() {
    abstract fun hiddenAppDao(): HiddenAppDao
    abstract fun homeItemDao(): HomeItemDao
    abstract fun widgetPlacementDao(): WidgetPlacementDao
    abstract fun noteDao(): NoteDao
    abstract fun securityEventDao(): SecurityEventDao
    abstract fun appUsageDao(): AppUsageDao

    companion object {
        const val DB_NAME = "secret_vault.db"

        /**
         * Explicit migration template ensuring schema evolution never resorts
         * to destructive migrations that would erase user vault records or notes.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Reserved for future schema versions.
            }
        }

        @Volatile
        private var INSTANCE: SecretVaultDatabase? = null

        fun getInstance(context: Context): SecretVaultDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SecretVaultDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
