package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VisionHistoryDao {
    @Query("SELECT * FROM vision_history ORDER BY timestampMillis DESC")
    fun getAllHistory(): Flow<List<VisionHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entity: VisionHistoryEntity): Long

    @Query("UPDATE vision_history SET chatMessagesJson = :chatMessagesJson WHERE id = :id")
    suspend fun updateChatMessages(id: Long, chatMessagesJson: String)

    @Query("DELETE FROM vision_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM vision_history")
    suspend fun clearAll()
}
