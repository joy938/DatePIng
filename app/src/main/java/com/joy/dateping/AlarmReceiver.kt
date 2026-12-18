package com.joy.dateping

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SNOOZE_NOTIF = "com.joy.dateping.SNOOZE_NOTIF"
        private const val CHANNEL_NOTIF = "dateping_reminders_v2"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DatePing::AlarmWakeLock")
        try {
            wakeLock.acquire(15_000L)
            handleReceive(context, intent)
        } finally {
            try {
                if (wakeLock.isHeld) wakeLock.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun handleReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_SNOOZE_NOTIF) {
            val eventId = intent.getLongExtra(AlarmScheduler.EXTRA_EVENT_ID, -1L)
            val isDayBefore = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_DAY_BEFORE, false)
            if (eventId != -1L) {
                AlarmScheduler.scheduleSnooze(context, eventId, isDayBefore, 60)
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                mgr.cancel(((eventId % 100_000L).toInt()) + 5000)
            }
            return
        }

        val eventId = intent.getLongExtra(AlarmScheduler.EXTRA_EVENT_ID, -1L)
        val isDayBefore = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_DAY_BEFORE, false)
        if (eventId == -1L) return

        val events = EventStore.loadAll(context)
        val event = events.firstOrNull { it.id == eventId } ?: return
        if (event.done) return

        // Re-schedule next occurrence if yearly
        if (event.repeatYearly && !isDayBefore) {
            AlarmScheduler.scheduleForEvent(context, event)
        }

        val prefix = if (isDayBefore) "আগামীকাল: " else "আজই: "
        val emoji = EventStore.categoryEmoji(event.category)
        val title = "$emoji $prefix${event.title}"
        val body = buildString {
            if (event.note.isNotBlank()) append(event.note)
            else append(EventStore.categoryLabel(event))
            EventStore.upcomingAge(event)?.let { append(" • $it বছর") }
        }

        // Fire Notification if enabled (can work standalone OR together with Alarm!)
        if (event.isNotify || !event.isAlarm) {
            showSimpleNotification(context, event.id, isDayBefore, title, body)
        }

        // Fire Alarm Ringing Service if enabled
        if (event.isAlarm) {
            val svc = Intent(context, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_START_ALARM
                putExtra(AlarmScheduler.EXTRA_EVENT_ID, event.id)
                putExtra(AlarmScheduler.EXTRA_IS_DAY_BEFORE, isDayBefore)
                putExtra(AlarmRingingService.EXTRA_TITLE, title)
                putExtra(AlarmRingingService.EXTRA_BODY, body)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(svc)
                } else {
                    context.startService(svc)
                }
            } catch (_: Exception) {
            }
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
        ).apply {
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 200, 400)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            setSound(
                soundUri,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }
        mgr.createNotificationChannel(ch)

        val safeReq = (eventId % 100_000_000L).toInt()
        val openPi = PendingIntent.getActivity(
            ctx,
            safeReq,
            Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val snoozePi = PendingIntent.getBroadcast(
            ctx,
            safeReq + 1000,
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
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, "+১ ঘণ্টা স্নুজ", snoozePi).build())
            .build()

        mgr.notify((eventId % 100_000L).toInt() + 5000, notif)
    }
}
