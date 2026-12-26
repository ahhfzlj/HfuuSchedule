package com.hfuu.schedule.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.*
import android.os.Build
import com.hfuu.schedule.HfuuScheduleApp
import com.hfuu.schedule.LessonWidget
import com.hfuu.schedule.data.model.Personal
import com.hfuu.schedule.ui.schedule.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal data class Bell(val at: Long, val start: Long, val lesson: Meeting)
internal fun TermPlan.bells(settings: Personal, zone: ZoneId): List<Bell> {
    if (settings.lead == 0) return emptyList()
    return meetings.map {
        val start = it.start.atZone(zone).toInstant().toEpochMilli()
        Bell(start - settings.minutes(it.course.location) * 60_000L, start, it)
    }.sortedBy { it.at }
}

class ClassBell : BroadcastReceiver() {
    companion object {
        private const val FIRE = "com.hfuu.schedule.CLASS_BELL"
        private const val UPDATE = "com.hfuu.schedule.REBUILD"
        private val lock = Mutex()
        fun refresh(context: Context) {
            context.sendBroadcast(Intent(context, ClassBell::class.java).setAction(UPDATE))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as HfuuScheduleApp
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeout(8500) {
                    lock.withLock {
                        val repo = app.repository
                        val settings = repo.personalFlow.first()
                        val bells = if (settings.lead == 0) emptyList() else
                            planTerm(repo.coursesFlow.first(), repo.semesterConfigFlow.first(),
                                repo.timeSlotsFlow.first()).bells(settings, ZoneId.systemDefault())
                        val now = System.currentTimeMillis()
                        if (intent.action == FIRE) {
                            val since = intent.getLongExtra("at", Long.MAX_VALUE)
                            for (b in bells.filter { it.at in since..now && it.start > now }) {
                                val c = b.lesson.course
                                val time = b.lesson.start.format(DateTimeFormatter.ofPattern("HH:mm"))
                                AgendaReminderReceiver.deliverNotification(app, -1_000_000L - c.id,
                                    c.name + " · " + time + " 上课", c.location.ifBlank { "请确认上课地点" })
                            }
                        }
                        val next = bells.firstOrNull { it.at > now }
                        val service = app.getSystemService(AlarmManager::class.java)
                        val alarm = PendingIntent.getBroadcast(app, 0,
                            Intent(app, ClassBell::class.java).setAction(FIRE).putExtra("at", next?.at ?: 0L),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                        service.cancel(alarm)
                        if (next != null) {
                            try {
                                if (Build.VERSION.SDK_INT < 31 || service.canScheduleExactAlarms())
                                    service.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, alarm)
                                else service.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, alarm)
                            } catch (_: SecurityException) {
                                service.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, alarm)
                            }
                        }
                        if (intent.action != FIRE && intent.action != UPDATE) {
                            repo.agendaEventsFlow.first().forEach {
                                if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED)
                                    AgendaReminderScheduler.removeLegacy(app, it.id)
                                if (it.reminderEnabled || it.countdownEnabled)
                                    AgendaReminderScheduler.scheduleOrCancel(app, it)
                            }
                            LessonWidget.refresh(app)
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("ClassBell", "Could not update reminder", e)
            } finally { result.finish() }
        }
    }
}
