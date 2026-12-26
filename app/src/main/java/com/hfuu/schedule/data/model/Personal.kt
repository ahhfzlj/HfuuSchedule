package com.hfuu.schedule.data.model

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime

@Serializable
enum class Appearance { SYSTEM, LIGHT, DARK }

@Serializable
data class Personal(
    val appearance: Appearance = Appearance.SYSTEM,
    val lead: Int = 0,
    val building: String = "",
    val extra: Int = 10
) {
    fun minutes(location: String): Int {
        if (lead == 0) return 0
        return lead + if (building.isNotBlank() && location.contains(building.trim(), true)) extra else 0
    }
}

@Serializable
data class Archive(
    val version: Int, val semester: SemesterConfig, val slots: List<TimeSlot>,
    val courses: List<CourseEntity>, val memos: List<ScheduleMemoEntity>,
    val events: List<AgendaEventEntity>, val tasks: List<StudyTaskEntity>,
    val profile: UserProfile, val style: String, val personal: Personal,
    val hideWeekends: Boolean, val memoEnabled: Boolean, val startAgenda: Boolean
) {
    fun checked(): Archive {
        require(version == 1 && semester.totalWeeks in 1..60)
        LocalDate.parse(semester.startDateIso)
        require(style in setOf("default", "masses_travels"))
        require(personal.lead in 0..120 && personal.extra in 0..120 && personal.building.length <= 80)
        require(slots.size in 1..60)
        slots.forEachIndexed { i, s ->
            require(s.section == i + 1 && LocalTime.parse(s.startTime) < LocalTime.parse(s.endTime))
        }
        fun ids(values: List<Long>) = values.all { it > 0 && it < Int.MAX_VALUE } && values.distinct().size == values.size
        require(ids(courses.map { it.id }) && ids(events.map { it.id }) && ids(memos.map { it.id }))
        require(tasks.distinctBy { it.id }.size == tasks.size && tasks.none { it.id.isBlank() || it.actionUrl.isNotEmpty() })
        fun valid(day: Int, start: Int, end: Int) = day in 1..7 && start in 1..60 && end in start..60
        require(courses.size <= 5000 && courses.all {
            valid(it.dayOfWeek, it.startSection, it.endSection) && it.weeksCsv.length <= 512 &&
                it.weeksCsv.split(",").all { w -> w.trim().toIntOrNull() in 1..60 }
        })
        require(memos.all { valid(it.dayOfWeek, it.startSection, it.endSection) && it.week in 0..60 })
        require(events.size <= 5000 && events.all {
            it.endMillis >= it.startMillis && it.reminderMinutesBefore in -10080..10080 &&
                it.startMillis in 0..4102444800000L && it.endMillis in 0..4102531200000L
        })
        return this
    }
}

internal fun splitWeek(original: CourseEntity, week: Int, replacement: CourseEntity): List<CourseEntity> {
    require(week in original.weekList() && original.id > 0)
    val others = original.weekList().filterNot { it == week }.distinct()
    val one = replacement.copy(id = if (others.isEmpty()) original.id else 0, weeksCsv = week.toString())
    return if (others.isEmpty()) listOf(one)
    else listOf(original.copy(weeksCsv = others.joinToString(",")), one)
}
