package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tasbih_events",
    indices = [
        Index(value = ["dateKey"]),
        Index(value = ["dhikrId"]),
        Index(value = ["timestamp"]),
    ],
)
data class TasbihEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dhikrId: Long,
    val dhikrTitleSnapshot: String,
    val timestamp: Long,
    val dateKey: String,
    val hourOfDay: Int,
    val countDelta: Int = 1,
    val source: String = SOURCE_MANUAL,
) {
    companion object {
        const val SOURCE_VOICE = "VOICE"
        const val SOURCE_MANUAL = "MANUAL"
    }
}
