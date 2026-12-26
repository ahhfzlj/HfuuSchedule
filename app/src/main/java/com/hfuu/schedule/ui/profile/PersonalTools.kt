package com.hfuu.schedule.ui.profile

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.hfuu.schedule.data.model.Appearance
import com.hfuu.schedule.data.model.Personal
import com.hfuu.schedule.ui.schedule.*
import com.hfuu.schedule.ui.theme.*
import com.hfuu.schedule.ui.viewmodel.MainViewModel
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class Panel { STATS, BELL, FILES }

@Composable
internal fun PersonalTools(vm: MainViewModel) {
    val prefs by vm.personal.collectAsState()
    var panel by remember { mutableStateOf<Panel?>(null) }
    val pending by vm.preview.collectAsState()
    val busy by vm.busy.collectAsState()
    val save = rememberLauncherForActivityResult(CreateDocument("application/json")) { it?.let(vm::backup) }
    val load = rememberLauncherForActivityResult(OpenDocument()) { it?.let(vm::inspectBackup) }
    val c = AppTheme.colors
    ThemedCard {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("外观", color = c.textPrimary, fontWeight = FontWeight.SemiBold)
            SlidingTabs(listOf("跟随系统", "浅色", "深色"), prefs.appearance.ordinal) {
                vm.savePersonal(prefs.copy(appearance = Appearance.entries[it]))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("学期统计", "上课提醒", "备份恢复").forEachIndexed { index, label ->
                    Surface(onClick = { panel = Panel.entries[index] }, shape = AppTheme.metrics.smallCardShape,
                        color = c.primaryLight, modifier = Modifier.weight(1f)) {
                        Text(label, modifier = Modifier.padding(vertical = 14.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            color = c.primaryDeep, fontSize = 14.sp)
                    }
                }
            }
            if (prefs.lead > 0) Text("课前 ${prefs.lead} 分钟提醒" +
                if (prefs.building.isBlank()) "" else " · ${prefs.building} 额外提前 ${prefs.extra} 分钟",
                color = c.textSecondary, fontSize = 12.sp)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
    if (pending != null) {
        val a = pending!!
        AlertDialog(onDismissRequest = { if (!busy) vm.dismissBackup() },
            title = { Text("确认覆盖本机数据？") },
            text = { Text(a.semester.semesterName + "\n课程 ${a.courses.size} 条 · 日程 ${a.events.size} 条\n备忘 ${a.memos.size} 条 · 学习任务 ${a.tasks.size} 条\n\n将替换现有数据、个人资料及设置，保留登录账号。备份中的提醒也会恢复。建议先备份当前数据。") },
            dismissButton = { TextButton(enabled = !busy, onClick = vm::dismissBackup) { Text("取消") } },
            confirmButton = { TextButton(enabled = !busy, onClick = vm::restoreBackup) { Text("确认恢复", color = c.danger) } })
    }
    when (panel) {
        Panel.STATS -> StatsDialog(vm) { panel = null }
        Panel.BELL -> BellDialog(prefs, { panel = null }) {
            vm.savePersonal(it)
            panel = null
        }
        Panel.FILES -> AlertDialog(onDismissRequest = { panel = null },
            title = { Text("本地备份与恢复") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("明文 JSON 文件包含课程、日程、备忘、任务、姓名学号、学期作息及偏好。请保存在私人位置。密码、登录凭证与任务跳转链接不导出。")
                    Button(onClick = {
                        panel = null
                        save.launch("合大课表-" + LocalDate.now() + ".json")
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("保存备份") }
                    OutlinedButton(onClick = {
                        panel = null
                        load.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("选择文件并预览") }
                }
            }, confirmButton = { TextButton(onClick = { panel = null }) { Text("关闭") } })
        null -> Unit
    }
}

@Composable
private fun BellDialog(initial: Personal, dismiss: () -> Unit, save: (Personal) -> Unit) {
    var lead by remember { mutableIntStateOf(initial.lead) }
    var place by remember { mutableStateOf(initial.building) }
    var extra by remember { mutableIntStateOf(initial.extra) }
    val context = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    fun apply() = save(initial.copy(lead = lead, building = place.trim(), extra = extra))
    val request = rememberLauncherForActivityResult(RequestPermission()) {
        if (it) apply() else denied = true
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text("上课提醒") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("提前多久出发？")
                val choices = listOf(0, 5, 10, 15, 20, 30)
                choices.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { m ->
                            Surface(onClick = { lead = m }, modifier = Modifier.weight(1f),
                                color = if (lead == m) AppTheme.colors.primaryLight else AppTheme.colors.surfaceSubtle,
                                shape = AppTheme.metrics.smallCardShape) {
                                Text(if (m == 0) "关闭" else "$m 分钟", modifier = Modifier.padding(vertical = 12.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    color = if (lead == m) AppTheme.colors.primaryDeep else AppTheme.colors.textSecondary)
                            }
                        }
                    }
                }
                if (lead > 0) {
                    OutlinedTextField(place, { place = it.take(80) }, label = { Text("较远教学楼关键词（可选）") },
                        singleLine = true)
                    if (place.isNotBlank()) {
                        Text("教室名含「$place」时额外提前 $extra 分钟")
                        Slider(extra.toFloat(), { extra = it.toInt() }, valueRange = 0f..30f, steps = 5)
                    }
                    Text("按课表和本机时间安排，已过提醒时间的课不补发。系统省电或未授权精确闹钟可能导致延迟。", fontSize = 13.sp)
                    if (denied) Text("请在系统设置中允许通知后重试", color = AppTheme.colors.danger)
                }
            }
        },
        confirmButton = { TextButton(onClick = {
            if (lead == 0 || NotificationManagerCompat.from(context).areNotificationsEnabled()) apply()
            else if (Build.VERSION.SDK_INT >= 33) request.launch(Manifest.permission.POST_NOTIFICATIONS)
            else denied = true
        }) { Text("保存") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } })
}

@Composable
private fun StatsDialog(vm: MainViewModel, dismiss: () -> Unit) {
    val courses by vm.courses.collectAsState()
    val slots by vm.timeSlots.collectAsState()
    val semester by vm.semesterConfig.collectAsState()
    val stats by produceState<StudyLoad?>(null, courses, slots, semester) {
        value = withContext(Dispatchers.Default) { studyLoad(courses, semester, slots) }
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text("学期统计 · " + semester.shortLabel) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val data = stats
                if (data == null) LinearProgressIndicator() else {
                    Text("${data.minutes / 60} 小时 ${data.minutes % 60} 分钟", fontSize = 24.sp,
                        color = AppTheme.colors.primaryDeep, fontWeight = FontWeight.Bold)
                    Text("早八 ${data.earlyDays} 天 · 全天无课 ${data.freeDays} 天")
                    Text("每周各日的空节比例", fontWeight = FontWeight.Bold)
                    data.free.forEachIndexed { i, ratio ->
                        Text("周" + "一二三四五六日"[i] + "   " + (ratio * 100).toInt() + "%")
                        LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth(),
                            color = AppTheme.colors.primaryDeep, trackColor = AppTheme.colors.segmentedBg)
                    }
                    Text("按整学期七天作息计算，第一节有课记为早八。重叠节次只计一次，课间不计，空节未扣除个人日程。", fontSize = 12.sp)
                }
            }
        }, confirmButton = { TextButton(onClick = dismiss) { Text("完成") } })
}
