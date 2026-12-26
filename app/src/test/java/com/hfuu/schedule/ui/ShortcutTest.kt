package com.hfuu.schedule.ui

import com.hfuu.schedule.data.model.CourseEntity
import com.hfuu.schedule.data.model.StudyTaskEntity
import com.hfuu.schedule.data.model.TimeSlot
import com.hfuu.schedule.ui.agenda.calendarDay
import com.hfuu.schedule.ui.schedule.nearbyLessons
import com.hfuu.schedule.ui.study.TaskScope
import com.hfuu.schedule.ui.study.matchingTasks
import com.hfuu.schedule.ui.study.nextClockTick
import com.hfuu.schedule.ui.theme.matchesWords
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ShortcutTest {
    private val slots = listOf(TimeSlot(1, "08:00", "08:45"), TimeSlot(2, "09:00", "09:45"))
    private val course = CourseEntity(name = "数据库", dayOfWeek = 1, startSection = 1, endSection = 1)
    private val second = course.copy(name = "物理", startSection = 2, endSection = 2)
    private val lessons = listOf(second, course, course.copy(dayOfWeek = 2), course.copy(startSection = 4))
    private fun names(minute: Int) = nearbyLessons(lessons, slots, 1, minute).map { it.course.name }

    @Test fun ribbonUsesSlotBoundsAndSkipsMissingTimes() {
        assertEquals(listOf("数据库"), names(479))
        assertEquals(listOf("数据库", "物理"), names(480))
        assertEquals(listOf("物理"), names(525))
        assertEquals(listOf("物理"), names(540))
        assertTrue(names(585).isEmpty())
    }

    @Test fun wordsCanMatchDifferentFields() {
        assertTrue(matchesWords("  李  a301  ", "数学", "李老师", "A301"))
        assertFalse(matchesWords("李 B301", "数学", "李老师", "A301"))
        assertTrue(matchesWords(" ", "物理"))
    }

    @Test fun pickerPreservesLeapDayAtUtcMidnight() {
        assertEquals(LocalDate.of(2028, 2, 29), calendarDay(Instant.parse("2028-02-29T00:00:00Z").toEpochMilli()))
    }

    private val now = 1_800_000_000_000L
    private val task = StudyTaskEntity("1", "HOMEWORK", "实验报告", "物理", deadlineMillis = now + 43_200_000)
    @Test fun urgentExcludesCompletedExpiredUntimedAndFutureExamStarts() {
        val tasks = listOf(task, task.copy(isCompleted = true), task.copy(deadlineMillis = now),
            task.copy(deadlineMillis = 0), task.copy(type = "EXAM", extraInfo = "未开始"))
        assertEquals(listOf(task), matchingTasks(tasks, "物理 实验", TaskScope.URGENT, now))
        assertEquals(4, matchingTasks(tasks, "", TaskScope.OPEN, now).size)
        // One millisecond earlier the item expiring at "now" is still urgent.
        assertEquals(listOf(tasks[2]), matchingTasks(tasks, "", TaskScope.URGENT, now - 1))
    }

    @Test fun twelveHourBoundaryIsInclusiveButDeadlineIsExclusive() {
        val only = listOf(task)
        assertTrue(matchingTasks(only, "", TaskScope.URGENT, now - 1).isEmpty())
        assertEquals(only, matchingTasks(only, "", TaskScope.URGENT, now))
        assertEquals(only, matchingTasks(only, "", TaskScope.URGENT, task.deadlineMillis - 1))
        assertTrue(matchingTasks(only, "", TaskScope.URGENT, task.deadlineMillis).isEmpty())
    }

    @Test fun timerWakesAtCutoffAndNeverSpins() {
        assertEquals(250L, nextClockTick(listOf(task), now - 250))
        assertEquals(15L, nextClockTick(listOf(task.copy(deadlineMillis = now + 15)), now))
        assertEquals(60_000L, nextClockTick(emptyList(), now))
        assertTrue(nextClockTick(listOf(task), now) > 0)
    }
}
