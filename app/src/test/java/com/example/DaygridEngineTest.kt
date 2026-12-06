package com.example

import com.example.data.model.CalendarEvent
import com.example.data.model.ClassSlot
import com.example.data.model.DateUtils
import com.example.data.model.GradeCategory
import com.example.data.model.GradeEntry
import com.example.data.model.GradingScale
import com.example.data.model.Subject
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.UserSettings
import com.example.data.model.WeekParity
import com.example.domain.AutoSchedulerEngine
import com.example.domain.GradeCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DaygridEngineTest {

    @Test
    fun autoScheduler_avoidsClassesAndEventsWithBuffer() {
        val monday = DateUtils.ymdToEpochDay(2026, 12, 7) // ISO Monday
        val settings = UserSettings(workDayStartMin = 480L, workDayEndMin = 1080L, bufferMin = 10L)
        val classes = listOf(
            ClassSlot(id = "c1", subjectId = "s1", dayOfWeek = 1L, startMin = 480L, endMin = 600L, weekParity = WeekParity.ALL.name),
        )
        val events = listOf(
            CalendarEvent(id = "e1", title = "Lab", dateEpochDay = monday, startMin = 610L, endMin = 720L),
        )

        val slot = AutoSchedulerEngine.findBestSlot(
            durationMin = 60,
            priority = TaskPriority.URGENT,
            dueEpochDay = monday,
            events = events,
            classSlots = classes,
            existingTasks = emptyList(),
            settings = settings,
            todayEpochDay = monday,
            nowMinuteOfDay = 420,
        )

        assertNotNull(slot)
        assertEquals(monday, slot!!.dateEpochDay)
        // Lab ends at 720 + 10m buffer = 730 -> quarter-hour aligned to 735
        assertTrue("Expected start >= 730, got ${slot.startMin}", slot.startMin >= 730)
    }

    @Test
    fun autoScheduler_reoptimizePlacesUrgentBeforeLowAndRespectsPins() {
        val day = DateUtils.ymdToEpochDay(2026, 12, 7)
        val settings = UserSettings(workDayStartMin = 540L, workDayEndMin = 720L, bufferMin = 0L)
        val tasks = listOf(
            TaskItem(id = "pinned", title = "Pinned", priority = TaskPriority.LOW.name, durationMin = 60L, autoSchedule = true, pinned = true, scheduledDateEpochDay = day, scheduledStartMin = 540L),
            TaskItem(id = "low", title = "Low", priority = TaskPriority.LOW.name, durationMin = 60L, dueEpochDay = day, autoSchedule = true),
            TaskItem(id = "urgent", title = "Urgent", priority = TaskPriority.URGENT.name, durationMin = 60L, dueEpochDay = day, autoSchedule = true),
        )

        val result = AutoSchedulerEngine.reoptimizeTasks(
            tasks = tasks,
            events = emptyList(),
            classSlots = emptyList(),
            settings = settings,
            todayEpochDay = day,
            nowMinuteOfDay = 480,
        )

        assertEquals(2, result.scheduledCount)
        assertEquals(0, result.overflowCount)
        assertEquals(600, result.updates["urgent"]?.startMin)
        assertEquals(660, result.updates["low"]?.startMin)
        assertNull(result.updates["pinned"])
    }

    @Test
    fun gradeCalculator_germanLowerIsBetterWeightedAverageAndTarget() {
        val math = Subject(
            id = "math",
            name = "Math",
            targetGrade = 2.0,
            writtenWeight = 50L,
            oralWeight = 30L,
            homeworkWeight = 20L,
        )
        val grades = listOf(
            GradeEntry(id = "g1", subjectId = "math", title = "Exam", category = GradeCategory.WRITTEN.name, score = 3.0, entryWeight = 1.0),
            GradeEntry(id = "g2", subjectId = "math", title = "Oral", category = GradeCategory.ORAL.name, score = 1.0, entryWeight = 1.0),
        )
        // Active weights: Written 50% (3.0) + Oral 30% (1.0) => (150 + 30) / 80 = 2.25
        val summary = GradeCalculator.summarizeSubject(math, grades, GradingScale.DE_1_6)
        assertEquals(2.25, summary.weightedAverage!!, 0.001)
        assertTrue("2.25 is worse than target 2.0 on German scale", summary.belowTarget)
    }

    @Test
    fun gradeCalculator_abiturHigherIsBetterWhatIf() {
        val physics = Subject(
            id = "phy",
            name = "Physics",
            targetGrade = 12.0,
            writtenWeight = 100L,
            oralWeight = 0L,
            homeworkWeight = 0L,
        )
        val grades = listOf(
            GradeEntry(id = "g1", subjectId = "phy", title = "Exam 1", category = GradeCategory.WRITTEN.name, score = 10.0, entryWeight = 1.0),
        )
        val sim = GradeCalculator.simulateWhatIf(
            subject = physics,
            grades = grades,
            category = GradeCategory.WRITTEN,
            nextWeight = 1.0,
            hypotheticalScore = 14.0,
            targetAverage = 12.0,
            scale = GradingScale.DE_ABITUR_15,
        )
        assertEquals(14.0, sim.requiredScore, 0.01)
        assertTrue(sim.isAchievable)
        assertEquals(12.0, sim.projectedAverageWithSample!!, 0.01)

        val impossible = GradeCalculator.simulateWhatIf(
            subject = physics,
            grades = grades,
            category = GradeCategory.WRITTEN,
            nextWeight = 1.0,
            hypotheticalScore = 15.0,
            targetAverage = 14.0,
            scale = GradingScale.DE_ABITUR_15,
        )
        assertFalse(impossible.isAchievable)
    }
}
