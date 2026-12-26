package com.hfuu.schedule.ui.viewmodel

import com.hfuu.schedule.data.model.Archive
import com.hfuu.schedule.data.model.Personal
import android.net.Uri
import kotlinx.coroutines.CancellationException
import com.hfuu.schedule.ui.schedule.planTerm
import com.hfuu.schedule.ui.schedule.calendar
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hfuu.schedule.HfuuScheduleApp
import com.hfuu.schedule.data.model.AccountConnectionState
import com.hfuu.schedule.data.model.AgendaEventEntity
import com.hfuu.schedule.data.model.CourseEntity
import com.hfuu.schedule.data.model.HfuuDefaults
import com.hfuu.schedule.data.model.ScheduleMemoEntity
import com.hfuu.schedule.data.model.SemesterConfig
import com.hfuu.schedule.data.model.StudyTaskEntity
import com.hfuu.schedule.data.model.TimeSlot
import com.hfuu.schedule.data.model.UserProfile
import com.hfuu.schedule.ui.theme.AppUiStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as HfuuScheduleApp).repository

    val courses: StateFlow<List<CourseEntity>> = repo.coursesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val studyTasks: StateFlow<List<StudyTaskEntity>> = repo.studyTasksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val timeSlots: StateFlow<List<TimeSlot>> = repo.timeSlotsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HfuuDefaults.defaultTimeSlots)

    val userProfile: StateFlow<UserProfile> = repo.userProfileFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserProfile())

    val semesterConfig: StateFlow<SemesterConfig> = repo.semesterConfigFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SemesterConfig())

    val accountState: StateFlow<AccountConnectionState> = repo.accountStateFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AccountConnectionState())

    val memos: StateFlow<List<ScheduleMemoEntity>> = repo.memosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val agendaEvents: StateFlow<List<AgendaEventEntity>> = repo.agendaEventsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun preferenceError() = postToast("设置保存失败，请重试")

    private val weekends = SwitchPreference(viewModelScope, repo.hideWeekendsFlow,
        false, repo::setHideWeekends, ::preferenceError)
    private val memo = SwitchPreference(viewModelScope, repo.memoEnabledFlow,
        false, repo::setMemoEnabled, ::preferenceError)
    private val launchAgenda = SwitchPreference(viewModelScope, repo.startInAgendaFlow,
        repo.getStartInAgendaSync(), repo::setStartInAgenda, ::preferenceError)

    val hideWeekends = weekends.value
    val memoEnabled = memo.value
    val startInAgenda = launchAgenda.value

    val uiStyle: StateFlow<AppUiStyle> = repo.uiStyleFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppUiStyle.DEFAULT)


    val initialStartInAgenda: Boolean = repo.getStartInAgendaSync()

    private val _selectedWeek = MutableStateFlow(SemesterConfig().currentWeek())
    val selectedWeek: StateFlow<Int> = _selectedWeek.asStateFlow()

    private val _isSyncingChaoxing = MutableStateFlow(false)
    val isSyncingChaoxing: StateFlow<Boolean> = _isSyncingChaoxing.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repo.ensureSeedDataIfEmpty()
        }
        viewModelScope.launch {
            semesterConfig.collect { cfg ->
                _selectedWeek.value = cfg.currentWeek()
            }
        }
    }

    val personal = repo.personalFlow.stateIn(viewModelScope, SharingStarted.Eagerly, Personal())
    private val pendingArchive = MutableStateFlow<Archive?>(null)
    val preview = pendingArchive.asStateFlow()
    private val transferring = MutableStateFlow(false)
    val busy = transferring.asStateFlow()

    fun savePersonal(settings: Personal) {
        viewModelScope.launch { repo.savePersonal(settings) }
    }

    fun moveWeek(original: CourseEntity, week: Int, edited: CourseEntity) {
        viewModelScope.launch {
            try {
                repo.moveWeek(original, week, edited)
                postToast("已调整第 $week 周课程")
            } catch (e: IllegalArgumentException) {
                postToast("课程已有变化，请重新打开后再调课")
            }
        }
    }

    private fun transfer(block: suspend () -> Unit) {
        if (!transferring.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                postToast("备份操作失败，请检查文件版本、内容和存储空间")
            } finally { transferring.value = false }
        }
    }

    fun backup(uri: Uri) = transfer {
        val bytes = encodeBackup(repo.snapshot())
        checkNotNull(getApplication<Application>().contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
        postToast("已保存本地备份")
    }

    fun inspectBackup(uri: Uri) = transfer {
        pendingArchive.value = null
        pendingArchive.value = checkNotNull(getApplication<Application>().contentResolver.openInputStream(uri))
            .use { decodeBackup(it) }
    }

    fun dismissBackup() { pendingArchive.value = null }

    fun restoreBackup() = transfer {
        val archive = pendingArchive.value ?: return@transfer
        repo.restore(archive)
        pendingArchive.value = null
        _selectedWeek.value = archive.semester.currentWeek()
        postToast("恢复完成，账号登录状态未更改")
    }

    fun exportSemester(uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val plan = planTerm(repo.coursesFlow.first(), repo.semesterConfigFlow.first(), repo.timeSlotsFlow.first())
                val data = plan.calendar(java.time.ZoneId.systemDefault(), java.time.Instant.now())
                val output = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                    ?: throw java.io.IOException("无法写入")
                output.bufferedWriter(Charsets.UTF_8).use { it.write(data) }
                postToast("已导出 ${plan.meetings.size} 次课程" +
                    if (plan.skipped > 0) "，跳过 ${plan.skipped} 次作息时间无效的课程" else "")
            } catch (e: java.io.IOException) {
                postToast("导出失败，请检查文件位置和剩余空间")
            } catch (e: SecurityException) {
                postToast("无法写入所选位置，请重新选择")
            }
        }
    }

    fun selectWeek(week: Int) {
        val total = semesterConfig.value.totalWeeks
        _selectedWeek.value = week.coerceIn(1, total)
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun postToast(message: String) {
        _toastMessage.value = message
    }

    fun saveCourse(course: CourseEntity) {
        viewModelScope.launch {
            repo.addOrUpdateCourse(course)
            _toastMessage.value = "已保存课程：${course.name}"
        }
    }

    fun deleteCourse(course: CourseEntity) {
        viewModelScope.launch {
            repo.deleteCourse(course)
            _toastMessage.value = "已删除课程：${course.name}"
        }
    }

    fun importFromJwxtJson(rawJson: String, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val res = repo.importFromJwxtJson(rawJson)
            res.onSuccess { imported ->
                val msg = if (imported.courses.isEmpty()) {
                    "当前页面未识别到课表，请先进入教务系统的「个人课表」页面再点击导入"
                } else {
                    "成功从合肥大学教务处导入 ${imported.courses.size} 节课程"
                }
                _toastMessage.value = msg
                onDone(imported.courses.isNotEmpty(), msg)
            }.onFailure { err ->
                val msg = "解析失败：${err.message ?: "请确认已打开课表页面"}"
                _toastMessage.value = msg
                onDone(false, msg)
            }
        }
    }

    fun saveJwxtAccount(username: String, password: String) {
        viewModelScope.launch {
            repo.saveJwxtAccount(username, password)
            _toastMessage.value = "教务账号已加密保存到本机"
        }
    }

    fun getSavedJwxtUsername(): String = repo.getSavedJwxtUsername()

    fun saveChaoxingSession(account: String, cookie: String) {
        viewModelScope.launch {
            repo.saveChaoxingSession(account, cookie)
            _toastMessage.value = "学习通连接成功，正在同步待办..."
            syncChaoxingTasks()
        }
    }

    fun syncChaoxingTasks() {
        if (!_isSyncingChaoxing.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val res = repo.syncChaoxingTasks()
                res.onSuccess { sync ->
                    _toastMessage.value = sync.message
                }.onFailure { err ->
                    _toastMessage.value = "学习通同步失败：${err.message ?: "请重新登录学习通"}"
                }
            } finally {
                _isSyncingChaoxing.value = false
            }
        }
    }

    fun toggleTaskCompleted(task: StudyTaskEntity) {
        viewModelScope.launch {
            repo.toggleStudyTaskCompleted(task.id, !task.isCompleted)
        }
    }

    fun disconnectChaoxing() {
        viewModelScope.launch {
            repo.disconnectChaoxing()
            _toastMessage.value = "已断开学习通连接"
        }
    }

    fun disconnectJwxt() {
        viewModelScope.launch {
            repo.disconnectJwxt()
            _toastMessage.value = "已解绑教务账号"
        }
    }

    fun saveTimeSlots(slots: List<TimeSlot>) {
        viewModelScope.launch {
            repo.saveTimeSlots(slots)
            _toastMessage.value = "上课时间已更新"
        }
    }

    fun resetDefaultTimeSlots() {
        viewModelScope.launch {
            repo.resetDefaultTimeSlots()
            _toastMessage.value = "已恢复合肥大学默认作息"
        }
    }

    fun saveUserProfile(profile: UserProfile) {
        viewModelScope.launch {
            repo.saveUserProfile(profile)
            _toastMessage.value = "个人信息已保存"
        }
    }

    fun saveSemesterConfig(config: SemesterConfig) {
        viewModelScope.launch {
            repo.saveSemesterConfig(config)
            _selectedWeek.value = config.currentWeek()
            _toastMessage.value = "学期设置已更新，当前为第 ${config.currentWeek()} 周"
        }
    }

    fun setHideWeekends(hide: Boolean) = weekends.set(hide)
    fun setMemoEnabled(enabled: Boolean) = memo.set(enabled)
    fun setStartInAgenda(enabled: Boolean) = launchAgenda.set(enabled)

    fun setUiStyle(style: AppUiStyle) {
        viewModelScope.launch {
            repo.setUiStyle(style)
            _toastMessage.value = when (style) {
                AppUiStyle.DEFAULT -> "已切换为「拾光极简」默认 UI"
                AppUiStyle.MASSES_TRAVELS -> "已切换为「众生行迹」风格 UI"
            }
        }
    }

    fun saveAgendaEvent(event: AgendaEventEntity) {
        viewModelScope.launch {
            repo.saveAgendaEvent(event)
            val suffix = if (event.reminderEnabled || event.countdownEnabled) "（已设置提醒）" else ""
            _toastMessage.value = "已保存日程：${event.title}$suffix"
        }
    }

    fun deleteAgendaEvent(event: AgendaEventEntity) {
        viewModelScope.launch {
            repo.deleteAgendaEvent(event)
            _toastMessage.value = "已删除日程：${event.title}"
        }
    }

    fun toggleAgendaEventCompleted(event: AgendaEventEntity) {
        viewModelScope.launch {
            repo.toggleAgendaEventCompleted(event)
        }
    }

    fun saveMemo(memo: ScheduleMemoEntity) {
        viewModelScope.launch {
            repo.addOrUpdateMemo(memo)
            _toastMessage.value = "已保存备忘：${memo.title}"
        }
    }

    fun deleteMemo(memo: ScheduleMemoEntity) {
        viewModelScope.launch {
            repo.deleteMemo(memo)
            _toastMessage.value = "已删除备忘：${memo.title}"
        }
    }

    fun toggleMemoDone(memo: ScheduleMemoEntity) {
        viewModelScope.launch {
            repo.toggleMemoDone(memo.id, !memo.isDone)
        }
    }

    fun unbindAllAccounts() {
        viewModelScope.launch {
            repo.unbindAllAccounts()
            _toastMessage.value = "已解除全部账号绑定"
        }
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            repo.clearLocalCache()
            _toastMessage.value = "已清除本机缓存并重置默认数据"
        }
    }
}
