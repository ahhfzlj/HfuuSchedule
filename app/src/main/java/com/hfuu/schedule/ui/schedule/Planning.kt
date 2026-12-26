package com.hfuu.schedule.ui.schedule

import com.hfuu.schedule.data.model.CourseEntity
import com.hfuu.schedule.data.model.SemesterConfig
import com.hfuu.schedule.data.model.TimeSlot
import java.time.*
import java.time.format.DateTimeFormatter

internal data class Meeting(val course: CourseEntity, val start: LocalDateTime, val end: LocalDateTime)
internal data class TermPlan(val meetings: List<Meeting>, val skipped: Int)

internal fun planTerm(courses: List<CourseEntity>, semester: SemesterConfig, slots: List<TimeSlot>): TermPlan {
    val times = slots.associateBy { it.section }
    var skipped = 0
    val meetings = mutableListOf<Meeting>()
    for (week in 1..semester.totalWeeks) {
        for (course in deduplicateWeekCourses(courses, week, 7)) {
            val date = semester.dateFor(week, course.dayOfWeek)
            val start = times[course.startSection]?.startTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            val end = times[course.endSection]?.endTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            if (start == null || end == null || end <= start || course.startSection > course.endSection) {
                skipped++
                continue
            }
            meetings += Meeting(course, date.atTime(start), date.atTime(end))
        }
    }
    return TermPlan(meetings.sortedBy { it.start }, skipped)
}

internal fun freePeriods(courses: List<CourseEntity>, slots: List<TimeSlot>): List<IntRange> {
    val ranges = mutableListOf<IntRange>()
    for (section in slots.map { it.section }.distinct().sorted()) {
        if (courses.any { section in it.startSection..it.endSection }) continue
        val previous = ranges.lastOrNull()
        if (previous != null && previous.last + 1 == section) {
            ranges[ranges.lastIndex] = previous.first..section
        } else ranges += section..section
    }
    return ranges
}

internal fun CourseEntity.clashesWith(other: CourseEntity) =
    other !== this && dayOfWeek == other.dayOfWeek &&
        startSection <= other.endSection && endSection >= other.startSection

internal fun CourseEntity.periodLabel(slots: List<TimeSlot>): String {
    val start = slots.find { it.section == startSection }?.startTime
    val end = slots.find { it.section == endSection }?.endTime
    return if (start != null && end != null) "$start–$end" else "第 $startSection–$endSection 节"
}

private fun String.icalText() = replace("\\", "\\\\").replace("\r\n", "\n")
    .replace('\r', '\n').replace("\n", "\\n").replace(";", "\\;").replace(",", "\\,")

// RFC 5545 counts UTF-8 octets, including the continuation space.
private fun StringBuilder.line(value: String) {
    var bytes = 0
    var i = 0
    while (i < value.length) {
        val cp = value.codePointAt(i)
        val length = when { cp < 128 -> 1; cp < 2048 -> 2; cp < 65536 -> 3; else -> 4 }
        if (bytes + length > 75) {
            append("\r\n ")
            bytes = 1
        }
        appendCodePoint(cp)
        bytes += length
        i += Character.charCount(cp)
    }
    append("\r\n")
}

internal fun TermPlan.calendar(zone: ZoneId, stamp: Instant): String = buildString {
    val utc = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", java.util.Locale.ROOT).withZone(ZoneOffset.UTC)
    line("BEGIN:VCALENDAR")
    line("VERSION:2.0")
    line("PRODID:-//HfuuSchedule//Semester//ZH")
    line("CALSCALE:GREGORIAN")
    for ((course, start, end) in meetings) {
        line("BEGIN:VEVENT")
        line("UID:" + course.id + "-" + start.toLocalDate() + "@hfuu-schedule.local")
        line("DTSTAMP:" + utc.format(stamp))
        line("DTSTART:" + utc.format(start.atZone(zone).toInstant()))
        line("DTEND:" + utc.format(end.atZone(zone).toInstant()))
        line("SUMMARY:" + course.name.icalText())
        if (course.location.isNotBlank()) line("LOCATION:" + course.location.icalText())
        if (course.teacher.isNotBlank()) line("DESCRIPTION:教师 " + course.teacher.icalText())
        line("END:VEVENT")
    }
    line("END:VCALENDAR")
}

internal data class StudyLoad(val minutes: Int, val earlyDays: Int, val freeDays: Int, val free: List<Float>)

internal fun studyLoad(courses: List<CourseEntity>, semester: SemesterConfig, slots: List<TimeSlot>): StudyLoad {
    var minutes = 0
    var early = 0
    var empty = 0
    val free = IntArray(7)
    for (week in 1..semester.totalWeeks) {
        val lessons = deduplicateWeekCourses(courses, week, 7)
        for (day in 1..7) {
            val daily = lessons.filter { it.dayOfWeek == day }
            if (daily.isEmpty()) empty++
            if (daily.any { it.startSection == 1 }) early++
            for (slot in slots) {
                if (daily.any { slot.section in it.startSection..it.endSection }) minutes += slot.durationMinutes()
                else free[day - 1]++
            }
        }
    }
    return StudyLoad(minutes, early, empty, free.map { it.toFloat() / (semester.totalWeeks * slots.size).coerceAtLeast(1) })
}
