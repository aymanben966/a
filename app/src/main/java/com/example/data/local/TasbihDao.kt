package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TasbihDao {

    @Query("SELECT * FROM dhikr_items ORDER BY isCustom ASC, sortOrder ASC, id ASC")
    fun observeAllDhikr(): Flow<List<DhikrEntity>>

    @Query("SELECT COUNT(*) FROM dhikr_items")
    suspend fun getDhikrCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDhikr(item: DhikrEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllDhikr(items: List<DhikrEntity>)

    @Update
    suspend fun updateDhikr(item: DhikrEntity)

    @Delete
    suspend fun deleteDhikr(item: DhikrEntity)

    @Query(
        "UPDATE dhikr_items SET currentSessionCount = currentSessionCount + :delta, " +
            "totalAllTimeCount = totalAllTimeCount + :delta WHERE id = :id"
    )
    suspend fun incrementDhikrCount(id: Long, delta: Int)

    @Query("UPDATE dhikr_items SET currentSessionCount = 0 WHERE id = :id")
    suspend fun resetSessionCount(id: Long)

    @Query("UPDATE dhikr_items SET targetCount = :target WHERE id = :id")
    suspend fun updateTargetCount(id: Long, target: Int)

    @Query("UPDATE dhikr_items SET isAutoDetectEnabled = :enabled WHERE id = :id")
    suspend fun updateAutoDetectEnabled(id: Long, enabled: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: TasbihEventEntity): Long

    @Query("SELECT * FROM tasbih_events ORDER BY timestamp DESC")
    fun observeAllEvents(): Flow<List<TasbihEventEntity>>

    @Query("SELECT * FROM tasbih_events WHERE dateKey = :dateKey ORDER BY timestamp DESC")
    fun observeEventsForDate(dateKey: String): Flow<List<TasbihEventEntity>>

    @Query(
        "SELECT * FROM tasbih_events WHERE dateKey >= :startKey AND dateKey <= :endKey " +
            "ORDER BY timestamp DESC"
    )
    fun observeEventsBetween(startKey: String, endKey: String): Flow<List<TasbihEventEntity>>

    @Query("SELECT * FROM tasbih_events ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecentEvents(limit: Int = 40): Flow<List<TasbihEventEntity>>

    @Query("DELETE FROM tasbih_events")
    suspend fun clearAllEvents()

    @Query("UPDATE dhikr_items SET currentSessionCount = 0, totalAllTimeCount = 0")
    suspend fun clearAllDhikrCounts()
}
