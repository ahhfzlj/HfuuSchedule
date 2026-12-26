package com.hfuu.schedule.data.model

import kotlinx.serialization.Serializable

@Serializable
data class TimeSlot(
    val section: Int,
    val startTime: String, // "HH:mm"
    val endTime: String    // "HH:mm"
) {
    fun durationMinutes(): Int {
        val s = parseMinutes(startTime)
        val e = parseMinutes(endTime)
        return (e - s).coerceAtLeast(0)
    }

    companion object {
        private val HHMM_REGEX = Regex("""^([01]\d|2[0-3]):[0-5]\d$""")

        fun isValidTime(hhmm: String): Boolean = HHMM_REGEX.matches(hhmm.trim())

        fun isValidRange(start: String, end: String): Boolean =
            isValidTime(start) && isValidTime(end) &&
                parseMinutes(start.trim()) < parseMinutes(end.trim())

        fun parseMinutes(hhmm: String): Int {
            val parts = hhmm.split(":")
            val h = parts.getOrNull(0)?.toIntOrNull() ?: 8
            val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
            return h * 60 + m
        }

        fun formatMinutes(totalMinutes: Int): String {
            val clamped = totalMinutes.coerceIn(0, 23 * 60 + 59)
            val h = clamped / 60
            val m = clamped % 60
            return "%02d:%02d".format(h, m)
        }
    }
}
