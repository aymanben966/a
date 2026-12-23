package com.example.data.repository

import com.example.data.local.AppThemeMode
import com.example.data.local.DhikrEntity
import com.example.data.local.ListenMode
import com.example.data.local.SettingsDataStore
import com.example.data.local.TasbihDao
import com.example.data.local.TasbihDatabase
import com.example.data.local.TasbihEventEntity
import com.example.data.local.UserSettings
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class TasbihRepository(
    private val dao: TasbihDao,
    private val settingsStore: SettingsDataStore,
) {
    val allDhikr: Flow<List<DhikrEntity>> = dao.observeAllDhikr()
    val allEvents: Flow<List<TasbihEventEntity>> = dao.observeAllEvents()
    val recentEvents: Flow<List<TasbihEventEntity>> = dao.observeRecentEvents(60)
    val userSettings: Flow<UserSettings> = settingsStore.settingsFlow

    suspend fun ensureSeeded() {
        if (dao.getDhikrCount() == 0) {
            dao.insertAllDhikr(TasbihDatabase.defaultDhikrSeed())
        }
    }

    suspend fun recordTasbih(
        dhikr: DhikrEntity,
        delta: Int = 1,
        source: String = TasbihEventEntity.SOURCE_MANUAL,
        timestamp: Long = System.currentTimeMillis(),
    ) {
        val calendar = Calendar.getInstance().apply { timeInMillis = timestamp }
        val dateKey = formatDateKey(calendar.time)
        val hourOfDay = calendar.get(Calendar.HOUR_OF_DAY)

        dao.incrementDhikrCount(dhikr.id, delta)
        dao.insertEvent(
            TasbihEventEntity(
                dhikrId = dhikr.id,
                dhikrTitleSnapshot = dhikr.title,
                timestamp = timestamp,
                dateKey = dateKey,
                hourOfDay = hourOfDay,
                countDelta = delta,
                source = source,
            )
        )
    }

    suspend fun resetSession(dhikrId: Long) = dao.resetSessionCount(dhikrId)

    suspend fun updateTarget(dhikrId: Long, target: Int) =
        dao.updateTargetCount(dhikrId, target.coerceAtLeast(1))

    suspend fun updateAutoDetectEnabled(dhikrId: Long, enabled: Boolean) =
        dao.updateAutoDetectEnabled(dhikrId, enabled)

    suspend fun addCustomDhikr(title: String, synonymsCsv: String, targetCount: Int): Long {
        val normalizedSynonyms = if (synonymsCsv.isBlank()) title else synonymsCsv
        return dao.insertDhikr(
            DhikrEntity(
                title = title.trim(),
                displayVocalized = title.trim(),
                synonymsCsv = normalizedSynonyms.trim(),
                targetCount = targetCount.coerceAtLeast(1),
                isCustom = true,
                isAutoDetectEnabled = true,
                sortOrder = 999,
            )
        )
    }

    suspend fun updateCustomDhikr(item: DhikrEntity, title: String, synonymsCsv: String, targetCount: Int) {
        val normalizedSynonyms = if (synonymsCsv.isBlank()) title else synonymsCsv
        dao.updateDhikr(
            item.copy(
                title = title.trim(),
                displayVocalized = title.trim(),
                synonymsCsv = normalizedSynonyms.trim(),
                targetCount = targetCount.coerceAtLeast(1),
            )
        )
    }

    suspend fun deleteCustomDhikr(item: DhikrEntity) {
        if (item.isCustom) {
            dao.deleteDhikr(item)
        }
    }

    suspend fun clearHistory() {
        dao.clearAllEvents()
        dao.clearAllDhikrCounts()
    }

    suspend fun setListenMode(mode: ListenMode) = settingsStore.setListenMode(mode)
    suspend fun setAutoDetectAll(enabled: Boolean) = settingsStore.setAutoDetectAll(enabled)
    suspend fun setSelectedDhikrId(id: Long) = settingsStore.setSelectedDhikrId(id)
    suspend fun setCooldownMs(cooldownMs: Long) = settingsStore.setCooldownMs(cooldownMs)
    suspend fun setHapticEnabled(enabled: Boolean) = settingsStore.setHapticEnabled(enabled)
    suspend fun setSoundEnabled(enabled: Boolean) = settingsStore.setSoundEnabled(enabled)
    suspend fun setThemeMode(mode: AppThemeMode) = settingsStore.setThemeMode(mode)

    companion object {
        fun formatDateKey(date: Date): String {
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
        }
    }
}
