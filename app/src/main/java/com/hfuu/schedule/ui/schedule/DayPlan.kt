package com.hfuu.schedule.ui.schedule

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hfuu.schedule.data.model.CourseEntity
import com.hfuu.schedule.data.model.TimeSlot
import com.hfuu.schedule.ui.theme.AppTheme
import java.time.LocalDate

@Composable
internal fun DayPlan(date: LocalDate, lessons: List<CourseEntity>, slots: List<TimeSlot>,
    open: (CourseEntity) -> Unit, dismiss: () -> Unit) {
    val colors = AppTheme.colors
    val metrics = AppTheme.metrics
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val heading = "${date.monthValue}月${date.dayOfMonth}日 · 周" + "一二三四五六日"[date.dayOfWeek.value - 1]
    val free = remember(lessons, slots) {
        freePeriods(lessons, slots).joinToString("、") {
            if (it.first == it.last) "${it.first}" else "${it.first}–${it.last}"
        }
    }
    val summary = when {
        slots.isEmpty() -> "暂未设置作息时间"
        lessons.isEmpty() -> "全天无课"
        free.isBlank() -> "没有空节"
        else -> "第 $free 节无课"
    }
    AlertDialog(onDismissRequest = dismiss, shape = metrics.dialogShape, containerColor = colors.surface,
        title = { Text(heading, fontWeight = FontWeight.Bold, fontSize = 21.sp) },
        text = {
            LazyColumn(Modifier.heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Surface(color = colors.primaryLight, shape = metrics.smallCardShape) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Text(summary,
                                color = colors.primaryDeep, fontWeight = FontWeight.SemiBold)
                            Text("仅统计课程，另请留意日程和备忘", color = colors.textSecondary, fontSize = 12.sp)
                        }
                    }
                }
                items(lessons) { course ->
                    val conflict = lessons.any { course.clashesWith(it) }
                    Surface(onClick = { open(course) }, shape = metrics.smallCardShape,
                        color = if (conflict) colors.dangerBg else colors.surfaceSubtle) {
                        Column(Modifier.fillMaxWidth().padding(13.dp)) {
                            Text(course.periodLabel(slots) + if (conflict) " · 时间冲突" else "",
                                color = if (conflict) colors.danger else colors.primaryDeep, fontSize = 13.sp)
                            Text(course.name, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                            val info = listOf(course.location, course.teacher).filter { it.isNotBlank() }.joinToString(" · ")
                            if (info.isNotEmpty()) Text(info, color = colors.textSecondary, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("关闭") } },
        confirmButton = {
            TextButton(onClick = {
                val lines = lessons.map { listOf(it.periodLabel(slots), it.name, it.location)
                    .filter(String::isNotBlank).joinToString("  ") }
                clipboard.setText(AnnotatedString((listOf(heading) + lines + summary).joinToString("\n")))
                copied = true
            }) { Text(if (copied) "已复制" else "复制当天课表") }
        })
}
