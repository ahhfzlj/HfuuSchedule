package com.hfuu.schedule.ui

import com.hfuu.schedule.data.model.CourseEntity
import com.hfuu.schedule.data.model.SemesterConfig
import com.hfuu.schedule.data.model.StudyTaskEntity
import com.hfuu.schedule.data.model.TimeSlot
import com.hfuu.schedule.ui.schedule.deduplicateWeekCourses
import com.hfuu.schedule.ui.schedule.elapsedFraction
import com.hfuu.schedule.ui.study.taskStats
import com.hfuu.schedule.ui.theme.Release
import com.hfuu.schedule.ui.theme.trackDelta
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class DailyFlowTest {
    @Test fun timelineExcludesBreaksAndInvalidIntervals() {
        val slot = TimeSlot(1, "08:00", "08:50")
        assertNull(slot.elapsedFraction(479))
        assertEquals(0f, slot.elapsedFraction(480)!!, 0f)
        assertEquals(.5f, slot.elapsedFraction(505)!!, 0f)
        assertNull(slot.elapsedFraction(530))
        assertNull(slot.copy(endTime = "08:00").elapsedFraction(480))
        assertNull(slot.copy(endTime = "07:00").elapsedFraction(480))
    }

    @Test fun weekCountPreservesParallelRoomsButHidesExactDuplicates() {
        val one = CourseEntity(name = "A", dayOfWeek = 1, startSection = 1, endSection = 2,
            location = "101", weeksCsv = "1,3")
        val set = listOf(one, one.copy(id = 2), one.copy(location = "102"), one.copy(dayOfWeek = 7))
        assertEquals(2, deduplicateWeekCourses(set, 1, 5).size)
        assertEquals(3, deduplicateWeekCourses(set, 3, 7).size)
        assertTrue(deduplicateWeekCourses(set, 2, 7).isEmpty())
    }

    @Test fun currentWeekDoesNotLeakAcrossSemesterBoundaries() {
        val start = LocalDate.of(2026, 9, 7)
        val config = SemesterConfig(startDateIso = start.toString(), totalWeeks = 2)
        assertNull(config.weekForDate(start.minusDays(1)))
        assertEquals(1, config.weekForDate(start.plusDays(6)))
        assertEquals(2, config.weekForDate(start.plusDays(7)))
        assertNull(config.weekForDate(start.plusDays(14)))
    }

    @Test fun weekScrubClampsAtMondayAndSunday() {
        for (rtl in listOf(false, true)) {
            val step = trackDelta(if (rtl) -50f else 50f, 350, 7, rtl)
            assertEquals(4, Release(3f + step, 0f).destination(7))
            assertEquals(6, Release(6f + step, 5f).destination(7))
            assertEquals(0, Release(-step, -5f).destination(7))
        }
    }

    @Test fun progressIncludesFoldedTasksAndIdentifiesSampleData() {
        val tasks = List(8) { i ->
            StudyTaskEntity(i.toString(), "HOMEWORK", "Task", "Course",
                deadlineMillis = 0, isCompleted = i >= 4)
        }
        assertEquals(0f, taskStats(emptyList()).fraction, 0f)
        assertEquals(.5f, taskStats(tasks).fraction, 0f)
        assertFalse(taskStats(tasks).demo)
        assertTrue(taskStats(tasks + tasks.first().copy(id = "demo_hw_1")).demo)
    }
}
