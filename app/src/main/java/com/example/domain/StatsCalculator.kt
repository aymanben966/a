package com.example.domain

import com.example.data.local.DhikrEntity
import com.example.data.local.TasbihEventEntity
import com.example.data.repository.TasbihRepository
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class StatsPeriod {
    DAILY,
    WEEKLY,
}

data class BarBucket(
    val key: String,
    val label: String,
    val value: Int,
    val voiceCount: Int,
    val manualCount: Int,
    val isCurrent: Boolean = false,
)

data class DhikrBreakdownItem(
    val dhikrId: Long,
    val title: String,
    val count: Int,
    val target: Int,
    val voiceCount: Int,
    val manualCount: Int,
    val shareFraction: Float,
    val goalReached: Boolean,
)

data class PeriodStatsSummary(
    val period: StatsPeriod,
    val rangeLabel: String,
    val totalCount: Int,
    val voiceCount: Int,
    val manualCount: Int,
    val allTimeTotal: Int,
    val streakDays: Int,
    val dailyAverage: Int,
    val goalsReachedCount: Int,
    val topDhikrTitle: String,
    val topDhikrCount: Int,
    val barBuckets: List<BarBucket>,
    val breakdown: List<DhikrBreakdownItem>,
    val recentEvents: List<TasbihEventEntity>,
    val canGoNext: Boolean,
)

object StatsCalculator {

    private val shortArabicDays = mapOf(
        Calendar.SATURDAY to "السبت",
        Calendar.SUNDAY to "الأحد",
        Calendar.MONDAY to "الإثنين",
        Calendar.TUESDAY to "الثلاثاء",
        Calendar.WEDNESDAY to "الأربعاء",
        Calendar.THURSDAY to "الخميس",
        Calendar.FRIDAY to "الجمعة",
    )

    private val displayDayFormat = SimpleDateFormat("d MMM yyyy", Locale("ar"))
    private val shortDayFormat = SimpleDateFormat("d MMM", Locale("ar"))

    fun compute(
        period: StatsPeriod,
        periodOffset: Int, // 0 = today/current week, -1 = previous, etc.
        allEvents: List<TasbihEventEntity>,
        allDhikr: List<DhikrEntity>,
        nowMillis: Long = System.currentTimeMillis(),
    ): PeriodStatsSummary {
        val safeOffset = periodOffset.coerceAtMost(0)
        val dhikrById = allDhikr.associateBy { it.id }
        val todayCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            zeroTimeOfDay()
        }
        val todayKey = TasbihRepository.formatDateKey(todayCal.time)

        val streakDays = computeStreak(allEvents, todayCal)
        val allTimeTotal = allEvents.sumOf { it.countDelta }

        return when (period) {
            StatsPeriod.DAILY -> computeDaily(
                offset = safeOffset,
                todayCal = todayCal,
                todayKey = todayKey,
                allEvents = allEvents,
                dhikrById = dhikrById,
                allTimeTotal = allTimeTotal,
                streakDays = streakDays,
            )

            StatsPeriod.WEEKLY -> computeWeekly(
                offset = safeOffset,
                todayCal = todayCal,
                todayKey = todayKey,
                allEvents = allEvents,
                dhikrById = dhikrById,
                allTimeTotal = allTimeTotal,
                streakDays = streakDays,
            )
        }
    }

    private fun computeDaily(
        offset: Int,
        todayCal: Calendar,
        todayKey: String,
        allEvents: List<TasbihEventEntity>,
        dhikrById: Map<Long, DhikrEntity>,
        allTimeTotal: Int,
        streakDays: Int,
    ): PeriodStatsSummary {
        val targetCal = (todayCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, offset)
        }
        val targetKey = TasbihRepository.formatDateKey(targetCal.time)
        val dayEvents = allEvents.filter { it.dateKey == targetKey }
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

        // Group into 6 serene 4-hour blocks (00-04, 04-08, 08-12, 12-16, 16-20, 20-24)
        val hourBlocks = listOf(
            0..3 to "فجراً",
            4..7 to "صباحاً",
            8..11 to "ضحى",
            12..15 to "ظهراً",
            16..19 to "عصراً",
            20..23 to "مساءً",
        )
        val buckets = hourBlocks.mapIndexed { idx, (range, label) ->
            val blockEvents = dayEvents.filter { it.hourOfDay in range }
            val voice = blockEvents.filter { it.source == TasbihEventEntity.SOURCE_VOICE }
                .sumOf { it.countDelta }
            val manual = blockEvents.filter { it.source != TasbihEventEntity.SOURCE_VOICE }
                .sumOf { it.countDelta }
            BarBucket(
                key = "block_$idx",
                label = label,
                value = voice + manual,
                voiceCount = voice,
                manualCount = manual,
                isCurrent = (targetKey == todayKey && currentHour in range),
            )
        }

        val total = dayEvents.sumOf { it.countDelta }
        val voiceTotal = dayEvents.filter { it.source == TasbihEventEntity.SOURCE_VOICE }
            .sumOf { it.countDelta }
        val manualTotal = total - voiceTotal
        val breakdown = buildBreakdown(dayEvents, dhikrById, total)
        val goalsReached = breakdown.count { it.goalReached }
        val top = breakdown.firstOrNull()

        val label = when (offset) {
            0 -> "اليوم • ${shortDayFormat.format(targetCal.time)}"
            -1 -> "أمس • ${shortDayFormat.format(targetCal.time)}"
            else -> displayDayFormat.format(targetCal.time)
        }

        return PeriodStatsSummary(
            period = StatsPeriod.DAILY,
            rangeLabel = label,
            totalCount = total,
            voiceCount = voiceTotal,
            manualCount = manualTotal,
            allTimeTotal = allTimeTotal,
            streakDays = streakDays,
            dailyAverage = total,
            goalsReachedCount = goalsReached,
            topDhikrTitle = top?.title ?: "—",
            topDhikrCount = top?.count ?: 0,
            barBuckets = buckets,
            breakdown = breakdown,
            recentEvents = dayEvents.take(25),
            canGoNext = offset < 0,
        )
    }

    private fun computeWeekly(
        offset: Int,
        todayCal: Calendar,
        todayKey: String,
        allEvents: List<TasbihEventEntity>,
        dhikrById: Map<Long, DhikrEntity>,
        allTimeTotal: Int,
        streakDays: Int,
    ): PeriodStatsSummary {
        // 7-day rolling window ending on today + offset*7 days
        val endCal = (todayCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, offset * 7)
        }
        val startCal = (endCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -6)
        }

        val days = (0..6).map { i ->
            (startCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, i) }
        }
        val dayKeys = days.map { TasbihRepository.formatDateKey(it.time) }.toSet()
        val weekEvents = allEvents.filter { it.dateKey in dayKeys }

        val buckets = days.map { cal ->
            val key = TasbihRepository.formatDateKey(cal.time)
            val eventsForDay = weekEvents.filter { it.dateKey == key }
            val voice = eventsForDay.filter { it.source == TasbihEventEntity.SOURCE_VOICE }
                .sumOf { it.countDelta }
            val manual = eventsForDay.filter { it.source != TasbihEventEntity.SOURCE_VOICE }
                .sumOf { it.countDelta }
            val dayName = shortArabicDays[cal.get(Calendar.DAY_OF_WEEK)] ?: ""
            BarBucket(
                key = key,
                label = dayName,
                value = voice + manual,
                voiceCount = voice,
                manualCount = manual,
                isCurrent = key == todayKey,
            )
        }

        val total = weekEvents.sumOf { it.countDelta }
        val voiceTotal = weekEvents.filter { it.source == TasbihEventEntity.SOURCE_VOICE }
            .sumOf { it.countDelta }
        val manualTotal = total - voiceTotal
        val activeDaysCount = buckets.count { it.value > 0 }.coerceAtLeast(1)
        val dailyAvg = if (total == 0) 0 else total / activeDaysCount
        val breakdown = buildBreakdown(weekEvents, dhikrById, total)
        val goalsReached = breakdown.count { it.goalReached }
        val top = breakdown.firstOrNull()

        val label = "${shortDayFormat.format(startCal.time)} — ${shortDayFormat.format(endCal.time)}"

        return PeriodStatsSummary(
            period = StatsPeriod.WEEKLY,
            rangeLabel = label,
            totalCount = total,
            voiceCount = voiceTotal,
            manualCount = manualTotal,
            allTimeTotal = allTimeTotal,
            streakDays = streakDays,
            dailyAverage = dailyAvg,
            goalsReachedCount = goalsReached,
            topDhikrTitle = top?.title ?: "—",
            topDhikrCount = top?.count ?: 0,
            barBuckets = buckets,
            breakdown = breakdown,
            recentEvents = weekEvents.take(25),
            canGoNext = offset < 0,
        )
    }

    private fun buildBreakdown(
        events: List<TasbihEventEntity>,
        dhikrById: Map<Long, DhikrEntity>,
        totalCount: Int,
    ): List<DhikrBreakdownItem> {
        if (events.isEmpty()) return emptyList()
        return events.groupBy { it.dhikrId }
            .map { (dhikrId, list) ->
                val count = list.sumOf { it.countDelta }
                val voice = list.filter { it.source == TasbihEventEntity.SOURCE_VOICE }
                    .sumOf { it.countDelta }
                val manual = count - voice
                val entity = dhikrById[dhikrId]
                val title = entity?.title ?: list.first().dhikrTitleSnapshot
                val target = entity?.targetCount ?: 100
                DhikrBreakdownItem(
                    dhikrId = dhikrId,
                    title = title,
                    count = count,
                    target = target,
                    voiceCount = voice,
                    manualCount = manual,
                    shareFraction = if (totalCount > 0) count.toFloat() / totalCount.toFloat() else 0f,
                    goalReached = count >= target,
                )
            }
            .sortedByDescending { it.count }
    }

    private fun computeStreak(
        allEvents: List<TasbihEventEntity>,
        todayCal: Calendar,
    ): Int {
        val activeDates = allEvents.filter { it.countDelta > 0 }
            .map { it.dateKey }
            .toSet()
        if (activeDates.isEmpty()) return 0

        val cursor = todayCal.clone() as Calendar
        val todayKey = TasbihRepository.formatDateKey(cursor.time)
        // If user hasn't started today yet, still count streak ending yesterday
        if (todayKey !in activeDates) {
            cursor.add(Calendar.DAY_OF_YEAR, -1)
        }
        var streak = 0
        while (TasbihRepository.formatDateKey(cursor.time) in activeDates) {
            streak++
            cursor.add(Calendar.DAY_OF_YEAR, -1)
        }
        return streak
    }

    private fun Calendar.zeroTimeOfDay() {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
}
