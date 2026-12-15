package com.nexo.cloud.an.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FileEntity::class,
        FolderEntity::class,
        TransferTaskEntity::class,
        ActivityEntity::class,
        SyncCheckpointEntity::class,
        AutoBackupRecordEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class NexoDatabase : RoomDatabase() {
    abstract fun fileDao(): FileDao
    abstract fun folderDao(): FolderDao
    abstract fun transferDao(): TransferDao
    abstract fun activityDao(): ActivityDao
    abstract fun syncCheckpointDao(): SyncCheckpointDao
    abstract fun autoBackupRecordDao(): AutoBackupRecordDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE files ADD COLUMN sha256 TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE files ADD COLUMN isTrashed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE files ADD COLUMN trashedAt INTEGER DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_files_telegramPeerId_sha256 ON files(telegramPeerId, sha256)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_files_telegramPeerId_isTrashed ON files(telegramPeerId, isTrashed)")
                db.execSQL("ALTER TABLE folders ADD COLUMN isVault INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE transfer_tasks ADD COLUMN sha256 TEXT DEFAULT NULL")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS auto_backup_records (
                        docUri TEXT NOT NULL PRIMARY KEY,
                        sha256 TEXT NOT NULL,
                        telegramPeerId INTEGER NOT NULL,
                        backedUpAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_auto_backup_records_telegramPeerId_sha256 ON auto_backup_records(telegramPeerId, sha256)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transfer_tasks ADD COLUMN isAutoBackup INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE transfer_tasks ADD COLUMN floodWaitUntilMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE transfer_tasks ADD COLUMN retryCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE auto_backup_records ADD COLUMN fileSize INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE auto_backup_records ADD COLUMN lastModified INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transfer_tasks ADD COLUMN skipDuplicates INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var instance: NexoDatabase? = null

        fun getInstance(context: Context): NexoDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NexoDatabase::class.java,
                    "nexocloud_library.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
