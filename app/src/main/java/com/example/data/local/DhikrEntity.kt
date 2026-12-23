package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "dhikr_items")
data class DhikrEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val displayVocalized: String,
    val synonymsCsv: String,
    val targetCount: Int = 100,
    val currentSessionCount: Int = 0,
    val totalAllTimeCount: Int = 0,
    val isCustom: Boolean = false,
    val isAutoDetectEnabled: Boolean = true,
    val sortOrder: Int = 0,
) {
    fun synonymsList(): List<String> =
        synonymsCsv.split(",", "،")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
}
