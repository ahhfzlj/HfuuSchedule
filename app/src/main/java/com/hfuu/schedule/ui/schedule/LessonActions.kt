package com.hfuu.schedule.ui.schedule

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hfuu.schedule.data.model.CourseEntity
import com.hfuu.schedule.data.model.TimeSlot
import com.hfuu.schedule.ui.theme.AppTheme

internal data class LessonMoment(val course: CourseEntity, val start: Int, val end: Int)

internal fun nearbyLessons(courses: List<CourseEntity>, slots: List<TimeSlot>, day: Int, minute: Int): List<LessonMoment> {
    val times = slots.associateBy { it.section }
    val remaining = courses.filter { it.dayOfWeek == day }.mapNotNull { course ->
        val start = TimeSlot.parseMinutes(times[course.startSection]?.startTime ?: return@mapNotNull null)
        val end = TimeSlot.parseMinutes(times[course.endSection]?.endTime ?: return@mapNotNull null)
        if (end <= minute || end <= start) null else LessonMoment(course, start, end)
    }
    return listOfNotNull(
        remaining.filter { it.start <= minute }.minByOrNull { it.end },
        remaining.filter { it.start > minute }.minByOrNull { it.start }
    )
}

@Composable
internal fun LessonRibbon(courses: List<CourseEntity>, slots: List<TimeSlot>, day: Int,
    minute: Int, open: (CourseEntity) -> Unit) {
    val colors = AppTheme.colors
    val moments = remember(courses, slots, day, minute) { nearbyLessons(courses, slots, day, minute) }
    if (moments.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        moments.forEach { (course, start, end) ->
            val live = start <= minute
            Surface(onClick = { open(course) }, modifier = Modifier.weight(1f),
                shape = AppTheme.metrics.smallCardShape,
                color = if (live) colors.primaryLight else colors.surfaceSubtle) {
                Column(Modifier.padding(horizontal = 11.dp, vertical = 6.dp)) {
                    Text(if (live) "上课中 · 还剩 " + (end - minute) + " 分钟"
                        else "下一节 · " + TimeSlot.formatMinutes(start),
                        fontSize = 11.sp, lineHeight = 15.sp, color = colors.primaryDeep)
                    Text(listOf(course.name, course.location).filter { it.isNotBlank() }.joinToString(" · "),
                        fontSize = 13.sp, lineHeight = 18.sp, color = colors.textPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun CopyLesson(course: CourseEntity, range: String) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(course) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) { kotlinx.coroutines.delay(1600); copied = false }
    }
    TextButton(onClick = {
        val day = "一二三四五六日".getOrNull(course.dayOfWeek - 1) ?: '?'
        clipboard.setText(AnnotatedString(listOf(course.name, course.teacher, course.location,
            "周$day · $range", course.formatWeeksSummary()).filter { it.isNotBlank() }.joinToString("\n")))
        copied = true
    }) { Text(if (copied) "已复制" else "复制上课信息") }
}

@Composable
internal fun ConfirmRemoval(label: String, description: String, remove: () -> Unit) {
    var asking by remember(label, description) { mutableStateOf(false) }
    val colors = AppTheme.colors
    TextButton(onClick = { asking = true }) { Text("删除", color = colors.danger) }
    if (asking) AlertDialog(onDismissRequest = { asking = false },
        shape = AppTheme.metrics.dialogShape, containerColor = colors.surface,
        title = { Text("删除「$label」？") },
        text = { Text(description) },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("取消") } },
        confirmButton = {
            TextButton(onClick = { asking = false; remove() }) { Text("确认删除", color = colors.danger) }
        })
}
