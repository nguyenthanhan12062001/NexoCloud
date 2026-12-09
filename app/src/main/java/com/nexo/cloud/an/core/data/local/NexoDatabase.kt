package com.nexo.cloud.an.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        FileEntity::class,
        FolderEntity::class,
        TransferTaskEntity::class,
        ActivityEntity::class,
        SyncCheckpointEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class NexoDatabase : RoomDatabase() {
    abstract fun fileDao(): FileDao
    abstract fun folderDao(): FolderDao
    abstract fun transferDao(): TransferDao
    abstract fun activityDao(): ActivityDao
    abstract fun syncCheckpointDao(): SyncCheckpointDao

    companion object {
        @Volatile
        private var instance: NexoDatabase? = null

        fun getInstance(context: Context): NexoDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NexoDatabase::class.java,
                    "nexocloud_library.db"
                ).build().also { instance = it }
            }
        }
    }
}
