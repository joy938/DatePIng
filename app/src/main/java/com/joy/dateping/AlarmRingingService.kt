package com.joy.dateping

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator

class AlarmRingingService : Service() {

    companion object {
        const val ACTION_START_ALARM = "com.joy.dateping.START_ALARM"
        const val ACTION_DISMISS = "com.joy.dateping.DISMISS_ALARM"
        const val ACTION_SNOOZE = "com.joy.dateping.SNOOZE_ALARM"
        const val EXTRA_TITLE = "alarm_title"
        const val EXTRA_BODY = "alarm_body"
        private const val CHANNEL_ID = "dateping_alarm_channel"
        private const val NOTIF_ID = 7071
    }

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var activeEventId: Long = -1L
    private var activeIsDayBefore: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS -> {
                stopAlarmAndSelf()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE -> {
                val id = intent.getLongExtra(AlarmScheduler.EXTRA_EVENT_ID, activeEventId)
                val before = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_DAY_BEFORE, activeIsDayBefore)
                if (id != -1L) {
                    AlarmScheduler.scheduleSnooze(this, id, before, 60)
                }
                stopAlarmAndSelf()
                return START_NOT_STICKY
            }
            else -> {
                activeEventId = intent?.getLongExtra(AlarmScheduler.EXTRA_EVENT_ID, -1L) ?: -1L
                activeIsDayBefore = intent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_DAY_BEFORE, false) ?: false
                val title = intent?.getStringExtra(EXTRA_TITLE) ?: "DatePing রিমাইন্ডার"
                val body = intent?.getStringExtra(EXTRA_BODY) ?: "আপনার একটি গুরুত্বপূর্ণ তারিখ রয়েছে"

                startForegroundAlarm(title, body)
                startSoundAndVibration()
                launchAlarmScreen(title, body)
                return START_NOT_STICKY
            }
        }
    }

    private fun startForegroundAlarm(title: String, body: String) {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            "DatePing Alarms",
            NotificationManager.IMPORTANCE_HIGH
        )
        mgr.createNotificationChannel(ch)

        val fullIntent = Intent(this, AlarmActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(AlarmScheduler.EXTRA_EVENT_ID, activeEventId)
            putExtra(AlarmScheduler.EXTRA_IS_DAY_BEFORE, activeIsDayBefore)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
        }
        val fullPi = PendingIntent.getActivity(
            this, 0, fullIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val dismissPi = PendingIntent.getService(
            this, 1,
            Intent(this, AlarmRingingService::class.java).setAction(ACTION_DISMISS),
            PendingIntent.FLAG_IMMUTABLE
        )
        val snoozePi = PendingIntent.getService(
            this, 2,
            Intent(this, AlarmRingingService::class.java).apply {
                action = ACTION_SNOOZE
                putExtra(AlarmScheduler.EXTRA_EVENT_ID, activeEventId)
                putExtra(AlarmScheduler.EXTRA_IS_DAY_BEFORE, activeIsDayBefore)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notif = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(body)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(fullPi)
            .setFullScreenIntent(fullPi, true)
            .addAction(Notification.Action.Builder(null, "বন্ধ করুন", dismissPi).build())
            .addAction(Notification.Action.Builder(null, "+১ ঘণ্টা স্নুজ", snoozePi).build())
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun startSoundAndVibration() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            player?.release()
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(applicationContext, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
        }

        try {
            vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 400), 0))
        } catch (_: Exception) {
        }
    }

    private fun launchAlarmScreen(title: String, body: String) {
        val i = Intent(this, AlarmActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(AlarmScheduler.EXTRA_EVENT_ID, activeEventId)
            putExtra(AlarmScheduler.EXTRA_IS_DAY_BEFORE, activeIsDayBefore)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
        }
        try {
            startActivity(i)
        } catch (_: Exception) {
        }
    }

    private fun stopAlarmAndSelf() {
        try {
            player?.stop()
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        try {
            player?.stop()
            player?.release()
        } catch (_: Exception) {
        }
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        super.onDestroy()
    }
}
