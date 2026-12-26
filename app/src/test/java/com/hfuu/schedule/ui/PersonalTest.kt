package com.hfuu.schedule.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.hfuu.schedule.data.model.*
import com.hfuu.schedule.reminder.bells
import com.hfuu.schedule.ui.schedule.*
import com.hfuu.schedule.ui.theme.*
import com.hfuu.schedule.ui.viewmodel.*
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class PersonalTest {
    private val course = CourseEntity(8, "编译原理", "张老师", "北楼 301", 1, 1, 2, "1,3,5",
        credit = 3f, note = "分组")
    private val slots = listOf(TimeSlot(1, "08:00", "08:45"), TimeSlot(2, "09:00", "09:45"))
    private val term = SemesterConfig(totalWeeks = 5)
    private val archive = Archive(1, term, slots, listOf(course),
        listOf(ScheduleMemoEntity(1, "复习", week = 3, dayOfWeek = 1, startSection = 1, endSection = 2)), listOf(AgendaEventEntity(1, "讨论", startMillis = 1, endMillis = 2)),
        listOf(StudyTaskEntity("x", "HOMEWORK", "任务", "课程", deadlineMillis = 0)),
        UserProfile(), "default", Personal(Appearance.DARK, 15, "北楼", 10), true, true, false)

    @Test fun temporaryEditKeepsSparseWeeksAndMetadata() {
        val parts = splitWeek(course, 3, course.copy(dayOfWeek = 4, location = "南楼"))
        assertEquals(course.copy(weeksCsv = "1,5"), parts.first())
        assertEquals(0L, parts.last().id)
        assertEquals("3", parts.last().weeksCsv)
        assertEquals("分组", parts.last().note)
        val days = planTerm(parts, term, slots).meetings.map { it.start.dayOfWeek.value }
        assertEquals(listOf(1, 4, 1), days)
    }

    @Test fun singleOccurrenceRetainsIdentity() {
        val one = course.copy(weeksCsv = "3")
        assertEquals(8L, splitWeek(one, 3, one).single().id)
        assertThrows(IllegalArgumentException::class.java) { splitWeek(one, 1, one) }
    }

    @Test fun disabledAndLocationAwareReminders() {
        val plan = planTerm(listOf(course), term, slots)
        assertTrue(plan.bells(Personal(), ZoneOffset.UTC).isEmpty())
        val bell = plan.bells(archive.personal, ZoneOffset.UTC).first()
        assertEquals(25 * 60000L, bell.start - bell.at)
        assertEquals(15, archive.personal.minutes("南楼"))
        assertEquals(0, Personal(building = "北楼").minutes("北楼"))
    }

    @Test fun statsCountOccupiedSectionsOnlyOnce() {
        val data = studyLoad(listOf(course, course.copy(location = "冲突教室")), term, slots)
        assertEquals(270, data.minutes)
        assertEquals(3, data.earlyDays)
        assertEquals(32, data.freeDays)
        assertEquals(.4f, data.free[0], .001f)
        assertEquals(1f, data.free[1], .001f)
    }

    @Test fun archiveRoundTrips() {
        assertEquals(archive, decodeBackup(encodeBackup(archive).inputStream()))
    }

    @Test fun timeSlotValidationRejectsMalformedAndInvertedRanges() {
        assertTrue(TimeSlot.isValidRange("08:20", "09:05"))
        assertFalse(TimeSlot.isValidRange("10:00", "09:00"))
        assertFalse(TimeSlot.isValidRange("08:20", "08:20"))
        assertFalse(TimeSlot.isValidRange("24:00", "25:00"))
        assertFalse(TimeSlot.isValidRange("8:20", "09:05"))
    }

    @Test fun monthlyRepeatKeepsOriginalDayAfterShortMonth() {
        val zone = ZoneOffset.UTC
        val start = java.time.LocalDateTime.of(2026, 1, 31, 9, 0)
            .atZone(zone).toInstant().toEpochMilli()
        val event = AgendaEventEntity(1, "月会", startMillis = start,
            endMillis = start + 3_600_000, repeatRule = AgendaRepeatRule.MONTHLY.name)
        val afterFebruary = java.time.LocalDateTime.of(2026, 2, 28, 10, 0)
            .atZone(zone).toInstant().toEpochMilli()
        val expected = java.time.LocalDateTime.of(2026, 3, 31, 9, 0)
            .atZone(zone).toInstant().toEpochMilli()
        assertEquals(expected, event.nextOccurrenceStartMillis(afterFebruary, zone))
    }

    @Test fun reminderTriggerFollowsExplicitOccurrenceAndSkipsCompleted() {
        val zone = ZoneOffset.UTC
        val start = java.time.LocalDateTime.of(2026, 12, 29, 19, 0)
            .atZone(zone).toInstant().toEpochMilli()
        val event = AgendaEventEntity(1, "考试", startMillis = start,
            endMillis = start + 3_600_000, repeatRule = AgendaRepeatRule.WEEKLY.name,
            reminderEnabled = true, reminderMinutesBefore = 15)
        val now = start - 60 * 60_000L
        assertEquals(start - 15 * 60_000L, event.reminderTriggerMillis(now))
        val nextOccurrence = start + 7 * 24 * 3_600_000L
        assertEquals(nextOccurrence - 15 * 60_000L, event.reminderTriggerFor(nextOccurrence, start + 1000))
        assertNull(event.copy(isCompleted = true).reminderTriggerMillis(now))
    }

    @Test fun damagedOrUnsupportedBackupsAreRejected() {
        for (invalid in listOf(archive.copy(version = 9), archive.copy(courses = listOf(course, course)),
            archive.copy(slots = emptyList()), archive.copy(semester = term.copy(totalWeeks = 0)),
            archive.copy(tasks = listOf(archive.tasks.first().copy(actionUrl = "private"))))) {
            assertThrows(IllegalArgumentException::class.java) { invalid.checked() }
        }
        assertThrows(IllegalArgumentException::class.java) { decodeBackup("{}".byteInputStream()) }
    }

    @Test fun bothNightPalettesStayReadable() {
        fun contrast(text: Color, bg: Color) {
            val a = text.luminance()
            val b = bg.luminance()
            assertTrue("contrast $text $bg", (maxOf(a,b) + .05f) / (minOf(a,b) + .05f) >= 4.5f)
        }
        for (theme in listOf(NightDefault, NightMasses)) with(theme) {
            for (fg in listOf(textPrimary, textSecondary, textTertiary, primaryDeep, danger, success)) {
                contrast(fg, surface)
                contrast(fg, background)
            }
            contrast(primaryDeep, primaryLight)
            contrast(Color.White, primary)
            coursePalettes.forEach { contrast(it.onContainer, it.container) }
        }
    }
}
