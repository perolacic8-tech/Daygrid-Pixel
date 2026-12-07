package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class GradingScale(
    val label: String,
    val shortLabel: String,
    val minScore: Double,
    val maxScore: Double,
    val lowerIsBetter: Boolean,
    val defaultTarget: Double,
    val decimals: Int,
) {
    DE_1_6("German (1.0 – 6.0)", "1–6 DE", 1.0, 6.0, true, 1.7, 2),
    DE_ABITUR_15("Abitur (0 – 15 pts)", "0–15 pts", 0.0, 15.0, false, 12.0, 1),
    CH_1_6("Swiss (1.0 – 6.0)", "1–6 CH", 1.0, 6.0, false, 5.2, 2),
    PERCENT_100("Percentage (0 – 100%)", "0–100%", 0.0, 100.0, false, 88.0, 1),
    US_GPA_4("US GPA (0.0 – 4.0)", "4.0 GPA", 0.0, 4.0, false, 3.6, 2);

    companion object {
        fun safeValueOf(raw: String?): GradingScale =
            entries.firstOrNull { it.name == raw } ?: DE_1_6
    }
}

enum class TaskPriority(val label: String, val weight: Int) {
    URGENT("Urgent", 400),
    HIGH("High", 300),
    MEDIUM("Medium", 200),
    LOW("Low", 100);

    companion object {
        fun safeValueOf(raw: String?): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class EventType(val label: String) {
    PERSONAL("Event"),
    EXAM("Exam"),
    STUDY("Study"),
    DEADLINE("Deadline");

    companion object {
        fun safeValueOf(raw: String?): EventType =
            entries.firstOrNull { it.name == raw } ?: PERSONAL
    }
}

enum class GradeCategory(val label: String) {
    WRITTEN("Written / Exam"),
    ORAL("Oral"),
    HOMEWORK("Homework");

    companion object {
        fun safeValueOf(raw: String?): GradeCategory =
            entries.firstOrNull { it.name == raw } ?: WRITTEN
    }
}

enum class WeekParity(val label: String) {
    ALL("Every week"),
    A("Week A"),
    B("Week B");

    companion object {
        fun safeValueOf(raw: String?): WeekParity =
            entries.firstOrNull { it.name == raw } ?: ALL
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun safeValueOf(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

@Keep
@IgnoreExtraProperties
data class UserSettings(
    @DocumentId val id: String = "preferences",
    val gradingScale: String = GradingScale.DE_1_6.name,
    val activeSemester: String = "2026/27 Term 1",
    val workDayStartMin: Long = 480L,
    val workDayEndMin: Long = 1260L,
    val bufferMin: Long = 10L,
    val weatherCity: String = "Berlin",
    val weatherLat: Double = 52.52,
    val weatherLon: Double = 13.405,
    val useFahrenheit: Boolean = false,
    val useDynamicColor: Boolean = true,
    val themeMode: String = ThemeMode.SYSTEM.name,
    val weekParityMode: String = WeekParity.A.name,
    val dailyCaloriesConsumed: Long = 0L,
    val dailyCaloriesGoal: Long = 2200L,
    val caloriesDateEpochDay: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val scaleEnum: GradingScale get() = GradingScale.safeValueOf(gradingScale)
    val themeEnum: ThemeMode get() = ThemeMode.safeValueOf(themeMode)
    val activeParityEnum: WeekParity get() = if (weekParityMode == "B") WeekParity.B else WeekParity.A

    fun consumedCaloriesFor(epochDay: Long): Int =
        if (caloriesDateEpochDay == epochDay) dailyCaloriesConsumed.toInt().coerceAtLeast(0) else 0
}

@Keep
@IgnoreExtraProperties
data class CalendarEvent(
    @DocumentId val id: String = "",
    val title: String = "",
    val notes: String? = null,
    val location: String? = null,
    val dateEpochDay: Long = DateUtils.todayEpochDay(),
    val startMin: Long = 540L,
    val endMin: Long = 600L,
    val eventType: String = EventType.PERSONAL.name,
    val subjectId: String? = null,
    val colorIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val typeEnum: EventType get() = EventType.safeValueOf(eventType)
}

@Keep
@IgnoreExtraProperties
data class TaskItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val notes: String? = null,
    val priority: String = TaskPriority.MEDIUM.name,
    val durationMin: Long = 45L,
    val dueEpochDay: Long? = null,
    val subjectId: String? = null,
    val autoSchedule: Boolean = true,
    val pinned: Boolean = false,
    val completed: Boolean = false,
    val scheduledDateEpochDay: Long? = null,
    val scheduledStartMin: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val priorityEnum: TaskPriority get() = TaskPriority.safeValueOf(priority)
    val scheduledEndMin: Int? get() = scheduledStartMin?.let { (it + durationMin).toInt() }
    val hasScheduledSlot: Boolean get() = scheduledDateEpochDay != null && scheduledStartMin != null
}

@Keep
@IgnoreExtraProperties
data class Subject(
    @DocumentId val id: String = "",
    val name: String = "",
    val semester: String = "2026/27 Term 1",
    val teacher: String? = null,
    val room: String? = null,
    val colorIndex: Long = 0L,
    val creditWeight: Double = 1.0,
    val targetGrade: Double = 1.7,
    val writtenWeight: Long = 50L,
    val oralWeight: Long = 30L,
    val homeworkWeight: Long = 20L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GradeEntry(
    @DocumentId val id: String = "",
    val subjectId: String = "",
    val title: String = "",
    val category: String = GradeCategory.WRITTEN.name,
    val score: Double = 1.0,
    val entryWeight: Double = 1.0,
    val dateEpochDay: Long = DateUtils.todayEpochDay(),
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val categoryEnum: GradeCategory get() = GradeCategory.safeValueOf(category)
}

@Keep
@IgnoreExtraProperties
data class ClassSlot(
    @DocumentId val id: String = "",
    val subjectId: String = "",
    val dayOfWeek: Long = 1L, // 1 = Mon .. 6 = Sat
    val startMin: Long = 480L,
    val endMin: Long = 570L,
    val room: String? = null,
    val weekParity: String = WeekParity.ALL.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parityEnum: WeekParity get() = WeekParity.safeValueOf(weekParity)
}

/** Unified render item for Today & Calendar timelines. */
sealed interface TimelineBlock {
    val startMin: Int
    val endMin: Int
    val title: String
    val colorIndex: Int

    data class ClassBlock(
        val slot: ClassSlot,
        val subject: Subject?,
        override val startMin: Int = slot.startMin.toInt(),
        override val endMin: Int = slot.endMin.toInt(),
        override val title: String = subject?.name ?: "Class",
        override val colorIndex: Int = (subject?.colorIndex ?: 0L).toInt(),
    ) : TimelineBlock

    data class EventBlock(
        val event: CalendarEvent,
        val subject: Subject?,
        override val startMin: Int = event.startMin.toInt(),
        override val endMin: Int = event.endMin.toInt(),
        override val title: String = event.title,
        override val colorIndex: Int = (subject?.colorIndex ?: event.colorIndex).toInt(),
    ) : TimelineBlock

    data class TaskBlock(
        val task: TaskItem,
        val subject: Subject?,
        override val startMin: Int = (task.scheduledStartMin ?: 0L).toInt(),
        override val endMin: Int = ((task.scheduledStartMin ?: 0L) + task.durationMin).toInt(),
        override val title: String = task.title,
        override val colorIndex: Int = (subject?.colorIndex ?: 0L).toInt(),
    ) : TimelineBlock
}
