package com.hfuu.schedule

import android.content.res.Configuration
import android.graphics.Color
import com.hfuu.schedule.data.model.Appearance
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.hfuu.schedule.ui.schedule.planTerm
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class LessonWidget : AppWidgetProvider() {
    companion object {
        private const val REFRESH = "com.hfuu.schedule.widget.REFRESH"
        private val lock = Mutex()
        private fun intent(context: Context) = Intent(context, LessonWidget::class.java).setAction(REFRESH)
        private fun update(context: Context) = PendingIntent.getBroadcast(context, 0, intent(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        fun refresh(context: Context) {
            context.sendBroadcast(intent(context))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == REFRESH) render(context) else super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = render(context)

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(update(context))
    }

    private fun render(context: Context) {
        val result = goAsync()
        val app = context.applicationContext as HfuuScheduleApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeout(8000) {
                    lock.withLock {
                        val manager = AppWidgetManager.getInstance(app)
                        val ids = manager.getAppWidgetIds(ComponentName(app, LessonWidget::class.java))
                        if (ids.isEmpty()) return@withLock
                        val repo = app.repository
                        val plan = planTerm(repo.coursesFlow.first(), repo.semesterConfigFlow.first(),
                            repo.timeSlotsFlow.first())
                        val now = LocalDateTime.now()
                        val upcoming = plan.meetings.filter { it.end > now }
                        val first = upcoming.firstOrNull()
                        val views = RemoteViews(app.packageName, R.layout.lesson_widget)
                        val clock = DateTimeFormatter.ofPattern("HH:mm")
                        val dark = when (repo.personalFlow.first().appearance) {
                            Appearance.SYSTEM -> app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                                Configuration.UI_MODE_NIGHT_YES
                            Appearance.DARK -> true
                            Appearance.LIGHT -> false
                        }
                        if (dark) {
                            views.setInt(R.id.widget_panel, "setBackgroundResource", R.drawable.lesson_panel_night)
                            views.setTextColor(R.id.widget_when, Color.parseColor("#A3C9FF"))
                            views.setTextColor(R.id.widget_course, Color.WHITE)
                            views.setTextColor(R.id.widget_room, Color.parseColor("#DEE9FF"))
                            views.setTextColor(R.id.widget_sync, Color.parseColor("#BECEE6"))
                        }
                        views.setTextViewText(R.id.widget_sync, now.format(clock) + " 更新 ↻")
                        if (first == null) {
                            views.setTextViewText(R.id.widget_when, "合大课表")
                            views.setTextViewText(R.id.widget_course, "暂无后续课程")
                            views.setTextViewText(R.id.widget_room,
                                if (plan.skipped > 0) "请检查作息时间" else "点击打开应用")
                        } else {
                            val day = first.start.toLocalDate()
                            val label = when (day) {
                                now.toLocalDate() -> "今天"
                                now.toLocalDate().plusDays(1) -> "明天"
                                else -> day.format(DateTimeFormatter.ofPattern("M月d日"))
                            }
                            val active = first.start <= now
                            val overlap = upcoming.count { it.start < first.end } > 1
                            views.setTextViewText(R.id.widget_when, label +
                                (if (active) " · 上课中" else " · 下一堂") + if (overlap) " · 冲突" else "")
                            views.setTextViewText(R.id.widget_course, first.course.name)
                            views.setTextViewText(R.id.widget_room, first.start.format(clock) + "–" +
                                first.end.format(clock) + "  " + first.course.location)
                        }
                        views.setOnClickPendingIntent(R.id.widget_panel, PendingIntent.getActivity(app, 0,
                            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE))
                        views.setOnClickPendingIntent(R.id.widget_sync, update(app))
                        manager.updateAppWidget(ids, views)

                        val alarm = app.getSystemService(AlarmManager::class.java)
                        val boundary = upcoming.asSequence().flatMap { sequenceOf(it.start, it.end) }
                            .filter { it > now }.minOrNull()
                        if (boundary == null) alarm.cancel(update(app))
                        else {
                            val tick = minOf(boundary, now.toLocalDate().plusDays(1).atStartOfDay())
                            alarm.set(AlarmManager.RTC, tick.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                                update(app))
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("LessonWidget", "Widget update failed", e)
            } finally {
                result.finish()
            }
        }
    }
}
