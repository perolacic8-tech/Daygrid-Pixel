package com.example.domain

import com.example.data.model.CalendarEvent
import com.example.data.model.ClassSlot
import com.example.data.model.DateUtils
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.UserSettings
import com.example.data.model.WeekParity

data class ScheduledSlot(
    val dateEpochDay: Long,
    val startMin: Int,
    val reason: String,
)

data class TimeInterval(
    val startMin: Int,
    val endMin: Int,
)

data class ReoptimizeResult(
    val updates: Map<String, ScheduledSlot?>, // taskId -> new slot (or null if overflow)
    val scheduledCount: Int,
    val overflowCount: Int,
)

/**
 * Deterministic Smart Auto-Scheduler.
 * Finds open calendar slots around fixed events, recurring timetable classes, and existing tasks
 * using priority weights, deadline proximity, active working hours, and transition buffers.
 */
object AutoSchedulerEngine {

    private const val DEFAULT_HORIZON_DAYS = 7L

    fun findBestSlot(
        durationMin: Int,
        priority: TaskPriority,
        dueEpochDay: Long?,
        events: List<CalendarEvent>,
        classSlots: List<ClassSlot>,
        existingTasks: List<TaskItem>,
        settings: UserSettings,
        todayEpochDay: Long = DateUtils.todayEpochDay(),
        nowMinuteOfDay: Int = DateUtils.nowMinuteOfDay(),
        excludeTaskId: String? = null,
    ): ScheduledSlot? {
        val safeDuration = durationMin.coerceIn(10, 480)
        val startWindow = settings.workDayStartMin.toInt().coerceIn(0, 1410)
        val endWindow = settings.workDayEndMin.toInt().coerceIn(startWindow + 30, 1440)
        val buffer = settings.bufferMin.toInt().coerceIn(0, 60)

        val endDay = when {
            dueEpochDay == null -> todayEpochDay + DEFAULT_HORIZON_DAYS
            dueEpochDay < todayEpochDay -> todayEpochDay + 3L // Overdue: find ASAP in next 3 days
            else -> dueEpochDay.coerceAtMost(todayEpochDay + 14L)
        }

        val activeTasks = existingTasks.filter {
            !it.completed && it.id != excludeTaskId && it.hasScheduledSlot
        }

        val preferMidDay = priority == TaskPriority.MEDIUM || priority == TaskPriority.LOW
        var fallbackSlot: ScheduledSlot? = null

        var day = todayEpochDay
        while (day <= endDay) {
            val dayStart = if (day == todayEpochDay) {
                maxOf(startWindow, DateUtils.roundUpToQuarterHour(nowMinuteOfDay + 5))
            } else {
                startWindow
            }
            if (dayStart + safeDuration <= endWindow) {
                val busy = buildBusyIntervalsForDay(
                    epochDay = day,
                    events = events,
                    classSlots = classSlots,
                    scheduledTasks = activeTasks,
                    activeWeekParity = settings.activeParityEnum,
                    bufferMin = buffer,
                    windowStart = dayStart,
                    windowEnd = endWindow,
                )
                val gaps = computeOpenGaps(busy, dayStart, endWindow)
                val fitting = gaps.filter { (it.endMin - it.startMin) >= safeDuration }
                if (fitting.isNotEmpty()) {
                    val chosenGap = if (preferMidDay) {
                        // Prefer balanced afternoon/mid-day gaps (around 13:00–17:00) if available
                        fitting.firstOrNull { it.startMin in 720..1020 } ?: fitting.first()
                    } else {
                        fitting.first()
                    }
                    val alignedStart = alignQuarterHourInsideGap(
                        chosenGap.startMin,
                        chosenGap.endMin,
                        safeDuration,
                    )
                    val reason = buildReason(priority, dueEpochDay, day, todayEpochDay)
                    val candidate = ScheduledSlot(day, alignedStart, reason)
                    if (!preferMidDay || day == endDay || chosenGap.startMin >= 660) {
                        return candidate
                    }
                    if (fallbackSlot == null) fallbackSlot = candidate
                }
            }
            day++
        }
        return fallbackSlot
    }

    /**
     * Re-optimizes all uncompleted, unpinned tasks with `autoSchedule == true`,
     * sorted by overdue flag -> earliest deadline -> highest priority -> longer duration first.
     */
    fun reoptimizeTasks(
        tasks: List<TaskItem>,
        events: List<CalendarEvent>,
        classSlots: List<ClassSlot>,
        settings: UserSettings,
        todayEpochDay: Long = DateUtils.todayEpochDay(),
        nowMinuteOfDay: Int = DateUtils.nowMinuteOfDay(),
    ): ReoptimizeResult {
        val fixedTasks = tasks.filter { !it.completed && (it.pinned || !it.autoSchedule) && it.hasScheduledSlot }
        val flexibleTasks = tasks
            .filter { !it.completed && !it.pinned && it.autoSchedule }
            .sortedWith(
                compareBy<TaskItem>(
                    { t -> val d = t.dueEpochDay; if (d != null && d < todayEpochDay) 0 else 1 },
                    { t -> t.dueEpochDay ?: (todayEpochDay + 365L) },
                    { t -> -t.priorityEnum.weight },
                    { t -> -t.durationMin },
                ),
            )

        val virtualScheduled = fixedTasks.toMutableList()
        val updates = mutableMapOf<String, ScheduledSlot?>()
        var scheduledCount = 0
        var overflowCount = 0

        for (task in flexibleTasks) {
            val slot = findBestSlot(
                durationMin = task.durationMin.toInt(),
                priority = task.priorityEnum,
                dueEpochDay = task.dueEpochDay,
                events = events,
                classSlots = classSlots,
                existingTasks = virtualScheduled,
                settings = settings,
                todayEpochDay = todayEpochDay,
                nowMinuteOfDay = nowMinuteOfDay,
                excludeTaskId = task.id,
            )
            val changed = slot?.dateEpochDay != task.scheduledDateEpochDay ||
                slot?.startMin?.toLong() != task.scheduledStartMin
            if (slot != null) {
                scheduledCount++
                virtualScheduled.add(
                    task.copy(
                        scheduledDateEpochDay = slot.dateEpochDay,
                        scheduledStartMin = slot.startMin.toLong(),
                    ),
                )
            } else {
                overflowCount++
            }
            if (changed) {
                updates[task.id] = slot
            }
        }
        return ReoptimizeResult(
            updates = updates,
            scheduledCount = scheduledCount,
            overflowCount = overflowCount,
        )
    }

    fun classSlotsForDay(
        epochDay: Long,
        classSlots: List<ClassSlot>,
        activeWeekParity: WeekParity,
    ): List<ClassSlot> {
        val isoDow = DateUtils.isoDayOfWeek(epochDay).toLong()
        return classSlots.filter { slot ->
            slot.dayOfWeek == isoDow &&
                (slot.parityEnum == WeekParity.ALL || slot.parityEnum == activeWeekParity)
        }
    }

    private fun buildBusyIntervalsForDay(
        epochDay: Long,
        events: List<CalendarEvent>,
        classSlots: List<ClassSlot>,
        scheduledTasks: List<TaskItem>,
        activeWeekParity: WeekParity,
        bufferMin: Int,
        windowStart: Int,
        windowEnd: Int,
    ): List<TimeInterval> {
        val raw = mutableListOf<TimeInterval>()

        events.filter { it.dateEpochDay == epochDay }.forEach { e ->
            raw.add(TimeInterval(e.startMin.toInt() - bufferMin, e.endMin.toInt() + bufferMin))
        }
        classSlotsForDay(epochDay, classSlots, activeWeekParity).forEach { c ->
            raw.add(TimeInterval(c.startMin.toInt() - bufferMin, c.endMin.toInt() + bufferMin))
        }
        scheduledTasks.filter { it.scheduledDateEpochDay == epochDay }.forEach { t ->
            val s = t.scheduledStartMin?.toInt() ?: return@forEach
            val e = s + t.durationMin.toInt()
            raw.add(TimeInterval(s - bufferMin, e + bufferMin))
        }

        val clamped = raw
            .map { TimeInterval(it.startMin.coerceAtLeast(windowStart), it.endMin.coerceAtMost(windowEnd)) }
            .filter { it.endMin > it.startMin }
            .sortedBy { it.startMin }

        if (clamped.isEmpty()) return emptyList()

        val merged = mutableListOf<TimeInterval>()
        var current = clamped.first()
        for (i in 1 until clamped.size) {
            val next = clamped[i]
            if (next.startMin <= current.endMin) {
                current = TimeInterval(current.startMin, maxOf(current.endMin, next.endMin))
            } else {
                merged.add(current)
                current = next
            }
        }
        merged.add(current)
        return merged
    }

    private fun computeOpenGaps(
        mergedBusy: List<TimeInterval>,
        windowStart: Int,
        windowEnd: Int,
    ): List<TimeInterval> {
        val gaps = mutableListOf<TimeInterval>()
        var cursor = windowStart
        for (block in mergedBusy) {
            if (block.startMin > cursor) {
                gaps.add(TimeInterval(cursor, block.startMin))
            }
            cursor = maxOf(cursor, block.endMin)
        }
        if (cursor < windowEnd) {
            gaps.add(TimeInterval(cursor, windowEnd))
        }
        return gaps
    }

    private fun alignQuarterHourInsideGap(gapStart: Int, gapEnd: Int, durationMin: Int): Int {
        val rounded = DateUtils.roundUpToQuarterHour(gapStart)
        return if (rounded + durationMin <= gapEnd) rounded else gapStart
    }

    private fun buildReason(
        priority: TaskPriority,
        dueEpochDay: Long?,
        chosenDay: Long,
        today: Long,
    ): String {
        val dayText = DateUtils.relativeDayLabel(chosenDay, today)
        return when {
            dueEpochDay != null && dueEpochDay < today -> "Overdue · placed earliest ($dayText)"
            priority == TaskPriority.URGENT -> "Urgent · earliest open slot ($dayText)"
            priority == TaskPriority.HIGH -> "High priority · booked $dayText"
            dueEpochDay != null && dueEpochDay - chosenDay <= 1L -> "Ahead of deadline · $dayText"
            else -> "Balanced open slot · $dayText"
        }
    }
}
