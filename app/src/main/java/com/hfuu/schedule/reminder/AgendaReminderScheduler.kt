package com.hfuu.schedule.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.hfuu.schedule.MainActivity
import com.hfuu.schedule.data.model.AgendaEventEntity
import com.hfuu.schedule.data.model.AgendaRepeatRule

object AgendaReminderScheduler {

    fun scheduleOrCancel(context: Context, event: AgendaEventEntity, nowMillis: Long = System.currentTimeMillis()) {
        val occurrenceStart = event.nextOccurrenceStartMillis(nowMillis)
        val triggerAt = event.reminderTriggerFor(occurrenceStart, nowMillis)
        scheduleAt(context, event, triggerAt, occurrenceStart)
    }

    /** 重复日程本次提醒触发后，继续预约下一次发生时刻的提醒。 */
    fun scheduleNextAfterOccurrence(context: Context, event: AgendaEventEntity, occurrenceStartMillis: Long) {
        if (event.repeatEnum() == AgendaRepeatRule.NEVER) return
        val nextStart = event.nextOccurrenceStartMillis(occurrenceStartMillis + 1)
        if (nextStart <= occurrenceStartMillis) return
        val now = System.currentTimeMillis()
        scheduleAt(context, event, event.reminderTriggerFor(nextStart, now), nextStart)
    }

    private fun scheduleAt(
        context: Context,
        event: AgendaEventEntity,
        triggerAt: Long?,
        occurrenceStartMillis: Long
    ) {
        AgendaReminderReceiver.ensureChannel(context)
        if (triggerAt == null) {
            cancel(context, event.id)
            return
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val subtitleParts = buildList {
            add(event.formatTimeRange())
            if (event.location.isNotBlank()) add("@${event.location}")
            if (event.notes.isNotBlank()) add(event.notes)
        }
        val subtitle = subtitleParts.joinToString(" · ")

        val pendingIntent = buildPendingIntent(
            context = context,
            eventId = event.id,
            title = "【${event.tagEnum().label}】${event.title}",
            subtitle = subtitle,
            occurrenceStartMillis = occurrenceStartMillis
        )

        runCatching {
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            if (canExact) {
                val showIntent = PendingIntent.getActivity(
                    context,
                    (event.id.toInt() and 0x7FFFFFFF) + 50000,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAt, showIntent),
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        }
    }

    // Before per-event URIs, every ID below 1000 shared one pending intent.
    fun removeLegacy(context: Context, id: Long) {
        val old = PendingIntent.getBroadcast(context, (id.toInt() and Int.MAX_VALUE).coerceAtLeast(1000),
            Intent(context, AgendaReminderReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(old)
        old.cancel()
    }

    fun cancel(context: Context, eventId: Long) {
        if (eventId <= 0L) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildPendingIntent(context, eventId, "", "", 0L)
        runCatching {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun buildPendingIntent(
        context: Context,
        eventId: Long,
        title: String,
        subtitle: String,
        occurrenceStartMillis: Long
    ): PendingIntent {
        val intent = Intent(context, AgendaReminderReceiver::class.java).apply {
            data = android.net.Uri.parse("hfuu://agenda/$eventId")
            putExtra(AgendaReminderReceiver.EXTRA_EVENT_ID, eventId)
            putExtra(AgendaReminderReceiver.EXTRA_TITLE, title)
            putExtra(AgendaReminderReceiver.EXTRA_SUBTITLE, subtitle)
            putExtra(AgendaReminderReceiver.EXTRA_OCCURRENCE_START, occurrenceStartMillis)
        }
        return PendingIntent.getBroadcast(
            context,
            (eventId.toInt() and 0x7FFFFFFF),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
