package com.joy.dateping

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

object AlarmScheduler {

    const val EXTRA_EVENT_ID = "event_id"
    const val EXTRA_IS_DAY_BEFORE = "is_day_before"

    fun rescheduleAll(ctx: Context) {
        val list = EventStore.loadAll(ctx)
        for (e in list) {
            cancelForEvent(ctx, e.id)
            if (!e.done && (e.isAlarm || e.isNotify)) {
                scheduleForEvent(ctx, e)
            }
        }
    }

    fun scheduleForEvent(ctx: Context, e: DateEvent) {
        cancelForEvent(ctx, e.id)
        if (e.done) return
        if (!e.isAlarm && !e.isNotify) return

        val now = Calendar.getInstance()
        val baseDate = EventStore.nextOccurrenceCalendar(e, now)

        // Same day trigger
        if (e.remindMode == 0 || e.remindMode == 2) {
            val sameDayCal = (baseDate.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, e.hour)
                set(Calendar.MINUTE, e.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (sameDayCal.timeInMillis <= now.timeInMillis && e.repeatYearly) {
                sameDayCal.add(Calendar.YEAR, 1)
            }
            if (sameDayCal.timeInMillis > now.timeInMillis) {
                setReliableAlarm(ctx, e.id, isDayBefore = false, triggerMs = sameDayCal.timeInMillis)
            }
        }

        // 1 day before trigger
        if (e.remindMode == 1 || e.remindMode == 2) {
            val beforeCal = (baseDate.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, -1)
                set(Calendar.HOUR_OF_DAY, e.hour)
                set(Calendar.MINUTE, e.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (beforeCal.timeInMillis <= now.timeInMillis && e.repeatYearly) {
                beforeCal.add(Calendar.YEAR, 1)
            }
            if (beforeCal.timeInMillis > now.timeInMillis) {
                setReliableAlarm(ctx, e.id, isDayBefore = true, triggerMs = beforeCal.timeInMillis)
            }
        }
    }

    fun scheduleSnooze(ctx: Context, eventId: Long, isDayBefore: Boolean, delayMinutes: Int = 60) {
        val triggerMs = System.currentTimeMillis() + delayMinutes * 60_000L
        setReliableAlarm(ctx, eventId, isDayBefore, triggerMs)
    }

    fun cancelForEvent(ctx: Context, eventId: Long) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(makePendingIntent(ctx, eventId, false))
        am.cancel(makePendingIntent(ctx, eventId, true))
    }

    /**
     * Uses AlarmManager.setAlarmClock() — highest priority real-time alarm clock API.
     * Bypasses Doze mode & most OEM background throttlers (XOS/HiOS/MIUI/ColorOS).
     */
    private fun setReliableAlarm(ctx: Context, eventId: Long, isDayBefore: Boolean, triggerMs: Long) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = makePendingIntent(ctx, eventId, isDayBefore)
        val showIntent = PendingIntent.getActivity(
            ctx,
            ((eventId % 100_000_000L) * 10L + 5L).toInt(),
            Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            } else {
                val info = AlarmManager.AlarmClockInfo(triggerMs, showIntent)
                am.setAlarmClock(info, pi)
            }
        } catch (_: SecurityException) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            } catch (_: Exception) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            }
        } catch (_: Exception) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            } catch (_: Exception) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            }
        }
    }

    private fun makePendingIntent(ctx: Context, eventId: Long, isDayBefore: Boolean): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java).apply {
            action = "com.joy.dateping.FIRE_${eventId}_${if (isDayBefore) 1 else 0}"
            putExtra(EXTRA_EVENT_ID, eventId)
            putExtra(EXTRA_IS_DAY_BEFORE, isDayBefore)
        }
        val reqCode = ((eventId % 100_000_000L) * 10L + if (isDayBefore) 2L else 1L).toInt()
        return PendingIntent.getBroadcast(
            ctx,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
