package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [VisionHistoryEntity::class], version = 1, exportSchema = false)
abstract class VisionDatabase : RoomDatabase() {
    abstract fun visionHistoryDao(): VisionHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: VisionDatabase? = null

        fun getInstance(context: Context): VisionDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VisionDatabase::class.java,
                    "lifeos_vision_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
