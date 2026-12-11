package com.joy.dateping

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SNOOZE_NOTIF = "com.joy.dateping.SNOOZE_NOTIF"
        private const val CHANNEL_NOTIF = "dateping_reminders"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_SNOOZE_NOTIF) {
            val eventId = intent.getLongExtra(AlarmScheduler.EXTRA_EVENT_ID, -1L)
            val isDayBefore = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_DAY_BEFORE, false)
            if (eventId != -1L) {
                AlarmScheduler.scheduleSnooze(context, eventId, isDayBefore, 60)
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                mgr.cancel((eventId % 100_000L).toInt() + 5000)
            }
            return
        }

        val eventId = intent.getLongExtra(AlarmScheduler.EXTRA_EVENT_ID, -1L)
        val isDayBefore = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_DAY_BEFORE, false)
        if (eventId == -1L) return

        val events = EventStore.loadAll(context)
        val event = events.firstOrNull { it.id == eventId } ?: return
        if (event.done) return

        // Re-schedule next year if yearly
        if (event.repeatYearly && !isDayBefore) {
            AlarmScheduler.scheduleForEvent(context, event)
        }

        val prefix = if (isDayBefore) "আগামীকাল: " else "আজই: "
        val emoji = EventStore.categoryEmoji(event.category)
        val title = "$emoji $prefix${event.title}"
        val body = buildString {
            if (event.note.isNotBlank()) append(event.note)
            else append(EventStore.categoryLabel(event.category))
            EventStore.upcomingAge(event)?.let { append(" • $it বছর") }
        }

        if (event.isAlarm) {
            val svc = Intent(context, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_START_ALARM
                putExtra(AlarmScheduler.EXTRA_EVENT_ID, event.id)
                putExtra(AlarmScheduler.EXTRA_IS_DAY_BEFORE, isDayBefore)
                putExtra(AlarmRingingService.EXTRA_TITLE, title)
                putExtra(AlarmRingingService.EXTRA_BODY, body)
            }
            context.startForegroundService(svc)
        } else {
            showSimpleNotification(context, event.id, isDayBefore, title, body)
        }
    }

    private fun showSimpleNotification(
        ctx: Context,
        eventId: Long,
        isDayBefore: Boolean,
        title: String,
        body: String
    ) {
        val mgr = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_NOTIF,
            "DatePing Reminders",
            NotificationManager.IMPORTANCE_HIGH
        )
        mgr.createNotificationChannel(ch)

        val openPi = PendingIntent.getActivity(
            ctx,
            eventId.toInt(),
            Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val snoozePi = PendingIntent.getBroadcast(
            ctx,
            eventId.toInt() + 1000,
            Intent(ctx, AlarmReceiver::class.java).apply {
                action = ACTION_SNOOZE_NOTIF
                putExtra(AlarmScheduler.EXTRA_EVENT_ID, eventId)
                putExtra(AlarmScheduler.EXTRA_IS_DAY_BEFORE, isDayBefore)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notif = Notification.Builder(ctx, CHANNEL_NOTIF)
            .setContentTitle(title)
            .setContentText(body)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, "+১ ঘণ্টা স্নুজ", snoozePi).build())
            .build()

        mgr.notify((eventId % 100_000L).toInt() + 5000, notif)
    }
}
