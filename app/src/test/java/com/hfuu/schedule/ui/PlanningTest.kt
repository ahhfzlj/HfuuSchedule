package com.hfuu.schedule.ui

import com.hfuu.schedule.data.model.CourseEntity
import com.hfuu.schedule.data.model.SemesterConfig
import com.hfuu.schedule.data.model.TimeSlot
import com.hfuu.schedule.ui.schedule.*
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class PlanningTest {
    private val slots = listOf(TimeSlot(1, "08:00", "08:45"), TimeSlot(2, "09:00", "09:45"),
        TimeSlot(3, "10:00", "10:45"), TimeSlot(4, "11:00", "11:45"))
    private val term = SemesterConfig(startDateIso = "2026-09-07", totalWeeks = 3)
    private val lab = CourseEntity(id = 42, name = "实验", dayOfWeek = 7,
        startSection = 2, endSection = 3, weeksCsv = "1,3,5", location = "北楼")
    private val shanghai = ZoneId.of("Asia/Shanghai")

    @Test fun freeSlotsExcludeFullSpanAndDoNotBridgeMissingSections() {
        assertEquals(listOf(1..1, 4..4), freePeriods(listOf(lab), slots))
        assertEquals(listOf(1..1, 3..4), freePeriods(emptyList(), slots.filter { it.section != 2 }))
        assertTrue(freePeriods(listOf(lab.copy(startSection = 1, endSection = 4)), slots).isEmpty())
    }

    @Test fun conflictIncludesSharedBoundaryButNotAdjacentClasses() {
        assertFalse(lab.clashesWith(lab))
        assertTrue(lab.clashesWith(lab.copy(startSection = 3, endSection = 4)))
        assertFalse(lab.clashesWith(lab.copy(startSection = 4, endSection = 4)))
        assertFalse(lab.clashesWith(lab.copy(dayOfWeek = 1)))
    }

    @Test fun preservesWeekendOddWeeksAndDistinctRooms() {
        val plan = planTerm(listOf(lab, lab.copy(id = 43), lab.copy(id = 44, location = "南楼")), term, slots)
        assertEquals(4, plan.meetings.size)
        assertEquals(listOf(13, 13, 27, 27), plan.meetings.map { it.start.dayOfMonth })
        assertEquals(0, plan.skipped)
    }

    @Test fun invalidSlotsNeverInventTimes() {
        val plan = planTerm(listOf(lab), term, slots.take(2))
        assertEquals(2, plan.skipped)
        assertTrue(plan.meetings.isEmpty())
        assertTrue(planTerm(listOf(lab), term, slots.map { it.copy(endTime = "25:00") }).meetings.isEmpty())
    }

    @Test fun calendarUsesUtcAndStableDistinctIds() {
        val plan = planTerm(listOf(lab), term, slots)
        val text = plan.calendar(shanghai, Instant.EPOCH)
        assertTrue(text.contains("DTSTART:20260913T010000Z"))
        assertTrue(text.contains("DTEND:20260913T024500Z"))
        val ids = text.lines().filter { it.startsWith("UID:") }
        assertEquals(2, ids.distinct().size)
        assertTrue(text.endsWith("END:VCALENDAR\r\n"))
    }

    @Test fun calendarEscapesUntrustedFieldsAndFoldsByBytes() {
        val name = "课程🔬".repeat(18) + ",;\r\nBEGIN:VEVENT"
        val text = planTerm(listOf(lab.copy(name = name, note = "私密备忘")), term, slots)
            .calendar(shanghai, Instant.EPOCH)
        assertTrue(text.split("\r\n").all { it.toByteArray().size <= 75 })
        assertFalse(text.contains("私密备忘"))
        assertEquals(2, text.lines().count { it == "BEGIN:VEVENT" })
        val unfolded = text.toByteArray().toString(Charsets.UTF_8).replace("\r\n ", "")
        assertTrue(unfolded.contains("课程🔬".repeat(18) + "\\,\\;\\nBEGIN:VEVENT"))
    }
}
