package com.hfuu.schedule.ui.schedule

import com.hfuu.schedule.ui.theme.QuickSearch
import com.hfuu.schedule.ui.theme.matchesWords
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hfuu.schedule.data.model.CourseEntity
import com.hfuu.schedule.data.model.SemesterConfig
import com.hfuu.schedule.data.model.TimeSlot
import com.hfuu.schedule.ui.theme.AppTheme
import java.time.LocalDateTime
import kotlinx.coroutines.delay

@Composable
internal fun minuteClock(): State<LocalDateTime> = produceState(LocalDateTime.now()) {
    while (true) {
        val now = LocalDateTime.now()
        value = now
        delay(60_000L - now.second * 1000L - now.nano / 1_000_000)
    }
}

internal fun TimeSlot.elapsedFraction(minute: Int): Float? {
    val start = TimeSlot.parseMinutes(startTime)
    val end = TimeSlot.parseMinutes(endTime)
    if (minute !in start until end) return null
    return (minute - start).toFloat() / (end - start)
}

@Composable
internal fun WeekChooser(
    semester: SemesterConfig, courses: List<CourseEntity>, days: Int,
    selected: Int, current: Int?, onSelect: (Int) -> Unit, dismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val metrics = AppTheme.metrics
    val scroll = rememberLazyListState((selected - 3).coerceAtLeast(0))
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(courses, query, days) {
        courses.filter { it.dayOfWeek in 1..days && matchesWords(query, it.name, it.teacher, it.location) }
    }
    val weeks = remember(matches, query, semester.totalWeeks) {
        if (query.isBlank()) (1..semester.totalWeeks).toList()
        else matches.flatMap { it.weekList() }.filter { it in 1..semester.totalWeeks }.distinct().sorted()
    }
    val results = rememberLazyListState()
    LaunchedEffect(query) { if (query.isNotBlank()) results.scrollToItem(0) }
    AlertDialog(
        onDismissRequest = dismiss,
        shape = metrics.dialogShape,
        containerColor = colors.surface,
        title = { Text("选择周次 · " + semester.shortLabel, color = colors.textPrimary,
            fontWeight = FontWeight.Bold, fontSize = 20.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickSearch(query, if (days == 5) "查工作日课程、教师、教室" else "查课程、教师、教室") { query = it }
                if (weeks.isEmpty()) Text("没有匹配的课程", color = colors.textSecondary)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 330.dp).selectableGroup(),
                    state = if (query.isBlank()) scroll else results, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    items(weeks.size, key = { weeks[it] }) { i ->
                        val week = weeks[i]
                        val lessons = remember(matches, days, week) { deduplicateWeekCourses(matches, week, days) }
                        val count = lessons.size
                        val active = selected == week
                        Row(Modifier.fillMaxWidth().clip(metrics.smallCardShape)
                            .background(if (active) colors.primaryLight else colors.surface)
                            .selectable(active, role = Role.RadioButton) { onSelect(week) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("第 $week 周" + if (current == week) " · 本周" else "",
                                    color = if (active || current == week) colors.primaryDeep else colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                if (query.isNotBlank()) lessons.forEach { lesson ->
                                    Text(lesson.name + " · 周" + "一二三四五六日"[lesson.dayOfWeek - 1] +
                                        " 第" + lesson.startSection + "节 " + lesson.location,
                                        fontSize = 12.sp, color = colors.textPrimary)
                                }
                                Text(semester.formatDateRangeForWeek(week, days),
                                    color = colors.textSecondary, fontSize = 12.sp)
                            }
                            Text(if (count > 0) "$count 节课" else "无课",
                                color = if (active) colors.primaryDeep else colors.textSecondary)
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } },
        confirmButton = {
            if (current != null) TextButton(onClick = { onSelect(current) }) { Text("回本周") }
        }
    )
}
