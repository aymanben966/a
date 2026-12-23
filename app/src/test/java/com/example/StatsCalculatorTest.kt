package com.example

import com.example.data.local.TasbihDatabase
import com.example.data.local.TasbihEventEntity
import com.example.data.repository.TasbihRepository
import com.example.domain.StatsCalculator
import com.example.domain.StatsPeriod
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class StatsCalculatorTest {

    private val library = TasbihDatabase.defaultDhikrSeed().mapIndexed { idx, item ->
        item.copy(id = (idx + 1).toLong())
    }

    @Test
    fun computeWeeklyAndStreak_aggregatesVoiceManualAndConsecutiveDays() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 23, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayKey = TasbihRepository.formatDateKey(now.time)
        val yesterdayCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yesterdayKey = TasbihRepository.formatDateKey(yesterdayCal.time)
        val twoDaysAgoCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -2) }
        val twoDaysAgoKey = TasbihRepository.formatDateKey(twoDaysAgoCal.time)

        val events = listOf(
            TasbihEventEntity(
                id = 1, dhikrId = 1, dhikrTitleSnapshot = "سبحان الله",
                timestamp = now.timeInMillis, dateKey = todayKey, hourOfDay = 14,
                countDelta = 33, source = TasbihEventEntity.SOURCE_VOICE,
            ),
            TasbihEventEntity(
                id = 2, dhikrId = 2, dhikrTitleSnapshot = "الحمد لله",
                timestamp = yesterdayCal.timeInMillis, dateKey = yesterdayKey, hourOfDay = 9,
                countDelta = 10, source = TasbihEventEntity.SOURCE_MANUAL,
            ),
            TasbihEventEntity(
                id = 3, dhikrId = 1, dhikrTitleSnapshot = "سبحان الله",
                timestamp = twoDaysAgoCal.timeInMillis, dateKey = twoDaysAgoKey, hourOfDay = 21,
                countDelta = 20, source = TasbihEventEntity.SOURCE_VOICE,
            ),
        )

        val weekly = StatsCalculator.compute(
            period = StatsPeriod.WEEKLY,
            periodOffset = 0,
            allEvents = events,
            allDhikr = library,
            nowMillis = now.timeInMillis,
        )

        assertEquals(63, weekly.totalCount)
        assertEquals(53, weekly.voiceCount)
        assertEquals(10, weekly.manualCount)
        assertEquals(3, weekly.streakDays)
        assertEquals(7, weekly.barBuckets.size)
        assertEquals("سبحان الله", weekly.topDhikrTitle)
        assertEquals(53, weekly.topDhikrCount)
        assertEquals(1, weekly.goalsReachedCount)

        val daily = StatsCalculator.compute(
            period = StatsPeriod.DAILY,
            periodOffset = 0,
            allEvents = events,
            allDhikr = library,
            nowMillis = now.timeInMillis,
        )

        assertEquals(33, daily.totalCount)
        assertEquals(6, daily.barBuckets.size)
        assertEquals(33, daily.barBuckets[3].value) // 12..15 block
    }
}
